package com.jtzn.emergency.system.service;

import com.jtzn.emergency.system.entity.SysRole;
import com.jtzn.emergency.system.pojo.request.SysRoleRequest;

import java.util.List;

/**
 * 角色管理服务。
 */
public interface SysRoleService {

    List<SysRole> list();

    void add(SysRoleRequest request);

    void update(SysRoleRequest request);

    void delete(Long roleId);

    List<Long> getMenuIds(Long roleId);

    void assignMenus(Long roleId, List<Long> menuIds);
}
