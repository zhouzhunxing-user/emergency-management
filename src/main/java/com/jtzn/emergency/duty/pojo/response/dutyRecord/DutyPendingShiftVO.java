package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;

/**
 * 待交班班次：当前值班长已经下班但还没有交班的班次。
 */
@Data
public class DutyPendingShiftVO {

    /** 值班日期 */
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate dutyDate;

    /** 班次ID */
    private Long shiftId;

    /** 班次名称 */
    private String shiftName;

    /** 班次时段，如 08:00-16:00 */
    private String shiftTime;

    /** 下一班值班长ID */
    private Long nextLeaderId;

    /** 下一班值班长姓名 */
    private String nextLeaderName;

    /** 下一班未解析到值班长的原因 */
    private String nextHint;

    /** 该班次是否已有交接单 */
    private Long handoverId;

    /** 已有交接单的状态；无交接单时为空 */
    private String handoverStatus;
}
