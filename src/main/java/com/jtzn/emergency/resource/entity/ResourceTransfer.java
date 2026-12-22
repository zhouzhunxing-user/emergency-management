package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 应急物资调拨单
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_transfer")
public class ResourceTransfer extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long transferId;
    private Long orgId;
    private Long fromOrgId;
    private Long toOrgId;
    private String transferNo;
    private Long materialId;
    /** 调出仓库ID：记录调拨出库时的来源仓库，便于追溯与去向展示 */
    private Long fromWarehouseId;
    private Long toMaterialId;
    /** 关联事件ID，用于按事件汇总处置成本 */
    private Long eventId;
    private BigDecimal quantity;
    private String fromLocation;
    private String toLocation;
    /** 目标去向类型：WAREHOUSE-调入仓库 / LOCATION-具体地点 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String targetType;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long receiveWarehouseId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String receiveLocation;
    private String reason;
    private String priority;
    private String applicant;
    private Long applicantId;
    private String approver;
    private String status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime planTime;
    private String logistics;
    private BigDecimal cost;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime outTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime signTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime returnTime;
    private String rejectReason;
    private String exceptionNote;
}
