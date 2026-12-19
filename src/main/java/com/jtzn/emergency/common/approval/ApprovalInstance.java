package com.jtzn.emergency.common.approval;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 统一审批实例，对应表 emg_approval_instance。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_approval_instance")
public class ApprovalInstance extends BaseEntity {

    /** 审批实例ID */
    @TableId(type = IdType.AUTO)
    private Long instanceId;

    /** 业务所属机构ID */
    private Long orgId;

    /** 命中的流程定义ID */
    private Long flowId;

    /** 业务类型 */
    private String bizType;

    /** 业务主键ID */
    private Long bizId;

    /** 业务单号快照 */
    private String bizNo;

    /** 业务标题快照 */
    private String bizTitle;

    /** 发起人ID */
    private Long applicantId;

    /** 发起人姓名快照 */
    private String applicantName;

    /** 当前步骤序号 */
    private Integer currentStep;

    /** 总步骤数 */
    private Integer totalSteps;

    /** 当前节点名称快照 */
    private String currentNodeName;

    /** 当前审批人类型 */
    private String currentApproverType;

    /** 当前审批人值 */
    private String currentApproverValue;

    /** 实例状态 PENDING/APPROVED/REJECTED/WITHDRAWN/CANCELLED */
    private String status;

    /** 业务详情跳转路径 */
    private String routePath;

    /** 办结时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime finishedAt;
}
