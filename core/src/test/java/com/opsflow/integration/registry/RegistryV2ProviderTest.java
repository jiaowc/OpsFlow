package com.opsflow.integration.registry;

import com.opsflow.dao.model.Component;
import com.opsflow.integration.credential.ComponentAuthResolver;
import com.opsflow.integration.credential.ResolvedAuth;
import com.opsflow.integration.registry.FakeRegistryServer.Reply;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 通用 Registry v2：Basic / Bearer 质询、分页、标签排序、镜像存在性、连接检测 */
class RegistryV2ProviderTest {

    private static final String BASIC = RegistryHttpClient.basicAuth("ci", "s3cret");

    private FakeRegistryServer server;
    private RegistryV2Provider provider;
    private ComponentAuthResolver authResolver;
    private Component component;

    @BeforeEach
    void setUp() throws Exception {
        server = new FakeRegistryServer();
        provider = new RegistryV2Provider();
        authResolver = mock(ComponentAuthResolver.class);
        ReflectionTestUtils.setField(provider, "componentAuthResolver", authResolver);
        ReflectionTestUtils.setField(provider, "http", new RegistryHttpClient(2000, 5000));
        component = new Component();
        component.setId(3L);
        component.setType("registry_v2");
        component.setUrl(server.baseUrl() + "/team");
        withCredentials("username_password", "username", "ci", "password", "s3cret");
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    private void withCredentials(String type, String... kv) {
        ResolvedAuth auth = new ResolvedAuth();
        auth.setAuthType(type);
        Map<String, String> config = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            config.put(kv[i], kv[i + 1]);
        }
        auth.setAuthConfig(config);
        when(authResolver.resolve(any())).thenReturn(auth);
    }

    /** registry:2 + htpasswd 的行为：没带或带错 Basic 返回 401 Basic 质询 */
    private Reply basicProtected(Reply ok, FakeRegistryServer.Recorded r) {
        return BASIC.equals(r.authorization) ? ok : new Reply(401, "{}").header("WWW-Authenticate", "Basic realm=\"lab\"");
    }

    /** Docker Hub / ACR 风格：资源要 Bearer，令牌端点用 Basic 换 */
    private void bearerProtected(String method, String path, Reply ok) {
        String challenge = "Bearer realm=\"" + server.baseUrl() + "/token\",service=\"reg\"";
        server.on(method, path, r -> "Bearer tk-1".equals(r.authorization) ? ok
                : new Reply(401, "{}").header("WWW-Authenticate", challenge));
    }

    @Test
    void connectUsesSchemeAndHostForApiAndKeepsPrefixOutOfIt() {
        RegistryConnection conn = provider.connect(component);
        assertEquals(server.baseUrl(), conn.getBaseUrl());
        assertEquals(server.hostPort(), conn.getHost());
        assertEquals("ci", conn.getUsername());
        assertEquals("https://registry-1.docker.io", RegistryV2Provider.apiBase("https://docker.io/myorg", "docker.io"));
        assertEquals("https://reg.local", RegistryV2Provider.apiBase("reg.local/x", "reg.local"));
    }

    @Test
    void basicChallengeIsAnsweredWithCredentials() {
        server.on("GET", "/v2/", r -> basicProtected(new Reply(200, "{}"), r));
        Map<String, Object> ok = provider.testConnection(component);
        assertEquals(true, ok.get("success"), String.valueOf(ok));
        assertEquals("连接成功，认证通过（HTTP 200）", ok.get("message"));

        withCredentials("username_password", "username", "ci", "password", "wrong");
        assertEquals("认证失败，请检查用户名和密码/Token（HTTP 401）", provider.testConnection(component).get("message"));
    }

    @Test
    void bearerChallengeFetchesTokenWithScope() {
        List<String> tokenRequests = new ArrayList<>();
        server.on("GET", "/token?service=reg&scope=repository%3Ateam%2Fapp%3Apull", r -> {
            tokenRequests.add(r.authorization);
            return BASIC.equals(r.authorization) ? new Reply(200, "{\"token\":\"tk-1\"}") : new Reply(401, "{}");
        });
        bearerProtected("GET", "/v2/team/app/tags/list?n=1000",
                new Reply(200, "{\"name\":\"team/app\",\"tags\":[\"v1\",\"main-20261130080000\",\"main-20261201090000\"]}"));

        List<String> tags = provider.listTags(provider.connect(component), "team", "app");
        assertEquals(Arrays.asList("main-20261201090000", "main-20261130080000", "v1"), tags);
        assertEquals(Arrays.asList(BASIC), tokenRequests);
    }

    @Test
    void tagsFollowLinkPagination() {
        server.on("GET", "/v2/team/app/tags/list?n=1000", r -> basicProtected(
                new Reply(200, "{\"tags\":[\"20261201000001\"]}")
                        .header("Link", "</v2/team/app/tags/list?n=1000&last=20261201000001>; rel=\"next\""), r));
        server.on("GET", "/v2/team/app/tags/list?n=1000&last=20261201000001", r -> basicProtected(
                new Reply(200, "{\"tags\":[\"20261201000002\"]}"), r));
        assertEquals(Arrays.asList("20261201000002", "20261201000001"),
                provider.listTags(provider.connect(component), "team", "team/app"));
    }

    @Test
    void imageExistsUsesManifestHeadAndFallsBackToGet() {
        server.on("HEAD", "/v2/team/app/manifests/v1", r -> basicProtected(new Reply(200, ""), r));
        server.on("HEAD", "/v2/team/old/manifests/v1", r -> basicProtected(new Reply(405, ""), r));
        server.on("GET", "/v2/team/old/manifests/v1", r -> basicProtected(new Reply(200, "{}"), r));
        RegistryConnection conn = provider.connect(component);
        assertTrue(provider.imageExists(conn, ImageRef.parse(server.hostPort() + "/team/app:v1")));
        assertTrue(provider.imageExists(conn, ImageRef.parse(server.hostPort() + "/team/old:v1")));
        assertFalse(provider.imageExists(conn, ImageRef.parse(server.hostPort() + "/team/app:v2")));
    }

    @Test
    void anonymousAccessAndHelpfulMessages() {
        when(authResolver.resolve(any())).thenReturn(new ResolvedAuth());
        server.on("GET", "/v2/", new Reply(200, "{}"));
        assertEquals("连接成功（匿名访问）（HTTP 200）", provider.testConnection(component).get("message"));

        server.on("GET", "/v2/", new Reply(401, "{}").header("WWW-Authenticate", "Basic realm=\"x\""));
        assertEquals("仓库要求认证，请关联钥匙串（HTTP 401）", provider.testConnection(component).get("message"));

        server.on("GET", "/v2/", new Reply(404, "nope"));
        assertTrue(String.valueOf(provider.testConnection(component).get("message")).contains("不是 Docker Registry v2"));

        withCredentials("kubeconfig", "kubeconfig", "x");
        assertEquals("不支持的认证类型: kubeconfig", provider.testConnection(component).get("message"));
    }

    @Test
    void tagOrderPutsTimestampedTagsFirst() {
        List<String> tags = new ArrayList<>(Arrays.asList("latest", "20261130120000", "feature-x-20261201010101", "v2", "v10"));
        tags.sort(RegistryV2Provider.TAG_ORDER);
        assertEquals(Arrays.asList("feature-x-20261201010101", "20261130120000", "v2", "v10", "latest"), tags);
    }

    @Test
    void challengeParsing() {
        Map<String, String> params = RegistryV2Provider.parseChallenge(
                "Bearer realm=\"https://auth.docker.io/token\",service=\"registry.docker.io\",scope=\"repository:a/b:pull\"");
        assertEquals("https://auth.docker.io/token", params.get("realm"));
        assertEquals("registry.docker.io", params.get("service"));
        assertEquals("repository:a/b:pull", params.get("scope"));
    }
}
