package com.jtzn.emergency.evaluation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.attachment.AttachmentAccessPolicy;
import com.jtzn.emergency.common.attachment.AttachmentBizType;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.evaluation.entity.EvalReplay;
import com.jtzn.emergency.evaluation.entity.EvalReplayNode;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalReplayMapper;
import com.jtzn.emergency.evaluation.mapper.EvalReplayNodeMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * 过程再现附件访问策略：评估读权限可读，再现编辑权且未确认可写。
 */
@Component
@RequiredArgsConstructor
public class EvalReplayAttachmentPolicy implements AttachmentAccessPolicy {

    /** 评估模块读权限集合，与控制器侧放行口径保持一致 */
    private static final List<String> EVAL_READ_PERMISSIONS = List.of(
            "eval:task:view", "emg:evaluation:overview:list", "emg:evaluation:system:list",
            "emg:evaluation:capability:list", "emg:evaluation:plan:list",
            "emg:evaluation:effect:list", "emg:evaluation:loss:list");

    private final EvalReplayNodeMapper evalReplayNodeMapper;
    private final EvalReplayMapper evalReplayMapper;
    private final EvalTaskMapper evalTaskMapper;
    private final BizScope bizScope;

    @Override
    public AttachmentBizType bizType() {
        return AttachmentBizType.EVAL_REPLAY;
    }

    @Override
    public void assertReadable(Long nodeId) {
        if (!hasEvalReadPermission()) {
            throw new AccessDeniedException("没有查看过程再现材料的权限");
        }
        EvalReplay replay = replayOfNode(nodeId);
        if (!bizScope.readableOrgIds().contains(replay.getOrgId())) {
            throw new AccessDeniedException("过程再现不存在或不在当前范围");
        }
    }

    @Override
    public void assertWritable(Long nodeId) {
        bizScope.assertLocalWrite();
        if (!SecurityUtils.hasAuthority("eval:replay:edit")) {
            throw new AccessDeniedException("没有维护过程再现材料的权限");
        }
        EvalReplay replay = replayOfNode(nodeId);
        if (!Objects.equals(bizScope.currentOrgId(), replay.getOrgId())) {
            throw new AccessDeniedException("只能维护本机构的过程再现材料");
        }
        if ("CONFIRMED".equals(replay.getStatus())) {
            throw new ServiceException("过程再现已确认，不能增删材料，请先重新编辑");
        }
        long evaluated = evalTaskMapper.selectCount(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getEventId, replay.getEventId())
                .in(EvalTask::getStatus, List.of("CONFIRMED", "REPORTED", "ARCHIVED")));
        if (evaluated > 0) {
            throw new ServiceException("该事件评估已确认，不能再修改过程再现材料");
        }
    }

    @Override
    public void assertDeletable(Long bizId, Long attachmentOrgId, Long uploadUserId) {
        assertWritable(bizId);
        if (!Objects.equals(bizScope.currentOrgId(), attachmentOrgId)) {
            throw new AccessDeniedException("只能删除本机构过程再现附件");
        }
    }

    /**
     * 节点对应的过程再现记录。
     *
     * @param nodeId 节点ID
     * @return 过程再现
     */
    private EvalReplay replayOfNode(Long nodeId) {
        EvalReplayNode node = nodeId == null ? null : evalReplayNodeMapper.selectById(nodeId);
        EvalReplay replay = node == null ? null : evalReplayMapper.selectById(node.getReplayId());
        if (replay == null) {
            throw new ServiceException("过程再现节点不存在或不在当前范围");
        }
        return replay;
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
