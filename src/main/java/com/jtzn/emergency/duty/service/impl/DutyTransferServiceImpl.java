package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.entity.DutyHandoverItem;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.entity.DutyRecordLog;
import com.jtzn.emergency.duty.entity.DutyTransferLog;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.mapper.DutyCallMapper;
import com.jtzn.emergency.duty.mapper.DutyComplaintMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverItemMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordLogMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.duty.mapper.DutyTransferLogMapper;
import com.jtzn.emergency.duty.mapper.DutyTransferTaskMapper;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyTransferActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyTransferCreateRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordSourceCommand;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyTransferVO;
import com.jtzn.emergency.duty.service.DutyRecordService;
import com.jtzn.emergency.duty.service.DutyTransferService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.log.OperationLogRecorder;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DutyTransferServiceImpl implements DutyTransferService {
    private static final Set<String> TYPES = Set.of("CONSULTATION", "COORDINATION", "TRANSFER");
    private static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH", "URGENT");
    private static final String DISPATCH = "emg:duty:transfer:dispatch";
    private static final String APPROVE = "emg:duty:transfer:approve";
    private static final String WORK = "emg:duty:transfer:work";
    private final BizScope bizScope;
    private final DutyTransferTaskMapper taskMapper;
    private final DutyTransferLogMapper logMapper;
    private final DutyCallMapper callMapper;
    private final DutyRecordService recordService;
    private final SysUserMapper userMapper;
    private final OrgScopeService orgScopeService;
    private final ApprovalPort approvalPort;
    private final NoticeService noticeService;
    private final CommonTemplateService templateService;

    @Autowired(required = false)
    private DutyComplaintMapper complaintMapper;

    @Autowired(required = false)
    private DutyHandoverItemMapper handoverItemMapper;

    @Autowired(required = false)
    private DutyRecordMapper dutyRecordMapper;

    @Autowired(required = false)
    private DutyRecordLogMapper dutyRecordLogMapper;

    @Autowired(required = false)
    private OperationLogRecorder operationLogRecorder;

    @Autowired(required = false)
    private com.jtzn.emergency.common.approval.ApprovalEngineService approvalEngineService;

    @Override
    public PageResult<DutyTransferTask> list(String status, String keyword, boolean mine, int page, int size) {
        if (keyword != null && keyword.length() > 100) throw new ServiceException("关键词不能超过100字");
        var query = new LambdaQueryWrapper<DutyTransferTask>().in(DutyTransferTask::getOrgId, readableOrgs())
                .eq(StringUtils.hasText(status), DutyTransferTask::getStatus, status)
                .eq(mine, DutyTransferTask::getAssigneeId, userId());
        if (StringUtils.hasText(keyword)) query.apply("(INSTR(task_no,{0})>0 OR INSTR(title,{0})>0 OR INSTR(description,{0})>0)", keyword.strip());
        query.orderByAsc(DutyTransferTask::getDueAt).orderByDesc(DutyTransferTask::getTaskId);
        var result = PageResult.of(taskMapper.selectPage(new Page<>(Math.max(1, page), Math.max(1, Math.min(size, 100))), query));
        result.getRecords().forEach(item -> item.setRequesterId(item.getCreateBy()));
        return result;
    }

    @Override
    public DutyTransferVO detail(Long taskId) {
        DutyTransferTask task = requireTask(new LambdaQueryWrapper<DutyTransferTask>()
                .in(DutyTransferTask::getOrgId, readableOrgs()).eq(DutyTransferTask::getTaskId, taskId));
        task.setRequesterId(task.getCreateBy());
        List<DutyTransferLog> logs = logMapper.selectList(new LambdaQueryWrapper<DutyTransferLog>()
                .eq(DutyTransferLog::getOrgId, task.getOrgId()).eq(DutyTransferLog::getTaskId, taskId)
                .orderByAsc(DutyTransferLog::getLogId));
        return new DutyTransferVO(task, logs);
    }

    @Override
    public List<DutyTransferVO.Candidate> candidates() {
        requireLocal(); requirePermission(DISPATCH);
        return taskMapper.selectCandidates(currentOrg());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyTransferVO create(DutyTransferCreateRequest request) {
        requireLocal(); requirePermission(DISPATCH);
        if (!TYPES.contains(request.taskType())) throw new ServiceException("转办类型无效");
        if (!PRIORITIES.contains(request.priority())) throw new ServiceException("优先级无效");
        if (!request.dueAt().isAfter(LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")))) throw new ServiceException("截止时间必须晚于当前时间");
        var candidate = taskMapper.selectCandidates(currentOrg()).stream()
                .filter(item -> item.userId().equals(request.assigneeId())).findFirst()
                .orElseThrow(() -> new ServiceException("请选择本机构有办理权限的启用人员"));
        DutyTransferTask task = new DutyTransferTask();
        task.setOrgId(currentOrg()); task.setCallId(request.callId());
        DutyCall linkedCall = null;
        if (request.callId() != null) {
            linkedCall = callMapper.selectOne(new LambdaQueryWrapper<DutyCall>()
                    .eq(DutyCall::getOrgId, currentOrg()).eq(DutyCall::getCallId, request.callId())
                    .last("FOR UPDATE"));
            if (linkedCall == null) throw new ServiceException("关联来电不存在或不在当前机构");
            if ("IGNORED".equals(linkedCall.getCallStatus())) {
                throw new ServiceException("已忽略的来电不能发起转接咨诉");
            }
            Long existingCount = taskMapper.selectCount(new LambdaQueryWrapper<DutyTransferTask>()
                    .eq(DutyTransferTask::getOrgId, currentOrg())
                    .eq(DutyTransferTask::getCallId, request.callId())
                    .ne(DutyTransferTask::getStatus, "CANCELLED"));
            if (existingCount != null && existingCount > 0) {
                throw new ServiceException("该来电已发起转接咨诉，请勿重复创建");
            }
            if (complaintMapper != null) {
                Long complaintCount = complaintMapper.selectCount(new LambdaQueryWrapper<DutyComplaint>()
                        .eq(DutyComplaint::getOrgId, currentOrg())
                        .eq(DutyComplaint::getCallId, request.callId())
                        .ne(DutyComplaint::getStatus, "CANCELLED"));
                if (complaintCount != null && complaintCount > 0) {
                    throw new ServiceException("该来电已转投诉工单，不能重复分流");
                }
            }
            if (linkedCall.getRecordId() != null) {
                throw new ServiceException("该来电已登记值守记录，不能重复分流");
            }
            task.setChannel(linkedCall.getChannel());
        }
        task.setTaskNo("ZB-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
        task.setTaskType(request.taskType()); task.setTitle(request.title().strip());
        task.setDescription(request.description().strip()); task.setPriority(request.priority());
        task.setDueAt(request.dueAt()); task.setAssigneeId(candidate.userId()); task.setAssigneeName(candidate.nickName());
        task.setStatus("PENDING_APPROVAL"); task.setVersion(0);
        taskMapper.insert(task);
        append(task, "CREATE", "已创建并提交审批", null, task.getStatus());
        writeTransferApproval(task, "CREATE", null, task.getStatus(), null);
        startApprovalEngine(task);
        notifyTransferFlow(task, "已提交审批，等待审批", "PENDING_APPROVAL",
                noticeService.receiversByPermission(task.getOrgId(), APPROVE), true);
        // 无论来电转入还是直接新建，全部自动同步到「信息记录」总账本
        DutyRecordVO record = createTransferRecord(task, linkedCall, candidate.userId());
        if (record != null && record.getRecordId() != null) {
            task.setRecordId(record.getRecordId());
            taskMapper.updateById(task);
        }
        if (linkedCall != null) {
            boolean waiting = "WAITING".equals(linkedCall.getCallStatus());
            if (record != null && record.getRecordId() != null) {
                linkedCall.setRecordId(record.getRecordId());
            }
            if (waiting) {
                SysUser receiver = userMapper.selectById(userId());
                linkedCall.setCallStatus("REGISTERED");
                linkedCall.setReceiverId(userId());
                linkedCall.setReceiverName(receiver == null ? null : receiver.getNickName());
            }
            callMapper.updateById(linkedCall);
        }
        return detail(task.getTaskId());
    }

    /**
     * 转接咨诉建单时同步生成信息记录总账本镜像（source = TRANSFER，sourceRefId = taskId）。
     */
    private DutyRecordVO createTransferRecord(DutyTransferTask task, DutyCall call, Long assigneeId) {
        DutyRecordSourceCommand command = new DutyRecordSourceCommand();
        command.setRecordType(call != null ? "PHONE" : "SHIFT_LOG");
        command.setRecordTitle(abbreviate(task.getTitle(), 100));
        command.setRecordContent(StringUtils.hasText(task.getDescription()) ? task.getDescription() : task.getTitle());
        command.setSource("TRANSFER");
        command.setSourceNo(task.getTaskNo());
        command.setSourceSummary(call != null ? "来电转接咨诉" : "直接新建转接咨诉");
        command.setSourceRefId(task.getTaskId());
        command.setHappenTime(call != null && call.getCallTime() != null
                ? call.getCallTime() : LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")));
        if (call != null) {
            command.setContactName(abbreviate(call.getCallerName(), 50));
            command.setContactPhone(call.getContactNumber());
        }
        command.setAssigneeId(assigneeId);
        return recordService.createFromSource(command);
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value
                : value.substring(0, Math.max(0, maxLength - 1)) + "…";
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyTransferVO act(Long taskId, DutyTransferActionRequest request) {
        requireLocal();
        DutyTransferTask task = requireTask(new LambdaQueryWrapper<DutyTransferTask>()
                .eq(DutyTransferTask::getOrgId, currentOrg()).eq(DutyTransferTask::getTaskId, taskId));
        String action = request.action().strip().toUpperCase();
        String status = task.getStatus();
        String next = status;
        String permission = WORK;
        String logAction = action;
        switch (action) {
            case "APPROVE" -> { permission = APPROVE; requireState("PENDING_APPROVAL".equals(status)); requireNotRequester(task); next = "ASSIGNED"; task.setApprovalOpinion(StringUtils.hasText(request.remark()) ? request.remark().strip() : "审批通过"); }
            case "RETURN" -> {
                if ("RESOLVED".equals(status)) {
                    // 已办结但客户不满意时退回重办：回到办理中，必须写明退回原因
                    permission = DISPATCH;
                    task.setApprovalOpinion(required(request.remark(), "退回重办原因"));
                    next = "IN_PROGRESS";
                } else {
                    permission = APPROVE; requireState("PENDING_APPROVAL".equals(status)); requireNotRequester(task);
                    next = "RETURNED"; task.setApprovalOpinion(required(request.remark(), "退回原因"));
                }
            }
            case "RESUBMIT" -> {
                permission = DISPATCH; requireState("RETURNED".equals(status)); requireRequester(task);
                next = "PENDING_APPROVAL"; task.setApprovalOpinion("");
                // 退回后可按审批意见修正内容与承办人再提交；主题/描述显式传空时拒绝，避免被静默忽略
                if (request.title() != null && !StringUtils.hasText(request.title())) {
                    throw new ServiceException("任务主题不能为空");
                }
                if (request.description() != null && !StringUtils.hasText(request.description())) {
                    throw new ServiceException("任务描述不能为空");
                }
                // 优先级与截止时间先校验后落值
                if (StringUtils.hasText(request.priority()) && !PRIORITIES.contains(request.priority())) {
                    throw new ServiceException("优先级无效");
                }
                if (request.dueAt() != null
                        && !request.dueAt().isAfter(LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")))) {
                    throw new ServiceException("截止时间必须晚于当前时间");
                }
                if (StringUtils.hasText(request.title())) task.setTitle(request.title().strip());
                if (StringUtils.hasText(request.description())) task.setDescription(request.description().strip());
                if (StringUtils.hasText(request.priority())) task.setPriority(request.priority());
                if (request.dueAt() != null) task.setDueAt(request.dueAt());
                if (request.assigneeId() != null) {
                    var person = taskMapper.selectCandidates(currentOrg()).stream()
                            .filter(c -> c.userId().equals(request.assigneeId())).findFirst()
                            .orElseThrow(() -> new ServiceException("请选择有办理权限的启用人员"));
                    task.setAssigneeId(person.userId()); task.setAssigneeName(person.nickName());
                }
            }
            case "CANCEL" -> {
                // 发起人可取消自己尚未闭环的任务；有审批权限的人员也可代为取消
                requireState(Set.of("PENDING_APPROVAL", "RETURNED", "ASSIGNED", "IN_PROGRESS").contains(status));
                boolean requester = task.getCreateBy() != null && task.getCreateBy().equals(userId());
                if (!requester && !hasAuthority(APPROVE)) {
                    throw new AccessDeniedException("仅任务发起人或拥有审批权限的人员可取消");
                }
                permission = null;
                next = "CANCELLED";
            }
            case "START" -> { requireAssignee(task); requireState("ASSIGNED".equals(status)); next = "IN_PROGRESS"; }
            case "PROGRESS" -> { requireAssignee(task); requireState(Set.of("ASSIGNED", "IN_PROGRESS").contains(status)); required(request.remark(), "进展说明"); next = "IN_PROGRESS"; }
            case "REASSIGN" -> {
                permission = DISPATCH; requireState(Set.of("ASSIGNED", "IN_PROGRESS").contains(status));
                if (request.assigneeId() == null) throw new ServiceException("请选择承办人");
                var person = taskMapper.selectCandidates(currentOrg()).stream().filter(c -> c.userId().equals(request.assigneeId())).findFirst().orElseThrow(() -> new ServiceException("请选择有办理权限的启用人员"));
                task.setAssigneeId(person.userId()); task.setAssigneeName(person.nickName());
            }
            case "RESOLVE" -> { requireAssignee(task); requireState(Set.of("ASSIGNED", "IN_PROGRESS").contains(status)); task.setResolution(required(request.resolution(), "处理结果")); next = "RESOLVED"; }
            case "CLOSE" -> { permission = DISPATCH; requireState("RESOLVED".equals(status)); if (request.satisfaction() == null || request.satisfaction() < 1 || request.satisfaction() > 5) throw new ServiceException("满意度请选择1至5分"); task.setCustomerFeedback(StringUtils.hasText(request.customerFeedback()) ? request.customerFeedback().strip() : "已回访确认"); task.setSatisfaction(request.satisfaction()); next = "CLOSED"; }
            default -> throw new ServiceException("不支持的转办操作");
        }
        if (permission != null) requirePermission(permission);
        task.setStatus(next); task.setVersion(task.getVersion() + 1);
        boolean updated = taskMapper.update(task, new LambdaUpdateWrapper<DutyTransferTask>()
                .eq(DutyTransferTask::getTaskId, taskId).eq(DutyTransferTask::getOrgId, currentOrg())
                .eq(DutyTransferTask::getVersion, request.version())) > 0;
        if (!updated) throw new ServiceException("任务已被其他用户更新，请刷新后重试");
        String actionRemark = StringUtils.hasText(request.remark())
                ? request.remark().strip() : defaultActionRemark(logAction, next, task);
        append(task, logAction, actionRemark, status, next);
        writeTransferApproval(task, logAction, status, next, actionRemark);
        if (approvalEngineService != null) {
            try {
                if ("RESUBMIT".equals(logAction)) {
                    startApprovalEngine(task);
                } else if ("PENDING_APPROVAL".equals(status)
                        && Set.of("APPROVE", "RETURN", "CANCEL").contains(logAction)) {
                    approvalEngineService.cancelByBiz("DUTY_TRANSFER", taskId, actionRemark);
                }
            } catch (RuntimeException ex) {
                log.warn("转接咨诉同步统一审批实例失败：taskId={}, action={}", taskId, logAction, ex);
            }
        }
        syncTransferRecord(task, logAction, next, actionRemark);
        if ("RESUBMIT".equals(logAction)) {
            recordService.syncContentFromExternalSource(task.getOrgId(), task.getRecordId(),
                    "TRANSFER", task.getTaskId(), task.getTitle(), task.getDescription(),
                    userId(), "转接咨诉修正重提", "关联转接咨诉 " + task.getTaskNo() + " 更新事项内容");
        }
        notifyTransferByAction(task, logAction, next, actionRemark);
        return detail(taskId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalDecision(Long orgId, Long taskId, String decision, Long operatorId, String remark) {
        if (taskId == null || !StringUtils.hasText(decision)) {
            return;
        }
        DutyTransferTask task = taskMapper.selectById(taskId);
        if (task == null || (orgId != null && !Objects.equals(task.getOrgId(), orgId))
                || !"PENDING_APPROVAL".equals(task.getStatus())) {
            return;
        }
        String status = task.getStatus();
        String logAction = decision.strip().toUpperCase();
        String next;
        switch (logAction) {
            case "APPROVE" -> {
                next = "ASSIGNED";
                task.setApprovalOpinion(StringUtils.hasText(remark) ? remark.strip() : "审批通过");
            }
            case "RETURN" -> {
                next = "RETURNED";
                task.setApprovalOpinion(StringUtils.hasText(remark) ? remark.strip() : "审批退回");
            }
            case "CANCEL" -> next = "CANCELLED";
            default -> {
                return;
            }
        }
        int expectedVersion = task.getVersion() == null ? 0 : task.getVersion();
        task.setStatus(next);
        task.setVersion(expectedVersion + 1);
        boolean updated = taskMapper.update(task, new LambdaUpdateWrapper<DutyTransferTask>()
                .eq(DutyTransferTask::getTaskId, taskId)
                .eq(DutyTransferTask::getOrgId, task.getOrgId())
                .eq(DutyTransferTask::getVersion, expectedVersion)) > 0;
        if (!updated) {
            throw new ServiceException("任务已被其他用户更新，请刷新后重试");
        }
        String actionRemark = StringUtils.hasText(remark)
                ? remark.strip() : defaultActionRemark(logAction, next, task);
        append(task, logAction, actionRemark, status, next);
        syncTransferRecord(task, logAction, next, actionRemark);
        notifyTransferByAction(task, logAction, next, actionRemark);
    }

    /** 转接咨诉全生命周期状态与承办人实时同步回信息记录总账本。 */
    private void syncTransferRecord(DutyTransferTask task, String action, String nextStatus, String actionRemark) {
        String targetRecordStatus = switch (nextStatus) {
            case "PENDING_APPROVAL", "ASSIGNED" -> "PENDING";
            case "IN_PROGRESS", "RETURNED" -> "PROCESSING";
            case "RESOLVED" -> "PENDING_REVIEW";
            case "CLOSED", "CANCELLED" -> "COMPLETED";
            default -> null;
        };
        String processResult = switch (action) {
            case "RESOLVE" -> task.getResolution();
            case "CLOSE" -> "转接咨诉已办结：" + task.getCustomerFeedback();
            case "CANCEL" -> "转接咨诉已取消：" + actionRemark;
            default -> null;
        };
        LocalDateTime completedAt = Set.of("CLOSED", "CANCELLED").contains(nextStatus)
                ? LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")) : null;
        recordService.syncFromExternalSource(task.getOrgId(), task.getRecordId(),
                "TRANSFER", task.getTaskId(), targetRecordStatus,
                task.getAssigneeId(), task.getAssigneeName(),
                processResult, completedAt, userId(),
                "转接咨诉联动", "关联转接咨诉 " + task.getTaskNo() + "：" + actionRemark);
    }

    /** 流转默认备注：按动作生成可读中文，禁止把状态枚举直接落库。 */
    private String defaultActionRemark(String action, String to, DutyTransferTask task) {
        return switch (action) {
            case "APPROVE" -> "审批通过，派单给 " + task.getAssigneeName();
            case "RETURN" -> "IN_PROGRESS".equals(to) ? "退回重办" : "审批退回";
            case "RESUBMIT" -> "修正后重新提交审批";
            case "START" -> "开始办理";
            case "PROGRESS" -> "更新办理进展";
            case "REASSIGN" -> "改派给 " + task.getAssigneeName();
            case "RESOLVE" -> "提交处理结果";
            case "CLOSE" -> "完成回访并办结";
            case "CANCEL" -> "取消转办任务";
            default -> "状态更新";
        };
    }

    /**
     * 转接咨诉统一审批留痕（bizType = DUTY_TRANSFER）。
     *
     * @param task    任务
     * @param action  动作
     * @param from    动作前状态
     * @param to      动作后状态
     * @param remark  意见/说明
     */
    private void startApprovalEngine(DutyTransferTask task) {
        if (approvalEngineService == null || task == null || task.getTaskId() == null) {
            return;
        }
        try {
            approvalEngineService.startInstance(com.jtzn.emergency.common.approval.ApprovalStartCommand.builder()
                    .orgId(task.getOrgId())
                    .bizType("DUTY_TRANSFER")
                    .bizId(task.getTaskId())
                    .bizNo(task.getTaskNo())
                    .bizTitle(task.getTitle())
                    .routePath("/duty/communications?tab=TRANSFER")
                    .applicantId(userId())
                    .applicantName(bizScope.userName())
                    .build());
        } catch (RuntimeException ex) {
            log.warn("转接咨诉启动统一审批实例失败：taskId={}", task.getTaskId(), ex);
        }
    }

    private void writeTransferApproval(DutyTransferTask task, String action, String from, String to, String remark) {
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(task.getOrgId())
                .bizType("DUTY_TRANSFER")
                .bizId(task.getTaskId())
                .bizNo(task.getTaskNo())
                .bizTitle(task.getTitle())
                .fromStatus(from)
                .toStatus(to)
                .operatorId(userId())
                .operatorName(bizScope.userName())
                .remark(remark)
                .build();
        switch (action) {
            case "CREATE", "RESUBMIT" -> approvalPort.submit(cmd);
            case "APPROVE", "CLOSE" -> approvalPort.approve(cmd);
            case "RETURN" -> approvalPort.reject(cmd);
            case "CANCEL" -> approvalPort.cancel(cmd);
            default -> {
                // START / PROGRESS / REASSIGN / RESOLVE 为过程动作，不写审批记录
            }
        }
    }

    /**
     * 按动作把站内信投递到该收的人：审批通过/退回→发起人，派单与改派→承办人。
     *
     * @param task   任务
     * @param action 动作
     * @param to     动作后状态
     * @param remark 说明
     */
    private void notifyTransferByAction(DutyTransferTask task, String action, String to, String remark) {
        String text = switch (action) {
            case "APPROVE" -> "审批通过，已派单给 " + task.getAssigneeName();
            case "RETURN" -> "被退回：" + remark;
            case "REASSIGN" -> "已改派给你，请及时办理";
            case "RESUBMIT" -> "已重新提交审批，请审批";
            case "CANCEL" -> "任务已取消：" + remark;
            case "CLOSE" -> "已办结，满意度 " + task.getSatisfaction() + " 分";
            default -> null;
        };
        if (text == null) {
            return;
        }
        java.util.List<Long> receivers;
        if ("APPROVE".equals(action) || "REASSIGN".equals(action)) {
            receivers = task.getAssigneeId() == null ? java.util.List.of() : java.util.List.of(task.getAssigneeId());
        } else if ("RETURN".equals(action)) {
            // 退回重办通知承办人；审批退回通知发起人
            Long target = "IN_PROGRESS".equals(to) ? task.getAssigneeId() : task.getCreateBy();
            receivers = target == null ? java.util.List.of() : java.util.List.of(target);
        } else if ("RESUBMIT".equals(action)) {
            receivers = noticeService.receiversByPermission(task.getOrgId(), APPROVE);
        } else {
            receivers = task.getCreateBy() == null ? java.util.List.of() : java.util.List.of(task.getCreateBy());
        }
        notifyTransferFlow(task, text, to, receivers, false);
    }

    /**
     * 转接咨诉流转站内信，失败不影响主流程。
     *
     * @param task        任务
     * @param action      动作描述
     * @param status      当前状态
     * @param receivers   接收人
     * @param excludeSelf 是否排除当前操作人
     */
    private void notifyTransferFlow(DutyTransferTask task, String action, String status,
                                    java.util.List<Long> receivers, boolean excludeSelf) {
        if (receivers == null || receivers.isEmpty()) {
            return;
        }
        java.util.Set<Long> targets = new java.util.LinkedHashSet<>(receivers);
        if (excludeSelf) {
            targets.remove(userId());
        }
        targets.remove(null);
        if (targets.isEmpty()) {
            return;
        }
        try {
            java.util.Map<String, String> vars = new java.util.LinkedHashMap<>();
            vars.put("orgName", bizScope.orgName(task.getOrgId()));
            vars.put("taskTitle", task.getTitle());
            vars.put("taskNo", task.getTaskNo());
            vars.put("action", action);
            vars.put("dueAt", task.getDueAt() == null ? "—"
                    : task.getDueAt().format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm")));
            String title = templateService.title(task.getOrgId(), "TRANSFER_WORKFLOW", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("TRANSFER_WORKFLOW")
                    .orgId(task.getOrgId())
                    .bizType("DUTY_TRANSFER")
                    .bizId(task.getTaskId())
                    .bizPath("/duty/communications?tab=TRANSFER")
                    .title(title)
                    .content(templateService.content(task.getOrgId(), "TRANSFER_WORKFLOW", vars))
                    .dedupKey("TRANSFER_FLOW:" + task.getTaskId() + ":" + status + ":v" + task.getVersion())
                    .receiverIds(new java.util.ArrayList<>(targets))
                    .build());
        } catch (RuntimeException ex) {
            log.warn("转接咨诉通知失败：taskId={}", task.getTaskId(), ex);
        }
    }

    private void requireAssignee(DutyTransferTask task) { if (task.getAssigneeId() == null || !task.getAssigneeId().equals(userId())) throw new AccessDeniedException("仅承办人可办理此任务"); }
    private void requireRequester(DutyTransferTask task) { if (task.getCreateBy() == null || !task.getCreateBy().equals(userId())) throw new AccessDeniedException("仅任务发起人可执行此操作"); }
    private void requireNotRequester(DutyTransferTask task) { /* 允许自审：有审批权限即可办理 */ }
    private void append(DutyTransferTask task, String action, String remark, String fromStatus, String toStatus) {
        SysUser actor = userMapper.selectById(userId());
        DutyTransferLog log = new DutyTransferLog(); log.setOrgId(task.getOrgId()); log.setTaskId(task.getTaskId());
        log.setAction(action); log.setActorName(actor == null ? "未知用户" : actor.getNickName()); log.setRemark(remark);
        log.setFromStatus(fromStatus); log.setToStatus(toStatus); logMapper.insert(log);
    }
    private DutyTransferTask requireTask(LambdaQueryWrapper<DutyTransferTask> query) { var task = taskMapper.selectOne(query); if (task == null) throw new ServiceException("转办任务不存在或不在当前范围"); return task; }
    private Set<Long> readableOrgs() { return new LinkedHashSet<>(bizScope.readableOrgIds()); }
    private void requireLocal() { bizScope.assertLocalWrite(); }
    private void requirePermission(String permission) { bizScope.requirePermission(permission); }
    private boolean hasAuthority(String permission) { return bizScope.hasPermission(permission); }
    private Long currentOrg() { return bizScope.currentOrgId(); }
    private Long userId() { return bizScope.userId(); }
    private static String required(String value,String label) { if (!StringUtils.hasText(value)) throw new ServiceException("请填写"+label); return value.strip(); }
    private static void requireState(boolean allowed) { if (!allowed) throw new ServiceException("当前任务状态不可执行此操作"); }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long taskId) {
        requireLocal();
        DutyTransferTask task = requireTask(new LambdaQueryWrapper<DutyTransferTask>()
                .eq(DutyTransferTask::getOrgId, currentOrg())
                .eq(DutyTransferTask::getTaskId, taskId)
                .last("FOR UPDATE"));
        if (!Set.of("PENDING_APPROVAL", "RETURNED", "CANCELLED").contains(task.getStatus())) {
            throw new ServiceException("仅待审批、已退回或已撤回的转接任务可删除");
        }
        if (handoverItemMapper != null) {
            long refCount = handoverItemMapper.selectCount(new LambdaQueryWrapper<DutyHandoverItem>()
                    .eq(DutyHandoverItem::getSource, "TRANSFER")
                    .eq(DutyHandoverItem::getSourceRefId, taskId));
            if (refCount > 0) {
                throw new ServiceException("该转接任务已被交接班引用，不能删除");
            }
            if (task.getRecordId() != null) {
                long recRefCount = handoverItemMapper.selectCount(new LambdaQueryWrapper<DutyHandoverItem>()
                        .eq(DutyHandoverItem::getRecordId, task.getRecordId()));
                if (recRefCount > 0) {
                    throw new ServiceException("该转接任务已被交接班引用，不能删除");
                }
            }
        }
        if (task.getRecordId() != null && dutyRecordMapper != null) {
            DutyRecord mirror = dutyRecordMapper.selectById(task.getRecordId());
            if (mirror != null && "TRANSFER".equals(mirror.getSource())) {
                if (dutyRecordLogMapper != null) {
                    dutyRecordLogMapper.delete(new LambdaQueryWrapper<DutyRecordLog>()
                            .eq(DutyRecordLog::getRecordId, mirror.getRecordId()));
                }
                dutyRecordMapper.deleteById(mirror.getRecordId());
            }
        }
        if (task.getCallId() != null && task.getRecordId() != null && callMapper != null) {
            DutyCall call = callMapper.selectById(task.getCallId());
            if (call != null && Objects.equals(call.getRecordId(), task.getRecordId())) {
                callMapper.update(null, new LambdaUpdateWrapper<DutyCall>()
                        .eq(DutyCall::getCallId, call.getCallId())
                        .set(DutyCall::getRecordId, null));
            }
        }
        logMapper.delete(new LambdaQueryWrapper<DutyTransferLog>()
                .eq(DutyTransferLog::getTaskId, taskId));
        if (approvalEngineService != null) {
            approvalEngineService.cancelByBiz("DUTY_TRANSFER", taskId, "删除转接任务");
        }
        taskMapper.deleteById(taskId);
        if (operationLogRecorder != null) {
            operationLogRecorder.record("通信受理", "删除", "转接任务", String.valueOf(taskId),
                    "删除转接任务：" + (task.getTaskNo() == null ? "" : task.getTaskNo() + " ")
                            + (task.getTitle() == null ? "" : task.getTitle()));
        }
    }
}

