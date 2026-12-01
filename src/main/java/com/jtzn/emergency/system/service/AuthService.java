package com.jtzn.emergency.system.service;

import com.jtzn.emergency.system.pojo.request.LoginRequest;
import com.jtzn.emergency.system.pojo.request.SwitchOrgRequest;
import com.jtzn.emergency.system.pojo.response.LoginVO;
import com.jtzn.emergency.system.pojo.response.SwitchOrgVO;
import com.jtzn.emergency.system.pojo.response.UserInfoVO;

/**
 * 认证与当前用户服务。
 */
public interface AuthService {

    /** 登录 */
    LoginVO login(LoginRequest request);

    /** 当前用户信息 */
    UserInfoVO getUserInfo();

    /** 切换当前机构 */
    SwitchOrgVO switchOrg(SwitchOrgRequest request);

    /** 退出登录 */
    void logout();
}
