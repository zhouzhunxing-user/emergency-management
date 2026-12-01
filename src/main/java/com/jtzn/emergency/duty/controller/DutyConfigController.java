package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.duty.entity.DutyAttendanceRule;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.entity.DutySpecialDate;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutyAttendanceRuleRequest;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutyShiftRequest;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutySpecialDateRequest;
import com.jtzn.emergency.duty.service.DutyConfigService;
import com.jtzn.emergency.duty.service.DutyPatrolPlanService;
import com.jtzn.emergency.duty.pojo.request.dutyConfig.DutyPatrolPlanRequest;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 值守业务配置接口。
 */
@RestController
@RequestMapping("/emgDutyConfig")
public class DutyConfigController {

    @Resource
    private DutyConfigService dutyConfigService;

    @GetMapping("/shifts")
    @PreAuthorize("hasAuthority('emg:config:view')")
    public ApiResult<List<DutyShift>> listShifts() {
        return ApiResult.ok(dutyConfigService.listShifts());
    }

    @PostMapping("/shifts")
    @PreAuthorize("hasAuthority('emg:config:duty:shift:create')")
    public ApiResult<Void> addShift(@RequestBody @Valid DutyShiftRequest request) {
        dutyConfigService.addShift(request);
        return ApiResult.ok();
    }

    @PutMapping("/shifts")
    @PreAuthorize("hasAuthority('emg:config:duty:shift:edit')")
    public ApiResult<Void> updateShift(@RequestBody @Valid DutyShiftRequest request) {
        dutyConfigService.updateShift(request);
        return ApiResult.ok();
    }

    @DeleteMapping("/shifts/{id}")
    @PreAuthorize("hasAuthority('emg:config:duty:shift:delete')")
    public ApiResult<Void> deleteShift(@PathVariable Long id) {
        dutyConfigService.deleteShift(id);
        return ApiResult.ok();
    }

    @GetMapping("/shifts/export")
    @PreAuthorize("hasAuthority('emg:config:view')")
    public ResponseEntity<byte[]> exportShifts() {
        return csv("duty-shifts.csv", dutyConfigService.exportShiftsCsv());
    }

    @GetMapping("/shifts/template")
    @PreAuthorize("hasAuthority('emg:config:duty:shift:create')")
    public ResponseEntity<byte[]> shiftTemplate() {
        return csv("duty-shift-template.csv", dutyConfigService.shiftTemplateCsv());
    }

    @PostMapping("/shifts/import")
    @PreAuthorize("hasAuthority('emg:config:duty:shift:create')")
    public ApiResult<Integer> importShifts(@RequestParam("file") MultipartFile file) {
        return ApiResult.ok(dutyConfigService.importShifts(file));
    }

    private ResponseEntity<byte[]> csv(String fileName, String content) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/attendance-rule")
    @PreAuthorize("hasAuthority('emg:config:view')")
    public ApiResult<DutyAttendanceRule> getAttendanceRule() {
        return ApiResult.ok(dutyConfigService.getAttendanceRule());
    }

    @PutMapping("/attendance-rule")
    @PreAuthorize("hasAuthority('emg:config:duty:rule:edit')")
    public ApiResult<Void> saveAttendanceRule(@RequestBody @Valid DutyAttendanceRuleRequest request) {
        dutyConfigService.saveAttendanceRule(request);
        return ApiResult.ok();
    }

    @GetMapping("/special-dates")
    @PreAuthorize("hasAuthority('emg:config:view')")
    public ApiResult<List<DutySpecialDate>> listSpecialDates() {
        return ApiResult.ok(dutyConfigService.listSpecialDates());
    }

    @PostMapping("/special-dates")
    @PreAuthorize("hasAuthority('emg:config:duty:date:create')")
    public ApiResult<Void> addSpecialDate(@RequestBody @Valid DutySpecialDateRequest request) {
        dutyConfigService.addSpecialDate(request);
        return ApiResult.ok();
    }

    @PutMapping("/special-dates")
    @PreAuthorize("hasAuthority('emg:config:duty:date:edit')")
    public ApiResult<Void> updateSpecialDate(@RequestBody @Valid DutySpecialDateRequest request) {
        dutyConfigService.updateSpecialDate(request);
        return ApiResult.ok();
    }

    @DeleteMapping("/special-dates/{id}")
    @PreAuthorize("hasAuthority('emg:config:duty:date:delete')")
    public ApiResult<Void> deleteSpecialDate(@PathVariable Long id) {
        dutyConfigService.deleteSpecialDate(id);
        return ApiResult.ok();
    }
    @Resource
    private DutyPatrolPlanService patrolPlanService;

    @GetMapping("/patrol-plans")
    @PreAuthorize("hasAuthority('emg:config:view')")
    public ApiResult<List<DutyPatrolPlanService.PlanRow>> patrolPlans() {
        return ApiResult.ok(patrolPlanService.list());
    }

    @GetMapping("/patrol-plans/owners")
    @PreAuthorize("hasAuthority('emg:config:duty:patrol:edit')")
    public ApiResult<List<DutyPatrolPlanService.OwnerOption>> patrolOwners() {
        return ApiResult.ok(patrolPlanService.owners());
    }

    @GetMapping("/patrol-plans/cameras")
    @PreAuthorize("hasAuthority('emg:config:duty:patrol:edit')")
    public ApiResult<List<DutyPatrolPlanService.CameraOption>> patrolCameras() {
        return ApiResult.ok(patrolPlanService.cameras());
    }

    @PostMapping("/patrol-plans")
    @PreAuthorize("hasAuthority('emg:config:duty:patrol:edit')")
    public ApiResult<Long> createPatrolPlan(@RequestBody @Valid DutyPatrolPlanRequest request) {
        return ApiResult.ok(patrolPlanService.save(null, request));
    }

    @PutMapping("/patrol-plans/{id}")
    @PreAuthorize("hasAuthority('emg:config:duty:patrol:edit')")
    public ApiResult<Long> updatePatrolPlan(@PathVariable Long id, @RequestBody @Valid DutyPatrolPlanRequest request) {
        return ApiResult.ok(patrolPlanService.save(id, request));
    }
}
