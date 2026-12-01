package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_complaint_log")
public class DutyComplaintLog extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long logId;
    private Long orgId;
    private Long complaintId;
    private String action;
    private String actorName;
    private String assigneeName;
    private String remark;
}
