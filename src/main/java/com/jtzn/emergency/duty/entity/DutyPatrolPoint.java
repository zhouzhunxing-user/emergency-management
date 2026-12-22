package com.jtzn.emergency.duty.entity;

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
 * 现场巡查标准点位台账：本机构统一维护的巡查地点，可挂载仓库并维护坐标。
 */
@TableName("emg_duty_patrol_point")
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class DutyPatrolPoint extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long pointId;
    private Long orgId;
    private String pointName;
    /** FIELD现场点位 / FACILITY设施仓库 */
    private String pointType;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long warehouseId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String address;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal longitude;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal latitude;
    /** 1启用，0停用 */
    private Integer status;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;
}
