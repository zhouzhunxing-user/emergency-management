package com.jtzn.emergency.event.service;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 事件处置结果登记与确认。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EventOutcomeService {

    private static final String[] COPY_IGNORES = {"outcomeId", "eventId", "orgId", "dataSource", "confirmed",
            "confirmedBy", "confirmedAt", "createBy", "createTime", "updateBy", "updateTime", "deleted", "remark"};

    private final EventOutcomeMapper outcomeMapper;
    private final PlanEventMapper eventMapper;
    private final EventQueryService eventQueryService;
    private final BizScope bizScope;

    /**
     * 查询事件的处置结果。
     *
     * @param eventId 事件ID
     * @return 处置结果，未登记时返回 null
     */
    public EventOutcome byEvent(Long eventId) {
        eventQueryService.requireReadable(eventId);
        return findByEvent(eventId);
    }

    /**
     * 保存处置结果，可新增也可修改。
     *
     * @param request 处置结果
     * @return 处置结果ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long save(EventOutcome request) {
        if (request == null || request.getEventId() == null) {
            throw new ServiceException("请选择事件");
        }
        PlanEvent event = eventQueryService.requireLocal(request.getEventId());
        if ("CANCELED".equals(event.getStatus())) {
            throw new ServiceException("已作废事件不能登记处置结果");
        }
        validate(request, event);
        EventOutcome existing = findByEvent(event.getEventId());
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"));
        if (existing == null) {
            request.setOutcomeId(null);
            request.setOrgId(event.getOrgId());
            request.setDataSource("MANUAL");
            request.setConfirmed(1);
            request.setConfirmedBy(bizScope.userId());
            request.setConfirmedAt(now);
            outcomeMapper.insert(request);
            markOutcomeStatus(event, "CONFIRMED");
            if ("CLOSED".equals(event.getStatus()) && request.getClosedAt() != null) {
                eventMapper.update(null, new LambdaUpdateWrapper<PlanEvent>()
                        .eq(PlanEvent::getEventId, event.getEventId())
                        .set(PlanEvent::getClosedAt, request.getClosedAt()));
            }
            eventQueryService.log(event, "OUTCOME_SAVE", "登记处置结果",
                    "到场 " + text(request.getArrivedAt()) + "，恢复通行 " + text(request.getRecoveredAt())
                            + "，结束 " + text(request.getClosedAt()));
            return request.getOutcomeId();
        }
        boolean closed = "CLOSED".equals(event.getStatus());
        boolean forecastChanged = changed(existing.getCauseJudged(), request.getCauseJudged())
                || changed(existing.getTrendForecast(), request.getTrendForecast())
                || changed(existing.getSecondaryForecast(), request.getSecondaryForecast());
        boolean coreChanged = forecastChanged
                || !Objects.equals(existing.getReportedAt(), request.getReportedAt())
                || !Objects.equals(existing.getArrivedAt(), request.getArrivedAt())
                || !Objects.equals(existing.getRecoveredAt(), request.getRecoveredAt())
                || !Objects.equals(existing.getClosedAt(), request.getClosedAt())
                || !Objects.equals(existing.getDeathCount(), request.getDeathCount())
                || !Objects.equals(existing.getInjuryCount(), request.getInjuryCount())
                || !Objects.equals(existing.getVehicleCount(), request.getVehicleCount())
                || decimalChanged(existing.getDirectLoss(), request.getDirectLoss())
                || decimalChanged(existing.getIndirectLoss(), request.getIndirectLoss())
                || decimalChanged(existing.getTollLoss(), request.getTollLoss());
        if (closed && coreChanged && !StringUtils.hasText(request.getRemark())) {
            throw new ServiceException("事件已闭环，修改关键时间、伤亡损失或预判指标须填写修改说明");
        }
        // P-12：显式 set 全部可编辑列，保证清空可选字段（置 null）能真正落库；保存即生效（confirmed=1）
        outcomeMapper.update(null, new LambdaUpdateWrapper<EventOutcome>()
                .eq(EventOutcome::getOutcomeId, existing.getOutcomeId())
                .set(EventOutcome::getReportedAt, request.getReportedAt())
                .set(EventOutcome::getArrivedAt, request.getArrivedAt())
                .set(EventOutcome::getRecoveredAt, request.getRecoveredAt())
                .set(EventOutcome::getClosedAt, request.getClosedAt())
                .set(EventOutcome::getTargetArriveMinutes, request.getTargetArriveMinutes())
                .set(EventOutcome::getDeathCount, request.getDeathCount())
                .set(EventOutcome::getInjuryCount, request.getInjuryCount())
                .set(EventOutcome::getVehicleCount, request.getVehicleCount())
                .set(EventOutcome::getDirectLoss, request.getDirectLoss())
                .set(EventOutcome::getIndirectLoss, request.getIndirectLoss())
                .set(EventOutcome::getTollLoss, request.getTollLoss())
                .set(EventOutcome::getAffectedLanes, request.getAffectedLanes())
                .set(EventOutcome::getCongestionKm, request.getCongestionKm())
                .set(EventOutcome::getCauseJudged, request.getCauseJudged())
                .set(EventOutcome::getCauseInvestigated, request.getCauseInvestigated())
                .set(EventOutcome::getTrendForecast, request.getTrendForecast())
                .set(EventOutcome::getTrendActual, request.getTrendActual())
                .set(EventOutcome::getSecondaryForecast, request.getSecondaryForecast())
                .set(EventOutcome::getSecondaryActual, request.getSecondaryActual())
                .set(EventOutcome::getMonitoredBefore, request.getMonitoredBefore())
                .set(EventOutcome::getMonitoredDuring, request.getMonitoredDuring())
                .set(EventOutcome::getSatisfaction, request.getSatisfaction())
                .set(EventOutcome::getDisposalSummary, request.getDisposalSummary())
                .set(EventOutcome::getConfirmed, 1)
                .set(EventOutcome::getConfirmedBy, bizScope.userId())
                .set(EventOutcome::getConfirmedAt, now));
        if (!"CONFIRMED".equals(event.getOutcomeStatus())) {
            markOutcomeStatus(event, "CONFIRMED");
        }
        if (closed && request.getClosedAt() != null) {
            eventMapper.update(null, new LambdaUpdateWrapper<PlanEvent>()
                    .eq(PlanEvent::getEventId, event.getEventId())
                    .set(PlanEvent::getClosedAt, request.getClosedAt()));
        }
        if (closed && coreChanged) {
            eventQueryService.log(event, "OUTCOME_EDIT", "修订处置结果", request.getRemark().strip());
        }
        return existing.getOutcomeId();
    }

    /**
     * 确认处置结果。
     *
     * @param outcomeId 处置结果ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long outcomeId) {
        EventOutcome outcome = outcomeMapper.selectById(outcomeId);
        if (outcome == null) {
            throw new ServiceException("处置结果不存在");
        }
        PlanEvent event = eventQueryService.requireLocal(outcome.getEventId());
        if ("CANCELED".equals(event.getStatus())) {
            throw new ServiceException("已作废事件不能确认处置结果");
        }
        if (Integer.valueOf(1).equals(outcome.getConfirmed())) {
            return;
        }
        outcome.setConfirmed(1);
        outcome.setConfirmedBy(bizScope.userId());
        outcome.setConfirmedAt(LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")));
        outcomeMapper.updateById(outcome);
        markOutcomeStatus(event, "CONFIRMED");
        // 已闭环事件同步以处置结果的实际结束时间为准，避免列表/统计/评估截止日口径分裂
        if ("CLOSED".equals(event.getStatus()) && outcome.getClosedAt() != null) {
            eventMapper.update(null, new LambdaUpdateWrapper<PlanEvent>()
                    .eq(PlanEvent::getEventId, event.getEventId())
                    .set(PlanEvent::getClosedAt, outcome.getClosedAt()));
        }
        eventQueryService.log(event, "OUTCOME_CONFIRM", "确认处置结果", "处置结果已确认，可用于评估");
    }

    /**
     * 按事件查询处置结果。
     *
     * @param eventId 事件ID
     * @return 处置结果
     */
    private EventOutcome findByEvent(Long eventId) {
        List<EventOutcome> rows = outcomeMapper.selectList(new LambdaQueryWrapper<EventOutcome>()
                .eq(EventOutcome::getEventId, eventId)
                .orderByDesc(EventOutcome::getOutcomeId)
                .last("LIMIT 1"));
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * 更新事件上的处置结果登记状态。
     *
     * @param event  事件
     * @param status 状态
     */
    private void markOutcomeStatus(PlanEvent event, String status) {
        event.setOutcomeStatus(status);
        eventMapper.updateById(event);
    }

    /**
     * 校验处置结果的必填项与时间先后。
     *
     * @param request 处置结果
     * @param event   事件
     */
    private void validate(EventOutcome request, PlanEvent event) {
        if (request.getClosedAt() == null) {
            throw new ServiceException("请填写处置结束时间");
        }
        LocalDateTime occurredAt = event.getOccurredAt();
        if (occurredAt != null) {
            if (request.getReportedAt() != null && request.getReportedAt().isBefore(occurredAt)) {
                throw new ServiceException("上报时间不能早于事件发生时间");
            }
            if (request.getArrivedAt() != null && request.getArrivedAt().isBefore(occurredAt)) {
                throw new ServiceException("救援力量到场时间不能早于事件发生时间");
            }
            if (request.getRecoveredAt() != null && request.getRecoveredAt().isBefore(occurredAt)) {
                throw new ServiceException("恢复通行时间不能早于事件发生时间");
            }
            if (request.getClosedAt().isBefore(occurredAt)) {
                throw new ServiceException("处置结束时间不能早于事件发生时间");
            }
        }
        if (request.getArrivedAt() != null && request.getRecoveredAt() != null
                && request.getRecoveredAt().isBefore(request.getArrivedAt())) {
            throw new ServiceException("恢复通行时间不能早于到场时间");
        }
        LocalDateTime endFloor = request.getRecoveredAt() != null ? request.getRecoveredAt()
                : request.getArrivedAt() != null ? request.getArrivedAt() : occurredAt;
        if (endFloor != null && request.getClosedAt().isBefore(endFloor)) {
            throw new ServiceException(request.getRecoveredAt() != null
                    ? "处置结束时间不能早于恢复通行时间"
                    : request.getArrivedAt() != null ? "处置结束时间不能早于到场时间" : "处置结束时间不能早于事件发生时间");
        }
        requireNonNegative(request.getDeathCount(), "死亡人数");
        requireNonNegative(request.getInjuryCount(), "受伤人数");
        requireNonNegative(request.getVehicleCount(), "涉及车辆数");
        requireNonNegative(request.getDirectLoss(), "直接经济损失");
        requireNonNegative(request.getIndirectLoss(), "间接经济损失");
        requireNonNegative(request.getTollLoss(), "通行费损失");
        requireNonNegative(request.getCongestionKm(), "拥堵长度");
        if (request.getSatisfaction() != null
                && (request.getSatisfaction() < 0 || request.getSatisfaction() > 100)) {
            throw new ServiceException("公众满意度应在 0 至 100 之间");
        }
    }

    /**
     * 非负校验。
     *
     * @param value 值
     * @param label 字段名
     */
    private void requireNonNegative(Number value, String label) {
        if (value == null) {
            return;
        }
        if (value instanceof BigDecimal decimal && decimal.signum() < 0) {
            throw new ServiceException(label + "不能为负数");
        }
        if (!(value instanceof BigDecimal) && value.doubleValue() < 0) {
            throw new ServiceException(label + "不能为负数");
        }
    }

    /**
     * 取第一个非空时间。
     *
     * @param values 时间列表
     * @return 第一个非空值
     */
    private LocalDateTime firstNonNull(LocalDateTime... values) {
        for (LocalDateTime value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    /**
     * 字符串是否发生变化。
     *
     * @param before 修改前
     * @param after  修改后
     * @return 是否变化
     */
    private boolean changed(String before, String after) {
        String b = before == null ? "" : before.trim();
        String a = after == null ? "" : after.trim();
        return !Objects.equals(b, a);
    }

    private boolean decimalChanged(BigDecimal before, BigDecimal after) {
        if (before == null && after == null) {
            return false;
        }
        if (before == null || after == null) {
            return true;
        }
        return before.compareTo(after) != 0;
    }

    /**
     * 时间转文本。
     *
     * @param time 时间
     * @return 文本
     */
    private String text(LocalDateTime time) {
        return time == null ? "—" : time.toString().replace('T', ' ');
    }
}
