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
 * 灾害损失评估的处置成本明细。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_cost_item")
public class EvalCostItem extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long costItemId;
    private Long taskId;
    private Long eventId;
    private Long orgId;
    /** MATERIAL/EQUIPMENT/LABOR/VEHICLE/OTHER */
    private String category;
    private String itemName;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String spec;
    private BigDecimal quantity;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String unit;
    private BigDecimal unitPrice;
    private BigDecimal amount;
    /** AUTO/MANUAL */
    private String sourceType;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String sourceRef;
    private Integer editedFlag;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String note;
}
