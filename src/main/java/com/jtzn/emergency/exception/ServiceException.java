package com.jtzn.emergency.exception;

import lombok.Getter;

/**
 * 业务异常
 */
@Getter
public class ServiceException extends RuntimeException {

    /** 序列化版本号 */
    private static final long serialVersionUID = 1L;

    /** 错误码 */
    private final Integer code;

    /**
     * 无参构造
     */
    public ServiceException() {
        super();
        this.code = null;
    }

    /**
     * 根据消息构造
     *
     * @param message 异常消息
     */
    public ServiceException(String message) {
        super(message);
        this.code = null;
    }

    /**
     * 根据消息和错误码构造
     *
     * @param message 异常消息
     * @param code    错误码
     */
    public ServiceException(String message, Integer code) {
        super(message);
        this.code = code;
    }
}
