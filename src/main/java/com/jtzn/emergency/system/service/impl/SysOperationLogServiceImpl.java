package com.jtzn.emergency.system.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOperationLog;
import com.jtzn.emergency.system.log.OperationLogEntry;
import com.jtzn.emergency.system.mapper.SysOperationLogMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import com.jtzn.emergency.system.pojo.request.OperationLogQueryRequest;
import com.jtzn.emergency.system.pojo.response.OperationLogVO;
import com.jtzn.emergency.system.service.OrgScopeService;
import com.jtzn.emergency.system.service.SysOperationLogService;
import com.jtzn.emergency.system.service.UserDataScope;
import com.jtzn.emergency.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 审计日志服务实现，按角色控制可见范围：值班员看自己、值班长与机构管理员看本机构、系统管理员看全部。
 */
@Service
@RequiredArgsConstructor
public class SysOperationLogServiceImpl extends ServiceImpl<SysOperationLogMapper, SysOperationLog>
        implements SysOperationLogService {

    private final SysUserRoleMapper userRoleMapper;
    private final OrgScopeService orgScopeService;
    private final UserDataScope userDataScope;

    @Autowired(required = false)
    private BizScope bizScope;

    @Override
    public IPage<OperationLogVO> page(OperationLogQueryRequest param) {
        OperationLogQueryRequest safeParam = param == null ? new OperationLogQueryRequest() : param;
        IPage<SysOperationLog> pageResult = this.getBaseMapper().selectPage(
                PageUtils.createPage(PageUtils.normalizePageNum(safeParam.getPageNum()),
                        PageUtils.normalizePageSize(safeParam.getPageSize())), buildWrapper(safeParam));
        IPage<OperationLogVO> voPage = new Page<>(pageResult.getCurrent(), pageResult.getSize(), pageResult.getTotal());
        voPage.setRecords(pageResult.getRecords().stream().map(this::toVO).collect(Collectors.toList()));
        return voPage;
    }

    @Override
    public List<OperationLogVO> listForExport(OperationLogQueryRequest param, int limit) {
        OperationLogQueryRequest safeParam = param == null ? new OperationLogQueryRequest() : param;
        safeParam.setPageSize(0);
        List<SysOperationLog> rows = this.list(buildWrapper(safeParam)
                .last("LIMIT " + Math.max(1, limit)));
        return rows.stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    public long countArchivable(int beforeDays) {
        LocalDateTime cutoff = LocalDateTime.now(ZoneId.of("Asia/Shanghai")).minusDays(Math.min(3650, Math.max(1, beforeDays)));
        return this.count(scopeWrapper().lt(SysOperationLog::getCreateTime, cutoff)
                .eq(SysOperationLog::getArchived, 0));
    }

    @Override
    public int archive(int beforeDays) {
        if (bizScope != null) {
            bizScope.assertLocalWrite();
        } else if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new org.springframework.security.access.AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
        LocalDateTime cutoff = LocalDateTime.now(ZoneId.of("Asia/Shanghai")).minusDays(Math.min(3650, Math.max(1, beforeDays)));
        LambdaQueryWrapper<SysOperationLog> scope = scopeWrapper()
                .lt(SysOperationLog::getCreateTime, cutoff)
                .eq(SysOperationLog::getArchived, 0);
        scope.select(SysOperationLog::getLogId).orderByAsc(SysOperationLog::getCreateTime, SysOperationLog::getLogId)
                .last("LIMIT 500");
        List<Long> ids = this.list(scope).stream().map(SysOperationLog::getLogId).toList();
        if (ids.isEmpty()) return 0;
        return getBaseMapper().update(null, new LambdaUpdateWrapper<SysOperationLog>()
                .set(SysOperationLog::getArchived, 1)
                .set(SysOperationLog::getArchivedAt, LocalDateTime.now(ZoneId.of("Asia/Shanghai")))
                .set(SysOperationLog::getArchiveMode, "MANUAL")
                .eq(SysOperationLog::getArchived, 0)
                .in(SysOperationLog::getLogId, ids));
    }

    @Override
    public void record(OperationLogEntry entry) {
        if (entry == null) {
            return;
        }
        SysOperationLog entity = new SysOperationLog();
        BeanUtil.copyProperties(entry, entity);
        entity.setArchived(0);
        this.save(entity);
    }

    /**
     * 构建带筛选与数据范围的查询条件。
     *
     * @param param 查询参数
     * @return 查询条件
     */
    private LambdaQueryWrapper<SysOperationLog> buildWrapper(OperationLogQueryRequest param) {
        LambdaQueryWrapper<SysOperationLog> wrapper = scopeWrapper();
        if (param.getStartDate() != null) {
            wrapper.ge(SysOperationLog::getCreateTime, param.getStartDate().atStartOfDay());
        }
        if (param.getEndDate() != null) {
            wrapper.lt(SysOperationLog::getCreateTime, param.getEndDate().plusDays(1).atStartOfDay());
        }
        if (StringUtils.hasText(param.getKeyword())) {
            String keyword = param.getKeyword().trim();
            wrapper.and(scope -> scope.like(SysOperationLog::getOperatorName, keyword)
                    .or().like(SysOperationLog::getObjectLabel, keyword)
                    .or().like(SysOperationLog::getSummary, keyword)
                    .or().like(SysOperationLog::getObjectId, keyword));
        }
        wrapper.eq(StringUtils.hasText(param.getModule()), SysOperationLog::getModule, param.getModule());
        wrapper.eq(StringUtils.hasText(param.getAction()), SysOperationLog::getAction, param.getAction());
        wrapper.eq(param.getResult() != null, SysOperationLog::getResult, param.getResult());
        if (!Boolean.TRUE.equals(param.getIncludeArchived())) {
            wrapper.eq(SysOperationLog::getArchived, 0);
        }
        wrapper.orderByDesc(SysOperationLog::getCreateTime).orderByDesc(SysOperationLog::getLogId);
        return wrapper;
    }

    /**
     * 构建数据范围条件。
     *
     * @return 查询条件
     */
    private LambdaQueryWrapper<SysOperationLog> scopeWrapper() {
        LambdaQueryWrapper<SysOperationLog> wrapper = new LambdaQueryWrapper<>();
        Long userId = SecurityUtils.getCurrentUserId().orElse(null);
        if (userId == null) {
            wrapper.apply("1 = 0");
            return wrapper;
        }
        if (userRoleMapper.countActiveAdminRoles(userId) > 0) {
            return wrapper;
        }
        // 能否看全单位由角色数据范围决定，不再按“是不是值班员”推断
        if (userDataScope.onlySelf()) {
            wrapper.eq(SysOperationLog::getOperatorId, userId);
            return wrapper;
        }
        Long orgId = SecurityUtils.getCurrentOrgId().orElse(null);
        if (orgId == null) {
            wrapper.apply("1 = 0");
            return wrapper;
        }
        Set<Long> orgIds = SecurityUtils.getCurrentIncludeChildren().orElse(false)
                ? orgScopeService.getOrgAndDescendantIds(orgId) : Set.of(orgId);
        wrapper.in(SysOperationLog::getOrgId, orgIds);
        return wrapper;
    }

    /**
     * 实体转响应对象。
     *
     * @param entity 实体
     * @return 响应对象
     */
    private OperationLogVO toVO(SysOperationLog entity) {
        OperationLogVO vo = new OperationLogVO();
        BeanUtil.copyProperties(entity, vo);
        // 历史正文可能含凭据或私人业务信息，查询及导出不再提供原始副本。
        vo.setChangeContent(null);
        if (Integer.valueOf(0).equals(vo.getResult()) && !"认证".equals(vo.getModule())) {
            vo.setErrorMsg(com.jtzn.emergency.system.log.OperationLogSupport.safeFailure(vo.getErrorMsg()));
        }
        return vo;
    }
}
