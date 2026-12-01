package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;

@Data
@TableName("emg_duty_transfer_log")
public class DutyTransferLog extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long logId;
    private Long orgId;
    private Long taskId;
    private String action;
    private String actorName;
    private String remark;
    private String fromStatus;
    private String toStatus;
}
