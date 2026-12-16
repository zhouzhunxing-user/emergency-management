package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.common.attachment.AttachmentAccessPolicy;
import com.jtzn.emergency.common.attachment.AttachmentBizType;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.resource.entity.KnowledgeDoc;
import com.jtzn.emergency.resource.mapper.KnowledgeDocMapper;
import com.jtzn.emergency.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 知识文献附件访问策略：本机构可维护，已发布并对外共享的文献全平台可读。
 */
@Component
@RequiredArgsConstructor
public class KnowledgeAttachmentPolicy implements AttachmentAccessPolicy {

    private final KnowledgeDocMapper knowledgeDocMapper;
    private final BizScope bizScope;

    @Override
    public AttachmentBizType bizType() {
        return AttachmentBizType.KNOWLEDGE;
    }

    @Override
    public void assertReadable(Long docId) {
        if (!SecurityUtils.hasAuthority("resource:knowledge:list")) {
            throw new AccessDeniedException("没有文献查看权限");
        }
        KnowledgeDoc doc = docId == null ? null : knowledgeDocMapper.selectById(docId);
        if (doc == null) {
            throw new ServiceException("文献不存在或不在当前范围");
        }
        boolean readable = bizScope.readableOrgIds().contains(doc.getOrgId());
        boolean sharedPublished = "PUBLISHED".equals(doc.getDocStatus())
                && Integer.valueOf(1).equals(doc.getShared());
        if (!readable && !sharedPublished) {
            throw new ServiceException("文献不存在或不在当前范围");
        }
    }

    @Override
    public void assertWritable(Long docId) {
        boolean writable = SecurityUtils.hasAuthority("resource:knowledge:create")
                || SecurityUtils.hasAuthority("resource:knowledge:edit")
                || SecurityUtils.hasAuthority("resource:knowledge:delete");
        if (!writable) {
            throw new AccessDeniedException("没有文献维护权限");
        }
        KnowledgeDoc doc = docId == null ? null : knowledgeDocMapper.selectById(docId);
        if (doc == null) {
            throw new ServiceException("文献不存在或不在当前范围");
        }
        if (!Objects.equals(bizScope.currentOrgId(), doc.getOrgId())) {
            throw new AccessDeniedException("上级只读：请切换为本级机构后操作");
        }
        if ("PENDING".equals(doc.getDocStatus())) {
            throw new ServiceException("待审核文献不能增删附件，请等待审核完成");
        }
        if (!java.util.Set.of("DRAFT", "REJECTED").contains(doc.getDocStatus())) {
            throw new ServiceException("已发布文献不能增删附件，请先退回编辑");
        }
    }

    @Override
    public void assertDeletable(Long bizId, Long attachmentOrgId, Long uploadUserId) {
        // 文献附件严格限定本机构，并需文献仍可维护（待审文献禁止增删附件）
        assertWritable(bizId);
        if (!Objects.equals(bizScope.currentOrgId(), attachmentOrgId)) {
            throw new AccessDeniedException("只能维护本机构文献的附件");
        }
        boolean manageable = SecurityUtils.hasAuthority("resource:knowledge:edit")
                || SecurityUtils.hasAuthority("resource:knowledge:delete");
        if (!manageable && !Objects.equals(bizScope.userId(), uploadUserId)) {
            throw new AccessDeniedException("只能删除本人上传的附件");
        }
    }

    @Override
    public boolean allowCrossOrgList() {
        // 共享文献的附件归属必然是文献所属机构，不能再按可读机构二次过滤
        return true;
    }
}
