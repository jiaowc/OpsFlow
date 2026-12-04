package com.opsflow.service.impl.pipeline;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.opsflow.api.dto.BuildResponse;
import com.opsflow.api.dto.RollbackCandidateDTO;
import com.opsflow.api.dto.RollbackRequest;
import com.opsflow.common.constant.BuildStatus;
import com.opsflow.common.constant.PipelineTypes;
import com.opsflow.common.exception.BusinessException;
import com.opsflow.common.exception.NotFoundException;
import com.opsflow.common.util.BuildJobCreatorUtils;
import com.opsflow.common.util.JobNumberGenerator;
import com.opsflow.dao.mapper.*;
import com.opsflow.dao.model.*;
import com.opsflow.service.ProjectAccessService;
import com.opsflow.spi.ProdDeployPolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 流水线回滚：列出可回滚的历史镜像版本，新建一条回滚记录部署所选版本（原 Job 保持不变）。
 * <p>由 {@link com.opsflow.service.impl.PipelineRunServiceImpl} 拆分而来，行为保持不变。</p>
 */
@Slf4j
@Component
public class PipelineRollbackService {
    static final String MANAGED_JOB_ROLLBACK_MESSAGE = "该任务由上线任务创建，请在上线任务里处理";

    @Autowired
    private BuildJobMapper buildJobMapper;

    @Autowired
    private EnvMapper envMapper;

    @Autowired
    private PipelineMapper pipelineMapper;

    @Autowired
    private BuildJobLifecycleNotifier lifecycleNotifier;

    @Autowired
    private ProjectAccessService projectAccessService;

    @Autowired
    private PipelineJobSupport support;

    @Autowired
    private PipelineJobRunner runner;

    @Autowired
    private ProdDeployPolicy prodDeployPolicy;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public List<RollbackCandidateDTO> listRollbackCandidates(Long jobId) {
        BuildJob ref = buildJobMapper.selectById(jobId);
        if (ref == null) {
            throw new NotFoundException("流水线任务不存在");
        }
        BuildJob latest = support.resolveLatestJobInGroup(support.resolveAnchorJob(ref));
        // 打开回滚弹窗时就告诉用户不能回滚的原因
        assertRollbackAllowed(latest);
        List<BuildJob> successJobs = listSuccessfulJobsWithImage(latest.getServiceId(), latest.getEnvId());
        String currentImage = support.firstNonEmpty(latest.getImageFullName(),
                support.parseBuildParamMap(latest.getBuildParameters()).get("imageFullName"),
                support.parseBuildParamMap(latest.getBuildParameters()).get("image"));

        List<RollbackCandidateDTO> result = new ArrayList<>();
        Set<String> seenImages = new HashSet<>();
        for (BuildJob job : successJobs) {
            String image = support.firstNonEmpty(job.getImageFullName(),
                    support.parseBuildParamMap(job.getBuildParameters()).get("imageFullName"),
                    support.parseBuildParamMap(job.getBuildParameters()).get("image"));
            if (image == null || image.isEmpty() || !seenImages.add(image)) {
                continue;
            }
            RollbackCandidateDTO dto = new RollbackCandidateDTO();
            dto.setJobId(job.getId());
            dto.setJobNumber(job.getJobNumber());
            dto.setImageFullName(image);
            dto.setImageTag(support.firstNonEmpty(job.getImageTag(), job.getBranch(),
                    support.parseBuildParamMap(job.getBuildParameters()).get("imageTag")));
            if (job.getCreateTime() != null) {
                dto.setCreateTimeText(job.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            }
            dto.setCurrent(currentImage != null && currentImage.equals(image)
                    && BuildStatus.SUCCESS.equals(latest.getStatus()));
            result.add(dto);
            if (result.size() >= 20) {
                break;
            }
        }
        return result;
    }

    @Transactional
    public BuildResponse rollbackPipelineJob(Long jobId, RollbackRequest request) {
        if (request == null || request.getSourceJobId() == null) {
            throw new BusinessException("请选择要回滚到的历史版本");
        }
        BuildJob ref = buildJobMapper.selectById(jobId);
        if (ref == null) {
            throw new NotFoundException("流水线任务不存在");
        }
        support.assertJobEnvAccessible(ref);
        projectAccessService.assertCanOperateService(ref.getServiceId());
        BuildJob anchor = support.resolveAnchorJob(ref);
        BuildJob latest = support.resolveLatestJobInGroup(anchor);
        // 上线任务创建的 Job 回滚要走上线任务（审批、记录），不能在流水线视图直接回滚
        if (support.isManagedJob(ref) || support.isManagedJob(latest)) {
            throw new BusinessException(MANAGED_JOB_ROLLBACK_MESSAGE);
        }
        if (support.isGroupRunning(anchor)) {
            throw new BusinessException("任务正在运行中，请稍后再试");
        }
        support.assertNoRunningBuild(latest.getServiceId(), latest.getEnvId());

        Pipeline origin = PipelineJobSupport.requireEnabledPipeline(
                pipelineMapper.selectById(latest.getPipelineTemplateId()));
        if (!PipelineTypes.supportsImageRollback(origin.getPipelineType())) {
            throw new BusinessException("仅 CD / CI/CD 流水线支持回滚到历史镜像版本");
        }

        // 先按生产部署策略判断，再要求二次确认，避免用户确认后才被拒
        Env env = assertRollbackAllowed(latest);
        if (env != null && env.isProdEnv() && !Boolean.TRUE.equals(request.getConfirmed())) {
            throw new BusinessException("生产环境回滚需要二次确认");
        }

        BuildJob source = buildJobMapper.selectById(request.getSourceJobId());
        if (source == null) {
            throw new BusinessException("回滚目标版本不存在");
        }
        if (!BuildStatus.SUCCESS.equals(source.getStatus())) {
            throw new BusinessException("只能回滚到历史成功版本");
        }
        if (!Objects.equals(source.getServiceId(), latest.getServiceId())
                || !Objects.equals(source.getEnvId(), latest.getEnvId())) {
            throw new BusinessException("回滚目标必须属于同一服务与环境");
        }
        String imageFullName = support.firstNonEmpty(source.getImageFullName(),
                support.parseBuildParamMap(source.getBuildParameters()).get("imageFullName"),
                support.parseBuildParamMap(source.getBuildParameters()).get("image"));
        if (imageFullName == null || imageFullName.isEmpty()) {
            throw new BusinessException("回滚目标缺少镜像地址");
        }
        String imageTag = support.firstNonEmpty(source.getImageTag(), source.getBranch(),
                support.parseBuildParamMap(source.getBuildParameters()).get("imageTag"));
        if (imageTag == null || imageTag.isEmpty()) {
            int colon = imageFullName.lastIndexOf(':');
            imageTag = colon > 0 ? imageFullName.substring(colon + 1) : imageFullName;
        }

        String currentImage = support.firstNonEmpty(latest.getImageFullName(),
                support.parseBuildParamMap(latest.getBuildParameters()).get("imageFullName"),
                support.parseBuildParamMap(latest.getBuildParameters()).get("image"));
        if (imageFullName.equals(currentImage) && BuildStatus.SUCCESS.equals(latest.getStatus())) {
            throw new BusinessException("所选版本已是当前成功部署版本，无需回滚");
        }

        Map<String, String> params = new HashMap<>(support.parseBuildParamMap(latest.getBuildParameters()));
        Map<String, String> sourceParams = support.parseBuildParamMap(source.getBuildParameters());
        for (String key : Arrays.asList("clusterId", "k8sNamespace", "harborProject",
                "servicePort", "port", "serviceName", "serviceCode")) {
            if (sourceParams.containsKey(key) && !params.containsKey(key)) {
                params.put(key, sourceParams.get(key));
            }
        }
        params.put("imageFullName", imageFullName);
        params.put("image", imageFullName);
        params.put("imageTag", imageTag);
        params.put("rollback", "true");
        params.put("rollbackFromJobId", String.valueOf(source.getId()));
        params.put("rollbackFromImage", currentImage != null ? currentImage : "");

        // 新建一条回滚记录，原 Job 的镜像、分支、状态和日志保持不变
        BuildJob rollbackJob = new BuildJob();
        rollbackJob.setJobNumber(JobNumberGenerator.generateBuildJobNumber());
        rollbackJob.setTaskName(latest.getTaskName());
        rollbackJob.setServiceId(latest.getServiceId());
        rollbackJob.setEnvId(latest.getEnvId());
        rollbackJob.setPipelineTemplateId(latest.getPipelineTemplateId());
        // 分支照抄原 Job（不能写成镜像 tag），回滚后再「Run」拉的代码和回滚前一致
        rollbackJob.setBranch(latest.getBranch());
        rollbackJob.setGitType(latest.getGitType());
        rollbackJob.setNextBranch(latest.getNextBranch());
        rollbackJob.setNextGitType(latest.getNextGitType());
        rollbackJob.setImageTag(imageTag);
        rollbackJob.setImageFullName(imageFullName);
        rollbackJob.setStatus(BuildStatus.PENDING);
        try {
            rollbackJob.setBuildParameters(objectMapper.writeValueAsString(params));
        } catch (Exception e) {
            // 回滚参数由服务端组装，序列化失败属于服务端故障（500），不是调用方的错
            throw new IllegalStateException("序列化回滚参数失败", e);
        }
        BuildJobCreatorUtils.stampCreator(objectMapper, rollbackJob,
                support.getCurrentUserId(), support.getCurrentUsername());
        buildJobMapper.insert(rollbackJob);

        // 扩展同步自己的状态，和回滚同一事务
        lifecycleNotifier.rollbackStarted(rollbackJob);

        log.info("回滚启动: 新 jobId={}, 原 jobId={}, fromJobId={}, image={}",
                rollbackJob.getId(), latest.getId(), source.getId(), imageFullName);
        runner.launchJob(rollbackJob.getId());

        BuildResponse response = new BuildResponse();
        response.setJobId(rollbackJob.getId());
        response.setJobNumber(rollbackJob.getJobNumber());
        response.setTaskName(rollbackJob.getTaskName());
        response.setStatus(BuildStatus.BUILDING);
        response.setImageTag(imageTag);
        response.setStartTime(LocalDateTime.now());
        return response;
    }

    public boolean canRollback(BuildJob latest) {
        if (latest == null || latest.getServiceId() == null || latest.getEnvId() == null) {
            return false;
        }
        if (support.isManagedJob(latest)) {
            return false;
        }
        if (latest.getPipelineTemplateId() == null) {
            return false;
        }
        Pipeline pipeline = pipelineMapper.selectById(latest.getPipelineTemplateId());
        if (pipeline == null) {
            return false;
        }
        if (!PipelineTypes.supportsImageRollback(pipeline.getPipelineType())) {
            return false;
        }
        List<BuildJob> successJobs = listSuccessfulJobsWithImage(latest.getServiceId(), latest.getEnvId());
        if (successJobs.isEmpty()) {
            return false;
        }
        String currentImage = support.firstNonEmpty(latest.getImageFullName(),
                support.parseBuildParamMap(latest.getBuildParameters()).get("imageFullName"),
                support.parseBuildParamMap(latest.getBuildParameters()).get("image"));
        for (BuildJob job : successJobs) {
            String image = support.firstNonEmpty(job.getImageFullName(),
                    support.parseBuildParamMap(job.getBuildParameters()).get("imageFullName"),
                    support.parseBuildParamMap(job.getBuildParameters()).get("image"));
            if (image == null || image.isEmpty()) {
                continue;
            }
            if (!BuildStatus.SUCCESS.equals(latest.getStatus()) || currentImage == null || !image.equals(currentImage)) {
                return true;
            }
        }
        // 仅有当前成功版本、没有更早版本时不可回滚
        return successJobs.size() > 1;
    }

    private List<BuildJob> listSuccessfulJobsWithImage(Long serviceId, Long envId) {
        if (serviceId == null || envId == null) {
            return Collections.emptyList();
        }
        QueryWrapper<BuildJob> wrapper = new QueryWrapper<>();
        wrapper.eq("service_id", serviceId)
                .eq("env_id", envId)
                .eq("status", BuildStatus.SUCCESS)
                .and(w -> w.isNotNull("image_full_name").ne("image_full_name", "")
                        .or().isNotNull("build_parameters").ne("build_parameters", ""))
                .orderByDesc("create_time")
                .last("LIMIT 50");
        List<BuildJob> jobs = buildJobMapper.selectList(wrapper);
        List<BuildJob> filtered = new ArrayList<>();
        for (BuildJob job : jobs) {
            String image = support.firstNonEmpty(job.getImageFullName(),
                    support.parseBuildParamMap(job.getBuildParameters()).get("imageFullName"),
                    support.parseBuildParamMap(job.getBuildParameters()).get("image"));
            if (image != null && !image.isEmpty()) {
                filtered.add(job);
            }
        }
        return filtered;
    }

    /** 回滚目标环境要经过生产部署策略（企业版强制走上线任务时，没有生产部署权限的人不能直接回滚生产） */
    private Env assertRollbackAllowed(BuildJob latest) {
        Env env = PipelineJobSupport.requireExistingEnv(
                latest.getEnvId() != null ? envMapper.selectById(latest.getEnvId()) : null, latest.getEnvId());
        prodDeployPolicy.checkDirectDeploy(env, ProdDeployPolicy.Trigger.ROLLBACK);
        return env;
    }
}
