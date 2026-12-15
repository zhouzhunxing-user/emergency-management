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
    @TableField(exist = false)
    private String emergencyOrgName;
}
