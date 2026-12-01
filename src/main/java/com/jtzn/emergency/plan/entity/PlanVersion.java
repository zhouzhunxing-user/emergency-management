package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 预案版本记录：编辑、审核、发布时留痕。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_version")
public class PlanVersion extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long versionId;
    private Long orgId;
    private Long planId;
    private String version;
    private String status;
    private String operator;
    private String changeNote;
    private String contentJson;
}
