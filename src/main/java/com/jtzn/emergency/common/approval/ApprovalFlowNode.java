package com.jtzn.emergency.common.approval;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 统一审批流程节点，对应表 emg_approval_flow_node。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_approval_flow_node")
public class ApprovalFlowNode extends BaseEntity {

    /** 节点ID */
    @TableId(type = IdType.AUTO)
    private Long nodeId;

    /** 所属流程定义ID */
    private Long flowId;

    /** 步骤序号（从1递增） */
    private Integer stepNo;

    /** 节点名称 */
    private String nodeName;

    /** 审批人来源 PERMISSION/ROLE/USER */
    private String approverType;

    /** 权限码/角色码/用户ID */
    private String approverValue;

    /** 审批通过时意见是否必填 1是 0否 */
    private Integer passOpinionRequired;

    /** 审批退回时意见是否必填 1是 0否 */
    private Integer rejectOpinionRequired;
}
