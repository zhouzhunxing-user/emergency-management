package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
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
    private String target;
    private String categories;
    private String shareMode;
    private Integer enabled;
    private String note;
}
