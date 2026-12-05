# 升级说明

升级步骤见 [部署文档「升级」](deployment/DEPLOYMENT.md#升级)：备份数据库和 `./data` → 换新版本 → 启动时自动迁移。本文只列**行为和接口的变化**。

## 1.1.16（2026-12-05）

本版给模版和步骤命令加了保存前检查：Deployment、Service、Dockerfile 模版写错了不能保存（硬错误），步骤命令里的 `${变量}` 给出软提示。只在新建、编辑保存时检查，**没有数据库迁移**，不改库里已有的数据。

**回退到 1.1.15**：换回 1.1.15 镜像即可，不需要处理数据库。

- **Deployment、Service 模版保存前检查格式，写错了不能保存**（社区版、企业版）：以前 YAML 写错、缺 `kind`、`kind` 写成别的类型都能保存，到部署时才失败。现在文件模版、步骤管理里步骤自带的内容、流水线模版里覆盖的内容，保存前都会把平台变量换成示例值后解析 YAML，每个文档都要有 `apiVersion`、`kind`、`metadata.name`，并且至少有一个文档的 `kind` 和模版类型一致（Deployment 模版里要有 `Deployment`，Service 模版里要有 `Service`）。用 `---` 分隔的多文档照常可用，空文档跳过，详见[使用文档 6.3](USAGE.md#63-文件模版)。
  - 这类问题是**硬错误**：检查面板显示行号和原因，再点「确认」也不能跳过。原来的 `${变量}` 写法提示不变，仍可再点一次「确认」照样保存。
  - 后端同样校验：`POST /api/pipeline-template/create`、`PUT /api/pipeline-template/{id}`，以及步骤定义保存时 `contentConfig` 里的 `deploymentTemplateContent`、`serviceTemplateContent` 有问题时返回 400，原因形如「Deployment 模版内容有误：第 2 行，kind 是 StatefulSet，Deployment 模版应为 Deployment（区分大小写）」。
  - 流水线模版同样校验：`POST /api/pipeline/create`、`PUT /api/pipeline/{id}` 里每个步骤 `parameters` 中覆盖的 `dockerfileContent`、`deploymentTemplateContent`、`serviceTemplateContent` 有问题时返回 400，原因前面带上步骤位置，形如「第 2 个步骤「渲染模版」的 Deployment 模版内容有误：第 2 行，…」。
  - 直接调接口保存模版、步骤定义、流水线的脚本要先改好内容。
  - `POST /api/pipeline-template/check-variables` 的返回新增 `errors`（`[{line, message}]`，`line` 可能为空）和 `blocked`（有 `errors` 时为 true）；`passed` 现在要求变量写法和格式都没有问题。原有字段不变。
  - **已有的模版不受影响**：只在新建、编辑保存时检查，不改库里的数据，没有数据库迁移。已有的模版如果格式有问题，下次编辑保存时会被拦下，按提示改好即可。内置的默认模版能通过检查。
  - 回退换回旧镜像即可。
- **Dockerfile 模版保存前检查第一条指令，不是 FROM 不能保存**（社区版、企业版）：去掉注释、空行和 `ARG` 后，第一条指令必须是 `FROM`，且 `FROM` 后面写了基础镜像；以前缺 `FROM` 也能保存，到 docker build 时才失败。和上一条一样是硬错误，文件模版保存接口、步骤定义保存时 `contentConfig.dockerfileContent`、流水线保存时步骤 `parameters.dockerfileContent` 有问题时返回 400（「Dockerfile 模版内容有误：第 1 行，第一条指令应为 FROM……」），`check-variables` 在 `errors` 里返回。`ARG` 写在 `FROM` 前面、`# syntax=`、`# escape=` 等写法照常可用。已有的模版不受影响，没有数据库迁移，回退换回旧镜像即可。
- **步骤命令里的 `${变量}` 保存前检查**（社区版、企业版）：步骤管理的构建命令、docker build 命令、docker push 命令、额外部署脚本、清理命令，以及流水线模版里覆盖的构建命令，下方加了「检查变量」，保存时自动检查，和 Dockerfile / K8s 模版内容框是同一套交互：有问题第一次「确定」不保存、列出问题，再点一次按原样保存。变量清单按各命令执行时实际替换的来定（构建命令和模版相同；docker build 命令只认镜像相关的 11 个；docker push 命令只认 `${image}` / `${imageFullName}`；额外部署脚本、清理命令不替换任何平台变量），`$X`、`$(cmd)`、全大写的 `${X}` 等 shell 写法列为「原样保留」，不算问题。详见使用文档「6.1 步骤管理」。
  - 只是页面上的软提示，**后端保存接口不拦**，库里已有的步骤照常运行，没有数据库迁移。
  - 接口 `POST /api/pipeline-template/check-variables` 的 `type` 新增 `build-command`、`docker-build-command`、`docker-push-command`、`deploy-script`、`clean-command`，返回结构不变；原有的 `dockerfile` / `deployment` / `service` 行为不变。
  - 回退换回旧镜像即可。

## 1.1.15（2026-12-04）

本版有两项界面调整（菜单改名、拆分，表头折行修复），只改前端，**没有数据库迁移**，接口和权限不变。

**回退到 1.1.14**：换回 1.1.14 镜像即可，不需要处理数据库。

- **菜单调整：「流水线配置」改名「CI/CD 配置」，「视图管理」拆成侧栏一级菜单**（只改前端，没有数据库迁移，接口和权限不变）：
  - 「系统设置」分组第一项改叫「CI/CD 配置」（英文 CI/CD Config），地址仍是 `/pipeline-config`，页签只剩步骤管理、流水线模版、文件模版三个。
  - 「视图管理」原是该页第 4 个页签，现在是侧栏一级菜单，紧跟在「用户管理」后面（装了企业版时排在「操作审计」后面），地址 `/pipeline-views`，需要的权限仍是 `pipeline_config:manage`。
  - 旧书签 `/pipeline-config#pipeline-view` 自动跳到 `/pipeline-views`；`/system` 仍重定向到 `/pipeline-config`。
  - 权限名称（「流水线配置」`pipeline_config:manage`）和操作审计里的模块名「流水线配置」没改：前者是数据库里的权限记录，后者已写进历史审计记录，改了会和旧记录对不上。
  - 回退换回旧镜像即可。
- **列表表头不再把中文表头从中间拆成两行**（修 1.1.12 起的回归，只改样式）：单行省略列（`col-truncate`）的表头为了让英文长表头不撑宽表格，允许换行，但连中文表头也会被列的最小宽度挤成两行，例如企业版上线任务列表的「上线模块」。现在只在词与词之间换行（`word-break: keep-all`），中文表头整体保持一行，英文长表头（如节点表的 Remote working directory）仍可在空格处换行。

## 1.1.14（2026-12-04）

本版只有企业版的修复（上线任务里同一服务只能出现一次），**社区版行为不变，没有数据库迁移**。

**回退到 1.1.13**：换回 1.1.13 镜像即可，不需要处理数据库。

## 1.1.13（2026-12-04）

**本版有 1 个数据库迁移：V12**，在 `deploy_task` 表加一列 `rollback_of_task_id`（bigint，可空）和索引 `idx_deploy_task_rollback_of`。启动时由 Flyway 自动执行（关闭了自动迁移的，先执行 `bash scripts/database/migrate.sh`），可以重复执行（列和索引已存在时跳过）。只加列和索引，不删表、不删列；只有企业版写这一列，社区版一直为空。

**回退到 1.1.12**：可以直接换回 1.1.12 镜像，**回退前不需要处理数据库**。

- 1.1.12 不读这一列，多一列不影响运行。Flyway 不会回滚 V12；1.1.12 启动时把它当作「未来版本」跳过，不会报错；之后再升级到 1.1.13 也不会重复执行。
- 回退后，本版的行为变化一起回到 1.1.12 的样子：扩展创建的流水线 Job 又不能在流水线视图回滚。
- 想连库结构一起还原，只能恢复升级前的数据库备份。如果手工删了 V12 加的列和索引，之后不要直接再升级到 1.1.13：迁移记录还在，不会重新加列，要先把列加回去。

- **扩展创建的流水线 Job 也能在流水线视图回滚**（只影响装了企业版等扩展的部署，社区版没有这类 Job，行为不变）：
  - 以前 `deployTaskId` 非空的 Job 一律不能回滚：列表的 `rollbackable` 固定为 `false`，`POST /api/pipeline-run/{jobId}/rollback` 直接返回 400「该任务由上线任务创建，请在上线任务里处理」。
  - 现在和普通 Job 一样按 `ProdDeployPolicy`（`Trigger.ROLLBACK`）判断，打开回滚弹窗（`GET .../rollback-candidates`）和提交给出同一个原因。
  - 回滚新建的记录不带 `deployTaskId`，`build_parameters` 里去掉 `deployTaskId`、`deploySequence`，加 `rollbackOfManagedTaskId`（原 Job 的 `deployTaskId`）。`onRollbackStarted`、`onJobFinished` 照常回调，但这条记录的 `deployTaskId` 为空，扩展按「不归自己管」处理即可（企业版上线任务就是这样，不会因此改任务状态）。
  - 前端文案 `pipeline.rollback.managed` 已删除。
  - 没有数据库迁移，回退换回旧镜像即可。

- **数据库迁移 V12：`deploy_task` 表新增一列 `rollback_of_task_id`**（bigint，可空，带索引 `idx_deploy_task_rollback_of`），启动时由 Flyway 自动执行（关闭了自动迁移的，先执行 `bash scripts/database/migrate.sh`），可重复执行（列和索引已存在时跳过）：
  - 只有企业版写这一列（上线任务「回滚」生成的新任务记下原任务 ID），社区版一直为空，行为不变。
  - 回退换回旧镜像即可，**回退前不需要处理数据库**：旧版不读这一列；Flyway 不会回滚 V12，旧版启动时把它当作「未来版本」跳过。要彻底删掉时自行执行 `ALTER TABLE deploy_task DROP INDEX idx_deploy_task_rollback_of, DROP COLUMN rollback_of_task_id`；删了之后不要直接再升级到本版（迁移记录还在，不会重新加列），要先把列加回去。

- **流水线回滚的「历史成功镜像」查询抽成公共组件 `RollbackHistoryQuery`**（`com.opsflow.service.impl.pipeline`）：流水线回滚候选和扩展找「上一个版本」共用同一套取数规则（同服务 + 同环境、部署成功、有镜像，按创建时间倒序，最多看最近 50 条；可选只看早于某个时间的记录）。流水线回滚的行为不变。

## 1.1.12（2026-12-04）

**本版有 3 个数据库迁移：V9、V10、V11**，启动时由 Flyway 自动执行（关闭了自动迁移的，先执行 `bash scripts/database/migrate.sh`）。三个迁移都只加列或改文案，不删表、不删列：

- **V9**：`user` 表新增一列 `credential_version`（int，默认 0），启动时由 Flyway 自动执行，可重复执行（列已存在时跳过）。回退可以直接换回 1.1.11 镜像，**回退前不需要处理数据库**：旧版不读这一列，多一列不影响运行；Flyway 不会回滚 V9，再次升级时也不会重复执行。
- **V10**：`build_job` 表新增一列 `superseded_at`（datetime，可空），启动时由 Flyway 自动执行，可重复执行（列已存在时跳过）。只有企业版的上线任务会写这一列（解锁时作废解锁前的 CD 模块），社区版和普通流水线 Job 一直为空，行为不变；Job 列表接口返回的每一项多了 `superseded` 字段（社区版恒为 `false`）。回退换回旧镜像即可，**回退前不需要处理数据库**：旧版不读这一列；要彻底删掉时自行执行 `ALTER TABLE build_job DROP COLUMN superseded_at`。
- **V11**：权限 `credential:manage` 的名称「凭据与组件」改为「凭据与集成」，`pipeline:run:prod` 的描述里「商业版」改为「企业版」；只改仍是初始值的行，管理员改过的不动。恢复原文的 SQL 见下面「界面术语与标点统一」。

**新配置 `OPSFLOW_TRUSTED_PROXIES`**（配置项 `opsflow.security.trusted-proxies`）：审计日志只信任这些地址传来的 `X-Forwarded-For` / `X-Real-IP`，默认是本机和内网网段。OpsFlow 前面的反向代理是公网地址时需要设置，见下面「升级前必看」和「审计日志的客户端 IP 不能再被转发头伪造」。

**回退到 1.1.11**：可以直接换回 1.1.11 镜像，**回退前不需要处理数据库**。

- 迁移只增不删：V9、V10 加的列旧版不读（V9 的列有默认值，旧版新建用户不受影响），V11 只改文案，旧版照常运行。Flyway 不会回滚这三个迁移；1.1.11 启动时把库里比自己新的迁移记录当作「未来版本」跳过，不会报错；之后再升级到 1.1.12 也不会重复执行。
- 回退后，本版的安全修复和行为变化一起回到 1.1.11 的样子（例如改密码后其他会话不再失效、删除资源不再检查引用），新配置 `OPSFLOW_TRUSTED_PROXIES` 旧版会忽略。
- 想连库结构一起还原，只能恢复升级前的数据库备份。如果手工删了 V9、V10 加的列（例如下面提到的 `DROP COLUMN`），之后不要直接再升级到 1.1.12：迁移记录还在，不会重新加列，要先把列加回去。

> **升级前必看：**
> - **Git 组件凭据只发给与组件地址一致的主机**：拉代码和拉分支时，只有仓库地址的主机和端口与 Git 组件地址一致，才附带该组件的 Token 或账号密码。以前地址对不上时仍会附带凭据，没绑定组件的服务还会用「最新创建的 Git 组件」的凭据。升级后，仓库地址与组件地址写法不同的服务（如组件写 IP、仓库写域名，或端口不同），**私有仓库会拉取失败**。在页面上选择 Git 组件建的服务，仓库地址由组件地址拼出，不受影响。升级前可以用下面的只读 SQL 找出需要确认的服务。
> - **拉分支接口 `GET /api/service/git/refs`、`POST /api/service/git/refs/batch` 改为按服务查询**：页面不调用这两个接口，不受影响；直接调接口的脚本要改参数。`GET` 改传 `serviceId`；仍按 `gitRepo` 查的要同时传 `componentId`、账号要有 `service:manage`，且仓库地址要与组件地址一致，否则返回 400。批量接口每一项必须传 `serviceId`，只传 `gitRepo` 的旧格式返回 400。
> - **只能授予、管理不超过自己权限范围的角色和账号**：只持有「用户管理」「角色管理」「系统配置」等权限、没有「全部权限 `*`」的人，以前可以给自己加「管理员」角色、改管理员的密码、往自己的角色里加 `*`，现在这些操作返回 403。把这几项权限下放给别人的，升级后下放出去的管理员能做的事会变少，细节见下面「授予角色和管理账号限制在自己的权限范围内」。默认数据里只有「管理员」「运维」两个角色带这些权限，它们都持有 `*`，不受影响。
> - **`GET /api/build/{jobId}`、`GET /api/build/jobs` 按视图（环境）隔离**：没有某个环境视图授权的账号，调这两个接口查不到该环境的构建（返回 400 或结果变少）。页面不调用，不受影响；直接调接口的脚本请确认账号有对应视图。
> - **Git 仓库地址只接受 http(s)、ssh 和 git@host:path**：库里已存的 `file://`、本地路径等地址，升级后拉分支、跑流水线会失败。升级前用下面「Git 仓库地址只接受…」里的只读 SQL 自查并改正。
> - **审计日志的客户端 IP 只信任内网代理传来的转发头**：OpsFlow 前面的反向代理是公网地址（如云负载均衡从公网回源）时，升级后审计 IP 会记成代理地址，需要设置新配置 `OPSFLOW_TRUSTED_PROXIES`。代理在本机、Docker 网络或内网里的不用改。详见下面「审计日志的客户端 IP 不能再被转发头伪造」。
> - **删除前检查引用，引用了已删资源的流水线改为失败**：被引用的步骤定义、Dockerfile / Deployment / Service 模版、构建 / 部署节点、环境、Git 组件、跑过任务的服务不能再删除；节点已删的流水线不再改在平台本机执行，Git 组件已删的服务拉代码直接失败。升级前已经删掉、但仍被流水线引用的资源，升级后运行这些流水线会直接失败（以前是悄悄跳过、照样显示成功）。升级前用下面「删除前检查引用」各条里的只读 SQL 自查并修好。
> - **流水线模版禁用后，已有任务不能再 Run，推送也不再触发构建**：以前禁用只挡新建、编辑和回滚。仍在用禁用模版跑任务的，升级前先启用模版或给任务换模版，可以用下面「流水线模版禁用后已有任务也不能再构建」里的只读 SQL 查出开着推送构建的任务。
> - **生产环境的命名空间不能再和其他环境共用**：同一集群的同一命名空间，只要有一边是生产环境，新建、编辑环境时就会被拦下。已有的这类配置照常运行，下次编辑保存时才会被拦。升级前用下面「同一集群的同一命名空间…」里的只读 SQL 自查。

- **Git 组件凭据只发给与组件地址一致的主机**：
  - 拉代码（流水线「拉取代码」步骤）、拉分支 / Tag（GitLab API、`git ls-remote`）共用同一条规则：
    - 服务绑定了 Git 组件：组件必须启用、类型是 GitLab 或 GitHub，且仓库地址与组件地址一致，才附带它的凭据；不满足时不带凭据，也不再换用别的组件。
    - 服务没绑定 Git 组件（旧接口直接填仓库地址建的服务）：在启用的 GitLab / GitHub 组件里，按 ID 从小到大找第一个地址一致的；找不到就不带凭据。以前是直接用最新创建的那个组件。
    - 「一致」指主机相同、端口相同（不写端口按 http 80 / https 443 算）；SSH 地址（`git@host:path`）只比较主机。没填地址的 GitHub 组件按 `https://github.com` 算；判断是不是 GitHub 改为主机精确等于 `github.com`，`github.com.example.org` 这类地址不再当成 GitHub。
  - 不带凭据时：公开仓库照常拉取；私有仓库拉取失败。拉代码的阶段日志会多一行「凭据：未附带 Git 组件凭据（…）」，加载分支失败的提示也会写明这一点。
  - 修复办法：到服务管理里重新选择 Git 组件，或把组件地址改成与仓库地址一致的写法。
  - 升级前自查（只读，列出可能受影响的服务，需对照组件地址人工确认；这条 SQL 只做粗筛，端口省略、大小写等以实际判断为准）：

    ```sql
    SELECT s.id, s.name, s.git_repo, s.component_id, c.type AS component_type, c.url AS component_url
    FROM service s
    LEFT JOIN component c ON c.id = s.component_id
    WHERE s.git_repo LIKE 'http%'
      AND (s.component_id IS NULL OR c.id IS NULL OR c.status <> 1
           OR s.git_repo NOT LIKE CONCAT(TRIM(TRAILING '/' FROM c.url), '/%'))
    ORDER BY s.id DESC
    LIMIT 200;
    ```
  - 没有数据库迁移。回退换回旧镜像即可。

- **拉分支接口按服务查询，并校验项目**：
  - 以前这两个接口只要有 `service:view`、`pipeline:view` 或 `pipeline:run` 之一，就能拿任意仓库地址去查，不校验项目，也不校验仓库是否属于某个 Git 组件。
  - `GET /api/service/git/refs`：
    - 传 `serviceId`（推荐）：校验当前用户能查看该服务所属项目，仓库地址和 Git 组件取自服务，忽略请求里的 `gitRepo`、`componentId`。与页面选分支用的 `GET /api/build/service/{serviceId}/branches` 结果相同。
    - 只传 `gitRepo`（新建、编辑服务时预览）：必须同时传 `componentId`，账号要有 `service:manage`，且仓库地址与该组件地址一致（规则同上一条），否则返回 400，不发出任何请求。
    - 都不传返回 400「请传 serviceId」。
  - `POST /api/service/git/refs/batch`：请求体 `queries[]` 每一项必须带 `serviceId`（`type` 可选，默认 `branch`），有一项只带 `gitRepo` 就整体返回 400。当前用户看不到的服务、已删除的服务不返回，不整体报错。返回值的键由「仓库地址|类型」改为「`serviceId`|`branch` 或 `tag`」，例如 `{"12|branch":["main","dev"]}`。
  - 页面不调用这两个接口，不受影响。没有数据库迁移，回退换回旧镜像即可。

- **授予角色和管理账号限制在自己的权限范围内**（社区版、企业版）：
  - 持有 `*` 的人不受限制，行为不变。
  - 其他人给用户新加角色（`POST /api/user/create`、`PUT /api/user/{id}` 的 `roleIds`）时，该角色的全部权限都必须是自己已有的。**只持有 `user:manage` 的人，现在要同时拥有目标角色的全部权限才能授予它**，例如要发「只读用户」，自己的角色里也要有「只读用户」的那些权限。
  - **下放的管理员不能再管理权限比自己高的账号**：`PUT` / `DELETE /api/user/{id}`（含改密码、改来源、绑定飞书 / 钉钉 / 企业微信账号）和 `POST /api/user/{id}/two-factor/reset` 要求对方当前的全部权限都是自己已有的。改自己的资料不受这条限制。
  - `POST /api/role/create`、`PUT` / `DELETE /api/role/{id}`：角色里新的和原有的权限都必须是自己已有的。
  - `PUT /api/ldap/config` 修改「首次登录默认角色」时，只能选不超过自己权限范围的角色；默认角色没变时不检查。已经保存的默认角色不会因为升级而失效，请自行确认它是你期望的角色。
  - `POST /api/permission/create`、`PUT` / `DELETE /api/permission/{id}` 由要求 `permission:manage` 改为要求 `*`；查看权限列表不变。
  - 目标角色和账号的权限按角色里配置的全部权限计算，已停用的权限也算在内；自己的权限按当前有效的计算。
  - 超出范围时返回 403，`message` 写明缺少哪些权限，例如 `不能授予超出自己权限范围的角色「开发者」：缺少「运行流水线」权限`。`GET /api/role/list` 的每个角色多一个只读字段 `grantable`，表示当前用户能否授予它，界面据此把不能授予的角色显示为灰色。
  - 历史数据不改动，已经分配出去的角色不会被收回。想确认以前有没有人借这个问题给自己提过权，可以用下面两条只读 SQL 自查，发现异常后在「用户管理」里手工调整：
    ```sql
    -- 1) 不含 * 却带了用户 / 角色 / 权限 / 系统配置管理权限的角色
    SELECT r.id, r.code, r.name, GROUP_CONCAT(p.code) AS perms
    FROM role r JOIN role_permission rp ON rp.role_id = r.id JOIN permission p ON p.id = rp.permission_id
    WHERE r.id NOT IN (SELECT rp2.role_id FROM role_permission rp2 JOIN permission p2 ON p2.id = rp2.permission_id WHERE p2.code = '*')
      AND p.code IN ('user:manage', 'role:manage', 'permission:manage', 'system:config')
    GROUP BY r.id LIMIT 100;
    -- 2) 最近修改用户、角色的操作记录（两个版本都会写入 audit_log）
    SELECT id, username, action, path, target_id, create_time FROM audit_log
    WHERE (path LIKE '/api/user/%' OR path LIKE '/api/role/%') AND http_method IN ('POST', 'PUT')
    ORDER BY id DESC LIMIT 200;
    ```
  - 没有数据库迁移，回退换回 1.1.11 镜像即可恢复旧行为。
- **阶段日志弹窗的标题不再执行步骤名称里的 HTML**（安全修复，社区版、企业版）：
  - 以前在流水线视图点阶段卡片查看日志时，弹窗标题直接把步骤名称当 HTML 显示。有「流水线配置管理」（`pipeline_config:manage`）权限的人可以在步骤定义的名称里写入脚本，打开该阶段日志的其他人（包括管理员）的浏览器会执行它。
  - 现在标题里的步骤名称按原文显示。列表和阶段卡片上的名称原来就已转义，不受影响。
  - 不涉及接口、配置和数据，回退换回 1.1.11 镜像即可。想确认是否有人利用过，可以用只读 SQL 查名称里带尖括号的步骤定义：`SELECT id, name FROM pipeline_step_def WHERE name LIKE '%<%' LIMIT 100;`

- **`GET /api/build/{jobId}`、`GET /api/build/jobs` 按视图（环境）隔离**（社区版、企业版）：
  - 以前这两个接口只按项目过滤，不看流水线视图授权：没被分配某个环境视图的人，也能查到该环境的构建状态和构建列表。工作视图页面一直按视图隔离，这两个接口漏了。
  - 现在规则与工作视图相同：
    - `GET /api/build/{jobId}`：看不到任务所在环境时返回 400「无权访问该环境的流水线任务」。
    - `GET /api/build/jobs?envId=`：传了看不到的 `envId` 返回 400；不传时只返回可访问环境的构建，一个环境都没有授权时返回空列表。
  - 页面不调用这两个接口，不受影响；直接调接口的脚本拿到的结果可能变少。能管理全部视图的账号不受影响。
  - 没有数据库迁移，回退换回旧镜像即可。

- **Pod 日志、事件按 Deployment 选择器判断归属**（社区版、企业版）：
  - 工作视图「实例」里查看 Pod 日志、事件时，以前只检查 Pod 名是否以「本服务 Deployment 名-」开头。同命名空间里名字有包含关系的服务（如 `api` 和 `api-admin`），可以借 `api` 的流水线任务看 `api-admin` 的 Pod 日志。
  - 现在先读取本服务 Deployment 的 `spec.selector.matchLabels`，确认该 Pod 被这个选择器选中才返回日志或事件，否则返回 400「Pod 不属于当前服务」；Deployment 没有 matchLabels 时也拒绝。仍在同一次远程调用里完成，不增加往返。
  - 本服务的 Pod 不受影响。执行 kubectl 的账号需要能 `get deployment` 和 `get pods`，「实例」列表本来就要求这两项权限。
  - 没有数据库迁移，回退换回旧镜像即可。

- **Git 仓库地址只接受 http(s)、ssh 和 git@host:path**（社区版、企业版）：
  - 以前不选 Git 组件、直接填仓库地址建服务时，地址原样保存，不检查格式。以 `-` 开头的地址会被 git 当成参数（例如 `--upload-pack=<命令>`，平台从源码目录运行时能执行命令）；`file://` 和本地路径能列出、拉取平台机或构建节点上别的仓库，包括别的项目的代码。
  - 现在：
    - 保存服务（`POST /api/service/create`、`PUT /api/service/{id}`）时，仓库地址只接受 `http://`、`https://`、`ssh://` 和 `user@host:path`（如 `git@git.example.com:group/app.git`），其他格式返回 400「仓库地址只支持 http(s)://、ssh:// 或 git@host:path 格式」。以 `-` 开头、含 `::`（如 `ext::`）、含空白或换行的地址一律拒绝。选择 Git 组件建的服务，地址由组件地址拼出，不受影响。
    - 拉分支、拉代码时再检查一次：库里已存的不合规地址，加载分支失败并返回同样的提示，流水线「拉取代码」阶段直接失败并写明原因。
    - 拉分支用的 `git ls-remote` 和拉代码用的 `git clone`、`git remote set-url` 在仓库地址前加 `--`；`ls-remote` 显式禁用 file 协议，并在系统临时目录下执行，不再继承平台进程的工作目录。
  - **已有不合规地址的服务怎么处理**：升级后这些服务拉分支、跑流水线会失败。升级前用下面的只读 SQL 找出来，到「服务管理」里改成 http(s) 或 SSH 地址，或改为选择 Git 组件。确实在用本地路径做仓库的（例如构建节点上的镜像仓库），需要改成通过 http(s) 或 SSH 访问的地址。
    ```sql
    SELECT id, name, git_repo, component_id FROM service
    WHERE git_repo IS NOT NULL AND git_repo <> ''
      AND git_repo NOT LIKE 'http://%' AND git_repo NOT LIKE 'https://%'
      AND git_repo NOT LIKE 'ssh://%' AND git_repo NOT LIKE '%@%:%'
    ORDER BY id DESC LIMIT 200;
    ```
    这条 SQL 只做粗筛，以 `-` 开头、含空白或 `::` 的地址也可能被 `LIKE` 漏掉，以升级后页面上的提示为准。
  - 没有数据库迁移，回退换回旧镜像即可。

- **登录锁定不能再被绕过；修改密码时旧密码连错也会锁定**（社区版、企业版）：
  - 以前登录失败记录满 10000 条时会整表清空，用大量随机用户名各失败一次，就能把正在锁定的账号解开；现在满了以后只淘汰没在锁定期内、最久没失败过的记录，锁定中的账号不受影响。
  - 以前用 `ädmin`、全角 `ａｄｍｉｎ` 这类写法登录，数据库会匹配到 `admin`，但失败次数记在输入的写法名下，每种写法各有 5 次机会；现在查到账号后按账号本身的用户名计数，各种写法共用同一份次数。查不到账号时仍按输入计数。
  - 修改密码（`POST /api/auth/change-password`）时旧密码输错，以前只提示「旧密码不正确」，可以无限次尝试；现在每次输错都计入该账号的登录失败次数，同一会话里连错 5 次会作废当前会话，提示「旧密码连续输错次数过多，请重新登录」；账号锁定期间也不能改密码。提示文案变为「旧密码不正确，还可以再试 N 次」。
  - 盗用会话的人可以故意输错旧密码让账号锁定 15 分钟，这和在登录页连续输错的效果一样，没有扩大影响。
  - 没有数据库迁移，回退换回旧镜像即可。

- **改密码、重置密码、重置或解绑两步验证后，其他会话立即失效**：以前这些操作后，别处已经登录的会话（例如被盗的会话、忘了退出的电脑）仍然有效，直到超时。现在：
  - 本人修改密码、解除两步验证、更换验证器：本人其他会话失效，当前会话保持登录；首次绑定验证器不影响。
  - 管理员重置他人密码（编辑用户时填了新密码）、重置两步验证：被操作账号的所有会话失效。只改姓名、邮箱、角色、状态等不影响会话（停用、删除账号本来就会让会话失效）。
  - 失效的会话再调接口返回 401 `{"message":"登录凭证已变更，请重新登录"}`，页面会回到登录页；`GET /api/auth/user` 返回 `authenticated: false`。
  - 升级前已登录的会话不受影响，不用重新登录。
  - 数据库迁移 V9：`user` 表新增 `credential_version` 列，见本节开头。回退换回旧镜像即可，回退前不用处理这一列；回退后这项保护随之失效。

- **本地、LDAP 账号用单点登录时也要输入动态码（企业版）**：以前飞书、企业微信、钉钉单点登录直接登录，不看两步验证策略，开了「全员强制」也能绕过动态码。现在来源是本地或 LDAP 的账号（用户列表「来源」列）单点登录时，和账号密码登录一样：
  - 已绑定验证器（策略为「用户自愿开启」或「全员强制」）：平台确认身份后跳回登录页 `/index.html?two_factor=1`，输入动态码或恢复码后才登录；
  - 策略为「全员强制」且还没绑定：登录后先绑定验证器；
  - 来源是飞书、企业微信、钉钉的账号、以及策略为「关闭」时，行为不变。
  - 新增接口 `GET /api/auth/two-factor/pending`（免登录、只读）：登录页用它取待验证的用户名，有待验证状态时返回 `{"success":true,"username":"…"}`，否则返回 `{"success":false,"code":"two_factor.expired"}`。
  - 社区版没有单点登录，行为不变（只是登录代码内部重构）。没有数据库迁移、没有新配置；回退换回旧镜像即可（回退后单点登录又不要求动态码）。

- **「全部权限 `*`」不能再删除、停用或改代码**：以前持有 `*` 的人可以在权限管理里删掉 `*`、把它停用或改成别的代码，所有管理员随之失去权限，系统里可能不再有人能管理。现在这三种操作返回 400（「内置的「全部权限 *」不能删除」等），改名称、描述、上级照常可以；权限列表里 `*` 的「删除」按钮置灰，编辑时代码只读、状态不可改。
  - 删除其他权限码时，各角色里对它的引用（`role_permission`）一并删除。以前会留下指向已删除权限的记录，不影响功能。已有的残留记录不自动清理，可以用下面的只读 SQL 查看：

    ```sql
    SELECT rp.* FROM role_permission rp LEFT JOIN permission p ON p.id = rp.permission_id WHERE p.id IS NULL LIMIT 100;
    ```
  - 没有数据库迁移、没有新配置；回退换回旧镜像即可（回退后 `*` 又能被删除）。

- **用户、角色列表里不能删除的行，「删除」按钮置灰**：自己正在登录的账号、内置的「管理员」角色（`ADMIN`）以前也显示可点的「删除」，点了才提示后端拒绝的原因。现在按钮置灰，鼠标悬停显示「不能删除自己的账号」「内置管理员角色不能删除」。只改页面，接口不变；回退换回旧镜像即可。

- **LDAP「首次登录默认角色」选了含「全部权限 `*`」的角色时提示风险**：以前选「管理员」等含 `*` 的角色没有任何提示，保存后所有 LDAP 用户首次登录都会成为管理员。现在选中时下拉框下方红字提示，保存前再确认一次；自己不能授予的角色在下拉框里置灰（已保存的当前值仍可显示）。只改页面，接口不变；回退换回旧镜像即可。

- **审计日志的客户端 IP 不能再被转发头伪造**：以前只要请求带了 `X-Forwarded-For`（或 `X-Real-IP`）就记录其中最左边的地址，直连 OpsFlow 的客户端可以随便填一个 IP。现在只有连接地址属于可信代理网段时才看转发头，`X-Forwarded-For` 从右往左跳过可信地址、取第一个不可信的。
  - 新配置项 `opsflow.security.trusted-proxies`（环境变量 `OPSFLOW_TRUSTED_PROXIES`，逗号分隔的 IP 或 CIDR），默认 `127.0.0.0/8,::1/128,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16,fc00::/7`（本机和内网）。说明见 [部署文档「反向代理示例」](deployment/DEPLOYMENT.md#反向代理示例nginx)。
  - **需要处理的部署**：OpsFlow 前面的代理是公网地址（如云负载均衡从公网回源）时，升级后审计 IP 会都记成代理地址，需要把代理网段设进 `OPSFLOW_TRUSTED_PROXIES`。代理在本机、Docker 网络或内网里的不用改。设成空串表示不信任任何代理；设成 `0.0.0.0/0,::/0` 恢复旧行为。
  - 只影响审计日志记录的 IP，不影响登录、鉴权等功能。没有数据库迁移；回退换回旧镜像即可，多出的环境变量旧版会忽略。

- **生产部署策略扩展点新增回滚触发方式**（社区版行为不变）：`ProdDeployPolicy.Trigger` 新增枚举值 `ROLLBACK`，流水线回滚（列出历史版本、提交回滚）时会以它调用 `checkDirectDeploy`。社区版默认策略对 `ROLLBACK` 直接放行，生产回滚仍由 `pipeline:rollback` 权限和二次确认控制，行为不变。自己实现了 `ProdDeployPolicy` 的，`switch (trigger)` 如果没有 `default` 分支需要补上 `ROLLBACK` 的处理；不处理时等同放行。没有数据库迁移，回退换回旧镜像即可。

- **排队的流水线任务开始执行时不再被误判失败**（社区版、企业版）：
  - 以前并发满了排队的任务，排了 30 秒以上，在出队、执行线程还没接管的一瞬间刷新列表或详情，可能被判成「流水线已创建但未实际执行」标为失败：发出失败通知，上线任务的 CD 模块会让任务变成「失败」；随后执行线程又把它改回执行中继续跑，出现「先通知失败、后又成功」的矛盾结果。
  - 现在：已交给调度器（排队中或刚出队）、执行线程还没接管的任务不做这项判断；已经在执行的任务仍按 10 分钟没有状态更新回收，服务重启后遗留的任务仍会被回收。执行线程拿到已经是失败或成功的任务时直接跳过，不再改回执行中。
  - 接口和页面不变，没有数据库迁移；回退换回旧镜像即可。

- **回滚弹窗取不到任务信息时不能继续回滚**（社区版、企业版）：
  - 以前打开工作视图的「回滚」弹窗时，任务详情接口失败也照常列出可回滚的版本；这时页面不知道是生产环境，不显示「确认这是生产环境回滚」的勾选框，而请求里总是带 `confirmed: true`，生产环境的二次确认被跳过。
  - 现在任务详情取不到时，弹窗只提示「取不到任务信息…请稍后重新打开」，不能继续。`POST /api/pipeline-run/{jobId}/rollback` 的 `confirmed` 只在生产环境勾选了确认框时为 `true`，其他环境为 `false`（后端对非生产环境不看这个字段，行为不变）。
  - 只改页面，接口不变，回退换回旧镜像即可。

- **删除前检查引用：步骤定义**（社区版、企业版）：
  - 以前被流水线模版引用的步骤定义可以直接删除，之后这些流水线运行时会悄悄少掉这一步（例如部署），任务照样显示成功、发成功通知，阶段视图里也看不出少了一步。
  - 现在：
    - 删除步骤定义（`DELETE /api/pipeline-step-def/{id}`）时，只要还有流水线模版引用它（模版里停用的步骤也算），就返回 400，`message` 列出引用它的模版名，例如 `该步骤定义仍被 2 条流水线模版引用：backend-ci、lib-ci。请先在这些模版里移除或替换该步骤；不再使用可改为禁用`。名字最多列 5 个。
    - 运行流水线时找不到引用的步骤定义，任务直接失败，失败原因为「流水线第 N 步引用的步骤定义（ID x）已被删除，请在流水线模版里移除或替换该步骤」。
  - **升级前已经删掉的步骤定义**：引用它们的流水线升级后会失败。升级前用下面的只读 SQL 找出来（需要 MySQL 8.0；报 `Invalid JSON text` 时先用 `SELECT id, name FROM pipeline WHERE steps_config IS NOT NULL AND NOT JSON_VALID(steps_config) LIMIT 100;` 找出配置损坏的模版），到「流水线管理」里移除或替换这些步骤：

    ```sql
    SELECT p.id, p.name, s.step_order, s.step_def_id
    FROM pipeline p,
         JSON_TABLE(p.steps_config, '$[*]' COLUMNS (
             step_order  INT    PATH '$.order',
             step_def_id BIGINT PATH '$.stepTemplateId')) s
    LEFT JOIN pipeline_step_def d ON d.id = s.step_def_id
    WHERE s.step_def_id IS NOT NULL AND d.id IS NULL
    LIMIT 1000;
    ```
  - 没有数据库迁移，回退换回旧镜像即可（回退后又会悄悄跳过）。

- **删除前检查引用：Dockerfile / Deployment / Service 模版**（社区版、企业版）：
  - 以前被步骤引用的模版可以直接删除，之后构建不报错：步骤定义里存有保存时带入的模版正文的，悄悄继续用这份旧正文（模版管理里后来的修改不再生效）；没有存正文的，「镜像制作」改用代码仓库里已有的 Dockerfile；Service 模版被删时「渲染模版」不再生成 Service，也不提示。
  - 现在：
    - 删除模版（`DELETE /api/pipeline-template/{id}`）时，只要步骤定义选了它，或流水线模版里某一步的差异参数改选了它，就返回 400，`message` 列出引用方，例如 `该模版仍被 1 个步骤定义（后端镜像制作）引用。请先在这些步骤或流水线里改选其他模版；不再使用可改为禁用`。
    - 运行流水线时步骤引用的模版不存在，任务直接失败，失败原因为「Dockerfile 模版（ID x）已被删除，请在步骤「名称」里重新选择模版」。流水线差异参数里直接写了正文（不用模版）的步骤不受影响。
  - **升级前已经删掉的模版**：引用它们的流水线升级后会失败。升级前用下面两条只读 SQL 找出来（需要 MySQL 8.0），到「步骤管理」或「流水线管理」里重新选择模版：

    ```sql
    -- 步骤定义选的模版已删除
    SELECT d.id, d.name, t.k AS template_key, t.tpl_id
    FROM pipeline_step_def d,
         JSON_TABLE(JSON_ARRAY(
             JSON_OBJECT('k', 'dockerfileTemplateId', 'v', JSON_UNQUOTE(JSON_EXTRACT(d.content_config, '$.dockerfileTemplateId'))),
             JSON_OBJECT('k', 'deploymentTemplateId', 'v', JSON_UNQUOTE(JSON_EXTRACT(d.content_config, '$.deploymentTemplateId'))),
             JSON_OBJECT('k', 'serviceTemplateId',    'v', JSON_UNQUOTE(JSON_EXTRACT(d.content_config, '$.serviceTemplateId')))),
           '$[*]' COLUMNS (k VARCHAR(40) PATH '$.k', tpl_id VARCHAR(20) PATH '$.v')) t
    LEFT JOIN pipeline_template pt ON pt.id = t.tpl_id
    WHERE JSON_VALID(d.content_config) AND t.tpl_id REGEXP '^[0-9]+$' AND pt.id IS NULL
    LIMIT 1000;
    -- 流水线差异参数里改选的模版已删除
    SELECT p.id, p.name, s.step_order, s.df_id, s.dep_id, s.svc_id
    FROM pipeline p,
         JSON_TABLE(p.steps_config, '$[*]' COLUMNS (
             step_order INT         PATH '$.order',
             df_id      VARCHAR(20) PATH '$.parameters.dockerfileTemplateId',
             dep_id     VARCHAR(20) PATH '$.parameters.deploymentTemplateId',
             svc_id     VARCHAR(20) PATH '$.parameters.serviceTemplateId')) s
    WHERE (s.df_id  REGEXP '^[0-9]+$' AND NOT EXISTS (SELECT 1 FROM pipeline_template t WHERE t.id = s.df_id))
       OR (s.dep_id REGEXP '^[0-9]+$' AND NOT EXISTS (SELECT 1 FROM pipeline_template t WHERE t.id = s.dep_id))
       OR (s.svc_id REGEXP '^[0-9]+$' AND NOT EXISTS (SELECT 1 FROM pipeline_template t WHERE t.id = s.svc_id))
    LIMIT 1000;
    ```
  - 没有数据库迁移，回退换回旧镜像即可。

- **删除前检查引用：构建 / 部署节点；节点已删时不再改在平台本机执行**（社区版、企业版，安全修复）：
  - 以前被流水线模版用着的节点可以直接删除，之后这些流水线的构建命令、docker、kubectl 会**悄悄在 OpsFlow 所在的机器上执行**（和没配节点一样），用的是平台机的磁盘、docker 和 kubectl 凭证；工作视图「实例」里查 Pod 也会在平台本机跑 kubectl。多个构建节点里第一个已删、其余连不上时，也会选中已删的那个。
  - 现在：
    - 删除节点（`DELETE /api/node/{id}`）时，只要流水线模版的构建节点、部署节点或某一步指定的节点用到它，就返回 400，`message` 列出模版名，例如 `该节点仍被 2 条流水线模版使用（构建节点、部署节点或步骤指定的节点）：ci-build、cd-deploy。请先在这些模版里改选其他节点`。节点没有启用 / 停用开关，只能改选或删除引用。
    - 配置了节点但节点已被删除：该步骤直接失败，失败原因为「构建节点（ID x）已被删除，不会改在平台本机执行；请在流水线模版里重新选择节点」，阶段日志的「执行节点」显示「节点 x（已删除）」；「实例」查询同样报错。
    - 多个构建节点时跳过已删除的，连不上负载时选第一个还存在的节点。
    - 没有配置节点的流水线仍在本机执行，行为不变。
  - **升级前已经删掉的节点**：用到它们的流水线升级后会失败（以前在平台本机执行）。升级前用下面三条只读 SQL 找出来（需要 MySQL 8.0），到「流水线管理」里改选节点：

    ```sql
    -- 构建节点已删除（build_node_ids 为逗号分隔的 ID）
    SELECT p.id, p.name, n.node_id
    FROM pipeline p,
         JSON_TABLE(CONCAT('[', p.build_node_ids, ']'), '$[*]' COLUMNS (node_id BIGINT PATH '$')) n
    LEFT JOIN build_node b ON b.id = n.node_id
    WHERE p.build_node_ids REGEXP '^ *[0-9]+( *, *[0-9]+)* *$' AND b.id IS NULL
    LIMIT 1000;
    -- 部署节点已删除
    SELECT p.id, p.name, p.deploy_node_id
    FROM pipeline p LEFT JOIN build_node b ON b.id = p.deploy_node_id
    WHERE p.deploy_node_id IS NOT NULL AND b.id IS NULL
    LIMIT 1000;
    -- 步骤指定的节点已删除
    SELECT p.id, p.name, s.step_order, s.node_id
    FROM pipeline p,
         JSON_TABLE(p.steps_config, '$[*]' COLUMNS (
             step_order INT         PATH '$.order',
             node_sel   VARCHAR(20) PATH '$.nodeSelection',
             node_id    BIGINT      PATH '$.nodeId')) s
    LEFT JOIN build_node b ON b.id = s.node_id
    WHERE s.node_sel = 'specific' AND s.node_id IS NOT NULL AND b.id IS NULL
    LIMIT 1000;
    ```
  - 没有数据库迁移，回退换回旧镜像即可（回退后节点已删的流水线又会在本机执行）。

- **删除前检查引用：环境；环境已删的任务不能再重建、回滚**（社区版、企业版）：
  - 以前被流水线视图、流水线任务用着的环境可以直接删除，留下悬空的环境 ID：视图和任务列表显示异常；重建、回滚、开启推送自动构建时环境查不到，生产部署策略按「不是生产」放行，先建出一条注定失败的任务。
  - 现在：
    - 删除环境（`DELETE /api/env/{id}`）时，只要还有流水线视图或流水线构建记录（含历史记录）引用它，就返回 400，例如 `该环境仍被 1 个流水线视图、3 条流水线构建记录引用，不能删除；不再使用可改为禁用`。企业版还会检查上线任务的部署环境，见企业版升级说明。不再使用的环境在编辑环境里把状态改为「禁用」。
    - 环境已被删除的任务，重建、回滚（含打开回滚弹窗）、开启推送自动构建都直接返回 400「任务所在的环境（ID x）已被删除，不能再执行；请在现有环境下重新建任务」，不再建出新任务；推送触发时这类任务记在 `skipped` 里。
  - **升级前已经删掉的环境**：留下的视图和任务不会自动清理。可以用下面的只读 SQL 查看，视图到「视图管理」里删除，任务按需删除：

    ```sql
    SELECT v.id, v.name, v.env_id FROM pipeline_view v LEFT JOIN env e ON e.id = v.env_id
    WHERE e.id IS NULL LIMIT 1000;
    SELECT j.env_id, COUNT(*) AS jobs FROM build_job j LEFT JOIN env e ON e.id = j.env_id
    WHERE e.id IS NULL GROUP BY j.env_id LIMIT 1000;
    ```
  - 没有数据库迁移，回退换回旧镜像即可。

- **编辑环境时可以解除集群绑定**（社区版、企业版）：
  - 以前编辑环境把「关联集群」清空后保存，接口返回显示已解绑，但库里的集群没变，刷新后又回来了。
  - 现在清空后保存会真正解除绑定。
  - **直接调接口的注意**：`PUT /api/env/{id}` 请求体**不带 `clusterId`** 也会解除集群绑定（与 `PUT /api/pipeline/{id}` 不带节点字段会清空节点一致）。只想改名称、命名空间等其他字段的脚本，要把原来的 `clusterId` 一起带上。页面每次都提交完整表单，不受影响。
  - 没有数据库迁移，回退换回旧镜像即可（回退后又解不开）。

- **删除前检查引用：组件；服务关联的 Git 组件已删时拉代码直接失败**（社区版、企业版）：
  - 以前被服务关联着的组件可以直接删除。删除后这些服务拉代码时不带凭据继续拉，私有仓库只报看不懂的认证错误。
  - 现在：
    - 删除组件（`DELETE /api/component/{id}`）时，只要还有服务关联它，就返回 400，例如 `该组件仍被 2 个服务用作 Git 组件：order、pay。请先在这些服务里改选其他组件；不再使用可改为禁用`。服务超过 5 个时只列前 5 个名称并写明总数。不再使用的组件在编辑组件里把状态改为「禁用」。
    - 服务关联的组件已被删除时，流水线「拉取代码」阶段直接失败：「服务关联的 Git 组件（ID x）已被删除，请在服务里重新选择组件」。组件只是禁用、类型不符或地址不一致时不变，仍按「不带凭据」拉取（见上面「Git 组件凭据只发给与组件地址一致的主机」）。
  - **升级前已经删掉的组件**：用下面的只读 SQL 找出关联着已删组件的服务，到「服务管理」里重新选择 Git 组件：

    ```sql
    SELECT s.id, s.name, s.git_repo, s.component_id FROM service s
    LEFT JOIN component c ON c.id = s.component_id
    WHERE s.component_id IS NOT NULL AND c.id IS NULL
    ORDER BY s.id DESC LIMIT 1000;
    ```
  - 没有数据库迁移，回退换回旧镜像即可。

- **删除前检查引用：服务；已删服务的遗留任务只有平台管理员能看**（社区版、企业版）：
  - 以前跑过任务的服务可以直接删除。任务列表会过滤掉这些遗留任务，但按任务 ID 查详情、阶段、日志、回滚候选等接口不再校验项目，有菜单权限的人知道任务 ID 就能看、能操作。
  - 现在：
    - 删除服务（`DELETE /api/service/{id}`）时，只要还有流水线构建记录（含历史记录）引用它，就返回 400，例如 `该服务仍被 4 条流水线构建记录引用，不能删除；不再使用可改为禁用`。仍先检查项目操作权限。不再使用的服务在编辑服务里把状态改为「禁用」；**注意禁用目前不会阻止已有的 Job 运行**。
    - 服务已被删除时，按任务 ID 访问的接口只放行平台管理员，其他人返回 400「该任务所属的服务已被删除，仅平台管理员可查看」。服务没有归属项目（历史数据）时仍对所有人开放，不变。
  - **升级前已经删掉的服务**：留下的任务不会自动清理，可以用下面的只读 SQL 查看：

    ```sql
    SELECT j.service_id, COUNT(*) AS jobs, MAX(j.id) AS last_job_id FROM build_job j
    LEFT JOIN service s ON s.id = j.service_id
    WHERE j.service_id IS NOT NULL AND s.id IS NULL
    GROUP BY j.service_id LIMIT 1000;
    ```
  - 没有数据库迁移，回退换回旧镜像即可。

- **环境、服务、节点、步骤定义、模版、组件删除被拒时显示原因**（社区版、企业版）：以前删除接口返回失败时，环境、服务、节点页什么也不提示，步骤定义、模版、组件页只提示「删除失败」。现在统一提示「删除失败: <后端返回的原因>」（例如被流水线引用、不能删除），按错误样式显示。只改页面，接口不变；回退换回旧镜像即可。

- **流水线模版禁用后已有任务也不能再构建**（社区版、企业版）：
  - 以前模版禁用后，新建任务、编辑任务、回滚会被拒，但已有任务点 Run、Git 推送自动构建照常执行，「禁用」对已有任务不起作用。
  - 现在：
    - 点 Run（`POST /api/pipeline-run/{id}/build`）返回 400「Pipeline 模版不存在或已禁用」，不建新的构建记录。模版已被删除（升级前遗留）时同样返回 400，以前会建出一条「Pipeline 模板不存在」的失败记录。
    - Git 推送时这类任务记在 `skipped` 里，`reason` 为同一句提示，不再构建。
    - 企业版上线任务失败后的「重试」不在这次范围内，行为不变。
  - 只看流水线模版的状态；服务、步骤定义、Dockerfile / Deployment / Service 模版的禁用仍不影响已有任务。
  - 升级前自查（只读，列出模版已禁用、却还开着推送构建的任务，升级后这些任务的推送会被跳过）：

    ```sql
    SELECT t.anchor_job_id, j.task_name, p.id AS template_id, p.name AS template_name
    FROM pipeline_webhook_trigger t
    JOIN build_job j ON j.id = t.anchor_job_id
    JOIN pipeline p ON p.id = j.pipeline_template_id
    WHERE t.enabled = 1 AND p.status <> 1
    LIMIT 1000;
    ```
  - 没有数据库迁移，回退换回旧镜像即可。

- **编辑任务不能改成与已有任务相同；合并残留的推送开关不再触发构建**（社区版、企业版）：
  - 任务按「任务名 + 服务 + 环境 + 流水线模版」区分。以前编辑任务时把这四项改成和另一个已有任务一样，两个任务的构建历史会永久合在一起；原来开着的「推送自动构建」在页面上显示为关闭、也关不掉，Git 推送仍会触发构建。
  - 现在：
    - 编辑任务（`PUT /api/pipeline-run/{id}`）时，改完的四项与另一个已有任务相同就返回 400，例如「已有相同的任务「order-dev」（服务、环境、流水线模版都相同），请换一个任务名」。只改分支、或改成没人用的组合不受影响。
    - 已经合并过的任务，页面上看不到的那条推送开关（「孤儿开关」）不再触发构建，日志记一行 WARN「忽略孤儿推送构建开关」；是否推送构建只看页面上显示的开关。如果合并前两个任务都开着推送，升级后要在页面上重新打开。
  - 升级前自查（只读，列出孤儿开关；`enabled = 1` 的升级后不再触发构建。不再需要的可以由管理员自行删除）：

    ```sql
    SELECT t.id AS trigger_id, t.anchor_job_id, t.enabled, a.task_name, a.service_id, a.env_id, a.pipeline_template_id
    FROM pipeline_webhook_trigger t
    JOIN build_job a ON a.id = t.anchor_job_id
    WHERE a.deploy_task_id IS NULL
      AND EXISTS (
        SELECT 1 FROM build_job b
        WHERE b.deploy_task_id IS NULL
          AND IFNULL(TRIM(b.task_name), '') = IFNULL(TRIM(a.task_name), '')
          AND b.service_id <=> a.service_id
          AND b.env_id <=> a.env_id
          AND b.pipeline_template_id <=> a.pipeline_template_id
          AND b.id < a.id)
    LIMIT 1000;
    ```
  - 没有数据库迁移，回退换回旧镜像即可。

- **按关键字搜索流水线时，任务行显示真正的最新构建**（社区版、企业版）：
  - 以前按分支、构建号、创建人这类每次构建都不同的内容搜索时，任务行显示的是「最近一次匹配的构建」：状态、构建号、阶段不是最新的，开着推送构建的任务显示为关闭，结果的排序也按匹配的构建算。按服务、仓库、环境、任务名搜索不受影响。
  - 现在任务里任一次构建匹配就列出这个任务（结果条数不变），行内显示该任务真正的最新构建和推送开关，排序按任务的最新构建时间。
  - 只改查询，接口字段不变。没有数据库迁移，回退换回旧镜像即可。

- **编辑表单不再悄悄换掉已停用或已不存在的关联项**（社区版、企业版）：以前编辑时，当前选的关联项已停用或已不存在，下拉框会默认选中第一项或空项，只改名称也会把它换掉。涉及：流水线任务的模版和分支（列表里的分支单元格会显示空白）、步骤定义关联的模板、服务的 Git 组件、组件关联的钥匙串（会落到「手动填写」）、组件类型（会变成 GitLab）。
  - 现在下拉框保留原值，标「（已停用）」或「（已不存在）」，照原值提交，能不能保存由后端决定。例如流水线任务的模版已停用时，保存会提示后端返回的原因，需要换一个模版。
  - 只改页面，接口不变；回退换回旧镜像即可。

- **编辑流水线模版时不再悄悄删掉步骤**（社区版、企业版）：以前某一步引用的步骤定义已停用或已不存在，打开编辑后这一步显示「请选择」，保存时被悄悄删掉；旧数据里找不到对应步骤定义的步骤干脆不出现在表单里；新加的空步骤行保存时也被悄悄丢掉。
  - 现在引用已停用的步骤定义：下拉框保留原值并标「（已停用）」，照常保存（运行时不看步骤定义的状态，行为不变）。
  - 引用已不存在的步骤定义（含旧数据）：这一步照样显示，标「（已不存在）」，保存时提示「第 N 步引用的步骤定义已不存在，请替换或删除这一步」。
  - **行为变化**：没选步骤定义的步骤行，保存时提示「第 N 步没有选择步骤定义」，不再悄悄丢掉；需要删掉这一行或选好再保存。
  - 只改页面，接口不变；回退换回旧镜像即可。

- **流水线模版的步骤没加载完时不能保存**（社区版、企业版）：编辑或新建流水线模版时，弹窗先显示，步骤随后逐个加载；网络慢时在加载完之前点「确定」或在名称框里按回车，以前只保存已经加载出来的几步，其余步骤被悄悄丢掉。现在加载完之前保存会提示「内容还在加载，请稍后再保存」，弹窗保持打开。只改页面，接口不变；回退换回旧镜像即可。

- **新建用户、角色、权限时按请求里的「启用」状态保存**（社区版、企业版）：
  - 以前 `POST /api/user/create`、`/api/role/create`、`/api/permission/create` 不管请求里的 `status` 是什么，一律建成启用；在新建弹窗里取消勾选「启用」不生效。
  - 现在 `status` 传 `0` 时建成停用；不传或传其他值仍按启用。页面不用改，取消勾选「启用」后建出来就是停用的。
  - 直接调接口、传了 `status: 0` 的脚本，建出来的账号、角色、权限会是停用的（以前是启用的），请确认是否符合预期。
  - 没有数据库迁移，回退换回旧镜像即可。

- **镜像标签很多的仓库能列出最新版本，查询失败时报错**（社区版、企业版）：
  - 以前通用 Docker Registry v2 仓库的标签超过 1000 个后，取满 1000 个就停，而仓库是按名字顺序（OpsFlow 的时间戳标签就是时间先后）返回的，所以只拿到**最旧的** 1000 个，选版本、回滚时找不到最近的构建。
  - 现在先把所有页取完再排序，返回最新的 `opsflow.registry.max-tags`（默认 1000）个。翻页有上限：一次查询最多 `opsflow.registry.list-max-pages` 页（默认 10）、总耗时 `opsflow.registry.list-timeout-ms`（默认 20000 毫秒）；到了上限就返回已取到的部分，日志打 WARN，`/api/registry/...` 的列表接口带响应头 `X-OpsFlow-List-Truncated`（值为 `pages`、`timeout` 或 `error`），响应体仍是数组。两项都是新配置，有默认值，不配置不影响启动。
  - **行为变化**：仓库查询失败（401、500、连不上等）时，以前版本列表显示为空（「没有版本」），现在 `/api/registry/namespaces/{ns}/repositories/{repo}/tags`、`/api/registry/service/{name}/versions` 返回 400「获取…失败」并写明原因；仓库不存在（404）仍返回空列表。直接调接口的脚本请留意。
  - 没有数据库迁移，回退换回旧镜像即可。

- **Harbor 的项目、仓库、镜像版本超过 100 个时也能完整列出**（社区版、企业版）：
  - 以前 Harbor 的项目列表、项目下的仓库列表、镜像的制品列表都只请求第一页（100 条），多出来的部分直接丢掉，界面上没有任何提示；制品列表也没有指定排序，第一页不一定是最新的。
  - 现在三个列表都按 Harbor 返回的 `Link` 头翻页取完，翻页上限与通用 v2 仓库相同（`opsflow.registry.list-max-pages`、`opsflow.registry.list-timeout-ms`，见上一条）。制品按推送时间倒序请求（`sort=-push_time`），取到 `opsflow.registry.max-tags` 个版本就停，所以到了上限时丢的是旧版本。拼进接口地址的项目名改为 URL 编码。
  - 不指定命名空间查服务版本、按项目列出全部镜像时，只要其中某个列表没取全，结果同样标明没取全（响应头 `X-OpsFlow-List-Truncated`）。
  - **行为变化**：Harbor 查询失败（401、500、连不上等）时，项目、仓库、版本列表以前显示为空，现在报「获取…失败」并写明原因；项目或仓库不存在（404）仍为空。
  - 没有数据库迁移，回退换回旧镜像即可。

- **删除用户时一并删掉他的站内信，改用户名时站内信跟着改**（社区版、企业版）：
  - 站内信按用户名记收件人。以前删除用户时不清理站内信，再新建一个同名账号，新账号能看到旧账号的全部站内信（审批待办、流水线结果）；改用户名后，原来的站内信在收件箱里全部「消失」。
  - 现在：
    - 删除用户时同时删除他的全部站内信，**不可恢复**（审计日志不受影响）。
    - 修改用户名时，站内信的收件人跟着改成新用户名；**被改名的人已登录的会话全部作废，要用新用户名重新登录**。管理员改自己的用户名时，当前会话保持登录。
  - 升级前已经留下的旧消息不会自动清理。可以先用下面的只读 SQL 看看有多少：收件人账号已不存在，或者消息早于同名账号的创建时间（说明是上一个同名账号留下的）：
    ```sql
    SELECT COUNT(*) FROM inbox_message m LEFT JOIN `user` u ON u.username = m.username
    WHERE u.id IS NULL OR m.create_time < u.create_time;
    ```
    确认要清理时，由管理员自己分批执行（每次最多删 5000 条，重复执行直到影响行数为 0；删除不可恢复，执行前请先备份 `inbox_message` 表）：
    ```sql
    DELETE m FROM inbox_message m
    JOIN (SELECT m2.id FROM inbox_message m2 LEFT JOIN `user` u ON u.username = m2.username
          WHERE u.id IS NULL OR m2.create_time < u.create_time
          ORDER BY m2.id LIMIT 5000) t ON t.id = m.id;
    ```
    如果有人手工改过 `user.create_time`，第二个条件可能误判，请先用只读 SQL 核对。
  - 没有数据库迁移，回退换回旧镜像即可；已经删掉的站内信无法恢复。

- **用户扩展点新增删除前、改名后两个回调**：`UserAccountExtension` 加了 `beforeDelete(User)`（删除前调用，抛 `BusinessException` 就拒绝删除）和 `afterRename(User, String oldUsername)`（改名写库后调用，和改名在同一个事务里），都是默认空实现，已有的扩展不用改。修改用户（`PUT /api/user/{id}`）现在整体在一个事务里，扩展或站内信同步失败时用户名、角色等改动一起回滚。社区版行为不变。

- **界面里写死的英文、状态码改为跟随语言**（社区版、企业版）：
  - 工作视图：「Run / Running...」改为「运行 / 运行中...」，列头和新建表单的「tag/branch」改为「分支 / Tag」；切换分支 / Tag 后标签上的必填星号和其他字段一致；加载分支 / Tag 失败的提示按语言拼接原因（英文下不再出现中文冒号）。
  - 阶段日志弹窗的状态（如 `SUCCESS`）、工作台「运行中流水线」卡片的副标题（`BUILDING / DEPLOYING`）显示为当前语言的文字。
  - 服务类型 `lib` 显示为「依赖库 / Library」。
  - 两步验证绑定时，手动输入密钥处的账号名含 `&`、`'` 时不再显示成 `&amp;`、`&#39;`。
  - 界面语言固定在当前页：另一个标签页切换语言后，本页不再中英混排，刷新或在本页切换后才变。
  - 只改页面，接口不变；回退换回旧镜像即可。

- **界面术语与标点统一**（社区版、企业版）：
  - 叫法统一：
    - 「Job」改为「流水线任务」（新建流水线任务、暂无流水线任务）；「Pipeline 模板」改为「流水线模版」。
    - 「钥匙串」「钥匙」「凭证」统一为「凭据」（英文 Keychain 改为 Credentials），页签名「凭据」，按钮「添加凭据」。
    - 流水线配置的两个页签：「流水线管理」改为「流水线模版」，「模版管理」改为「文件模版」。
    - 行内按钮「修改」改为「编辑」。
    - 项目、服务、环境、集群、节点、用户、角色、权限、流水线模版、视图的按钮和弹窗标题用「新建」；凭据、组件、步骤等仍用「添加」。
  - 中文标点：「例如：」「失败：原因」等用全角冒号；中文和英文之间加空格（如「SSH 地址」「K8s 命名空间」「Git 仓库」）。
  - 项目页副标题不再提上线任务（社区版没有）。
  - **接口返回的文字有变化**，直接调接口、按原文判断的脚本请留意：
    - 服务、项目接口的 `ownerName` 由「张三(zhangsan)」改为「张三 (zhangsan)」（半角括号前加一个空格；没有姓名时仍只有用户名）。
    - 组件、集群、镜像仓库相关的报错里「钥匙串」改为「凭据」，「凭据与组件」改为「凭据与集成 → 组件」，例如「关联的凭据不存在」「请在「凭据与集成 → 组件」中配置镜像仓库」。
  - **数据库迁移 V11**：权限 `credential:manage` 的名称「凭据与组件」改为「凭据与集成」；`pipeline:run:prod` 的描述里「商业版」改为「企业版」。只改仍是初始值的行，管理员改过的名称、描述不动。回退换回旧镜像即可（新文案留在库里，不影响旧版本运行）；想恢复原文可以执行：

    ```sql
    UPDATE `permission` SET `name` = '凭据与组件' WHERE `code` = 'credential:manage' AND `name` = '凭据与集成';
    UPDATE `permission` SET `description` = '普通流水线直接构建、编辑、重建、开启推送构建时部署到生产环境；商业版开启「生产发布必须走上线任务」时不生效'
    WHERE `code` = 'pipeline:run:prod' AND `description` = '普通流水线直接构建、编辑、重建、开启推送构建时部署到生产环境；企业版开启「生产发布必须走上线任务」时不生效';
    ```
  - 开发：`scripts/dev/check-i18n.js` 新增文案规范检查，规则在 `scripts/dev/copy-rules.json`，中文文案出现禁用词、半角冒号、中英文之间没空格时检查失败。

- **时间统一显示为 YYYY-MM-DD HH:mm:ss**（社区版、企业版）：
  - 以前各页面写法不一：有的是浏览器本地格式（中文「2026/12/03 17:47」不带秒，英文「12/3/2026, 5:47:40 PM」），有的原样显示接口字符串（License 的签发、到期时间带 `T`）。
  - 现在中英文界面都显示 `2026-12-03 17:47:40`（24 小时制、带秒），与接口返回的格式一致；只有日期的地方显示 `2026-12-03`。涉及站内信、运行实例（Pod 启动时间、事件时间）、两步验证、操作审计等所有显示时间的地方。
  - 接口返回的没带时区的时间按原样数字显示；带时区的时间（如 K8s 返回的 `...Z`）按浏览器本地时间显示，这一点和以前相同。

- **列表与页面样式整理**（社区版、企业版）：
  - 只读弹窗（没有确认操作）底部按钮由「取消」改为「关闭」。
  - 工作视图「最近构建」阶段条、流水线模版示意图横向放不下时，右侧渐隐提示还能往右滚，滚到最右后渐隐消失。
  - 流水线模版示意图按类型显示：CI 模版只画 CI 段，CD 模版只画 CD 段，CI/CD（及没有类型的旧数据）两段都画。
  - 浏览器标签页标题打开页面时就是当前页面名，不再先显示「控制台」；切换语言也不会把标题改回「控制台」。
  - 上线任务、操作审计页的搜索框与其他列表一样宽（240px）。
  - 工作台视图名与环境名相同时只显示一次。
  - 英文界面下节点列表不再横向溢出：操作列按钮「Check environment」改为「Check」（悬停显示全称），过长的表头允许换行。
  - 侧栏底部「源码」链接不再折行。
  - 只改页面，接口不变；回退换回旧镜像即可。

- **文件选择框统一样式**（社区版、企业版）：所有文件选择框的「选择文件」按钮改为与次要按钮相同的描边样式，不再是浏览器默认的灰色按钮。只改样式；回退换回旧镜像即可。

- **工作台「最近失败」跨年时按真实时间排序**（社区版、企业版）：以前按页面上显示的「月-日 时:分」文本倒序排，1 月初会把去年 12 月的失败排在今年前面，条数超过 8 条时还会挤掉今年的记录。现在按失败记录的更新时间（没有时用创建时间）倒序排。接口返回字段不变；自己实现 `StatisticsContributor` 扩展往「最近失败」里追加条目的，要给条目设置 `sortTime`，不设时排在最后。没有数据库迁移，回退换回旧镜像即可。

- **会话过期后统一跳到登录页**（社区版、企业版）：页面打开期间登录过期、被注销，或账号被停用、改过密码导致会话作废时，以前各页面表现不一，有的显示「暂无数据」「你还没有加入任何项目」，有的显示整段 JSON，都不会跳转；现在任何接口返回「未登录」，页面都会直接跳到登录页，登录框上方提示「登录已过期，请重新登录」，登录后回到原来的页面。弹窗里没保存的内容会丢失（会话已失效，本来也保存不了）。站内信每分钟刷新一次，所以停在页面上不操作，最多一分钟后也会跳转。只改界面；回退换回旧镜像即可。

- **表单校验不通过时标出具体字段**：新建、编辑流水线任务时，以前只弹出「请填写所有必填项」，看不出缺哪一项；现在按表单顺序把第一个没填的字段（环境、服务、流水线模版、分支或 Tag）标红框，在它下方写明原因并把光标移过去，改了这一项红框自动消失。总提示照旧弹出。
  - 只改页面，回退换回旧镜像即可。

- **同一集群的同一命名空间，生产环境和其他环境不能共用**（社区版、企业版）：
  - 以前非生产环境可以选和生产环境完全相同的集群和命名空间，结果只有非生产权限（不用走上线审批、能回滚非生产）的人，也能把服务部署、回滚到生产命名空间。
  - 现在新建、编辑环境时，如果同一集群的同一命名空间已经被别的环境使用，而两边有一个是生产环境（含两个都是生产环境），保存返回 400，提示写明冲突的环境，例如「集群「local-kind」的命名空间「prod」已被生产环境「prod」使用，非生产环境不能共用」。两个非生产环境共用一个命名空间仍然允许。没选集群或命名空间为空时不检查；已停用的环境也算在内。
  - **已有的冲突配置升级后照常运行，不会自动修改**，只在下次编辑保存这个环境时被拦下，需要先改成别的命名空间（或把环境类型改对）才能保存。升级前可以用下面的只读 SQL 找出已有的冲突：

    ```sql
    SELECT a.cluster_id, a.k8s_namespace, a.name AS env_a, a.env_type AS type_a, b.name AS env_b, b.env_type AS type_b
    FROM env a JOIN env b ON a.cluster_id = b.cluster_id AND a.k8s_namespace = b.k8s_namespace AND a.id < b.id
    WHERE a.k8s_namespace <> '' AND (a.env_type = 'prod' OR b.env_type = 'prod')
    LIMIT 200;
    ```
  - 另外，环境、节点列表接口返回空或失败时，以前会显示缓存里的旧数据（删掉最后一个环境后它还在列表里），现在分别显示空表和「加载失败：原因」；新建环境失败时显示后端原因（以前只有「创建失败」），编辑失败不再显示整段 JSON，命名空间格式不对时页面先拦下。
  - 没有数据库迁移，回退换回旧镜像即可。

- **用户管理和项目成员的几处交互**（社区版、企业版）：
  - 只有「角色管理」或「权限管理」权限的人进入用户管理，以前高亮的是自己的页签，下面却显示用户列表（「暂无用户数据」）；现在直接显示自己能看的页签。切换界面语言后也停在原来的页签，不再跳回用户列表。
  - 项目成员的角色下拉仍然改完就保存，现在成功后会提示「已更新成员角色」；把自己从项目管理员改成别的角色前会先确认，取消或保存失败时下拉恢复原值。
  - 每次打开成员弹窗都重新读取候选用户，页面打开期间新建的用户不用刷新整页就能加进项目。
  - 用户列表、项目列表接口失败时显示「加载失败：原因」，不再显示「暂无用户数据」「你还没有加入任何项目」。
  - 成员弹窗的搜索框和角色下拉框改用和其他弹窗一致的输入框样式。
  - 只改界面；回退换回旧镜像即可。

- **切换语言不再覆盖没保存的表单**（社区版、企业版）：以前在 LDAP、安全设置、通知设置、飞书 / 企业微信 / 钉钉登录、品牌设置等页面填了一半时切换语言，页面会按服务器上的值重新加载，填的内容丢失（LDAP 的绑定密码也会被清空）。现在当前页面或弹窗里有亲手改过还没保存的内容时，切换语言只换静态文案、不重新加载，并提示「有未保存的修改，已保留你填写的内容」；列表等动态内容在保存或刷新后再换成新语言。没有改动时和以前一样。只改界面；回退换回旧镜像即可。

- **已登录时打开登录页直接回到控制台**（社区版、企业版）：以前已登录的用户从书签、浏览器后退回到登录页，仍会看到登录框，再登录一次才进去。现在登录页打开时先查一次登录状态，已登录就直接跳到控制台（地址里带 next 的回到该页面）。单点登录回来做两步验证、单点登录报错、会话过期跳回时仍停在登录页。只改界面；回退换回旧镜像即可。

- **接口失败时显示后端原因**（社区版、企业版）：凭据、流水线模版、集群、工作视图删除被拒时，以前只提示「删除失败」或贴出整段 JSON；凭据、集群、服务、节点、步骤定义、模版、工作视图新建或修改失败，以及模版变量检查、工作视图的流水线任务列表、阶段视图、阶段日志加载失败时，以前贴出整段 JSON。现在统一显示后端返回的原因（例如「名称已存在」），删除失败按错误样式提示。站内信「全部已读」失败以前不提示，现在提示原因；删除时网络异常也带上异常原因。只改页面，接口不变；回退换回旧镜像即可。

- **凭据的密码、私钥等密钥照原值保存，不再去掉首尾空白**（社区版、企业版）：以前保存凭据时所有字段都去掉首尾空白，带首尾空格的密码、末尾带换行的私钥和 kubeconfig 会被悄悄改掉。现在只有用户名、Client ID、配置文件路径照旧 trim；密码、Token、API 密钥、Client Secret、私钥、私钥口令、kubeconfig 内容照原值保存，只有全是空白时才当作没填。只影响以后新保存的凭据，已保存的不变；如果以前靠「自动去空格」填错的密码，重新保存时注意不要带多余空格。回退换回旧镜像即可。

- **组件认证方式可以选「无需认证」，打开组件页的批量检测不再写审计**（社区版、企业版）：
  - 组件手填认证的下拉加了「无需认证」（后端早就支持），列表里也显示中文。
  - 打开「组件」页签时自动批量检测连通性（`POST /api/component/test/batch`），只读、不改配置，以前每次打开、切换语言都会写一条审计；现在不记。单个组件手动点「检测」照常记审计。
  - 钥匙串、组件列表接口失败时显示「加载失败：原因」，不再显示「暂无钥匙」「暂无组件」。
  - 模版新建、编辑、启停、删除后，流水线步骤里的模版下拉重新取列表，不再用打开页面时的旧缓存。
  - 没有数据库迁移，回退换回旧镜像即可。

- **工作视图列表的按钮和分支下拉跟着任务状态变**（社区版、企业版）：
  - 列表每隔几秒局部刷新时，以前只更新阶段和 Run、回滚按钮，任务开始构建或变为不可操作后，编辑、删除按钮和分支下拉仍可点；现在一起更新。改分支保存期间任务开始构建的，保存结束后下拉保持禁用。
  - 改分支时缺少环境、模版等信息、实际没有保存，以前当成已保存；现在提示「更新 Git 引用失败」并恢复原分支。
  - 从统计页点视图或某次构建跳到流水线页，以前靠固定延时选视图，网络慢时选不中；现在等视图列表加载完再选。
  - 反复打开新建、编辑流水线任务弹窗不再在页面上累积点击监听。
  - 只改页面，回退换回旧镜像即可。
## 1.1.11（2026-12-03）

**没有数据库迁移**（仍是 V8）；升级只换镜像，回退可以直接换回 1.1.10 镜像。

> **升级前必看：**
> - **修改接口和集群详情查不到时改为返回 404**：`PUT /api/cluster/{id}`、`/api/component/{id}`、`/api/env/{id}`、`/api/node/{id}`、`/api/pipeline/{id}`、`/api/service/{id}` 和 `GET /api/cluster/{id}` 记录不存在时，以前返回 200 和空正文，现在返回 404 和 JSON（如 `{"error":"资源不存在","message":"集群不存在"}`）。用「200 且正文为空」判断记录不存在的脚本要改成判断 404。
> - **按路径里的 ID 操作的资源不存在时，由 400 改为 404**：用户、角色、权限、节点、项目、流水线任务等接口（清单见下面「按 ID 操作的资源不存在时返回 404」），以前返回 400 `{"error":"业务错误","message":"xx不存在"}`，现在返回 404 `{"error":"资源不存在","message":"xx不存在"}`，`message` 不变。按 400 判断「不存在」的脚本要改成判断 404；请求体里引用的其他资源不存在（如发起构建时 `serviceId` 不存在）仍是 400。

- **修改接口和集群详情查不到时返回 404**：
  - 1.1.10 只改了 11 个 `GET /{id}`；上面 6 个 `PUT /{id}` 和漏掉的 `GET /api/cluster/{id}` 记录不存在时仍返回 200 空正文，界面拿到后提示「Unexpected end of JSON input」。现在返回 404，`message` 为「集群不存在」「组件不存在」「环境不存在」「节点不存在」「流水线模版不存在」「服务不存在」。
  - 查得到时不变。日志多一行 WARN「资源不存在: …」。没有数据库迁移，回退换回旧镜像即可。

- **按 ID 操作的资源不存在时返回 404**：
  - 要操作的那条记录由路径里的 ID 定位、而它不存在时，状态码由 400 改为 404，`error` 由「业务错误」改为「资源不存在」，`message` 不变。日志类别相应由「业务错误」变为「资源不存在」。涉及：
    - `GET` / `PUT` / `DELETE /api/user/{id}`（`GET` 是 1.1.10 漏掉的详情接口）、`POST /api/user/{id}/two-factor/reset`；
    - `PUT` / `DELETE /api/role/{id}`、`PUT` / `DELETE /api/permission/{id}`；
    - `POST /api/node/{id}/reset-host-key`、`POST /api/node/{id}/check-env`、`DELETE /api/node/{id}`；
    - `PUT` / `DELETE /api/project/{id}`、`GET` / `POST /api/project/{id}/members`、`DELETE /api/project/{id}/members/{userId}`；
    - `POST /api/pipeline/{id}/clone`、`POST /api/cluster/{id}/test`；
    - `PUT /api/pipeline-template/{id}`、`PUT /api/pipeline-step-def/{id}`、`PUT /api/credential/{id}`、`PUT /api/pipeline-view/{id}`；
    - `GET /api/build/{jobId}`、`GET /api/build/service/{serviceId}/branches`；
    - `/api/pipeline-run/{jobId}` 的 `GET` / `PUT` / `DELETE`，以及其下 `stage-view`、`stages`、`stage/{stageId}/log`、`status`、`rollback-candidates`、`rollback`、`build`、`webhook`、`instances` 等子接口。
  - 不变：请求体或查询参数里引用的其他资源不存在（如创建或修改环境时 `clusterId` 不存在、发起构建时 `serviceId` / `envId` 不存在、回滚时选的历史版本不存在）仍返回 400；查不到时返回 `false` 的删除接口（集群、钥匙、环境、服务、组件等）不变。
  - 界面只按返回是否成功判断，行为不变。没有数据库迁移，回退换回旧镜像即可。

- **Git Webhook 拒绝请求时记日志**：`POST /api/webhook/git` 以前返回 403（没配 `opsflow.webhook.secret`）、401（校验失败）、400（请求体不是合法 JSON、识别不出仓库地址）时不记任何日志，现在各记一行 WARN，格式和其他 4xx 一致，例如 `Webhook 拒绝: 校验失败，收到的头 X-Gitlab-Token，来源 10.0.0.5（POST /api/webhook/git）`。只记收到了哪个签名头，不记它的值和请求体。忽略的推送（非分支推送、分支删除）记 DEBUG。状态码和返回内容不变。

- **发起构建时构建参数写不成 JSON 改为报错**：`POST /api/build/start` 把构建参数（环境、副本数、资源限额等）写成 JSON 失败时，以前只记一行 ERROR、丢掉这些参数按默认值继续构建并返回 200；现在返回 500（服务器错误），不创建构建记录、不启动构建。正常数据下不会出现，只影响服务端出故障时的行为。

## 1.1.10（2026-12-03）

**没有数据库迁移**（仍是 V8）；升级只换镜像，回退可以直接换回 1.1.9 镜像。

> **升级前必看：**
> - **按 ID 查详情时，记录不存在改为返回 404**：以前返回 200 和空正文，现在返回 404 和 JSON `{"error":"资源不存在","message":"角色不存在"}`。用「200 且正文为空」判断记录不存在的脚本要改成判断 404。查得到时不变。细节见下面「详情接口查不到时返回 404」。

- **详情接口查不到时返回 404**：
  - 涉及 11 个接口的 `GET /{id}`：`/api/role`、`/api/component`、`/api/credential`、`/api/env`、`/api/node`、`/api/permission`、`/api/pipeline`、`/api/pipeline-step-def`、`/api/pipeline-template`、`/api/pipeline-view`、`/api/service`（企业版另有 `/api/approval`，见企业版升级说明）。
  - 以前记录不存在时返回 200、正文为空，界面打开详情时只能提示笼统的失败；现在返回 404 和 JSON，`message` 写明哪类资源不存在（如「角色不存在」「钥匙不存在」）。日志多一行 WARN「资源不存在: …」。
  - 只改了这些查详情的接口；其他接口里原来就返回 400「xx不存在」的不变。
  - 界面调用前本来就判断返回是否成功，行为不变。没有数据库迁移，回退换回旧镜像即可。

- **4xx 错误日志统一为一行、带请求地址**：
  - 参数错误、业务错误、无权限、资源不存在、唯一键冲突、请求体无法解析、请求方法 / 格式不支持、上传过大等调用方错误，日志统一为一行 WARN：`类别: 详情（请求方法 路径[，位置 类.方法(文件:行)]）`，例如 `业务错误: 流水线任务不存在（GET /api/pipeline-run/9/rollback-candidates，位置 …）`。
  - 以前大多数只有「类别: 详情」，看不出是哪个请求；缺少必填参数、参数类型不对（如 `GET /api/role/abc`）不打日志，现在也各记一行。
  - 路径不带查询串；参数类型不对时只记参数名，不记传入的值。项目代码抛出的错误带抛出位置（第一个 `com.opsflow` 帧），完整堆栈仍只在 DEBUG。
  - 类别文字没变（只有「请求格式不支持」「上传文件过大」等原来把路径拼在详情前的几类，路径改到了括号里），按「业务错误:」这类前缀匹配日志的规则不用改。只改日志，接口返回不变；回退换回旧镜像即可。

- **服务端序列化失败改为返回 500**：
  - 保存组件认证配置、钥匙配置、步骤内容，以及发起回滚时，服务端把自己组装好的数据写成 JSON 失败，以前返回 400（「认证配置格式错误」「凭证配置格式错误」「步骤内容配置格式错误」「序列化回滚参数失败」），看起来像调用方传错了；现在返回 500，日志记 ERROR 带堆栈。正常情况下不会出现，只影响服务端出故障时的状态码。
  - 接口返回值写成 JSON 失败时，以前返回 500，但正文前面多出半截 JSON（如 `{}`），`message` 是 Jackson 原文（含类名、字段名）；现在正文只有 `{"error":"服务器错误","message":"服务器处理响应时出错"}`，详情只进 ERROR 日志。
  - 保存流水线模版时步骤配置、参数定义序列化失败的提示由「…格式错误」改为「…序列化失败」，状态码仍是 500。
  - 调用方传的 JSON 本身不合法仍返回 400，不变。没有数据库迁移，回退换回旧镜像即可。

- **错误页的样式和脚本带版本号**：浏览器打开不存在的页面时显示的错误页，引用的 `/css/style.css`、`/js/i18n/i18n.js`、`/js/error-page.js` 以前不带 `?v=`，每次按修改时间校验缓存，回退到旧版本时可能继续用缓存里的新版样式；现在和主页面一样带 `?v=`（取文件内容的哈希，内容不变就不变），长期缓存且和主页面共用同一份。状态码、页面文字和 `Cache-Control: no-store` 不变；回退换回旧镜像即可。

- **回滚步骤的日志写明实际回滚目标**：回滚步骤的 `toRevision` 填 0 或负数时，实际执行的就是回滚到上一版本（命令不带 `--to-revision`），但阶段日志写成「已回滚 Deployment ns/x 到 revision 0」，服务端日志也打 `revision=0`；现在都写「上一版本」。经部署节点执行时，阶段日志新增一行「回滚目标: revision N / 上一版本」。执行的命令不变；回退换回旧镜像即可。另外，回滚后点「Run」重建时如果服务端序列化构建参数出错（实际很难出现），以前会带着回滚标记重建、跳过 CI，现在不建新记录，返回 500。

## 1.1.9（2026-12-03）

**没有数据库迁移**（仍是 V8）；升级只换镜像，回退可以直接换回 1.1.8 镜像。

> **升级前必看：**
> - **请求头 `Accept` 不含 JSON 时，接口错误的状态码和返回体有变化**：参数错误、业务错误、无权限、企业版功能未授权等以前会变成 500，现在返回正确的 4xx 和 JSON 正文。按 500 判断这些情况的脚本要改。不设 `Accept` 或设为 `application/json` 的调用（包括界面）不受影响。细节见下面「接口错误不再受 Accept 影响」。

- **接口错误不再受 Accept 影响**：
  - 以前请求头 `Accept` 设为 `application/xml`、`text/plain`、`text/html` 等不含 JSON 的值时：
    - 请求体格式不对、缺参数（400）、请求方法不支持（405）、Content-Type 不对（415）：状态码对，但正文为空，或者是英文的 Whitelabel 错误页；
    - 参数错误、业务错误、无权限、唯一键冲突、上传超限、企业版功能未授权等：**变成 500**，正文为空或是英文错误页；
    - 日志里每次多一段 `Failure in @ExceptionHandler` 堆栈，变成 500 的还会多一条 Tomcat 的 ERROR。
  - 现在这些错误**不论 Accept 是什么，都返回正确的状态码和 JSON 正文** `{"error","message"}`（`Content-Type: application/json`），日志只记一行。
  - 访问不存在的接口（已登录）时也一样：以前 `Accept` 不含 JSON 时 404 正文为空，浏览器里是英文错误页；现在都返回 404 和 JSON。
  - **浏览器直接打开接口地址出错时返回 JSON**，不再显示错误页。
  - 按 500 判断上述错误的脚本要改。未登录（401）、跨站请求被拦（403）本来就返回 JSON，不变。
  - 没有数据库迁移，正常请求和接口路径不变；回退换回旧镜像即可。

- **浏览器打开不存在的页面显示中文错误页**：
  - 以前显示英文的「Whitelabel Error Page」。现在显示带样式的错误页，按状态码区分「页面不存在」（404）、其他 4xx 按类别（如「无权限」）、「服务器错误」（5xx），状态码不变。
  - 页面有「返回工作台」（未登录会先到登录页）和「返回上一页」；界面语言选了 English 时显示英文。
  - 页面不显示请求路径和异常信息，也不显示产品名和 Logo（企业版的品牌定制不作用于错误页）。
  - 只影响浏览器访问非接口地址出错的情况；没有数据库迁移，回退换回旧镜像即可。

- **工作台构建趋势的柱子最宽 64px**：社区版构建趋势占满整行后，柱子按列宽的 70% 算会宽到 100px 左右；现在柱子最宽 64px，在列内居中，日期和数字位置不变。企业版在 1440 宽度下柱子本来就是 64px，显示不变；屏幕更宽时企业版的柱子也封顶在 64px，不再随屏幕变粗。只改界面；回退换回旧镜像即可。

## 1.1.8（2026-12-02）

**没有数据库迁移**（仍是 V8）；升级只换镜像，回退可以直接换回 1.1.7 镜像。

> **升级前必看：**
> - **几类请求错误的状态码和返回体有变化**：Content-Type 不对改为 415、上传超限改为 413（以前都是 500），406 有了 JSON 正文，404 的 `error` 改为中文并新增 `message`。按 500 判断、按英文 `message` 或按 404 返回体里的 `"error":"Not Found"` 匹配的脚本要改。细节见下面「请求错误的状态码和提示统一」。

- **请求错误的状态码和提示统一**（只影响出错的请求，正常调用不受影响）：
  - **Content-Type 不对**（例如用 `text/plain` 提交 JSON 接口）：以前返回 500「未知错误」，`message` 是英文异常原文；现在返回 **415**，响应头 `Accept` 列出支持的格式，返回体 `{"error":"请求格式不支持","message":"接口不支持 Content-Type: text/plain，请使用 application/json, application/*+json"}`。
  - **要求的返回格式无法满足**（例如 `Accept: application/xml`）：以前返回 406 但正文为空；现在 406 带 JSON 正文 `{"error":"返回格式不支持","message":"接口只能返回 JSON，请把 Accept 设为 application/json 或 */*"}`。
  - **上传内容超过大小限制**（`spring.servlet.multipart`，默认单个文件 1MB、整个请求 2MB）：以前返回 500「服务器错误」，`message` 是英文 Tomcat 异常；现在返回 **413**，`{"error":"上传文件过大","message":"上传内容超过大小限制：单个文件不超过 1MB，整个请求不超过 2MB"}`（上限按实际配置显示）。multipart 格式错误返回 400「上传内容格式不正确」。未登录时也是这样（上传内容在鉴权之前解析）。
  - **不存在的接口或文件**（已登录访问不存在的 `/api/...`，或任何人访问不存在的静态文件）：返回 404，JSON 返回体原有的 `timestamp`、`status`、`path` 不变，`error` 从 `Not Found` 改为「资源不存在」，新增 `message`（如「接口或资源不存在: /api/no-such」）。经 `/error` 输出的其他错误同样改为中文类别和固定说明，不再带异常原文。未登录访问不存在的接口仍返回 401；浏览器打开不存在的页面仍显示默认错误页。
  - **日志**：以上情况以及接口参数校验失败（「参数错误」，`IllegalArgumentException`）不再记 ERROR，改为一行 WARN、不带堆栈。参数错误的 WARN 带抛出位置（类、方法、行号），要看完整堆栈，把 `com.opsflow.web.exception.GlobalExceptionHandler` 的日志级别调到 DEBUG。真正的服务端错误仍记 ERROR 并带堆栈。按 ERROR 数量做的告警会变少。
  - **要改的脚本**：按 500 判断上述错误、按英文 `message` 匹配（如 `not supported`、`Maximum upload size exceeded`）、按 404 返回体的 `"error":"Not Found"` 匹配，或依赖 406 正文为空的脚本。界面只看请求是否成功并显示 `message`，不受影响，提示会变成中文。
  - 没有数据库迁移，接口路径和正常返回不变；回退换回旧镜像即可。

- **社区版工作台不再留空位**：社区版没有「我的待审批」和「发布漏斗」，以前第一排数字卡片最右边空一格、构建趋势右边空一块；现在数字卡片按实际数量平分整行，没有发布漏斗时构建趋势占满整行。只改界面，企业版显示不变；回退换回旧镜像即可。

## 1.1.7（2026-12-02）

**没有数据库迁移**（仍是 V8）；升级只换镜像，回退可以直接换回 1.1.6 镜像。

> **升级前必看：**
> - **请求方法不支持时改为返回 405**：以前返回 500「未知错误」、`message` 是英文异常原文；现在返回 405 和中文 `message`。按 500 判断或按英文 `message` 匹配的脚本要改。细节见下面「请求方法不支持时返回 405，不再是 500」。

- **回滚后再点「Run」不再带着回滚时的镜像参数**：
  - 以前任务组最新一条是回滚记录时，点「Run」（或代码推送自动触发）新建的记录会把回滚时的 `image` / `imageFullName` / `imageTag` 复制进构建参数，之后每次 Run 继续往下带，直到下一次回滚。1.1.5 之前也是这样。
  - 带「镜像制作」步骤的流水线会生成新 tag 并部署新镜像，只是记录里的参数与实际不符。
  - 以下两类流水线会真的拿到旧镜像：构建命令里引用了 `${image}`、`${imageFullName}` 或 `${imageTag}` 的；没有「镜像制作」步骤、镜像由别处产出的。
  - 现在 Run 复制参数时去掉这三个键（纯 CD 类型的流水线除外，仍沿用当前镜像），行为与从未回滚过的 Run 一致。
  - 已有记录不改，升级后下一次 Run 起生效。没有数据库迁移，接口字段不变；回退换回旧镜像即可。

- **请求方法不支持时返回 405，不再是 500**：
  - 以前用接口不支持的方法请求（例如 `DELETE /api/health`、企业版 `GET /api/license`）会返回 500「未知错误」，`message` 是英文异常原文，日志里每次记一条 ERROR 并带堆栈；未登录时也一样。
  - 现在返回 405，响应头 `Allow` 列出支持的方法，返回体 `{"error":"请求方法不支持","message":"接口不支持 DELETE 请求"}`，日志降为一行 WARN。
  - 按 500 判断或按英文 `message` 匹配的脚本要改。界面只看请求是否成功，不受影响。
  - 没有数据库迁移；回退换回旧镜像即可。

## 1.1.6（2026-12-02）

**没有数据库迁移**（仍是 V8）；升级只换镜像，回退可以直接换回 1.1.5 镜像。

- **组件清空认证现在真正写进库**（`PUT /api/component/{id}`）：
  - 1.1.5 说明里写的「认证类型改为 `none` 时清空认证字段」，以及钥匙串和手填之间切换时清掉另一边，此前实际没有生效：更新时值为空的字段被跳过，库里旧的 `auth_config`（加密的密码 / Token）和 `credential_id` 原样保留。
  - 后果有两个：读组件仍返回旧的认证字段；从钥匙串改回手填或 `none` 后，实际调用仍在用钥匙串里的凭据（读取时优先看是否关联了钥匙串）。
  - 从 1.1.6 起，更新组件时会把被清空的这两列显式写成空。
  - 已经残留在库里的旧字段，升级后要等下次保存该组件时才清掉；担心钥匙串凭据仍在被使用的，升级后把相关组件打开再保存一次。
  - 没有数据库迁移；回退换回旧镜像即可。
- **回滚弹窗的说明文字改正**：流水线视图「回滚」弹窗的说明还是旧行为（「在原任务上仅重跑 CD 步骤，不新建 Job」），与 1.1.5 实际行为不符，现在改为「新增一条构建记录，跳过构建步骤，直接部署所选历史成功镜像；原记录保持不变」（中英文同步）。只改界面文字，回滚行为和接口不变；回退换回旧镜像即可。

## 1.1.5（2026-12-02）

**没有数据库迁移**（仍是 V8）；升级只换镜像，回退可以直接换回 1.1.4 镜像。

> **升级前必看：**
> - **流水线回滚改为新增一条构建记录**：接口返回的 `jobId` / `jobNumber` 是新记录的，按「回滚后 jobId 不变」写的脚本要改。旧版本回滚过的记录无法恢复；如果某个任务最新一条就是旧版本的回滚记录，再点「Run」前要先编辑任务把分支改回来。细节见下面「流水线回滚改为新增一条构建记录」。
> - **组件认证类型不认识时会被拒绝**：`PUT /api/component/{id}`、`POST /api/component/create` 传了不认识的认证类型会报「不支持的认证类型: xxx」，以前会照存。用脚本调接口的要改成支持的类型。细节见下面「修改组件认证时清掉旧认证字段」。

- **弹窗关闭后焦点不再丢到页面顶端**：通用弹窗（`showModal`）开着时，如果背后的列表被重绘（例如用键盘 Tab 到页头切换了界面语言），以前按 Esc 或点「取消」关闭后焦点落到整个页面上，下一次 Tab 从页面顶端开始；现在焦点回到列表里同一个按钮（按 id，或按相同的 `onclick` 和 class 找回），找不到时落在当前页面区块上（区块会加上 `tabindex="-1"`）。原按钮还在页面上时行为不变。只改界面，`showModal` 的参数不变，已有调用不用改；回退版本即恢复原行为。
- **修改组件认证时清掉旧认证字段**（`PUT /api/component/{id}`、`POST /api/component/create`）：
  - 以前改认证类型、或请求里不带认证字段时，旧的 `auth_config`（含密码、Token）会原样留在库里。现在保存时只保留新类型用得到的字段：
    - 账号密码：`username`、`password`
    - Token：`token`、`username`
    - API Key：`apiKey`、`username`
    - OAuth：`clientId`、`clientSecret`、`token`
    - kubeconfig：`configContent`、`configFile`、`kubeconfig`
    - SSH 密钥：`username`、`privateKey`、`passphrase`
  - 不属于新类型的字段一律丢掉。
  - 只改名称、地址、没带认证字段时：认证类型没变就沿用原配置；认证类型变了就清空原配置，并按新类型校验必填项（以前会保留旧密钥）。
  - 接口新增认证类型 `none`（无需认证），保存时清空认证字段；读取时类型为 `none` 的组件一律按匿名处理，即使库里还留着旧的认证字段。界面暂时没有这个选项。
  - 不认识的认证类型现在会报「不支持的认证类型: xxx」，以前会照存。用脚本调接口、传了自定义认证类型的需要改成上面列出的类型。
  - 已经残留在库里的旧字段不会自动清理，下次保存该组件时才清掉。没有数据库迁移；回退换回旧镜像即可。
- **流水线回滚改为新增一条构建记录，不再改写原记录**（`POST /api/pipeline-run/{jobId}/rollback`）：
  - 以前回滚直接改写任务组里最新的那条构建记录：镜像、状态、参数被换掉，部署日志被覆盖；分支被改成镜像 tag、Git 类型改成 tag，导致回滚后再点「Run」会去拉一个不存在的 tag，构建失败。
  - 现在回滚新增一条记录：新的任务编号，触发人是执行回滚的人，分支和原记录一致；拉代码、构建、推送镜像等步骤标为「已跳过」。原记录和日志保持不变。
  - 接口返回的 `jobId` / `jobNumber` 是新记录的；按「回滚后 jobId 不变」写的脚本需要改。构建历史里会多出回滚记录。
  - 由上线任务（企业版）创建的 Job 不能在流水线视图回滚：按钮置灰，调接口报「该任务由上线任务创建，请在上线任务里处理」。社区版没有上线任务，不受影响。
  - **旧版本回滚过的记录无法恢复**：原来的镜像、状态和部署日志已经被覆盖。这类记录的构建参数里带 `rollback=true`，分支显示的是镜像 tag。如果某个任务最新一条就是这样的记录，再点「Run」仍会拉错，需要先编辑任务把分支改回来。
  - 没有数据库迁移；回退换回旧镜像即可，新版本产生的回滚记录在旧版本里就是普通的成功记录。
- **新增前端自动化测试**（只影响开发流程，不影响部署）：`scripts/dev/run-frontend-tests.js` 在本机 Chrome / Chromium（headless）里跑 `core/src/test/js` 下的前端测试，需要 Node 20 及以上；退出码 `0` 通过、`1` 有用例失败、`2` 环境问题（Node 低于 20、找不到浏览器）。公开 CI 新增 frontend job（Node 24），镜像构建依赖它。用法和写法见 [开发指南「前端测试」](DEVELOPMENT.md#前端测试scriptsdevrun-frontend-testsjs)。

## 1.1.4（2026-12-01）

**有数据库迁移 V8**（升级时自动执行，只改仍是出厂内容的默认模版和步骤，见下面「数据库迁移 V8」）；回退可以直接换回 1.1.3 镜像，不用改库（Flyway 不回滚 V8，留着不影响旧版本运行）。

> **升级前必看：** 如果在已有 Harbor 组件之后又添加通用 Registry 组件且没设默认仓库，新组件会成为默认，`${harbor}` 的值随之改变；构建、推送步骤的日志和报错里「Harbor」改为「镜像仓库」，按这些文字匹配告警的规则要改。细节见下面「支持多种镜像仓库」。

- **支持多种镜像仓库**（社区版和企业版共用，没有数据库迁移）：
  - 组件类型新增「Docker Registry（通用 v2）」（`registry_v2`，适用于阿里云 ACR、腾讯云 TCR、Docker Hub、Nexus、GHCR、自建 registry:2 等）。原来的 Harbor 组件、`${harbor}` 变量、`/api/harbor/*` 接口、`harborProject` 参数、K8s 模版里的 `harbor-registry-secret` 都不变，老数据和老流水线不用改。用法见 [使用文档「镜像仓库组件」](USAGE.md#镜像仓库组件)。
  - **默认仓库**：组件列表可以把一个镜像仓库组件「设为默认」，存在系统配置 `image_registry` / `defaultComponentId` 里。不设时规则和以前一样：用最新添加的启用的镜像仓库组件（以前只找 Harbor）。注意：升级后如果在已有 Harbor 之后又添加了 registry_v2 组件且没设默认，新组件会成为默认，`${harbor}` 的值随之改变；只想保留 Harbor 时，把 Harbor 设为默认即可。
  - Docker 构建命令新增变量 `${registry}`，与 `${harbor}` 同值；构建步骤的输出新增 `registry`，原来的 `harbor`、`harborRegistry` 照旧输出。Harbor 组件的 `${harbor}` 仍只取主机；registry_v2 组件会带上地址里的路径前缀（如 `docker.io/myorg`）。
  - 新增接口 `/api/registry/*`：`registry`、`capabilities`（默认仓库的类型、能否浏览命名空间）、`types`、`PUT default`（设默认仓库，需要 `credential:manage`）、`namespaces`、`namespaces/{ns}/repositories`、`.../{repo}/tags`、`service/{name}/versions?namespace=`。`/api/harbor/*` 保留，路径和返回结构不变，内部也改为用默认仓库。
  - 企业版上线任务改用 `/api/registry/*`，表单里「Harbor 项目」改名「镜像命名空间」；默认仓库是 registry_v2 时（不能列出仓库），这一项改为手动填写。
  - 文案变化：构建、推送步骤的日志和报错，以及上线前的镜像校验，「Harbor」改为「镜像仓库」，例如「镜像仓库地址未配置，请在「凭据与组件」中添加镜像仓库组件（Harbor 或 Docker Registry）」「镜像仓库中找不到以下镜像（或镜像仓库暂时无法访问）」。按这些文字匹配告警的规则要改。
  - Harbor 凭据改为每次使用时读取，以前会一直缓存到重启；现在改了钥匙串里的密码后立即生效。
  - 镜像仓库的 HTTP 调用超时可在 `config/application-local.yml` 里配置：`opsflow.registry.connect-timeout-ms`（默认 5000）、`opsflow.registry.read-timeout-ms`（默认 30000）；每个镜像最多列出的标签数 `opsflow.registry.max-tags`（默认 1000）。
  - 回退：换回旧版本镜像即可，不用改库。旧版本只认 Harbor 组件，registry_v2 组件会被忽略：没有 Harbor 组件时构建报「Harbor 地址未配置，请在组件管理中配置 Harbor 组件」，有的话会改推到最新的 Harbor；系统配置里的 `image_registry` 记录留着不影响旧版本。
- **版本号改由根目录 `VERSION` 文件声明**（只影响从源码构建的人）：父 POM 和各模块的版本改为 Maven 的 CI friendly 写法 `${revision}`，实际值是父 POM 的 `<revision>` 属性，必须与 `VERSION` 一致。`mvn install` 装到本地仓库的 pom 由 flatten-maven-plugin（固定 1.7.3）把 `${revision}` 换成实际版本；构建时各模块目录下生成的 `.flattened-pom.xml` 已加入 `.gitignore`。构建产物名、镜像和运行时版本号（`/api/health`）都不变。没有网络的构建环境要先缓存 `org.codehaus.mojo:flatten-maven-plugin:1.7.3`。回退：把各 pom 的 `${revision}` 改回具体版本号、删掉 flatten 插件即可。
- **自己构建镜像时的版本标签**：`Dockerfile`、`Dockerfile.allinone` 的 `ARG OPSFLOW_VERSION` 默认值由具体版本改为 `dev`。不传 `--build-arg OPSFLOW_VERSION="$(cat VERSION)"` 时镜像的 `org.opencontainers.image.version` 标签是 `dev`，运行和 `/api/health` 的版本不受影响；CI 发布的镜像从 `VERSION` 传入，标签不变。`scripts/deploy` 单容器方式的默认镜像改为 `opsflow:<VERSION 里的版本>`（读不到为 `opsflow:dev`），设置了 `OPSFLOW_DOCKER_IMAGE` 的不受影响。回退：把 `ARG` 默认值改回具体版本。
- **新增 `scripts/dev/check-version.sh`**：检查 pom、Dockerfile、compose 默认镜像标签与 `VERSION` 一致，CI 的 lint 会跑；不一致时 CI 失败。只影响开发流程，不影响部署。
- **数据库迁移 V8：默认「通用后端 Dockerfile 模版」和「后端镜像制作」步骤**（升级时自动执行，只改仍是出厂内容的记录）：
  - 问题：以前「后端镜像制作」把整个代码目录当 docker build 上下文，代码仓库自带的 `.dockerignore` 排除了 `target/` 时（OpsFlow 自身就是），会报 `COPY failed: file not found in build context`；默认运行镜像 `eclipse-temurin:8-jre` 也跑不了 JDK 11 及以上编译的 jar。
  - 构建命令改为：先把 `target/app.jar` 拷到 `target/docker-context/`，再以这个目录为上下文执行 `docker build`。不受仓库自带的 Dockerfile、`.dockerignore` 影响，发给 Docker 的上下文只有一个 jar。
  - Dockerfile 模版改为 `COPY app.jar app.jar`；运行时 JRE 改为 `ARG JAVA_VERSION=17` + `FROM eclipse-temurin:${JAVA_VERSION}-jre`，JDK 8～17 编译的 jar 都能运行，需要其他版本改 `JAVA_VERSION` 的默认值。
  - 改过模版 1 内容、或改过步骤 3 构建命令的不会被覆盖；想用新写法的，照默认模版手动改。自己复制出来的模版和步骤也不受影响。新旧两种写法要配套：新模版的 `COPY app.jar` 只能配新构建命令，旧模版的 `COPY target/app.jar` 只能配旧构建命令。
  - 回退：在「模版管理」「步骤管理」里把内容改回旧写法（`FROM eclipse-temurin:8-jre`、`COPY target/app.jar app.jar`、构建命令 `docker build -f ${dockerfilePath} -t ${harbor}/${namespace}/${serviceName}:${tag} ${workspace}`）；回退镜像版本不需要改库，Flyway 不会回滚 V8，留着不影响旧版本运行。
- **添加 / 修改组件时，访问地址的占位示例随类型变化**：Harbor、通用 Registry v2 显示仓库地址示例，其余类型不变。只改界面提示。
- **本地构建节点镜像加装 JDK 17**（`scripts/local/build-nodes`，只影响用这套脚本搭本地构建节点的）：JDK 17 装在 `/opt/java/jdk17`，不进默认 PATH，默认仍是 JDK 8；需要 JDK 17 的项目在构建命令里 `export JAVA_HOME=/opt/java/jdk17`。重新构建节点镜像后生效。
- **文档里的版本号改为占位符**：README、部署文档和 Dockerfile 注释不再写具体版本。快速体验命令用 `latest`，正式环境请固定到具体版本（见 Releases）；需要固定版本的地方写 `<版本>`；从源码构建的命令用 `"$(cat VERSION)"` 取当前源码的版本。只改文档，行为不变。

## 1.1.3（2026-11-27）

没有数据库迁移（仍是 V7），升级只换镜像；回退可以直接换回 1.1.2 镜像，不用改库。

> **升级前必看：通知标题格式变了。** 流水线结果通知（站内信，企业版的飞书卡片同样适用）的标题从「流水线成功 / 失败：…」改为带运行类型和图标的「❌ 发布失败：order → prod」「✅ 构建成功：order → test」这类格式。**按标题关键字过滤或转发通知的规则**（如邮件 / 群机器人规则匹配「流水线失败」）升级后会匹配不上，要改成新标题，或改为匹配「失败：」。细节见下面「流水线结果通知的内容变了」。

- **列表页统一列宽和换行**（社区版和企业版共用）：短字段（编号、名称、环境、状态、标签等）不再从中间折行；描述、审批链等长文本列可以换行；仓库、集群地址、Webhook 等地址类列单行显示、超出省略，完整地址在鼠标悬停提示里；操作列固定在表格右侧，横向滚动时按钮始终可见。服务页的 Git 仓库只显示「组/仓库名」。节点页的「重置主机密钥」和「删除」收进行尾的「更多」菜单。自己改过列表样式的，表头新增的样式类为 `col-wrap`、`col-truncate`、`col-actions`，「更多」菜单的公共函数为 `toggleRowActionMenu` / `rowMoreButtonHtml`。接口没有变化。
- **表头不再折行**：所有列表的表头都单行显示，短列至少和表头文字一样宽（英文界面的 Project name、Service type、Timeout (s) 等以前会折成两行）；只有地址列没有可换行列的表，剩余宽度按内容比例分给各列，不再全部给地址列。新增样式类 `col-grow`，供页面给需要省略的列指定百分比宽度。
- **弹窗支持 Esc 关闭**：用通用弹窗（`showModal`）打开的弹窗现在都能按 Esc 关闭，关闭后焦点回到打开它的按钮；叠在弹窗上的确认框、下拉框按 Esc 只关自己。表单里有改过还没保存的内容时，按 Esc 会先弹「放弃未保存的内容？」确认，选「继续编辑」弹窗不关；没改过或只读弹窗照旧直接关，点 × 和「取消」不确认。两步验证的强制设置弹窗不受影响。`showModal` 新增可选的第 4 个参数 `options.onLocaleChange`：弹窗开着时切换界面语言会调用它，用来按新语言重绘（只读的详情类弹窗用）；不传时和以前一样，已有调用不用改。
- **流水线「通知」步骤**：步骤定义里去掉了一直没有生效的「通知 Webhook」输入框，改为必填的「消息内容」（参数 `message`）；已保存的 Webhook 值忽略即可，不影响执行。以前没填消息内容的通知步骤执行时仍发默认文案「Pipeline执行完成」，但编辑保存时要补上消息内容，否则接口返回 400「消息内容不能为空」（内置的「通知」步骤定义也一样）。步骤编辑器新增通用的内容字段扩展点 `registerStepContentFieldExtension(stepType, field)`；通知扩展 SPI `JobNotifyExtension` 新增带通道 id 的 `sendStepMessage` 默认方法，已有实现不用改。没有数据库迁移。
- **流水线结果通知的内容变了**（站内信，企业版的飞书卡片同样适用）：
  - 标题改为带运行类型和结果图标，例如「❌ 发布失败：order → prod」「✅ 构建成功：order → test」「✅ 回滚成功：…」，判断不了类型时是「✅ 流水线成功：…」（以前是「流水线成功 / 失败：…」）。**按标题关键字过滤或转发通知的规则**（如邮件 / 群机器人规则匹配「流水线失败」）要改成新标题，或改为匹配「失败：」。
  - 正文新增流水线、触发方式、开始时间、失败步骤（「第 3 步 推送镜像」），字段顺序为：项目、服务、环境、流水线、分支/Tag、镜像、任务编号、触发方式、触发人、开始时间、耗时、失败步骤；失败原因仍在最后。「触发方式」只写回滚、上线任务、Webhook（代码推送），手动和重新构建区分不了，不写。
  - 「查看详情」和站内信改为打开这次 Job 的详情页 `/pipeline?job=<Job id>`（以前是首页 / 流水线列表）；未登录打开时登录后回到该页面。已经发出的旧站内信仍跳到流水线列表。
- **「通知」步骤的消息内容支持变量** `${service}` `${env}` `${branch}` `${image}` `${jobNumber}` `${trigger}` `${project}` `${pipeline}`，执行时替换成本次 Job 的值；不认识的变量原样保留。以前消息里本来就写了这几个 `${...}` 字样的，现在会被替换。通知扩展 SPI `PipelineNotifyService` 新增 `renderStepMessage` 默认方法。
- **从链接打开的流水线详情会标出链接里的那次构建**：从站内信、通知「查看详情」（`/pipeline?job=<id>`）或工作台的构建条目打开时，「当前」和高亮落在链接指定的那次构建上，需要时自动翻到它所在的页（以前总是标出运行中或最新的那次）。从流水线列表进入时不变。接口 `stage-view` 新增可选参数 `focus`（构建 id），不传时行为不变；构建历史在同一时间下再按 id 倒序，翻页顺序稳定。
- **「通知」步骤没有指定通道时，步骤日志不再写「指定通道: 未指定，按通道规则匹配」这一行**（社区版没有通道，这行容易误导）；只有确实指定了通道才写。发送行为不变。

## 1.1.2（2026-11-27）

没有数据库迁移（仍是 V7），升级只换镜像；回退可以直接换回 1.1.1 镜像，不用改库。

- **登录页改为左右分栏**：左栏是品牌、标语和流水线示意，配色与登录后的控制台侧栏一致；右栏是语言切换和登录框。窗口宽度小于 860px（手机）时左栏变成顶部横带，登录框不再套卡片。登录流程、两步验证和接口都没有变化。自己改过登录页样式的，原来的 `--login-grad-*` CSS 变量已删除，改用 `--sidebar-top`、`--sidebar-bottom`。
- **本机执行的步骤超时或被取消时，会终止这次命令启动的全部进程**（以前只结束外层的 `sh`，子进程会继续在后台跑完）。已经输出的内容保留在步骤日志里；超时后被放弃的步骤不再往阶段日志里补写「(无输出)」「退出码」之类的收尾行。
- **SSH 步骤超时或被取消时，会终止节点上这次命令启动的全部进程。** 以前只断开 SSH 连接，远程命令会继续跑完。现在会另开一条连接，先发 TERM，约 3 秒后仍未退出的发 KILL。部署脚本里用 `nohup … &` 放到后台的进程也属于这次命令，超时或取消时会一起被终止；正常执行完的命令不受影响。需要在超时后继续运行的后台进程，请改由 systemd 等服务管理器启动。
- 终止依赖节点的 `/proc`（Linux 都有）。没有 `/proc` 的节点无法终止，步骤结果会注明「命令可能仍在运行」，行为与以前相同。
- 超时或取消前已经收到的输出会保留在步骤日志里。
- **社区版界面加了源码入口**（AGPLv3 第 13 条要求让通过网络使用的用户能拿到源码）：登录页登录框下方、登录后侧栏底部显示「OpsFlow 社区版 v<版本> · AGPLv3 · 源码」，「源码」链接到 GitHub 上当前版本的 tag，版本号不是正式版本时链接到仓库首页。免登录的版本接口 `GET /api/system/version` 多返回一个 `edition` 字段（社区版为 `community`），不含其他信息。体验镜像 `opsflow-allinone` 补上了许可证标签 `org.opencontainers.image.licenses=AGPL-3.0-only`（程序镜像已有）。

## 1.1.1（2026-11-26）

没有数据库迁移，升级只换镜像。

- **许可证改为 GNU AGPLv3**（AGPL-3.0-only，原为 MIT）。只对 1.1.1 及以后的版本生效，1.1.0 及更早的版本仍按 MIT。自己或公司内部部署、不修改源码时没有额外义务；修改后分发，或者把修改后的版本通过网络提供给别人使用，要向这些用户提供修改后的完整源码。详见 README「许可证」。
- 登录页的用户名、密码补上了必填星号（只是标记，校验没变）。
- 「新建 Job」去掉了「构建完成后自动部署」勾选框（它此前不生效）。是否部署由所选流水线模版里有没有部署步骤决定。
- 接口 `/api/build/start` 仍接受 `autoDeploy` 字段，但会忽略，已有的调用方不用改。
- 源码目录去掉了 `opsflow-` 前缀：`opsflow-core/` → `core/`，`opsflow-app/` → `app/`。只影响从源码构建的用户：jar 产物从 `opsflow-app/target/opsflow.jar` 变为 `app/target/opsflow.jar`（`scripts/deploy` 和 `scripts/database/migrate.sh` 已同步）；Maven 的 groupId / artifactId、jar 名、镜像名都不变。本地旧的 `opsflow-*/target` 目录可以直接删掉。
- 使用文档两步验证一节补了「脚本调用接口」：开了两步验证后用账号密码调接口的脚本怎么登录，含完整的 curl 示例（登录 → 用 `oathtool` 算动态码提交 `/api/auth/two-factor/verify` → 用同一个 Cookie 调接口）。要点：
  - 策略为「用户自愿开启」时，给脚本单独建一个不绑定两步验证的账号即可，脚本不用改。
  - 策略为「全员强制」时，脚本账号也必须绑定，脚本要保存验证器密钥并自己算动态码；密钥和密码放在一起，这个账号的两步验证就只剩一道防线，要给它最小权限并限制密钥的读取权限。
  - 接口本身没有变化。以后计划提供 API Token，届时脚本可以不再用密码和动态码。

## 1.1.0（2026-11-26）

这一版有三项变化：后端接口按页面星号校验必填项；新增两步验证和「安全设置」菜单；「配置」菜单改名为「系统设置」并调整了页面。从 1.0.0 之前的版本升级时，还要看下面的 1.0.0 段落。

升级要注意：

- **先备份**：备份数据库和 `./data` 目录。`./data` 里有凭据加密主密钥 `secret.key`，钥匙串和两步验证的密钥都靠它解密。
- **数据库迁移到 V7**：启动时自动执行，只新建三张两步验证相关的表，不改已有数据。关闭了自动迁移（`OPSFLOW_DB_MIGRATE=false`）的环境，升级前先执行 `scripts/database/migrate.sh`。
- **直接调接口的脚本要逐个核对**：带星号的字段传空值（`null`、空串、纯空白）现在返回 HTTP 400「X不能为空」，以前能存进去的空名称、空密码、空配置会被拒绝。按下面「接口必填项校验」的清单逐个接口核对。只用页面操作不受影响。
- **缺密码、密钥的旧记录**：节点、钥匙串编辑时要先补上才能保存。导入过示例数据的环境有 3 个节点、6 个钥匙串属于这种情况。
- **两步验证默认关闭**，升级后登录行为不变；菜单改名后旧地址自动跳转。
- **回退**：可以不改库直接换回旧版镜像，库里多出来的 V7 会被忽略。回退期间两步验证不起作用。

### 接口必填项校验

**结论：页面上带星号的字段，后端新建和修改接口现在都会校验，空值返回 HTTP 400「X不能为空」。** 只用页面操作不受影响（前端本来就拦）；直接调接口的脚本，如果以前靠后端「不校验」存进空值，升级后会失败。没有数据库迁移，不改已有数据。

#### 规则

- **空值**指 `null`、空串 `""` 和纯空白（如 `" "`），三者同等对待。
- **原来有默认值的字段**：新建时不传，仍用默认值；只有显式传空串或纯空白才拒绝。涉及服务类型 `serviceType`（默认 `backend`）、环境类型 `envType`（按名称推断）、步骤定义超时 `timeoutSeconds`（默认 60）。
- **部分更新的修改接口**（服务、集群、组件、节点、用户、角色、权限、流水线）：请求里**不带**的字段保持原值，**带了空值**才拒绝。
- **整体提交的修改接口**（环境、钥匙串、步骤定义、模版、流水线任务修改）：必填字段缺了就拒绝，和以前一样。
- **密码、私钥、密钥**：修改时留空或传掩码 `******` 表示不修改，旧值照常算数。条件必填（如「password 认证必须有密码」）按**合并旧值后**的结果校验。
- 普通文本字段保存去掉首尾空白后的值；密码、私钥、Token、API Key、Client Secret 和步骤内容项原样保存，不去空白。

#### 以前能成功、现在会被拒绝的请求

按接口分组。没列出的字段和接口行为不变。

**服务** `POST /api/service/create`、`PUT /api/service/{id}`

- 新建不带 `name`，或 `name` 为空 → 「服务名称不能为空」。
- 新建时 `componentId` 和 `gitRepo` 都没有 → 「请选择 Git 组件」。直接传完整 `gitRepo` 的老用法仍然可以。
- 显式传空的 `serviceType`（新建、修改都算）→ 「服务类型不能为空」。不带仍默认 `backend`。
- 修改时把 `name` 传成空值 → 拒绝。

**集群** `POST /api/cluster/create`、`PUT /api/cluster/{id}`

- 修改时把 `name` 传成空值 → 「集群名称不能为空」（以前修改不校验，会存成空名）。

**环境** `POST /api/env/create`、`PUT /api/env/{id}`

- 显式传空的 `envType`（新建、修改都算）→ 「环境类型不能为空」。新建不带仍按名称推断。

**钥匙串** `/api/credential`

按类型，配置里必须有这些项（以前都不校验）：

| 类型 | 必填配置项 |
|---|---|
| `username_password`、`ssh_password` | `username`、`password` |
| `token` | `token` |
| `api_key` | `apiKey` |
| `oauth` | `clientId`、`clientSecret` |
| `ssh_key` | `username`、`privateKey` |
| `kubeconfig` | 不强制 |

修改时只改类型、不带配置，会用库里的旧配置校验。只改名称或描述、不带 `configData` 不受影响。

**组件** `POST /api/component/create`、`PUT /api/component/{id}`

- 修改时把 `name`、`type`、`url` 传成空值 → 拒绝（以前修改不校验）。
- 没选钥匙串、手填认证时，按 `authType` 必须填对应项：`api_key` → `apiKey`；`username_password` → `username`、`password`；`token` → `token`；`oauth` → `clientId`、`clientSecret`。

**节点** `POST /api/node/create`、`PUT /api/node/{id}`

- 新建必须带 `nodeType`、`host`、`authType`、`username`（以前新建只校验名称）。
- `password` 认证要有密码，`private_key` 认证要有私钥（合并旧值后判断）。
- 修改时把上面这些字段传成空值 → 拒绝。

**用户** `POST /api/user/create`、`PUT /api/user/{id}`

- 新建不带 `username` → 「用户名不能为空」；用户名去空白后再查重。
- 新建时密码为纯空白 → 拒绝（以前空串拒绝，纯空白能存）。
- 修改时把 `username` 传成空值 → 拒绝。

**角色** `/api/role`

- 修改时把名称、代码传成空值 → 「角色名称不能为空」「角色代码不能为空」（以前修改不校验）。

**权限** `/api/permission`

- 新建必须带名称、代码；修改时传空值 → 拒绝（以前都不校验）。

**流水线** `POST /api/pipeline/create`、`PUT /api/pipeline/{id}`

- 新建不带 `name` → 「流水线名称不能为空」；修改时传空值 → 拒绝。
- `steps` 里某一步 `stepTemplateId` 和 `stepType` 都没有 → 「第 N 个步骤未选择步骤定义」。内联 `stepType` 的老用法仍然可以。

**步骤定义** `/api/pipeline-step-def`

按类型必须有内容项（以前不校验）：

| 类型 | 必填内容项 |
|---|---|
| `build` | `buildCommand` |
| `docker_build` | `dockerfileTemplateId`、`dockerBuildCommand` |
| `push_image` | `dockerPushCommand` |
| `render_template` | `deploymentTemplateId` |

`timeoutSeconds` 不带仍默认 60；传 0 或负数仍报「超时时间不能小于1秒」，和以前一样。

**模版** `/api/pipeline-template`

- 修改时按**库里**的模版类型校验必填项（以前按请求里的类型），见下面「顺带修复」。

#### 升级后要处理的旧数据

条件必填按合并旧值后的结果校验，所以**库里本来就缺密码或密钥的记录，编辑时要先补上才能保存**：

- 导入过示例数据（`scripts/database/sample/sample-data.sql`）的环境：3 个节点的密码为空，编辑节点时要填密码；6 个钥匙串的配置为空，修改时如果带了配置（`configData`），要把该类型的必填项补全。只改名称、描述不受影响。
- 自己的库里如果有类似记录（通过接口存进了空密码、空配置），处理方式相同。

#### 不受影响的接口

- `POST /api/build/start` 的 `branch` **不强制**：拉代码步骤可以在步骤参数里写死分支，流水线也可以没有拉代码步骤，所以不带分支仍是合法用法。带了会存去空白后的值，纯空白按没带处理。注意运行时**不会**自动用服务的默认分支。
- `PUT /api/pipeline-run/{jobId}` 的分支仍然必填，和以前一样。
- 项目、流水线视图、修改密码（`/api/auth/change-password`）的校验不变。

#### 顺带修复的问题

| 问题 | 以前 | 现在 |
|---|---|---|
| 节点修改不带 `host` | 被误判为「换了机器」，清掉已保存的主机指纹 | 不带 `host` 保持原值，指纹保留 |
| 环境修改不带 `envType` | 按名称重新推断，名称不是 `prod` 的生产环境会被改成非生产 | 不带 `envType` 保持原值 |
| 部分更新接口的返回值 | 请求里没带名称时，返回值里名称为 `null` | 返回库里的实际名称 |
| 模版修改的校验 | 按请求里的类型校验必填项 | 按库里的类型校验 |
| 用户修改密码传纯空白 | 把空白存成新密码 | 视为不修改 |

### 安全设置与两步验证

新增两步验证（TOTP 动态码 + 恢复码）。**默认关闭，升级后登录行为不变**，管理员开启后才生效。

#### 新功能

- 「系统设置」下新增「安全设置」菜单，地址 `/security`，需要 `system:config`。页签「两步验证」里选策略：
  - **关闭**（默认）：登录只需密码。已绑定的验证器保留，重新开启后继续可用；
  - **用户自愿开启**：用户在右上角用户菜单「两步验证」里自行绑定，绑定后登录要输动态码；
  - **全员强制**：所有可用账号登录都要输动态码，还没绑定的用户登录后先被引导去绑定，绑定完成前其他功能都用不了。
- 只对**账号密码登录和 LDAP 登录**生效。
- 绑定时用手机验证器 App 扫二维码（也可以手动输入密钥），再输一次动态码确认，然后生成 10 个恢复码。恢复码每个只能用一次，只在生成时显示一次。
- 已绑定的用户可以重新生成恢复码、更换验证器、解除绑定；这些操作都要先输当前动态码或一个恢复码。全员强制时不能解除绑定，只能更换验证器。
- 登录第二步：动态码或恢复码输错 5 次，要回到第一步重新输密码；第一步通过后 5 分钟内没完成第二步也要重新登录。同一个动态码只能用一次。
- 「用户管理」列表多了「两步验证」状态列，有 `user:manage` 的管理员可以重置他人的绑定（重置后该用户的验证器和恢复码全部作废）。策略为关闭时这一列和重置按钮不显示。

#### 数据库

迁移 V7 新建三张表，**只建表，不改已有数据**：

| 表 | 用途 |
|---|---|
| `user_two_factor` | 每个用户的验证器密钥（用凭据主密钥加密存库）、绑定时间、防重放用的最后时间窗 |
| `user_recovery_code` | 恢复码，只存哈希 |
| `user_external_identity` | 外部登录账号和本地用户的对应关系（社区版不使用，为空表） |

策略存在系统配置里（`config_type = security`，`config_key = twoFactorPolicy`，取值 `off` / `optional` / `required`），没有单独的表，也没有新权限码。

启动时会自动执行迁移；关闭了自动迁移（`OPSFLOW_DB_MIGRATE=false`）的环境，升级前先执行 `scripts/database/migrate.sh`。

#### 开启「全员强制」前

- **管理员自己先绑定**：先切到「用户自愿开启」，管理员绑定并试一次用动态码登录，再切到「全员强制」。保存「全员强制」时会提示还有多少人没绑定。
- **服务器时间要准**：动态码按服务器时间校验，允许前后 30 秒误差。服务器和手机时间差得多时所有人都会提示动态码不正确，请确认服务器开了时间同步（NTP / chrony）。
- **恢复码要保存好**：手机丢了或换机时，用恢复码登录，然后在「两步验证」里更换验证器。
- **管理员可以兜底**：用户丢了手机又没有恢复码时，有 `user:manage` 的管理员在「用户管理」里重置他的绑定；全员强制下该用户下次登录会被引导重新绑定。
- **凭据主密钥要备份**：验证器密钥用凭据主密钥（`./data/secret.key` 或 `OPSFLOW_SECRET_KEY`，见 [config/README.md](../config/README.md#凭据加密主密钥)）加密。主密钥丢失或被换掉后，已绑定用户的动态码都会校验失败，只能用恢复码登录后更换验证器，或由管理员重置。

#### 审计

两步验证相关的操作都会记审计（如「两步验证登录」「确认绑定两步验证」「重置两步验证」），但**动态码和恢复码不会被记录**，请求摘要里显示为 `******`。

#### 接口变化

新接口：

| 接口 | 说明 |
|---|---|
| `GET /api/auth/two-factor/status` | 当前用户的两步验证状态 |
| `POST /api/auth/two-factor/enroll/start`、`/enroll/confirm` | 开始绑定、输入动态码确认绑定（返回恢复码） |
| `POST /api/auth/two-factor/recovery-codes/regenerate`、`/replace`、`/disable` | 重新生成恢复码、更换验证器、解除绑定，都要带 `code` 或 `recoveryCode` |
| `POST /api/auth/two-factor/verify` | 登录第二步，不需要登录态 |
| `GET /api/security/two-factor/summary` | 策略和绑定人数，需要 `system:config` |
| `POST /api/user/{id}/two-factor/reset` | 重置某个用户的绑定，需要 `user:manage` |

已有接口的变化：

- `POST /api/auth/login`：用户需要输动态码时不再直接登录成功，而是返回 `{"success": false, "step": "two_factor", ...}`，要再调 `/api/auth/two-factor/verify`。**用账号密码调接口的脚本**，在开启两步验证且该账号已绑定后会登录不了，策略为「用户自愿开启」时，可以给脚本单独建一个不绑定两步验证的账号；策略为「全员强制」时，脚本账号也必须走第二步。脚本怎么走第二步见[使用文档「脚本调用接口」](USAGE.md#82-两步验证系统设置--安全设置)。
- `GET /api/auth/user` 多了 `twoFactor` 字段；用户列表和详情多了 `twoFactorEnabled`。
- 全员强制下还没绑定的用户，访问 `/api/auth/` 以外的接口返回 403，`code` 为 `two_factor.must_enroll`。
- `/api/system/config` 保存 `security.twoFactorPolicy` 时只接受 `off` / `optional` / `required`。

#### 回退到旧版

- **可以不改库直接换回旧版**，旧版能正常启动（库里多出来的 V7 会被旧版忽略）。
- 回退期间两步验证不起作用：**已绑定的用户只凭密码就能登录**。再升级回来后，绑定和策略都还在。
- 如果要把数据库也彻底回退，需要删掉 V7 的三张表和迁移记录。删除前先备份这三张表：删掉后所有用户的绑定和恢复码都不可恢复，再升级时要重新绑定。

### 系统设置菜单调整

只调整了菜单和页面，**数据库没有变化**（没有新迁移、没有新权限码），后端接口和接口鉴权都不变。

#### 菜单和页面改名

| 原来 | 现在 | 页面地址 |
|---|---|---|
| 侧栏分组「配置」（Settings） | 「系统设置」（System settings） | — |
| 「凭据与组件」（Credentials） | 「凭据与集成」（Credentials & Integrations） | `/credentials`，不变 |
| 页签「钥匙串管理」「组件管理」 | 「钥匙串」「组件」 | `/credentials#keychain`、`/credentials#component` |
| 「LDAP 登录」（LDAP Login） | 「登录方式」（Sign-in Methods），LDAP 是其中第一个页签 | `/authentication`（原 `/ldap`） |

「系统设置」分组的顺序：流水线配置 → 凭据与集成 → 登录方式 → 安全设置（「安全设置」见上面的两步验证）。

#### 旧地址和书签

旧书签照样能用：

- `/ldap` 跳转到 `/authentication`；
- `/credentials` 地址没变。

页面支持 `/<路径>#<页签>` 直接打开某个页签，如 `/credentials#component`、`/authentication#ldap`。页签不存在或当前用户看不到时，打开该页面的默认页签；默认页签也看不到时，打开第一个可见页签。

#### 菜单可见性

- 社区版行为不变：「凭据与集成」需要 `credential:manage`，「登录方式」需要 `system:config`。
- 「凭据与集成」菜单改为看页面里有没有可见的页签：有任意一个可见页签就显示菜单，一个都没有就隐藏，直接打开地址也会被拦回。
- 后端接口的权限校验没有变，菜单显示不代表能调用对应接口。

#### 需要做什么

无需处理。使用文档、截图或内部培训材料里写着旧菜单名的，按上表更新即可。

### 企业版

企业版另有对应变化，见企业版升级说明。

## 1.0.0（社区版，Open Core 拆分后的第一个版本）

1.0.0 之前的版本在同一个包里带着企业功能的代码。从 1.0.0 起，社区版只包含核心 CI/CD，企业功能由企业版单独提供（<https://www.opslink.cn>）。库结构不变，升级不丢数据。

### 必看

| 变化 | 影响 | 需要做什么 |
|---|---|---|
| 新增权限 `pipeline:run:prod`「部署生产环境」（迁移 V6） | 普通流水线构建、重建、编辑生产环境的任务，开启推送构建，都需要这个权限。迁移**不会**把它分给任何角色：管理员（`*`）自动拥有，其他人升级后会被拒，提示「部署生产环境需要「部署生产环境」权限（pipeline:run:prod）」，构建页也看不到生产环境 | 升级后在「角色管理」里给需要发布生产的角色加上这个权限 |
| 生产发布不再强制走「上线任务」 | 旧版本开着「上线任务与审批」时，生产只能通过上线任务发布；社区版没有上线任务，有 `pipeline:run:prod` 权限的人可以直接构建部署生产 | 需要审批流程的团队，用企业版 |
| 企业功能的接口在社区版返回 404 | 上线任务和审批（`/api/task/*`、`/api/approval/*`）、操作审计、通知集成、企业品牌、License、飞书登录 | 这些功能的数据保留在库里，没有删除；改用企业版后原样可用 |

### 接口字段变化

| 接口 | 变化 |
|---|---|
| `GET /api/user/list`、`GET /api/user/{id}` | 不再返回顶层 `feishuUserId`（飞书属于企业版）。新增 `extra` 对象放扩展字段，社区版为空 |
| `POST /api/user/create`、`PUT /api/user/{id}` | 请求体里的 `feishuUserId` 在社区版会被忽略 |
| `GET /api/edition` | 新接口：返回当前版本（`community`）和已开通的功能 |

### 其他

- 没有配置构建节点或部署节点时，流水线命令在 OpsFlow 所在的机器上**本地执行**（与旧版一致），见 [USAGE.md §3.3](USAGE.md#33-节点管理)。
