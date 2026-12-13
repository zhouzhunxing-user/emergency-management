package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.common.file.AttachmentSecurityPolicy;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.duty.entity.DutyAssuranceAttachment;
import com.jtzn.emergency.duty.entity.DutyAssuranceLog;
import com.jtzn.emergency.duty.entity.DutyAssuranceTask;
import com.jtzn.emergency.duty.mapper.DutyAssuranceAttachmentMapper;
import com.jtzn.emergency.duty.mapper.DutyAssuranceLogMapper;
import com.jtzn.emergency.duty.mapper.DutyAssuranceTaskMapper;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceActionRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyAssurance.DutyAssuranceCreateRequest;
import com.jtzn.emergency.duty.pojo.response.dutyAssurance.DutyAssuranceVO;
import com.jtzn.emergency.duty.service.DutyAssuranceService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.pojo.response.UserOption;
import com.jtzn.emergency.system.service.OrgScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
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
import java.util.Set;
import java.util.UUID;

/**
 * 保障任务服务实现：创建、分配、办理、验收、退回与附件。
 */
@Service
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

    private final DutyAssuranceTaskMapper taskMapper;
    private final DutyAssuranceLogMapper logMapper;
    private final DutyAssuranceAttachmentMapper attachmentMapper;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final OrgScopeService orgScopeService;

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
        long todo = taskMapper.selectCount(summaryBase(orgs, keyword, mine, userId)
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
        return detail(task.getTaskId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyAssuranceVO assign(Long taskId, DutyAssuranceAssignRequest request) {
        requirePermission(ASSIGN);
        requireLocal();
        DutyAssuranceTask task = requireTask(taskId);
        if (!OPEN_STATUSES.contains(task.getStatus())) {
            throw new ServiceException("已办结或已取消的任务不能重新分配");
        }
        SysUser owner = requireOwner(request.getOwnerId(), task.getOrgId());
        String from = task.getStatus();
        task.setOwnerId(owner.getUserId());
        task.setOwnerName(owner.getNickName());
        taskMapper.updateById(task);
        append(task, "ASSIGN", StringUtils.hasText(request.getRemark())
                ? request.getRemark().strip() : "重新分配给 " + owner.getNickName(), from, from);
        return detail(taskId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyAssuranceVO act(Long taskId, DutyAssuranceActionRequest request) {
        requireLocal();
        DutyAssuranceTask task = requireTask(taskId);
        String action = request.getAction();
        String from = task.getStatus();
        String to = from;
        switch (action) {
            case "START" -> {
                requirePermission(WORK);
                requireOwner(task);
                requireState(Set.of("ASSIGNED", "RETURNED").contains(from));
                to = "IN_PROGRESS";
                if (task.getStartAt() == null) {
                    task.setStartAt(LocalDateTime.now(BUSINESS_ZONE));
                }
            }
            case "PROGRESS" -> {
                requirePermission(WORK);
                requireOwner(task);
                requireState("IN_PROGRESS".equals(from));
                int progress = request.getProgress() == null ? task.getProgress() : request.getProgress();
                if (progress < 0 || progress > 100) {
                    throw new ServiceException("进度请填写 0 到 100");
                }
                task.setProgress(progress);
                task.setProgressNote(required(request.getRemark(), "进展说明"));
            }
            case "RESOLVE" -> {
                requirePermission(WORK);
                requireOwner(task);
                requireState("IN_PROGRESS".equals(from));
                to = "PENDING_ACCEPT";
                task.setProgress(100);
                task.setCompletedAt(LocalDateTime.now(BUSINESS_ZONE));
                if (StringUtils.hasText(request.getRemark())) {
                    task.setProgressNote(request.getRemark().strip());
                }
            }
            case "ACCEPT" -> {
                requirePermission(ACCEPT);
                requireState("PENDING_ACCEPT".equals(from));
                requireNotOwner(task);
                to = "COMPLETED";
                task.setAcceptRemark(StringUtils.hasText(request.getRemark()) ? request.getRemark().strip() : "验收通过");
                task.setAcceptedBy(userId());
                task.setAcceptedAt(LocalDateTime.now(BUSINESS_ZONE));
            }
            case "RETURN" -> {
                requirePermission(ACCEPT);
                requireState("PENDING_ACCEPT".equals(from));
                requireNotOwner(task);
                to = "RETURNED";
                task.setAcceptRemark(required(request.getRemark(), "退回原因"));
                task.setAcceptedBy(userId());
                task.setAcceptedAt(LocalDateTime.now(BUSINESS_ZONE));
            }
            case "CANCEL" -> {
                requirePermission(ASSIGN);
                requireState(!Set.of("COMPLETED", "CANCELLED").contains(from));
                to = "CANCELLED";
            }
            default -> throw new ServiceException("不支持的保障任务操作");
        }
        task.setStatus(to);
        taskMapper.updateById(task);
        append(task, action, StringUtils.hasText(request.getRemark()) ? request.getRemark().strip() : null, from, to);
        return detail(taskId);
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
        String storedName = UUID.randomUUID().toString().replace("-", "") + suffix;
        Path root = attachmentRoot();
        Path target = root.resolve(storedName);
        try {
            Files.createDirectories(root);
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new ServiceException("附件保存失败");
        }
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
            try {
                Files.deleteIfExists(target);
            } catch (IOException ignored) {
                // 清理失败不覆盖原始异常
            }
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
        Path root = attachmentRoot();
        Path file = root.resolve(attachment.getStoredName()).normalize();
        if (!file.startsWith(root) || !Files.exists(file)) {
            throw new ServiceException("附件文件不存在");
        }
        try {
            InputStream inputStream = Files.newInputStream(file);
            // 统一按扩展名映射安全媒体类型，不信任库里存的历史 contentType
            return AttachmentSecurityPolicy.applyDownloadHeaders(ResponseEntity.ok(), attachment.getFileName())
                    .body(new InputStreamResource(inputStream));
        } catch (IOException e) {
            throw new ServiceException("附件读取失败");
        }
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
        Long orgId = currentOrg();
        // 锁定当前机构配置行，串行化当日编号递增防止并发撞号
        if (orgMapper.lockDutyConfiguration(orgId) == null) {
            throw new AccessDeniedException("当前机构不存在");
        }
        String prefix = "BZ-" + LocalDate.now(BUSINESS_ZONE).format(DAY) + "-";
        String latest = taskMapper.selectMaxTaskNo(orgId, prefix);
        int next = 1;
        if (StringUtils.hasText(latest)) {
            String suffix = latest.substring(latest.lastIndexOf('-') + 1);
            try {
                next = Integer.parseInt(suffix) + 1;
            } catch (NumberFormatException ignored) {
                next = 1;
            }
        }
        return prefix + String.format("%03d", next);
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

    private void requireNotOwner(DutyAssuranceTask task) {
        /* 允许自审：有验收权限即可办理，操作日志留痕 */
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
        Long org = currentOrg();
        if (!SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            return Set.of(org);
        }
        Set<Long> ids = orgScopeService.getOrgAndDescendantIds(org);
        return ids.isEmpty() ? Set.of(org) : ids;
    }

    private void requireLocal() {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new AccessDeniedException("含下级监管视图只读");
        }
    }

    private boolean hasPermission(String permission) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(item -> permission.equals(item.getAuthority()));
    }

    private void requirePermission(String permission) {
        if (!hasPermission(permission)) {
            throw new AccessDeniedException("当前角色没有该项操作权限");
        }
    }

    private Long currentOrg() {
        return SecurityUtils.getCurrentOrgId()
                .orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
    }

    private Long userId() {
        return SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("登录已失效"));
    }

    private Path attachmentRoot() {
        return Paths.get(uploadDir, "duty-assurance").toAbsolutePath().normalize();
    }
}
