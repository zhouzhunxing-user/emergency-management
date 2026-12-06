package com.jtzn.emergency.duty.service;

import com.jtzn.emergency.duty.entity.DutyAttendanceSyncLog;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendanceHandleRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendancePushRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceAssessmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendancePushResultVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceSourceStatusVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.DutyAttendanceSummaryVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.DutyAttendanceVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 考勤接入与查询服务。
 */
public interface DutyAttendanceService {

    AttendancePushResultVO ingest(AttendancePushRequest request);

    /**
     * 按指定来源接收考勤数据。
     *
     * @param request    推送参数
     * @param dataSource 来源 EXTERNAL/IMPORT
     * @return 处理结果
     */
    AttendancePushResultVO ingest(AttendancePushRequest request, String dataSource);

    /**
     * 按指定来源接收考勤数据，并限定可写入的机构。
     *
     * @param request      推送参数
     * @param dataSource   来源 EXTERNAL/IMPORT
     * @param allowedOrgId 限定机构ID，为 null 表示不限制（全局中台推送）
     * @return 处理结果
     */
    AttendancePushResultVO ingest(AttendancePushRequest request, String dataSource, Long allowedOrgId);

    /**
     * 考勤数据来源与最近同步状态。
     *
     * @return 来源状态
     */
    AttendanceSourceStatusVO sourceStatus();

    boolean canGenerateDemo();

    int generateDemo(LocalDate date);

    DutyAttendanceSummaryVO daily(LocalDate date);

    List<DutyAttendanceVO> list(String month, Long userId, String status);

    List<DutyAttendanceVO> exceptions(String month, boolean includeHandled);

    void handle(Long attendanceId, AttendanceHandleRequest request);

    /**
     * 月度出勤考核汇总。
     *
     * @param month 月份 yyyy-MM
     * @return 按人员汇总
     */
    List<AttendanceAssessmentVO> assessment(String month);

    /**
     * 补签：对异常考勤做本地补签标记，不改写外部原始记录。
     *
     * @param attendanceId 考勤ID
     * @param remark       补签说明
     */
    void makeup(Long attendanceId, String remark);

    /**
     * 对已结束但无打卡记录的排班班次直接补签建行。
     *
     * @param plannedKey     排班班次行键
     * @param attendanceDate 考勤日期
     * @param remark         补签说明
     */
    void makeupPlanned(String plannedKey, LocalDate attendanceDate, String remark);

    List<DutyAttendanceSyncLog> syncLogs();
}
