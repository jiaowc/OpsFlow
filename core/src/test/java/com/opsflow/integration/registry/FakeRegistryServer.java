package com.opsflow.integration.registry;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 单测用的本地 HTTP 仓库：按「方法 + 路径（含查询串）」返回预设响应，并记录收到的请求。
 */
public class FakeRegistryServer implements AutoCloseable {

    /** 预设响应 */
    public static class Reply {
        final int status;
        final String body;
        final Map<String, String> headers = new LinkedHashMap<>();

        public Reply(int status, String body) {
            this.status = status;
            this.body = body;
        }

        public Reply header(String name, String value) {
            headers.put(name, value);
            return this;
        }
    }

    /** 收到的请求 */
    public static class Recorded {
        public final String method;
        public final String pathAndQuery;
        public final String authorization;

        Recorded(String method, String pathAndQuery, String authorization) {
            this.method = method;
            this.pathAndQuery = pathAndQuery;
            this.authorization = authorization;
        }
    }

    private final HttpServer server;
    private final Map<String, Function<Recorded, Reply>> routes = new LinkedHashMap<>();
    private final List<Recorded> requests = Collections.synchronizedList(new ArrayList<>());

    public FakeRegistryServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public String hostPort() {
        return "127.0.0.1:" + server.getAddress().getPort();
    }

    public FakeRegistryServer on(String method, String pathAndQuery, Reply reply) {
        routes.put(method + " " + pathAndQuery, r -> reply);
        return this;
    }

    public FakeRegistryServer on(String method, String pathAndQuery, Function<Recorded, Reply> handler) {
        routes.put(method + " " + pathAndQuery, handler);
        return this;
    }

    public List<Recorded> requests() {
        return new ArrayList<>(requests);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String raw = exchange.getRequestURI().getRawPath();
        String query = exchange.getRequestURI().getRawQuery();
        String pathAndQuery = query == null ? raw : raw + "?" + query;
        Recorded recorded = new Recorded(exchange.getRequestMethod(), pathAndQuery,
                exchange.getRequestHeaders().getFirst("Authorization"));
        requests.add(recorded);
        Function<Recorded, Reply> handler = routes.get(exchange.getRequestMethod() + " " + pathAndQuery);
        Reply reply = handler == null ? new Reply(404, "{\"errors\":[{\"code\":\"NOT_FOUND\"}]}") : handler.apply(recorded);
        reply.headers.forEach((k, v) -> exchange.getResponseHeaders().add(k, v));
        byte[] bytes = reply.body == null ? new byte[0] : reply.body.getBytes(StandardCharsets.UTF_8);
        boolean head = "HEAD".equals(exchange.getRequestMethod());
        exchange.sendResponseHeaders(reply.status, head || bytes.length == 0 ? -1 : bytes.length);
        if (!head && bytes.length > 0) {
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
        exchange.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
