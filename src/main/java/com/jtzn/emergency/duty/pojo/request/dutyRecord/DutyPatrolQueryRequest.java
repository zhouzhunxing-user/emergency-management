package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import lombok.Data;

import java.time.LocalDate;

/**
 * 日常巡查查询参数
 */
@Data
public class DutyPatrolQueryRequest {

    /** 日期，默认今天 */
    private LocalDate date;

    /** TODO/RECTIFYING/ACCEPTED */
    private String taskStatus;

    /** 按班次日期筛选（跨天夜班凌晨归前一日），传入时优先于 date */
    private LocalDate shiftDate;

    /** 按班次ID筛选 */
    private Long shiftId;
}
