package com.jtzn.emergency.common.approval;

/**
 * 审批生命周期业务回调 SPI：由各业务模块实现并注册为 Spring Bean，
 * 避免 common/approval 反向耦合业务 Mapper 或 Service。
 */
public interface ApprovalLifecycleCallback {

    /**
     * 支持的业务类型编码（与 emg_approval_flow_def.biz_type 一致）。
     *
     * @return 业务类型编码
     */
    String bizType();

    /**
     * 全部审批节点通过后回调业务模块。
     *
     * @param orgId        机构ID
     * @param bizId        业务主键ID
     * @param operatorId   最后一级审批人ID
     * @param operatorName 最后一级审批人姓名
     * @param remark       审批意见
     */
    void onApproved(Long orgId, Long bizId, Long operatorId, String operatorName, String remark);

    /**
     * 任一审批节点退回后回调业务模块。
     *
     * @param orgId        机构ID
     * @param bizId        业务主键ID
     * @param operatorId   审批人ID
     * @param operatorName 审批人姓名
     * @param remark       退回原因
     */
    void onRejected(Long orgId, Long bizId, Long operatorId, String operatorName, String remark);

    /**
     * 申请人撤回提交后回调业务模块。
     *
     * @param orgId        机构ID
     * @param bizId        业务主键ID
     * @param operatorId   申请人ID
     * @param operatorName 申请人姓名
     * @param remark       撤回说明
     */
    default void onWithdrawn(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
    }

    /**
     * 审批实例取消作废后回调业务模块。
     *
     * @param orgId        机构ID
     * @param bizId        业务主键ID
     * @param operatorId   操作人ID
     * @param operatorName 操作人姓名
     * @param remark       取消原因
     */
    default void onCancelled(Long orgId, Long bizId, Long operatorId, String operatorName, String remark) {
    }

    /**
     * 返回审批中心详情抽屉展示的原单据核心摘要字段（建议 4～6 项，空值将被自动过滤）。
     *
     * @param orgId 机构ID
     * @param bizId 业务主键ID
     * @return 核心摘要字段列表
     */
    default java.util.List<SummaryField> summaryFields(Long orgId, Long bizId) {
        return java.util.List.of();
    }

    /** 审批中心原单据核心摘要键值对 */
    record SummaryField(String label, String value) {
        public static SummaryField of(String label, String value) {
            return new SummaryField(label, value);
        }
    }
}
