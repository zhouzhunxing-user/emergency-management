package com.jtzn.emergency.common.approval;

import lombok.Builder;
import lombok.Data;

/**
 * 发起统一审批实例的入参。
 */
@Data
@Builder
public class ApprovalStartCommand {

    /** 业务所属机构ID */
    private Long orgId;

    /** 业务类型编码 */
    private String bizType;

    /** 业务主键ID */
    private Long bizId;

    /** 业务单号 */
    private String bizNo;

    /** 业务标题 */
    private String bizTitle;

    /** 发起人ID（可空，默认当前登录人） */
    private Long applicantId;

    /** 发起人姓名（可空，默认当前登录人姓名） */
    private String applicantName;

    /** 提交前业务状态 */
    private String fromStatus;

    /** 业务详情前端路由路径 */
    private String routePath;

    /** 提交说明 */
    private String remark;
}
