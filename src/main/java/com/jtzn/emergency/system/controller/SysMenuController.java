package com.jtzn.emergency.system.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.system.entity.SysMenu;
import com.jtzn.emergency.system.pojo.request.SysMenuRequest;
import com.jtzn.emergency.system.pojo.response.MenuOptionsVO;
import com.jtzn.emergency.system.service.SysMenuService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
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
 * 菜单管理接口。
 */
@RestController
@RequestMapping("/sys/menu")
public class SysMenuController {

    @Resource
    private SysMenuService menuService;

    /** 全量菜单树 */
    @GetMapping("/tree")
    @PreAuthorize("hasAnyAuthority('sys:menu:list', 'sys:role:list', 'sys:role:assign-menu')")
    public ApiResult<List<SysMenu>> tree() {
        return ApiResult.ok(menuService.tree());
    }

    /** 菜单组件与图标选项 */
    @GetMapping("/options")
    @PreAuthorize("hasAuthority('sys:menu:list')")
    public ApiResult<MenuOptionsVO> options() {
        return ApiResult.ok(menuService.options());
    }

    /** 菜单详情 */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('sys:menu:list')")
    public ApiResult<SysMenu> getById(@PathVariable Long id) {
        return ApiResult.ok(menuService.getById(id));
    }

    /** 新增菜单 */
    @PostMapping
    @PreAuthorize("hasAuthority('sys:menu:create')")
    public ApiResult<Void> add(@RequestBody @Valid SysMenuRequest request) {
        menuService.add(request);
        return ApiResult.ok();
    }

    /** 编辑菜单 */
    @PutMapping
    @PreAuthorize("hasAuthority('sys:menu:edit')")
    public ApiResult<Void> update(@RequestBody @Valid SysMenuRequest request) {
        menuService.update(request);
        return ApiResult.ok();
    }

    /** 删除菜单 */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('sys:menu:delete')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        menuService.delete(id);
        return ApiResult.ok();
    }

    /** 恢复本机构菜单默认配置 */
    @DeleteMapping("/override/{menuId}")
    @PreAuthorize("hasAuthority('sys:menu:edit')")
    public ApiResult<Void> resetOverride(@PathVariable Long menuId) {
        menuService.resetOverride(menuId);
        return ApiResult.ok();
    }
}
