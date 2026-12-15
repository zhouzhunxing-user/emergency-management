package com.jtzn.emergency.system.pojo.response;

import lombok.Data;

/**
 * 用户选项。
 */
@Data
public class UserOption {
    private Long userId;
    private String nickName;
    private Long orgId;
    private Long deptId;
    private String phone;
}
