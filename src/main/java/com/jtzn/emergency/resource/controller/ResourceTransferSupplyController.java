package com.jtzn.emergency.resource.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.resource.service.ResourceMaterialService;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 应急资源统一前缀别名接口：保留物资控制器原路径的同时，提供 /emgResource 下的调入物资可调拨查询。
 */
@RestController
@RequestMapping("/emgResource")
public class ResourceTransferSupplyController {

    @Resource
    private ResourceMaterialService materialService;

    @GetMapping("/transfers/supplyOptions")
    @PreAuthorize("hasAuthority('resource:transfer:create')")
    public ApiResult<List<Map<String, Object>>> supplyOptions(@RequestParam(required = false) String keyword,
                                                              @RequestParam(required = false) Long fromOrgId) {
        return ApiResult.ok(materialService.listSupplyOptions(keyword, fromOrgId));
    }
}
