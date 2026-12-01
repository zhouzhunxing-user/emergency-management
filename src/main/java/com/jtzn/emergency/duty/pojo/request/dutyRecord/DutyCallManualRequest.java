package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** 手工补录电话/传真或客服转办，并在同一事务落信息台账。 */
public record DutyCallManualRequest(
        @NotBlank @Pattern(regexp = "VOICE|CUSTOMER") String channel,
        @NotNull @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime callTime,
        @Size(max = 100) String callerName,
        @Size(max = 50) String contactNumber,
        @Size(max = 100) String workOrderNo,
        @NotNull @Valid DutyCallRegisterRequest registration
) { }
