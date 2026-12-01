package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyGroupLeaderRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyGroupRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleCellRequest;
import com.jtzn.emergency.duty.pojo.request.dutySchedule.DutyScheduleGenerateRequest;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyLeaderCandidateVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleMetaVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyScheduleVO;
import com.jtzn.emergency.duty.service.DutyScheduleService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 值班安排接口。
 */
@RestController
@RequestMapping("/emgDutySchedule")
public class DutyScheduleController {

    @Resource
    private DutyScheduleService scheduleService;

    @GetMapping("/meta")
    @PreAuthorize("hasAuthority('emg:duty:schedule:list')")
    public ApiResult<DutyScheduleMetaVO> meta() {
        return ApiResult.ok(scheduleService.meta());
    }

    @GetMapping("/groups")
    @PreAuthorize("hasAuthority('emg:config:view')")
    public ApiResult<List<DutyGroup>> listGroups() {
        return ApiResult.ok(scheduleService.listGroups());
    }

    @GetMapping("/member-candidates")
    @PreAuthorize("hasAuthority('emg:config:view')")
    public ApiResult<List<DutyLeaderCandidateVO>> memberCandidates() {
        return ApiResult.ok(scheduleService.memberCandidates());
    }

    @PostMapping("/groups")
    @PreAuthorize("hasAuthority('emg:config:duty:group:create')")
    public ApiResult<Void> createGroup(@RequestBody @Valid DutyGroupRequest request) {
        request.setGroupId(null);
        scheduleService.saveGroup(request);
        return ApiResult.ok();
    }

    @PutMapping("/groups")
    @PreAuthorize("hasAuthority('emg:config:duty:group:edit')")
    public ApiResult<Void> updateGroup(@RequestBody @Valid DutyGroupRequest request) {
        scheduleService.saveGroup(request);
        return ApiResult.ok();
    }

    @DeleteMapping("/groups/{id}")
    @PreAuthorize("hasAuthority('emg:config:duty:group:delete')")
    public ApiResult<Void> deleteGroup(@PathVariable Long id) {
        scheduleService.deleteGroup(id);
        return ApiResult.ok();
    }

    @GetMapping("/groups/{id}/leader-candidates")
    @PreAuthorize("hasAuthority('emg:duty:schedule:leader')")
    public ApiResult<List<DutyLeaderCandidateVO>> leaderCandidates(@PathVariable Long id) {
        return ApiResult.ok(scheduleService.leaderCandidates(id));
    }

    @PutMapping("/groups/{id}/leader")
    @PreAuthorize("hasAuthority('emg:duty:schedule:leader')")
    public ApiResult<Void> setLeader(@PathVariable Long id,
                                     @RequestBody @Valid DutyGroupLeaderRequest request) {
        scheduleService.setLeader(id, request);
        return ApiResult.ok();
    }

    @GetMapping
    @PreAuthorize("hasAuthority('emg:duty:schedule:list')")
    public ApiResult<DutyScheduleVO> getSchedule(@RequestParam String month) {
        return ApiResult.ok(scheduleService.getSchedule(month));
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAuthority('emg:duty:schedule:generate')")
    public ApiResult<DutyScheduleVO> generate(@RequestBody @Valid DutyScheduleGenerateRequest request) {
        return ApiResult.ok(scheduleService.generate(request));
    }

    @PutMapping("/cell")
    @PreAuthorize("hasAuthority('emg:duty:schedule:edit')")
    public ApiResult<DutyScheduleVO> updateCell(@RequestBody @Valid DutyScheduleCellRequest request) {
        return ApiResult.ok(scheduleService.updateCell(request));
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAuthority('emg:duty:schedule:publish')")
    public ApiResult<Void> publish(@PathVariable Long id) {
        scheduleService.publish(id);
        return ApiResult.ok();
    }

    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasAuthority('emg:duty:schedule:withdraw')")
    public ApiResult<Void> withdraw(@PathVariable Long id) {
        scheduleService.withdraw(id);
        return ApiResult.ok();
    }
}
