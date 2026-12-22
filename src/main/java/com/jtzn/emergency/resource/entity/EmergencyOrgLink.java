package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 应急机构协同关系
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_emergency_org_link")
public class EmergencyOrgLink extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long linkId;
    private Long orgId;
    private Long fromOrgId;
    private Long toOrgId;
    private String linkName;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String triggerCondition;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String actionDesc;
    private Integer enabled;
}
