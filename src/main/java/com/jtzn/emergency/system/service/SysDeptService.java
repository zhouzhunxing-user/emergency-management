package com.jtzn.emergency.system.service;

import com.jtzn.emergency.system.entity.SysDept;
import com.jtzn.emergency.system.pojo.request.SysDeptRequest;
import com.jtzn.emergency.system.pojo.response.DeptOption;

import java.util.List;

/**
 * 部门管理服务。
 */
public interface SysDeptService {

    List<SysDept> tree(Long orgId);

    List<DeptOption> options(Long orgId);

    void add(SysDeptRequest request);

    void update(SysDeptRequest request);

    void delete(Long deptId);
}
