package com.jtzn.emergency.duty.pojo.request.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 值班记录关联事件的入参：关联已有事件，或直接登记为新事件。
 */
@Data
public class DutyRecordLinkEventRequest {

    /** 已有事件ID；为空表示登记为新事件 */
    private Long eventId;

    /** 新事件标题 */
    private String title;

    /** 新事件类别 */
    private String category;

    /** 新事件级别 */
    private String level;

    /** 影响程度 */
    private String impactDegree;

    /** 路线 */
    private String road;

    /** 方向 */
    private String direction;

    /** 区域 */
    private String region;

    /** 关联标准区域ID */
    private Long regionId;

    /** 事发经度 */
    private java.math.BigDecimal longitude;

    /** 事发纬度 */
    private java.math.BigDecimal latitude;

    /** 发生时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime occurredAt;

    /** 位置 */
    private String location;

    /** 描述 */
    private String description;
}
