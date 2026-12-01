package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 应急调拨进度日志。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_transfer_log")
public class ResourceTransferLog extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long logId;
    private Long orgId;
    private Long transferId;
    private String action;
    private String operator;
    private String remark;
}
