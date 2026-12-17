package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyTransferActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyTransferCreateRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyTransferVO;
import com.jtzn.emergency.duty.service.DutyTransferService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/emgDutyTransfer")
@RequiredArgsConstructor
public class DutyTransferController {
    private final DutyTransferService service;

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('emg:duty:comm:list', 'emg:duty:transfer:dispatch', "
            + "'emg:duty:transfer:approve', 'emg:duty:transfer:work')")
    public ApiResult<PageResult<DutyTransferTask>> list(@RequestParam(required=false) String status,
            @RequestParam(required=false) String keyword, @RequestParam(defaultValue="false") boolean mine,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return ApiResult.ok(service.list(status, keyword, mine, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('emg:duty:comm:list', 'emg:duty:transfer:dispatch', "
            + "'emg:duty:transfer:approve', 'emg:duty:transfer:work')")
    public ApiResult<DutyTransferVO> detail(@PathVariable Long id) { return ApiResult.ok(service.detail(id)); }

    @GetMapping("/candidates")
    @PreAuthorize("hasAuthority('emg:duty:transfer:dispatch')")
    public ApiResult<List<DutyTransferVO.Candidate>> candidates() { return ApiResult.ok(service.candidates()); }

    @PostMapping
    @PreAuthorize("hasAuthority('emg:duty:transfer:dispatch')")
    public ApiResult<DutyTransferVO> create(@Valid @RequestBody DutyTransferCreateRequest request) { return ApiResult.ok(service.create(request)); }

    @PostMapping("/{id}/actions")
    @PreAuthorize("hasAuthority('emg:duty:transfer:dispatch') or hasAuthority('emg:duty:transfer:approve') or hasAuthority('emg:duty:transfer:work')")
    public ApiResult<DutyTransferVO> act(@PathVariable Long id, @Valid @RequestBody DutyTransferActionRequest request) {
        return ApiResult.ok(service.act(id, request));
    }

    /** 逻辑删除转接协同任务（仅待审批、已退回或已撤回可删除）。 */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('emg:duty:transfer:delete')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResult.ok();
    }
}
