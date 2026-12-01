package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 巡查异常上报参数
 */
@Data
public class DutyPatrolReportRequest {

    /** 问题类别：EQUIPMENT/ROAD */
    @NotBlank(message = "请选择问题类别")
    private String issueType;

    /** 发现问题 */
    @NotBlank(message = "请填写发现的问题")
    @jakarta.validation.constraints.Size(max = 1000)
    private String issueDesc;

    /** 整改责任人ID */
    @NotNull(message = "请选择整改责任人")
    private Long assigneeId;

    /** 整改时限 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime deadline;

    /** 视频画质及现场异常分类。 */
    private String videoQuality;
    @jakarta.validation.constraints.Size(max = 40)
    private String videoIssueType;

    /** 是否重点关注 */
    private Boolean focusFlag;
}
