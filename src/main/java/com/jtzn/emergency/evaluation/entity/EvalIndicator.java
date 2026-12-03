package com.jtzn.emergency.evaluation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * 评估指标：level=1 为维度，level=2 为指标。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_indicator")
public class EvalIndicator extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long indicatorId;
    private Long systemId;
    private Long parentId;
    /** 1 维度，2 指标 */
    private Integer level;
    private String indicatorName;
    private BigDecimal weight;
    /** MANUAL/GRADE/CHECKLIST/FORMULA */
    private String scoreType;
    private String calcCode;
    private String gradeOptions;
    private String standardDesc;
    private Integer evidenceRequired;
    private Integer sortOrder;

    @TableField(exist = false)
    private List<EvalIndicator> children;
}
