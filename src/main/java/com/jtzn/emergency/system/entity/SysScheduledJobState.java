package com.jtzn.emergency.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 各机构任务最新运行状态实体，对应表 sys_scheduled_job_state。
 * <p>
 * 每 (org_id, job_code) 最多一行；手动执行不覆盖 last_auto_run_at，避免打乱定时节奏。
 */
@TableName("sys_scheduled_job_state")
@Data
@NoArgsConstructor
public class SysScheduledJobState {

    /** 状态ID */
    @TableId(type = IdType.AUTO)
    private Long stateId;

    /** 机构ID（GLOBAL任务固定为0） */
    private Long orgId;

    /** 任务唯一编码 */
    private String jobCode;

    /** 最近一次自动调度开始时间（手动执行不覆盖） */
    private LocalDateTime lastAutoRunAt;

    /** 最近一次执行时间（含自动与手动） */
    private LocalDateTime lastRunAt;

    /** 最近一次触发方式：AUTO/MANUAL */
    private String lastTriggerSource;

    /** 最近一次执行结果：SUCCESS/FAILED */
    private String lastStatus;

    /** 最近一次处理/提醒条数 */
    private Integer lastAffectedCount;

    /** 最近一次耗时毫秒 */
    private Long lastDurationMs;

    /** 最近一次执行摘要或异常原因 */
    private String lastMessage;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
