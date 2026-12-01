package com.jtzn.emergency.system.pojo.response;

import lombok.Data;

/**
 * 登录响应。
 */
@Data
public class LoginVO {

    /** JWT */
    private String token;

    /** 用户ID */
    private Long userId;

    /** 用户名 */
    private String username;

    /** 昵称 */
    private String nickName;
}
