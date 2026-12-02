package com.opsflow.web.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 接口错误响应的唯一出口：返回体 {@code {"error","message"}}，并且<b>显式设成 application/json</b>。
 * <p>
 * Spring 写返回值时，响应已带具体的 Content-Type 就直接使用、不再按请求头 Accept 协商
 * （{@code AbstractMessageConverterMethodProcessor#writeWithMessageConverters}）。
 * 不设的话，Accept 为 xml、纯文本或浏览器的 text/html 时协商失败：错误处理方法自己抛异常，
 * Spring 认识的错误只剩状态码、正文为空，项目自己的异常更会被当成未处理而变成 500。
 * </p>
 * 405 的 Allow、415 的 Accept、企业版的 code/feature 等，在 {@link #status} 返回的 builder 上继续加。
 */
public final class ErrorResponses {

    private ErrorResponses() {
    }

    /** 错误返回体：error 是中文类别，message 是给用户看的说明 */
    public static Map<String, Object> body(String error, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", error);
        body.put("message", message);
        return body;
    }

    /** 已设好 Content-Type: application/json 的 builder，需要额外响应头或字段时用 */
    public static ResponseEntity.BodyBuilder status(HttpStatus status) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON);
    }

    /** 最常用：状态码 + {"error","message"} */
    public static ResponseEntity<Map<String, Object>> of(HttpStatus status, String error, String message) {
        return status(status).body(body(error, message));
    }
}
