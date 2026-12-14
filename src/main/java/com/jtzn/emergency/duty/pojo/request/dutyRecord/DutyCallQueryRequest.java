package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import lombok.Data;

import java.time.LocalDate;

/**
 * 通信受理查询参数
 */
@Data
public class DutyCallQueryRequest {

    /** 渠道：VOICE/CUSTOMER，空为全部 */
    private String channel;

    /** 日期，默认今天 */
    private LocalDate date;

    private LocalDate endDate;
    private String keyword;
    /** 精确号码，用于统计回查。 */
    private String contactNumber;
    /** 仅回查无号码的来电。 */
    private boolean missingNumber;

    /** 状态：WAITING/REGISTERED */
    private String callStatus;

    /** 按班次日期筛选（跨天夜班凌晨归前一日），传入时优先于 date/endDate */
    private LocalDate shiftDate;

    /** 按班次ID筛选 */
    private Long shiftId;
}
