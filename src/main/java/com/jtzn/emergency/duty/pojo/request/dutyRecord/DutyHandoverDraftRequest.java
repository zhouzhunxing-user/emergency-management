package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;

/**
 * 发起交接参数：不传日期与班次时按当前班次发起；传了则补交指定班次。
 */
@Data
public class DutyHandoverDraftRequest {

    /** 补交班次的日期 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate dutyDate;

    /** 补交班次的班次ID */
    private Long shiftId;
}
