package com.jtzn.emergency.evaluation.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 灾害损失评估的损失明细，金额单位为万元。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_loss_item")
public class EvalLossItem extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long lossItemId;
    private Long taskId;
    private Long eventId;
    private Long orgId;
    /** CASUALTY/ROAD_PROPERTY/VEHICLE/TOLL/ENVIRONMENT/SOCIAL */
    private String category;
    private String itemName;
    /** LIGHT/GENERAL/LARGER/MAJOR */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String degree;
    private BigDecimal quantity;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String unit;
    private BigDecimal amount;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long standardId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String basis;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String note;
}
