package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 应急资源模块的机构范围与操作人支撑。
 */
@Component
@RequiredArgsConstructor
public class ResourceSupport {

    private final OrgScopeService orgScopeService;
    private final SysOrgMapper orgMapper;
    private final SysUserMapper userMapper;

    /**
     * 当前登录机构。
     *
     * @return 机构ID
     */
    public Long currentOrgId() {
        return SecurityUtils.getCurrentOrgId()
                .orElseThrow(() -> new AccessDeniedException("未获取到当前机构"));
    }

    /**
     * 当前可读机构范围：含下级时为本级及后代，否则仅本级。
     *
     * @return 机构ID集合
     */
    public Set<Long> readableOrgIds() {
        Long orgId = currentOrgId();
        return includeChildren() ? orgScopeService.getOrgAndDescendantIds(orgId) : Set.of(orgId);
    }

    /**
     * 是否含下级监管视图。
     *
     * @return 是否含下级
     */
    public boolean includeChildren() {
        return SecurityUtils.getCurrentIncludeChildren().orElse(false);
    }

    /**
     * 当前用户可访问的机构范围，用于跨机构调拨选择调入方。
     *
     * @return 机构ID集合
     */
    public Set<Long> accessibleOrgIds() {
        return orgScopeService.getAccessibleOrgIds(userId());
    }

    /**
     * 写操作只允许本级，含下级视图只读。
     */
    public void assertLocalWrite() {
        if (includeChildren()) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
    }

    /**
     * 当前登录用户。
     *
     * @return 用户ID
     */
    public Long userId() {
        return SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("未获取到当前登录用户"));
    }

    /**
     * 当前登录用户姓名。
     *
     * @return 姓名
     */
    public String userName() {
        SysUser user = userMapper.selectById(userId());
        return user == null ? "系统" : user.getNickName();
    }

    /**
     * 机构名称。
     *
     * @param orgId 机构ID
     * @return 机构名称
     */
    public String orgName(Long orgId) {
        SysOrg org = orgMapper.selectById(orgId);
        return org == null ? "" : org.getOrgName();
    }

    /**
     * 是否拥有按钮权限。
     *
     * @param permission 权限标识
     * @return 是否拥有
     */
    public boolean hasPermission(String permission) {
        return SecurityUtils.getCurrentAuthorities().contains(permission);
    }
}
