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

import java.time.LocalDate;

/**
 * 人员资质证书
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_staff_cert")
public class StaffCert extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long certId;
    private Long orgId;
    private Long staffId;
    private String certName;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String certNo;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate issuedDate;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate expireDate;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String issuer;
    @TableField(exist = false)
    private String state;
    @TableField(exist = false)
    private Long daysLeft;
    @TableField(exist = false)
    private Integer warnDays;
}
