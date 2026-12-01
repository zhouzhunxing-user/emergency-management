package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 信息记录时间线响应
 */
@Data
public class DutyRecordLogVO {

    /** 日志ID */
    private Long logId;

    /** 动作 */
    private String action;

    /** 操作人姓名 */
    private String operatorName;

    /** 说明 */
    private String remark;

    /** 操作时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;
}
