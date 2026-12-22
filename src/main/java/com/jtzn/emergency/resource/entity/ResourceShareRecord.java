package com.jtzn.emergency.resource.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 应急资源共享记录
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_share_record")
public class ResourceShareRecord extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long recordId;
    private Long orgId;
    private String target;
    /** 平台内接收机构ID（外部单位为 null） */
    private Long targetOrgId;
    private String channel;
    private String shareMode;
    private String scope;
    /** 共享物资ID列表（逗号分隔） */
    private String materialIds;
    private String format;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime shareTime;
    private String recordStatus;
    private String operator;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime ackTime;

    /** 发起机构名称：展示用非表字段，供接收方识别来源 */
    @TableField(exist = false)
    private String orgName;
}
