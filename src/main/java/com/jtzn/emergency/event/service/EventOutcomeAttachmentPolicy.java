package com.jtzn.emergency.event.service;

import com.jtzn.emergency.common.attachment.AttachmentAccessPolicy;
import com.jtzn.emergency.common.attachment.AttachmentBizType;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 处置结果附件访问策略：事件查看类权限可读，处置结果编辑权限且本机构可写。
 */
@Component
@RequiredArgsConstructor
public class EventOutcomeAttachmentPolicy implements AttachmentAccessPolicy {

    private final EventOutcomeMapper eventOutcomeMapper;
    private final BizScope bizScope;

    @Override
    public AttachmentBizType bizType() {
        return AttachmentBizType.EVENT_OUTCOME;
    }

    @Override
    public void assertReadable(Long outcomeId) {
        boolean allowed = SecurityUtils.hasAuthority("plan:event:list")
                || SecurityUtils.hasAuthority("plan:trace:view")
                || SecurityUtils.hasAuthority("event:outcome:edit");
        if (!allowed) {
            throw new AccessDeniedException("没有查看处置结果附件的权限");
        }
        EventOutcome outcome = eventOutcomeMapper.selectById(outcomeId);
        if (outcome == null) {
            throw new ServiceException("处置结果不存在");
        }
        if (!bizScope.readableOrgIds().contains(outcome.getOrgId())) {
            throw new AccessDeniedException("处置结果不存在或不在当前范围");
        }
    }

    @Override
    public void assertWritable(Long outcomeId) {
        if (!SecurityUtils.hasAuthority("event:outcome:edit")) {
            throw new AccessDeniedException("没有维护处置结果附件的权限");
        }
        EventOutcome outcome = eventOutcomeMapper.selectById(outcomeId);
        if (outcome == null) {
            throw new ServiceException("处置结果不存在");
        }
        if (!Objects.equals(bizScope.currentOrgId(), outcome.getOrgId())) {
            throw new AccessDeniedException("只能维护本机构处置结果的附件");
        }
    }

    @Override
    public void assertDeletable(Long bizId, Long attachmentOrgId, Long uploadUserId) {
        // 处置结果附件：按事件权限 + 本机构归属判定，不再依赖平台管理员身份
        assertWritable(bizId);
        if (!Objects.equals(bizScope.currentOrgId(), attachmentOrgId)) {
            throw new AccessDeniedException("只能删除本机构处置结果的附件");
        }
    }
}
