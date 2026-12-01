package com.opsflow.integration.harbor;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.opsflow.dao.model.Component;
import com.opsflow.integration.credential.BasicCredentials;
import com.opsflow.integration.credential.ComponentAuthResolver;
import com.opsflow.integration.credential.ResolvedAuth;
import com.opsflow.integration.registry.ImageRef;
import com.opsflow.integration.registry.ImageRegistryProvider;
import com.opsflow.integration.registry.RegistryAddress;
import com.opsflow.integration.registry.RegistryConnection;
import com.opsflow.integration.registry.RegistryException;
import com.opsflow.integration.registry.RegistryHttpClient;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Harbor（API v2.0）：能列项目和仓库，标签按推送时间倒序。
 */
@Slf4j
@org.springframework.stereotype.Component
public class HarborRegistryProvider implements ImageRegistryProvider {

    public static final String TYPE = "harbor";

    @Autowired
    private ComponentAuthResolver componentAuthResolver;

    @Autowired
    private RegistryHttpClient http;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public String displayName() {
        return "Harbor";
    }

    @Override
    public boolean supportsBrowse() {
        return true;
    }

    /** 兼容旧行为：${harbor} 只取主机，组件地址里的路径（如 /harbor/projects）忽略 */
    @Override
    public boolean usesPathPrefix() {
        return false;
    }

    @Override
    public RegistryConnection connect(Component component) {
        RegistryConnection connection = new RegistryConnection();
        connection.setComponentId(component.getId());
        connection.setType(TYPE);
        connection.setBaseUrl(RegistryAddress.toBaseUrl(component.getUrl()));
        connection.setHost(RegistryAddress.extractHost(component.getUrl()));
        BasicCredentials credentials = BasicCredentials.from(componentAuthResolver.resolve(component));
        if (credentials != null) {
            connection.setUsername(credentials.getUsername());
            connection.setPassword(credentials.getPassword());
        }
        return connection;
    }

    @Override
    public Map<String, Object> testConnection(Component component) {
        Map<String, Object> result = new HashMap<>();
        ResolvedAuth auth = componentAuthResolver.resolve(component);
        if (!auth.hasAuth()) {
            return fail(result, "组件认证配置不能为空，请关联钥匙串或填写认证信息");
        }
        if (!BasicCredentials.isSupportedType(auth.getAuthType())) {
            return fail(result, "不支持的认证类型: " + auth.getAuthType());
        }
        BasicCredentials credentials = BasicCredentials.from(auth);
        if (credentials == null) {
            return fail(result, "用户名或密码/Token不能为空");
        }
        try {
            String apiUrl = RegistryAddress.toBaseUrl(component.getUrl()) + "/api/v2.0/projects?page_size=1";
            RegistryHttpClient.Response response = http.get(apiUrl, jsonHeaders(
                    RegistryHttpClient.basicAuth(credentials.getUsername(), credentials.getPassword())));
            int statusCode = response.getStatus();
            if (response.isSuccess()) {
                result.put("success", true);
                result.put("message", "连接成功，Harbor 服务正常（HTTP " + statusCode + "）");
            } else if (statusCode == 401) {
                fail(result, "认证失败，请检查用户名和密码/Token（HTTP 401）");
            } else {
                fail(result, "连接失败，HTTP 状态码: " + statusCode);
            }
        } catch (Exception e) {
            fail(result, "连接失败: " + e.getMessage());
        }
        return result;
    }

    @Override
    public boolean imageExists(RegistryConnection connection, ImageRef ref) {
        try {
            String repo = normalizeRepositoryName(ref.getNamespace(), ref.getRepository());
            String url = String.format("%s/api/v2.0/projects/%s/repositories/%s/artifacts/%s",
                    connection.getBaseUrl(), ref.getNamespace(), encodeRepositoryPath(repo), encode(ref.getTag()));
            return http.get(url, authHeaders(connection)).isSuccess();
        } catch (Exception e) {
            log.debug("镜像不存在或查询失败: {}/{}/{}", ref.getNamespace(), ref.getRepository(), ref.getTag(), e);
            return false;
        }
    }

    @Override
    public List<String> listTags(RegistryConnection connection, String namespace, String repository) {
        try {
            String repo = normalizeRepositoryName(namespace, repository);
            if (repo == null || repo.isEmpty()) {
                return Collections.emptyList();
            }
            String url = String.format("%s/api/v2.0/projects/%s/repositories/%s/artifacts?page_size=100&with_tag=true",
                    connection.getBaseUrl(), namespace, encodeRepositoryPath(repo));
            RegistryHttpClient.Response response = http.get(url, authHeaders(connection));
            if (!response.isSuccess() || response.getBody() == null) {
                return Collections.emptyList();
            }
            List<ArtifactInfo> artifacts = objectMapper.readValue(
                    response.getBody(), new TypeReference<List<ArtifactInfo>>() {});
            if (artifacts == null) {
                return Collections.emptyList();
            }
            Map<String, String> tagPushTimes = new HashMap<>();
            for (ArtifactInfo artifact : artifacts) {
                if (artifact.getTags() == null) {
                    continue;
                }
                for (TagInfo tag : artifact.getTags()) {
                    if (tag.getName() == null || tag.getName().trim().isEmpty()) {
                        continue;
                    }
                    String name = tag.getName().trim();
                    String pushTime = tag.getPushTime() != null ? tag.getPushTime() : artifact.getPushTime();
                    String existing = tagPushTimes.get(name);
                    if (existing == null || comparePushTime(pushTime, existing) > 0) {
                        tagPushTimes.put(name, pushTime);
                    }
                }
            }
            return tagPushTimes.entrySet().stream()
                    .sorted((e1, e2) -> comparePushTime(e2.getValue(), e1.getValue()))
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("获取镜像标签列表失败: {}/{}", namespace, repository, e);
            return Collections.emptyList();
        }
    }

    /** Harbor API v2 返回项目数组，不是 {projects:[...]} 包装对象 */
    @Override
    public List<String> listNamespaces(RegistryConnection connection) {
        try {
            RegistryHttpClient.Response response = http.get(
                    connection.getBaseUrl() + "/api/v2.0/projects?page_size=100", authHeaders(connection));
            if (!response.isSuccess() || response.getBody() == null) {
                return Collections.emptyList();
            }
            List<NamedItem> projects = objectMapper.readValue(response.getBody(), new TypeReference<List<NamedItem>>() {});
            if (projects == null) {
                return Collections.emptyList();
            }
            return projects.stream()
                    .map(NamedItem::getName)
                    .filter(name -> name != null && !name.trim().isEmpty())
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("获取Harbor项目列表失败", e);
            throw new RegistryException("获取Harbor项目列表失败: " + e.getMessage(), e);
        }
    }

    @Override
    public List<String> listRepositories(RegistryConnection connection, String namespace) {
        try {
            RegistryHttpClient.Response response = http.get(connection.getBaseUrl()
                    + "/api/v2.0/projects/" + namespace + "/repositories?page_size=100", authHeaders(connection));
            if (!response.isSuccess() || response.getBody() == null) {
                return Collections.emptyList();
            }
            List<NamedItem> repositories = objectMapper.readValue(response.getBody(), new TypeReference<List<NamedItem>>() {});
            if (repositories == null) {
                return Collections.emptyList();
            }
            return repositories.stream()
                    .map(NamedItem::getName)
                    .map(name -> normalizeRepositoryName(namespace, name))
                    .filter(name -> name != null && !name.isEmpty())
                    .distinct()
                    .sorted()
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("获取Harbor仓库列表失败: {}", namespace, e);
            throw new RegistryException("获取Harbor仓库列表失败: " + e.getMessage(), e);
        }
    }

    private Map<String, String> authHeaders(RegistryConnection connection) {
        if (!connection.hasCredentials()) {
            throw new RegistryException("Harbor组件配置中用户名或密码/Token不能为空");
        }
        return jsonHeaders(RegistryHttpClient.basicAuth(connection.getUsername(), connection.getPassword()));
    }

    private static Map<String, String> jsonHeaders(String authorization) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", authorization);
        headers.put("Accept", "application/json");
        return headers;
    }

    private static Map<String, Object> fail(Map<String, Object> result, String message) {
        result.put("success", false);
        result.put("message", message);
        return result;
    }

    /** 比较 Harbor 返回的 ISO8601 推送时间，用于版本倒序排列 */
    private static int comparePushTime(String a, String b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return -1;
        }
        if (b == null) {
            return 1;
        }
        return a.compareTo(b);
    }

    /** Harbor list 接口里 name 常带项目前缀 project/repo，调用 artifacts 时需去掉 */
    static String normalizeRepositoryName(String projectName, String repositoryName) {
        if (repositoryName == null) {
            return null;
        }
        String name = repositoryName.trim();
        if (name.isEmpty() || projectName == null) {
            return name;
        }
        String prefix = projectName + "/";
        return name.startsWith(prefix) ? name.substring(prefix.length()) : name;
    }

    /** 仓库名可能含有多层路径，Harbor 要求对 / 做 URL 编码 */
    static String encodeRepositoryPath(String repositoryName) {
        String[] parts = repositoryName.split("/");
        StringBuilder encoded = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                encoded.append("%2F");
            }
            encoded.append(encode(parts[i]));
        }
        return encoded.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ArtifactInfo {
        @JsonProperty("digest")
        private String digest;
        @JsonProperty("tags")
        private List<TagInfo> tags;
        @JsonProperty("push_time")
        private String pushTime;
        @JsonProperty("pull_time")
        private String pullTime;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TagInfo {
        @JsonProperty("name")
        private String name;
        @JsonProperty("push_time")
        private String pushTime;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NamedItem {
        @JsonProperty("name")
        private String name;
    }
}
