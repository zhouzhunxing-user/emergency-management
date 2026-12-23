package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 应急预案模板备份快照。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_template_backup")
public class PlanTemplateBackup extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long backupId;
    private Long orgId;
    private Long templateId;
    private String templateCode;
    private String templateName;
    private String version;
    private String backupType;
    @JsonIgnore
    private String snapshotJson;
    private Long fileSize;
    private String operatorName;
    private String backupStatus;

    @TableField(exist = false)
    private String orgName;
}
