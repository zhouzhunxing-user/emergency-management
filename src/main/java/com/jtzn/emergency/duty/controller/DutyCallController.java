package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallManualRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallRegisterRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyCallVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyVoiceStatsVO;
import com.jtzn.emergency.duty.service.DutyCallService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 通信受理接口
 */
@RestController
@RequestMapping("/emgDutyCall")
public class DutyCallController {

    @Resource
    private DutyCallService dutyCallService;

    /**
     * 查询当前单位来电
     *
     * @param channel    渠道
     * @param date       日期
     * @param callStatus 状态
     * @return 来电列表
     */
    @GetMapping("/list")
    @PreAuthorize("hasAuthority('emg:duty:comm:list')")
    public ApiResult<PageResult<DutyCallVO>> list(
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String callStatus,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String contactNumber,
            @RequestParam(defaultValue = "false") boolean missingNumber,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        DutyCallQueryRequest param = new DutyCallQueryRequest();
        param.setChannel(channel);
        param.setDate(date);
        param.setEndDate(endDate);
        param.setCallStatus(callStatus);
        param.setKeyword(keyword);
        param.setContactNumber(contactNumber);
        param.setMissingNumber(missingNumber);
        return ApiResult.ok(dutyCallService.list(param, page, size));
    }

    /** 查询按日、月或年汇总的语音来电，可按号码展开或精确筛选。 */
    @GetMapping("/voice-stats")
    @PreAuthorize("hasAuthority('emg:duty:comm:list')")
    public ApiResult<PageResult<DutyVoiceStatsVO>> voiceStats(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "DAY") String granularity,
            @RequestParam(defaultValue = "false") boolean byNumber,
            @RequestParam(required = false) String contactNumber,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResult.ok(dutyCallService.voiceStats(date, endDate, granularity, byNumber, contactNumber, page, size));
    }

    @PostMapping("/manual")
    @PreAuthorize("hasAuthority('emg:duty:comm:register')")
    public ApiResult<DutyRecordVO> recordManually(@RequestBody @Valid DutyCallManualRequest request) {
        return ApiResult.ok(dutyCallService.recordManually(request));
    }

    /**
     * 登记来电并同步生成信息记录
     *
     * @param callId  来电ID
     * @param request 登记参数
     * @return 台账记录
     */
    @PostMapping("/{callId}/register")
    @PreAuthorize("hasAuthority('emg:duty:comm:register')")
    public ApiResult<DutyRecordVO> register(@PathVariable Long callId,
                                            @RequestBody @Valid DutyCallRegisterRequest request) {
        return ApiResult.ok(dutyCallService.register(callId, request));
    }

    /** 忽略无效或骚扰来电。 */
    @PostMapping("/{callId}/ignore")
    @PreAuthorize("hasAuthority('emg:duty:comm:register')")
    public ApiResult<Void> ignore(@PathVariable Long callId,
                                  @RequestBody(required = false) @Valid IgnoreRequest request) {
        dutyCallService.ignore(callId, request == null ? null : request.remark());
        return ApiResult.ok();
    }

    public record IgnoreRequest(@Size(max = 200, message = "忽略说明不能超过200字") String remark) {
    }
}
