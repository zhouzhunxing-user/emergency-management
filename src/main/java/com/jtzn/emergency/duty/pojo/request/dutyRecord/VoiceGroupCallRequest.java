package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 电话群呼参数。
 *
 * @param topic        群呼主题
 * @param announcement 播报内容
 * @param participants 群呼对象，至少 2 人
 */
public record VoiceGroupCallRequest(
        @NotBlank(message = "请填写群呼主题") @Size(max = 200) String topic,
        @Size(max = 500) String announcement,
        @NotEmpty(message = "请至少选择 2 个群呼对象") @Size(max = 100) List<@Valid VoiceParticipant> participants) {
}
