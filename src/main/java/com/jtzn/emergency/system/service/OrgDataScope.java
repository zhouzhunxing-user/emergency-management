package com.jtzn.emergency.system.service;

import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 系统管理数据范围：默认仅当前机构，含下级时放宽到下级，平台管理员不受限。
 */
@Component
@RequiredArgsConstructor
public class OrgDataScope {

    private final OrgScopeService orgScopeService;
    private final SysUserRoleMapper userRoleMapper;
    private final SysUserMapper userMapper;

    /**
     * 是否平台管理员（SYS_ADMIN）。
     *
     * @return 是否平台管理员
     */
    public boolean isPlatformAdmin() {
        Long userId = SecurityUtils.getCurrentUserId().orElse(null);
        return userId != null && userRoleMapper.countActiveAdminRoles(userId) > 0;
    }

    /**
     * 当前机构ID。
     *
     * @return 机构ID
     */
    public Long currentOrgId() {
        return SecurityUtils.getCurrentOrgId()
                .orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
    }

    /**
     * 是否含下级。
     *
     * @return 是否含下级
     */
    public boolean includeChildren() {
        return SecurityUtils.getCurrentIncludeChildren().orElse(false);
    }

    /**
     * 可读机构范围；平台管理员返回 null 表示不限制。
     *
     * @return 机构ID列表
     */
    public List<Long> readableOrgIds() {
        if (isPlatformAdmin()) {
            return null;
        }
        Long orgId = currentOrgId();
        if (!includeChildren()) {
            return List.of(orgId);
        }
        return new ArrayList<>(orgScopeService.getOrgAndDescendantIds(orgId));
    }

    /**
     * 校验机构可读。
     *
     * @param orgId 机构ID
     */
    public void assertReadable(Long orgId) {
        if (isPlatformAdmin()) {
            return;
        }
        if (orgId == null || !readableOrgIds().contains(orgId)) {
            throw new AccessDeniedException("无权访问该机构数据");
        }
    }

    /**
     * 校验机构可写：非平台管理员只能维护归属机构的本级视图，且含下级汇总视图一律只读。
     *
     * @param orgId 机构ID
     */
    public void assertWritable(Long orgId) {
        if (isPlatformAdmin()) {
            return;
        }
        if (includeChildren()) {
            throw new ServiceException("含下级汇总视图为只读，请切换到本级后再操作");
        }
        Long currentOrgId = currentOrgId();
        if (orgId == null || !currentOrgId.equals(orgId)) {
            throw new AccessDeniedException("只能维护当前机构的数据");
        }
        Long userId = SecurityUtils.getCurrentUserId().orElse(null);
        SysUser user = userId == null ? null : userMapper.selectById(userId);
        if (user == null || !Objects.equals(user.getOrgId(), currentOrgId)) {
            throw new AccessDeniedException("上级机构只能查看下级数据，不能编辑");
        }
    }
}
