package com.jtzn.emergency.evaluation.service;

import com.jtzn.emergency.common.attachment.AttachmentAccessPolicy;
import com.jtzn.emergency.common.attachment.AttachmentBizType;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.evaluation.entity.EvalScore;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalScoreMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * 评估证据附件访问策略：评估读权限可读，评分权且任务草稿态可写。
 */
@Component
@RequiredArgsConstructor
public class EvalEvidenceAttachmentPolicy implements AttachmentAccessPolicy {

    /** 评估模块读权限集合，与控制器侧放行口径保持一致 */
    private static final List<String> EVAL_READ_PERMISSIONS = List.of(
            "eval:task:view", "emg:evaluation:overview:list", "emg:evaluation:system:list",
            "emg:evaluation:capability:list", "emg:evaluation:plan:list",
            "emg:evaluation:effect:list", "emg:evaluation:loss:list");

    private final EvalScoreMapper evalScoreMapper;
    private final EvalTaskMapper evalTaskMapper;
    private final BizScope bizScope;

    @Override
    public AttachmentBizType bizType() {
        return AttachmentBizType.EVAL_EVIDENCE;
    }

    @Override
    public void assertReadable(Long scoreId) {
        if (!hasEvalReadPermission()) {
            throw new AccessDeniedException("没有查看评估证据材料的权限");
        }
        EvalTask task = evalTaskOfScore(scoreId);
        if (!bizScope.readableOrgIds().contains(task.getOrgId())) {
            throw new AccessDeniedException("评估评分记录不存在或不在当前范围");
        }
    }

    @Override
    public void assertWritable(Long scoreId) {
        bizScope.assertLocalWrite();
        EvalTask task = evalTaskOfScore(scoreId);
        boolean allowed = SecurityUtils.hasAuthority("eval:task:score")
                || ("LOSS".equals(task.getEvalType())
                && (SecurityUtils.hasAuthority("eval:cost:edit") || SecurityUtils.hasAuthority("eval:loss:edit")));
        if (!allowed) {
            throw new AccessDeniedException("没有维护评估证据材料的权限");
        }
        if (!Objects.equals(bizScope.currentOrgId(), task.getOrgId())) {
            throw new AccessDeniedException("只能维护本机构评估任务的证据材料");
        }
        if (!"DRAFT".equals(task.getStatus())) {
            throw new ServiceException("评估任务已确认或已出报告，不能增删证据材料，请先撤回确认");
        }
    }

    @Override
    public void assertDeletable(Long bizId, Long attachmentOrgId, Long uploadUserId) {
        // 评估证据：按评估写权限 + 任务草稿态判定，彻底告别 SYS_ADMIN 硬编码
        assertWritable(bizId);
        if (!Objects.equals(bizScope.currentOrgId(), attachmentOrgId)) {
            throw new AccessDeniedException("只能删除本机构评估证据附件");
        }
    }

    /**
     * 评分对应的评估任务。
     *
     * @param scoreId 评分ID
     * @return 评估任务
     */
    private EvalTask evalTaskOfScore(Long scoreId) {
        EvalScore score = scoreId == null ? null : evalScoreMapper.selectById(scoreId);
        EvalTask task = score == null ? null : evalTaskMapper.selectById(score.getTaskId());
        if (task == null) {
            throw new ServiceException("评估评分记录不存在或不在当前范围");
        }
        return task;
    }

    private boolean hasEvalReadPermission() {
        for (String permission : EVAL_READ_PERMISSIONS) {
            if (SecurityUtils.hasAuthority(permission)) {
                return true;
            }
        }
        return false;
    }
}
