package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_complaint")
public class DutyComplaint extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long complaintId;
    private String complaintNo;
    private Long orgId;
    private Long callId;
    private Long recordId;
    private String sourceOrderNo;
    private LocalDateTime complaintTime;
    private String title;
    private String status;
    private Long assigneeId;
    private String assigneeName;
    private String resolution;
    private String publicFeedback;
    @JsonIgnore
    @TableField(select = false)
    private String lookupHash;
    private Integer version;

    /** 来源渠道 CUSTOMER_PUSH/VOICE_CALL/MANUAL/IMPORT */
    private String sourceChannel;

    /** 外部客服回写状态 NONE/SIMULATED/SYNCED/FAILED */
    private String callbackStatus;

    /** 最近回写时间 */
    private LocalDateTime callbackTime;

    /** 回写说明或失败原因 */
    private String callbackRemark;

    /** 回访满意度 1~5 */
    private Integer satisfactionScore;

    /** 回访意见 */
    private String satisfactionNote;

    /** 回访时间 */
    private LocalDateTime revisitTime;

    /** 回访人 */
    private String revisitByName;
}
