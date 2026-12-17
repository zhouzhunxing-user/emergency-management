package com.jtzn.emergency.duty.controller;

import com.jtzn.emergency.common.ApiResult;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallManualRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallRegisterRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceConferenceRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceControlRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceDialRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceGroupCallRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceSimulateInboundRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyCallVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyVoiceDetailVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyVoiceStatsVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.VoiceIntegrationModeVO;
import com.jtzn.emergency.duty.service.DutyCallService;
import com.jtzn.emergency.duty.service.DutyVoiceService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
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

    @Resource
    private DutyVoiceService dutyVoiceService;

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
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate shiftDate,
            @RequestParam(required = false) Long shiftId,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        DutyCallQueryRequest param = new DutyCallQueryRequest();
        param.setChannel(channel);
        param.setDate(date);
        param.setEndDate(endDate);
        param.setCallStatus(callStatus);
        param.setKeyword(keyword);
        param.setContactNumber(contactNumber);
        param.setMissingNumber(missingNumber);
        param.setShiftDate(shiftDate);
        param.setShiftId(shiftId);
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

    /** 融合通信 / 语音识别 / 客服工单接入模式，避免值班员缺配置页权限报 403。 */
    @GetMapping("/integration-mode")
    @PreAuthorize("hasAnyAuthority('emg:duty:comm:list', 'emg:duty:complaint:dispatch', 'emg:duty:complaint:work')")
    public ApiResult<VoiceIntegrationModeVO> integrationMode() {
        return ApiResult.ok(dutyVoiceService.integrationMode());
    }

    /** 当前实时通话（响铃/通话中）。 */
    @GetMapping("/active")
    @PreAuthorize("hasAuthority('emg:duty:comm:list')")
    public ApiResult<java.util.List<DutyCallVO>> active() {
        return ApiResult.ok(dutyVoiceService.active());
    }

    /** 模拟呼入，仅 MOCK 模式可用。 */
    @PostMapping("/voice/simulate-inbound")
    @PreAuthorize("hasAuthority('emg:duty:comm:call')")
    public ApiResult<DutyCallVO> simulateInbound(@RequestBody(required = false) @Valid VoiceSimulateInboundRequest request) {
        return ApiResult.ok(dutyVoiceService.simulateInbound(request));
    }

    /** 单人外呼。 */
    @PostMapping("/voice/dial")
    @PreAuthorize("hasAuthority('emg:duty:comm:call')")
    public ApiResult<DutyCallVO> dial(@RequestBody @Valid VoiceDialRequest request) {
        return ApiResult.ok(dutyVoiceService.dial(request));
    }

    /** 多人电话会议。 */
    @PostMapping("/voice/conference")
    @PreAuthorize("hasAuthority('emg:duty:comm:monitor')")
    public ApiResult<DutyCallVO> conference(@RequestBody @Valid VoiceConferenceRequest request) {
        return ApiResult.ok(dutyVoiceService.conference(request));
    }

    /** 一键电话群呼。 */
    @PostMapping("/voice/group-call")
    @PreAuthorize("hasAuthority('emg:duty:comm:monitor')")
    public ApiResult<DutyCallVO> groupCall(@RequestBody @Valid VoiceGroupCallRequest request) {
        return ApiResult.ok(dutyVoiceService.groupCall(request));
    }

    /** 接听来电。 */
    @PostMapping("/{callId}/voice/answer")
    @PreAuthorize("hasAuthority('emg:duty:comm:call')")
    public ApiResult<DutyCallVO> answer(@PathVariable Long callId) {
        return ApiResult.ok(dutyVoiceService.answer(callId));
    }

    /** 挂断通话。 */
    @PostMapping("/{callId}/voice/hangup")
    @PreAuthorize("hasAuthority('emg:duty:comm:call')")
    public ApiResult<DutyCallVO> hangup(@PathVariable Long callId) {
        return ApiResult.ok(dutyVoiceService.hangup(callId));
    }

    /** 监听 / 强插 / 强拆，仅值班长及以上。 */
    @PostMapping("/{callId}/voice/control")
    @PreAuthorize("hasAuthority('emg:duty:comm:monitor')")
    public ApiResult<DutyCallVO> control(@PathVariable Long callId,
                                         @RequestBody @Valid VoiceControlRequest request) {
        return ApiResult.ok(dutyVoiceService.control(callId, request));
    }

    /** AI 转写与摘要。 */
    @PostMapping("/{callId}/voice/transcribe")
    @PreAuthorize("hasAuthority('emg:duty:comm:call')")
    public ApiResult<DutyVoiceDetailVO> transcribe(@PathVariable Long callId) {
        return ApiResult.ok(dutyVoiceService.transcribe(callId));
    }

    /** 语音详情：参会人、录音、转写与指令时间线。 */
    @GetMapping("/{callId}/voice/detail")
    @PreAuthorize("hasAuthority('emg:duty:comm:list')")
    public ApiResult<DutyVoiceDetailVO> voiceDetail(@PathVariable Long callId) {
        return ApiResult.ok(dutyVoiceService.detail(callId));
    }

    /** 忽略无效或骚扰来电。 */
    @PostMapping("/{callId}/ignore")
    @PreAuthorize("hasAuthority('emg:duty:comm:register')")
    public ApiResult<Void> ignore(@PathVariable Long callId,
                                  @RequestBody(required = false) @Valid IgnoreRequest request) {
        dutyCallService.ignore(callId, request == null ? null : request.remark());
        return ApiResult.ok();
    }

    /** 逻辑删除未关联下游业务的来电记录。 */
    @DeleteMapping("/{callId}")
    @PreAuthorize("hasAuthority('emg:duty:comm:delete')")
    public ApiResult<Void> delete(@PathVariable Long callId) {
        dutyCallService.delete(callId);
        return ApiResult.ok();
    }

    public record IgnoreRequest(@Size(max = 200, message = "忽略说明不能超过200字") String remark) {
    }
}
