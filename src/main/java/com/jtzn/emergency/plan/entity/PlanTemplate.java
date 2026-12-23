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
import com.jtzn.emergency.plan.pojo.PlanVariable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/**
 * 应急预案模板：结构、流程节点、任务规则与联动资源。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_template")
public class PlanTemplate extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long templateId;
    private Long orgId;
    private String templateCode;
    private String templateName;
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
    private String version;
    private String status;
    /** 共享范围：LOCAL本级、DESCENDANTS下级可用、ALL全平台 */
    private String shareScope;
    /** 数据来源 MANUAL/IMPORT/DEMO */
    private String dataSource;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate effectiveDate;
    private Integer usageCount;
    private String ownerName;
    /** 沉淀来源事件ID */
    private Long sourceEventId;
    private String description;
    @JsonIgnore
    private String nodesJson;
    @JsonIgnore
    private String tasksJson;
    @JsonIgnore
    private String resourcesJson;
    @JsonIgnore
    private String staffJson;
    @JsonIgnore
    private String variablesJson;

    @TableField(exist = false)
    private List<PlanNode> nodes;
    @TableField(exist = false)
    private List<PlanTask> tasks;
    @TableField(exist = false)
    private List<PlanResourceRef> resources;
    @TableField(exist = false)
    private List<PlanStaffRule> staff;
    @TableField(exist = false)
    private List<PlanVariable> variables;
    @TableField(exist = false)
    private String orgName;
    @TableField(exist = false)
    private Boolean shared;
    /** 使用授权状态：NONE / PENDING / APPROVED / EXPIRED / REJECTED */
    @TableField(exist = false)
    private String applyStatus;
    /** 使用授权有效期（仅 APPROVED / EXPIRED 时有值） */
    @TableField(exist = false)
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate applyValidUntil;
    /** 关联的使用申请ID */
    @TableField(exist = false)
    private Long applyId;
    /** 当前机构当前用户是否可直接使用该模板编制预案 */
    @TableField(exist = false)
    private Boolean canUse;
}
