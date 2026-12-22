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

    /** 巡查点位：由所选视频点位自动带出，无需前端传入 */
    @Size(max = 200)
    private String pointName;

    /** 巡查内容 */
    @Size(max = 300)
    private String patrolItem;

    /** 计划时间 */
    @NotNull(message = "请选择计划时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime planTime;

    /** 本级视频点位（摄像点位）：必选，巡查点位名称由该点位自动带出。 */
    @NotNull(message = "请选择视频点位")
    private Long cameraId;

    /** 责任人ID（可选，留空时由当班值班员认领执行） */
    private Long ownerId;

    /** 优先级 LOW/NORMAL/HIGH/URGENT，默认 NORMAL */
    @Size(max = 16)
    private String priority;
}
