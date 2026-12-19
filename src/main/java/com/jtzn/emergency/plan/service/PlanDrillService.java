package com.jtzn.emergency.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanDrill;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.plan.mapper.PlanDrillMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 预案演练与培训：计划、完成登记与提醒数据。
 */
@Service
@RequiredArgsConstructor
public class PlanDrillService {

    private final PlanDrillMapper drillMapper;
    private final PlanDocMapper planDocMapper;
    private final PlanSupport support;

    public List<PlanDrill> list(String status, Long planId) {
        List<PlanDrill> list = drillMapper.selectList(new LambdaQueryWrapper<PlanDrill>()
                .in(PlanDrill::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(status), PlanDrill::getStatus, status)
                .eq(planId != null, PlanDrill::getPlanId, planId)
                .orderByAsc(PlanDrill::getPlannedDate)
                .orderByDesc(PlanDrill::getDrillId));
        Map<Long, String> plans = planDocMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                        .in(PlanDoc::getOrgId, support.readableOrgIds())).stream()
                .collect(Collectors.toMap(PlanDoc::getPlanId, PlanDoc::getPlanName, (a, b) -> a));
        return list.stream().peek(item -> {
            item.setPlanName(item.getPlanId() == null ? null : plans.get(item.getPlanId()));
            item.setOrgName(support.orgName(item.getOrgId()));
        }).toList();
    }

    public long plannedCount() {
        return drillMapper.selectCount(new LambdaQueryWrapper<PlanDrill>()
                .in(PlanDrill::getOrgId, support.readableOrgIds())
                .eq(PlanDrill::getStatus, "PLANNED"));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(PlanDrill request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getDrillName())) {
            throw new ServiceException("演练名称不能为空");
        }
        if (request.getPlannedDate() == null) {
            throw new ServiceException("请填写计划日期");
        }
        PlanDrill entity = null;
        if (request.getDrillId() != null) {
            entity = drillMapper.selectById(request.getDrillId());
            if (entity == null || !Objects.equals(support.currentOrgId(), entity.getOrgId())) {
                throw new ServiceException("只能维护本机构的演练计划");
            }
            if (!"PLANNED".equals(entity.getStatus())) {
                throw new ServiceException("仅待开展的演练计划可以编辑");
            }
        }
        boolean planChanged = entity == null || !Objects.equals(request.getPlanId(), entity.getPlanId());
        if (planChanged && request.getPlanId() != null) {
            PlanDoc plan = planDocMapper.selectById(request.getPlanId());
            if (plan == null || !Objects.equals(support.currentOrgId(), plan.getOrgId())) {
                throw new ServiceException("关联预案不存在或不属于本机构");
            }
            if (!"PUBLISHED".equals(plan.getStatus())) {
                throw new ServiceException("演练计划只能关联已发布的预案");
            }
        }
        request.setDrillType(StringUtils.hasText(request.getDrillType()) ? request.getDrillType() : "DRILL");
        if (entity == null) {
            request.setOrgId(support.currentOrgId());
            request.setStatus("PLANNED");
            drillMapper.insert(request);
            return request.getDrillId();
        }
        request.setOrgId(entity.getOrgId());
        request.setStatus(entity.getStatus());
        drillMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PlanDrill>()
                .eq(PlanDrill::getDrillId, entity.getDrillId())
                .set(PlanDrill::getPlanId, request.getPlanId())
                .set(PlanDrill::getDrillName, request.getDrillName())
                .set(PlanDrill::getDrillType, request.getDrillType())
                .set(PlanDrill::getPlannedDate, request.getPlannedDate())
                .set(PlanDrill::getOrganizer, request.getOrganizer())
                .set(PlanDrill::getParticipants, request.getParticipants()));
        return entity.getDrillId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void finish(Long id, LocalDate actualDate, String result, String issues) {
        support.assertLocalWrite();
        PlanDrill drill = requireLocal(id);
        if (!"PLANNED".equals(drill.getStatus())) {
            throw new ServiceException("该演练计划已处理");
        }
        drill.setStatus("DONE");
        drill.setActualDate(actualDate == null ? LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")) : actualDate);
        drill.setResult(result);
        drill.setIssues(issues);
        int updated = drillMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PlanDrill>()
                .eq(PlanDrill::getDrillId, id)
                .eq(PlanDrill::getStatus, "PLANNED")
                .set(PlanDrill::getStatus, "DONE")
                .set(PlanDrill::getActualDate, drill.getActualDate())
                .set(PlanDrill::getResult, result)
                .set(PlanDrill::getIssues, issues));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        support.assertLocalWrite();
        PlanDrill drill = requireLocal(id);
        if (!"PLANNED".equals(drill.getStatus())) {
            throw new ServiceException("该演练计划已处理");
        }
        drill.setStatus("CANCELED");
        int updated = drillMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PlanDrill>()
                .eq(PlanDrill::getDrillId, id)
                .eq(PlanDrill::getStatus, "PLANNED")
                .set(PlanDrill::getStatus, "CANCELED"));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        support.assertLocalWrite();
        PlanDrill drill = requireLocal(id);
        if ("DONE".equals(drill.getStatus())) {
            throw new ServiceException("已完成的演练/培训记录需保留归档，不能删除");
        }
        drillMapper.deleteById(id);
    }

    /**
     * 计划日期在指定范围内的待办演练，供调度提醒。
     */
    public List<PlanDrill> upcoming(Long orgId, LocalDate from, LocalDate to) {
        return drillMapper.selectList(new LambdaQueryWrapper<PlanDrill>()
                .eq(PlanDrill::getOrgId, orgId)
                .eq(PlanDrill::getStatus, "PLANNED")
                .ge(PlanDrill::getPlannedDate, from)
                .le(PlanDrill::getPlannedDate, to));
    }

    private PlanDrill requireLocal(Long id) {
        PlanDrill drill = drillMapper.selectById(id);
        if (drill == null || !Objects.equals(support.currentOrgId(), drill.getOrgId())) {
            throw new ServiceException("演练计划不存在或无权操作");
        }
        return drill;
    }
}
