package com.jtzn.emergency.system.service;

import com.jtzn.emergency.system.entity.SysDictData;
import com.jtzn.emergency.system.entity.SysDictType;
import com.jtzn.emergency.system.pojo.request.SysDictDataRequest;
import com.jtzn.emergency.system.pojo.request.SysDictTypeRequest;

import java.util.List;

/**
 * 字典管理服务。
 */
public interface SysDictService {

    List<SysDictType> listTypes();

    void addType(SysDictTypeRequest request);

    void updateType(SysDictTypeRequest request);

    void deleteType(Long id);

    List<SysDictData> listData(String dictType);

    void addData(SysDictDataRequest request);

    void updateData(SysDictDataRequest request);

    void deleteData(Long id);
}
