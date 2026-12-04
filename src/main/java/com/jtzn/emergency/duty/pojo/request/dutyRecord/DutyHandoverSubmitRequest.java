package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 生成交接单参数。
 */
@Data
public class DutyHandoverSubmitRequest {

    /** 接班值班长ID */
    @NotNull(message = "请选择接班值班长")
    private Long incomingLeaderId;

    /** 代班说明：接班人不是排班下一班组长时填写 */
    @Size(max = 500, message = "代班说明不能超过500字")
    private String handoverNote;
    /** 值班记事 */
    @Size(max = 1000, message = "值班记事不能超过1000字")
    private String notes;
}
