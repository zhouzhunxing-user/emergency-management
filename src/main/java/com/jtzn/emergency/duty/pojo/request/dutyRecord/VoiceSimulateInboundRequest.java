package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.Size;

/**
 * 模拟呼入参数，全部可空，空值由系统轮换生成真实场景来电。
 *
 * @param callerName    来电人
 * @param contactNumber 来电号码
 * @param reason        来电事由
 */
public record VoiceSimulateInboundRequest(
        @Size(max = 50) String callerName,
        @Size(max = 50) String contactNumber,
        @Size(max = 200) String reason) {
}
