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

/**
 * 应急资源仓库
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_warehouse")
public class ResourceWarehouse extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long warehouseId;
    private Long orgId;
    private String warehouseName;
    private String warehouseType;
    private String address;
    /** 经度：唯一空间坐标锚点，支持显式清空 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal longitude;
    /** 纬度：唯一空间坐标锚点，支持显式清空 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal latitude;
    private BigDecimal area;
    private BigDecimal usedArea;
    private String manager;
    private String phone;
    private String iotStatus;
    private String lastSync;
    private Integer status;
}
