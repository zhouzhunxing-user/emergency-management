package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 应急物资台账
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_material")
public class ResourceMaterial extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long materialId;
    private Long orgId;
    private Long categoryId;
    private String materialName;
    private String spec;
    private String unit;
    private BigDecimal quantity;
    private BigDecimal warnThreshold;
    private Long warehouseId;
    private String location;
    private String ownerName;
    private String ownerPhone;
    private String batchNo;
    /** 生产日期（可选） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate productionDate;
    /** 有效期至（可选） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate expireDate;
    /** 临期提前提醒天数（可选，空默认 30 天） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer expireWarnDays;
    /** 存储环境要求（可选，字典 emg_storage_env） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String storageRequirement;
    /** 本级自留保底数量（可选，对外调拨时刨除） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal selfReserveQty;
    /** 参考单价（元），用于处置成本估算 */
    private BigDecimal refPrice;
    private String dataSource;
    private Integer returnable;
    private Integer status;
}
