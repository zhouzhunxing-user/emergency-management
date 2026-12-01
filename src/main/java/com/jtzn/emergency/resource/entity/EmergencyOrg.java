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
 * 应急机构
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_emergency_org")
public class EmergencyOrg extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long emergencyOrgId;
    private Long orgId;
    private String orgName;
    private String orgType;
    private String creditCode;
    private String address;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private String phone;
    private String leader;
    private String leaderTitle;
    private String duties;
    private String coverage;
    private String eventTypes;
    private Integer staffCount;
    private String auditStatus;
    private String auditRemark;
    private String dataSource;
}
