package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.duty.entity.DutyAttendanceSyncLog;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendanceHandleRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAttendance.AttendancePushRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceAssessmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendancePushResultVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.AttendanceSourceStatusVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.DutyAttendanceSummaryVO;
import com.jtzn.emergency.duty.pojo.response.dutyAttendance.DutyAttendanceVO;
import com.jtzn.emergency.duty.service.DutyAttendanceService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.List;

/**
 * 考勤管理接口，以及供外部考勤系统推送数据的标准接口。
 */
@RestController
public class DutyAttendanceController {

    @Resource
    private DutyAttendanceService attendanceService;

    @Value("${emergency.attendance.push-token:}")
    private String pushToken;

    @GetMapping("/emgDutyAttendance/daily")
    @PreAuthorize("hasAuthority('emg:duty:attendance:list')")
    public ApiResult<DutyAttendanceSummaryVO> daily(@RequestParam String date) {
        return ApiResult.ok(attendanceService.daily(LocalDate.parse(date)));
    }

    /**
     * 考勤数据来源与最近同步状态。
     *
     * @return 来源状态
     */
    @GetMapping("/emgDutyAttendance/source-status")
    @PreAuthorize("hasAuthority('emg:duty:attendance:list')")
    public ApiResult<AttendanceSourceStatusVO> sourceStatus() {
        return ApiResult.ok(attendanceService.sourceStatus());
    }

    /** 仅在启用演示的环境生成本级已发布排班的测试数据。 */
    @PostMapping("/emgDutyAttendance/demo/generate")
    @PreAuthorize("hasAuthority('emg:duty:attendance:handle')")
    public ApiResult<Integer> generateDemo(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResult.ok(attendanceService.generateDemo(date));
    }

    @GetMapping("/emgDutyAttendance/list")
    @PreAuthorize("hasAuthority('emg:duty:attendance:list')")
    public ApiResult<List<DutyAttendanceVO>> list(@RequestParam String month,
                                                  @RequestParam(required = false) Long userId,
                                                  @RequestParam(required = false) String status) {
        return ApiResult.ok(attendanceService.list(month, userId, status));
    }

    @GetMapping("/emgDutyAttendance/exceptions")
    @PreAuthorize("hasAuthority('emg:duty:attendance:list')")
    public ApiResult<List<DutyAttendanceVO>> exceptions(@RequestParam String month,
                                                        @RequestParam(defaultValue = "false") boolean includeHandled) {
        return ApiResult.ok(attendanceService.exceptions(month, includeHandled));
    }

    @PostMapping("/emgDutyAttendance/{id}/handle")
    @PreAuthorize("hasAuthority('emg:duty:attendance:handle')")
    public ApiResult<Void> handle(@PathVariable Long id,
                                  @RequestBody @Valid AttendanceHandleRequest request) {
        attendanceService.handle(id, request);
        return ApiResult.ok();
    }

    /**
     * 月度出勤考核汇总。
     *
     * @param month 月份 yyyy-MM
     * @return 按人员汇总
     */
    @GetMapping("/emgDutyAttendance/assessment")
    @PreAuthorize("hasAuthority('emg:duty:attendance:assess')")
    public ApiResult<List<AttendanceAssessmentVO>> assessment(@RequestParam String month) {
        return ApiResult.ok(attendanceService.assessment(month));
    }

    /**
     * 补签：标记异常考勤已补签，不改写外部原始记录。
     *
     * @param id      考勤ID
     * @param request 补签说明
     * @return 操作结果
     */
    @PostMapping("/emgDutyAttendance/{id}/makeup")
    @PreAuthorize("hasAuthority('emg:duty:attendance:makeup')")
    public ApiResult<Void> makeup(@PathVariable Long id,
                                  @RequestBody @Valid AttendanceHandleRequest request) {
        attendanceService.makeup(id, request.getRemark());
        return ApiResult.ok();
    }

    /**
     * 补签未同步班次：对已结束且无外部打卡记录的排班直接补签落库。
     *
     * @param request 含 plannedKey、attendanceDate、remark
     * @return 操作结果
     */
    @PostMapping("/emgDutyAttendance/makeup-planned")
    @PreAuthorize("hasAuthority('emg:duty:attendance:makeup')")
    public ApiResult<Void> makeupPlanned(@RequestBody @Valid AttendanceHandleRequest request) {
        attendanceService.makeupPlanned(request.getPlannedKey(), request.getAttendanceDate(), request.getRemark());
        return ApiResult.ok();
    }

    @GetMapping("/emgDutyAttendance/sync-logs")
    @PreAuthorize("hasAuthority('emg:duty:attendance:sync-log')")
    public ApiResult<List<DutyAttendanceSyncLog>> syncLogs() {
        return ApiResult.ok(attendanceService.syncLogs());
    }

    @PostMapping("/open/attendance/push")
    public ApiResult<AttendancePushResultVO> push(
            @RequestHeader(value = "X-Attendance-Token", required = false) String token,
            @RequestBody @Valid AttendancePushRequest request) {
        // 常量时间比对，避免按字节短路比较带来的时序侧信道（与 IntegrationSignFilter 口径一致）
        if (!StringUtils.hasText(pushToken) || !StringUtils.hasText(token)
                || !MessageDigest.isEqual(
                        pushToken.getBytes(StandardCharsets.UTF_8),
                        token.strip().getBytes(StandardCharsets.UTF_8))) {
            throw new AccessDeniedException("考勤推送令牌不正确");
        }
        return ApiResult.ok(attendanceService.ingest(request));
    }
}
