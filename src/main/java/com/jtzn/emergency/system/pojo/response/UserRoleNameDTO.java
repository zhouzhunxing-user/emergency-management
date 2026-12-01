package com.jtzn.emergency.system.pojo.response;

import lombok.Data;

/**
 * 用户角色关联及角色名称。
 */
@Data
public class UserRoleNameDTO {
    private Long userId;
    private Long roleId;
    private String roleName;
}
