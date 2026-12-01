package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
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
    private String channel;
    private String shareMode;
    private String scope;
    private String format;
    private LocalDateTime shareTime;
    private String recordStatus;
    private String operator;
    private LocalDateTime ackTime;
}
