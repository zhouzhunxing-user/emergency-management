package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 考勤同步日志。
 */
@Data
@NoArgsConstructor
@TableName("emg_duty_attendance_sync_log")
public class DutyAttendanceSyncLog {

    /** 同步日志ID */
    @TableId(type = IdType.AUTO)
    private Long syncLogId;

    /** 批次号 */
    private String batchNo;

    /** 来源 */
    private String source;

    /** 总条数 */
    private Integer totalCount;

    /** 成功条数 */
    private Integer successCount;

    /** 失败条数 */
    private Integer failedCount;

    /** 处理说明 */
    private String message;

    /** 同步时间 */
    private LocalDateTime syncTime;
}
