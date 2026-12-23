package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 应急预案模板使用申请：敏感字段加密存储+脱敏展示，接入本机构统一审批流。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_template_apply")
public class PlanTemplateApply extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long applyId;
    private Long orgId;
    private String applyNo;
    private Long templateId;
    private String templateCode;
    private String templateName;
    private Long applicantId;
    private String applicantName;
    @JsonIgnore
    private String applicantUnitCipher;
    private String applicantUnitMask;
    @JsonIgnore
    private String usageSceneCipher;
    private String usageSceneMask;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate validUntil;
    private String status;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String approver;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime approveTime;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String approveRemark;

    @TableField(exist = false)
    private String orgName;
    @TableField(exist = false)
    private String dynamicStatus;
    @TableField(exist = false)
    private Boolean expired;
    @TableField(exist = false)
    private String applicantUnitPlain;
    @TableField(exist = false)
    private String usageScenePlain;
}
