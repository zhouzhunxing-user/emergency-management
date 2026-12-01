package com.jtzn.emergency.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.entity.SysMenu;
import com.jtzn.emergency.system.entity.SysRole;
import com.jtzn.emergency.system.entity.SysRoleMenu;
import com.jtzn.emergency.system.mapper.SysMenuMapper;
import com.jtzn.emergency.system.mapper.SysRoleMapper;
import com.jtzn.emergency.system.mapper.SysRoleMenuMapper;
import com.jtzn.emergency.system.service.OrgDefaultRoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 机构默认角色服务实现。授权口径见 {@link OrgRoleBaseline}。
 */
@Service
@RequiredArgsConstructor
public class OrgDefaultRoleServiceImpl implements OrgDefaultRoleService {

    private static final int ROLE_NAME_MAX_LENGTH = 50;

    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;
    private final SysRoleMenuMapper roleMenuMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void initDefaultRoles(Long orgId, String orgName) {
        if (orgId == null) {
            throw new ServiceException("机构ID不能为空");
        }
        List<SysMenu> menus = null;
        for (OrgRoleBaseline.Role baseline : OrgRoleBaseline.ROLES) {
            if (findRole(orgId, baseline.code()) != null) {
                continue;
            }
            if (menus == null) {
                menus = enabledMenusWithPerms();
            }
            SysRole role = new SysRole();
            role.setOrgId(orgId);
            role.setRoleCode(baseline.code());
            role.setRoleName(roleName(orgName, baseline.nameSuffix()));
            role.setDataScope(baseline.dataScope());
            role.setStatus(1);
            role.setRemark(baseline.remark());
            roleMapper.insert(role);
            for (SysMenu menu : menus) {
                if (!baseline.perms().test(menu.getPerms())) {
                    continue;
                }
                SysRoleMenu relation = new SysRoleMenu();
                relation.setRoleId(role.getRoleId());
                relation.setMenuId(menu.getMenuId());
                roleMenuMapper.insert(relation);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeOrgRoles(Long orgId) {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getOrgId, orgId));
        for (SysRole role : roles) {
            roleMenuMapper.deleteByRoleId(role.getRoleId());
            roleMapper.deleteById(role.getRoleId());
        }
    }

    /** 角色名列长 50：机构名称过长时截断，保证后缀完整。 */
    private String roleName(String orgName, String nameSuffix) {
        String name = orgName + nameSuffix;
        return name.length() <= ROLE_NAME_MAX_LENGTH ? name : name.substring(0, ROLE_NAME_MAX_LENGTH);
    }

    private SysRole findRole(Long orgId, String roleCode) {
        return roleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getOrgId, orgId)
                .eq(SysRole::getRoleCode, roleCode)
                .last("LIMIT 1"));
    }

    private List<SysMenu> enabledMenusWithPerms() {
        return menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getStatus, 1)
                .isNotNull(SysMenu::getPerms)
                .ne(SysMenu::getPerms, ""));
    }
}
