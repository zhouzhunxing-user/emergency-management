package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 月度排班班次快照。
 */
@Data
@NoArgsConstructor
@TableName("emg_duty_schedule_shift")
public class DutyScheduleShift {

    /** 排班ID */
    private Long scheduleId;

    /** 班次ID */
    private Long shiftId;

    /** 当月班次顺序 */
    private Integer sortOrder;
}
