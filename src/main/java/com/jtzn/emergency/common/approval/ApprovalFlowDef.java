package com.jtzn.emergency.common.approval;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 统一审批流程定义，对应表 emg_approval_flow_def。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_approval_flow_def")
public class ApprovalFlowDef extends BaseEntity {

    /** 流程定义ID */
    @TableId(type = IdType.AUTO)
    private Long flowId;

    /** 机构ID：0=全平台默认，非0=本机构自定义覆盖 */
    private Long orgId;

    /** 业务类型编码 */
    private String bizType;

    /** 流程名称 */
    private String flowName;

    /** 所属模块名称 */
    private String moduleName;

    /** 是否启用审批 1启用 0免审直通 */
    private Integer enabled;

    /** 是否允许申请人撤回 1允许 0禁止 */
    private Integer allowWithdraw;

    /** 流程说明 */
    private String remark;
}
