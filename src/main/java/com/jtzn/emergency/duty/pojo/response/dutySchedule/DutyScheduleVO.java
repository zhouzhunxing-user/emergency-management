package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.entity.DutySpecialDate;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 月度排班响应。
 */
@Data
public class DutyScheduleVO {

    /** 排班ID */
    private Long scheduleId;

    /** 排班月份 */
    private String scheduleMonth;

    /** 状态：DRAFT草稿，PUBLISHED已发布 */
    private String status;

    /** 是否已发布 */
    private boolean published;

    /** 发布/变更版本号 */
    private Integer version;

    /** 最近发布人ID */
    private Long publishBy;

    /** 最近发布人姓名 */
    private String publishByName;

    /** 最近发布时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime publishTime;

    /** 发布后临时调班次数 */
    private Integer changeCount;

    /** 当月特殊日期 */
    private List<DutySpecialDate> specialDates;

    /** 本月参与班次ID，按显示顺序 */
    private List<Long> shiftIds;

    /** 当月班次快照，含已停用班次，保证历史排班不丢列 */
    private List<DutyShift> shifts;

    /** 应排岗位数 */
    private int requiredSlots;

    /** 已排岗位数 */
    private int assignedSlots;

    /** 覆盖率 */
    private int coveragePercent;

    /** 排班单元格 */
    private List<DutyScheduleCellVO> cells;

    /** 问题列表 */
    private List<DutyScheduleIssueVO> issues;
}
