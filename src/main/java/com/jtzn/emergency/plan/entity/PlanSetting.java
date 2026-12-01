package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 应急预案配置：复审周期、提醒天数。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_setting")
public class PlanSetting extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long settingId;
    private Long orgId;
    private Integer reviewCycleMonths;
    private Integer reviewWarnDays;
    private Integer drillWarnDays;
    private String remark;
}
