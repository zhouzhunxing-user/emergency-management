package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 应急运输驾驶员
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_transport_driver")
public class TransportDriver extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long driverId;
    private Long orgId;
    private String driverName;
    private Long companyId;
    private String phone;
    private String licenseType;
    /** 技能分类 */
    private String skillType;
    private String licenseNo;
    private LocalDate licenseExpire;
    private String driverStatus;
    private String auditStatus;
    private String auditRemark;
    private Integer trips;
}
