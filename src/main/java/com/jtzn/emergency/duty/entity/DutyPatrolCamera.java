package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 视频巡查点位目录。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("emg_duty_patrol_camera")
public class DutyPatrolCamera extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long cameraId;
    private Long orgId;
    private String cameraCode;
    private String cameraName;
    private String pointName;
    private String videoSource;
    private String playbackPath;
    private String connectionStatus;
}
