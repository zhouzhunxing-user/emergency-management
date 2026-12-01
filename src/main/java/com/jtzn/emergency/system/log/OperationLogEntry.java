package com.jtzn.emergency.system.log;

import lombok.Data;

/**
 * 操作日志记录入参，供切面与认证流程写入。
 */
@Data
public class OperationLogEntry {

    /** 操作机构ID */
    private Long orgId;

    /** 操作机构名称 */
    private String orgName;

    /** 操作人ID */
    private Long operatorId;

    /** 操作人姓名 */
    private String operatorName;

    /** 操作时所属班次 */
    private String shiftName;

    /** 模块 */
    private String module;

    /** 动作 */
    private String action;

    /** 对象类型 */
    private String objectType;

    /** 对象ID */
    private String objectId;

    /** 对象标识（业务编号或名称） */
    private String objectLabel;

    /** 操作摘要 */
    private String summary;

    /** 提交内容（变更后取值） */
    private String changeContent;

    /** 结果：1成功，0失败 */
    private Integer result = 1;

    /** 失败原因 */
    private String errorMsg;

    /** 请求路径 */
    private String requestUri;

    /** 请求方法 */
    private String requestMethod;

    /** 客户端IP */
    private String clientIp;

    /** 耗时毫秒 */
    private Integer durationMs;
}
