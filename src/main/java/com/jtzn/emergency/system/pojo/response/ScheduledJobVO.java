package com.jtzn.emergency.system.pojo.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 定时任务配置与运行状态响应。
 */
@Data
public class ScheduledJobVO {

    /** 任务唯一编码 */
    private String jobCode;

    /** 任务名称 */
    private String jobName;

    /** 任务说明 */
    private String description;

    /** 所属模块 */
    private String module;

    /** 作用域：ORG机构独立/GLOBAL平台全局 */
    private String scopeType;

    /** 是否启用：1是0否 */
    private Integer enabled;

    /** 触发类型：INTERVAL/DAILY */
    private String triggerType;

    /** 间隔分钟数 */
    private Integer intervalMinutes;

    /** 每日执行时刻 HH:mm */
    private String dailyTime;

    /** 排序 */
    private Integer sortOrder;

    /** 是否机构自定义覆盖（仅 ORG 任务有效） */
    private Boolean customized;

    /** 下次预计执行时间（北京时间） */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime nextRunAt;

    /** 最近一次执行时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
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
}
