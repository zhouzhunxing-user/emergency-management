package com.jtzn.emergency.resource.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.resource.entity.ResourceSetting;
import com.jtzn.emergency.resource.entity.ResourceTemplate;
import com.jtzn.emergency.resource.service.ResourceSettingService;
import com.jtzn.emergency.resource.service.TemplateService;
import jakarta.annotation.Resource;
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

import java.util.List;

/**
 * 应急资源统一配置与业务模板。
 */
@RestController
@RequestMapping("/emgResourceSetting")
public class ResourceSettingController {

    @Resource
    private ResourceSettingService settingService;

    @Resource
    private TemplateService templateService;

    @GetMapping
    @PreAuthorize("hasAuthority('resource:setting:edit')")
    public ApiResult<ResourceSetting> get() {
        return ApiResult.ok(settingService.get());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('resource:setting:edit')")
    public ApiResult<Void> save(@RequestBody ResourceSetting request) {
        settingService.save(request);
        return ApiResult.ok();
    }

    @GetMapping("/templates")
    @PreAuthorize("hasAnyAuthority('resource:setting:edit', 'resource:template:edit')")
    public ApiResult<List<ResourceTemplate>> templates(@RequestParam(required = false) String type) {
        return ApiResult.ok(templateService.list(type));
    }

    @PostMapping("/templates")
    @PreAuthorize("hasAuthority('resource:template:edit')")
    public ApiResult<Long> addTemplate(@RequestBody ResourceTemplate request) {
        return ApiResult.ok(templateService.save(request));
    }

    @PutMapping("/templates")
    @PreAuthorize("hasAuthority('resource:template:edit')")
    public ApiResult<Long> editTemplate(@RequestBody ResourceTemplate request) {
        return ApiResult.ok(templateService.save(request));
    }

    @DeleteMapping("/templates/{id}")
    @PreAuthorize("hasAuthority('resource:template:edit')")
    public ApiResult<Void> deleteTemplate(@PathVariable Long id) {
        templateService.delete(id);
        return ApiResult.ok();
    }
}
