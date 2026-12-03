package com.jtzn.emergency.evaluation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 应急评估指标体系：一种评估类型可以有多个版本。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_indicator_system")
public class EvalIndicatorSystem extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long systemId;
    /** SYSTEM/CAPABILITY/PLAN/EFFECT */
    private String evalType;
    /** 0 表示全局 */
    private Long orgId;
    private String systemName;
    private Integer versionNo;
    private String cycleType;
    /** 等级线 JSON */
    private String gradeConfig;
    /** DRAFT/PUBLISHED/DISABLED */
    private String status;
    private String description;

    @TableField(exist = false)
    private List<EvalIndicator> dimensions;
}
