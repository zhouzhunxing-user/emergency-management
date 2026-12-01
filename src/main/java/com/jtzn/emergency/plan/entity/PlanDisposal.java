package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 应急处置方案：按模板与实时资源生成的事件专属方案快照。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_disposal")
public class PlanDisposal extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long disposalId;
    private Long orgId;
    private String disposalNo;
    private Long eventId;
    private Long templateId;
    private Long planId;
    private String planVersion;
    private String status;
    private String createdByName;
    @JsonIgnore
    private String nodesJson;
    @JsonIgnore
    private String tasksJson;
    @JsonIgnore
    private String resourcesJson;
    @JsonIgnore
    private String staffJson;
    @JsonIgnore
    private String adjustmentsJson;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime pushedAt;
    private String pushTarget;
    private Integer pushTasks;
    private Integer pushNodes;
    private String receipt;

    @TableField(exist = false)
    private List<Map<String, Object>> nodes;
    @TableField(exist = false)
    private List<Map<String, Object>> tasks;
    @TableField(exist = false)
    private List<Map<String, Object>> resources;
    @TableField(exist = false)
    private List<Map<String, Object>> staff;
    @TableField(exist = false)
    private List<Map<String, Object>> adjustments;
}
