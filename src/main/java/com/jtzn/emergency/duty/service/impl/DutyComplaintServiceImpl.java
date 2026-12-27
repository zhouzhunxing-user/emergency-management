package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.entity.DutyComplaintLog;
import com.jtzn.emergency.duty.entity.DutyHandoverItem;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.entity.DutyRecordLog;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.mapper.DutyCallMapper;
import com.jtzn.emergency.duty.mapper.DutyComplaintLogMapper;
import com.jtzn.emergency.duty.mapper.DutyComplaintMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverItemMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordLogMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.duty.mapper.DutyTransferTaskMapper;
import com.jtzn.emergency.duty.integration.ComplaintWorkorderInboundHandler;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyComplaintActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyComplaintDirectRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyComplaintVO;
import com.jtzn.emergency.duty.service.DutyCommIntakeService;
import com.jtzn.emergency.duty.service.DutyComplaintService;
import com.jtzn.emergency.duty.service.DutyRecordService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.ExternalCapability;
import com.jtzn.emergency.integration.IntegrationProperties;
import com.jtzn.emergency.integration.inbound.InboundContext;
import com.jtzn.emergency.integration.pojo.IngestResult;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.ComplaintWorkorderPort;
import com.jtzn.emergency.integration.service.IntegrationSyncLogService;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.log.OperationLogRecorder;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class DutyComplaintServiceImpl implements DutyComplaintService {
    private static final String ACCEPTED = "ACCEPTED";
    private static final String ASSIGNED = "ASSIGNED";
    private static final String INVESTIGATING = "INVESTIGATING";
    private static final String RESOLVED = "RESOLVED";
    private static final String CLOSED = "CLOSED";
    private static final String CANCELLED = "CANCELLED";
    private static final Set<String> STATUSES = Set.of(ACCEPTED, ASSIGNED, INVESTIGATING, RESOLVED, CLOSED, CANCELLED);
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final String WORK = "emg:duty:complaint:work";
    private static final String DISPATCH = "emg:duty:complaint:dispatch";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BizScope bizScope;
    private final DutyComplaintMapper mapper;
    private final DutyComplaintLogMapper logMapper;
    private final DutyCallMapper callMapper;
    private final DutyRecordMapper recordMapper;
    private final DutyRecordLogMapper recordLogMapper;
    private final SysUserMapper userMapper;
    private final OrgScopeService orgScopeService;
    private final DutyCommIntakeService intakeService;
    private final ComplaintWorkorderPort complaintWorkorderPort;
    private final ComplaintWorkorderInboundHandler complaintWorkorderInboundHandler;
    private final IntegrationSyncLogService syncLogService;
    private final IntegrationProperties integrationProperties;
    private final NoticeService noticeService;
    private final CommonTemplateService templateService;

    @Autowired(required = false)
    private DutyRecordService recordService;

    @Autowired(required = false)
    private DutyHandoverItemMapper handoverItemMapper;

    @Autowired(required = false)
    private DutyTransferTaskMapper transferTaskMapper;

    @Autowired(required = false)
    private OperationLogRecorder operationLogRecorder;



    @Override
    public PageResult<DutyComplaint> list(String status, String keyword, boolean mine, String slaFilter, int page, int size) {
        String safeSla = StringUtils.hasText(slaFilter) ? slaFilter.strip().toUpperCase(Locale.ROOT) : null;
        if (safeSla != null && !Set.of("SOON", "OVERDUE").contains(safeSla)) {
            throw new ServiceException("未知的 SLA 筛选条件");
        }
        if (StringUtils.hasText(status) && !STATUSES.contains(status)
                && !Set.of("PENDING", "PROCESSING").contains(status)) {
            throw new ServiceException("未知工单状态");
        }
        if (keyword != null && keyword.length() > 100) throw new ServiceException("关键词不能超过100字");
        var query = new LambdaQueryWrapper<DutyComplaint>().in(DutyComplaint::getOrgId, readableOrgs())
                .eq(mine, DutyComplaint::getAssigneeId, currentUser());
        if ("PENDING".equals(status)) {
            query.eq(DutyComplaint::getStatus, ACCEPTED);
        } else if ("PROCESSING".equals(status)) {
            query.in(DutyComplaint::getStatus, List.of(ASSIGNED, INVESTIGATING, RESOLVED));
        } else {
            query.eq(StringUtils.hasText(status), DutyComplaint::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            query.apply("(INSTR(complaint_no,{0}) > 0 OR INSTR(title,{0}) > 0 OR INSTR(source_order_no,{0}) > 0)", keyword.trim());
        }
        if (safeSla != null) {
            LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
            query.notIn(DutyComplaint::getStatus, CLOSED, CANCELLED)
                    .isNotNull(DutyComplaint::getComplaintTime);
            if ("SOON".equals(safeSla)) {
                query.ge(DutyComplaint::getComplaintTime, now.minusHours(24))
                        .le(DutyComplaint::getComplaintTime, now.minusHours(20));
            } else {
                query.lt(DutyComplaint::getComplaintTime, now.minusHours(24));
            }
        }
        query.orderByDesc(DutyComplaint::getComplaintTime, DutyComplaint::getComplaintId);
        return PageResult.of(mapper.selectPage(new Page<>(Math.max(1, page), Math.max(1, Math.min(100, size))), query));
    }

    @Override
    public Map<String, Long> summary(String keyword, boolean mine, String sourceChannel) {
        if (keyword != null && keyword.length() > 100) {
            throw new ServiceException("关键词不能超过100字");
        }
        LambdaQueryWrapper<DutyComplaint> query = new LambdaQueryWrapper<DutyComplaint>()
                .in(DutyComplaint::getOrgId, readableOrgs())
                .eq(mine, DutyComplaint::getAssigneeId, currentUser())
                .eq(StringUtils.hasText(sourceChannel), DutyComplaint::getSourceChannel, sourceChannel);
        if (StringUtils.hasText(keyword)) {
            query.apply("(INSTR(complaint_no,{0}) > 0 OR INSTR(title,{0}) > 0 OR INSTR(source_order_no,{0}) > 0)",
                    keyword.trim());
        }
        List<DutyComplaint> rows = mapper.selectList(query);
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        long pending = 0;
        long processing = 0;
        long soon = 0;
        long overdue = 0;
        long closed = 0;
        for (DutyComplaint row : rows) {
            String st = row.getStatus();
            if (ACCEPTED.equals(st)) pending++;
            if (Set.of(ASSIGNED, INVESTIGATING, RESOLVED).contains(st)) processing++;
            if (CLOSED.equals(st)) closed++;
            if (!CLOSED.equals(st) && !CANCELLED.equals(st) && row.getComplaintTime() != null) {
                LocalDateTime due = row.getComplaintTime().plusHours(24);
                if (due.isBefore(now)) {
                    overdue++;
                } else if (!due.isAfter(now.plusHours(4))) {
                    soon++;
                }
            }
        }
        Map<String, Long> result = new java.util.LinkedHashMap<>();
        result.put("all", (long) rows.size());
        result.put("pending", pending);
        result.put("processing", processing);
        result.put("soon", soon);
        result.put("overdue", overdue);
        result.put("closed", closed);
        return result;
    }

    @Override
    public DutyComplaintVO.Detail detail(Long id) {
        DutyComplaint ticket = requireTicket(new LambdaQueryWrapper<DutyComplaint>()
                .in(DutyComplaint::getOrgId, readableOrgs()).eq(DutyComplaint::getComplaintId, id));
        DutyCall call = callMapper.selectOne(new LambdaQueryWrapper<DutyCall>()
                .eq(DutyCall::getOrgId, ticket.getOrgId()).eq(DutyCall::getCallId, ticket.getCallId()));
        var timeline = logMapper.selectList(new LambdaQueryWrapper<DutyComplaintLog>()
                .eq(DutyComplaintLog::getOrgId, ticket.getOrgId()).eq(DutyComplaintLog::getComplaintId, id)
                .orderByAsc(DutyComplaintLog::getLogId));
        // 来电摘要为空时回退到工单标题，避免详情抽屉显示 summary = null
        String summary = call != null && StringUtils.hasText(call.getCallSummary())
                ? call.getCallSummary() : ticket.getTitle();
        return new DutyComplaintVO.Detail(ticket, summary,
                call == null ? null : call.getCallerName(), call == null ? null : call.getContactNumber(),
                call == null ? null : call.getChannel(), call == null ? null : call.getIntakeMode(),
                call == null ? null : call.getReceiverName(), timeline);
    }

    @Override
    public List<DutyComplaintVO.Candidate> candidates() {
        requireLocal();
        requirePermission(DISPATCH);
        return mapper.selectCandidates(currentOrg(), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyComplaintVO.ActionResult act(Long id, DutyComplaintActionRequest request) {
        requireLocal();
        Long orgId = currentOrg();
        Long actorId = currentUser();
        boolean dispatchAction = switch (request.action()) {
            case ASSIGN, FEEDBACK, RETURN, CANCEL, ISSUE_LOOKUP, RESYNC_CALLBACK, REVISIT -> true;
            default -> false;
        };
        requirePermission(dispatchAction ? DISPATCH : WORK);
        DutyComplaint ticket = requireTicket(new LambdaQueryWrapper<DutyComplaint>()
                .eq(DutyComplaint::getOrgId, orgId).eq(DutyComplaint::getComplaintId, id).last("FOR UPDATE"));
        if (!Objects.equals(ticket.getVersion(), request.version())) throw new ServiceException("工单已更新，请刷新后重试");
        if (!dispatchAction && !Objects.equals(actorId, ticket.getAssigneeId())) {
            throw new AccessDeniedException("仅当前承办人可以办理该工单");
        }
        String lookupCode = applyAction(ticket, request, orgId, actorId);
        ticket.setVersion(ticket.getVersion() + 1);
        mapper.updateById(ticket);
        String remark = switch (request.action()) {
            case ISSUE_LOOKUP -> null;
            case FEEDBACK -> ticket.getPublicFeedback();
            // 回访与回写重试必须留下可读说明，否则时间线只剩一个光秃秃的动作名
            case REVISIT -> ticket.getSatisfactionScore() + "星：" + ticket.getSatisfactionNote();
            case RESYNC_CALLBACK -> "客服回写结果：" + ticket.getCallbackStatus()
                    + (StringUtils.hasText(ticket.getCallbackRemark()) ? "（" + ticket.getCallbackRemark() + "）" : "");
            default -> request.note() == null ? null : request.note().strip();
        };
        append(ticket, request.action().name(), actorId, remark);
        syncLinkedRecord(ticket, request.action(), actorId, remark);
        notifyComplaintFlow(ticket, request.action().name(), remark);
        return new DutyComplaintVO.ActionResult(lookupCode);
    }

    /**
     * 投诉工单交办提醒（COMPLAINT_DISPATCH）：分派/改派通知承办人，办结通知受理人，退回通知承办人。
     * <p>
     * 失败不影响工单流转，统一按「工单+动作」去重，避免重复刷屏。
     *
     * @param ticket 工单
     * @param action 动作名
     * @param remark 说明
     */
    private void notifyComplaintFlow(DutyComplaint ticket, String action, String remark) {
        java.util.List<Long> receivers;
        String text;
        switch (action) {
            case "ASSIGN" -> {
                text = "已交办给你，请及时调查处理";
                receivers = ticket.getAssigneeId() == null ? java.util.List.of() : java.util.List.of(ticket.getAssigneeId());
            }
            case "RETURN" -> {
                text = "被退回重查：" + (remark == null ? "请补充调查" : remark);
                receivers = ticket.getAssigneeId() == null ? java.util.List.of() : java.util.List.of(ticket.getAssigneeId());
            }
            case "FEEDBACK" -> {
                text = "已办结并回复投诉人";
                receivers = ticket.getCreateBy() == null ? java.util.List.of() : java.util.List.of(ticket.getCreateBy());
            }
            default -> {
                return;
            }
        }
        java.util.Set<Long> targets = new java.util.LinkedHashSet<>(receivers);
        targets.remove(null);
        targets.remove(currentUser());
        if (targets.isEmpty()) {
            return;
        }
        try {
            java.util.Map<String, String> vars = new java.util.LinkedHashMap<>();
            vars.put("orgName", bizScope.orgName(ticket.getOrgId()));
            vars.put("complaintTitle", ticket.getTitle());
            vars.put("complaintNo", ticket.getComplaintNo());
            vars.put("action", text);
            String title = templateService.title(ticket.getOrgId(), "COMPLAINT_DISPATCH", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("COMPLAINT_DISPATCH")
                    .orgId(ticket.getOrgId())
                    .bizType("DUTY_COMPLAINT")
                    .bizId(ticket.getComplaintId())
                    .bizPath("/duty/communications?tab=COMPLAINTS&complaintId=" + ticket.getComplaintId())
                    .title(title)
                    .content(templateService.content(ticket.getOrgId(), "COMPLAINT_DISPATCH", vars))
                    .dedupKey("COMPLAINT_DISPATCH:" + ticket.getComplaintId() + ":" + action
                            + ":" + ticket.getVersion())
                    .receiverIds(new java.util.ArrayList<>(targets))
                    .build());
        } catch (RuntimeException ex) {
            log.warn("投诉工单通知失败：complaintId={}", ticket.getComplaintId(), ex);
        }
    }

    private String applyAction(DutyComplaint ticket, DutyComplaintActionRequest request, Long orgId, Long actorId) {
        String status = ticket.getStatus();
        switch (request.action()) {
            case ASSIGN -> {
                requireState(Set.of(ACCEPTED, ASSIGNED, INVESTIGATING).contains(status));
                if (request.assigneeId() == null) throw new ServiceException("请选择承办人");
                if (!ACCEPTED.equals(status)) requiredText(request.note(), "改派原因");
                var candidate = mapper.selectCandidates(orgId, request.assigneeId()).stream().findFirst()
                        .orElseThrow(() -> new ServiceException("请选择本级具有办理权限的启用人员"));
                if (Objects.equals(candidate.userId(), ticket.getAssigneeId())) throw new ServiceException("请选择不同的承办人");
                ticket.setAssigneeId(candidate.userId());
                ticket.setAssigneeName(candidate.nickName());
                ticket.setStatus(ASSIGNED);
            }
            case START -> {
                requireState(ASSIGNED.equals(status));
                ticket.setStatus(INVESTIGATING);
            }
            case PROGRESS -> {
                requireState(Set.of(ASSIGNED, INVESTIGATING).contains(status));
                requiredText(request.note(), "调查进展");
                ticket.setStatus(INVESTIGATING);
            }
            case RESOLVE -> {
                requireState(Set.of(ASSIGNED, INVESTIGATING).contains(status));
                ticket.setResolution(requiredText(request.note(), "内部处理结果"));
                ticket.setStatus(RESOLVED);
            }
            case FEEDBACK -> {
                requireState(RESOLVED.equals(status));
                ticket.setPublicFeedback(requiredText(request.publicFeedback(), "对投诉人的反馈"));
                ticket.setStatus(CLOSED);
                // 办结同时回写外部客服系统，回写结果如实记录，不回滚本地闭环
                pushCallback(ticket);
            }
            case RETURN -> {
                requireState(RESOLVED.equals(status));
                requiredText(request.note(), "退回重查原因");
                ticket.setStatus(INVESTIGATING);
            }
            case CANCEL -> {
                requireState(Set.of(ACCEPTED, ASSIGNED, INVESTIGATING, RESOLVED).contains(status));
                requiredText(request.note(), "作废原因");
                ticket.setStatus(CANCELLED);
            }
            case RESYNC_CALLBACK -> {
                requireState(CLOSED.equals(status));
                pushCallback(ticket);
            }
            case REVISIT -> {
                requireState(CLOSED.equals(status));
                Integer score = request.satisfactionScore();
                if (score == null || score < 1 || score > 5) {
                    throw new ServiceException("回访满意度应为 1~5 星");
                }
                ticket.setSatisfactionScore(score);
                ticket.setSatisfactionNote(requiredText(request.satisfactionNote(), "回访意见"));
                ticket.setRevisitTime(LocalDateTime.now(BUSINESS_ZONE));
                SysUser actor = userMapper.selectById(actorId);
                ticket.setRevisitByName(actor == null ? "未知用户" : actor.getNickName());
            }
            case ISSUE_LOOKUP -> {
                if (CANCELLED.equals(ticket.getStatus())) {
                    throw new ServiceException("已作废工单不能签发对外查询码");
                }
                byte[] bytes = new byte[24];
                RANDOM.nextBytes(bytes);
                String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
                ticket.setLookupHash(hash(code));
                return code;
            }
        }
        return null;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyComplaintVO.Detail registerDirect(DutyComplaintDirectRequest request) {
        requireLocal();
        if (!hasPermission(DISPATCH) && !hasPermission("emg:duty:comm:register")) {
            throw new AccessDeniedException("当前角色没有投诉登记权限");
        }
        if (request.assigneeId() != null && !hasPermission(DISPATCH)) {
            throw new AccessDeniedException("仅工单分派权限可以直接指定承办人");
        }
        Long actorId = currentUser();
        DutyComplaint ticket = intakeService.registerDirectComplaint(currentOrg(), actorId,
                request.callerName(), request.contactNumber(), request.title(), request.content(),
                request.sourceOrderNo(), request.assigneeId(), request.focusFlag(), request.callId());
        return detail(ticket.getComplaintId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyComplaintVO.Detail simulatePush() {
        requireLocal();
        requirePermission(DISPATCH);
        if (integrationProperties.isLive(ExternalCapability.COMPLAINT_WORKORDER)) {
            throw new ServiceException("客服工单系统已配置为真实接入，模拟推送已关闭");
        }
        Long orgId = currentOrg();
        String orderNo = nextSimulatedOrderNo(orgId);
        ComplaintWorkorderInboundHandler.Record record = new ComplaintWorkorderInboundHandler.Record();
        record.setWorkOrderNo(orderNo);
        record.setCallTime(LocalDateTime.now(BUSINESS_ZONE)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        record.setCallerName("客服来电司乘");
        // 8 位随机后缀用线程本地随机数，System.nanoTime() 取模在并发下分布不均且易撞号
        record.setContactNumber("138" + String.format("%08d", ThreadLocalRandom.current().nextInt(100000000)));
        record.setTitle("收费站通行服务投诉");
        record.setContent("司乘反映出口车道排队时间较长，要求核实放行效率并反馈处理结果。");
        IngestResult ingest = complaintWorkorderInboundHandler.handle(List.of(record),
                new InboundContext(orgId, "SIM-" + orderNo, InboundContext.SOURCE_SIMULATED));
        // 模拟演练单独记 SIMULATED 来源，绝不伪装成外部实时推送
        syncLogService.record(ExternalCapability.COMPLAINT_WORKORDER, "SIM-" + orderNo,
                ingest.getTotal(), ingest.getSuccess(), ingest.getFailed(), ingest.status(),
                ingest.errorMessage(), null, orgId, IntegrationSyncLogService.SOURCE_SIMULATED);
        DutyComplaint ticket = mapper.selectOne(new LambdaQueryWrapper<DutyComplaint>()
                .eq(DutyComplaint::getOrgId, orgId)
                .eq(DutyComplaint::getSourceOrderNo, orderNo));
        if (ticket == null) {
            throw new ServiceException("模拟工单落库失败：" + (ingest.errorMessage() == null ? "未知原因" : ingest.errorMessage()));
        }
        return detail(ticket.getComplaintId());
    }

    @Override
    public DutyComplaintVO.PublicProgress lookup(String code) {
        var ticket = mapper.selectOne(new LambdaQueryWrapper<DutyComplaint>()
                .eq(DutyComplaint::getLookupHash, hash(code.strip())));
        if (ticket == null) throw new ServiceException("查询码无效或已换发");
        return new DutyComplaintVO.PublicProgress(ticket.getComplaintNo(), ticket.getStatus(), ticket.getPublicFeedback());
    }

    /** 回写外部客服系统：结果如实记录，端口异常降级为 FAILED，不影响本地闭环 */
    private void pushCallback(DutyComplaint ticket) {
        PortResult result;
        try {
            result = complaintWorkorderPort.pushFeedback(ticket);
        } catch (ServiceException ex) {
            result = PortResult.failed(ex.getMessage());
        }
        ticket.setCallbackStatus(switch (result.result()) {
            case PortResult.SIMULATED -> "SIMULATED";
            case PortResult.SUCCESS -> "SYNCED";
            default -> "FAILED";
        });
        ticket.setCallbackTime(LocalDateTime.now(BUSINESS_ZONE));
        String remark = result.message();
        ticket.setCallbackRemark(remark != null && remark.length() > 500 ? remark.substring(0, 500) : remark);
    }

    /** 生成不与存量冲突的客服模拟工单号 */
    private String nextSimulatedOrderNo(Long orgId) {
        String base = "KF-" + LocalDateTime.now(BUSINESS_ZONE)
                .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        String orderNo = base;
        int suffix = 1;
        while (mapper.selectCount(new LambdaQueryWrapper<DutyComplaint>()
                .eq(DutyComplaint::getOrgId, orgId)
                .eq(DutyComplaint::getSourceOrderNo, orderNo)) > 0) {
            orderNo = base + "-" + suffix++;
        }
        return orderNo;
    }

    private boolean hasPermission(String permission) {
        // 统一委托 BizScope（动态 RBAC，不写死角色名）
        return bizScope.hasPermission(permission);
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    /** 投诉工单全生命周期流转实时同步回信息记录总账本。 */
    private void syncLinkedRecord(DutyComplaint ticket, DutyComplaintActionRequest.Action action,
                                  Long actorId, String remark) {
        if (action == DutyComplaintActionRequest.Action.ISSUE_LOOKUP
                || action == DutyComplaintActionRequest.Action.RESYNC_CALLBACK
                || action == DutyComplaintActionRequest.Action.REVISIT) {
            return;
        }
        String targetStatus = switch (ticket.getStatus()) {
            case ACCEPTED, ASSIGNED -> "PENDING";
            case INVESTIGATING -> "PROCESSING";
            case RESOLVED -> "PENDING_REVIEW";
            case CLOSED, CANCELLED -> "COMPLETED";
            default -> null;
        };
        String actionLabel = switch (action) {
            case ASSIGN -> "投诉工单分派";
            case START -> "投诉工单开始核查";
            case PROGRESS -> "投诉工单进展更新";
            case RESOLVE -> "投诉工单提交办结";
            case RETURN -> "投诉工单退回重查";
            case FEEDBACK -> "投诉工单办结反馈";
            case CANCEL -> "投诉工单作废";
            default -> "投诉工单联动";
        };
        String processResult = switch (action) {
            case RESOLVE -> ticket.getResolution();
            case FEEDBACK -> "投诉工单已办结对外反馈：" + ticket.getPublicFeedback();
            case CANCEL -> "关联投诉工单已作废：" + (remark == null ? "" : remark);
            default -> null;
        };
        LocalDateTime completedAt = Set.of(CLOSED, CANCELLED).contains(ticket.getStatus())
                ? LocalDateTime.now(BUSINESS_ZONE) : null;
        String logRemark = "关联投诉工单 " + ticket.getComplaintNo() + " " + actionLabel
                + (StringUtils.hasText(remark) ? "：" + remark : "");
        if (recordService != null) {
            recordService.syncFromExternalSource(ticket.getOrgId(), ticket.getRecordId(),
                    "CUSTOMER", ticket.getComplaintId(), targetStatus,
                    ticket.getAssigneeId(), ticket.getAssigneeName(),
                    processResult, completedAt, actorId, actionLabel, logRemark);
            return;
        }
        // 兜底：无 Spring 字段注入场景（如直接构造单测）下通过原有 recordMapper 同步关单/作废状态
        if (ticket.getRecordId() == null || recordMapper == null || targetStatus == null) {
            return;
        }
        DutyRecord record = recordMapper.selectOne(new LambdaQueryWrapper<DutyRecord>()
                .eq(DutyRecord::getOrgId, ticket.getOrgId())
                .eq(DutyRecord::getRecordId, ticket.getRecordId())
                .last("FOR UPDATE"));
        if (record == null || Set.of("COMPLETED", "ARCHIVED").contains(record.getRecordStatus())) {
            return;
        }
        record.setRecordStatus(targetStatus);
        if (ticket.getAssigneeId() != null) {
            record.setAssigneeId(ticket.getAssigneeId());
            record.setAssigneeName(ticket.getAssigneeName());
        }
        if (StringUtils.hasText(processResult)) {
            record.setProcessResult(StringUtils.hasText(record.getProcessResult())
                    ? record.getProcessResult() + "\n" + processResult
                    : processResult);
        }
        if ("COMPLETED".equals(targetStatus)) {
            LocalDateTime now = completedAt != null ? completedAt : LocalDateTime.now(BUSINESS_ZONE);
            record.setCompletedAt(now);
            record.setReviewStatus("APPROVED");
            record.setCorrectionDeadline(null);
            record.setReviewerId(actorId);
            record.setReviewedAt(now);
            record.setReviewComment(actionLabel + "自动联动");
        } else if ("PENDING_REVIEW".equals(targetStatus)) {
            record.setReviewStatus("NOT_REQUIRED");
            record.setCompletedAt(null);
        }
        recordMapper.updateById(record);
        if (recordLogMapper != null) {
            SysUser actor = userMapper.selectById(actorId);
            DutyRecordLog entry = new DutyRecordLog();
            entry.setRecordId(record.getRecordId());
            entry.setAction(actionLabel);
            entry.setOperatorId(actorId);
            entry.setOperatorName(actor == null ? "未知用户" : actor.getNickName());
            entry.setRemark(logRemark);
            recordLogMapper.insert(entry);
        }
    }

    private void append(DutyComplaint ticket, String action, Long actorId, String remark) {
        SysUser actor = userMapper.selectById(actorId);
        var entry = new DutyComplaintLog();
        entry.setOrgId(ticket.getOrgId());
        entry.setComplaintId(ticket.getComplaintId());
        entry.setAction(action);
        entry.setActorName(actor == null ? "未知用户" : actor.getNickName());
        entry.setAssigneeName(ticket.getAssigneeName());
        entry.setRemark(remark);
        logMapper.insert(entry);
    }

    private DutyComplaint requireTicket(LambdaQueryWrapper<DutyComplaint> query) {
        DutyComplaint ticket = mapper.selectOne(query);
        if (ticket == null) throw new ServiceException("工单不存在或不在当前范围");
        return ticket;
    }

    private Set<Long> readableOrgs() {
        // 统一委托 BizScope
        return new LinkedHashSet<>(bizScope.readableOrgIds());
    }

    private void requireLocal() {
        // 统一委托 BizScope
        bizScope.assertLocalWrite();
    }

    private void requirePermission(String permission) {
        // 统一委托 BizScope
        if (!bizScope.hasPermission(permission)) {
            throw new AccessDeniedException("当前角色没有该工单操作权限");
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

    private static String requiredText(String value, String label) {
        if (!StringUtils.hasText(value)) throw new ServiceException("请填写" + label);
        return value.strip();
    }

    private static void requireState(boolean allowed) {
        if (!allowed) throw new ServiceException("当前状态不可执行此操作");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, int version) {
        requireLocal();
        DutyComplaint ticket = requireTicket(new LambdaQueryWrapper<DutyComplaint>()
                .eq(DutyComplaint::getOrgId, currentOrg())
                .eq(DutyComplaint::getComplaintId, id)
                .last("FOR UPDATE"));
        if (!Objects.equals(ticket.getVersion(), version)) {
            throw new ServiceException("工单状态已变化，请刷新后重试");
        }
        if (!ACCEPTED.equals(ticket.getStatus()) && !CANCELLED.equals(ticket.getStatus())) {
            throw new ServiceException("仅待分派或已作废的客服工单可删除");
        }
        if (handoverItemMapper != null) {
            long refCount = handoverItemMapper.selectCount(new LambdaQueryWrapper<DutyHandoverItem>()
                    .eq(DutyHandoverItem::getSource, "COMPLAINT")
                    .eq(DutyHandoverItem::getSourceRefId, id));
            if (refCount > 0) {
                throw new ServiceException("该客服工单已被交接班引用，不能删除");
            }
            if (ticket.getRecordId() != null) {
                long recRefCount = handoverItemMapper.selectCount(new LambdaQueryWrapper<DutyHandoverItem>()
                        .eq(DutyHandoverItem::getRecordId, ticket.getRecordId()));
                if (recRefCount > 0) {
                    throw new ServiceException("该客服工单已被交接班引用，不能删除");
                }
            }
        }
        if (ticket.getRecordId() != null) {
            if (recordLogMapper != null) {
                recordLogMapper.delete(new LambdaQueryWrapper<DutyRecordLog>()
                        .eq(DutyRecordLog::getRecordId, ticket.getRecordId()));
            }
            recordMapper.deleteById(ticket.getRecordId());
        }
        if (ticket.getCallId() != null && callMapper != null) {
            DutyCall call = callMapper.selectById(ticket.getCallId());
            if (call != null) {
                if (ticket.getRecordId() != null && Objects.equals(call.getRecordId(), ticket.getRecordId())) {
                    callMapper.update(null, new LambdaUpdateWrapper<DutyCall>()
                            .eq(DutyCall::getCallId, call.getCallId())
                            .set(DutyCall::getRecordId, null));
                }
                if ("CUSTOMER".equals(call.getChannel())) {
                    long otherComplaints = mapper.selectCount(new LambdaQueryWrapper<DutyComplaint>()
                            .eq(DutyComplaint::getCallId, call.getCallId())
                            .ne(DutyComplaint::getComplaintId, id));
                    long otherTransfers = transferTaskMapper == null ? 0 : transferTaskMapper.selectCount(
                            new LambdaQueryWrapper<DutyTransferTask>().eq(DutyTransferTask::getCallId, call.getCallId()));
                    if (otherComplaints == 0 && otherTransfers == 0) {
                        callMapper.deleteById(call.getCallId());
                    }
                }
            }
        }
        logMapper.delete(new LambdaQueryWrapper<DutyComplaintLog>()
                .eq(DutyComplaintLog::getComplaintId, id));
        mapper.deleteById(id);
        if (operationLogRecorder != null) {
            operationLogRecorder.record("通信受理", "删除", "投诉工单", String.valueOf(id),
                    "删除客服工单：" + (ticket.getComplaintNo() == null ? "" : ticket.getComplaintNo() + " ")
                            + (ticket.getTitle() == null ? "" : ticket.getTitle()));
        }
    }
}
