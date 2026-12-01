package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record DutyTransferCreateRequest(
        @Positive Long callId,
        @NotBlank @Size(max = 24) String taskType,
        @NotBlank @Size(max = 120) String title,
        @NotBlank @Size(max = 2000) String description,
        @NotBlank String priority,
        @NotNull LocalDateTime dueAt,
        @NotNull @Positive Long assigneeId) {}
