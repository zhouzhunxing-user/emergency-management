package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 按单位与登录账号隔离的个人联系人。 */
@Data
@TableName("emg_duty_contact")
public class DutyContact {
    @TableId(type = IdType.AUTO)
    private Long contactId;
    private Long orgId;
    private Long ownerId;
    private String displayName;
    private String phone;
    private String category;
    private String remark;
    private LocalDate birthday;
    private String dataSource;
    private String sourceKey;
    private Integer version;
    private Long createBy;
    private LocalDateTime createTime;
    private Long updateBy;
    private LocalDateTime updateTime;
}
