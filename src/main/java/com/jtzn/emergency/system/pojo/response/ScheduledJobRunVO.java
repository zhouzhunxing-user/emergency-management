package com.jtzn.emergency.system.pojo.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 定时任务执行流水响应。
 */
@Data
public class ScheduledJobRunVO {

    /** 流水ID */
    private Long runId;

    /** 机构ID（GLOBAL任务为0） */
    private Long orgId;

    /** 机构名称 */
    private String orgName;

    /** 任务唯一编码 */
    private String jobCode;

    /** 触发方式：AUTO/MANUAL */
    private String triggerSource;

    /** 执行结果：SUCCESS/FAILED */
    private String status;

    /** 处理/提醒条数 */
    private Integer affectedCount;

    /** 耗时毫秒 */
    private Long durationMs;

    /** 执行摘要或异常原因 */
    private String message;

    /** 开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime startedAt;

    /** 结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime finishedAt;

    /** 操作人ID（手动执行时记录） */
    private Long operatorId;

    /** 操作人姓名（手动执行时记录） */
    private String operatorName;
}
