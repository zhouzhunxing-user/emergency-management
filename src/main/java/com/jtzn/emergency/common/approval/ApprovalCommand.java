package com.jtzn.emergency.common.approval;

import lombok.Builder;
import lombok.Data;

/**
 * 审批动作入参：业务模块只描述「谁对哪张单据做了什么动作」，落库与外部对接由端口实现负责。
 */
@Data
@Builder
public class ApprovalCommand {

    /** 业务所属机构 */
    private Long orgId;

    /** 业务类型，如 RESOURCE_LEDGER、ATTENDANCE_APP、STOCK_MOVE、STOCK_CHECK、PLAN_DOC */
    private String bizType;

    /** 业务对象ID */
    private Long bizId;

    /** 业务单号快照 */
    private String bizNo;

    /** 业务标题快照 */
    private String bizTitle;

    /** 动作前状态 */
    private String fromStatus;

    /** 动作后状态 */
    private String toStatus;

    /** 操作人ID */
    private Long operatorId;

    /** 操作人姓名 */
    private String operatorName;

    /** 审批意见 */
    private String remark;

    /** 预留：业务中台审批实例ID */
    private String externalInstanceId;

    /** 关联本地审批实例ID */
    private Long instanceId;

    /** 审批步骤序号 */
    private Integer stepNo;

    /** 审批节点名称 */
    private String nodeName;

    /** 审批动作 */
    private ApprovalAction action;
}
