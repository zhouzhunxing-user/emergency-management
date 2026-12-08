package com.jtzn.emergency.system.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.system.entity.SysDept;
import com.jtzn.emergency.system.pojo.request.SysDeptRequest;
import com.jtzn.emergency.system.pojo.response.DeptOption;
import com.jtzn.emergency.system.service.SysDeptService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 部门管理接口。
 */
@RestController
@RequestMapping("/sys/dept")
public class SysDeptController {

    @Resource
    private SysDeptService deptService;

    /** 部门树 */
    @GetMapping("/tree")
    @PreAuthorize("hasAuthority('sys:dept:list')")
    public ApiResult<List<SysDept>> tree(@RequestParam Long orgId) {
        return ApiResult.ok(deptService.tree(orgId));
    }

    /** 部门选项 */
    @GetMapping("/options")
    @PreAuthorize("hasAnyAuthority('sys:dept:list', 'sys:user:list')")
    public ApiResult<List<DeptOption>> options(@RequestParam Long orgId) {
        return ApiResult.ok(deptService.options(orgId));
    }

    /** 新增部门 */
    @PostMapping
    @PreAuthorize("hasAuthority('sys:dept:create')")
    public ApiResult<Void> add(@RequestBody @Valid SysDeptRequest request) {
        deptService.add(request);
        return ApiResult.ok();
    }

    /** 编辑部门 */
    @PutMapping
    @PreAuthorize("hasAuthority('sys:dept:edit')")
    public ApiResult<Void> update(@RequestBody @Valid SysDeptRequest request) {
        deptService.update(request);
        return ApiResult.ok();
    }

    /** 删除部门 */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('sys:dept:delete')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        deptService.delete(id);
        return ApiResult.ok();
    }
}
