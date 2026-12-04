package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 应急救援人员
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_rescue_staff")
public class RescueStaff extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long staffId;
    private Long orgId;
    private Long teamId;
    private String staffName;
    private String idCard;
    private String gender;
    private String birthMonth;
    private String phone;
    private String post;
    private String staffStatus;
    /** 离岗截止日期，当天及之前不可派出 */
    private java.time.LocalDate leaveEndDate;
    /** 任务占用：1是，0否 */
    private Integer taskBusy;
    private String dataSource;
    private String auditStatus;
    private String auditRemark;
}
