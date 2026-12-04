package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 应急专家
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_expert")
public class EmergencyExpert extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long expertId;
    private Long orgId;
    private String expertName;
    private String unit;
    private String birthMonth;
    private String gender;
    private String title;
    private String post;
    private String phone;
    private String address;
    private String field;
    private String specialties;
    private String auditStatus;
    private String auditRemark;
    private String dataSource;
}
