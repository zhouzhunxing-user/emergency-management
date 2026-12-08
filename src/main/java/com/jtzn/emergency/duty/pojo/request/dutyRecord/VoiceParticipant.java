package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 电话会议 / 群呼参会人。
 *
 * @param name  姓名
 * @param phone 号码
 * @param dept  单位或部门
 */
public record VoiceParticipant(
        @NotBlank(message = "参会人姓名不能为空") @Size(max = 50) String name,
        @NotBlank(message = "参会人号码不能为空") @Size(max = 50) String phone,
        @Size(max = 100) String dept) {
}
