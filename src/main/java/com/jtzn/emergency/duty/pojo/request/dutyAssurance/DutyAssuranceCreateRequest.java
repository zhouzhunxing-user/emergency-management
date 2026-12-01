package com.jtzn.emergency.duty.pojo.request.dutyAssurance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 新建保障任务请求。
 */
@Data
public class DutyAssuranceCreateRequest {

    /** 任务类别 */
    @NotBlank(message = "请选择任务类别")
    @Size(max = 40, message = "任务类别不能超过40字")
    private String category;

    /** 任务标题 */
    @NotBlank(message = "请填写任务标题")
    @Size(max = 200, message = "任务标题不能超过200字")
    private String title;

    /** 任务描述 */
    @Size(max = 2000, message = "任务描述不能超过2000字")
    private String description;

    /** 优先级 */
    private String priority;

    /** 承办人 */
    @NotNull(message = "请选择承办人")
    private Long ownerId;

    /** 计划开始时间 */
    private LocalDateTime startAt;

    /** 完成时限 */
    @NotNull(message = "请选择完成时限")
    private LocalDateTime dueAt;
}
