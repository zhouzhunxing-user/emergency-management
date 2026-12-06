package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 交接用班次上下文：交出班次及其下一班次的班组值班长，用于按已发布排班带出交接双方。
 */
@Data
@NoArgsConstructor
public class DutyShiftContextVO {

    /** 是否解析到有效班次 */
    private boolean ready;

    /** 未就绪原因，就绪时为空 */
    private String hint;

    /** 交出班次ID */
    private Long shiftId;

    /** 交出班次名称 */
    private String shiftName;

    /** 交出班次时段，如 08:00-16:00 */
    private String shiftTime;

    /** 交出班次值班日期 */
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate dutyDate;

    /** 交出班次值班长ID，班组未排或未设组长时为空 */
    private Long leaderId;

    /** 交出班次值班长姓名 */
    private String leaderName;

    /** 下一班次ID */
    private Long nextShiftId;

    /** 下一班次名称 */
    private String nextShiftName;

    /** 下一班次时段 */
    private String nextShiftTime;

    /** 下一班次值班日期 */
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate nextDutyDate;

    /** 下一班次值班长ID，下一班未排班、未设组长或下月排班未发布时为空 */
    private Long nextLeaderId;

    /** 下一班次值班长姓名 */
    private String nextLeaderName;

    /** 下一班次值守班组ID，用于按接班班组取候选人 */
    private Long nextGroupId;

    /** 下一班次所属排班ID，用于按发布快照取接班班组人员 */
    private Long nextScheduleId;

    /** 下一班次未解析到值班长的原因 */
    private String nextHint;
    /** 本机构交接是否需要主管审核，默认 false */
    private boolean reviewRequired;
}
