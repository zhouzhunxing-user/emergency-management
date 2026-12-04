package com.jtzn.emergency.common.scope;

import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.service.OrgDataScope;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 业务数据范围与只读校验的统一入口。
 * <p>
 * 语义与资源模块的 ResourceSupport 保持一致：本级可读写，含下级为只读监管视图。
 * 可读范围严格按当前会话的机构与含下级状态计算，平台管理员在业务模块同样受当前单位约束；
 * 系统管理的全平台能力由 {@link OrgDataScope} 保留，本类不承担。
 * 新模块必须使用本类，不得各自实现。
 */
@Component
@RequiredArgsConstructor
public class BizScope {

    private final OrgDataScope orgDataScope;
    private final OrgScopeService orgScopeService;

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
     * 当前是否为含下级监管视图。
     *
     * @return 是否含下级
     */
    public boolean includeChildren() {
        return SecurityUtils.getCurrentIncludeChildren().orElse(false);
    }

    /**
     * 业务可读机构范围，永不为 null：本级视图返回当前机构，含下级返回本级及全部下级。
     * <p>
     * 平台管理员同样遵循当前会话单位，避免切到分公司后仍统计出全省数据。
     *
     * @return 机构ID列表，至少包含当前机构
     */
    public List<Long> readableOrgIds() {
        Long orgId = currentOrgId();
        if (!includeChildren()) {
            return List.of(orgId);
        }
        return new ArrayList<>(orgScopeService.getOrgAndDescendantIds(orgId));
    }

    /**
     * 校验机构在可读范围内。
     *
     * @param orgId 机构ID
     */
    public void assertReadable(Long orgId) {
        orgDataScope.assertReadable(orgId);
    }

    /**
     * 校验当前为可写视图：含下级时只读。
     */
    public void assertLocalWrite() {
        if (includeChildren()) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
    }

    /**
     * 校验可写机构：非平台管理员只能写当前机构。
     *
     * @param orgId 机构ID
     */
    public void assertWritable(Long orgId) {
        orgDataScope.assertWritable(orgId);
    }

    /**
     * 是否平台管理员。
     *
     * @return 是否平台管理员
     */
    public boolean isPlatformAdmin() {
        return orgDataScope.isPlatformAdmin();
    }

    /**
     * 当前登录用户ID。
     *
     * @return 用户ID
     */
    public Long userId() {
        return SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("未获取到当前登录用户"));
    }
}
