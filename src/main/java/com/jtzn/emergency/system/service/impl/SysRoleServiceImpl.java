package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.AuthCacheEvict;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysMenu;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysRole;
import com.jtzn.emergency.system.entity.SysRoleMenu;
import com.jtzn.emergency.system.entity.SysUserRole;
import com.jtzn.emergency.system.mapper.SysMenuMapper;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysRoleMapper;
import com.jtzn.emergency.system.mapper.SysRoleMenuMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import com.jtzn.emergency.system.pojo.request.SysRoleRequest;
import com.jtzn.emergency.system.service.OrgDataScope;
import com.jtzn.emergency.system.service.SysRoleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 角色管理服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysRoleServiceImpl implements SysRoleService {

    private static final String ADMIN_ROLE_CODE = "SYS_ADMIN";

    private final SysRoleMapper roleMapper;
    private final SysOrgMapper orgMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysMenuMapper menuMapper;
    private final OrgDataScope orgDataScope;

    @Override
    public List<SysRole> list() {
        List<Long> orgIds = orgDataScope.readableOrgIds();
        return orgIds == null ? roleMapper.selectRoleList() : roleMapper.selectRoleListByOrgIds(orgIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(SysRoleRequest request) {
        checkOrg(request.getOrgId());
        orgDataScope.assertWritable(request.getOrgId());
        String roleCode = org.springframework.util.StringUtils.hasText(request.getRoleCode())
                ? request.getRoleCode().strip()
                : "ROLE_" + java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"))
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                        + "_" + String.format("%03d", (int) (Math.abs(System.nanoTime()) % 1000));
        if (ADMIN_ROLE_CODE.equals(roleCode)) {
            throw new ServiceException("内置角色编码不能重复创建");
        }
        checkRoleCodeUnique(request.getOrgId(), roleCode, null);
        checkDataScope(request.getDataScope());
        checkStatus(request.getStatus());
        SysRole role = new SysRole();
        BeanUtil.copyProperties(request, role);
        role.setRoleCode(roleCode);
        role.setRoleId(null);
        if (role.getStatus() == null) {
            role.setStatus(1);
        }
        log.info("新增角色前：{}", snapshot(role));
        roleMapper.insert(role);
        log.info("新增角色成功：{}", snapshot(role));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void update(SysRoleRequest request) {
        if (request.getRoleId() == null) {
            throw new ServiceException("角色ID不能为空");
        }
        SysRole before = getRequired(request.getRoleId());
        if (ADMIN_ROLE_CODE.equals(before.getRoleCode())) {
            // 封死非超管篡改内置角色的 dataScope / 状态 / 编码
            if (!orgDataScope.isPlatformAdmin()) {
                throw new ServiceException("只有系统管理员可以修改 SYS_ADMIN 角色");
            }
            if (!ADMIN_ROLE_CODE.equals(request.getRoleCode())) {
                throw new ServiceException("内置 SYS_ADMIN 角色编码不能修改");
            }
            if (Integer.valueOf(0).equals(request.getStatus())) {
                throw new ServiceException("内置 SYS_ADMIN 角色不能停用");
            }
        }
        checkOrg(before.getOrgId());
        orgDataScope.assertWritable(before.getOrgId());
        String roleCode = org.springframework.util.StringUtils.hasText(request.getRoleCode())
                ? request.getRoleCode().strip()
                : before.getRoleCode();
        checkRoleCodeUnique(before.getOrgId(), roleCode, request.getRoleId());
        checkDataScope(request.getDataScope());
        checkStatus(request.getStatus());
        SysRole role = new SysRole();
        BeanUtil.copyProperties(request, role);
        role.setRoleCode(roleCode);
        role.setRoleId(request.getRoleId());
        role.setOrgId(before.getOrgId());
        if (role.getStatus() == null) {
            role.setStatus(before.getStatus());
        }
        log.info("编辑角色前：{}；编辑后：{}", snapshot(before), snapshot(role));
        roleMapper.updateById(role);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void delete(Long roleId) {
        SysRole role = getRequired(roleId);
        orgDataScope.assertWritable(role.getOrgId());
        if (ADMIN_ROLE_CODE.equals(role.getRoleCode())) {
            throw new ServiceException("内置 SYS_ADMIN 角色不能删除");
        }
        if (userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getRoleId, roleId)) > 0) {
            throw new ServiceException("该角色已分配用户，不能删除");
        }
        log.info("删除角色前：{}", snapshot(role));
        roleMenuMapper.deleteByRoleId(roleId);
        roleMapper.deleteById(roleId);
        log.info("删除角色成功：roleId={}", roleId);
    }

    @Override
    public List<Long> getMenuIds(Long roleId) {
        SysRole role = getRequired(roleId);
        orgDataScope.assertReadable(role.getOrgId());
        return roleMenuMapper.selectMenuIdsByRoleId(roleId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void assignMenus(Long roleId, List<Long> menuIds) {
        SysRole role = getRequired(roleId);
        orgDataScope.assertWritable(role.getOrgId());
        if (menuIds == null) {
            throw new ServiceException("菜单ID列表不能为空");
        }
        if (ADMIN_ROLE_CODE.equals(role.getRoleCode())) {
            Long currentUserId = SecurityUtils.getCurrentUserId().orElse(null);
            if (currentUserId == null || userRoleMapper.countActiveAdminRoles(currentUserId) == 0) {
                throw new ServiceException("只有系统管理员可以修改 SYS_ADMIN 角色权限");
            }
        }
        List<Long> ids = menuIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        List<Long> before = roleMenuMapper.selectMenuIdsByRoleId(roleId);
        Set<Long> existingIds = new HashSet<>(before);
        assertWithinOwnMenus(ids, existingIds);
        List<SysMenu> menus = ids.isEmpty() ? List.of() : menuMapper.selectBatchIds(ids);
        if (menus.size() != ids.size()) {
            throw new ServiceException("菜单不存在或已被删除");
        }
        if (menus.stream().anyMatch(menu -> !Integer.valueOf(1).equals(menu.getStatus()))) {
            throw new ServiceException("存在未启用菜单，不能分配");
        }
        log.info("分配角色菜单：roleId={}，roleCode={}，{} -> {}", roleId, role.getRoleCode(), before, ids);
        roleMenuMapper.deleteByRoleId(roleId);
        for (Long menuId : ids) {
            SysRoleMenu relation = new SysRoleMenu();
            relation.setRoleId(roleId);
            relation.setMenuId(menuId);
            roleMenuMapper.insert(relation);
        }
    }

    /**
     * 非平台超管分配菜单时，仅禁止新增自身未获授的菜单（防止权限自提权）；
     * 目标角色已有存量菜单允许原样保留，避免机构管理员编辑值班长角色时因交接班按钮被拦死。
     *
     * @param menuIds 待分配菜单ID
     * @param existingIds 目标角色存量菜单ID
     */
    private void assertWithinOwnMenus(List<Long> menuIds, Set<Long> existingIds) {
        if (menuIds == null || menuIds.isEmpty() || orgDataScope.isPlatformAdmin()) {
            return;
        }
        List<Long> newlyAdded = menuIds.stream()
                .filter(menuId -> !existingIds.contains(menuId))
                .toList();
        if (newlyAdded.isEmpty()) {
            return;
        }
        Long currentUserId = SecurityUtils.getCurrentUserId().orElse(null);
        if (currentUserId == null) {
            throw new ServiceException("不能分配超出自身权限范围的菜单");
        }
        Set<Long> granted = new HashSet<>(roleMenuMapper.selectGrantedMenuIdsByUserId(currentUserId));
        boolean overflow = newlyAdded.stream().anyMatch(menuId -> !granted.contains(menuId));
        if (overflow) {
            throw new ServiceException("不能分配超出自身权限范围的菜单");
        }
    }

    /**
     * 获取角色。
     */
    private SysRole getRequired(Long roleId) {        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new ServiceException("角色不存在或已被删除");
        }
        return role;
    }

    /**
     * 校验角色编码唯一。
     */
    private void checkRoleCodeUnique(Long orgId, String roleCode, Long excludeRoleId) {
        SysRole existing = roleMapper.selectAnyByOrgAndCode(orgId, roleCode);
        if (existing == null || Objects.equals(existing.getRoleId(), excludeRoleId)) {
            return;
        }
        if (Integer.valueOf(1).equals(existing.getDeleted())) {
            throw new ServiceException("该编码已被历史删除记录占用，请更换编码");
        }
        throw new ServiceException("该机构下角色编码已存在");
    }

    /**
     * 校验角色所属机构存在且启用。
     */
    private void checkOrg(Long orgId) {
        SysOrg org = orgId == null ? null : orgMapper.selectById(orgId);
        if (org == null || !Integer.valueOf(1).equals(org.getStatus())) {
            throw new ServiceException("角色所属机构不存在或已停用");
        }
    }

    /**
     * 校验数据范围。
     */
    private void checkDataScope(Integer dataScope) {
        if (dataScope == null || dataScope < 1 || dataScope > 4) {
            throw new ServiceException("数据范围不正确");
        }
        if (Integer.valueOf(1).equals(dataScope) && !orgDataScope.isPlatformAdmin()) {
            throw new ServiceException("仅系统管理员可设置全部数据范围");
        }
    }

    /**
     * 校验状态。
     */
    private void checkStatus(Integer status) {
        if (status != null && !Integer.valueOf(1).equals(status) && !Integer.valueOf(0).equals(status)) {
            throw new ServiceException("角色状态不正确");
        }
    }

    /**
     * 生成日志快照。
     */
    private String snapshot(SysRole role) {
        return String.format("roleId=%s,orgId=%s,roleCode=%s,roleName=%s,dataScope=%s,status=%s,remark=%s",
                role.getRoleId(), role.getOrgId(), role.getRoleCode(), role.getRoleName(), role.getDataScope(),
                role.getStatus(), role.getRemark());
    }
}
