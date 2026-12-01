package com.jtzn.emergency.system.pojo.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计日志列表与详情响应。
 */
@Data
public class OperationLogVO {

    /** 主键ID */
    private Long logId;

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
    private Integer result;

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

    /** 是否已归档：0否，1是 */
    private Integer archived;

    /** 归档时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime archivedAt;

    /** 归档方式：AUTO 自动，MANUAL 手动，空为历史记录。 */
    private String archiveMode;

    /** 操作时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;

    /** 更新时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime updateTime;
}
