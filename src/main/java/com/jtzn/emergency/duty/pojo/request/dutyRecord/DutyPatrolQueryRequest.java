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
}
