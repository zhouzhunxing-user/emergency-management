package com.jtzn.emergency.duty.service.impl;

import static com.jtzn.emergency.duty.support.DutyTime.BUSINESS_ZONE;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallManualRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.VoiceParticipant;
import com.jtzn.emergency.system.service.OrgScopeService;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.mapper.DutyCallMapper;
import com.jtzn.emergency.duty.mapper.DutyComplaintMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.duty.mapper.DutyTransferTaskMapper;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyCallRegisterRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordSourceCommand;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyCallVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyVoiceStatsVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.duty.service.DutyCallService;
import com.jtzn.emergency.duty.service.DutyCommIntakeService;
import com.jtzn.emergency.duty.service.DutyComplaintService;
import com.jtzn.emergency.duty.service.DutyRecordService;
import com.jtzn.emergency.duty.support.DutyShiftResolver;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.log.OperationLogRecorder;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 通信受理服务实现：受理和登记在这一页完成，登记后同步生成台账记录。
 */
@Service
@RequiredArgsConstructor
public class DutyCallServiceImpl implements DutyCallService {

    /** 调度台外呼 / 多人会议 / 群呼方向：建单即 REGISTERED，但 recordId 为空，可结束通话后补登 */
    private static final Set<String> DISPATCHER_DIRECTIONS = Set.of("OUTBOUND", "CONFERENCE", "GROUP_CALL");

    private final DutyCallMapper callMapper;
    private final DutyRecordMapper recordMapper;
    private final DutyRecordService recordService;
    private final DutyComplaintService complaintService;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final OrgScopeService orgScopeService;
    private final ObjectMapper objectMapper;
    private final DutyShiftResolver shiftResolver;

    @Autowired(required = false)
    private DutyComplaintMapper complaintMapper;

    @Autowired(required = false)
    private DutyTransferTaskMapper transferTaskMapper;

    @Autowired(required = false)
    private OperationLogRecorder operationLogRecorder;

    /** 通信受理统一入账：投诉分类委托同事务生成「信息记录 + 投诉工单」 */
    @Autowired(required = false)
    private DutyCommIntakeService commIntakeService;

    @Override
    public PageResult<DutyCallVO> list(DutyCallQueryRequest param, int page, int size) {
        boolean byShift = param.getShiftDate() != null || param.getShiftId() != null;
        LocalDate date = param.getDate() == null ? LocalDate.now(BUSINESS_ZONE) : param.getDate();
        LocalDate end = param.getEndDate() == null ? date : param.getEndDate();
        if (!byShift) {
            validateCallRange(date, end, 1);
        }
        String number = validateContactNumber(param.getContactNumber());
        if (param.isMissingNumber() && number != null) throw new ServiceException("号码与无号码条件不能同时使用");
        String keyword = blankToNull(param.getKeyword());
        if (keyword != null && keyword.length() > 100) throw new ServiceException("关键词不能超过100字");
        LambdaQueryWrapper<DutyCall> wrapper = new LambdaQueryWrapper<DutyCall>()
                .in(DutyCall::getOrgId, readableOrgIds())
                .eq(param.getShiftDate() != null, DutyCall::getShiftDate, param.getShiftDate())
                .eq(param.getShiftId() != null, DutyCall::getShiftId, param.getShiftId())
                .ge(!byShift, DutyCall::getCallTime, date.atStartOfDay())
                .lt(!byShift, DutyCall::getCallTime, end.plusDays(1).atStartOfDay())
                .eq(StringUtils.hasText(param.getChannel()), DutyCall::getChannel, param.getChannel())
                .eq(StringUtils.hasText(param.getCallStatus()), DutyCall::getCallStatus, param.getCallStatus());
        if (number != null) wrapper.apply("TRIM(contact_number) = {0}", number);
        if (param.isMissingNumber()) wrapper.apply("NULLIF(TRIM(contact_number), '') IS NULL");
        if (keyword != null) {
            wrapper.apply("(INSTR(contact_number, {0}) > 0 OR INSTR(work_order_no, {0}) > 0 OR INSTR(caller_name, {0}) > 0)", keyword);
        }
        wrapper.orderByDesc(DutyCall::getCallTime).orderByDesc(DutyCall::getCallId);
        Page<DutyCall> result = callMapper.selectPage(new Page<>(Math.max(1, page), Math.max(1, Math.min(100, size))), wrapper);
        Map<Long, DutyRecord> records = loadRecords(result.getRecords());
        return new PageResult<>(result.getRecords().stream()
                .map(call -> toVO(call, records.get(call.getRecordId()))).toList(), result.getTotal());
    }

    @Override
    public PageResult<DutyVoiceStatsVO> voiceStats(LocalDate date, LocalDate endDate, String granularity,
                                                  boolean byNumber, String number, int page, int size) {
        if (!Set.of("DAY", "MONTH", "YEAR").contains(granularity)) throw new ServiceException("不支持的统计粒度");
        validateCallRange(date, endDate, byNumber || !"YEAR".equals(granularity) ? 1 : 5);
        return PageResult.of(callMapper.selectVoiceStats(new Page<>(Math.max(1, page), Math.max(1, Math.min(100, size))),
                readableOrgIds(), date.atStartOfDay(), endDate.plusDays(1).atStartOfDay(), granularity,
                byNumber, validateContactNumber(number)));
    }

    private void validateCallRange(LocalDate date, LocalDate end, int years) {
        if (date.getYear() < 1000 || end.getYear() >= 9999 || end.isBefore(date)
                || end.isAfter(date.plusYears(years).minusDays(1))) {
            throw new ServiceException("请选择有效的查询日期范围（最多" + years + "年）");
        }
    }

    private String validateContactNumber(String value) {
        String number = blankToNull(value);
        if (number != null && number.length() > 50) throw new ServiceException("号码不能超过50个字符");
        return number;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyRecordVO register(Long callId, DutyCallRegisterRequest request) {
        Long userId = requireRegistrar();
        DutyCall call = callMapper.selectOne(new LambdaQueryWrapper<DutyCall>()
                .eq(DutyCall::getOrgId, requireCurrentOrgId()).eq(DutyCall::getCallId, callId).last("FOR UPDATE"));
        if (call == null) throw new ServiceException("本级来电不存在或已被删除");
        if ("IGNORED".equals(call.getCallStatus())) {
            throw new ServiceException("已忽略的来电不能登记");
        }
        if ("CUSTOMER".equals(call.getChannel())) {
            throw new ServiceException("客服渠道来电请通过「转投诉工单」办理");
        }
        if (call.getRecordId() != null) {
            throw new ServiceException("该来电已登记，请到信息记录中处理");
        }
        if (complaintMapper != null && complaintMapper.selectCount(new LambdaQueryWrapper<DutyComplaint>()
                .eq(DutyComplaint::getOrgId, call.getOrgId())
                .eq(DutyComplaint::getCallId, callId)
                .ne(DutyComplaint::getStatus, "CANCELLED")) > 0) {
            throw new ServiceException("该来电已转投诉工单，不能重复分流");
        }
        if (transferTaskMapper != null && transferTaskMapper.selectCount(new LambdaQueryWrapper<DutyTransferTask>()
                .eq(DutyTransferTask::getOrgId, call.getOrgId())
                .eq(DutyTransferTask::getCallId, callId)
                .ne(DutyTransferTask::getStatus, "CANCELLED")) > 0) {
            throw new ServiceException("该来电已转接咨诉，不能重复分流");
        }
        // 外呼 / 多人会议 / 群呼由调度台直接落为 REGISTERED 但尚未生成值守记录，允许结束通话后补登
        boolean dispatcherCall = call.getRecordId() == null
                && call.getCallDirection() != null
                && DISPATCHER_DIRECTIONS.contains(call.getCallDirection());
        if (!"WAITING".equals(call.getCallStatus()) && !dispatcherCall) {
            throw new ServiceException("该来电当前状态不可登记");
        }
        return registerCall(call, userId, request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyRecordVO recordManually(DutyCallManualRequest request) {
        Long userId = requireRegistrar();
        if ("CUSTOMER".equals(request.channel())) {
            throw new ServiceException("客服转办/投诉工单请在「投诉工单」页签直接登记");
        }
        if (request.callTime().isAfter(LocalDateTime.now(BUSINESS_ZONE))) {
            throw new ServiceException("来电时间不能晚于当前北京时间");
        }
        String number = blankToNull(request.contactNumber());
        String order = blankToNull(request.workOrderNo());
        if (number == null && (order == null || !"CUSTOMER".equals(request.channel()))) {
            throw new ServiceException("请填写来电号码，客服转办也可用工单编号");
        }
        DutyCall call = new DutyCall();
        call.setOrgId(requireCurrentOrgId());
        call.setChannel(request.channel());
        call.setCallTime(request.callTime());
        fillShift(call, request.callTime());
        call.setCallerName(blankToNull(request.callerName()));
        call.setContactNumber(number);
        call.setWorkOrderNo("CUSTOMER".equals(request.channel()) ? order : null);
        call.setIntakeMode("MANUAL");
        call.setCallStatus("WAITING");
        call.setDurationSeconds(0);
        callMapper.insert(call);
        return registerCall(call, userId, request.registration());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ignore(Long callId, String remark) {
        Long userId = requireRegistrar();
        DutyCall call = callMapper.selectOne(new LambdaQueryWrapper<DutyCall>()
                .eq(DutyCall::getOrgId, requireCurrentOrgId())
                .eq(DutyCall::getCallId, callId)
                .last("FOR UPDATE"));
        if (call == null) {
            throw new ServiceException("本级来电不存在或已被删除");
        }
        if ("RINGING".equals(call.getVoiceState()) || "ACTIVE".equals(call.getVoiceState())) {
            throw new ServiceException("请先挂断或拒接在线通话");
        }
        if (!"WAITING".equals(call.getCallStatus())) {
            throw new ServiceException("只有待登记来电可以忽略");
        }
        SysUser receiver = userMapper.selectById(userId);
        call.setCallStatus("IGNORED");
        call.setReceiverId(userId);
        call.setReceiverName(receiver == null ? null : receiver.getNickName());
        String note = blankToNull(remark);
        call.setCallSummary(note == null ? "已忽略（无效/骚扰来电）" : note);
        callMapper.updateById(call);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long callId) {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
        DutyCall call = callMapper.selectOne(new LambdaQueryWrapper<DutyCall>()
                .eq(DutyCall::getOrgId, requireCurrentOrgId())
                .eq(DutyCall::getCallId, callId)
                .last("FOR UPDATE"));
        if (call == null) {
            throw new ServiceException("本级来电不存在或已被删除");
        }
        String voiceState = call.getVoiceState();
        if ("RINGING".equals(voiceState) || "ACTIVE".equals(voiceState) || "IN_CALL".equals(voiceState)) {
            throw new ServiceException("通话中或响铃中的来电不能删除");
        }
        boolean hasRecord = call.getRecordId() != null && recordMapper.selectById(call.getRecordId()) != null;
        boolean hasComplaint = complaintMapper != null && complaintMapper.selectCount(
                new LambdaQueryWrapper<DutyComplaint>().eq(DutyComplaint::getCallId, callId)) > 0;
        boolean hasTransfer = transferTaskMapper != null && transferTaskMapper.selectCount(
                new LambdaQueryWrapper<DutyTransferTask>().eq(DutyTransferTask::getCallId, callId)) > 0;
        if (hasRecord || hasComplaint || hasTransfer) {
            throw new ServiceException("该来电已关联值班记录、客服工单或转接任务，不能删除");
        }
        if (!"IGNORED".equals(call.getCallStatus()) && call.getRecordId() != null) {
            throw new ServiceException("该来电已关联值班记录、客服工单或转接任务，不能删除");
        }
        callMapper.deleteById(callId);
        if (operationLogRecorder != null) {
            operationLogRecorder.record("通信受理", "删除", "通话记录", String.valueOf(callId),
                    "删除来电记录：" + nullToEmpty(call.getContactNumber()) + "（ID=" + callId + "）");
        }
    }

    private Long requireRegistrar() {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
        Long userId = requireUserId();
        if (!SecurityUtils.hasAuthority("emg:duty:comm:register")) {
            throw new AccessDeniedException("当前账号没有来电登记权限");
        }
        return userId;
    }

    private Set<Long> readableOrgIds() {
        Long org = requireCurrentOrgId();
        if (!SecurityUtils.getCurrentIncludeChildren().orElse(false)) return Set.of(org);
        Set<Long> ids = orgScopeService.getOrgAndDescendantIds(org);
        return ids.isEmpty() ? Set.of(org) : ids;
    }

    private DutyRecordVO registerCall(DutyCall call, Long userId, DutyCallRegisterRequest request) {
        String category = request.getEventCategory() == null ? "OTHER" : request.getEventCategory();
        String summary = request.getCallSummary().trim();
        if (StringUtils.hasText(request.getCallerName())) {
            call.setCallerName(request.getCallerName().trim());
        }
        if ("COMPLAINT".equals(category) && commIntakeService != null) {
            // 投诉分类不再只建普通值守记录：复用当前来电在同一事务内生成投诉工单
            DutyComplaint ticket = commIntakeService.registerDirectComplaint(
                    call.getOrgId(), userId, call.getCallerName(), call.getContactNumber(),
                    abbreviate(titleOf(call, summary), 100), summary, call.getWorkOrderNo(),
                    request.getAssigneeId(), request.getFocusFlag(), call.getCallId());
            DutyRecordVO detail = recordService.detail(ticket.getRecordId());
            return detail != null ? detail : recordService.findById(ticket.getRecordId());
        }
        DutyRecordSourceCommand command = new DutyRecordSourceCommand();
        command.setRecordType("PHONE");
        command.setRecordTitle(abbreviate(titleOf(call, summary), 100));
        command.setRecordContent(summary);
        command.setSource(call.getChannel());
        command.setSourceNo(StringUtils.hasText(call.getWorkOrderNo())
                ? call.getWorkOrderNo() : call.getContactNumber());
        command.setSourceSummary(sourceSummaryOf(call));
        command.setSourceRefId(call.getCallId());
        command.setHappenTime(call.getCallTime());
        command.setContactName(abbreviate(call.getCallerName(), 50));
        command.setContactPhone(call.getContactNumber());
        command.setAssigneeId(request.getAssigneeId());
        command.setFocusFlag(request.getFocusFlag());
        command.setDirectClose(!"COMPLAINT".equals(category) && Boolean.TRUE.equals(request.getDirectClose()));
        command.setExtraFields(Map.of(
                "callerName", nullToEmpty(call.getCallerName()),
                "callerPhone", nullToEmpty(call.getContactNumber()),
                "callSummary", summary,
                "来电分类", categoryLabel(category)));
        DutyRecordVO record = recordService.createFromSource(command);

        SysUser receiver = userMapper.selectById(userId);
        call.setCallSummary(summary);
        call.setEventCategory(category);
        call.setReceiverId(userId);
        call.setReceiverName(receiver == null ? null : receiver.getNickName());
        call.setCallStatus("REGISTERED");
        call.setRecordId(record.getRecordId());
        callMapper.updateById(call);
        return record;
    }

    private String titleOf(DutyCall call, String summary) {
        if ("CUSTOMER".equals(call.getChannel())) {
            return "客服转办：" + abbreviate(summary, 40);
        }
        // 无来电人姓名时直接叫「值班来电」，避免拼成「来电来电」
        String caller = StringUtils.hasText(call.getCallerName()) ? call.getCallerName() : null;
        if ("OUTBOUND".equals(call.getCallDirection())) {
            return caller == null ? "值班外呼" : "外呼" + caller;
        }
        if ("CONFERENCE".equals(call.getCallDirection())) {
            return caller == null ? "多人语音会议" : caller;
        }
        if ("GROUP_CALL".equals(call.getCallDirection())) {
            return caller == null ? "电话群呼" : caller;
        }
        return caller == null ? "值班来电" : caller + "来电";
    }

    private String sourceSummaryOf(DutyCall call) {
        if ("DEMO".equals(call.getIntakeMode())) return "初始化来电，未接入语音网关或录音";
        boolean manual = "MANUAL".equals(call.getIntakeMode());
        if ("CUSTOMER".equals(call.getChannel())) {
            return manual ? "客服转办手工补录，未同步外部工单" : "客服来电已登记";
        }
        if (call.getCallDirection() != null && DISPATCHER_DIRECTIONS.contains(call.getCallDirection())) {
            return "OUTBOUND".equals(call.getCallDirection()) ? "外呼通话已补登" : "调度通话已补登";
        }
        return manual ? "监控员手工补录，未关联录音" : "来电摘要已登记";
    }

    private String categoryLabel(String category) {
        return switch (category) {
            case "CONSULTATION" -> "咨询";
            case "COMPLAINT" -> "投诉";
            case "ALERT" -> "事件报告";
            case "COORDINATION" -> "工作协调";
            case "FAX" -> "传真";
            default -> "其他";
        };
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }

    /**
     * 解析参会人 JSON 得到人数，解析失败按 0 处理，避免脏数据让列表整页报错。
     *
     * @param participantsJson 参会人 JSON
     * @return 参会人数
     */
    private Integer participantCount(String participantsJson) {
        if (!StringUtils.hasText(participantsJson)) {
            return 0;
        }
        try {
            List<VoiceParticipant> participants = objectMapper.readValue(participantsJson,
                    new TypeReference<List<VoiceParticipant>>() {
                    });
            return participants == null ? 0 : participants.size();
        } catch (Exception ex) {
            return 0;
        }
    }

    private Map<Long, DutyRecord> loadRecords(List<DutyCall> calls) {
        List<Long> recordIds = calls.stream().map(DutyCall::getRecordId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (recordIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return recordMapper.selectBatchIds(recordIds).stream()
                .collect(Collectors.toMap(DutyRecord::getRecordId, Function.identity(), (a, b) -> a));
    }

    private DutyCallVO toVO(DutyCall call, DutyRecord record) {
        DutyCallVO vo = new DutyCallVO();
        vo.setCallId(call.getCallId());
        vo.setOrgId(call.getOrgId());
        vo.setIntakeMode(call.getIntakeMode());
        vo.setEventCategory(call.getEventCategory());
        vo.setCallDirection(call.getCallDirection());
        vo.setVoiceState(call.getVoiceState());
        vo.setRecordingRef(call.getRecordingRef());
        vo.setAiSummary(call.getAiSummary());
        vo.setAnsweredAt(call.getAnsweredAt());
        vo.setEndedAt(call.getEndedAt());
        vo.setCreateTime(call.getCreateTime());
        vo.setUpdateTime(call.getUpdateTime());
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
        // 多人会议/群呼的参会人数与 /active 保持一致，列表页不再返回 participantCount = null
        vo.setParticipantCount(participantCount(call.getParticipantsJson()));
        if (record != null && Objects.equals(record.getOrgId(), call.getOrgId())) {
            vo.setRecordNo(record.getRecordNo());
            vo.setRecordStatus(record.getRecordStatus());
        }
        return vo;
    }

    private List<String> currentRoles(Long userId) {
        return userRoleMapper.selectRoleCodesByUserId(userId);
    }

    private Long requireUserId() {
        return SecurityUtils.getCurrentUserId().orElseThrow(() -> new AccessDeniedException("登录已失效"));
    }

    private Long requireCurrentOrgId() {
        return SecurityUtils.getCurrentOrgId().orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null) return null;
        return value.length() <= maxLength ? value : value.substring(0, Math.max(0, maxLength - 1)) + "…";
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /**
     * 补充班次软归属快照：按来电时间匹配当前机构启用班次。
     */
    private void fillShift(DutyCall call, LocalDateTime callTime) {
        DutyShiftResolver.ResolvedShift shift = shiftResolver.resolve(call.getOrgId(), callTime, null);
        call.setShiftId(shift.shiftId());
        call.setShiftDate(shift.shiftDate());
        call.setShiftName(shift.shiftName());
    }
}
