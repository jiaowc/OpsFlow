package com.opsflow.web.exception;

import com.opsflow.common.exception.AccessDeniedException;
import com.opsflow.common.exception.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.opsflow.web.audit.AuditLogInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.web.servlet.MultipartProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.unit.DataSize;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 全局异常处理器
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final ObjectMapper JSON = new ObjectMapper();

    /** 上传大小上限（spring.servlet.multipart），只用于提示文案；没有时用通用文案 */
    @Autowired(required = false)
    private MultipartProperties multipartProperties;

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDeniedException(AccessDeniedException e, HttpServletRequest request) {
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, e.getMessage());
        logger.warn("无权限: {}", e.getMessage());
        Map<String, Object> error = new HashMap<>();
        error.put("error", "无权限");
        error.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error);
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Map<String, Object>> handleBusinessException(BusinessException e, HttpServletRequest request) {
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, e.getMessage());
        logger.warn("业务错误: {}", e.getMessage());
        Map<String, Object> error = new HashMap<>();
        error.put("error", "业务错误");
        error.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgumentException(IllegalArgumentException e, HttpServletRequest request) {
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, e.getMessage());
        // 绝大多数来自接口参数校验，属于调用方错误：一行 WARN 带抛出位置，完整堆栈只在 DEBUG 输出
        StackTraceElement[] trace = e.getStackTrace();
        if (trace != null && trace.length > 0) {
            logger.warn("参数错误: {}（位置 {}）", e.getMessage(), trace[0]);
        } else {
            logger.warn("参数错误: {}", e.getMessage());
        }
        logger.debug("参数错误堆栈", e);
        Map<String, Object> error = new HashMap<>();
        error.put("error", "参数错误");
        error.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    /** 唯一键冲突：只告诉用户「已存在」，不回显 SQL */
    @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class)
    public ResponseEntity<Map<String, Object>> handleDuplicateKey(org.springframework.dao.DuplicateKeyException e, HttpServletRequest request) {
        logger.warn("唯一键冲突: {}", rootMessage(e));
        return badRequest(request, "参数错误", "名称或唯一标识已存在，请更换后重试");
    }

    /** 必填列为空、内容超长、外键约束等 */
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrity(org.springframework.dao.DataIntegrityViolationException e, HttpServletRequest request) {
        String root = rootMessage(e);
        logger.warn("数据完整性错误: {}", root);
        String message = "提交的数据不符合要求，请检查必填项和内容长度";
        if (root.contains("Data too long")) {
            message = "内容超出长度限制，请缩短后重试";
        } else if (root.contains("doesn't have a default value") || root.contains("cannot be null")) {
            message = "缺少必填项，请补全后重试";
        } else if (root.contains("Duplicate entry")) {
            message = "名称或唯一标识已存在，请更换后重试";
        }
        return badRequest(request, "参数错误", message);
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissingParameter(
            org.springframework.web.bind.MissingServletRequestParameterException e, HttpServletRequest request) {
        return badRequest(request, "参数错误", "缺少必填参数: " + e.getParameterName());
    }

    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException e, HttpServletRequest request) {
        return badRequest(request, "参数错误", "参数 " + e.getName() + " 格式不正确");
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleNotReadable(
            org.springframework.http.converter.HttpMessageNotReadableException e, HttpServletRequest request) {
        logger.warn("请求体无法解析: {}", rootMessage(e));
        return badRequest(request, "参数错误", "请求体格式不正确");
    }

    /** 接口不支持该请求方法：405，Allow 头列出支持的方法；属于调用方错误，只记一行 WARN */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException e, HttpServletRequest request) {
        String message = "接口不支持 " + e.getMethod() + " 请求";
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, message);
        logger.warn("请求方法不支持: {} {}", e.getMethod(), request.getRequestURI());
        Map<String, Object> error = new HashMap<>();
        error.put("error", "请求方法不支持");
        error.put("message", message);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED);
        Set<HttpMethod> allowed = e.getSupportedHttpMethods();
        if (allowed != null && !allowed.isEmpty()) {
            builder.allow(allowed.toArray(new HttpMethod[0]));
        }
        return builder.body(error);
    }

    /** 请求的 Content-Type 接口不支持：415，Accept 头列出支持的格式 */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException e, HttpServletRequest request) {
        MediaType contentType = e.getContentType();
        String actual = contentType != null ? contentType.getType() + "/" + contentType.getSubtype() : "未指定";
        List<MediaType> supported = e.getSupportedMediaTypes();
        String message = "接口不支持 Content-Type: " + actual;
        if (supported != null && !supported.isEmpty()) {
            message += "，请使用 " + MediaType.toString(supported);
        }
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, message);
        logger.warn("请求格式不支持: {} {}", actual, request.getRequestURI());
        Map<String, Object> error = new HashMap<>();
        error.put("error", "请求格式不支持");
        error.put("message", message);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        if (supported != null && !supported.isEmpty()) {
            builder.header(HttpHeaders.ACCEPT, MediaType.toString(supported));
        }
        return builder.body(error);
    }

    /**
     * 客户端要求的返回格式无法满足：406。
     * 不能再返回 ResponseEntity（又要按 Accept 协商，会再次失败成空正文），直接写 JSON 说明。
     */
    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public void handleMediaTypeNotAcceptable(HttpMediaTypeNotAcceptableException e,
                                             HttpServletRequest request, HttpServletResponse response) throws IOException {
        String message = "接口只能返回 JSON，请把 Accept 设为 application/json 或 */*";
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, message);
        logger.warn("返回格式不支持: Accept={} {}", request.getHeader(HttpHeaders.ACCEPT), request.getRequestURI());
        if (response.isCommitted()) {
            return;
        }
        Map<String, Object> error = new HashMap<>();
        error.put("error", "返回格式不支持");
        error.put("message", message);
        response.setStatus(HttpStatus.NOT_ACCEPTABLE.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(JSON.writeValueAsString(error));
    }

    /** 上传内容超过 spring.servlet.multipart 的大小限制：413，提示里写明上限 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleMaxUploadSize(
            MaxUploadSizeExceededException e, HttpServletRequest request) {
        String message = uploadLimitMessage();
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, message);
        logger.warn("上传文件过大: {} {}", request.getRequestURI(), rootMessage(e));
        Map<String, Object> error = new HashMap<>();
        error.put("error", "上传文件过大");
        error.put("message", message);
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(error);
    }

    /** 其他 multipart 解析失败（格式不对、流中断等） */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Map<String, Object>> handleMultipart(MultipartException e, HttpServletRequest request) {
        logger.warn("上传内容无法解析: {} {}", request.getRequestURI(), rootMessage(e));
        return badRequest(request, "参数错误", "上传内容格式不正确");
    }

    private String uploadLimitMessage() {
        List<String> limits = new ArrayList<>();
        if (multipartProperties != null) {
            if (isLimited(multipartProperties.getMaxFileSize())) {
                limits.add("单个文件不超过 " + formatSize(multipartProperties.getMaxFileSize()));
            }
            if (isLimited(multipartProperties.getMaxRequestSize())) {
                limits.add("整个请求不超过 " + formatSize(multipartProperties.getMaxRequestSize()));
            }
        }
        if (limits.isEmpty()) {
            return "上传内容超过大小限制";
        }
        return "上传内容超过大小限制：" + String.join("，", limits);
    }

    private static boolean isLimited(DataSize size) {
        return size != null && size.toBytes() > 0;
    }

    static String formatSize(DataSize size) {
        long bytes = size.toBytes();
        if (bytes % (1024L * 1024) == 0) {
            return (bytes / (1024L * 1024)) + "MB";
        }
        if (bytes % 1024 == 0) {
            return (bytes / 1024) + "KB";
        }
        return bytes + "B";
    }

    /** 其余数据库错误：详情只进日志，避免把 SQL 和表结构返回给前端 */
    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public ResponseEntity<Map<String, Object>> handleDataAccess(org.springframework.dao.DataAccessException e, HttpServletRequest request) {
        String message = "数据库操作失败，请稍后重试或联系管理员";
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, message);
        logger.error("数据库错误: {}", e.getMessage(), e);
        Map<String, Object> error = new HashMap<>();
        error.put("error", "服务器错误");
        error.put("message", message);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }

    private ResponseEntity<Map<String, Object>> badRequest(HttpServletRequest request, String title, String message) {
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, message);
        Map<String, Object> error = new HashMap<>();
        error.put("error", title);
        error.put("message", message);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    private static String rootMessage(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getMessage() != null ? root.getMessage() : root.getClass().getSimpleName();
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, Object>> handleRuntimeException(RuntimeException e, HttpServletRequest request) {
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, e.getMessage());
        logger.error("运行时错误: {}", e.getMessage(), e);
        Map<String, Object> error = new HashMap<>();
        error.put("error", "服务器错误");
        error.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleException(Exception e, HttpServletRequest request) {
        request.setAttribute(AuditLogInterceptor.ATTR_ERROR_MESSAGE, e.getMessage());
        logger.error("未知错误: {}", e.getMessage(), e);
        Map<String, Object> error = new HashMap<>();
        error.put("error", "未知错误");
        error.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }
}


