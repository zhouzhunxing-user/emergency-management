package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 值班长语音调度控制参数。
 *
 * @param action MONITOR/BARGE_IN/FORCE_DISCONNECT
 * @param remark 调度说明；强拆必填原因
 */
public record VoiceControlRequest(
        @NotBlank(message = "请选择调度动作") String action,
        @Size(max = 200) String remark) {
}
