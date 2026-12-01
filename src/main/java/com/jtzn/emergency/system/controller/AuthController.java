package com.jtzn.emergency.system.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.system.pojo.request.LoginRequest;
import com.jtzn.emergency.system.pojo.request.SwitchOrgRequest;
import com.jtzn.emergency.system.pojo.response.LoginVO;
import com.jtzn.emergency.system.pojo.response.SwitchOrgVO;
import com.jtzn.emergency.system.pojo.response.UserInfoVO;
import com.jtzn.emergency.system.service.AuthService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录认证与当前用户接口。
 */
@RestController
@RequestMapping("/sys/auth")
public class AuthController {

    @Resource
    private AuthService authService;

    /** 登录 */
    @PostMapping("/login")
    public ApiResult<LoginVO> login(@RequestBody @Valid LoginRequest request) {
        return ApiResult.ok(authService.login(request));
    }

    /** 当前用户信息 */
    @GetMapping("/userinfo")
    public ApiResult<UserInfoVO> userInfo() {
        return ApiResult.ok(authService.getUserInfo());
    }

    /** 切换当前机构 */
    @PostMapping("/switch-org")
    public ApiResult<SwitchOrgVO> switchOrg(@RequestBody @Valid SwitchOrgRequest request) {
        return ApiResult.ok(authService.switchOrg(request));
    }

    /** 退出登录，由前端清除令牌 */
    @PostMapping("/logout")
    public ApiResult<Void> logout() {
        authService.logout();
        return ApiResult.ok();
    }
}
