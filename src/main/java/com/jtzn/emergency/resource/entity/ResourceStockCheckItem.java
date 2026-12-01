package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 应急物资盘点明细
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_stock_check_item")
public class ResourceStockCheckItem extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long itemId;
    private Long checkId;
    private Long orgId;
    private Long materialId;
    private String materialName;
    private BigDecimal bookQty;
    private BigDecimal realQty;
    private BigDecimal diffQty;
    private String unit;
}
