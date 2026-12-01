package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 提交、通过或退回巡查任务。 */
public record DutyPatrolReviewRequest(@NotBlank @Pattern(regexp = "SUBMIT|APPROVED|RETURNED") String action,
                                       @Size(max = 500) String remark,
                                       @Valid DutyPatrolCreateRequest revision) {
}
