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
 * 灾害损失核定参考标准，全县共用。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_loss_standard")
public class EvalLossStandard extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long standardId;
    private String category;
    private String itemName;
    private String unit;
    private BigDecimal unitAmount;
    private String basisDesc;
    /** 1启用 0停用 */
    private Integer status;
}
