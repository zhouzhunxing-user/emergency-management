package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.entity.DutyVoiceAction;
import com.jtzn.emergency.duty.mapper.DutyCallMapper;
import com.jtzn.emergency.duty.mapper.DutyVoiceActionMapper;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceConferenceRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceControlRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceDialRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceGroupCallRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceParticipant;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceSimulateInboundRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyCallVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyVoiceDetailVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.VoiceIntegrationModeVO;
import com.jtzn.emergency.duty.service.DutyVoiceService;
import com.jtzn.emergency.duty.support.DutyShiftResolver;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.pojo.IntegrationCapabilityVO;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.AsrSummaryPort;
import com.jtzn.emergency.integration.port.FusionCommPort;
import com.jtzn.emergency.integration.service.IntegrationStatusService;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 融合语音调度台实现：所有动作真实落库、真实鉴权、真实出站审计；
 * MOCK 模式下的结果由模拟端口返回并明确标注，不伪装成真实网关通话。
 */
@Service
@RequiredArgsConstructor
public class DutyVoiceServiceImpl implements DutyVoiceService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter SCENARIO_TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final String CALL_PERMISSION = "emg:duty:comm:call";
    private static final String MONITOR_PERMISSION = "emg:duty:comm:monitor";
    private static final Set<String> CONTROL_ACTIONS = Set.of("MONITOR", "BARGE_IN", "FORCE_DISCONNECT");

    /** 高速公路值守真实场景，未传事由时轮换生成 */
    private static final List<String[]> SCENARIOS = List.of(
            new String[]{"K142+300 追尾求助", "两车追尾占用行车道，有人员受轻伤，请求救援"},
            new String[]{"收费站拥堵投诉", "出口车流排队约 800 米，司乘投诉放行缓慢"},
            new String[]{"边坡落石报警", "K88 边坡有落石散落，需封闭应急车道清理"},
            new String[]{"服务区设施咨询", "咨询服务区充电桩可用数量与开放时间"},
            new String[]{"隧道路段停电", "隧道照明异常，需核实供配电与通行安全"});

    private final BizScope bizScope;
    private final DutyCallMapper callMapper;
    private final DutyVoiceActionMapper actionMapper;
    private final SysUserMapper userMapper;
    private final OrgScopeService orgScopeService;
    private final IntegrationProperties properties;
    private final IntegrationStatusService statusService;
    private final FusionCommPort fusionCommPort;
    private final AsrSummaryPort asrSummaryPort;
    private final ObjectMapper objectMapper;
    private final DutyShiftResolver shiftResolver;

    @Override
    public VoiceIntegrationModeVO integrationMode() {
        List<IntegrationCapabilityVO> rows = statusService.status();
        return new VoiceIntegrationModeVO(
                properties.modeOf(ExternalCapability.FUSION_COMM), statusOf(rows, ExternalCapability.FUSION_COMM),
                properties.modeOf(ExternalCapability.ASR_SUMMARY),
                properties.modeOf(ExternalCapability.COMPLAINT_WORKORDER),
                statusOf(rows, ExternalCapability.COMPLAINT_WORKORDER));
    }

    @Override
    public List<DutyCallVO> active() {
        List<DutyCall> calls = callMapper.selectList(new LambdaQueryWrapper<DutyCall>()
                .in(DutyCall::getOrgId, readableOrgIds())
                .eq(DutyCall::getChannel, "VOICE")
                .in(DutyCall::getVoiceState, List.of("RINGING", "ACTIVE"))
                .orderByDesc(DutyCall::getCallTime)
                .orderByDesc(DutyCall::getCallId)
                .last("LIMIT 50"));
        return calls.stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyCallVO simulateInbound(VoiceSimulateInboundRequest request) {
        requireLocalWrite();
        requirePermission(CALL_PERMISSION);
        if (properties.isLive(ExternalCapability.FUSION_COMM)) {
            throw new ServiceException("融合通信已配置为真实接入，模拟来电已关闭");
        }
        String[] scenario = SCENARIOS.get(ThreadLocalRandom.current().nextInt(SCENARIOS.size()));
        String callerName = StringUtils.hasText(request == null ? null : request.callerName())
                ? request.callerName().strip() : "模拟来电人";
        String number = StringUtils.hasText(request == null ? null : request.contactNumber())
                ? request.contactNumber().strip() : simulatedNumber();
        // 调用方显式填了事由就按原意落库，不再强行拼随机场景前缀，避免「K142+300 追尾求助：窗口业务咨询」这种自相矛盾的摘要
        String customReason = blankToNull(request == null ? null : request.reason());
        String summary = customReason != null ? customReason : scenario[0] + "：" + scenario[1];
        DutyCall call = new DutyCall();
        call.setOrgId(currentOrg());
        call.setChannel("VOICE");
        call.setCallTime(LocalDateTime.now(BUSINESS_ZONE));
        fillShift(call, call.getCallTime());
        call.setCallerName(callerName);
        call.setContactNumber(number);
        call.setCallSummary(abbreviate(summary, 500));
        call.setIntakeMode("SIMULATED");
        call.setCallStatus("WAITING");
        call.setCallDirection("INBOUND");
        call.setVoiceState("RINGING");
        call.setDurationSeconds(0);
        call.setSourceRecordId(simulatedSourceRecordId("INBOUND"));
        callMapper.insert(call);
        return toVO(call);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyCallVO dial(VoiceDialRequest request) {
        requireLocalWrite();
        requirePermission(CALL_PERMISSION);
        String initialState = properties.isLive(ExternalCapability.FUSION_COMM) ? "RINGING" : "ACTIVE";
        DutyCall call = createDispatcherCall("OUTBOUND", initialState, request.targetName(),
                request.contactNumber(), request.note());
        PortResult result = fusionCommPort.dial(call.getCallId(), request.contactNumber(), request.targetName());
        logAction(call, "DIAL", request.contactNumber() + "/" + request.targetName(),
                blankToNull(request.note()), ExternalCapability.FUSION_COMM, result);
        return toVO(call);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyCallVO conference(VoiceConferenceRequest request) {
        requireLocalWrite();
        requirePermission(MONITOR_PERMISSION);
        List<VoiceParticipant> participants = requireParticipants(request.participants());
        DutyCall call = createDispatcherCall("CONFERENCE", "ACTIVE", request.topic(), null, request.topic());
        call.setParticipantsJson(writeParticipants(participants));
        callMapper.updateById(call);
        PortResult result = fusionCommPort.createConference(call.getCallId(), phones(participants));
        logAction(call, "CONFERENCE", summarize(participants), request.topic(),
                ExternalCapability.FUSION_COMM, result);
        return toVO(call);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyCallVO groupCall(VoiceGroupCallRequest request) {
        requireLocalWrite();
        requirePermission(MONITOR_PERMISSION);
        List<VoiceParticipant> participants = requireParticipants(request.participants());
        DutyCall call = createDispatcherCall("GROUP_CALL", "ACTIVE", request.topic(), null, request.topic());
        call.setParticipantsJson(writeParticipants(participants));
        callMapper.updateById(call);
        String announcement = StringUtils.hasText(request.announcement())
                ? request.announcement().strip() : request.topic();
        PortResult result = fusionCommPort.groupCall(call.getCallId(), phones(participants), announcement);
        logAction(call, "GROUP_CALL", summarize(participants), announcement,
                ExternalCapability.FUSION_COMM, result);
        return toVO(call);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyCallVO answer(Long callId) {
        requireLocalWrite();
        requirePermission(CALL_PERMISSION);
        DutyCall call = requireLocalVoiceCall(callId);
        if (!"RINGING".equals(call.getVoiceState())) {
            throw new ServiceException("只有响铃中的来电可以接听");
        }
        SysUser receiver = userMapper.selectById(currentUser());
        call.setVoiceState("ACTIVE");
        call.setAnsweredAt(LocalDateTime.now(BUSINESS_ZONE));
        call.setReceiverId(currentUser());
        call.setReceiverName(receiver == null ? null : receiver.getNickName());
        callMapper.updateById(call);
        PortResult result = fusionCommPort.answer(callId);
        logAction(call, "ANSWER", call.getContactNumber(), null, ExternalCapability.FUSION_COMM, result);
        return toVO(call);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyCallVO hangup(Long callId) {
        requireLocalWrite();
        requirePermission(CALL_PERMISSION);
        DutyCall call = requireLocalVoiceCall(callId);
        // voiceState 可能为空（历史数据/外部推送缺字段），用字面量比较避免 Set.of(...).contains(null) 直接 NPE
        if (!"RINGING".equals(call.getVoiceState()) && !"ACTIVE".equals(call.getVoiceState())) {
            throw new ServiceException("当前通话已结束");
        }
        finishCall(call);
        callMapper.updateById(call);
        PortResult result = fusionCommPort.hangup(callId);
        logAction(call, "HANGUP", call.getContactNumber(), null, ExternalCapability.FUSION_COMM, result);
        return toVO(call);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyCallVO control(Long callId, VoiceControlRequest request) {
        requireLocalWrite();
        requirePermission(MONITOR_PERMISSION);
        String action = request.action() == null ? "" : request.action().strip().toUpperCase(Locale.ROOT);
        if (!CONTROL_ACTIONS.contains(action)) {
            throw new ServiceException("不支持的调度动作");
        }
        DutyCall call = requireLocalVoiceCall(callId);
        if (!"ACTIVE".equals(call.getVoiceState())) {
            throw new ServiceException("只有通话中的电话可以监听、强插或强拆");
        }
        SysUser operator = userMapper.selectById(currentUser());
        String operatorName = operator == null ? "值班长" : operator.getNickName();
        String remark = blankToNull(request.remark());
        if ("FORCE_DISCONNECT".equals(action) && remark == null) {
            throw new ServiceException("请填写强拆原因");
        }
        PortResult result;
        switch (action) {
            case "MONITOR" -> {
                result = fusionCommPort.monitor(callId, operatorName);
                appendParticipant(call, operatorName, "值班长监听");
                logAction(call, "MONITOR", operatorName, remark, ExternalCapability.FUSION_COMM, result);
            }
            case "BARGE_IN" -> {
                result = fusionCommPort.bargeIn(callId, operatorName);
                appendParticipant(call, operatorName, "值班长强插");
                logAction(call, "BARGE_IN", operatorName, remark, ExternalCapability.FUSION_COMM, result);
            }
            default -> {
                result = fusionCommPort.forceDisconnect(callId, operatorName, remark);
                finishCall(call);
                callMapper.updateById(call);
                logAction(call, "FORCE_DISCONNECT", operatorName, remark, ExternalCapability.FUSION_COMM, result);
            }
        }
        return toVO(call);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyVoiceDetailVO transcribe(Long callId) {
        requireLocalWrite();
        requirePermission(CALL_PERMISSION);
        // 转写只针对语音通话：客服渠道记录没有录音，误触发会写入模拟录音与假转写
        DutyCall call = requireLocalVoiceCall(callId);
        boolean hasRecording = StringUtils.hasText(call.getRecordingRef());
        if ("RINGING".equals(call.getVoiceState()) || (call.getAnsweredAt() == null && !hasRecording)) {
            throw new ServiceException("未接通的通话不能转写");
        }
        String audioRef = hasRecording ? call.getRecordingRef() : resolveRecordingRef(callId);
        AsrSummaryPort.AsrResult asr = asrSummaryPort.transcribeAndSummarize(callId, audioRef,
                call.getCallerName(), call.getContactNumber(), call.getCallSummary());
        call.setRecordingRef(audioRef);
        call.setTranscriptText(asr.transcript());
        call.setAiSummary(abbreviate(asr.summary(), 500));
        callMapper.updateById(call);
        logAction(call, "ASR_TRANSCRIBE", audioRef, null, ExternalCapability.ASR_SUMMARY, asr.portResult());
        return detail(callId);
    }

    @Override
    public DutyVoiceDetailVO detail(Long callId) {
        // 详情只读：上级在含下级监管视图下要能点开下级通话的录音与转写
        DutyCall call = requireReadableCall(callId);
        DutyVoiceDetailVO vo = new DutyVoiceDetailVO();
        vo.setCall(toVO(call));
        vo.setParticipants(readParticipants(call));
        vo.setRecordingMode(recordingMode(call));
        vo.setRecordingUrl(call.getRecordingRef());
        vo.setTranscriptText(call.getTranscriptText());
        vo.setAiSummary(call.getAiSummary());
        vo.setActions(actionMapper.selectList(new LambdaQueryWrapper<DutyVoiceAction>()
                .eq(DutyVoiceAction::getOrgId, call.getOrgId())
                .eq(DutyVoiceAction::getCallId, callId)
                .orderByAsc(DutyVoiceAction::getActionId)));
        return vo;
    }

    // ------------------------------------------------------------------ 内部方法

    /**
     * 补充班次软归属快照：按通话时间匹配当前机构启用班次。
     */
    private void fillShift(DutyCall call, LocalDateTime callTime) {
        DutyShiftResolver.ResolvedShift shift = shiftResolver.resolve(call.getOrgId(), callTime, null);
        call.setShiftId(shift.shiftId());
        call.setShiftDate(shift.shiftDate());
        call.setShiftName(shift.shiftName());
    }

    private DutyCall createDispatcherCall(String direction, String voiceState, String summary,
                                          String contactNumber, String note) {        Long operatorId = currentUser();
        SysUser operator = userMapper.selectById(operatorId);
        DutyCall call = new DutyCall();
        call.setOrgId(currentOrg());
        call.setChannel("VOICE");
        call.setCallTime(LocalDateTime.now(BUSINESS_ZONE));
        fillShift(call, call.getCallTime());
        call.setCallDirection(direction);
        call.setVoiceState(voiceState);
        call.setCallStatus("REGISTERED");
        // 对接模式如实落库：真实网关才算 EXTERNAL，模拟演练一律 SIMULATED，绝不伪装成已接入
        call.setIntakeMode(properties.isLive(ExternalCapability.FUSION_COMM) ? "EXTERNAL" : "SIMULATED");
        call.setContactNumber(blankToNull(contactNumber));
        // emg_duty_call.caller_name 为 varchar(100)，会议/群呼主题最长 200 字，必须按列宽截断
        call.setCallerName(abbreviate(blankToNull(summary), 100));
        call.setCallSummary(abbreviate(StringUtils.hasText(note) ? note : summary, 500));
        call.setReceiverId(operatorId);
        call.setReceiverName(operator == null ? null : operator.getNickName());
        boolean activeNow = "ACTIVE".equals(voiceState);
        call.setAnsweredAt(activeNow ? LocalDateTime.now(BUSINESS_ZONE) : null);
        call.setDurationSeconds(0);
        call.setSourceRecordId(simulatedSourceRecordId(direction));
        callMapper.insert(call);
        if (activeNow) {
            // 录音地址由端口统一生成，避免各处硬编码 sim:// 造成死代码与模式不一致
            call.setRecordingRef(resolveRecordingRef(call.getCallId()));
            callMapper.updateById(call);
        }
        return call;
    }

    private void finishCall(DutyCall call) {
        // 先判断是否曾接听，再改状态，避免自己把 “ACTIVE” 覆盖后永远算 0 秒
        boolean answered = call.getAnsweredAt() != null;
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        call.setVoiceState("ENDED");
        call.setEndedAt(now);
        call.setDurationSeconds(answered
                ? (int) Math.max(1, java.time.Duration.between(call.getAnsweredAt(), now).getSeconds())
                : 0);
        if (answered) {
            if (!StringUtils.hasText(call.getRecordingRef())) {
                call.setRecordingRef(resolveRecordingRef(call.getCallId()));
            }
        } else {
            call.setRecordingRef(null);
        }
    }

    /** 模拟来源记录ID：毫秒级时间戳 + UUID 短后缀，避免同一毫秒内并发建单撞唯一键 uk_duty_call_source */
    private String simulatedSourceRecordId(String direction) {
        return "SIM-" + direction + "-" + System.currentTimeMillis() + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
    }

    /**
     * 录音地址：优先取融合通信端口返回值，真实网关不可用时留空由后续事件回填；
     * 模拟模式明确返回 sim:// 演练音轨地址，绝不伪装成真实录音。
     */
    private String resolveRecordingRef(Long callId) {
        try {
            PortResult result = fusionCommPort.recordingUrl(callId);
            if (result != null && !result.isFailed() && StringUtils.hasText(result.message())) {
                return result.message();
            }
        } catch (RuntimeException ignored) {
            // 真实网关未就绪不影响外呼主流程
        }
        return properties.isLive(ExternalCapability.FUSION_COMM) ? null : "sim://recording/" + callId;
    }

    private List<VoiceParticipant> requireParticipants(List<VoiceParticipant> participants) {
        if (participants == null || participants.size() < 2) {
            throw new ServiceException("多人会议与群呼至少需要 2 名参会人");
        }
        return participants;
    }

    private List<String> phones(List<VoiceParticipant> participants) {
        return participants.stream().map(VoiceParticipant::phone).collect(Collectors.toList());
    }

    private String summarize(List<VoiceParticipant> participants) {
        return participants.stream().map(VoiceParticipant::name).collect(Collectors.joining("、"));
    }

    private String writeParticipants(List<VoiceParticipant> participants) {
        try {
            return objectMapper.writeValueAsString(participants);
        } catch (Exception ex) {
            throw new ServiceException("参会人信息序列化失败");
        }
    }

    private List<VoiceParticipant> readParticipants(DutyCall call) {
        if (!StringUtils.hasText(call.getParticipantsJson())) {
            return List.of();
        }
        try {
            return objectMapper.readValue(call.getParticipantsJson(), new TypeReference<List<VoiceParticipant>>() {
            });
        } catch (Exception ex) {
            return List.of();
        }
    }

    /** 监听/强插把值班长记入介入记录，原通话不挂断 */
    private void appendParticipant(DutyCall call, String operatorName, String role) {
        List<VoiceParticipant> participants = new ArrayList<>(readParticipants(call));
        boolean exists = participants.stream()
                .anyMatch(item -> role.equals(item.dept()) && operatorName.equals(item.name()));
        if (!exists) {
            participants.add(new VoiceParticipant(operatorName, "内线", role));
            call.setParticipantsJson(writeParticipants(participants));
            callMapper.updateById(call);
        }
    }

    private String recordingMode(DutyCall call) {
        if (!StringUtils.hasText(call.getRecordingRef())) {
            return "NONE";
        }
        return properties.isLive(ExternalCapability.FUSION_COMM) ? "LIVE" : "SIMULATED";
    }

    private void logAction(DutyCall call, String actionType, String targetInfo, String remark,
                           ExternalCapability capability, PortResult result) {
        DutyVoiceAction action = new DutyVoiceAction();
        action.setOrgId(call.getOrgId());
        action.setCallId(call.getCallId());
        action.setActionType(actionType);
        action.setOperatorId(currentUser());
        SysUser operator = userMapper.selectById(currentUser());
        action.setOperatorName(operator == null ? "未知用户" : operator.getNickName());
        action.setTargetInfo(abbreviate(targetInfo, 500));
        action.setDispatchMode(properties.isLive(capability) ? "LIVE" : "SIMULATED");
        action.setResultStatus(result != null && result.isFailed() ? "FAILED" : "SUCCESS");
        action.setRemark(abbreviate(remark != null ? remark : result == null ? null : result.message(), 500));
        actionMapper.insert(action);
    }

    private DutyCallVO toVO(DutyCall call) {
        DutyCallVO vo = new DutyCallVO();
        vo.setCallId(call.getCallId());
        vo.setOrgId(call.getOrgId());
        vo.setIntakeMode(call.getIntakeMode());
        vo.setEventCategory(call.getEventCategory());
        vo.setChannel(call.getChannel());
        vo.setShiftId(call.getShiftId());
        vo.setShiftDate(call.getShiftDate());
        vo.setShiftName(call.getShiftName());
        vo.setCallTime(call.getCallTime());
        vo.setContactNumber(call.getContactNumber());
        vo.setCallerName(call.getCallerName());
        vo.setReceiverId(call.getReceiverId());
        vo.setReceiverName(call.getReceiverName());
        vo.setCallSummary(call.getCallSummary());
        vo.setDurationSeconds(call.getDurationSeconds());
        vo.setWorkOrderNo(call.getWorkOrderNo());
        vo.setCallStatus(call.getCallStatus());
        vo.setRecordId(call.getRecordId());
        vo.setCallDirection(call.getCallDirection());
        vo.setVoiceState(call.getVoiceState());
        vo.setRecordingRef(call.getRecordingRef());
        vo.setAiSummary(call.getAiSummary());
        vo.setParticipantCount(readParticipants(call).size());
        vo.setAnsweredAt(call.getAnsweredAt());
        vo.setEndedAt(call.getEndedAt());
        vo.setCreateTime(call.getCreateTime());
        vo.setUpdateTime(call.getUpdateTime());
        return vo;
    }

    /** 只读场景：含下级监管视图可按 readableOrgIds 读取下级通话详情 */
    private DutyCall requireReadableCall(Long callId) {
        DutyCall call = callMapper.selectOne(new LambdaQueryWrapper<DutyCall>()
                .in(DutyCall::getOrgId, readableOrgIds())
                .eq(DutyCall::getCallId, callId));
        if (call == null) {
            throw new ServiceException("通话不存在或不在当前查看范围");
        }
        return call;
    }

    /** 写场景：只允许本级语音通话，客服渠道记录不得接听、挂断、强插或转写 */
    private DutyCall requireLocalVoiceCall(Long callId) {
        DutyCall call = callMapper.selectOne(new LambdaQueryWrapper<DutyCall>()
                .eq(DutyCall::getOrgId, currentOrg())
                .eq(DutyCall::getChannel, "VOICE")
                .eq(DutyCall::getCallId, callId));
        if (call == null) {
            throw new ServiceException("本级语音通话不存在或已结束");
        }
        return call;
    }

    private Set<Long> readableOrgIds() {
        Long org = currentOrg();
        if (!SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            return Set.of(org);
        }
        Set<Long> ids = orgScopeService.getOrgAndDescendantIds(org);
        return ids.isEmpty() ? Set.of(org) : ids;
    }

    private String statusOf(List<IntegrationCapabilityVO> rows, ExternalCapability capability) {
        return rows.stream().filter(row -> capability.name().equals(row.getCapability()))
                .map(IntegrationCapabilityVO::getStatus).findFirst().orElse("NOT_CONNECTED");
    }

    private void requireLocalWrite() {
        // 统一委托 BizScope
        bizScope.assertLocalWrite();
    }

    private void requirePermission(String permission) {
        if (!SecurityUtils.hasAuthority(permission)) {
            throw new AccessDeniedException("当前账号没有语音调度权限：" + permission);
        }
    }

    private Long currentOrg() {
        // 统一委托 BizScope
        return bizScope.currentOrgId();
    }

    private Long currentUser() {
        // 统一委托 BizScope
        return bizScope.userId();
    }

    private String simulatedNumber() {
        return "13" + String.format("%09d", ThreadLocalRandom.current().nextInt(1_000_000_000));
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        if (value.length() <= maxLength) {
            return value;
        }
        // 省略号占一位，保证结果长度严格 <= maxLength，避免 MySQL 8.0 严格模式超列宽报错
        return maxLength <= 1 ? value.substring(0, maxLength) : value.substring(0, maxLength - 1) + "…";
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }
}
