package com.jtzn.emergency.event.pojo.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 下钻的事件明细行，历史导入的事件带标记。
 */
@Data
public class EventStatRowVO {

    private Long eventId;
    private String eventNo;
    private Long orgId;
    private String orgName;
    private String title;
    private String category;
    private String level;
    private String region;
    private String road;
    private String status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime occurredAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime reportedAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime arrivedAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime recoveredAt;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime closedAt;
    /** 直接损失（万元） */
    private BigDecimal directLoss;
    /** 是否历史导入 0否 1是 */
    private Integer isHistory;
    /** 处置结果登记状态 */
    private String outcomeStatus;
    /** 经度 */
    private BigDecimal longitude;
    /** 纬度 */
    private BigDecimal latitude;
}
