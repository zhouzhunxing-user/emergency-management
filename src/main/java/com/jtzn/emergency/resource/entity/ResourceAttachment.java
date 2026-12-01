package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 应急资源附件：物资图片、出入库审批单、盘点报告、调拨附件。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_attachment")
public class ResourceAttachment extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long attachmentId;
    private Long orgId;
    private String bizType;
    private Long bizId;
    private String fileName;
    private String storedName;
    private Long fileSize;
    private String contentType;
    private Long uploadedBy;
}
