package com.jtzn.emergency.duty.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.entity.DutyComplaintLog;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.mapper.DutyCallMapper;
import com.jtzn.emergency.duty.mapper.DutyComplaintLogMapper;
import com.jtzn.emergency.duty.mapper.DutyComplaintMapper;
import com.jtzn.emergency.duty.mapper.DutyTransferTaskMapper;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordSourceCommand;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.duty.support.DutyShiftResolver;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 通信受理统一入账：直接登记投诉、外部客服工单推送、语音网关事件都经本类落库，
 * 保证「来电 + 信息记录 + 投诉工单」在同一事务内创建且幂等。
 */
@Service
@RequiredArgsConstructor
public class DutyCommIntakeService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    /** 来源渠道：外部客服推送 */
    public static final String SOURCE_CUSTOMER_PUSH = "CUSTOMER_PUSH";
    /** 来源渠道：语音来电 */
    public static final String SOURCE_VOICE_CALL = "VOICE_CALL";
    /** 来源渠道：手工登记 */
    public static final String SOURCE_MANUAL = "MANUAL";
    /** 来源渠道：手工导入 */
    public static final String SOURCE_IMPORT = "IMPORT";

    /** 外部语音事件允许的通话方向 */
    private static final java.util.Set<String> VOICE_DIRECTIONS =
            java.util.Set.of("INBOUND", "OUTBOUND", "CONFERENCE", "GROUP_CALL");
    /** 外部语音事件允许的通话状态 */
    private static final java.util.Set<String> VOICE_STATES = java.util.Set.of("RINGING", "ACTIVE", "ENDED");

    private final DutyCallMapper callMapper;
    private final DutyRecordService recordService;
    private final DutyComplaintMapper complaintMapper;
    private final DutyComplaintLogMapper complaintLogMapper;
    private final SysUserMapper userMapper;
    private final DutyShiftResolver shiftResolver;

    @Autowired(required = false)
    private DutyTransferTaskMapper transferTaskMapper;

    /**
     * 直接登记投诉工单：同一事务创建来电、信息记录与投诉工单。
     *
     * @param orgId         机构
     * @param actorId       操作人
     * @param callerName    投诉人
     * @param contactNumber 联系电话
     * @param title         投诉事项
     * @param content       详情说明
     * @param sourceOrderNo 外部工单号
     * @param assigneeId    直接分派对象
     * @param focusFlag     是否重点关注
     * @param callId        关联来电ID（从通信受理一键转投诉时复用原通话）
     * @return 投诉工单
     */
    @Transactional(rollbackFor = Exception.class)
    public DutyComplaint registerDirectComplaint(Long orgId, Long actorId, String callerName,
                                                 String contactNumber, String title, String content,
                                                 String sourceOrderNo, Long assigneeId, Boolean focusFlag,
                                                 Long callId) {
        String orderNo = blankToNull(sourceOrderNo);
        if (orderNo != null && complaintMapper.selectCount(new LambdaQueryWrapper<DutyComplaint>()
                .eq(DutyComplaint::getOrgId, orgId)
                .eq(DutyComplaint::getSourceOrderNo, orderNo)) > 0) {
            throw new ServiceException("该外部工单号已登记，请在投诉工单中查询");
        }
        String summary = StringUtils.hasText(content) ? content.strip()
                : StringUtils.hasText(title) ? title.strip() : "投诉工单";
        DutyCall call;
        if (callId != null) {
            // 一键转投诉：复用通信受理里的原通话，绝不重复生成一通新来电
            call = callMapper.selectOne(new LambdaQueryWrapper<DutyCall>()
                    .eq(DutyCall::getOrgId, orgId)
                    .eq(DutyCall::getCallId, callId)
                    .last("FOR UPDATE"));
            if (call == null) {
                throw new ServiceException("关联来电不存在或不在当前机构");
            }
            if ("IGNORED".equals(call.getCallStatus())) {
                throw new ServiceException("已忽略的来电不能转投诉工单");
            }
            if (complaintMapper.selectCount(new LambdaQueryWrapper<DutyComplaint>()
                    .eq(DutyComplaint::getOrgId, orgId)
                    .eq(DutyComplaint::getCallId, callId)
                    .ne(DutyComplaint::getStatus, "CANCELLED")) > 0) {
                throw new ServiceException("该来电已转投诉工单，请在投诉工单中查询");
            }
            if (transferTaskMapper != null && transferTaskMapper.selectCount(new LambdaQueryWrapper<DutyTransferTask>()
                    .eq(DutyTransferTask::getOrgId, orgId)
                    .eq(DutyTransferTask::getCallId, callId)
                    .ne(DutyTransferTask::getStatus, "CANCELLED")) > 0) {
                throw new ServiceException("该来电已转接咨诉，不能重复分流");
            }
            if (call.getRecordId() != null) {
                throw new ServiceException("该来电已登记值守记录，不能重复分流");
            }
            call.setCallSummary(abbreviate(summary, 500));
            call.setEventCategory("COMPLAINT");
            call.setCallStatus("REGISTERED");
            call.setReceiverId(actorId);
            SysUser receiver = actorId == null ? null : userMapper.selectById(actorId);
            call.setReceiverName(receiver == null ? null : receiver.getNickName());
            callMapper.updateById(call);
        } else {
            call = createCall(orgId, "CUSTOMER", LocalDateTime.now(BUSINESS_ZONE),
                    blankToNull(callerName), blankToNull(contactNumber), orderNo, "MANUAL", "REGISTERED", null);
            // 用户填的详情说明必须落到来电摘要与分类上，否则投诉详情抽屉只显示 summary = null
            call.setCallSummary(abbreviate(summary, 500));
            call.setEventCategory("COMPLAINT");
            call.setReceiverId(actorId);
            SysUser receiver = actorId == null ? null : userMapper.selectById(actorId);
            call.setReceiverName(receiver == null ? null : receiver.getNickName());
            callMapper.updateById(call);
        }
        DutyRecordVO record;
        if (call.getRecordId() != null) {
            record = new DutyRecordVO();
            record.setRecordId(call.getRecordId());
        } else {
            record = createRecord(call, orgId, actorId, title, content,
                    "CUSTOMER",
                    orderNo == null ? blankToNull(call.getContactNumber()) : orderNo,
                    callId != null && "VOICE".equals(call.getChannel()) ? "语音来电转投诉工单" : "投诉工单手工登记",
                    assigneeId, focusFlag);
            call.setRecordId(record.getRecordId());
            callMapper.updateById(call);
        }
        DutyComplaint ticket = createTicket(orgId, call, record.getRecordId(), orderNo,
                callId == null ? SOURCE_MANUAL
                        : ("VOICE".equals(call.getChannel()) ? SOURCE_VOICE_CALL : SOURCE_CUSTOMER_PUSH),
                title, blankToNull(content), actorId);
        if (record != null && record.getRecordId() != null) {
            recordService.bindExternalSourceRef(record.getRecordId(), "CUSTOMER",
                    ticket.getComplaintNo(), ticket.getComplaintId());
        }
        if (assigneeId != null) {
            var candidate = complaintMapper.selectCandidates(orgId, assigneeId).stream().findFirst()
                    .orElseThrow(() -> new ServiceException("请选择本级具有办理权限的启用人员"));
            ticket.setAssigneeId(candidate.userId());
            ticket.setAssigneeName(candidate.nickName());
            ticket.setStatus("ASSIGNED");
            complaintMapper.updateById(ticket);
            appendLog(ticket, "ASSIGN", actorId, "登记时直接分派给 " + candidate.nickName());
        }
        return ticket;
    }

    /**
     * 客服工单接入（推送/导入/模拟）：按 (org, 工单号) 幂等。
     *
     * @param orgId         机构
     * @param workOrderNo   外部工单号
     * @param callTime      来电时间
     * @param callerName    投诉人
     * @param contactNumber 联系电话
     * @param title         投诉事项
     * @param content       详情说明
     * @param intakeMode    EXTERNAL/IMPORT/SIMULATED
     * @param sourceChannel CUSTOMER_PUSH/IMPORT
     * @param actorId       操作人，系统接入时为空
     * @return 已落库的来电
     */
    @Transactional(rollbackFor = Exception.class)
    public DutyCall ingestComplaint(Long orgId, String workOrderNo, LocalDateTime callTime,
                                    String callerName, String contactNumber, String title, String content,
                                    String intakeMode, String sourceChannel, Long actorId) {
        DutyCall existing = callMapper.selectOne(new LambdaQueryWrapper<DutyCall>()
                .eq(DutyCall::getOrgId, orgId)
                .eq(DutyCall::getChannel, "CUSTOMER")
                .eq(DutyCall::getWorkOrderNo, workOrderNo)
                .last("LIMIT 1"));
        if (existing != null) {
            // 幂等：同一工单重复推送直接返回原通话，不重复落库
            return existing;
        }
        String summary = StringUtils.hasText(content) ? content.strip() : title.strip();
        DutyCall call = createCall(orgId, "CUSTOMER", callTime == null ? LocalDateTime.now(BUSINESS_ZONE) : callTime,
                blankToNull(callerName), blankToNull(contactNumber), workOrderNo, intakeMode, "REGISTERED", null);
        call.setCallSummary(abbreviate(summary, 500));
        callMapper.updateById(call);
        DutyRecordVO record = createRecord(call, orgId, actorId, title, summary, "CUSTOMER", workOrderNo,
                "IMPORT".equals(intakeMode) ? "客服工单手工导入" : "外部客服系统推送工单", null, false);
        call.setRecordId(record.getRecordId());
        callMapper.updateById(call);
        DutyComplaint ticket = createTicket(orgId, call, record.getRecordId(), workOrderNo, sourceChannel, title, summary, actorId);
        if (record != null && record.getRecordId() != null) {
            recordService.bindExternalSourceRef(record.getRecordId(), "CUSTOMER",
                    ticket.getComplaintNo(), ticket.getComplaintId());
        }
        return call;
    }

    /**
     * 语音网关事件接入：按 source_record_id 幂等。
     *
     * @param orgId 机构
     * @param event 语音事件
     * @return 已落库的来电
     */
    @Transactional(rollbackFor = Exception.class)
    public DutyCall ingestVoiceEvent(Long orgId, FusionVoiceEvent event) {
        String sourceRecordId = blankToNull(event.sourceRecordId());
        if (sourceRecordId == null) {
            throw new ServiceException("外部语音事件缺少网关侧记录ID");
        }
        DutyCall existing = findVoiceEvent(orgId, sourceRecordId);
        if (existing != null) {
            return existing;
        }
        // 外部报文不可信：方向与状态先标准化再白名单校验，非法值直接拒绝，绝不落库脏枚举
        String direction = normalizeEnum(event.direction(), "INBOUND", "方向", VOICE_DIRECTIONS);
        String voiceState = normalizeEnum(event.voiceState(), "ENDED", "通话状态", VOICE_STATES);
        DutyCall call;
        try {
            call = createCall(orgId, "VOICE",
                    event.callTime() == null ? LocalDateTime.now(BUSINESS_ZONE) : event.callTime(),
                    blankToNull(event.callerName()), blankToNull(event.contactNumber()), null,
                    "EXTERNAL", "WAITING", sourceRecordId);
        } catch (DuplicateKeyException ex) {
            // 同一网关事件并发推送时唯一键冲突，回查返回既有记录，保证幂等不报错
            DutyCall concurrent = findVoiceEvent(orgId, sourceRecordId);
            if (concurrent == null) {
                throw new ServiceException("外部语音事件重复推送，请稍后重试");
            }
            return concurrent;
        }
        call.setCallDirection(direction);
        call.setVoiceState(voiceState);
        call.setDurationSeconds(event.durationSeconds() == null ? 0 : Math.max(0, event.durationSeconds()));
        call.setRecordingRef(blankToNull(event.recordingRef()));
        call.setCallSummary(abbreviate(blankToNull(event.summary()) == null ? "外部语音网关推送来电" : event.summary(), 500));
        callMapper.updateById(call);
        return call;
    }

    private DutyCall findVoiceEvent(Long orgId, String sourceRecordId) {
        return callMapper.selectOne(new LambdaQueryWrapper<DutyCall>()
                .eq(DutyCall::getOrgId, orgId)
                .eq(DutyCall::getChannel, "VOICE")
                .eq(DutyCall::getSourceRecordId, sourceRecordId)
                .last("LIMIT 1"));
    }

    private String normalizeEnum(String value, String fallback, String label, java.util.Set<String> whitelist) {
        if (!StringUtils.hasText(value)) {
            return fallback;
        }
        String normalized = value.strip().toUpperCase(Locale.ROOT);
        if (!whitelist.contains(normalized)) {
            throw new ServiceException("外部语音事件" + label + "不合法：" + value);
        }
        return normalized;
    }

    /**
     * 语音网关推送事件。
     *
     * @param sourceRecordId 网关侧稳定ID
     * @param callerName     来电人
     * @param contactNumber  号码
     * @param callTime       通话时间
     * @param direction      INBOUND/OUTBOUND
     * @param voiceState     RINGING/ACTIVE/ENDED
     * @param durationSeconds 时长
     * @param recordingRef   录音
     * @param summary        摘要
     */
    public record FusionVoiceEvent(String sourceRecordId, String callerName, String contactNumber,
                                   LocalDateTime callTime, String direction, String voiceState,
                                   Integer durationSeconds, String recordingRef, String summary) {
    }

    /**
     * 补充班次软归属快照：按业务发生时间匹配机构启用班次。
     */
    private void fillShift(DutyCall call, LocalDateTime callTime) {
        DutyShiftResolver.ResolvedShift shift = shiftResolver.resolve(call.getOrgId(), callTime, null);
        call.setShiftId(shift.shiftId());
        call.setShiftDate(shift.shiftDate());
        call.setShiftName(shift.shiftName());
    }

    private DutyCall createCall(Long orgId, String channel, LocalDateTime callTime, String callerName,
                                String contactNumber, String workOrderNo, String intakeMode,
                                String callStatus, String sourceRecordId) {
        DutyCall call = new DutyCall();
        call.setOrgId(orgId);
        call.setChannel(channel);
        call.setCallTime(callTime);
        fillShift(call, callTime);
        call.setCallerName(callerName);
        call.setContactNumber(contactNumber);
        call.setWorkOrderNo(workOrderNo);
        call.setIntakeMode(intakeMode);
        call.setCallStatus(callStatus);
        call.setCallDirection("INBOUND");
        call.setVoiceState("ENDED");
        call.setDurationSeconds(0);
        call.setSourceRecordId(sourceRecordId);
        callMapper.insert(call);
        return call;
    }

    private DutyRecordVO createRecord(DutyCall call, Long orgId, Long actorId, String title, String content,
                                      String source, String sourceNo, String sourceSummary,
                                      Long assigneeId, Boolean focusFlag) {
        DutyRecordSourceCommand command = new DutyRecordSourceCommand();
        command.setRecordType("PHONE");
        command.setRecordTitle(StringUtils.hasText(title) ? abbreviate(title.strip(), 100) : "通信受理登记");
        command.setRecordContent(StringUtils.hasText(content) ? content.strip() : command.getRecordTitle());
        command.setSource(source);
        command.setSourceNo(sourceNo);
        command.setSourceSummary(sourceSummary);
        command.setSourceRefId(call.getCallId());
        command.setHappenTime(call.getCallTime());
        // emg_duty_record.contact_name 为 varchar(50)，外部传入的来电人姓名必须按列宽安全截断
        command.setContactName(abbreviate(call.getCallerName(), 50));
        command.setContactPhone(call.getContactNumber());
        command.setAssigneeId(assigneeId);
        command.setFocusFlag(focusFlag);
        Map<String, String> extra = new LinkedHashMap<>();
        extra.put("callerName", nullToEmpty(call.getCallerName()));
        extra.put("callerPhone", nullToEmpty(call.getContactNumber()));
        extra.put("callSummary", nullToEmpty(command.getRecordContent()));
        extra.put("来电分类", "投诉");
        command.setExtraFields(extra);
        // 外部推送无登录态，必须走系统接入专用入口，机构严格按入参落库
        return recordService.createFromInboundSource(orgId, actorId, command);
    }

    private DutyComplaint createTicket(Long orgId, DutyCall call, Long recordId, String sourceOrderNo,
                                       String sourceChannel, String title, String content, Long actorId) {
        DutyComplaint ticket = new DutyComplaint();
        ticket.setOrgId(orgId);
        ticket.setCallId(call.getCallId());
        ticket.setRecordId(recordId);
        ticket.setComplaintNo("TS-" + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 16).toUpperCase(Locale.ROOT));
        ticket.setSourceOrderNo(sourceOrderNo);
        ticket.setSourceChannel(sourceChannel);
        ticket.setComplaintTime(call.getCallTime());
        String summary = StringUtils.hasText(title) ? title.strip() : nullToEmpty(content);
        ticket.setTitle(abbreviate(summary.replaceAll("\\s+", " "), 120));
        ticket.setStatus("ACCEPTED");
        ticket.setCallbackStatus("NONE");
        ticket.setVersion(0);
        try {
            complaintMapper.insert(ticket);
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ServiceException("该客服工单已受理，请在投诉工单中按原工单号查询");
        }
        appendLog(ticket, "ACCEPT", actorId,
                SOURCE_CUSTOMER_PUSH.equals(sourceChannel) || SOURCE_IMPORT.equals(sourceChannel)
                        ? "客服工单接入，同步信息台账" : "通信受理登记，同步信息台账");
        return ticket;
    }

    private void appendLog(DutyComplaint ticket, String action, Long actorId, String remark) {
        DutyComplaintLog entry = new DutyComplaintLog();
        entry.setOrgId(ticket.getOrgId());
        entry.setComplaintId(ticket.getComplaintId());
        entry.setAction(action);
        SysUser actor = actorId == null ? null : userMapper.selectById(actorId);
        entry.setActorName(actor == null ? "系统接入" : actor.getNickName());
        entry.setAssigneeName(ticket.getAssigneeName());
        entry.setRemark(remark);
        complaintLogMapper.insert(entry);
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        if (value.length() <= maxLength) {
            return value;
        }
        // 省略号也算一个字符，保证落库长度严格不超过列宽（MySQL 8.0 严格模式超长直接报错）
        return maxLength <= 1 ? value.substring(0, maxLength) : value.substring(0, maxLength - 1) + "…";
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
