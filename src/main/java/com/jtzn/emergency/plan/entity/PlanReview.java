package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 专家对事件处置过程、预案适用性与资源调度的评价。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_review")
public class PlanReview extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long reviewId;
    private Long orgId;
    private Long eventId;
    private Long disposalId;
    private String expertName;
    private String expertField;
    private BigDecimal score;
    private String opinion;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate reviewDate;
}
