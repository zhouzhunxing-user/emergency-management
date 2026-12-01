package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;

/**
 * 排班问题。
 */
@Data
public class DutyScheduleIssueVO {

    /** 稳定规则编号，用于汇总和定位。 */
    private String code;

    /** 冲突关联班次日期。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate relatedDutyDate;

    /** 冲突关联班次ID。 */
    private Long relatedShiftId;

    /** 级别：BLOCKER阻塞，WARNING提醒 */
    private String level;

    /** 值班日期 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate dutyDate;

    /** 班次ID */
    private Long shiftId;

    /** 标题 */
    private String title;

    /** 说明 */
    private String detail;
}
