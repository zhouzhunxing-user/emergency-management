package com.jtzn.emergency.event.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.entity.PlanEventLog;
import com.jtzn.emergency.plan.mapper.PlanEventLogMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 事件查询与留痕的统一入口，供评估、可视化与值守复用。
 */
@Service
@RequiredArgsConstructor
public class EventQueryService {

    private final PlanEventMapper eventMapper;
    private final PlanEventLogMapper logMapper;
    private final SysUserMapper userMapper;
    private final BizScope bizScope;

    /**
     * 查询事件并校验可读。
     *
     * @param eventId 事件ID
     * @return 事件
     */
    public PlanEvent requireReadable(Long eventId) {
        PlanEvent event = eventMapper.selectById(eventId);
        if (event == null) {
            throw new ServiceException("事件不存在");
        }
        // P-10：按当前会话可读范围校验，不再因平台管理员身份跳过机构归属
        if (!bizScope.readableOrgIds().contains(event.getOrgId())) {
            throw new ServiceException("事件不存在或不在当前范围");
        }
        return event;
    }

    /**
     * 查询本机构事件并要求可写。
     *
     * @param eventId 事件ID
     * @return 事件
     */
    public PlanEvent requireLocal(Long eventId) {
        PlanEvent event = requireReadable(eventId);
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), event.getOrgId())) {
            throw new ServiceException("只能办理本机构的事件");
        }
        return event;
    }

    /**
     * 把事件绑定到值班记录，已有手工事件在关联后视为记录转事件。
     *
     * @param eventId  事件ID
     * @param recordId 记录ID
     */
    public void bindRecord(Long eventId, Long recordId) {
        PlanEvent event = requireLocal(eventId);
        if (event.getRecordId() == null) {
            event.setRecordId(recordId);
            if (!StringUtils.hasText(event.getSourceType()) || "MANUAL".equals(event.getSourceType())) {
                event.setSourceType("DUTY_RECORD");
            }
            eventMapper.updateById(event);
        }
    }

    /**
     * 事件编号，不存在时返回 null。
     *
     * @param eventId 事件ID
     * @return 事件编号
     */
    public String eventNo(Long eventId) {
        if (eventId == null) {
            return null;
        }
        PlanEvent event = eventMapper.selectById(eventId);
        return event == null ? null : event.getEventNo();
    }

    /**
     * 按机构范围查询事件。
     *
     * @param status   状态，可空
     * @param category 事件类别，可空
     * @return 事件列表
     */
    public List<PlanEvent> listByScope(String status, String category) {
        return eventMapper.selectList(new LambdaQueryWrapper<PlanEvent>()
                .in(PlanEvent::getOrgId, bizScope.readableOrgIds())
                .eq(StringUtils.hasText(status), PlanEvent::getStatus, status)
                .eq(StringUtils.hasText(category), PlanEvent::getCategory, category)
                .orderByDesc(PlanEvent::getOccurredAt)
                .orderByDesc(PlanEvent::getEventId));
    }

    /**
     * 写事件时间线。
     *
     * @param event   事件
     * @param action  动作
     * @param title   标题
     * @param content 说明
     */
    public void log(PlanEvent event, String action, String title, String content) {
        PlanEventLog log = new PlanEventLog();
        log.setOrgId(event.getOrgId());
        log.setEventId(event.getEventId());
        log.setAction(action);
        log.setTitle(safeText(title, 200));
        log.setContent(safeText(content, 500));
        log.setOperator(userName());
        log.setLogTime(LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")));
        logMapper.insert(log);
    }

    /**
     * 安全截断文本，避免 long varchar 溢出导致 SQL 500。
     *
     * @param text 原文
     * @param max  最大长度
     * @return 截断后的文本
     */
    private String safeText(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    /**
     * 当前操作人姓名。
     *
     * @return 姓名
     */
    private String userName() {
        SysUser user = userMapper.selectById(bizScope.userId());
        return user == null ? "系统" : user.getNickName();
    }
}
