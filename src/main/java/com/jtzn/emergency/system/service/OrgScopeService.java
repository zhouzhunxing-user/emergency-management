package com.jtzn.emergency.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.pojo.response.UserInfoVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 机构树与数据范围服务。
 */
@Service
@RequiredArgsConstructor
public class OrgScopeService {

    private final SysOrgMapper orgMapper;
    private final SysUserMapper userMapper;

    /**
     * 获取机构及其全部后代ID。
     *
     * @param orgId 机构ID
     * @return 机构ID集合
     */
    public Set<Long> getOrgAndDescendantIds(Long orgId) {
        Set<Long> result = new LinkedHashSet<>();
        if (orgId == null) {
            return result;
        }
        SysOrg current = orgMapper.selectById(orgId);
        if (current == null) {
            return result;
        }
        result.add(current.getOrgId());
        for (SysOrg org : listOrgAndDescendants(current)) {
            result.add(org.getOrgId());
        }
        return result;
    }

    /**
     * 获取用户可访问机构ID：用户所属机构及其下级。
     *
     * @param userId 用户ID
     * @return 可访问机构ID集合
     */
    public Set<Long> getAccessibleOrgIds(Long userId) {
        var user = userMapper.selectById(userId);
        return getOrgAndDescendantIds(user == null ? null : user.getOrgId());
    }

    /**
     * 获取用户可访问机构选项。
     *
     * @param userId 用户ID
     * @return 机构选项
     */
    public List<UserInfoVO.OrgOptionVO> getOrgOptions(Long userId) {
        var user = userMapper.selectById(userId);
        if (user == null) {
            return new ArrayList<>();
        }
        SysOrg current = orgMapper.selectById(user.getOrgId());
        if (current == null || !Integer.valueOf(1).equals(current.getStatus())) {
            return new ArrayList<>();
        }
        List<SysOrg> orgs = listOrgAndDescendants(current).stream()
                .filter(org -> Integer.valueOf(1).equals(org.getStatus()))
                .collect(Collectors.toList());
        Set<Long> parentIds = orgs.stream().map(SysOrg::getParentId).collect(Collectors.toSet());
        orgs.sort(Comparator.comparing(SysOrg::getOrgLevel)
                .thenComparing(SysOrg::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(SysOrg::getOrgId));
        List<UserInfoVO.OrgOptionVO> options = new ArrayList<>();
        for (SysOrg org : orgs) {
            UserInfoVO.OrgOptionVO option = new UserInfoVO.OrgOptionVO();
            option.setOrgId(org.getOrgId());
            option.setOrgName(org.getOrgName());
            option.setParentId(org.getParentId());
            option.setOrgLevel(org.getOrgLevel());
            option.setHasChildren(parentIds.contains(org.getOrgId()));
            options.add(option);
        }
        return options;
    }

    /**
     * 判断机构是否在用户可访问范围内。
     *
     * @param userId 用户ID
     * @param orgId 目标机构ID
     * @return 是否可访问
     */
    public boolean isOrgAccessible(Long userId, Long orgId) {
        return getAccessibleOrgIds(userId).contains(orgId);
    }

    /**
     * 判断机构是否有下级。
     *
     * @param orgId 机构ID
     * @return 是否有下级
     */
    public boolean hasChildren(Long orgId) {
        return orgId != null && orgMapper.selectCount(new LambdaQueryWrapper<SysOrg>()
                .eq(SysOrg::getParentId, orgId)
                .eq(SysOrg::getStatus, 1)) > 0;
    }

    /**
     * 使用物化路径查询当前机构及其后代。
     *
     * @param current 当前机构
     * @return 当前机构及其后代
     */
    private List<SysOrg> listOrgAndDescendants(SysOrg current) {
        if (!StringUtils.hasText(current.getOrgPath())) {
            return List.of(current);
        }
        String currentPath = current.getOrgPath();
        return orgMapper.selectList(new LambdaQueryWrapper<SysOrg>()
                .and(wrapper -> wrapper.eq(SysOrg::getOrgPath, currentPath)
                        .or().likeRight(SysOrg::getOrgPath, currentPath + "/"))
                .orderByAsc(SysOrg::getOrgLevel)
                .orderByAsc(SysOrg::getSortOrder)
                .orderByAsc(SysOrg::getOrgId));
    }
}
