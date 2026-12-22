package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 视频巡查点位目录；演示连接状态不表示实设备在线。 */
public record DutyPatrolCameraVO(Long cameraId, Long orgId, String cameraCode, String cameraName,
                                  String pointName, String videoSource, String playbackPath, String connectionStatus,
                                  @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8") LocalDateTime createTime,
                                  @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8") LocalDateTime updateTime,
                                  Long warehouseId, BigDecimal longitude, BigDecimal latitude) {
}
