package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;

/**
 * 排班单元格响应。
 */
@Data
public class DutyScheduleCellVO {

    /** 值班日期 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate dutyDate;

    /** 班次ID */
    private Long shiftId;

    /** 班组ID */
    private Long groupId;

    /** 班组名称 */
    private String groupName;

    /** 组长姓名 */
    private String leaderName;
}
