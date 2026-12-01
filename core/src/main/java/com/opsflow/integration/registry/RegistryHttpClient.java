package com.opsflow.integration.registry;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 镜像仓库 HTTP 调用（JDK HttpClient）：不因 4xx/5xx 抛异常，由调用方按状态码处理；超时可配置。
 */
@org.springframework.stereotype.Component
public class RegistryHttpClient {

    private final HttpClient client;
    private final Duration readTimeout;

    public RegistryHttpClient(
            @Value("${opsflow.registry.connect-timeout-ms:5000}") long connectTimeoutMs,
            @Value("${opsflow.registry.read-timeout-ms:30000}") long readTimeoutMs) {
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.readTimeout = Duration.ofMillis(readTimeoutMs);
    }

    public Response get(String url, Map<String, String> headers) {
        return send("GET", url, headers);
    }

    public Response head(String url, Map<String, String> headers) {
        return send("HEAD", url, headers);
    }

    private Response send(String method, String url, Map<String, String> headers) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(readTimeout)
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (headers != null) {
            headers.forEach(builder::header);
        }
        try {
            HttpResponse<String> response = client.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Response(response.statusCode(), response.body(), response.headers().map());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RegistryException("请求镜像仓库被中断: " + url, e);
        } catch (Exception e) {
            throw new RegistryException("无法连接镜像仓库: " + e.getMessage(), e);
        }
    }

    public static String basicAuth(String username, String password) {
        String raw = username + ":" + password;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    @Getter
    public static class Response {
        private final int status;
        private final String body;
        private final Map<String, List<String>> headers;

        public Response(int status, String body, Map<String, List<String>> headers) {
            this.status = status;
            this.body = body;
            this.headers = headers == null ? Collections.emptyMap() : headers;
        }

        public boolean isSuccess() {
            return status >= 200 && status < 300;
        }

        /** 不区分大小写取第一个响应头 */
        public Optional<String> header(String name) {
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)
                        && entry.getValue() != null && !entry.getValue().isEmpty()) {
                    return Optional.ofNullable(entry.getValue().get(0));
                }
            }
            return Optional.empty();
        }
    }
}
