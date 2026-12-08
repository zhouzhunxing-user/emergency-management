package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 单人外呼参数。
 *
 * @param targetName    被叫人
 * @param contactNumber 被叫号码
 * @param note          呼叫说明
 */
public record VoiceDialRequest(
        @NotBlank(message = "请填写被叫人") @Size(max = 50) String targetName,
        @NotBlank(message = "请填写被叫号码") @Size(max = 50) String contactNumber,
        @Size(max = 200) String note) {
}
