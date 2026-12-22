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
 * 应急资源共享规则
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_share_rule")
public class ResourceShareRule extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long ruleId;
    private Long orgId;
    private String ruleName;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String target;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String categories;
    private String shareMode;
    private Integer enabled;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String note;
}
