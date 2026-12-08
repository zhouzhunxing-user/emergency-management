package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * 投诉工单动作参数。
 *
 * @param action           动作
 * @param version          版本号（乐观锁）
 * @param assigneeId       承办人
 * @param note             办理说明 / 强拆原因
 * @param publicFeedback   对外反馈
 * @param satisfactionScore 回访满意度 1~5
 * @param satisfactionNote  回访意见
 */
public record DutyComplaintActionRequest(
        @NotNull Action action,
        @NotNull @PositiveOrZero Integer version,
        @Positive Long assigneeId,
        @Size(max = 1000) String note,
        @Size(max = 500) String publicFeedback,
        @Min(value = 1, message = "满意度应为 1~5 星") @Max(value = 5, message = "满意度应为 1~5 星")
        Integer satisfactionScore,
        @Size(max = 500) String satisfactionNote) {

    /** 工单动作 */
    public enum Action {
        ASSIGN, START, PROGRESS, RESOLVE, FEEDBACK, RETURN, CANCEL, ISSUE_LOOKUP,
        /** 重推外部客服回写 */
        RESYNC_CALLBACK,
        /** 满意度回访 */
        REVISIT
    }
}
