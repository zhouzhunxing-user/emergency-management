package com.jtzn.emergency.system.service;

import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 当前登录用户的数据范围。
 * <p>
 * 由角色自带的 data_scope 决定，多角色取最大范围；不再按角色编码推断。
 * 1 全部、2 本单位、3 本单位及下级、4 仅本人。
 * 与权限码判定（{@link SecurityUtils#hasAuthority(String)}）解耦：能不能操作看权限码，能看到多少看本类。
 */
@Component
@RequiredArgsConstructor
public class UserDataScope {

    /** 仅本人 */
    public static final int SCOPE_SELF = 4;

    private final SysUserRoleMapper userRoleMapper;

    /**
     * 当前用户数据范围；未登录返回仅本人。
     *
     * @return 1~4
     */
    public int current() {
        Long userId = SecurityUtils.getCurrentUserId().orElse(null);
        return userId == null ? SCOPE_SELF : userRoleMapper.selectMinDataScopeByUserId(userId);
    }

    /**
     * 是否能看本单位全量（含全部/本单位/本单位及下级）。
     *
     * @return 是否全单位可见
     */
    public boolean seesWholeOrg() {
        return current() < SCOPE_SELF;
    }

    /**
     * 是否只能看本人相关数据。
     *
     * @return 是否仅本人
     */
    public boolean onlySelf() {
        return current() >= SCOPE_SELF;
    }
}
