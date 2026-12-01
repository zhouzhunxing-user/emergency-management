package com.jtzn.emergency.exception;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.constant.HttpStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 全局异常处理器
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 参数验证失败前缀 */
    private static final String PARAM_VALIDATION_FAILED = "参数验证失败: ";

    /**
     * 收集字段校验错误
     *
     * @param fieldErrors 字段错误列表
     * @return 拼接后的错误消息
     */
    private String collectFieldErrors(List<FieldError> fieldErrors) {
        return fieldErrors.stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
    }

    /**
     * 处理请求参数验证异常（@RequestBody + @Valid）
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ApiResult<String> handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        log.warn("参数验证失败: {}", e.getMessage());
        String message = collectFieldErrors(e.getBindingResult().getFieldErrors());
        return ApiResult.failed(PARAM_VALIDATION_FAILED + message, null);
    }

    /**
     * 处理绑定异常（表单提交 + @Valid）
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(BindException.class)
    public ApiResult<String> handleBindException(BindException e) {
        log.warn("参数绑定失败: {}", e.getMessage());
        String message = collectFieldErrors(e.getBindingResult().getFieldErrors());
        return ApiResult.failed(PARAM_VALIDATION_FAILED + message, null);
    }

    /**
     * 处理约束违反异常（单个参数验证）
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ApiResult<String> handleConstraintViolationException(ConstraintViolationException e) {
        log.warn("约束验证失败: {}", e.getMessage());
        String message = e.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.joining("; "));
        return ApiResult.failed(PARAM_VALIDATION_FAILED + message, null);
    }

    /**
     * 处理请求体格式错误（JSON 解析失败）
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ApiResult<String> handleHttpMessageNotReadableException(HttpMessageNotReadableException e) {
        log.warn("请求体格式错误: {}", e.getMessage());
        return ApiResult.failed("请求参数格式错误", null);
    }

    /**
     * 处理缺少必要请求参数
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ApiResult<String> handleMissingServletRequestParameterException(MissingServletRequestParameterException e) {
        log.warn("缺少请求参数: {}", e.getMessage());
        return ApiResult.failed("缺少必要参数: " + e.getParameterName(), null);
    }

    /**
     * 处理请求方法不支持
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ApiResult<String> handleHttpRequestMethodNotSupportedException(HttpRequestMethodNotSupportedException e) {
        log.warn("请求方法不支持: {}", e.getMessage());
        return ApiResult.failed("不支持的请求方法: " + e.getMethod(), null);
    }

    /**
     * 处理路径参数类型不匹配
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ApiResult<String> handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException e) {
        log.warn("路径参数类型错误: {}={}", e.getName(), e.getValue());
        return ApiResult.error("400", "请求参数类型错误: " + e.getName(), null);
    }

    /**
     * 处理不存在的接口或静态资源
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ApiResult<String> handleNoResourceFoundException(NoResourceFoundException e) {
        log.warn("接口或资源不存在: {}", e.getResourcePath());
        return ApiResult.error("404", "接口或资源不存在", null);
    }

    /**
     * 处理业务异常
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(ServiceException.class)
    public ApiResult<String> handleServiceException(ServiceException e) {
        if (e.getCode() != null) {
            log.warn("业务异常 [{}]: {}", e.getCode(), e.getMessage());
            return ApiResult.<String>builder()
                    .status(String.valueOf(e.getCode()))
                    .msg(e.getMessage())
                    .data(null)
                    .time(new Date())
                    .build();
        }
        log.warn("业务异常: {}", e.getMessage());
        return ApiResult.error(String.valueOf(HttpStatus.BAD_REQUEST), e.getMessage(), null);
    }

    /**
     * 处理请求内容类型不支持
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ApiResult<String> handleHttpMediaTypeNotSupportedException(HttpMediaTypeNotSupportedException e) {
        log.warn("请求内容类型不支持: {}", e.getContentType());
        return ApiResult.error(String.valueOf(HttpStatus.BAD_REQUEST), "请求格式不正确，请以 JSON 提交", null);
    }

    /**
     * 处理认证异常
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(AuthenticationException.class)
    public ApiResult<String> handleAuthenticationException(AuthenticationException e) {
        return ApiResult.error("401", "登录已失效或未登录", null);
    }

    /**
     * 处理权限不足异常
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ApiResult<String> handleAccessDeniedException(AccessDeniedException e) {
        log.warn("访问被拒绝：{}", e.getMessage());
        String detail = e.getMessage();
        boolean generic = detail == null || detail.isBlank()
                || "Access Denied".equalsIgnoreCase(detail)
                || "Forbidden".equalsIgnoreCase(detail);
        return ApiResult.error("403", generic ? "无权访问该资源" : detail, null);
    }

    /**
     * 处理其他未知异常
     *
     * @param e 异常
     * @return 统一响应
     */
    @ExceptionHandler(Exception.class)
    public ApiResult<String> handleException(Exception e) {
        log.error("系统异常: ", e);
        return ApiResult.failed("系统异常，请联系管理员", null);
    }
}
