package com.jtzn.emergency.plan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 预案附件：参考文件、事件过程视频/轨迹/指令。
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_plan_attachment")
public class PlanAttachment extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long attachmentId;
    private Long orgId;
    private String bizType;
    private Long bizId;
    private String category;
    private String fileName;
    private String storedName;
    private Long fileSize;
    private String contentType;
    private Long uploadedBy;
}
