package com.jtzn.emergency.event.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.jtzn.emergency.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 事件处置结果登记：到场、恢复、结束时间，伤亡与损失，预判与实际对比。
 */
@TableName("emg_event_outcome")
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class EventOutcome extends BaseEntity {

    /** 主键ID */
    @TableId(type = IdType.AUTO)
    private Long outcomeId;

    /** 事件ID */
    private Long eventId;

    /** 所属机构ID */
    private Long orgId;

    /** 上报时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime reportedAt;

    /** 救援力量到场时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime arrivedAt;

    /** 恢复通行时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime recoveredAt;

    /** 处置结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime closedAt;

    /** 到场时限目标（分钟） */
    private Integer targetArriveMinutes;

    /** 死亡人数 */
    private Integer deathCount;

    /** 受伤人数 */
    private Integer injuryCount;

    /** 涉及车辆数 */
    private Integer vehicleCount;

    /** 直接经济损失（万元） */
    private BigDecimal directLoss;

    /** 间接经济损失（万元） */
    private BigDecimal indirectLoss;

    /** 通行费损失（万元） */
    private BigDecimal tollLoss;

    /** 受影响车道 */
    private String affectedLanes;

    /** 拥堵长度（公里） */
    private BigDecimal congestionKm;

    /** 处置时初判原因 */
    private String causeJudged;

    /** 调查报告认定原因 */
    private String causeInvestigated;

    /** 预测的事态发展趋势 */
    private String trendForecast;

    /** 实际的事态发展趋势 */
    private String trendActual;

    /** 预测的次生灾害 */
    private String secondaryForecast;

    /** 实际发生的次生灾害 */
    private String secondaryActual;

    /** 事前是否提前监测预警 1是 0否 */
    private Integer monitoredBefore;

    /** 事中现场数据支撑 FULL/PART/NONE */
    private String monitoredDuring;

    /** 公众满意度 0至100 */
    private Integer satisfaction;

    /** 处置过程摘要 */
    private String disposalSummary;

    /** 数据来源 MANUAL/EXTERNAL/HISTORY_IMPORT */
    private String dataSource;

    /** 是否已确认 0否 1是 */
    private Integer confirmed;

    /** 确认人 */
    private Long confirmedBy;

    /** 确认时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime confirmedAt;

    /** 闭环后修改预判字段的说明，仅入参使用 */
    @TableField(exist = false)
    private String remark;
}
