package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_temporary_person")
public class DutyTemporaryPerson extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long personId;
    private Long orgId;
    private String personnelNo;
    private String personName;
    private String personType;
    private Long deptId;
    private String jobType;
    private Boolean enabled;
}
