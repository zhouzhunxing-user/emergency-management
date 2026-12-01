package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyComplaintActionRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyComplaintVO;
import com.jtzn.emergency.duty.service.DutyComplaintService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class DutyComplaintController {
    private final DutyComplaintService service;

    @GetMapping("/emgDutyComplaint/list")
    @PreAuthorize("hasAuthority('emg:duty:comm:list')")
    public ApiResult<PageResult<DutyComplaint>> list(@RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword, @RequestParam(defaultValue = "false") boolean mine,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(service.list(status, keyword, mine, page, size));
    }

    @GetMapping("/emgDutyComplaint/{id}")
    @PreAuthorize("hasAuthority('emg:duty:comm:list')")
    public ApiResult<DutyComplaintVO.Detail> detail(@PathVariable Long id) {
        return ApiResult.ok(service.detail(id));
    }

    @GetMapping("/emgDutyComplaint/candidates")
    @PreAuthorize("hasAuthority('emg:duty:complaint:dispatch')")
    public ApiResult<List<DutyComplaintVO.Candidate>> candidates() {
        return ApiResult.ok(service.candidates());
    }

    @PostMapping("/emgDutyComplaint/{id}/actions")
    @PreAuthorize("hasAuthority('emg:duty:comm:list') and hasAnyAuthority('emg:duty:complaint:dispatch','emg:duty:complaint:work')")
    public ApiResult<DutyComplaintVO.ActionResult> act(@PathVariable Long id, @Valid @RequestBody DutyComplaintActionRequest request,
                                                       HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResult.ok(service.act(id, request));
    }

    @PostMapping("/open/complaints/progress")
    public ApiResult<DutyComplaintVO.PublicProgress> lookup(@Valid @RequestBody LookupRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResult.ok(service.lookup(request.code()));
    }

    public record LookupRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{32}", message = "请输入完整的32位查询码") String code) {}
}
