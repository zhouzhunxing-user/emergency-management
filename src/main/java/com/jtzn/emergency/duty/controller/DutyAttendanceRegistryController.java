package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendanceRegistryRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceRegistryVO;
import com.jtzn.emergency.duty.service.DutyAttendanceRegistryService;
import com.jtzn.emergency.duty.service.DutyDeviceCsv;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/emgDutyAttendance/registry")
public class DutyAttendanceRegistryController {
    private static final String LIST = "hasAuthority('emg:duty:attendance:registry:list')";
    private static final String EDIT = LIST + " and hasAuthority('emg:duty:attendance:registry:edit')";
    private static final String EXPORT = LIST + " and hasAuthority('emg:duty:attendance:registry:export')";
    private final DutyAttendanceRegistryService service;

    @GetMapping("/people")
    @PreAuthorize(LIST)
    public ApiResult<PageResult<AttendanceRegistryVO.Person>> people(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type) {
        return ApiResult.ok(service.people(page, size, keyword, type));
    }

    @GetMapping("/devices")
    @PreAuthorize(LIST)
    public ApiResult<PageResult<AttendanceRegistryVO.Device>> devices(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type) {
        return ApiResult.ok(service.devices(page, size, keyword, type));
    }

    @GetMapping("/options")
    @PreAuthorize(EDIT)
    public ApiResult<AttendanceRegistryVO.Options> options() {
        return ApiResult.ok(service.options());
    }

    @PutMapping("/people/{id}/assignment")
    @PreAuthorize(EDIT)
    public ApiResult<Void> assign(@PathVariable Long id, @Valid @RequestBody AttendanceRegistryRequest.Assignment request) {
        service.assign(id, request);
        return ApiResult.ok();
    }

    @PostMapping("/people")
    @PreAuthorize(EDIT)
    public ApiResult<Long> createPerson(@Valid @RequestBody AttendanceRegistryRequest.Person request) {
        return ApiResult.ok(service.savePerson(null, request));
    }

    @PutMapping("/people/{id}")
    @PreAuthorize(EDIT)
    public ApiResult<Long> updatePerson(@PathVariable Long id, @Valid @RequestBody AttendanceRegistryRequest.Person request) {
        return ApiResult.ok(service.savePerson(id, request));
    }

    @PostMapping("/devices")
    @PreAuthorize(EDIT)
    public ApiResult<Long> createDevice(@Valid @RequestBody AttendanceRegistryRequest.Device request) {
        return ApiResult.ok(service.saveDevice(null, request));
    }

    @PutMapping("/devices/{id}")
    @PreAuthorize(EDIT)
    public ApiResult<Long> updateDevice(@PathVariable Long id, @Valid @RequestBody AttendanceRegistryRequest.Device request) {
        return ApiResult.ok(service.saveDevice(id, request));
    }

    @GetMapping("/devices/template")
    @PreAuthorize(EDIT)
    public ApiResult<String> template() {
        return ApiResult.ok(DutyDeviceCsv.template());
    }

    @PostMapping("/devices/import")
    @PreAuthorize(EDIT)
    public ApiResult<Integer> importDevices(@RequestParam("file") MultipartFile file) {
        return ApiResult.ok(service.importDevices(file));
    }

    @GetMapping("/devices/export")
    @PreAuthorize(EXPORT)
    public ApiResult<String> exportDevices(@RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String type) {
        return ApiResult.ok(service.exportDevices(keyword, type));
    }
}
