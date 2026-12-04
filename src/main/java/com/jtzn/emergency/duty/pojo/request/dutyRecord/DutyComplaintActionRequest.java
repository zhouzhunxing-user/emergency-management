package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record DutyComplaintActionRequest(
        @NotNull Action action,
        @NotNull @PositiveOrZero Integer version,
        @Positive Long assigneeId,
        @Size(max = 1000) String note,
        @Size(max = 500) String publicFeedback) {
    public enum Action { ASSIGN, START, PROGRESS, RESOLVE, FEEDBACK, RETURN, CANCEL, ISSUE_LOOKUP }
}
