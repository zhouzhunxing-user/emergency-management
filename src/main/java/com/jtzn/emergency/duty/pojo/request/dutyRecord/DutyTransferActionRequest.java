package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record DutyTransferActionRequest(
        @NotBlank String action,
        @NotNull @PositiveOrZero Integer version,
        @Size(max = 1200) String remark,
        @Size(max = 2000) String resolution,
        @Size(max = 1000) String customerFeedback,
        Integer satisfaction,
        @Positive Long assigneeId,
        @Size(max = 120) String title,
        @Size(max = 2000) String description,
        String priority,
        LocalDateTime dueAt) {}
