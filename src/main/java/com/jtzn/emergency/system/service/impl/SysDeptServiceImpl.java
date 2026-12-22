package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.entity.SysDept;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysDeptMapper;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.pojo.request.SysDeptRequest;
import com.jtzn.emergency.system.pojo.response.DeptOption;
import com.jtzn.emergency.system.service.OrgDataScope;
import com.jtzn.emergency.system.service.SysDeptService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 部门管理服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysDeptServiceImpl implements SysDeptService {

    private final SysDeptMapper deptMapper;
    private final SysOrgMapper orgMapper;
    private final SysUserMapper userMapper;
    private final OrgDataScope orgDataScope;

    @Override
    public List<SysDept> tree(Long orgId) {
        checkOrg(orgId);
        List<SysDept> depts = deptMapper.selectTreeByOrgId(orgId);
        Map<Long, SysDept> nodeMap = new LinkedHashMap<>();
        for (SysDept dept : depts) {
            dept.setChildren(new ArrayList<>());
            nodeMap.put(dept.getDeptId(), dept);
        }
        List<SysDept> roots = new ArrayList<>();
        for (SysDept dept : depts) {
            SysDept parent = nodeMap.get(dept.getParentId());
            if (parent == null) {
                roots.add(dept);
            } else {
                parent.getChildren().add(dept);
            }
        }
        sortTree(roots);
        return roots;
    }

    @Override
    public List<DeptOption> options(Long orgId) {
        // 机构可读范围校验：越界机构直接拒绝，避免普通业务角色探测其他机构部门
        checkOrg(orgId);
        return deptMapper.selectOptionsByOrgId(orgId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(SysDeptRequest request) {
        checkOrg(request.getOrgId());
        orgDataScope.assertWritable(request.getOrgId());
        checkStatus(request.getStatus());
        SysDept parent = checkParent(request.getOrgId(), request.getParentId(), null);
        checkLeader(request.getOrgId(), request.getLeaderId());
        SysDept dept = new SysDept();
        BeanUtil.copyProperties(request, dept);
        dept.setDeptId(null);
        applyDefaults(dept);
        log.info("新增部门前：{}", snapshot(dept));
        deptMapper.insert(dept);
        log.info("新增部门成功：{}", snapshot(dept));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(SysDeptRequest request) {
        if (request.getDeptId() == null) {
            throw new ServiceException("部门ID不能为空");
        }
        SysDept before = getRequired(request.getDeptId());
        // 先校验原机构可写，阻断 B 机构劫持 A 机构部门（IDOR）
        orgDataScope.assertWritable(before.getOrgId());
        checkOrg(request.getOrgId());
        orgDataScope.assertWritable(request.getOrgId());
        checkStatus(request.getStatus());
        checkParent(request.getOrgId(), request.getParentId(), request.getDeptId());
        checkLeader(request.getOrgId(), request.getLeaderId());
        if (!Objects.equals(before.getOrgId(), request.getOrgId())) {
            if (deptMapper.selectCount(new LambdaQueryWrapper<SysDept>()
                    .eq(SysDept::getParentId, request.getDeptId())) > 0
                    || userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getDeptId, request.getDeptId())) > 0) {
                throw new ServiceException("部门存在子部门或用户，不能变更所属机构");
            }
        }
        SysDept dept = new SysDept();
        BeanUtil.copyProperties(request, dept);
        dept.setDeptId(request.getDeptId());
        applyDefaults(dept);
        log.info("编辑部门前：{}；编辑后：{}", snapshot(before), snapshot(dept));
        deptMapper.updateById(dept);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long deptId) {
        SysDept dept = getRequired(deptId);
        orgDataScope.assertWritable(dept.getOrgId());
        if (deptMapper.selectCount(new LambdaQueryWrapper<SysDept>()
                .eq(SysDept::getParentId, deptId)) > 0) {
            throw new ServiceException("该部门存在子部门，不能删除");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getDeptId, deptId)) > 0) {
            throw new ServiceException("该部门下存在用户，不能删除");
        }
        log.info("删除部门前：{}", snapshot(dept));
        deptMapper.deleteById(deptId);
        log.info("删除部门成功：deptId={}", deptId);
    }

    /**
     * 获取部门。
     */
    private SysDept getRequired(Long deptId) {
        SysDept dept = deptMapper.selectById(deptId);
        if (dept == null) {
            throw new ServiceException("部门不存在或已被删除");
        }
        return dept;
    }

    /**
     * 校验机构存在且启用。
     */
    private void checkOrg(Long orgId) {
        SysOrg org = orgId == null ? null : orgMapper.selectById(orgId);
        if (org == null || !Integer.valueOf(1).equals(org.getStatus())) {
            throw new ServiceException("所属机构不存在或已停用");
        }
        orgDataScope.assertReadable(orgId);
    }

    /**
     * 校验父部门同机构且不能形成环。
     */
    private SysDept checkParent(Long orgId, Long parentId, Long deptId) {
        if (parentId == null) {
            throw new ServiceException("上级部门不能为空");
        }
        if (Long.valueOf(0L).equals(parentId)) {
            return null;
        }
        SysDept parent = getRequired(parentId);
        if (!Objects.equals(orgId, parent.getOrgId())) {
            throw new ServiceException("上级部门必须属于同一机构");
        }
        if (!Integer.valueOf(1).equals(parent.getStatus())) {
            throw new ServiceException("上级部门已停用");
        }
        SysDept current = parent;
        java.util.Set<Long> visited = new java.util.HashSet<>();
        while (current != null) {
            if (deptId != null && deptId.equals(current.getDeptId())) {
                throw new ServiceException("不能将部门移动到自身或其后代");
            }
            if (current.getDeptId() != null && !visited.add(current.getDeptId())) {
                throw new ServiceException("部门层级存在循环引用");
            }
            if (current.getParentId() == null || Long.valueOf(0L).equals(current.getParentId())) {
                break;
            }
            current = deptMapper.selectById(current.getParentId());
        }
        return parent;
    }

    /**
     * 校验负责人属于同机构且启用。
     */
    private void checkLeader(Long orgId, Long leaderId) {
        if (leaderId == null) {
            return;
        }
        SysUser leader = userMapper.selectById(leaderId);
        if (leader == null || !Integer.valueOf(1).equals(leader.getStatus())
                || !Objects.equals(orgId, leader.getOrgId())) {
            throw new ServiceException("负责人必须是同机构的启用用户");
        }
    }

    /**
     * 校验并填充状态默认值。
     */
    private void applyDefaults(SysDept dept) {
        if (dept.getSortOrder() == null) {
            dept.setSortOrder(0);
        }
        if (dept.getStatus() == null) {
            dept.setStatus(1);
        }
    }

    /**
     * 校验状态取值。
     */
    private void checkStatus(Integer status) {
        if (status != null && !Integer.valueOf(1).equals(status) && !Integer.valueOf(0).equals(status)) {
            throw new ServiceException("部门状态不正确");
        }
    }

    /**
     * 递归排序。
     */
    private void sortTree(List<SysDept> depts) {
        depts.sort(Comparator.comparing(SysDept::getSortOrder, Comparator.nullsLast(Integer::compareTo))
                .thenComparing(SysDept::getDeptId));
        depts.forEach(dept -> sortTree(dept.getChildren()));
    }

    /**
     * 生成不含敏感信息的日志快照。
     */
    private String snapshot(SysDept dept) {
        return String.format("deptId=%s,orgId=%s,parentId=%s,deptName=%s,leaderId=%s,sortOrder=%s,status=%s",
                dept.getDeptId(), dept.getOrgId(), dept.getParentId(), dept.getDeptName(),
                dept.getLeaderId(), dept.getSortOrder(), dept.getStatus());
    }
}
