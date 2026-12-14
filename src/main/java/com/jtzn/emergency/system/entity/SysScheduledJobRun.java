package com.jtzn.emergency.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 定时任务执行流水实体，对应表 sys_scheduled_job_run。
 */
@TableName("sys_scheduled_job_run")
@Data
@NoArgsConstructor
public class SysScheduledJobRun {

    /** 流水ID */
    @TableId(type = IdType.AUTO)
    private Long runId;

    /** 机构ID（GLOBAL任务固定为0） */
    private Long orgId;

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
    private LocalDateTime startedAt;

    /** 结束时间 */
    private LocalDateTime finishedAt;

    /** 操作人ID（手动执行时记录） */
    private Long operatorId;

    /** 操作人姓名（手动执行时记录） */
    private String operatorName;
}
