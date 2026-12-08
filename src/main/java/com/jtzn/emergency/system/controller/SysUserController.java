package com.jtzn.emergency.system.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.system.pojo.request.ResetPasswordRequest;
import com.jtzn.emergency.system.pojo.request.SysUserRequest;
import com.jtzn.emergency.system.pojo.request.UserRolesRequest;
import com.jtzn.emergency.system.pojo.request.UserStatusRequest;
import com.jtzn.emergency.system.pojo.response.SysUserVO;
import com.jtzn.emergency.system.pojo.response.UserOption;
import com.jtzn.emergency.system.service.SysUserService;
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
 * 用户管理接口。
 */
@RestController
@RequestMapping("/sys/user")
public class SysUserController {

    @Resource
    private SysUserService userService;

    /** 用户列表 */
    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('sys:user:list', 'sys:dept:list')")
    public ApiResult<List<SysUserVO>> list() {
        return ApiResult.ok(userService.list());
    }

    /** 用户选项 */
    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('sys:user:list', 'sys:dept:list', 'emg:config:view')")
    public ApiResult<List<UserOption>> options() {
        return ApiResult.ok(userService.options());
    }

    /** 新增用户 */
    @PostMapping
    @PreAuthorize("hasAuthority('sys:user:create')")
    public ApiResult<Void> add(@RequestBody @Valid SysUserRequest request) {
        userService.add(request);
        return ApiResult.ok();
    }

    /** 编辑用户 */
    @PutMapping
    @PreAuthorize("hasAuthority('sys:user:edit')")
    public ApiResult<Void> update(@RequestBody @Valid SysUserRequest request) {
        userService.update(request);
        return ApiResult.ok();
    }

    /** 删除用户 */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('sys:user:delete')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return ApiResult.ok();
    }

    /** 分配角色 */
    @PutMapping("/{id}/roles")
    @PreAuthorize("hasAuthority('sys:user:assign-role')")
    public ApiResult<Void> assignRoles(@PathVariable Long id, @RequestBody @Valid UserRolesRequest request) {
        userService.assignRoles(id, request.getRoleIds());
        return ApiResult.ok();
    }

    /** 重置密码 */
    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasAuthority('sys:user:edit')")
    public ApiResult<Void> resetPassword(@PathVariable Long id,
                                         @RequestBody @Valid ResetPasswordRequest request) {
        userService.resetPassword(id, request);
        return ApiResult.ok();
    }

    /** 启用或停用用户 */
    @PutMapping("/{id}/status")
    @PreAuthorize("hasAuthority('sys:user:edit')")
    public ApiResult<Void> changeStatus(@PathVariable Long id, @RequestBody @Valid UserStatusRequest request) {
        userService.changeStatus(id, request);
        return ApiResult.ok();
    }
}
