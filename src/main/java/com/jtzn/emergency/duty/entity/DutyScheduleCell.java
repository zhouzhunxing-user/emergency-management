package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 排班单元格。
 */
@Data
@NoArgsConstructor
@TableName("emg_duty_schedule_cell")
public class DutyScheduleCell {

    /** 排班单元ID */
    @TableId(type = IdType.AUTO)
    private Long cellId;

    /** 排班ID */
    private Long scheduleId;

    /** 值班日期 */
    private LocalDate dutyDate;

    /** 班次ID */
    private Long shiftId;

    /** 班组ID */
    private Long groupId;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
