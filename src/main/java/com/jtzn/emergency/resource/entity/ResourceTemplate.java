package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 业务模板统一配置，支持通知、导入、预案、报告模板。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_template")
public class ResourceTemplate extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long templateId;
    private Long orgId;
    private String templateType;
    private String templateCode;
    private String templateName;
    private String titleTemplate;
    private String contentTemplate;
    private String headers;
    private String description;
    private Integer enabled;
}
