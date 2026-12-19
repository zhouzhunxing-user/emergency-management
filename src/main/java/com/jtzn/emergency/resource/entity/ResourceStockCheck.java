package com.jtzn.emergency.resource.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 应急物资盘点单
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_stock_check")
public class ResourceStockCheck extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long checkId;
    private Long orgId;
    private String checkNo;
    private Long warehouseId;
    @TableField(exist = false)
    private String warehouseName;
    private LocalDate checkDate;
    private String checkMethod;
    private String checker;
    private String assignee;
    private String status;
    private String approver;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime approvedAt;
    private String note;
}
