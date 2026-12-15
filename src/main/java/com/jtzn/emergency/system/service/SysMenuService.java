package com.jtzn.emergency.system.service;

import com.jtzn.emergency.system.entity.SysMenu;
import com.jtzn.emergency.system.pojo.request.SysMenuRequest;
import com.jtzn.emergency.system.pojo.response.MenuOptionsVO;

import java.util.List;

/**
 * 菜单管理服务。
 */
public interface SysMenuService {

    List<SysMenu> tree();

    SysMenu getById(Long menuId);

    MenuOptionsVO options();

    void add(SysMenuRequest request);

    void update(SysMenuRequest request);

    void delete(Long menuId);

    /** 恢复本机构指定菜单的默认配置（物理删除覆盖记录） */
    void resetOverride(Long menuId);
}
