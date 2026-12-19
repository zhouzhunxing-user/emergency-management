package com.jtzn.emergency.resource.service;

import com.jtzn.emergency.common.approval.ApprovalLifecycleCallback;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 知识文献审核生命周期回调：将统一审批引擎结果回写到 emg_resource_knowledge_doc。
 */
@Component
@RequiredArgsConstructor
public class KnowledgeDocApprovalCallback implements ApprovalLifecycleCallback {

    private final ResourceKnowledgeService knowledgeService;

    @Override
    public String bizType() {
        return "KNOWLEDGE_DOC";
    }

    @Override
    public void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        knowledgeService.onApprovalDecision(orgId, bizId, "APPROVE", operatorName, remark);
    }

    @Override
    public void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        knowledgeService.onApprovalDecision(orgId, bizId, "REJECT", operatorName, remark);
    }

    @Override
    public void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
        knowledgeService.onApprovalDecision(orgId, bizId, "WITHDRAW", operatorName, remark);
    }
}
