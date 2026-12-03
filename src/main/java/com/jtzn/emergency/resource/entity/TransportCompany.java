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
 * 应急运输企业
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_transport_company")
public class TransportCompany extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long companyId;
    private Long orgId;
    private String companyName;
    private String creditCode;
    /** 企业类型：客货运输、固定班线旅游客车 */
    private String companyType;
    /** 固定班线 */
    private String routes;
    private String contact;
    private String phone;
    private String address;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private Integer vehicleCount;
    private Integer driverCount;
    private String auditStatus;
    private String auditNote;
}
