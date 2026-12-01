package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.pojo.request.SysOrgRequest;
import com.jtzn.emergency.system.service.OrgDataScope;
import com.jtzn.emergency.system.service.OrgDefaultRoleService;
import com.jtzn.emergency.system.service.SysOrgService;
import com.jtzn.emergency.utils.EntityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 机构管理服务实现。
 */
@Service
@RequiredArgsConstructor
public class SysOrgServiceImpl implements SysOrgService {

    private final SysOrgMapper orgMapper;
    private final SysUserMapper userMapper;
    private final DutyRecordMapper dutyRecordMapper;
    private final OrgDataScope orgDataScope;
    private final OrgDefaultRoleService orgDefaultRoleService;

    @Override
    public List<SysOrg> tree() {
        List<SysOrg> orgs = orgMapper.selectList(new LambdaQueryWrapper<SysOrg>()
                .orderByAsc(SysOrg::getOrgLevel)
                .orderByAsc(SysOrg::getSortOrder)
                .orderByAsc(SysOrg::getOrgId));
        List<Long> readable = orgDataScope.readableOrgIds();
        if (readable != null) {
            Set<Long> allowed = new HashSet<>(readable);
            orgs = orgs.stream().filter(org -> allowed.contains(org.getOrgId())).toList();
        }
        Map<Long, SysOrg> nodeMap = new LinkedHashMap<>();
        for (SysOrg org : orgs) {
            org.setChildren(new ArrayList<>());
            nodeMap.put(org.getOrgId(), org);
        }
        List<SysOrg> roots = new ArrayList<>();
        for (SysOrg org : orgs) {
            SysOrg parent = nodeMap.get(org.getParentId());
            if (parent == null) {
                roots.add(org);
            } else {
                parent.getChildren().add(org);
            }
        }
        sortTree(roots);
        return roots;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(SysOrgRequest request) {
        SysOrg entity = new SysOrg();
        BeanUtil.copyProperties(request, entity);
        entity.setOrgId(null);
        entity.setOrgPath("");
        if (entity.getSortOrder() == null) {
            entity.setSortOrder(0);
        }
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        SysOrg parent = resolveParent(entity.getParentId());
        orgDataScope.assertWritable(entity.getParentId() == null ? 0L : entity.getParentId());
        resolveLevel(entity, parent);
        orgMapper.insert(entity);
        entity.setOrgPath(buildOrgPath(parent, entity.getOrgId()));
        orgMapper.updateById(entity);
        orgDefaultRoleService.initDefaultRoles(entity.getOrgId(), entity.getOrgName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(SysOrgRequest request) {
        if (request.getOrgId() == null) {
            throw new ServiceException("机构ID不能为空");
        }
        SysOrg entity = getRequired(request.getOrgId());
        orgDataScope.assertWritable(entity.getOrgId());
        Long oldParentId = entity.getParentId();
        String oldPath = entity.getOrgPath();
        BeanUtil.copyProperties(request, entity, EntityUtils.ignoreNullAndBlank(request));
        entity.setOrgPath(oldPath);

        boolean parentChanged = !Objects.equals(oldParentId, entity.getParentId());
        if (parentChanged && !StringUtils.hasText(oldPath)) {
            throw new ServiceException("当前机构物化路径缺失，不能移动");
        }
        SysOrg parent = resolveParent(entity.getParentId());
        if (isSelfOrDescendant(entity, parent)) {
            throw new ServiceException("不能将机构移动到自身或其下级");
        }
        resolveLevel(entity, parent);
        if (parentChanged) {
            String newPath = buildOrgPath(parent, entity.getOrgId());
            orgMapper.updatePathPrefix(oldPath, newPath);
            entity.setOrgPath(newPath);
        }
        orgMapper.updateById(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long orgId) {
        if (orgId == null) {
            throw new ServiceException("机构ID不能为空");
        }
        getRequired(orgId);
        orgDataScope.assertWritable(orgId);
        if (orgMapper.selectCount(new LambdaQueryWrapper<SysOrg>()
                .eq(SysOrg::getParentId, orgId)) > 0) {
            throw new ServiceException("该机构存在下级机构，不能删除");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getOrgId, orgId)) > 0) {
            throw new ServiceException("该机构下存在用户，不能删除");
        }
        if (dutyRecordMapper.selectCount(new LambdaQueryWrapper<DutyRecord>()
                .eq(DutyRecord::getOrgId, orgId)) > 0) {
            throw new ServiceException("该机构下存在信息记录，不能删除");
        }
        orgDefaultRoleService.removeOrgRoles(orgId);
        orgMapper.deleteById(orgId);
    }

    /**
     * 获取机构或抛出业务异常。
     *
     * @param orgId 机构ID
     * @return 机构
     */
    private SysOrg getRequired(Long orgId) {
        SysOrg org = orgMapper.selectById(orgId);
        if (org == null) {
            throw new ServiceException("机构不存在或已被删除");
        }
        return org;
    }

    /**
     * 获取并校验上级机构。
     *
     * @param parentId 上级机构ID，顶级为0
     * @return 上级机构，顶级返回null
     */
    private SysOrg resolveParent(Long parentId) {
        if (parentId == null) {
            throw new ServiceException("上级机构不能为空");
        }
        if (Long.valueOf(0L).equals(parentId)) {
            return null;
        }
        SysOrg parent = getRequired(parentId);
        if (!Integer.valueOf(1).equals(parent.getStatus())) {
            throw new ServiceException("上级机构已停用");
        }
        if (!StringUtils.hasText(parent.getOrgPath())) {
            throw new ServiceException("上级机构物化路径缺失");
        }
        return parent;
    }

    /**
     * 根据上级机构计算机构层级。
     *
     * @param org 机构
     * @param parent 上级机构，顶级为null
     */
    private void resolveLevel(SysOrg org, SysOrg parent) {
        if (parent == null) {
            org.setOrgLevel(1);
            return;
        }
        org.setOrgLevel(parent.getOrgLevel() + 1);
    }

    /**
     * 构建机构物化路径。
     *
     * @param parent 上级机构，顶级为null
     * @param orgId 当前机构ID
     * @return 物化路径
     */
    private String buildOrgPath(SysOrg parent, Long orgId) {
        return (parent == null ? "" : parent.getOrgPath()) + "/" + orgId;
    }

    /**
     * 判断候选父机构是否为当前机构自身或后代。
     *
     * @param current 当前机构
     * @param candidateParent 候选父机构
     * @return 是否为自身或后代
     */
    private boolean isSelfOrDescendant(SysOrg current, SysOrg candidateParent) {
        if (candidateParent == null) {
            return false;
        }
        if (current.getOrgId().equals(candidateParent.getOrgId())) {
            return true;
        }
        String currentPath = current.getOrgPath();
        String candidatePath = candidateParent.getOrgPath();
        return StringUtils.hasText(currentPath) && StringUtils.hasText(candidatePath)
                && (candidatePath.equals(currentPath) || candidatePath.startsWith(currentPath + "/"));
    }

    /**
     * 递归排序机构树。
     *
     * @param orgs 机构列表
     */
    private void sortTree(List<SysOrg> orgs) {
        orgs.sort(Comparator.comparing(SysOrg::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(SysOrg::getOrgId));
        for (SysOrg org : orgs) {
            sortTree(org.getChildren());
        }
    }
}
