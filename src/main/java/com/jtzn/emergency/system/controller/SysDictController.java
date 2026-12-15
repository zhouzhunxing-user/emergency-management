package com.jtzn.emergency.system.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.system.entity.SysDictData;
import com.jtzn.emergency.system.entity.SysDictType;
import com.jtzn.emergency.system.pojo.request.SysDictDataRequest;
import com.jtzn.emergency.system.pojo.request.SysDictTypeRequest;
import com.jtzn.emergency.system.service.SysDictService;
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

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 字典管理接口。
 */
@RestController
@RequestMapping("/sys/dict")
public class SysDictController {

    @Resource
    private SysDictService dictService;

    /** 字典类型列表 */
    @GetMapping("/type/list")
    @PreAuthorize("hasAuthority('sys:dict:list')")
    public ApiResult<List<SysDictType>> typeList() {
        return ApiResult.ok(dictService.listTypes());
    }

    /** 新增字典类型 */
    @PostMapping("/type")
    @PreAuthorize("hasAuthority('sys:dict:create')")
    public ApiResult<Void> addType(@RequestBody @Valid SysDictTypeRequest request) {
        dictService.addType(request);
        return ApiResult.ok();
    }

    /** 编辑字典类型 */
    @PutMapping("/type")
    @PreAuthorize("hasAuthority('sys:dict:edit')")
    public ApiResult<Void> updateType(@RequestBody @Valid SysDictTypeRequest request) {
        dictService.updateType(request);
        return ApiResult.ok();
    }

    /** 删除字典类型 */
    @DeleteMapping("/type/{id}")
    @PreAuthorize("hasAuthority('sys:dict:delete')")
    public ApiResult<Void> deleteType(@PathVariable Long id) {
        dictService.deleteType(id);
        return ApiResult.ok();
    }

    /** 全站只读字典选项（仅启用项；任何已登录用户可用） */
    @GetMapping("/options")
    @PreAuthorize("isAuthenticated()")
    public ApiResult<Map<String, List<SysDictData>>> options(@RequestParam(required = false) String dictTypes) {
        List<String> types = dictTypes == null
                ? List.of()
                : Arrays.stream(dictTypes.split(",")).map(String::trim).filter(item -> !item.isEmpty()).toList();
        return ApiResult.ok(dictService.listOptionsByTypes(types));
    }

    /** 字典数据列表 */
    @GetMapping("/data/list")
    @PreAuthorize("hasAuthority('sys:dict:list')")
    public ApiResult<List<SysDictData>> dataList(@RequestParam(required = false) String dictType) {
        return ApiResult.ok(dictService.listData(dictType));
    }

    /** 新增字典数据 */
    @PostMapping("/data")
    @PreAuthorize("hasAuthority('sys:dict:create')")
    public ApiResult<Void> addData(@RequestBody @Valid SysDictDataRequest request) {
        dictService.addData(request);
        return ApiResult.ok();
    }

    /** 编辑字典数据 */
    @PutMapping("/data")
    @PreAuthorize("hasAuthority('sys:dict:edit')")
    public ApiResult<Void> updateData(@RequestBody @Valid SysDictDataRequest request) {
        dictService.updateData(request);
        return ApiResult.ok();
    }

    /** 删除字典数据 */
    @DeleteMapping("/data/{id}")
    @PreAuthorize("hasAuthority('sys:dict:delete')")
    public ApiResult<Void> deleteData(@PathVariable Long id) {
        dictService.deleteData(id);
        return ApiResult.ok();
    }

    /** 恢复本机构字典覆盖项为平台默认 */
    @DeleteMapping("/data/{id}/reset")
    @PreAuthorize("hasAuthority('sys:dict:edit')")
    public ApiResult<Void> resetDataOverride(@PathVariable Long id) {
        dictService.resetDataOverride(id);
        return ApiResult.ok();
    }
}
