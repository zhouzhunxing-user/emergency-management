package com.jtzn.emergency.evaluation.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 评估策略：预评估指标与关联预案，用于策略效果差异分析。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_eval_strategy")
public class EvalStrategy extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long strategyId;
    private Long orgId;
    private String name;
    private String scenarioCategory;
    private String description;
    private Long linkedPlanId;
    private String preMetrics;
    /** DRAFT/ACTIVE/DISABLED */
    private String status;
    /** 启用生效时间（V146 新增列，用于限定差异分析统计口径） */
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime activatedAt;

    @TableField(exist = false)
    private List<Map<String, Object>> preMetricList;
    @TableField(exist = false)
    private String linkedPlanName;
}
