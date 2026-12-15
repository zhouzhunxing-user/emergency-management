package com.jtzn.emergency.system.service;

import com.jtzn.emergency.system.entity.SysDictData;
import com.jtzn.emergency.system.entity.SysDictType;
import com.jtzn.emergency.system.pojo.request.SysDictDataRequest;
import com.jtzn.emergency.system.pojo.request.SysDictTypeRequest;

import java.util.List;
import java.util.Map;

/**
 * 字典管理服务。
 */
public interface SysDictService {

    List<SysDictType> listTypes();

    void addType(SysDictTypeRequest request);

    void updateType(SysDictTypeRequest request);

    void deleteType(Long id);

    List<SysDictData> listData(String dictType);

    /** 按字典类型批量查询启用字典项（供全站表单下拉，非管理权限即可读取） */
    Map<String, List<SysDictData>> listOptionsByTypes(List<String> dictTypes);

    void addData(SysDictDataRequest request);

    void updateData(SysDictDataRequest request);

    void deleteData(Long id);

    /** 恢复本机构字典覆盖项为平台默认（物理删除覆盖行） */
    void resetDataOverride(Long id);
}
