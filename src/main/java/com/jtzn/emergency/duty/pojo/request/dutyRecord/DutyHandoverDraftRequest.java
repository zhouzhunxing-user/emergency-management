package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import lombok.Data;

/**
 * 发起交接参数。
 */
@Data
public class DutyHandoverDraftRequest {

    /** 是否确认为非当班人员代为发起；当班值班长发起时无需传 */
    private Boolean proxy;
}
