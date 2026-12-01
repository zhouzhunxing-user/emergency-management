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
    private String dataSource;
    private Integer returnable;
    private BigDecimal monthUse;
    private Integer status;
}
