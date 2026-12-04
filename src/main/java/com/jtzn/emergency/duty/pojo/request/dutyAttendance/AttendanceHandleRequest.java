package com.jtzn.emergency.duty.pojo.request.dutyAttendance;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 考勤异常处理与补签参数。
 */
@Data
public class AttendanceHandleRequest {

    /** 处理说明或补签说明 */
    @Size(max = 500, message = "处理说明不能超过500个字符")
    private String remark;

    /** 排班未打卡行键（仅补签未同步班次时使用） */
    @Size(max = 100, message = "排班班次标识不合法")
    private String plannedKey;

    /** 考勤日期（仅补签未同步班次时使用） */
    private LocalDate attendanceDate;
}
