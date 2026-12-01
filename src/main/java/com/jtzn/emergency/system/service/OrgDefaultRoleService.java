package com.jtzn.emergency.system.service;

/**
 * 机构默认角色服务：新建机构时补齐「管理员 / 值班长 / 值班员」三个角色并按基线授权。
 */
public interface OrgDefaultRoleService {

    /**
     * 为机构创建缺失的默认角色并授权；已存在的角色（含被管理员调整过的授权）不动。
     *
     * @param orgId   机构ID
     * @param orgName 机构名称，用作角色名前缀
     */
    void initDefaultRoles(Long orgId, String orgName);

    /**
     * 删除机构下的全部角色及其菜单授权（机构删除前调用）。
     *
     * @param orgId 机构ID
     */
    void removeOrgRoles(Long orgId);
}
