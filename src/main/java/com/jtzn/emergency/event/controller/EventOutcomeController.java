package com.jtzn.emergency.event.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.service.EventOutcomeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 事件处置结果接口。
 */
@RestController
@RequestMapping("/emgEventOutcome")
@RequiredArgsConstructor
public class EventOutcomeController {

    private final EventOutcomeService eventOutcomeService;

    /**
     * 查询事件的处置结果。
     *
     * @param eventId 事件ID
     * @return 处置结果
     */
    @GetMapping("/by-event/{eventId}")
    @PreAuthorize("hasAnyAuthority('plan:event:list', 'plan:trace:view', 'event:outcome:edit', 'eval:task:view', 'emg:evaluation:effect:list', 'emg:evaluation:loss:list')")
    public ApiResult<EventOutcome> byEvent(@PathVariable Long eventId) {
        return ApiResult.ok(eventOutcomeService.byEvent(eventId));
    }

    /**
     * 保存处置结果。
     *
     * @param request 处置结果
     * @return 处置结果ID
     */
    @PutMapping
    @PreAuthorize("hasAuthority('event:outcome:edit')")
    public ApiResult<Long> save(@RequestBody EventOutcome request) {
        return ApiResult.ok(eventOutcomeService.save(request));
    }

    /**
     * 确认处置结果。
     *
     * @param id 处置结果ID
     * @return 空结果
     */
    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasAuthority('event:outcome:edit')")
    public ApiResult<Void> confirm(@PathVariable Long id) {
        eventOutcomeService.confirm(id);
        return ApiResult.ok();
    }
}
