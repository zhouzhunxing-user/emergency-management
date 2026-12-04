package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.duty.entity.DutyAttendanceApplication;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendanceApplicationRequest;
import com.jtzn.emergency.duty.service.DutyAttendanceApplicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/emgDutyAttendance/applications")
public class DutyAttendanceApplicationController {
    private final DutyAttendanceApplicationService service;

    @GetMapping
    @PreAuthorize("hasAnyAuthority('emg:duty:attendance:apply', 'emg:duty:attendance:approve')")
    public ApiResult<List<DutyAttendanceApplication>> list(@RequestParam(defaultValue = "false") boolean team,
                                                         @RequestParam String month) {
        return ApiResult.ok(service.list(team, month));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('emg:duty:attendance:apply')")
    public ApiResult<Long> submit(@RequestBody @Valid AttendanceApplicationRequest request) {
        return ApiResult.ok(service.submit(request));
    }

    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasAuthority('emg:duty:attendance:apply')")
    public ApiResult<Void> withdraw(@PathVariable Long id) {
        service.withdraw(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/revoke")
    @PreAuthorize("hasAnyAuthority('emg:duty:attendance:apply', 'emg:duty:attendance:approve')")
    public ApiResult<Void> revoke(@PathVariable Long id) {
        service.revoke(id);
        return ApiResult.ok(null);
    }

    @PostMapping("/{id}/review")
    @PreAuthorize("hasAuthority('emg:duty:attendance:approve')")
    public ApiResult<Void> review(@PathVariable Long id, @RequestBody @Valid AttendanceApplicationRequest.Review request) {
        service.review(id, request);
        return ApiResult.ok();
    }
}
