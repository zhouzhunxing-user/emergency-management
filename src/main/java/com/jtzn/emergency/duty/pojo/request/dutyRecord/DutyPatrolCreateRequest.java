package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 新建巡查任务参数
 */
@Data
public class DutyPatrolCreateRequest {

    /** 巡查点位：选择标准点位时可不填，临时地点必填 */
    @Size(max = 200)
    private String pointName;

    /** 标准巡查点位ID；现场巡查选择标准点位时传入 */
    private Long pointId;

    /** 巡查内容 */
    @Size(max = 300)
    private String patrolItem;

    /** 计划时间 */
    @NotNull(message = "请选择计划时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime planTime;

    /** 视频任务可选择本级摄像机；空值为普通巡查。 */
    private Long cameraId;

    /** 责任人ID（可选，留空时由当班值班员认领执行） */
    private Long ownerId;

    /** 优先级 LOW/NORMAL/HIGH/URGENT，默认 NORMAL */
    @Size(max = 16)
    private String priority;
}
