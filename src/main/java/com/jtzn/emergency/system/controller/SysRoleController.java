package com.jtzn.emergency.system.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.system.entity.SysRole;
import com.jtzn.emergency.system.pojo.request.RoleMenusRequest;
import com.jtzn.emergency.system.pojo.request.SysRoleRequest;
import com.jtzn.emergency.system.service.SysRoleService;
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
 * 角色管理接口。
 */
@RestController
@RequestMapping("/sys/role")
public class SysRoleController {

    @Resource
    private SysRoleService roleService;

    /** 角色列表 */
    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('sys:role:list', 'sys:user:list', 'emg:config:view')")
    public ApiResult<List<SysRole>> list() {
        return ApiResult.ok(roleService.list());
    }

    /** 新增角色 */
    @PostMapping
    @PreAuthorize("hasAuthority('sys:role:create')")
    public ApiResult<Void> add(@RequestBody @Valid SysRoleRequest request) {
        roleService.add(request);
        return ApiResult.ok();
    }

    /** 编辑角色 */
    @PutMapping
    @PreAuthorize("hasAuthority('sys:role:edit')")
    public ApiResult<Void> update(@RequestBody @Valid SysRoleRequest request) {
        roleService.update(request);
        return ApiResult.ok();
    }

    /** 删除角色 */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('sys:role:delete')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        roleService.delete(id);
        return ApiResult.ok();
    }

    /** 角色菜单ID */
    @GetMapping("/{id}/menu-ids")
    @PreAuthorize("hasAuthority('sys:role:list')")
    public ApiResult<List<Long>> menuIds(@PathVariable Long id) {
        return ApiResult.ok(roleService.getMenuIds(id));
    }

    /** 分配菜单 */
    @PutMapping("/{id}/menus")
    @PreAuthorize("hasAuthority('sys:role:assign-menu')")
    public ApiResult<Void> assignMenus(@PathVariable Long id, @RequestBody @Valid RoleMenusRequest request) {
        roleService.assignMenus(id, request.getMenuIds());
        return ApiResult.ok();
    }
}
