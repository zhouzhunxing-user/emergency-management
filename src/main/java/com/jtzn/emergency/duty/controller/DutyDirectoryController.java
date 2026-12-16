package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.pojo.request.directory.DutyContactRequest;
import com.jtzn.emergency.duty.pojo.response.directory.DutyDirectoryVO.Contact;
import com.jtzn.emergency.duty.pojo.response.directory.DutyDirectoryVO.Employee;
import com.jtzn.emergency.duty.service.DutyDirectoryService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** 通信受理中的企业和个人通讯录。 */
@RestController
@RequestMapping("/emgDutyDirectory")
@RequiredArgsConstructor
public class DutyDirectoryController {
    private static final String LIST = "hasAuthority('emg:duty:directory:list')";
    private static final String EDIT = LIST + " and hasAuthority('emg:duty:directory:edit')";
    private static final String EXPORT = LIST + " and hasAuthority('emg:duty:directory:export')";
    private final DutyDirectoryService service;

    @GetMapping("/employees")
    @PreAuthorize(LIST)
    public ApiResult<PageResult<Employee>> employees(@RequestParam(required = false) @Size(max = 100) String keyword,
            @RequestParam(required = false) @Size(max = 100) String department,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(service.employees(keyword, department, page, size));
    }

    @GetMapping("/contacts")
    @PreAuthorize(LIST)
    public ApiResult<PageResult<Contact>> contacts(@RequestParam(required = false) @Size(max = 100) String keyword,
            @RequestParam(required = false) @Size(max = 40) String category,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(service.contacts(keyword, category, page, size));
    }

    @GetMapping("/categories")
    @PreAuthorize(LIST)
    public ApiResult<List<String>> categories() {
        return ApiResult.ok(service.categories());
    }

    /** 个人通讯录近 N 天生日提醒，全量聚合不受分页限制。 */
    @GetMapping("/contacts/birthdays")
    @PreAuthorize(LIST)
    public ApiResult<List<com.jtzn.emergency.duty.pojo.response.directory.DutyDirectoryVO.Birthday>> birthdays(
            @RequestParam(defaultValue = "30") @Min(1) @Max(366) int days) {
        return ApiResult.ok(service.upcomingBirthdays(days));
    }

    @PostMapping("/contacts")
    @PreAuthorize(EDIT)
    public ApiResult<Contact> create(@Valid @RequestBody DutyContactRequest request) {
        return ApiResult.ok(service.create(request));
    }

    @PutMapping("/contacts/{id}")
    @PreAuthorize(EDIT)
    public ApiResult<Contact> update(@PathVariable long id, @RequestParam @Min(0) @Max(2147483646) int version,
                                     @Valid @RequestBody DutyContactRequest request) {
        return ApiResult.ok(service.update(id, version, request));
    }

    @DeleteMapping("/contacts/{id}")
    @PreAuthorize(EDIT)
    public ApiResult<Void> delete(@PathVariable long id, @RequestParam @Min(0) int version) {
        service.delete(id, version);
        return ApiResult.ok();
    }

    @PostMapping("/contacts/import")
    @PreAuthorize(EDIT)
    public ApiResult<Integer> importContacts(@Valid @RequestBody DutyContactRequest.Batch request) {
        return ApiResult.ok(service.importContacts(request.contacts()));
    }

    @GetMapping("/contacts/export")
    @PreAuthorize(EXPORT)
    public void export(@RequestParam(required = false) @Size(max = 100) String keyword,
                       @RequestParam(required = false) @Size(max = 40) String category,
                       HttpServletResponse response) throws IOException {
        String csv = service.export(keyword, category);
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("个人通讯录.csv", StandardCharsets.UTF_8).build().toString());
        response.getOutputStream().write(csv.getBytes(StandardCharsets.UTF_8));
    }
}
