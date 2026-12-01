package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DutyHandoverDecisionRequest {
    @Size(max = 500, message = "办理意见不能超过500字")
    private String opinion;
}
