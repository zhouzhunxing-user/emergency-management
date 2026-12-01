package com.jtzn.emergency.system.service;

import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.pojo.request.ResetPasswordRequest;
import com.jtzn.emergency.system.pojo.request.SysUserRequest;
import com.jtzn.emergency.system.pojo.request.UserStatusRequest;
import com.jtzn.emergency.system.pojo.response.SysUserVO;
import com.jtzn.emergency.system.pojo.response.UserOption;

import java.util.List;

/**
 * 用户管理服务。
 */
public interface SysUserService {

    List<SysUserVO> list();

    List<UserOption> options();

    void add(SysUserRequest request);

    void update(SysUserRequest request);

    void delete(Long userId);

    void assignRoles(Long userId, List<Long> roleIds);

    void resetPassword(Long userId, ResetPasswordRequest request);

    void changeStatus(Long userId, UserStatusRequest request);

    SysUser getRequired(Long userId);
}
