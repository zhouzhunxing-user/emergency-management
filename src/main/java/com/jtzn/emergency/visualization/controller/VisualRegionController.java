package com.jtzn.emergency.visualization.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.visualization.entity.VisualRegion;
import com.jtzn.emergency.visualization.service.VisualRegionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 可视化区域坐标查询与维护。
 */
@RestController
@RequestMapping("/emgVisualRegion")
@RequiredArgsConstructor
public class VisualRegionController {

    private final VisualRegionService regionService;

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('emg:visual:map:list', 'emg:visual:dashboard:list', "
            + "'emg:visual:query:list', 'emg:visual:analysis:list', 'visual:region:edit')")
    public ApiResult<List<VisualRegion>> list() {
        return ApiResult.ok(regionService.list());
    }

    /** 跨模块只读标准区域选项：预案、事件、值班等业务角色登录即可读取，不再要求可视化菜单权限 */
    @GetMapping("/options")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<List<VisualRegion>> options() {
        return ApiResult.ok(regionService.list());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('visual:region:edit')")
    public ApiResult<Long> create(@RequestBody VisualRegion region) {
        return ApiResult.ok(regionService.create(region));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('visual:region:edit')")
    public ApiResult<Void> update(@PathVariable Long id, @RequestBody VisualRegion region) {
        regionService.update(id, region);
        return ApiResult.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('visual:region:edit')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        regionService.delete(id);
        return ApiResult.ok();
    }
}
