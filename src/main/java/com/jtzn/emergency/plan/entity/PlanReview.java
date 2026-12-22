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
    /** 预案ID：上级指导意见必填，专家评价为空 */
    private Long planId;
    /** 类型：EXPERT 专家评价 / GUIDANCE 上级指导意见 */
    private String reviewType;
    private Long eventId;
    private Long disposalId;
    /** 关联应急专家库ID：从专家库选择时写入，手工录入专家姓名时为空 */
    private Long expertId;
    private String expertName;
    private String expertField;
    /** 指导人所在上级机构ID */
    private Long superiorOrgId;
    /** 指导人所在上级机构名称快照 */
    private String superiorOrgName;
    /** 指导人姓名快照 */
    private String reviewerName;
    private BigDecimal score;
    private String opinion;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate reviewDate;
}
