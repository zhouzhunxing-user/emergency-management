package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 月度排班。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_schedule")
public class DutySchedule extends BaseEntity {

    /** 排班ID */
    @TableId(type = IdType.AUTO)
    private Long scheduleId;

    /** 所属机构ID */
    private Long orgId;

    /** 排班月份 yyyy-MM */
    private String scheduleMonth;

    /** 状态：DRAFT草稿，PUBLISHED已发布 */
    private String status;
}
