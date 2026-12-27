package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.jtzn.emergency.common.entity.BaseEntity;
import com.jtzn.emergency.plan.pojo.PlanNode;
import com.jtzn.emergency.plan.pojo.PlanResourceRef;
import com.jtzn.emergency.plan.pojo.PlanStaffRule;
import com.jtzn.emergency.plan.pojo.PlanTask;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 应急预案主表，保存适用条件、处置流程与联动规则。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_doc")
public class PlanDoc extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long planId;
    private Long orgId;
    private String planCode;
    private String planName;
    private String category;
    private String eventType;
    private String levels;
    private String impacts;
    private String impactScope;
    private String roads;
    private String direction;
    private String region;
    private String envFactors;
    private String keywords;
    private Long templateId;
    private Long revisionOf;
    private String basisDocIds;
    private String version;
    private String status;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate effectiveDate;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate expireDate;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate reviewDueDate;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate lastReviewDate;
    private String ownerName;
    private Long ownerId;
    private String description;
    @JsonIgnore
    private String nodesJson;
    @JsonIgnore
    private String tasksJson;
    @JsonIgnore
    private String resourcesJson;
    @JsonIgnore
    private String staffJson;
    private String source;
    /** 数据来源 MANUAL/IMPORT/DEMO */
    private String dataSource;
    private String publishBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime publishTime;
    private String approver;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime approveTime;
    private String approveRemark;
    private String abolishReason;

    @TableField(exist = false)
    private List<PlanNode> nodes;
    @TableField(exist = false)
    private List<PlanTask> tasks;
    @TableField(exist = false)
    private List<PlanResourceRef> resources;
    @TableField(exist = false)
    private List<PlanStaffRule> staff;
    @TableField(exist = false)
    private String orgName;
    @TableField(exist = false)
    private List<PlanBasisDoc> basisDocs;
    @TableField(exist = false)
    private List<PlanVersion> versions;
    /** 上级对下级预案下发的指导意见（只读展示，不改任何主数据） */
    @TableField(exist = false)
    private List<PlanReview> guidances;
    /** 基于模板生成预案时用户填写/覆盖的专有变量值 */
    @TableField(exist = false)
    private java.util.Map<String, String> variableValues;
}
