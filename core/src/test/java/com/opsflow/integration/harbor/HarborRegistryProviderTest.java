package com.opsflow.integration.harbor;

import com.opsflow.dao.model.Component;
import com.opsflow.integration.credential.ComponentAuthResolver;
import com.opsflow.integration.credential.ResolvedAuth;
import com.opsflow.integration.registry.FakeRegistryServer;
import com.opsflow.integration.registry.FakeRegistryServer.Reply;
import com.opsflow.integration.registry.ImageRef;
import com.opsflow.integration.registry.RegistryConnection;
import com.opsflow.integration.registry.RegistryHttpClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Harbor 实现：保持与原 HarborClient / 组件检测一致的接口路径、排序和文案 */
class HarborRegistryProviderTest {

    private FakeRegistryServer server;
    private HarborRegistryProvider provider;
    private ComponentAuthResolver authResolver;
    private Component component;

    @BeforeEach
    void setUp() throws Exception {
        server = new FakeRegistryServer();
        provider = new HarborRegistryProvider();
        authResolver = mock(ComponentAuthResolver.class);
        ReflectionTestUtils.setField(provider, "componentAuthResolver", authResolver);
        ReflectionTestUtils.setField(provider, "http", new RegistryHttpClient(2000, 5000));
        component = new Component();
        component.setId(7L);
        component.setType("harbor");
        component.setUrl(server.baseUrl() + "/harbor/projects");
        when(authResolver.resolve(any())).thenReturn(auth("username_password", "username", "admin", "password", "secret"));
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    private static ResolvedAuth auth(String type, String... kv) {
        ResolvedAuth auth = new ResolvedAuth();
        auth.setAuthType(type);
        Map<String, String> config = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            config.put(kv[i], kv[i + 1]);
        }
        auth.setAuthConfig(config);
        return auth;
    }

    private RegistryConnection connection() {
        // 与旧 HarborClient 一致：API 根地址就是组件地址
        component.setUrl(server.baseUrl());
        return provider.connect(component);
    }

    @Test
    void connectTakesHostOnlyAndBasicCredentials() {
        RegistryConnection conn = provider.connect(component);
        assertEquals(server.hostPort(), conn.getHost());
        assertEquals("admin", conn.getUsername());
        assertEquals("secret", conn.getPassword());
        assertFalse(provider.usesPathPrefix());
        assertFalse(conn.toString().contains("secret"));
    }

    @Test
    void tagsAreSortedByPushTimeNewestFirst() {
        server.on("GET", "/api/v2.0/projects/dev/repositories/group%2Fapp/artifacts?page_size=100&with_tag=true",
                new Reply(200, "[{\"push_time\":\"2026-11-30T10:00:00Z\",\"tags\":[{\"name\":\"v1\"}]},"
                        + "{\"push_time\":\"2026-12-01T10:00:00Z\",\"tags\":[{\"name\":\"v2\"},{\"name\":\"v1\",\"push_time\":\"2026-11-29T00:00:00Z\"}]}]"));
        assertEquals(Arrays.asList("v2", "v1"), provider.listTags(connection(), "dev", "dev/group/app"));
        assertTrue(server.requests().get(0).authorization.startsWith("Basic "));
    }

    @Test
    void imageExistsUsesTheArtifactsEndpoint() {
        server.on("GET", "/api/v2.0/projects/dev/repositories/app/artifacts/v1", new Reply(200, "{}"));
        RegistryConnection conn = connection();
        assertTrue(provider.imageExists(conn, ImageRef.parse(server.hostPort() + "/dev/app:v1")));
        assertFalse(provider.imageExists(conn, ImageRef.parse(server.hostPort() + "/dev/app:v2")));
    }

    @Test
    void namespacesAndRepositoriesStripProjectPrefix() {
        server.on("GET", "/api/v2.0/projects?page_size=100", new Reply(200, "[{\"name\":\"dev\"},{\"name\":\" \"}]"));
        server.on("GET", "/api/v2.0/projects/dev/repositories?page_size=100",
                new Reply(200, "[{\"name\":\"dev/b\"},{\"name\":\"dev/a\"},{\"name\":\"dev/a\"}]"));
        RegistryConnection conn = connection();
        assertEquals(Arrays.asList("dev"), provider.listNamespaces(conn));
        assertEquals(Arrays.asList("a", "b"), provider.listRepositories(conn, "dev"));
    }

    @Test
    void connectionTestMessagesStayTheSame() {
        component.setUrl(server.baseUrl() + "/");
        server.on("GET", "/api/v2.0/projects?page_size=1", new Reply(200, "[]"));
        Map<String, Object> ok = provider.testConnection(component);
        assertEquals(true, ok.get("success"));
        assertEquals("连接成功，Harbor 服务正常（HTTP 200）", ok.get("message"));

        server.on("GET", "/api/v2.0/projects?page_size=1", new Reply(401, "{}"));
        assertEquals("认证失败，请检查用户名和密码/Token（HTTP 401）", provider.testConnection(component).get("message"));

        when(authResolver.resolve(any())).thenReturn(new ResolvedAuth());
        assertEquals("组件认证配置不能为空，请关联钥匙串或填写认证信息", provider.testConnection(component).get("message"));

        when(authResolver.resolve(any())).thenReturn(auth("oauth", "clientId", "x"));
        assertEquals("不支持的认证类型: oauth", provider.testConnection(component).get("message"));

        when(authResolver.resolve(any())).thenReturn(auth("token", "username", "u"));
        assertEquals("用户名或密码/Token不能为空", provider.testConnection(component).get("message"));
    }
}
