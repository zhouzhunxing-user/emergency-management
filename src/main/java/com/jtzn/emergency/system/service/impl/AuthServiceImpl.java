package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.security.AuthPrincipal;
import com.jtzn.emergency.security.JwtUtil;
import com.jtzn.emergency.security.LoginAttemptGuard;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysMenu;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysAuthMapper;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysRoleMenuMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import com.jtzn.emergency.system.pojo.request.LoginRequest;
import com.jtzn.emergency.system.pojo.request.SwitchOrgRequest;
import com.jtzn.emergency.system.pojo.response.LoginVO;
import com.jtzn.emergency.system.pojo.response.SwitchOrgVO;
import com.jtzn.emergency.system.pojo.response.UserInfoVO;
import com.jtzn.emergency.system.log.OperationLogEntry;
import com.jtzn.emergency.system.log.OperationLogSupport;
import com.jtzn.emergency.system.service.AuthService;
import com.jtzn.emergency.system.service.OrgScopeService;
import com.jtzn.emergency.system.service.SysMenuEffectiveResolver;
import com.jtzn.emergency.system.service.SysOperationLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 认证与当前用户服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final SysAuthMapper authMapper;
    private final SysOrgMapper orgMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final OrgScopeService orgScopeService;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final SysOperationLogService operationLogService;
    private final SysMenuEffectiveResolver menuEffectiveResolver;
    private final LoginAttemptGuard loginAttemptGuard;

    @Override
    public LoginVO login(LoginRequest request) {
        String username = request.getUsername() == null ? "" : request.getUsername().trim();
        loginAttemptGuard.assertNotLocked(username);
        SysUser user = authMapper.selectActiveUserByUsername(username);
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            boolean locked = loginAttemptGuard.recordFailure(username);
            String message = locked ? loginAttemptGuard.lockMessage() : "用户名或密码错误";
            Long orgId = user == null ? null : user.getOrgId();
            recordAuth(orgId, orgName(orgId), user == null ? null : user.getUserId(),
                    user == null ? "未识别账号" : user.getNickName(), "登录", "登录失败：" + message, 0,
                    message);
            throw new com.jtzn.emergency.exception.ServiceException(message, 401);
        }
        loginAttemptGuard.clear(username);
        List<String> permissions = menuEffectiveResolver.resolve(user.getUserId(), user.getOrgId()).permissions();
        // 登录默认进入本级可办理视图；需要监管下级时由用户显式切换到“含下级”。
        boolean includeChildren = false;
        String token = jwtUtil.createToken(user.getUserId(), user.getOrgId(), user.getUsername(), permissions,
                includeChildren);
        recordAuth(user.getOrgId(), orgName(user.getOrgId()), user.getUserId(), user.getNickName(),
                "登录", "登录系统", 1, null);
        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setUserId(user.getUserId());
        vo.setUsername(user.getUsername());
        vo.setNickName(user.getNickName());
        return vo;
    }

    @Override
    public UserInfoVO getUserInfo() {
        AuthPrincipal principal = requirePrincipal();
        SysUser user = authMapper.selectActiveUserForRequest(principal.userId(), principal.orgId());
        if (user == null) {
            throw new AccessDeniedException("用户不存在或已停用");
        }
        UserInfoVO vo = new UserInfoVO();
        vo.setUser(toUserDTO(user));
        vo.setCurrentOrgId(principal.orgId());
        vo.setOrgOptions(orgScopeService.getOrgOptions(user.getUserId()));

        Set<Long> currentOrgIds = orgScopeService.getOrgAndDescendantIds(principal.orgId());
        boolean hasChildren = currentOrgIds.size() > 1;
        boolean viewingHomeOrg = Objects.equals(principal.orgId(), user.getOrgId());
        vo.setIncludeChildren(principal.includeChildren() && hasChildren);
        // 含下级监管视图与切换到下级单位视图均为只读，前端统一据此隐藏写入口
        vo.setReadOnly((principal.includeChildren() && hasChildren) || !viewingHomeOrg);
        vo.setRoles(userRoleMapper.selectRoleCodesByUserId(user.getUserId()));
        vo.setRoleNames(userRoleMapper.selectRoleNamesByUserId(user.getUserId()));

        SysMenuEffectiveResolver.EffectiveAccess access =
                menuEffectiveResolver.resolve(user.getUserId(), user.getOrgId());
        vo.setPermissions(access.permissions());
        vo.setMenus(buildMenuTree(access.menus()));
        return vo;
    }

    @Override
    public SwitchOrgVO switchOrg(SwitchOrgRequest request) {
        AuthPrincipal principal = requirePrincipal();
        if (!orgScopeService.isOrgAccessible(principal.userId(), request.getOrgId())) {
            throw new AccessDeniedException("无权切换到该机构");
        }
        var targetOrg = orgMapper.selectById(request.getOrgId());
        if (targetOrg == null || !Integer.valueOf(1).equals(targetOrg.getStatus())) {
            throw new AccessDeniedException("目标机构已停用或不存在");
        }
        SysUser operator = authMapper.selectActiveUserByUsername(principal.username());
        Long homeOrgId = operator == null ? principal.orgId() : operator.getOrgId();
        List<String> permissions = menuEffectiveResolver.resolve(principal.userId(), homeOrgId).permissions();
        boolean hasChildren = orgScopeService.getOrgAndDescendantIds(request.getOrgId()).size() > 1;
        boolean includeChildren = hasChildren && Boolean.TRUE.equals(request.getIncludeChildren());
        String token = jwtUtil.createToken(principal.userId(), request.getOrgId(), principal.username(), permissions,
                includeChildren);
        recordAuth(request.getOrgId(), targetOrg.getOrgName(), principal.userId(),
                operator == null ? principal.username() : operator.getNickName(),
                "切换单位", "切换当前单位为：" + targetOrg.getOrgName(), 1, null);
        return new SwitchOrgVO(token);
    }

    @Override
    public void logout() {
        SecurityUtils.getCurrentPrincipal().ifPresent(principal -> {
            SysUser user = authMapper.selectActiveUserByUsername(principal.username());
            recordAuth(principal.orgId(), orgName(principal.orgId()), principal.userId(),
                    user == null ? principal.username() : user.getNickName(), "退出", "退出登录", 1, null);
        });
    }

    /**
     * 记录认证类操作日志，失败不影响登录流程。
     *
     * @param orgId        机构ID
     * @param orgName      机构名称
     * @param operatorId   操作人ID
     * @param operatorName 操作人姓名
     * @param action       动作
     * @param summary      摘要
     * @param result       结果
     * @param errorMsg     失败原因
     */
    private void recordAuth(Long orgId, String orgName, Long operatorId, String operatorName, String action,
                            String summary, int result, String errorMsg) {
        try {
            OperationLogEntry entry = new OperationLogEntry();
            entry.setModule("认证");
            entry.setAction(action);
            entry.setObjectType("登录会话");
            entry.setOrgId(orgId);
            entry.setOrgName(orgName);
            entry.setOperatorId(operatorId);
            entry.setOperatorName(operatorName);
            entry.setSummary(summary);
            entry.setResult(result);
            entry.setErrorMsg(errorMsg);
            OperationLogSupport.fillRequestInfo(entry);
            operationLogService.record(entry);
        } catch (Exception e) {
            log.error("写入认证日志失败：{}", e.getMessage(), e);
        }
    }

    /**
     * 获取机构名称。
     *
     * @param orgId 机构ID
     * @return 机构名称
     */
    private String orgName(Long orgId) {
        if (orgId == null) {
            return null;
        }
        var org = orgMapper.selectById(orgId);
        return org == null ? null : org.getOrgName();
    }

    /**
     * 获取当前登录人姓名。
     *
     * @param principal 登录主体
     * @return 姓名
     */
    private String userName(AuthPrincipal principal) {
        SysUser user = authMapper.selectActiveUserByUsername(principal.username());
        return user == null ? principal.username() : user.getNickName();
    }

    /**
     * 获取当前登录主体。
     *
     * @return 登录主体
     */
    private AuthPrincipal requirePrincipal() {
        return SecurityUtils.getCurrentPrincipal()
                .orElseThrow(() -> new AccessDeniedException("登录已失效"));
    }

    /**
     * 实体转用户基础信息。
     *
     * @param user 用户实体
     * @return 用户信息
     */
    private UserInfoVO.UserDTO toUserDTO(SysUser user) {
        UserInfoVO.UserDTO dto = new UserInfoVO.UserDTO();
        BeanUtil.copyProperties(user, dto);
        return dto;
    }

    /**
     * 构建动态菜单树，只保留启用的可见目录和页面。
     *
     * @param authorizedMenus 已授权菜单
     * @return 菜单树
     */
    private List<UserInfoVO.MenuVO> buildMenuTree(List<SysMenu> authorizedMenus) {
        Map<Long, UserInfoVO.MenuVO> nodeMap = new LinkedHashMap<>();
        Map<Long, Integer> sortMap = new LinkedHashMap<>();
        for (SysMenu menu : authorizedMenus) {
            if ("F".equals(menu.getMenuType()) || !Integer.valueOf(1).equals(menu.getVisible())) {
                continue;
            }
            UserInfoVO.MenuVO node = new UserInfoVO.MenuVO();
            BeanUtil.copyProperties(menu, node);
            node.setChildren(new ArrayList<>());
            nodeMap.put(menu.getMenuId(), node);
            sortMap.put(menu.getMenuId(), menu.getSortOrder());
        }
        List<UserInfoVO.MenuVO> roots = new ArrayList<>();
        for (SysMenu menu : authorizedMenus) {
            UserInfoVO.MenuVO node = nodeMap.get(menu.getMenuId());
            if (node == null) {
                continue;
            }
            UserInfoVO.MenuVO parent = nodeMap.get(menu.getParentId());
            if (parent == null) {
                if (Long.valueOf(0L).equals(menu.getParentId())) {
                    roots.add(node);
                }
            } else {
                parent.getChildren().add(node);
            }
        }
        sortMenuTree(roots, sortMap);
        return roots;
    }

    /**
     * 按菜单排序字段递归排序。
     *
     * @param menus 菜单列表
     * @param sortMap 菜单排序值
     */
    private void sortMenuTree(List<UserInfoVO.MenuVO> menus, Map<Long, Integer> sortMap) {
        menus.sort((left, right) -> {
            int result = Integer.compare(sortMap.getOrDefault(left.getMenuId(), 0),
                    sortMap.getOrDefault(right.getMenuId(), 0));
            return result != 0 ? result : left.getMenuId().compareTo(right.getMenuId());
        });
        for (UserInfoVO.MenuVO menu : menus) {
            sortMenuTree(menu.getChildren(), sortMap);
        }
    }
}
