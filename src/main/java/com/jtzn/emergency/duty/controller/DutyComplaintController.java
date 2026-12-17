package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyComplaintActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyComplaintDirectRequest;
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
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class DutyComplaintController {
    private final DutyComplaintService service;

    @GetMapping("/emgDutyComplaint/list")
    @PreAuthorize("hasAnyAuthority('emg:duty:comm:list', 'emg:duty:complaint:dispatch', 'emg:duty:complaint:work')")
    public ApiResult<PageResult<DutyComplaint>> list(@RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword, @RequestParam(defaultValue = "false") boolean mine,
            @RequestParam(required = false) String slaFilter,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(service.list(status, keyword, mine, slaFilter, page, size));
    }

    /** 顶部统计条全量计数：与列表同源筛选口径。 */
    @GetMapping("/emgDutyComplaint/summary")
    @PreAuthorize("hasAnyAuthority('emg:duty:comm:list', 'emg:duty:complaint:dispatch', 'emg:duty:complaint:work')")
    public ApiResult<Map<String, Long>> summary(@RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean mine,
            @RequestParam(required = false) String sourceChannel) {
        return ApiResult.ok(service.summary(keyword, mine, sourceChannel));
    }

    @GetMapping("/emgDutyComplaint/{id}")
    @PreAuthorize("hasAnyAuthority('emg:duty:comm:list', 'emg:duty:complaint:dispatch', 'emg:duty:complaint:work')")
    public ApiResult<DutyComplaintVO.Detail> detail(@PathVariable Long id) {
        return ApiResult.ok(service.detail(id));
    }

    @GetMapping("/emgDutyComplaint/candidates")
    @PreAuthorize("hasAuthority('emg:duty:complaint:dispatch')")
    public ApiResult<List<DutyComplaintVO.Candidate>> candidates() {
        return ApiResult.ok(service.candidates());
    }

    /** 直接登记投诉工单，同事务生成来电、信息记录与投诉单。 */
    @PostMapping("/emgDutyComplaint/direct")
    @PreAuthorize("hasAnyAuthority('emg:duty:comm:register', 'emg:duty:complaint:dispatch')")
    public ApiResult<DutyComplaintVO.Detail> direct(@Valid @RequestBody DutyComplaintDirectRequest request,
                                                    HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResult.ok(service.registerDirect(request));
    }

    /** 模拟接收客服工单，仅 MOCK 模式可用。 */
    @PostMapping("/emgDutyComplaint/simulate-push")
    @PreAuthorize("hasAuthority('emg:duty:complaint:dispatch')")
    public ApiResult<DutyComplaintVO.Detail> simulatePush(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResult.ok(service.simulatePush());
    }

    @PostMapping("/emgDutyComplaint/{id}/actions")
    @PreAuthorize("hasAnyAuthority('emg:duty:complaint:dispatch','emg:duty:complaint:work')")
    public ApiResult<DutyComplaintVO.ActionResult> act(@PathVariable Long id, @Valid @RequestBody DutyComplaintActionRequest request,
                                                       HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResult.ok(service.act(id, request));
    }

    /** 逻辑删除客服工单（仅待分派或已作废可删除）。 */
    @DeleteMapping("/emgDutyComplaint/{id}")
    @PreAuthorize("hasAuthority('emg:duty:complaint:delete')")
    public ApiResult<Void> delete(@PathVariable Long id, @RequestParam int version) {
        service.delete(id, version);
        return ApiResult.ok();
    }

    @PostMapping("/open/complaints/progress")
    public ApiResult<DutyComplaintVO.PublicProgress> lookup(@Valid @RequestBody LookupRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResult.ok(service.lookup(request.code()));
    }

    public record LookupRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{32}", message = "请输入完整的32位查询码") String code) {}
}
