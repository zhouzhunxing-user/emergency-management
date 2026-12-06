package com.jtzn.emergency.duty.pojo.response.dutySchedule;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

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

    /** 当班人数 */
    private Integer memberCount;

    /** 当班人员姓名 */
    private List<String> memberNames;

    /** 当班请假人数 */
    private Integer leaveCount;

    /** 请假时段说明，不含事由 */
    private List<String> leaveNotes;
}
