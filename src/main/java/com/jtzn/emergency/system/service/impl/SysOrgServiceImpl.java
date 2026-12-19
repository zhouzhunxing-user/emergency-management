package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysDept;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysDeptMapper;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.pojo.request.SysOrgRequest;
import com.jtzn.emergency.system.service.OrgDataScope;
import com.jtzn.emergency.system.service.OrgDefaultRoleService;
import com.jtzn.emergency.system.service.SysOrgService;
import com.jtzn.emergency.utils.EntityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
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
    private final SysDeptMapper deptMapper;
    private final DutyRecordMapper dutyRecordMapper;
    private final OrgDataScope orgDataScope;
    private final OrgDefaultRoleService orgDefaultRoleService;
    private final NamedParameterJdbcTemplate jdbc;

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
        throw new ServiceException("机构由系统统一维护，不支持手工创建");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(SysOrgRequest request) {
        if (request.getOrgId() == null) {
            throw new ServiceException("机构ID不能为空");
        }
        SysOrg entity = getRequired(request.getOrgId());
        if (Integer.valueOf(0).equals(request.getStatus())
                && Objects.equals(entity.getOrgId(), SecurityUtils.getCurrentOrgId().orElse(null))) {
            throw new ServiceException("不能停用当前登录用户所属机构");
        }
        if (Integer.valueOf(0).equals(request.getStatus()) && !orgDataScope.isPlatformAdmin()) {
            throw new AccessDeniedException("仅系统管理员可停用机构");
        }
        orgDataScope.assertWritable(entity.getOrgId());
        Long oldParentId = entity.getParentId();
        String oldPath = entity.getOrgPath();
        Integer oldLevel = entity.getOrgLevel();
        BeanUtil.copyProperties(request, entity, EntityUtils.ignoreNullAndBlank(request));
        entity.setOrgPath(oldPath);

        boolean parentChanged = !Objects.equals(oldParentId, entity.getParentId());
        if (parentChanged && !StringUtils.hasText(oldPath)) {
            throw new ServiceException("当前机构物化路径缺失，不能移动");
        }
        SysOrg parent = resolveParent(entity.getParentId());
        // 仅「变更上级」时才校验新上级写权：未改 parentId 的普通编辑（改名/联系方式）不得被原上级写权拦截
        if (parentChanged && !orgDataScope.isPlatformAdmin()) {
            if (parent == null) {
                // parentId=0 表示置为顶级机构，只有平台管理员可以执行
                throw new ServiceException("只有系统管理员可以将机构设为顶级机构");
            }
            // 改上级即改写机构树归属，必须对新上级机构同样具备写权限，阻断跨机构挂靠
            orgDataScope.assertWritable(parent.getOrgId());
        }
        if (isSelfOrDescendant(entity, parent)) {
            throw new ServiceException("不能将机构移动到自身或其下级");
        }
        resolveLevel(entity, parent);
        if (parentChanged) {
            String newPath = buildOrgPath(parent, entity.getOrgId());
            orgMapper.updatePathPrefix(oldPath, newPath);
            int levelDelta = (entity.getOrgLevel() == null ? 0 : entity.getOrgLevel())
                    - (oldLevel == null ? 0 : oldLevel);
            if (levelDelta != 0) {
                orgMapper.addLevelForDescendants(newPath, levelDelta);
            }
            entity.setOrgPath(newPath);
        }
        orgMapper.updateById(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long orgId) {
        if (!orgDataScope.isPlatformAdmin()) {
            throw new AccessDeniedException("仅系统管理员可删除机构");
        }
        if (orgId == null) {
            throw new ServiceException("机构ID不能为空");
        }
        getRequired(orgId);
        orgDataScope.assertWritable(orgId);
        if (orgMapper.selectCount(new LambdaQueryWrapper<SysOrg>()
                .eq(SysOrg::getParentId, orgId)) > 0) {
            throw new ServiceException("该机构存在下级机构，不能删除");
        }
        if (deptMapper.selectCount(new LambdaQueryWrapper<SysDept>()
                .eq(SysDept::getOrgId, orgId)) > 0) {
            throw new ServiceException("该机构下存在部门，不能删除");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getOrgId, orgId)) > 0) {
            throw new ServiceException("该机构下存在用户，不能删除");
        }
        if (dutyRecordMapper.selectCount(new LambdaQueryWrapper<DutyRecord>()
                .eq(DutyRecord::getOrgId, orgId)) > 0) {
            throw new ServiceException("该机构下存在信息记录，不能删除");
        }
        assertNoBusinessData(orgId);
        orgDefaultRoleService.removeOrgRoles(orgId);
        orgMapper.deleteById(orgId);
    }

    /**
     * 删除机构前校验全部应急业务表（含 org_id 与 deleted 列的逻辑删除表），避免留下孤儿业务数据。
     *
     * @param orgId 机构ID
     */
    private void assertNoBusinessData(Long orgId) {
        List<String> tables = jdbc.queryForList(ORG_BIZ_TABLES_SQL, Map.of(), String.class);
        if (tables == null) {
            return;
        }
        for (String table : tables) {
            Long count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM `" + table + "` WHERE org_id = :orgId AND deleted = 0",
                    new MapSqlParameterSource("orgId", orgId),
                    Long.class);
            if (count != null && count > 0) {
                throw new ServiceException("该机构下存在业务数据（" + table + "），不能删除");
            }
        }
    }

    /** 查询所有带机构归属与逻辑删除字段的应急业务表 */
    private static final String ORG_BIZ_TABLES_SQL =
            "SELECT c.table_name FROM information_schema.columns c "
                    + "JOIN information_schema.columns d ON d.table_schema = c.table_schema "
                    + "AND d.table_name = c.table_name AND d.column_name = 'deleted' "
                    + "WHERE c.table_schema = DATABASE() AND c.column_name = 'org_id' "
                    + "AND c.table_name LIKE 'emg\\_%' ORDER BY c.table_name";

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
