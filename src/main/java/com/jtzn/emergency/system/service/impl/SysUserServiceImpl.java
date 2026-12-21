package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.AuthCacheEvict;
import com.jtzn.emergency.security.LoginAttemptGuard;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysDept;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysRole;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.entity.SysUserRole;
import com.jtzn.emergency.system.mapper.SysDeptMapper;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysRoleMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import com.jtzn.emergency.system.pojo.request.ResetPasswordRequest;
import com.jtzn.emergency.system.pojo.request.SysUserRequest;
import com.jtzn.emergency.system.pojo.request.UserStatusRequest;
import com.jtzn.emergency.system.pojo.response.SysUserVO;
import com.jtzn.emergency.system.pojo.response.UserOption;
import com.jtzn.emergency.system.pojo.response.UserRoleNameDTO;
import com.jtzn.emergency.system.service.OrgDataScope;
import com.jtzn.emergency.system.service.SysUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户管理服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysUserServiceImpl implements SysUserService {

    private static final String ADMIN_USERNAME = "admin";
    private static final String ADMIN_ROLE_CODE = "SYS_ADMIN";

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final SysOrgMapper orgMapper;
    private final SysDeptMapper deptMapper;
    private final DutyRecordMapper dutyRecordMapper;
    private final PasswordEncoder passwordEncoder;
    private final OrgDataScope orgDataScope;
    private final LoginAttemptGuard loginAttemptGuard;

    @Override
    public List<SysUserVO> list() {
        List<SysUserVO> users = userMapper.selectUserList(orgDataScope.readableOrgIds());
        Map<Long, List<UserRoleNameDTO>> rolesByUser = userRoleMapper.selectAllUserRoleNames().stream()
                .collect(Collectors.groupingBy(UserRoleNameDTO::getUserId, LinkedHashMap::new, Collectors.toList()));
        for (SysUserVO user : users) {
            List<UserRoleNameDTO> roles = rolesByUser.getOrDefault(user.getUserId(), List.of());
            user.setRoleIds(roles.stream().map(UserRoleNameDTO::getRoleId).distinct().collect(Collectors.toList()));
            user.setRoleNames(roles.stream().map(UserRoleNameDTO::getRoleName).distinct().collect(Collectors.toList()));
        }
        return users;
    }

    @Override
    public List<UserOption> options() {
        return userMapper.selectUserOptions(orgDataScope.readableOrgIds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void add(SysUserRequest request) {
        checkPassword(request.getPassword());
        checkUsernameUnique(request.getUsername(), null);
        checkExternalEmployeeNoUnique(request.getExternalEmployeeNo(), null);
        checkOrg(request.getOrgId());
        checkWritableOrg(request.getOrgId());
        checkDept(request.getOrgId(), request.getDeptId());
        checkPhone(request.getPhone());
        checkStatus(request.getStatus());
        List<Long> roleIds = checkRoles(request.getOrgId(), request.getRoleIds());
        SysUser user = new SysUser();
        BeanUtil.copyProperties(request, user);
        user.setUserId(null);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        if (user.getStatus() == null) {
            user.setStatus(1);
        }
        log.info("新增用户前：{}", snapshot(user));
        userMapper.insert(user);
        replaceUserRoles(user.getUserId(), roleIds);
        log.info("新增用户成功：{}，roleIds={}", snapshot(user), roleIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void update(SysUserRequest request) {
        if (request.getUserId() == null) {
            throw new ServiceException("用户ID不能为空");
        }
        SysUser before = getRequired(request.getUserId());
        // 目标账号为系统管理员时，仅平台超管可编辑（不再局限于停用场景）
        assertCanManageTarget(before);
        checkWritableOrg(before.getOrgId());
        checkWritableOrg(request.getOrgId());
        if (Integer.valueOf(0).equals(request.getStatus())) {
            checkProtectedTarget(before);
        }
        if (StringUtils.hasText(request.getPassword())) {
            checkPassword(request.getPassword());
        }
        checkUsernameUnique(request.getUsername(), request.getUserId());
        checkExternalEmployeeNoUnique(request.getExternalEmployeeNo(), request.getUserId());
        checkOrg(request.getOrgId());
        checkDept(request.getOrgId(), request.getDeptId());
        checkPhone(request.getPhone());
        checkStatus(request.getStatus());
        List<Long> roleIds = checkRoles(request.getOrgId(), request.getRoleIds());

        SysUser user = new SysUser();
        BeanUtil.copyProperties(request, user);
        user.setUserId(request.getUserId());
        user.setPassword(StringUtils.hasText(request.getPassword())
                ? passwordEncoder.encode(request.getPassword()) : before.getPassword());
        if (user.getStatus() == null) {
            user.setStatus(before.getStatus());
        }
        log.info("编辑用户前：{}；编辑后：{}，roleIds={}", snapshot(before), snapshot(user), roleIds);
        userMapper.updateById(user);
        String normalizedExternalNo = StringUtils.hasText(request.getExternalEmployeeNo())
                ? request.getExternalEmployeeNo().trim() : null;
        // deptId、phone、externalEmployeeNo 允许显式清空，不能被 MyBatis-Plus 默认 null 策略忽略。
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getUserId, user.getUserId())
                .set(SysUser::getDeptId, request.getDeptId())
                .set(SysUser::getPhone, request.getPhone())
                .set(SysUser::getExternalEmployeeNo, normalizedExternalNo));
        replaceUserRoles(user.getUserId(), roleIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void delete(Long userId) {
        SysUser user = getRequired(userId);
        assertCanManageTarget(user);
        checkWritableOrg(user.getOrgId());
        checkProtectedTarget(user);
        if (dutyRecordMapper.selectCount(new LambdaQueryWrapper<DutyRecord>()
                .eq(DutyRecord::getOwnerId, userId).or().eq(DutyRecord::getAssigneeId, userId)
                .or().eq(DutyRecord::getCreateBy, userId).or().eq(DutyRecord::getUpdateBy, userId)) > 0) {
            throw new ServiceException("该用户存在信息记录关联，不能删除，只能停用");
        }
        if (deptMapper.selectCount(new LambdaQueryWrapper<SysDept>().eq(SysDept::getLeaderId, userId)) > 0) {
            throw new ServiceException("该用户仍为部门负责人，不能删除");
        }
        log.info("删除用户前：{}", snapshot(user));
        userRoleMapper.deleteByUserId(userId);
        userMapper.deleteById(userId);
        log.info("删除用户成功：userId={}", userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void assignRoles(Long userId, List<Long> roleIds) {
        SysUser user = getRequired(userId);
        assertCanManageTarget(user);
        checkWritableOrg(user.getOrgId());
        List<Long> checked = checkRoles(user.getOrgId(), roleIds);
        List<Long> before = userRoleMapper.selectRoleIdsByUserId(userId);
        log.info("分配角色前：userId={}，username={}，roleIds={}；分配后：{}",
                userId, user.getUsername(), before, checked);
        replaceUserRoles(userId, checked);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long userId, ResetPasswordRequest request) {
        SysUser user = getRequired(userId);
        assertCanManageTarget(user);
        checkWritableOrg(user.getOrgId());
        checkPassword(request.getPassword());
        log.info("重置密码：userId={}，username={}，operator={}", userId, user.getUsername(),
                SecurityUtils.getCurrentUserId().orElse(null));
        SysUser update = new SysUser();
        update.setUserId(userId);
        update.setPassword(passwordEncoder.encode(request.getPassword()));
        userMapper.updateById(update);
        // 管理员重置密码后立即解除该账号的登录失败锁定，避免新密码仍被旧计数挡住
        loginAttemptGuard.clear(user.getUsername());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuthCacheEvict
    public void changeStatus(Long userId, UserStatusRequest request) {
        SysUser user = getRequired(userId);
        assertCanManageTarget(user);
        checkWritableOrg(user.getOrgId());
        checkStatus(request.getStatus());
        if (Integer.valueOf(0).equals(request.getStatus())) {
            checkProtectedTarget(user);
        }
        log.info("修改用户状态：userId={}，username={}，{} -> {}，operator={}", userId, user.getUsername(),
                user.getStatus(), request.getStatus(), SecurityUtils.getCurrentUserId().orElse(null));
        SysUser update = new SysUser();
        update.setUserId(userId);
        update.setStatus(request.getStatus());
        userMapper.updateById(update);
    }

    @Override
    public SysUser getRequired(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new ServiceException("用户不存在或已被删除");
        }
        return user;
    }

    /**
     * 用户维护只允许操作归属机构的本级视图，上级查看下级但不可写入。
     */
    private void checkWritableOrg(Long orgId) {
        if (orgDataScope.isPlatformAdmin()) {
            return;
        }
        if (orgDataScope.includeChildren()) {
            throw new ServiceException("含下级汇总视图为只读，请切换到本级后再操作");
        }
        Long currentOrgId = SecurityUtils.getCurrentOrgId()
                .orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
        if (!Objects.equals(currentOrgId, orgId)) {
            throw new AccessDeniedException("上级机构只能查看下级用户，不能编辑");
        }
        Long loginUserId = SecurityUtils.getCurrentUserId().orElse(null);
        SysUser loginUser = loginUserId == null ? null : userMapper.selectById(loginUserId);
        if (loginUser == null || !Objects.equals(loginUser.getOrgId(), currentOrgId)) {
            throw new AccessDeniedException("上级机构只能查看下级用户，不能编辑");
        }
    }

    /**
     * 系统管理员账号受保护：仅平台超管可编辑、分配角色、重置密码、启停。
     *
     * @param target 目标用户
     */
    private void assertCanManageTarget(SysUser target) {
        if (target == null || target.getUserId() == null) {
            return;
        }
        if (userRoleMapper.countActiveAdminRoles(target.getUserId()) <= 0) {
            return;
        }
        if (!orgDataScope.isPlatformAdmin()) {
            throw new ServiceException("无权修改系统管理员账号");
        }
    }

    /**
     * 校验用户名唯一。
     */
    private void checkUsernameUnique(String username, Long excludeUserId) {
        SysUser existing = userMapper.selectAnyByUsername(username);
        if (existing == null || Objects.equals(existing.getUserId(), excludeUserId)) {
            return;
        }
        if (Integer.valueOf(1).equals(existing.getDeleted())) {
            throw new ServiceException("该账号曾被删除且已被占用，请更换账号");
        }
        throw new ServiceException("用户名已存在");
    }

    /**
     * 校验外部工号唯一。
     */
    private void checkExternalEmployeeNoUnique(String employeeNo, Long excludeUserId) {
        if (!StringUtils.hasText(employeeNo)) {
            return;
        }
        SysUser existing = userMapper.selectAnyByExternalEmployeeNo(employeeNo.trim());
        if (existing == null || Objects.equals(existing.getUserId(), excludeUserId)) {
            return;
        }
        if (Integer.valueOf(1).equals(existing.getDeleted())) {
            throw new ServiceException("该外部工号曾被删除且已被占用，请更换工号");
        }
        throw new ServiceException("外部工号已存在");
    }

    /**
     * 校验机构存在且启用。
     */
    private void checkOrg(Long orgId) {
        SysOrg org = orgId == null ? null : orgMapper.selectById(orgId);
        if (org == null || !Integer.valueOf(1).equals(org.getStatus())) {
            throw new ServiceException("所属机构不存在或已停用");
        }
    }

    /**
     * 校验部门属于同机构且启用。
     */
    private void checkDept(Long orgId, Long deptId) {
        if (deptId == null) {
            return;
        }
        SysDept dept = deptMapper.selectById(deptId);
        if (dept == null || !Objects.equals(orgId, dept.getOrgId()) || !Integer.valueOf(1).equals(dept.getStatus())) {
            throw new ServiceException("所属部门不存在、已停用或不属于同一机构");
        }
    }

    /**
     * 校验角色存在、启用、归属同一机构，并限制非管理员分配 SYS_ADMIN。
     */
    private List<Long> checkRoles(Long orgId, List<Long> roleIds) {
        if (roleIds == null) {
            throw new ServiceException("角色ID列表不能为空");
        }
        List<Long> ids = roleIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        List<SysRole> roles = ids.isEmpty() ? List.of() : roleMapper.selectBatchIds(ids);
        if (roles.size() != ids.size() || roles.stream().anyMatch(role -> !Integer.valueOf(1).equals(role.getStatus()))) {
            throw new ServiceException("角色不存在或已停用");
        }
        if (roles.stream().anyMatch(role -> !Objects.equals(orgId, role.getOrgId()))) {
            throw new ServiceException("只能分配用户所属机构的角色");
        }
        boolean grantsAdmin = roles.stream().anyMatch(role -> ADMIN_ROLE_CODE.equals(role.getRoleCode()));
        Long currentUserId = SecurityUtils.getCurrentUserId().orElse(null);
        boolean currentIsAdmin = currentUserId != null && userRoleMapper.countActiveAdminRoles(currentUserId) > 0;
        if (grantsAdmin && !currentIsAdmin) {
            throw new ServiceException("只有系统管理员可以分配 SYS_ADMIN 角色");
        }
        return ids;
    }

    /**
     * 校验密码。
     */
    private void checkPassword(String password) {
        if (!StringUtils.hasText(password) || password.length() < 6 || password.length() > 64) {
            throw new ServiceException("密码长度必须为6-64个字符");
        }
    }

    /**
     * 校验手机号基本格式。
     */
    private void checkPhone(String phone) {
        if (StringUtils.hasText(phone) && !phone.matches("^1[3-9]\\d{9}$")) {
            throw new ServiceException("手机号格式不正确");
        }
    }

    /**
     * 校验状态。
     */
    private void checkStatus(Integer status) {
        if (status != null && !Integer.valueOf(1).equals(status) && !Integer.valueOf(0).equals(status)) {
            throw new ServiceException("用户状态不正确");
        }
    }

    /**
     * 当前用户和内置 admin 均受保护。
     */
    private void checkProtectedTarget(SysUser user) {
        if (SecurityUtils.getCurrentUserId().filter(user.getUserId()::equals).isPresent()) {
            throw new ServiceException("不能删除或停用当前登录用户");
        }
        if (ADMIN_USERNAME.equals(user.getUsername())) {
            throw new ServiceException("内置 admin 用户不能删除或停用");
        }
    }

    /**
     * 替换用户角色关联。
     */
    private void replaceUserRoles(Long userId, List<Long> roleIds) {
        userRoleMapper.deleteByUserId(userId);
        for (Long roleId : roleIds) {
            SysUserRole relation = new SysUserRole();
            relation.setUserId(userId);
            relation.setRoleId(roleId);
            userRoleMapper.insert(relation);
        }
    }

    /**
     * 生成不含密码的日志快照。
     */
    private String snapshot(SysUser user) {
        return String.format("userId=%s,username=%s,nickName=%s,orgId=%s,deptId=%s,phone=%s,status=%s",
                user.getUserId(), user.getUsername(), user.getNickName(), user.getOrgId(), user.getDeptId(),
                user.getPhone(), user.getStatus());
    }
}
