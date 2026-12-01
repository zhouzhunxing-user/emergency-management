package com.jtzn.emergency.duty.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 信息记录处理时间线，对应表 emg_duty_record_log
 */
@TableName("emg_duty_record_log")
@Data
@NoArgsConstructor
public class DutyRecordLog {

    /** 日志ID */
    @TableId(type = IdType.AUTO)
    private Long logId;

    /** 事项ID */
    private Long recordId;

    /** 动作 */
    private String action;

    /** 操作人ID */
    private Long operatorId;

    /** 操作人姓名快照 */
    private String operatorName;

    /** 说明 */
    private String remark;

    /** 操作时间 */
    private LocalDateTime createTime;
}
