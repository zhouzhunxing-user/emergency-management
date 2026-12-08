package com.jtzn.emergency.system.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.pojo.request.SysOrgRequest;
import com.jtzn.emergency.system.service.SysOrgService;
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
 * 机构管理接口。
 */
@RestController
@RequestMapping("/sys/org")
public class SysOrgController {

    @Resource
    private SysOrgService orgService;

    /** 机构树 */
    @GetMapping("/tree")
    @PreAuthorize("hasAnyAuthority('sys:org:list', 'sys:user:list', 'sys:dept:list', 'sys:role:list')")
    public ApiResult<List<SysOrg>> tree() {
        return ApiResult.ok(orgService.tree());
    }

    /** 新增机构 */
    @PostMapping
    @PreAuthorize("hasAuthority('sys:org:create')")
    public ApiResult<Void> add(@RequestBody @Valid SysOrgRequest request) {
        orgService.add(request);
        return ApiResult.ok();
    }

    /** 编辑机构 */
    @PutMapping
    @PreAuthorize("hasAuthority('sys:org:edit')")
    public ApiResult<Void> update(@RequestBody @Valid SysOrgRequest request) {
        orgService.update(request);
        return ApiResult.ok();
    }

    /** 删除机构 */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('sys:org:delete')")
    public ApiResult<Void> delete(@PathVariable Long id) {
        orgService.delete(id);
        return ApiResult.ok();
    }
}
