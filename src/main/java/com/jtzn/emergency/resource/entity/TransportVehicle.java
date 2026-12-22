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
 * 应急运输车辆
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_transport_vehicle")
public class TransportVehicle extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long vehicleId;
    private Long orgId;
    private String plate;
    private String vehicleType;
    private String capacity;
    private Long companyId;
    /** 挂载仓库ID：资源总览地图的唯一空间坐标锚点 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long warehouseId;
    private String driver;
    private String vehicleStatus;
    private String auditStatus;
    private String auditRemark;
    private String location;
    /** 历史坐标列，保留兼容历史脚本，资源总览不再使用 */
    private BigDecimal longitude;
    private BigDecimal latitude;
    private BigDecimal mileage;
    private LocalDate insuranceExpire;
    private LocalDate inspectionExpire;
    /** 挂载仓库名称（列表回填，非物理列） */
    @TableField(exist = false)
    private String warehouseName;
}
