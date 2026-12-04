package com.jtzn.emergency.resource.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 应急人员任务
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("emg_resource_rescue_task")
public class RescueTask extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long taskId;
    private Long orgId;
    private Long eventId;
    private String eventType;
    private String title;
    private Long staffId;
    private Long teamId;
    private String post;
    private String taskStatus;
    private String source;
}
