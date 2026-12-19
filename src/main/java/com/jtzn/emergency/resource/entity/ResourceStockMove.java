package com.jtzn.emergency.resource.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 应急物资出入库单
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_stock_move")
public class ResourceStockMove extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long moveId;
    private Long orgId;
    private String moveNo;
    private String moveType;
    private Long materialId;
    private BigDecimal quantity;
    private String batchNo;
    private Long warehouseId;
    /** 关联事件ID，用于按事件汇总处置成本 */
    private Long eventId;
    private String supplier;
    private String operator;
    private Long applicantId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime moveTime;
    private String status;
    private String dataSource;
    private String note;
    private String attachmentName;
}
