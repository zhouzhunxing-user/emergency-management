package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 多人电话会议参数。
 *
 * @param topic        会议主题
 * @param participants 参会人，至少 2 人
 */
public record VoiceConferenceRequest(
        @NotBlank(message = "请填写会议主题") @Size(max = 200) String topic,
        @NotEmpty(message = "请至少选择 2 名参会人") @Size(max = 50) List<@Valid VoiceParticipant> participants) {
}
