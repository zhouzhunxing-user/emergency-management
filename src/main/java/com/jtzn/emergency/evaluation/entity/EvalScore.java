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
 * 评估评分记录：一个任务的一项指标一行。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_score")
public class EvalScore extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long scoreId;
    private Long taskId;
    private Long indicatorId;
    private String autoValueText;
    private BigDecimal autoScore;
    private BigDecimal score;
    private Integer manualFlag;
    private String overrideReason;
    private Integer notApplicable;
    private String naReason;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String gradeLabel;
    private String targetText;
    private String actualText;
    private String diffText;
    private String evidenceAttachmentIds;
    private String remark;

    @TableField(exist = false)
    private EvalIndicator indicator;
    /** 佐证材料数量（detail 返回时计算，不入库） */
    @TableField(exist = false)
    private Integer evidenceCount;
}
