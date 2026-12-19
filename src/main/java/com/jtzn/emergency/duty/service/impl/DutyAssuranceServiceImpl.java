package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.common.file.AttachmentSecurityPolicy;
import com.jtzn.emergency.common.file.FileStorageService;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyAssuranceAttachment;
import com.jtzn.emergency.duty.entity.DutyAssuranceLog;
import com.jtzn.emergency.duty.entity.DutyAssuranceTask;
import com.jtzn.emergency.duty.entity.DutyHandoverItem;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.entity.DutyRecordLog;
import com.jtzn.emergency.duty.mapper.DutyAssuranceAttachmentMapper;
import com.jtzn.emergency.duty.mapper.DutyAssuranceLogMapper;
import com.jtzn.emergency.duty.mapper.DutyAssuranceTaskMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverItemMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordLogMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceCreateRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceUpdateRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordSourceCommand;
import com.jtzn.emergency.duty.pojo.response.dutyAssurance.DutyAssuranceVO;
import com.jtzn.emergency.duty.service.DutyAssuranceService;
import com.jtzn.emergency.duty.service.DutyRecordService;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalEngineService;
import com.jtzn.emergency.common.approval.ApprovalInstance;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.approval.ApprovalStartCommand;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.sequence.BizNoGenerator;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.log.OperationLogRecorder;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.pojo.response.UserOption;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 保障任务服务实现：创建、分配、办理、验收、退回与附件。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class DutyAssuranceServiceImpl implements DutyAssuranceService {

    private static final Set<String> STATUSES = Set.of(
            "ASSIGNED", "IN_PROGRESS", "PENDING_ACCEPT", "RETURNED", "COMPLETED", "CANCELLED");
    private static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH", "URGENT");
    private static final Set<String> OPEN_STATUSES = Set.of("ASSIGNED", "IN_PROGRESS", "RETURNED");
    private static final String LIST = "emg:duty:assurance:list";
    private static final String CREATE = "emg:duty:assurance:create";
    private static final String ASSIGN = "emg:duty:assurance:assign";
    private static final String WORK = "emg:duty:assurance:work";
    private static final String ACCEPT = "emg:duty:assurance:accept";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final BizScope bizScope;
    private final DutyAssuranceTaskMapper taskMapper;
    private final DutyAssuranceLogMapper logMapper;
    private final DutyAssuranceAttachmentMapper attachmentMapper;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final OrgScopeService orgScopeService;
    private final BizNoGenerator bizNoGenerator;
    private final NoticeService noticeService;
    private final CommonTemplateService templateService;
    private final ApprovalPort approvalPort;

    @Autowired(required = false)
    private ApprovalEngineService approvalEngineService;
    private final FileStorageService fileStorageService;

    @Autowired(required = false)
    private DutyRecordService recordService;

    @Autowired(required = false)
    private DutyRecordMapper dutyRecordMapper;

    @Autowired(required = false)
    private DutyRecordLogMapper dutyRecordLogMapper;

    @Autowired(required = false)
    private DutyHandoverItemMapper handoverItemMapper;

    @Autowired(required = false)
    private NamedParameterJdbcTemplate jdbc;

    @Autowired(required = false)
    private OperationLogRecorder operationLogRecorder;

    @Value("${emergency.file.upload-dir:./uploads}")
    private String uploadDir;

    /** 值守通用附件单文件大小上限，默认 10MB，可由配置覆盖 */
    @Value("${emergency.file.duty-max-bytes:10485760}")
    private long maxAttachmentBytes;

    @Override
    public PageResult<DutyAssuranceTask> list(String status, String keyword, boolean mine, boolean todo,
                                              int page, int size) {
        Long userId = userId();
        if (StringUtils.hasText(status) && !STATUSES.contains(status)) {
            throw new ServiceException("未知的任务状态");
        }
        if (keyword != null && keyword.length() > 100) {
            throw new ServiceException("关键词不能超过100字");
        }
        LambdaQueryWrapper<DutyAssuranceTask> query = new LambdaQueryWrapper<DutyAssuranceTask>()
                .in(DutyAssuranceTask::getOrgId, readableOrgs())
                .eq(StringUtils.hasText(status), DutyAssuranceTask::getStatus, status)
                .eq(mine, DutyAssuranceTask::getOwnerId, userId);
        if (todo) {
            query.eq(DutyAssuranceTask::getOwnerId, userId).in(DutyAssuranceTask::getStatus, OPEN_STATUSES);
        }
        if (StringUtils.hasText(keyword)) {
            query.apply("(INSTR(task_no,{0})>0 OR INSTR(title,{0})>0 OR INSTR(description,{0})>0)",
                    keyword.strip());
        }
        query.orderByAsc(DutyAssuranceTask::getDueAt).orderByDesc(DutyAssuranceTask::getTaskId);
        return PageResult.of(taskMapper.selectPage(
                new Page<>(Math.max(1, page), Math.max(1, Math.min(size, 100))), query));
    }

    @Override
    public Map<String, Long> summary(String keyword, boolean mine) {
        if (keyword != null && keyword.length() > 100) {
            throw new ServiceException("关键词不能超过100字");
        }
        Long userId = userId();
        Set<Long> orgs = readableOrgs();
        // 待办口径与 list(todo=true) 完全一致：当前登录人名下 ASSIGNED/IN_PROGRESS/RETURNED
        long todo = taskMapper.selectCount(summaryBase(orgs, keyword, false, userId)
                .eq(DutyAssuranceTask::getOwnerId, userId)
                .in(DutyAssuranceTask::getStatus, OPEN_STATUSES));
        long accept = taskMapper.selectCount(summaryBase(orgs, keyword, mine, userId)
                .eq(DutyAssuranceTask::getStatus, "PENDING_ACCEPT"));
        long completed = taskMapper.selectCount(summaryBase(orgs, keyword, mine, userId)
                .eq(DutyAssuranceTask::getStatus, "COMPLETED"));
        return Map.of("todo", todo, "accept", accept, "completed", completed);
    }

    private LambdaQueryWrapper<DutyAssuranceTask> summaryBase(Set<Long> orgs, String keyword, boolean mine, Long userId) {
        LambdaQueryWrapper<DutyAssuranceTask> query = new LambdaQueryWrapper<DutyAssuranceTask>()
                .in(DutyAssuranceTask::getOrgId, orgs)
                .eq(mine, DutyAssuranceTask::getOwnerId, userId);
        if (StringUtils.hasText(keyword)) {
            query.apply("(INSTR(task_no,{0})>0 OR INSTR(title,{0})>0 OR INSTR(description,{0})>0)",
                    keyword.strip());
        }
        return query;
    }

    @Override
    public DutyAssuranceVO detail(Long taskId) {
        DutyAssuranceTask task = requireTask(taskId);
        List<DutyAssuranceLog> logs = logMapper.selectList(new LambdaQueryWrapper<DutyAssuranceLog>()
                .eq(DutyAssuranceLog::getTaskId, taskId)
                .orderByAsc(DutyAssuranceLog::getLogId));
        List<DutyAssuranceAttachment> attachments = attachmentMapper.selectList(
                new LambdaQueryWrapper<DutyAssuranceAttachment>()
                        .eq(DutyAssuranceAttachment::getTaskId, taskId)
                        .orderByAsc(DutyAssuranceAttachment::getAttachmentId));
        return new DutyAssuranceVO(task, logs, attachments);
    }

    @Override
    public List<UserOption> candidates() {
        return taskMapper.selectCandidates(currentOrg());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyAssuranceVO create(DutyAssuranceCreateRequest request) {
        requirePermission(CREATE);
        return doCreate(request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyAssuranceVO createForEvalImprovement(DutyAssuranceCreateRequest request) {
        // 评估转办走内部通道：调用方已校验 eval:task:confirm，不再要求保障模块建单权
        return doCreate(request);
    }

    private DutyAssuranceVO doCreate(DutyAssuranceCreateRequest request) {
        requireLocal();
        if (request.getDueAt() == null) {
            throw new ServiceException("请选择完成时限");
        }
        if (request.getStartAt() != null && request.getStartAt().isAfter(request.getDueAt())) {
            throw new ServiceException("计划开始时间不能晚于完成时限");
        }
        String priority = StringUtils.hasText(request.getPriority()) ? request.getPriority() : "NORMAL";
        if (!PRIORITIES.contains(priority)) {
            throw new ServiceException("优先级无效");
        }
        SysUser owner = requireOwner(request.getOwnerId(), currentOrg());
        DutyAssuranceTask task = new DutyAssuranceTask();
        task.setOrgId(currentOrg());
        task.setTaskNo(nextTaskNo());
        task.setCategory(request.getCategory().trim());
        task.setTitle(request.getTitle().trim());
        task.setDescription(StringUtils.hasText(request.getDescription()) ? request.getDescription().strip() : null);
        task.setPriority(priority);
        task.setOwnerId(owner.getUserId());
        task.setOwnerName(owner.getNickName());
        task.setStartAt(request.getStartAt());
        task.setDueAt(request.getDueAt());
        task.setStatus("ASSIGNED");
        task.setProgress(0);
        taskMapper.insert(task);
        append(task, "CREATE", "创建并分配给 " + owner.getNickName(), null, "ASSIGNED");
        createAssuranceRecord(task);
        notifyAssurance(task, "已指派给你", owner.getUserId());
        return detail(task.getTaskId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyAssuranceVO update(Long taskId, DutyAssuranceUpdateRequest request) {
        requireLocal();
        if (!hasPermission(CREATE) && !hasPermission(ASSIGN)) {
            throw new AccessDeniedException("当前角色没有编辑任务的权限");
        }
        DutyAssuranceTask task = requireTaskForUpdate(taskId);
        if (!Set.of("ASSIGNED", "RETURNED").contains(task.getStatus())) {
            throw new ServiceException("仅待办理或已退回的任务支持编辑");
        }
        if (request.getDueAt() == null) {
            throw new ServiceException("请选择完成时限");
        }
        if (request.getStartAt() != null && request.getStartAt().isAfter(request.getDueAt())) {
            throw new ServiceException("计划开始时间不能晚于完成时限");
        }
        String priority = StringUtils.hasText(request.getPriority()) ? request.getPriority() : "NORMAL";
        if (!PRIORITIES.contains(priority)) {
            throw new ServiceException("优先级无效");
        }
        task.setCategory(request.getCategory().trim());
        task.setTitle(request.getTitle().trim());
        task.setDescription(StringUtils.hasText(request.getDescription()) ? request.getDescription().strip() : null);
        task.setPriority(priority);
        task.setStartAt(request.getStartAt());
        task.setDueAt(request.getDueAt());
        taskMapper.updateById(task);
        append(task, "EDIT", "编辑任务信息", task.getStatus(), task.getStatus());
        if (recordService != null) {
            recordService.syncContentFromExternalSource(task.getOrgId(), null,
                    "ASSURANCE", task.getTaskId(), task.getTitle(),
                    StringUtils.hasText(task.getDescription()) ? task.getDescription() : task.getTitle(),
                    userId(), "保障任务编辑同步", "关联保障任务 " + task.getTaskNo() + " 更新任务信息");
        }
        return detail(taskId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyAssuranceVO assign(Long taskId, DutyAssuranceAssignRequest request) {
        requirePermission(ASSIGN);
        requireLocal();
        DutyAssuranceTask task = requireTaskForUpdate(taskId);
        if (!OPEN_STATUSES.contains(task.getStatus())) {
            throw new ServiceException("已办结或已取消的任务不能重新分配");
        }
        SysUser owner = requireOwner(request.getOwnerId(), task.getOrgId());
        String from = task.getStatus();
        task.setOwnerId(owner.getUserId());
        task.setOwnerName(owner.getNickName());
        taskMapper.updateById(task);
        String assignRemark = StringUtils.hasText(request.getRemark())
                ? request.getRemark().strip() : "重新分配给 " + owner.getNickName();
        append(task, "ASSIGN", assignRemark, from, from);
        syncAssuranceRecord(task, "ASSIGN", task.getStatus(), assignRemark);
        notifyAssurance(task, "已重新分配给你", owner.getUserId());
        return detail(taskId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyAssuranceVO act(Long taskId, DutyAssuranceActionRequest request) {
        requireLocal();
        DutyAssuranceTask task = requireTaskForUpdate(taskId);
        String action = request.getAction();
        String from = task.getStatus();
        String to = from;
        String remark = StringUtils.hasText(request.getRemark()) ? request.getRemark().strip() : null;
        switch (action) {
            case "START" -> {
                requirePermission(WORK);
                requireOwner(task);
                requireState(Set.of("ASSIGNED", "RETURNED").contains(from));
                to = "IN_PROGRESS";
                if (task.getStartAt() == null) {
                    task.setStartAt(LocalDateTime.now(BUSINESS_ZONE));
                }
                if (remark == null) {
                    remark = "开始办理";
                }
            }
            case "PROGRESS" -> {
                requirePermission(WORK);
                requireOwner(task);
                // 退回后允许直接填报整改进度并自动转入办理中，不再强制先点「开始办理」
                requireState(Set.of("IN_PROGRESS", "RETURNED").contains(from));
                int current = task.getProgress() == null ? 0 : task.getProgress();
                int progress = request.getProgress() == null ? current : request.getProgress();
                if (progress > 99) {
                    throw new ServiceException("进度达到 100% 请直接提交验收");
                }
                if (progress < 0) {
                    throw new ServiceException("进度请填写 0 到 99");
                }
                task.setProgress(progress);
                task.setProgressNote(required(request.getRemark(), "进展说明"));
                to = "IN_PROGRESS";
            }
            case "RESOLVE" -> {
                requirePermission(WORK);
                requireOwner(task);
                // 退回整改后可直接重新提交验收
                requireState(Set.of("IN_PROGRESS", "RETURNED").contains(from));
                to = "PENDING_ACCEPT";
                task.setProgress(100);
                task.setCompletedAt(LocalDateTime.now(BUSINESS_ZONE));
                if (remark == null) {
                    remark = "办理完成，提交验收";
                }
                task.setProgressNote(remark);
                task.setStatus(to);
                taskMapper.updateById(task);
                append(task, action, remark, from, to);
                syncAssuranceRecord(task, action, to, remark);
                if (approvalEngineService != null) {
                    ApprovalInstance inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                            .orgId(task.getOrgId())
                            .bizType("ASSURANCE_TASK")
                            .bizId(task.getTaskId())
                            .bizNo(task.getTaskNo())
                            .bizTitle(task.getTitle())
                            .applicantId(userId())
                            .applicantName(bizScope.userName())
                            .fromStatus(from)
                            .routePath("/duty/assurance?taskId=" + task.getTaskId())
                            .remark(remark)
                            .build());
                    if (ApprovalEngineService.STATUS_PENDING.equals(inst.getStatus())) {
                        notifyAssuranceByPermission(task, "待验收");
                    }
                } else {
                    writeAssuranceApproval(task, action, from, to, remark);
                    notifyAssuranceByPermission(task, "待验收");
                }
                return detail(taskId);
            }
            case "ACCEPT" -> {
                // 允许自审：优先走统一审批引擎
                requirePermission(ACCEPT);
                requireState("PENDING_ACCEPT".equals(from));
                ApprovalInstance handled = approvalEngineService == null ? null
                        : approvalEngineService.approveByBiz("ASSURANCE_TASK", taskId, remark);
                if (handled != null) {
                    return detail(taskId);
                }
                // 兼容升级前存量待验收任务
                to = "COMPLETED";
                task.setProgress(100);
                task.setAcceptRemark(remark == null ? "验收通过" : remark);
                task.setAcceptedBy(userId());
                task.setAcceptedAt(LocalDateTime.now(BUSINESS_ZONE));
            }
            case "RETURN" -> {
                // 允许自审：优先走统一审批引擎
                requirePermission(ACCEPT);
                requireState("PENDING_ACCEPT".equals(from));
                remark = required(request.getRemark(), "退回原因");
                ApprovalInstance handled = approvalEngineService == null ? null
                        : approvalEngineService.rejectByBiz("ASSURANCE_TASK", taskId, remark);
                if (handled != null) {
                    return detail(taskId);
                }
                // 兼容升级前存量待验收任务
                to = "RETURNED";
                task.setAcceptRemark(remark);
                task.setAcceptedBy(userId());
                task.setAcceptedAt(LocalDateTime.now(BUSINESS_ZONE));
                task.setProgress(Math.min(task.getProgress() == null ? 80 : task.getProgress(), 80));
                task.setCompletedAt(null);
            }
            case "CANCEL" -> {
                requirePermission(ASSIGN);
                requireState(!Set.of("COMPLETED", "CANCELLED").contains(from));
                remark = required(request.getRemark(), "取消原因");
                to = "CANCELLED";
                if (approvalEngineService != null) {
                    approvalEngineService.cancelByBiz("ASSURANCE_TASK", taskId, remark);
                }
            }
            default -> throw new ServiceException("不支持的保障任务操作");
        }
        task.setStatus(to);
        taskMapper.updateById(task);
        append(task, action, remark, from, to);
        if (!"CANCEL".equals(action)) {
            writeAssuranceApproval(task, action, from, to, remark);
        }
        syncAssuranceRecord(task, action, to, remark);
        if ("COMPLETED".equals(to)) {
            notifyAssurance(task, "验收通过", task.getOwnerId());
        } else if ("RETURNED".equals(to)) {
            notifyAssurance(task, "验收退回，请整改后重新提交", task.getOwnerId());
        } else if ("CANCELLED".equals(to)) {
            notifyAssurance(task, "已取消", task.getOwnerId());
        }
        return detail(taskId);
    }

    /** 统一审批引擎回调：保障任务验收通过。 */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalApproved(Long orgId, Long taskId, Long operatorId, String operatorName, String remark) {
        DutyAssuranceTask task = taskMapper.selectById(taskId);
        if (task == null || !Objects.equals(task.getOrgId(), orgId) || !"PENDING_ACCEPT".equals(task.getStatus())) {
            return;
        }
        String text = StringUtils.hasText(remark) ? remark.strip() : "验收通过";
        task.setStatus("COMPLETED");
        task.setProgress(100);
        task.setAcceptRemark(text);
        task.setAcceptedBy(operatorId);
        task.setAcceptedAt(LocalDateTime.now(BUSINESS_ZONE));
        taskMapper.updateById(task);
        append(task, "ACCEPT", text, "PENDING_ACCEPT", "COMPLETED");
        syncAssuranceRecord(task, "ACCEPT", "COMPLETED", text);
        notifyAssurance(task, "验收通过", task.getOwnerId());
    }

    /** 统一审批引擎回调：保障任务验收退回。 */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalRejected(Long orgId, Long taskId, Long operatorId, String operatorName, String remark) {
        DutyAssuranceTask task = taskMapper.selectById(taskId);
        if (task == null || !Objects.equals(task.getOrgId(), orgId) || !"PENDING_ACCEPT".equals(task.getStatus())) {
            return;
        }
        String text = StringUtils.hasText(remark) ? remark.strip() : "验收退回";
        task.setStatus("RETURNED");
        task.setAcceptRemark(text);
        task.setAcceptedBy(operatorId);
        task.setAcceptedAt(LocalDateTime.now(BUSINESS_ZONE));
        task.setProgress(Math.min(task.getProgress() == null ? 80 : task.getProgress(), 80));
        task.setCompletedAt(null);
        taskMapper.updateById(task);
        append(task, "RETURN", text, "PENDING_ACCEPT", "RETURNED");
        syncAssuranceRecord(task, "RETURN", "RETURNED", text);
        notifyAssurance(task, "验收退回，请整改后重新提交", task.getOwnerId());
    }

    /** 统一审批引擎回调：保障任务提交验收撤回。 */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalWithdrawn(Long orgId, Long taskId, Long operatorId, String operatorName, String remark) {
        DutyAssuranceTask task = taskMapper.selectById(taskId);
        if (task == null || !Objects.equals(task.getOrgId(), orgId) || !"PENDING_ACCEPT".equals(task.getStatus())) {
            return;
        }
        task.setStatus("IN_PROGRESS");
        task.setProgress(Math.min(task.getProgress() == null ? 90 : task.getProgress(), 90));
        task.setCompletedAt(null);
        taskMapper.updateById(task);
        append(task, "WITHDRAW", StringUtils.hasText(remark) ? remark.strip() : "撤回验收申请", "PENDING_ACCEPT", "IN_PROGRESS");
        syncAssuranceRecord(task, "WITHDRAW", "IN_PROGRESS", "撤回验收申请");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long uploadAttachment(Long taskId, MultipartFile file) {
        requireLocal();
        DutyAssuranceTask task = requireTask(taskId);
        if (!Objects.equals(task.getOrgId(), currentOrg())) {
            throw new AccessDeniedException("只能给本机构保障任务上传附件");
        }
        if (Set.of("COMPLETED", "CANCELLED").contains(task.getStatus())) {
            throw new ServiceException("任务已办结或已取消，不能再上传附件");
        }
        // 与前端按钮展示一致：有新建/分派权限，或为该任务承办人（有办理权限）
        boolean manager = hasPermission(CREATE) || hasPermission(ASSIGN);
        boolean owner = hasPermission(WORK) && Objects.equals(task.getOwnerId(), userId());
        if (!manager && !owner) {
            throw new AccessDeniedException("当前角色不能上传该任务附件");
        }
        if (file == null || file.isEmpty()) {
            throw new ServiceException("请选择要上传的附件");
        }
        if (file.getSize() > maxAttachmentBytes) {
            throw new ServiceException("单个附件不能超过 " + (maxAttachmentBytes / 1024 / 1024) + "MB");
        }
        String originalName = StringUtils.hasText(file.getOriginalFilename())
                ? Paths.get(file.getOriginalFilename()).getFileName().toString() : "附件";
        originalName = originalName.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_");
        if (originalName.length() > 120) {
            originalName = originalName.substring(originalName.length() - 120);
        }
        // 扩展名白名单 + 高危 MIME 拦截必须在落盘之前完成
        AttachmentSecurityPolicy.validateUpload(originalName, file.getContentType());
        String suffix = "";
        int dot = originalName.lastIndexOf('.');
        if (dot >= 0) {
            suffix = originalName.substring(dot);
        }
        FileStorageService.StoredFile stored = fileStorageService.store(file, "duty-assurance");
        String storedName = stored.storedName();
        DutyAssuranceAttachment attachment = new DutyAssuranceAttachment();
        attachment.setOrgId(task.getOrgId());
        attachment.setTaskId(taskId);
        attachment.setFileName(originalName);
        attachment.setStoredName(storedName);
        attachment.setFileSize(file.getSize());
        attachment.setContentType(file.getContentType());
        attachment.setUploadedBy(userId());
        try {
            attachmentMapper.insert(attachment);
        } catch (RuntimeException ex) {
            // 附件表登记失败必须清理已落盘文件，避免孤儿文件堆积
            fileStorageService.delete("duty-assurance/" + storedName);
            throw ex;
        }
        return attachment.getAttachmentId();
    }

    @Override
    public ResponseEntity<Resource> downloadAttachment(Long attachmentId) {
        DutyAssuranceAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("附件不存在");
        }
        requireTask(attachment.getTaskId());
        Path file = fileStorageService.load("duty-assurance/" + attachment.getStoredName());
        try {
            InputStream inputStream = Files.newInputStream(file);
            // 统一按扩展名映射安全媒体类型，不信任库里存的历史 contentType
            return AttachmentSecurityPolicy.applyDownloadHeaders(ResponseEntity.ok(), attachment.getFileName())
                    .body(new InputStreamResource(inputStream));
        } catch (IOException e) {
            throw new ServiceException("附件读取失败");
        }
    }

    /** 保障任务建单时同步生成信息记录总账本镜像（source = ASSURANCE，sourceRefId = taskId）。 */
    private void createAssuranceRecord(DutyAssuranceTask task) {
        if (recordService == null) {
            return;
        }
        DutyRecordSourceCommand command = new DutyRecordSourceCommand();
        command.setRecordType("SHIFT_LOG");
        command.setRecordTitle(task.getTitle());
        command.setRecordContent(StringUtils.hasText(task.getDescription()) ? task.getDescription() : task.getTitle());
        command.setSource("ASSURANCE");
        command.setSourceNo(task.getTaskNo());
        command.setSourceSummary("保障任务 · " + task.getCategory());
        command.setSourceRefId(task.getTaskId());
        command.setHappenTime(LocalDateTime.now(BUSINESS_ZONE));
        command.setAssigneeId(task.getOwnerId());
        recordService.createFromSource(command);
    }

    /** 保障任务状态与负责人变更实时同步回信息记录总账本。 */
    private void syncAssuranceRecord(DutyAssuranceTask task, String action, String status, String remark) {
        if (recordService == null) {
            return;
        }
        String targetRecordStatus = switch (status) {
            case "ASSIGNED" -> "PENDING";
            case "IN_PROGRESS", "RETURNED" -> "PROCESSING";
            case "PENDING_ACCEPT" -> "PENDING_REVIEW";
            case "COMPLETED", "CANCELLED" -> "COMPLETED";
            default -> null;
        };
        String processResult = switch (action) {
            case "RESOLVE" -> task.getProgressNote();
            case "ACCEPT" -> "保障任务验收通过：" + (task.getAcceptRemark() == null ? "" : task.getAcceptRemark());
            case "CANCEL" -> "保障任务已取消：" + (remark == null ? "" : remark);
            default -> null;
        };
        LocalDateTime completedAt = Set.of("COMPLETED", "CANCELLED").contains(status)
                ? LocalDateTime.now(BUSINESS_ZONE) : null;
        String logRemark = "关联保障任务 " + task.getTaskNo()
                + (StringUtils.hasText(remark) ? "：" + remark : "");
        recordService.syncFromExternalSource(task.getOrgId(), null,
                "ASSURANCE", task.getTaskId(), targetRecordStatus,
                task.getOwnerId(), task.getOwnerName(),
                processResult, completedAt, userId(), "保障任务联动", logRemark);
    }

    private DutyAssuranceTask requireTask(Long taskId) {
        DutyAssuranceTask task = taskMapper.selectOne(new LambdaQueryWrapper<DutyAssuranceTask>()
                .eq(DutyAssuranceTask::getTaskId, taskId)
                .in(DutyAssuranceTask::getOrgId, readableOrgs()));
        if (task == null) {
            throw new ServiceException("保障任务不存在或不在当前范围");
        }
        return task;
    }

    /** 写操作加行锁查询，防止并发双写流转日志。 */
    private DutyAssuranceTask requireTaskForUpdate(Long taskId) {
        DutyAssuranceTask task = taskMapper.selectOne(new LambdaQueryWrapper<DutyAssuranceTask>()
                .eq(DutyAssuranceTask::getTaskId, taskId)
                .in(DutyAssuranceTask::getOrgId, readableOrgs())
                .last("FOR UPDATE"));
        if (task == null) {
            throw new ServiceException("保障任务不存在或不在当前范围");
        }
        return task;
    }

    private SysUser requireOwner(Long ownerId, Long orgId) {
        if (ownerId == null) {
            throw new ServiceException("请选择承办人");
        }
        boolean allowed = taskMapper.selectCandidates(orgId).stream()
                .anyMatch(item -> Objects.equals(item.getUserId(), ownerId));
        SysUser user = userMapper.selectById(ownerId);
        if (!allowed || user == null) {
            throw new ServiceException("请选择本级有办理权限的启用人员");
        }
        return user;
    }

    private String nextTaskNo() {
        // 统一号段发号：号段表行级原子递增，不再锁机构配置行
        return bizNoGenerator.nextDailyNo("BZ", currentOrg(), 3);
    }

    /**
     * 保障任务流转通知：按统一通知底座投递，失败不影响主流程。
     *
     * @param task    任务
     * @param action  动作描述
     * @param userId  指定接收人
     */
    private void notifyAssurance(DutyAssuranceTask task, String action, Long userId) {
        if (userId == null) {
            return;
        }
        pushAssuranceNotice(task, action, List.of(userId));
    }

    /**
     * 按验收权限定位接收人并通知。
     *
     * @param task   任务
     * @param action 动作描述
     */
    private void notifyAssuranceByPermission(DutyAssuranceTask task, String action) {
        List<Long> receivers = noticeService.receiversByPermission(task.getOrgId(), ACCEPT);
        if (receivers == null || receivers.isEmpty()) {
            return;
        }
        pushAssuranceNotice(task, action, receivers);
    }

    private void pushAssuranceNotice(DutyAssuranceTask task, String action, List<Long> receivers) {
        try {
            Map<String, String> vars = new java.util.LinkedHashMap<>();
            vars.put("orgName", orgName(task.getOrgId()));
            vars.put("taskTitle", task.getTitle());
            vars.put("taskNo", task.getTaskNo());
            vars.put("action", action);
            vars.put("dueAt", task.getDueAt() == null ? "—"
                    : task.getDueAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
            String title = templateService.title(task.getOrgId(), "ASSURANCE_TASK_FLOW", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("ASSURANCE_TASK_FLOW")
                    .orgId(task.getOrgId())
                    .bizType("DUTY_ASSURANCE")
                    .bizId(task.getTaskId())
                    .bizPath("/duty/assurance")
                    .title(title)
                    .content(templateService.content(task.getOrgId(), "ASSURANCE_TASK_FLOW", vars))
                    .dedupKey("ASSURANCE:" + task.getTaskId() + ":" + task.getStatus() + ":"
                            + System.currentTimeMillis())
                    .receiverIds(receivers)
                    .build());
        } catch (RuntimeException ex) {
            log.warn("保障任务通知失败：taskId={}", task.getTaskId(), ex);
        }
    }

    private String orgName(Long orgId) {
        // 统一委托 BizScope
        return bizScope.orgName(orgId);
    }

    /**
     * 保障任务统一审批留痕（bizType = ASSURANCE_TASK）。
     * <p>
     * 提交验收记 SUBMIT、验收通过记 APPROVE、退回记 REJECT、取消记 CANCEL；
     * 开始办理与进度填报属于过程动作，只进任务日志不进审批记录，避免审批历史被噪音淹没。
     *
     * @param task    任务
     * @param action  动作
     * @param from    动作前状态
     * @param to      动作后状态
     * @param remark  说明/意见
     */
    private void writeAssuranceApproval(DutyAssuranceTask task, String action, String from, String to, String remark) {
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(task.getOrgId())
                .bizType("ASSURANCE_TASK")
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
            case "RESOLVE" -> approvalPort.submit(cmd);
            case "ACCEPT" -> approvalPort.approve(cmd);
            case "RETURN" -> approvalPort.reject(cmd);
            case "CANCEL" -> approvalPort.cancel(cmd);
            default -> {
                // START / PROGRESS 不写审批记录
            }
        }
    }

    private void append(DutyAssuranceTask task, String action, String remark, String from, String to) {
        SysUser actor = userMapper.selectById(userId());
        DutyAssuranceLog log = new DutyAssuranceLog();
        log.setOrgId(task.getOrgId());
        log.setTaskId(task.getTaskId());
        log.setAction(action);
        log.setActorId(actor == null ? null : actor.getUserId());
        log.setActorName(actor == null ? "未知用户" : actor.getNickName());
        log.setRemark(remark);
        log.setFromStatus(from);
        log.setToStatus(to);
        logMapper.insert(log);
    }

    private void requireOwner(DutyAssuranceTask task) {
        if (!Objects.equals(task.getOwnerId(), userId())) {
            throw new AccessDeniedException("仅承办人可以办理该任务");
        }
    }

    private void requireState(boolean allowed) {
        if (!allowed) {
            throw new ServiceException("当前任务状态不可执行此操作");
        }
    }

    private static String required(String value, String label) {
        if (!StringUtils.hasText(value)) {
            throw new ServiceException("请填写" + label);
        }
        return value.strip();
    }

    private Set<Long> readableOrgs() {
        // 统一委托 BizScope
        return new LinkedHashSet<>(bizScope.readableOrgIds());
    }

    private void requireLocal() {
        // 统一委托 BizScope
        bizScope.assertLocalWrite();
    }

    private boolean hasPermission(String permission) {
        // 统一委托 BizScope（动态 RBAC，不写死角色名）
        return bizScope.hasPermission(permission);
    }

    private void requirePermission(String permission) {
        // 统一委托 BizScope
        bizScope.requirePermission(permission);
    }

    private Long currentOrg() {
        // 统一委托 BizScope
        return bizScope.currentOrgId();
    }

    private Long userId() {
        // 统一委托 BizScope
        return bizScope.userId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long taskId) {
        requireLocal();
        Long orgId = currentOrg();
        DutyAssuranceTask task = taskMapper.selectOne(new LambdaQueryWrapper<DutyAssuranceTask>()
                .eq(DutyAssuranceTask::getTaskId, taskId)
                .eq(DutyAssuranceTask::getOrgId, orgId)
                .last("FOR UPDATE"));
        if (task == null) {
            throw new ServiceException("保障任务不存在");
        }
        if (!"ASSIGNED".equals(task.getStatus()) && !"CANCELLED".equals(task.getStatus())) {
            throw new ServiceException("仅待办理或已取消的保障任务可删除");
        }
        if (jdbc != null) {
            Integer evalCount = jdbc.queryForObject(
                    "SELECT COUNT(1) FROM emg_eval_improvement WHERE deleted = 0 AND assurance_task_id = :taskId",
                    Map.of("taskId", taskId),
                    Integer.class);
            if (evalCount != null && evalCount > 0) {
                throw new ServiceException("该保障任务已关联应急评估改进项，不能删除");
            }
        }
        List<DutyRecord> mirrorRecords = dutyRecordMapper == null ? List.of()
                : dutyRecordMapper.selectList(new LambdaQueryWrapper<DutyRecord>()
                        .eq(DutyRecord::getOrgId, task.getOrgId())
                        .eq(DutyRecord::getSource, "ASSURANCE")
                        .eq(DutyRecord::getSourceRefId, taskId));
        if (handoverItemMapper != null) {
            long sourceRefCount = handoverItemMapper.selectCount(new LambdaQueryWrapper<DutyHandoverItem>()
                    .eq(DutyHandoverItem::getSource, "ASSURANCE")
                    .eq(DutyHandoverItem::getSourceRefId, taskId));
            if (sourceRefCount > 0) {
                throw new ServiceException("该保障任务已被交接班引用，不能删除");
            }
            if (!mirrorRecords.isEmpty()) {
                List<Long> mirrorIds = mirrorRecords.stream().map(DutyRecord::getRecordId).toList();
                long recordRefCount = handoverItemMapper.selectCount(new LambdaQueryWrapper<DutyHandoverItem>()
                        .in(DutyHandoverItem::getRecordId, mirrorIds));
                if (recordRefCount > 0) {
                    throw new ServiceException("该保障任务已被交接班引用，不能删除");
                }
            }
        }
        for (DutyRecord mirror : mirrorRecords) {
            if (dutyRecordLogMapper != null) {
                dutyRecordLogMapper.delete(new LambdaQueryWrapper<DutyRecordLog>()
                        .eq(DutyRecordLog::getRecordId, mirror.getRecordId()));
            }
            dutyRecordMapper.deleteById(mirror.getRecordId());
        }
        List<DutyAssuranceAttachment> attachments = attachmentMapper.selectList(
                new LambdaQueryWrapper<DutyAssuranceAttachment>()
                        .eq(DutyAssuranceAttachment::getTaskId, taskId));
        for (DutyAssuranceAttachment attachment : attachments) {
            if (fileStorageService != null && StringUtils.hasText(attachment.getStoredName())) {
                try {
                    fileStorageService.delete("duty-assurance/" + attachment.getStoredName());
                } catch (Exception ex) {
                    log.warn("删除保障任务附件存储文件失败，忽略继续: taskId={}, storedName={}",
                            taskId, attachment.getStoredName(), ex);
                }
            }
            attachmentMapper.deleteById(attachment.getAttachmentId());
        }
        logMapper.delete(new LambdaQueryWrapper<DutyAssuranceLog>()
                .eq(DutyAssuranceLog::getTaskId, taskId));
        taskMapper.deleteById(taskId);
        if (operationLogRecorder != null) {
            operationLogRecorder.record("应急值守", "DELETE", "保障任务",
                    "删除保障任务：" + (task.getTaskNo() == null ? "" : task.getTaskNo() + " ")
                            + (task.getTitle() == null ? "" : task.getTitle()));
        }
    }

    private Path attachmentRoot() {
        return Paths.get(uploadDir, "duty-assurance").toAbsolutePath().normalize();
    }
}
