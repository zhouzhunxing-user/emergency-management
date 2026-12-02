package com.jtzn.emergency.resource.integration;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 仓储物联推送的单条库存记录。
 */
@Data
public class WarehouseIotRecord {

    /** 仓库ID */
    private Long warehouseId;

    /** 仓库名称，未传ID时按名称匹配 */
    private String warehouseName;

    /** 物资ID */
    private Long materialId;

    /** 物资名称，未传ID时按名称匹配 */
    private String materialName;

    /** 实时库存数量 */
    private BigDecimal quantity;

    /** 批次号 */
    private String batchNo;

    /** 设备采集时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime occurredAt;
}
