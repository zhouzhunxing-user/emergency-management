package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 排班变更流水。
 */
@Data
@NoArgsConstructor
@TableName("emg_duty_schedule_log")
public class DutyScheduleLog {

    /** 流水ID */
    @TableId(type = IdType.AUTO)
    private Long logId;

    /** 排班ID */
    private Long scheduleId;

    /** 所属机构ID */
    private Long orgId;

    /** 排班月份 */
    private String scheduleMonth;

    /** 动作：GENERATE/PUBLISH/WITHDRAW/ADJUST */
    private String action;

    /** 操作后版本号 */
    private Integer version;

    /** 临时调班日期 */
    private LocalDate dutyDate;

    /** 班次ID */
    private Long shiftId;

    /** 班次名称 */
    private String shiftName;

    /** 变更前班组ID */
    private Long beforeGroupId;

    /** 变更前班组名称 */
    private String beforeGroupName;

    /** 变更后班组ID */
    private Long afterGroupId;

    /** 变更后班组名称 */
    private String afterGroupName;

    /** 同日互换的对侧班次ID */
    private Long swappedShiftId;

    /** 同日互换的对侧班次名称 */
    private String swappedShiftName;

    /** 调班或操作说明 */
    private String reason;

    /** 操作人ID */
    private Long operatorId;

    /** 操作人姓名 */
    private String operatorName;

    /** 发生时间 */
    private LocalDateTime occurredAt;
}
