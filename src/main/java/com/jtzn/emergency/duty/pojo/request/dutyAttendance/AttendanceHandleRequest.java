package com.jtzn.emergency.duty.pojo.request.dutyAttendance;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 考勤异常处理参数。
 */
@Data
public class AttendanceHandleRequest {

    /** 处理说明 */
    @Size(max = 500, message = "处理说明不能超过500个字符")
    private String remark;
}
