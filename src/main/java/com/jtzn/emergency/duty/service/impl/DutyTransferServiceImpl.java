package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyCall;
import com.jtzn.emergency.duty.entity.DutyTransferLog;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.mapper.DutyCallMapper;
import com.jtzn.emergency.duty.mapper.DutyTransferLogMapper;
import com.jtzn.emergency.duty.mapper.DutyTransferTaskMapper;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyTransferActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyTransferCreateRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyTransferVO;
import com.jtzn.emergency.duty.service.DutyTransferService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DutyTransferServiceImpl implements DutyTransferService {
    private static final Set<String> TYPES = Set.of("CONSULTATION", "COORDINATION", "TRANSFER");
    private static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH", "URGENT");
    private static final String DISPATCH = "emg:duty:transfer:dispatch";
    private static final String APPROVE = "emg:duty:transfer:approve";
    private static final String WORK = "emg:duty:transfer:work";
    private final DutyTransferTaskMapper taskMapper;
    private final DutyTransferLogMapper logMapper;
    private final DutyCallMapper callMapper;
    private final SysUserMapper userMapper;
    private final OrgScopeService orgScopeService;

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
                    .eq(DutyCall::getOrgId, currentOrg()).eq(DutyCall::getCallId, request.callId()));
            if (linkedCall == null) throw new ServiceException("关联来电不存在或不在当前机构");
            task.setRecordId(linkedCall.getRecordId()); task.setChannel(linkedCall.getChannel());
        }
        task.setTaskNo("ZB-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase());
        task.setTaskType(request.taskType()); task.setTitle(request.title().strip());
        task.setDescription(request.description().strip()); task.setPriority(request.priority());
        task.setDueAt(request.dueAt()); task.setAssigneeId(candidate.userId()); task.setAssigneeName(candidate.nickName());
        task.setStatus("PENDING_APPROVAL"); task.setVersion(0);
        taskMapper.insert(task);
        append(task, "CREATE", "已创建并提交审批", null, task.getStatus());
        if (linkedCall != null) {
            // 一键转接咨诉：同一通电话标记为已受理，避免仍挂在「待登记」里重复提醒
            linkedCall.setCallStatus("REGISTERED");
            linkedCall.setReceiverId(userId());
            callMapper.updateById(linkedCall);
        }
        return detail(task.getTaskId());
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
            case "APPROVE" -> { permission = APPROVE; requireState("PENDING_APPROVAL".equals(status)); requireNotRequester(task); next = "ASSIGNED"; task.setApprovalOpinion(required(request.remark(), "审批意见")); }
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
                // 退回后可按审批意见修正内容与承办人再提交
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
            case "PROGRESS" -> { requireAssignee(task); requireState("IN_PROGRESS".equals(status)); required(request.remark(), "进展说明"); }
            case "REASSIGN" -> {
                permission = DISPATCH; requireState(Set.of("ASSIGNED", "IN_PROGRESS").contains(status));
                if (request.assigneeId() == null) throw new ServiceException("请选择承办人");
                var person = taskMapper.selectCandidates(currentOrg()).stream().filter(c -> c.userId().equals(request.assigneeId())).findFirst().orElseThrow(() -> new ServiceException("请选择有办理权限的启用人员"));
                task.setAssigneeId(person.userId()); task.setAssigneeName(person.nickName());
            }
            case "RESOLVE" -> { requireAssignee(task); requireState("IN_PROGRESS".equals(status)); task.setResolution(required(request.resolution(), "处理结果")); next = "RESOLVED"; }
            case "CLOSE" -> { permission = DISPATCH; requireState("RESOLVED".equals(status)); if (request.satisfaction() == null || request.satisfaction() < 1 || request.satisfaction() > 5) throw new ServiceException("满意度请选择1至5分"); task.setCustomerFeedback(required(request.customerFeedback(), "客户反馈")); task.setSatisfaction(request.satisfaction()); next = "CLOSED"; }
            default -> throw new ServiceException("不支持的转办操作");
        }
        if (permission != null) requirePermission(permission);
        task.setStatus(next); task.setVersion(task.getVersion() + 1);
        boolean updated = taskMapper.update(task, new LambdaUpdateWrapper<DutyTransferTask>()
                .eq(DutyTransferTask::getTaskId, taskId).eq(DutyTransferTask::getOrgId, currentOrg())
                .eq(DutyTransferTask::getVersion, request.version())) > 0;
        if (!updated) throw new ServiceException("任务已被其他用户更新，请刷新后重试");
        append(task, logAction, StringUtils.hasText(request.remark()) ? request.remark().strip() : status + " → " + next, status, next);
        return detail(taskId);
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
    private Set<Long> readableOrgs() { Long org=currentOrg(); if (!SecurityUtils.getCurrentIncludeChildren().orElse(false)) return Set.of(org); Set<Long> ids=orgScopeService.getOrgAndDescendantIds(org); return ids.isEmpty()?Set.of(org):ids; }
    private void requireLocal() { if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) throw new AccessDeniedException("含下级监管视图只读"); }
    private void requirePermission(String permission) { var auth=SecurityContextHolder.getContext().getAuthentication(); if (auth==null || auth.getAuthorities().stream().noneMatch(a->permission.equals(a.getAuthority()))) throw new AccessDeniedException("当前角色没有该项操作权限"); }
    private boolean hasAuthority(String permission) { var auth=SecurityContextHolder.getContext().getAuthentication(); return auth!=null && auth.getAuthorities().stream().anyMatch(a->permission.equals(a.getAuthority())); }
    private Long currentOrg() { return SecurityUtils.getCurrentOrgId().orElseThrow(()->new AccessDeniedException("当前机构信息缺失")); }
    private Long userId() { return SecurityUtils.getCurrentUserId().orElseThrow(()->new AccessDeniedException("登录已失效")); }
    private static String required(String value,String label) { if (!StringUtils.hasText(value)) throw new ServiceException("请填写"+label); return value.strip(); }
    private static void requireState(boolean allowed) { if (!allowed) throw new ServiceException("当前任务状态不可执行此操作"); }
}

