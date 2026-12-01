package com.jtzn.emergency.common;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.constant.HttpStatus;
import lombok.Builder;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.io.Serializable;
import java.util.Date;

/**
 * 统一响应结果
 *
 * @param <T> 响应数据类型
 */
@Data
@Builder
public class ApiResult<T> implements Serializable {

    /** 成功消息前缀 */
    private static final String SUCCESS_MSG = "成功";
    /** 失败消息前缀 */
    private static final String FAILED_MSG = "失败";
    /** 默认操作成功消息 */
    private static final String OPERATION_SUCCESS = "操作成功";
    /** 默认操作失败消息 */
    private static final String OPERATION_FAILED = "操作失败";

    /** 响应码：200 表示成功，其他表示失败 */
    private String status;

    /** 响应消息 */
    private String msg;

    /** 响应数据 */
    private T data;

    /** 响应时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date time;

    /**
     * 根据条件判断，返回操作结果
     *
     * @param flag      操作是否成功
     * @param msgPrefix 消息前缀
     * @return 统一响应结果
     */
    public static ApiResult<Void> result(Boolean flag, String msgPrefix) {
        if (flag) {
            return ok(msgPrefix + SUCCESS_MSG, null);
        }
        return failed(msgPrefix + FAILED_MSG, null);
    }

    /**
     * 操作成功，无返回数据
     *
     * @return 统一响应结果
     */
    public static ApiResult<Void> ok() {
        return ApiResult.<Void>builder()
                .status(String.valueOf(HttpStatus.SUCCESS))
                .msg(OPERATION_SUCCESS)
                .data(null)
                .time(new Date())
                .build();
    }

    /**
     * 操作成功，含返回数据
     *
     * @param data 响应数据
     * @param <T>  响应数据类型
     * @return 统一响应结果
     */
    public static <T> ApiResult<T> ok(T data) {
        return ApiResult.<T>builder()
                .status(String.valueOf(HttpStatus.SUCCESS))
                .msg(OPERATION_SUCCESS)
                .data(data)
                .time(new Date())
                .build();
    }

    /**
     * 操作成功，含自定义消息和返回数据
     *
     * @param msg  自定义消息
     * @param data 响应数据
     * @param <T>  响应数据类型
     * @return 统一响应结果
     */
    public static <T> ApiResult<T> ok(String msg, T data) {
        if (msg == null) {
            msg = OPERATION_SUCCESS;
        }
        return ApiResult.<T>builder()
                .status(String.valueOf(HttpStatus.SUCCESS))
                .msg(msg)
                .data(data)
                .time(new Date())
                .build();
    }

    /**
     * 操作失败，无返回数据
     *
     * @return 统一响应结果
     */
    public static ApiResult<Void> failed() {
        return ApiResult.<Void>builder()
                .status(String.valueOf(HttpStatus.ERROR))
                .msg(OPERATION_FAILED)
                .data(null)
                .time(new Date())
                .build();
    }

    /**
     * 操作失败，含返回数据
     *
     * @param data 响应数据
     * @param <T>  响应数据类型
     * @return 统一响应结果
     */
    public static <T> ApiResult<T> failed(T data) {
        return ApiResult.<T>builder()
                .status(String.valueOf(HttpStatus.ERROR))
                .msg(OPERATION_FAILED)
                .data(data)
                .time(new Date())
                .build();
    }

    /**
     * 操作失败，含自定义消息和返回数据
     *
     * @param msg  自定义消息
     * @param data 响应数据
     * @param <T>  响应数据类型
     * @return 统一响应结果
     */
    public static <T> ApiResult<T> failed(String msg, T data) {
        if (msg == null) {
            msg = OPERATION_FAILED;
        }
        return ApiResult.<T>builder()
                .status(String.valueOf(HttpStatus.ERROR))
                .msg(msg)
                .data(data)
                .time(new Date())
                .build();
    }

    /**
     * 返回指定状态码的失败结果
     *
     * @param status 状态码
     * @param msg 响应消息
     * @param data 响应数据
     * @param <T> 响应数据类型
     * @return 统一响应结果
     */
    public static <T> ApiResult<T> error(String status, String msg, T data) {
        return ApiResult.<T>builder()
                .status(status)
                .msg(msg)
                .data(data)
                .time(new Date())
                .build();
    }
}
