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
 * 应急救援队伍
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_rescue_team")
public class RescueTeam extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long teamId;
    private Long orgId;
    private String teamName;
    private String teamType;
    private Integer peopleCount;
    private String leader;
    private String phone;
    private String location;
    /** 历史坐标列，保留兼容历史脚本，资源总览不再使用 */
    private BigDecimal longitude;
    private BigDecimal latitude;
    private String eventTypes;
    private String equipment;
    private String expertNames;
    private String techLevel;
    private String teamStatus;
    private String auditStatus;
    private String auditRemark;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long emergencyOrgId;
    /** 挂载仓库ID：资源总览地图的唯一空间坐标锚点 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long warehouseId;
    @TableField(exist = false)
    private String emergencyOrgName;
    /** 挂载仓库名称（列表回填，非物理列） */
    @TableField(exist = false)
    private String warehouseName;
}
