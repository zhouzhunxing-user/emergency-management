package com.jtzn.emergency.common.approval;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 统一审批记录，对应表 emg_approval_record。
 * <p>
 * 刻意不继承 BaseEntity：审批记录是只增不改的流水，只有创建时间没有更新语义，
 * 且 create_time 由端口按北京时间显式写入。
 */
@Data
@TableName("emg_approval_record")
public class ApprovalRecord {

    /** 主键ID */
    @TableId(type = IdType.AUTO)
    private Long recordId;

    /** 关联审批实例ID */
    private Long instanceId;

    /** 审批步骤序号 */
    private Integer stepNo;

    /** 审批节点名称 */
    private String nodeName;

    /** 业务所属机构 */
    private Long orgId;

    /** 业务类型 */
    private String bizType;

    /** 业务对象ID */
    private Long bizId;

    /** 业务单号快照 */
    private String bizNo;

    /** 业务标题快照 */
    private String bizTitle;

    /** 预留：业务中台审批实例ID */
    private String externalInstanceId;

    /** 动作 SUBMIT/APPROVE/REJECT/WITHDRAW/CANCEL */
    private String action;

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

    /** 发生时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;
}
