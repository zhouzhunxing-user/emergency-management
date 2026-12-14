package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 应急资源模块的机构范围与操作人支撑。
 * <p>
 * 范围与身份判定<b>全部委托统一底座 {@link BizScope}</b>，本类只保留资源模块特有的
 * 「可访问机构（跨机构调拨选调入方）」能力，避免与 {@code common.scope} 出现第二套实现。
 */
@Component
@RequiredArgsConstructor
public class ResourceSupport {

    private final BizScope bizScope;
    private final OrgScopeService orgScopeService;

    /**
     * 当前登录机构。
     *
     * @return 机构ID
     */
    public Long currentOrgId() {
        return bizScope.currentOrgId();
    }

    /**
     * 当前可读机构范围：含下级时为本级及后代，否则仅本级。
     *
     * @return 机构ID集合
     */
    public Set<Long> readableOrgIds() {
        return new LinkedHashSet<>(bizScope.readableOrgIds());
    }

    /**
     * 是否含下级监管视图。
     *
     * @return 是否含下级
     */
    public boolean includeChildren() {
        return bizScope.includeChildren();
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
     * 校验机构在可读范围内。
     *
     * @param orgId 机构ID
     */
    public void assertReadable(Long orgId) {
        bizScope.assertReadable(orgId);
    }

    /**
     * 写操作只允许本级，含下级视图只读。
     */
    public void assertLocalWrite() {
        bizScope.assertLocalWrite();
    }

    /**
     * 校验可写机构：本级可写，含下级只读。
     *
     * @param orgId 机构ID
     */
    public void assertWritable(Long orgId) {
        bizScope.assertWritable(orgId);
    }

    /**
     * 当前登录用户。
     *
     * @return 用户ID
     */
    public Long userId() {
        return bizScope.userId();
    }

    /**
     * 当前登录用户姓名。
     *
     * @return 姓名
     */
    public String userName() {
        return bizScope.userName();
    }

    /**
     * 机构名称。
     *
     * @param orgId 机构ID
     * @return 机构名称
     */
    public String orgName(Long orgId) {
        return bizScope.orgName(orgId);
    }

    /**
     * 是否拥有按钮权限。
     *
     * @param permission 权限标识
     * @return 是否拥有
     */
    public boolean hasPermission(String permission) {
        return bizScope.hasPermission(permission);
    }

    /**
     * 要求拥有按钮权限。
     *
     * @param permission 权限标识
     */
    public void requirePermission(String permission) {
        bizScope.requirePermission(permission);
    }
}
