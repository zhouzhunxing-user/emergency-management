package com.jtzn.emergency.evaluation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 应急评估设置：每个机构一行。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_setting")
public class EvalSetting extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long settingId;
    private Long orgId;
    /** YEAR/HALF_YEAR/QUARTER */
    private String cycleType;
    /** 处置效果评估要求的事件级别，逗号分隔 */
    private String effectRequiredLevels;
    /** 灾害损失评估要求的事件级别，逗号分隔 */
    private String lossRequiredLevels;
    private Integer evalDeadlineDays;
    /** 各级别到场时限目标 JSON */
    private String arriveTargetMinutes;
    private Integer staffStandardCount;
    private BigDecimal laborPrice;
    private BigDecimal vehiclePrice;
    private BigDecimal equipmentPrice;
    private BigDecimal planLowScoreLine;
}
