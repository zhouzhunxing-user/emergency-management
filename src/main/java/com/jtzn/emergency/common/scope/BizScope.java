package com.jtzn.emergency.common.scope;

import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.service.OrgDataScope;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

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
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;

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
     * 当前是否为本级可写视图：未开启含下级，且当前查看机构就是登录用户的归属机构。
     *
     * @return 是否本级视角
     */
    public boolean isViewingHomeOrg() {
        if (includeChildren()) {
            return false;
        }
        Long currentOrgId = currentOrgId();
        SysUser user = userMapper.selectById(userId());
        return user != null && Objects.equals(user.getOrgId(), currentOrgId);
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
     * <p>
     * 关键修复：直接比对 {@link #readableOrgIds()}，不再错委 {@link OrgDataScope#assertReadable(Long)}。
     * 后者对平台管理员直接放行，会让 SYS_ADMIN 在业务模块绕过当前单位限制跨单位越权读。
     *
     * @param orgId 机构ID
     */
    public void assertReadable(Long orgId) {
        if (orgId == null || !readableOrgIds().contains(orgId)) {
            throw new AccessDeniedException("无权访问该机构数据");
        }
    }

    /**
     * 校验当前为可写视图：含下级或切换到下级单位只读。
     * <p>
     * 写操作只允许在用户归属机构的「本级」视角执行；上级切换到下级单位时仅可查看，
     * 防止通过切换单位绕过「上级只读监管」约束写入下级业务数据。
     */
    public void assertLocalWrite() {
        if (includeChildren()) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
        if (!isViewingHomeOrg()) {
            throw new AccessDeniedException("上级机构只读查看下级数据，请切换回本级后再操作");
        }
    }

    /**
     * 校验可写机构：严守「本级可读写、含下级只读」铁律。
     * <p>
     * 关键修复：先校验非含下级视图，再要求目标机构等于当前会话机构；
     * 平台管理员同样不能跨单位写入业务数据。
     *
     * @param orgId 机构ID
     */
    public void assertWritable(Long orgId) {
        assertLocalWrite();
        if (!Objects.equals(currentOrgId(), orgId)) {
            throw new AccessDeniedException("只能维护当前机构的数据");
        }
    }

    /**
     * 是否平台管理员（仅系统管理能力使用，业务读写仍受当前单位约束）。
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

    /**
     * 当前登录用户姓名。
     *
     * @return 姓名，用户不存在时返回「系统」
     */
    public String userName() {
        SysUser user = userMapper.selectById(userId());
        return user == null || user.getNickName() == null ? "系统" : user.getNickName();
    }

    /**
     * 机构名称。
     *
     * @param orgId 机构ID
     * @return 机构名称，机构不存在时返回空串
     */
    public String orgName(Long orgId) {
        if (orgId == null) {
            return "";
        }
        SysOrg org = orgMapper.selectById(orgId);
        return org == null || org.getOrgName() == null ? "" : org.getOrgName();
    }

    /**
     * 批量查询机构名称映射（单次 selectBatchIds，避免 N+1 查询）。
     *
     * @param orgIds 机构ID集合
     * @return orgId -> orgName 映射
     */
    public Map<Long, String> orgNames(Collection<Long> orgIds) {
        Map<Long, String> map = new LinkedHashMap<>();
        if (orgIds == null || orgIds.isEmpty()) {
            return map;
        }
        Set<Long> validIds = new LinkedHashSet<>();
        for (Long orgId : orgIds) {
            if (orgId != null) {
                validIds.add(orgId);
            }
        }
        if (validIds.isEmpty()) {
            return map;
        }
        List<SysOrg> orgs = orgMapper.selectBatchIds(validIds);
        if (orgs != null) {
            for (SysOrg org : orgs) {
                if (org != null && org.getOrgId() != null) {
                    map.put(org.getOrgId(), org.getOrgName() == null ? "" : org.getOrgName());
                }
            }
        }
        return map;
    }

    /**
     * 是否拥有指定按钮权限。
     *
     * @param permission 权限标识
     * @return 是否拥有
     */
    public boolean hasPermission(String permission) {
        return SecurityUtils.hasAuthority(permission);
    }

    /**
     * 要求拥有指定按钮权限，否则抛出业务异常。
     *
     * @param permission 权限标识
     */
    public void requirePermission(String permission) {
        if (!hasPermission(permission)) {
            throw new ServiceException("当前账号没有该操作权限");
        }
    }
}
