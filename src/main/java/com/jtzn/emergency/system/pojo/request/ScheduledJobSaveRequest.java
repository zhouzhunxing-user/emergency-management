package com.jtzn.emergency.system.pojo.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 定时任务保存请求：目标机构由服务端根据会话与任务作用域决定，严禁前端传入。
 */
@Data
public class ScheduledJobSaveRequest {

    /** 任务唯一编码 */
    @NotBlank(message = "任务编码不能为空")
    private String jobCode;

    /** 触发类型：INTERVAL固定间隔/DAILY每日定时 */
    @NotBlank(message = "触发类型不能为空")
    private String triggerType;

    /** 间隔分钟数（1~10080，INTERVAL 时必填） */
    private Integer intervalMinutes;

    /** 每日执行时刻 HH:mm（DAILY 时必填） */
    private String dailyTime;

    /** 是否启用：1是0否 */
    private Integer enabled;
}
