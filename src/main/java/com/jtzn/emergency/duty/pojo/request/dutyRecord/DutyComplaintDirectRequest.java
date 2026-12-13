package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 直接登记投诉工单参数。
 *
 * @param callerName    投诉人
 * @param contactNumber 联系电话
 * @param title         投诉事项
 * @param content       详情说明
 * @param callId        关联来电ID（从通信受理一键转投诉时必传，复用原通话与台账）
 * @param sourceOrderNo 外部工单号（选填）
 * @param assigneeId    直接分派对象（选填）
 * @param focusFlag     是否重点关注
 */
public record DutyComplaintDirectRequest(
        @NotBlank(message = "请填写投诉人") @Size(max = 50) String callerName,
        @Size(max = 50) String contactNumber,
        @NotBlank(message = "请填写投诉事项") @Size(max = 120) String title,
        @NotBlank(message = "请填写详情说明") @Size(max = 1000) String content,
        @Positive Long callId,
        @Size(max = 100) String sourceOrderNo,
        Long assigneeId,
        Boolean focusFlag) {
}
