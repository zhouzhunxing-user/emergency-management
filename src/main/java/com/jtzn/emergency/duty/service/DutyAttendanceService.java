package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.entity.DutyAttendanceSyncLog;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendanceHandleRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendancePushRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendancePushResultVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.DutyAttendanceSummaryVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.DutyAttendanceVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 考勤接入与查询服务。
 */
public interface DutyAttendanceService {

    AttendancePushResultVO ingest(AttendancePushRequest request);

    boolean canGenerateDemo();

    int generateDemo(LocalDate date);

    DutyAttendanceSummaryVO daily(LocalDate date);

    List<DutyAttendanceVO> list(String month, Long userId, String status);

    List<DutyAttendanceVO> exceptions(String month, boolean includeHandled);

    void handle(Long attendanceId, AttendanceHandleRequest request);

    List<DutyAttendanceSyncLog> syncLogs();
}
