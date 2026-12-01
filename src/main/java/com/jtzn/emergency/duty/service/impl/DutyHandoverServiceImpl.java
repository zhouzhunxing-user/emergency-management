package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.duty.entity.DutyHandover;
import com.jtzn.emergency.duty.entity.DutyHandoverAttachment;
import com.jtzn.emergency.duty.entity.DutyHandoverItem;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.mapper.DutyHandoverAttachmentMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverItemMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.duty.mapper.DutyShiftMapper;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverConfirmRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverItemAddRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverSubmitRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordAssignRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverAttachmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverItemVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverTrackVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverVO;
import com.jtzn.emergency.duty.service.DutyHandoverService;
import com.jtzn.emergency.duty.service.DutyRecordService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysRoleMenuMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import com.jtzn.emergency.system.pojo.response.UserOption;
import com.jtzn.emergency.system.service.OrgScopeService;
import com.jtzn.emergency.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 交接班服务实现：发起、主管审核、接班确认、补正与流转留痕。
 */
@Service
@RequiredArgsConstructor
public class DutyHandoverServiceImpl implements DutyHandoverService {

    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_REVIEW = "REVIEW";
    private static final String STATUS_RETURNED = "RETURNED";
    private static final String REVIEW_PERMISSION = "emg:duty:handover:review";
    private static final String SIGN_PERMISSION = "emg:duty:handover:sign";
    private static final String CREATE_PERMISSION = "emg:duty:handover:create";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_CONFIRMED = "CONFIRMED";
    private static final Set<String> MANAGER_ROLES = Set.of("DUTY_LEADER", "SYS_ADMIN", "BUSINESS_ADMIN");

    private final DutyHandoverMapper handoverMapper;
    private final DutyHandoverItemMapper itemMapper;
    private final DutyHandoverAttachmentMapper attachmentMapper;
    private final DutyRecordMapper recordMapper;
    private final DutyShiftMapper shiftMapper;
    private final SysOrgMapper orgMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final OrgScopeService orgScopeService;
    private final DutyRecordService recordService;
    private final PasswordEncoder passwordEncoder;

    @Value("${emergency.file.upload-dir:./uploads}")
    private String uploadDir;

    @Value("${emergency.duty.handover.due-minutes:120}")
    private int dueMinutes;

    @Override
    public IPage<DutyHandoverVO> page(DutyHandoverQueryRequest request) {
        DutyHandoverQueryRequest safeRequest = request == null ? new DutyHandoverQueryRequest() : request;
        LambdaQueryWrapper<DutyHandover> wrapper = new LambdaQueryWrapper<DutyHandover>()
                .in(DutyHandover::getOrgId, readableOrgIds())
                .eq(StringUtils.hasText(safeRequest.getHandoverStatus()),
                        DutyHandover::getHandoverStatus, safeRequest.getHandoverStatus());
        if (Boolean.TRUE.equals(safeRequest.getMyPending())) {
            filterMyPending(wrapper);
            wrapper.orderByAsc(DutyHandover::getDueAt);
        }
        wrapper.orderByDesc(DutyHandover::getCreateTime)
                .orderByDesc(DutyHandover::getHandoverId);
        IPage<DutyHandover> page = handoverMapper.selectPage(
                PageUtils.createPage(PageUtils.normalizePageNum(safeRequest.getPageNum()),
                        PageUtils.normalizePageSize(safeRequest.getPageSize())), wrapper);
        IPage<DutyHandoverVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(entity -> toVO(entity, false)).collect(Collectors.toList()));
        return result;
    }

    @Override
    public IPage<DutyHandoverTrackVO> tracking(String status, String keyword, int page, int size) {
        String safeKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        if (safeKeyword != null && safeKeyword.length() > 100) {
            throw new ServiceException("关键词不能超过100字");
        }
        Boolean openOnly = null;
        if (StringUtils.hasText(status)) {
            openOnly = switch (status) {
                case "open" -> Boolean.TRUE;
                case "closed" -> Boolean.FALSE;
                default -> throw new ServiceException("未知的跟踪状态");
            };
        }
        IPage<DutyHandoverTrackVO> result = handoverMapper.selectTracking(
                PageUtils.createPage(PageUtils.normalizePageNum(page), PageUtils.normalizePageSize(size)),
                readableOrgIds(), safeKeyword, openOnly);
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        for (DutyHandoverTrackVO row : result.getRecords()) {
            boolean closed = "COMPLETED".equals(row.getCurrentStatus())
                    || "ARCHIVED".equals(row.getCurrentStatus());
            row.setClosed(closed);
            row.setOverdue(!closed && row.getCorrectionDeadline() != null
                    && row.getCorrectionDeadline().isBefore(now));
        }
        return result;
    }

    private void filterMyPending(LambdaQueryWrapper<DutyHandover> wrapper) {
        Long userId = requireUserId();
        List<String> permissions = SecurityUtils.getCurrentAuthorities();
        if (isReadOnly()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.and(todo -> {
            todo.apply("1 = 0");
            if (permissions.contains(REVIEW_PERMISSION)) {
                todo.or(q -> q.eq(DutyHandover::getHandoverStatus, STATUS_REVIEW)
                        .ne(DutyHandover::getOutgoingLeaderId, userId)
                        .ne(DutyHandover::getIncomingLeaderId, userId));
            }
            if (permissions.contains(SIGN_PERMISSION)) {
                todo.or(q -> q.eq(DutyHandover::getHandoverStatus, STATUS_REVIEW)
                        .eq(DutyHandover::getIncomingLeaderId, userId)
                        .ne(DutyHandover::getOutgoingLeaderId, userId));
                todo.or(q -> q.eq(DutyHandover::getHandoverStatus, STATUS_PENDING)
                        .eq(DutyHandover::getIncomingLeaderId, userId)
                        .ne(DutyHandover::getOutgoingLeaderId, userId));
            }
            if (permissions.contains(CREATE_PERMISSION)) {
                todo.or(q -> q.eq(DutyHandover::getHandoverStatus, STATUS_RETURNED)
                        .eq(DutyHandover::getOutgoingLeaderId, userId));
            }
        });
    }

    @Override
    public DutyHandoverVO detail(Long handoverId) {
        DutyHandover handover = getReadable(handoverId);
        return toVO(handover, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO createDraft() {
        assertLocalView();
        Long userId = requireUserId();
        Long orgId = requireCurrentOrgId();
        assertManager();
        if (orgMapper.lockDutyConfiguration(orgId) == null) {
            throw new ServiceException("当前机构不存在");
        }
        DutyHandover existing = handoverMapper.selectOne(new LambdaQueryWrapper<DutyHandover>()
                .eq(DutyHandover::getOrgId, orgId)
                .eq(DutyHandover::getOutgoingLeaderId, userId)
                .eq(DutyHandover::getHandoverStatus, STATUS_DRAFT)
                .orderByDesc(DutyHandover::getHandoverId)
                .last("LIMIT 1"));
        if (existing != null) {
            return toVO(existing, true);
        }
        LocalDateTime now = LocalDateTime.now();
        DutyHandover handover = new DutyHandover();
        handover.setOrgId(orgId);
        handover.setHandoverNo(nextHandoverNo(orgId, now));
        handover.setHandoverDate(now.toLocalDate());
        fillShift(handover, orgId, now);
        handover.setOutgoingLeaderId(userId);
        handover.setOutgoingLeaderName(requireUserName(userId));
        handover.setHandoverStatus(STATUS_DRAFT);
        handover.setItemTotal(0);
        handover.setFocusTotal(0);
        handover.setCheckedTotal(0);
        handover.setFaceVerified(false);
        handoverMapper.insert(handover);
        collectUnclosedRecords(handover);
        addEvent(handover, "CREATE", null, now);
        return toVO(handover, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO addItem(Long handoverId, DutyHandoverItemAddRequest request) {
        DutyHandover handover = getWritableDraft(handoverId);
        DutyHandoverItem item = new DutyHandoverItem();
        item.setHandoverId(handover.getHandoverId());
        item.setItemGroup(Boolean.TRUE.equals(request.getFocusFlag()) ? "FOCUS" : "UNCLOSED");
        item.setManualFlag(true);
        item.setRecordTitle(request.getRecordTitle().trim());
        item.setRemark(request.getRemark());
        item.setFocusFlag(Boolean.TRUE.equals(request.getFocusFlag()));
        item.setCheckedFlag(false);
        item.setSortOrder(nextSortOrder(handoverId));
        item.setCreateTime(LocalDateTime.now());
        itemMapper.insert(item);
        refreshCounts(handover);
        return toVO(handover, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO resync(Long handoverId) {
        DutyHandover handover = getWritableDraft(handoverId);
        itemMapper.delete(new LambdaQueryWrapper<DutyHandoverItem>()
                .eq(DutyHandoverItem::getHandoverId, handoverId)
                .eq(DutyHandoverItem::getManualFlag, false));
        collectUnclosedRecords(handover);
        refreshCounts(handover);
        addEvent(handover, "RESYNC", null, LocalDateTime.now(BUSINESS_ZONE));
        return toVO(handover, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO submit(Long handoverId, DutyHandoverSubmitRequest request) {
        DutyHandover handover = getWritableDraft(handoverId);
        if (Objects.equals(handover.getOutgoingLeaderId(), request.getIncomingLeaderId())) {
            throw new ServiceException("交班人与接班人不能是同一人");
        }
        SysUser incoming = userMapper.selectById(request.getIncomingLeaderId());
        if (incoming == null || !Objects.equals(incoming.getOrgId(), handover.getOrgId())
                || !Integer.valueOf(1).equals(incoming.getStatus())) {
            throw new ServiceException("接班值班长必须是当前单位的有效用户");
        }
        if (!isEligibleIncoming(incoming.getUserId())) {
            throw new ServiceException("接班人必须是具有签字权限的值班长");
        }
        if (!handoverMapper.hasIndependentReviewer(handover.getOrgId(), requireUserId(), incoming.getUserId())) {
            throw new ServiceException("当前单位没有可独立审核此单的人员，请联系管理员分配审核权限");
        }
        boolean resubmitted = STATUS_RETURNED.equals(handover.getHandoverStatus());
        String notes = cleanOpinion(request.getNotes());
        if (notes != null && notes.length() > 1000) {
            throw new ServiceException("值班记事不能超过1000字");
        }
        long itemCount = itemMapper.selectCount(new LambdaQueryWrapper<DutyHandoverItem>()
                .eq(DutyHandoverItem::getHandoverId, handover.getHandoverId()));
        if (itemCount == 0 && notes == null) {
            throw new ServiceException("没有未闭环事项时，请填写值班记事后再提交");
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        handover.setIncomingLeaderId(incoming.getUserId());
        handover.setIncomingLeaderName(incoming.getNickName());
        handover.setNotes(notes);
        handover.setHandoverStatus(STATUS_REVIEW);
        handover.setSubmittedAt(now);
        handover.setDueAt(now.plusMinutes(Math.max(1, dueMinutes)));
        handoverMapper.updateById(handover);
        addEvent(handover, resubmitted ? "RESUBMIT" : "SUBMIT", null, now);
        return toVO(handover, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO approve(Long handoverId, String opinion) {
        DutyHandover handover = getCurrentOrg(handoverId);
        if (!STATUS_REVIEW.equals(handover.getHandoverStatus())) {
            throw new ServiceException("仅待审核的交接单可以批准");
        }
        assertIndependentReviewer(handover);
        SysUser incoming = userMapper.selectById(handover.getIncomingLeaderId());
        if (Objects.equals(handover.getOutgoingLeaderId(), handover.getIncomingLeaderId())
                || incoming == null || !Objects.equals(incoming.getOrgId(), handover.getOrgId())
                || !Integer.valueOf(1).equals(incoming.getStatus()) || !isEligibleIncoming(incoming.getUserId())) {
            throw new ServiceException("接班人不再符合接班条件，请退回补正");
        }
        if (handover.getDueAt() == null) {
            handover.setDueAt(LocalDateTime.now(BUSINESS_ZONE).plusMinutes(Math.max(1, dueMinutes)));
        }
        return transition(handover, STATUS_PENDING, "APPROVE", opinion);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO returnForCorrection(Long handoverId, String opinion) {
        DutyHandover handover = getCurrentOrg(handoverId);
        if (!StringUtils.hasText(opinion)) {
            throw new ServiceException("请填写退回原因，便于交班人补正");
        }
        String action;
        if (STATUS_REVIEW.equals(handover.getHandoverStatus())) {
            assertIndependentReviewer(handover);
            action = "REVIEW_RETURN";
        } else if (STATUS_PENDING.equals(handover.getHandoverStatus())) {
            assertIncoming(handover);
            action = "RECEIVE_RETURN";
        } else {
            throw new ServiceException("只有待审核或待签字的交接单可以退回");
        }
        handover.setDueAt(null);
        return transition(handover, STATUS_RETURNED, action, opinion);
    }

    private DutyHandoverVO transition(DutyHandover handover, String status, String action, String opinion) {
        handover.setHandoverStatus(status);
        handoverMapper.updateById(handover);
        addEvent(handover, action, opinion, LocalDateTime.now(BUSINESS_ZONE));
        return toVO(handover, true);
    }

    private boolean isEligibleIncoming(Long userId) {
        return userRoleMapper.selectRoleCodesByUserId(userId).contains("DUTY_LEADER")
                && roleMenuMapper.selectPermissionsByUserId(userId).containsAll(
                        List.of(SIGN_PERMISSION, "emg:duty:handover:list"));
    }

    private void assertIndependentReviewer(DutyHandover handover) {
        Long userId = requireUserId();
        if (!SecurityUtils.getCurrentAuthorities().contains(REVIEW_PERMISSION)
                || Objects.equals(handover.getOutgoingLeaderId(), userId)
                || Objects.equals(handover.getIncomingLeaderId(), userId)) {
            throw new AccessDeniedException("交接审核须由交接双方以外的授权人员办理");
        }
    }

    private void assertIncoming(DutyHandover handover) {
        Long userId = requireUserId();
        if (!SecurityUtils.getCurrentAuthorities().contains(SIGN_PERMISSION)
                || !Objects.equals(handover.getIncomingLeaderId(), userId)
                || Objects.equals(handover.getOutgoingLeaderId(), userId)) {
            throw new AccessDeniedException("只有指定的接班值班长可以办理接班确认");
        }
    }

    private void addEvent(DutyHandover handover, String action, String opinion, LocalDateTime at) {
        Long actorId = requireUserId();
        handoverMapper.insertEvent(handover.getHandoverId(), action, actorId, requireUserName(actorId),
                cleanOpinion(opinion), at);
    }

    private String cleanOpinion(String opinion) {
        return StringUtils.hasText(opinion) ? opinion.strip() : null;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO confirm(Long handoverId, DutyHandoverConfirmRequest request) {
        DutyHandover handover = getCurrentOrg(handoverId);
        if (!STATUS_PENDING.equals(handover.getHandoverStatus())) {
            throw new ServiceException("当前交接单不在待签字状态");
        }
        assertIncoming(handover);
        SysUser user = userMapper.selectById(requireUserId());
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())
                || !Objects.equals(user.getOrgId(), handover.getOrgId())
                || !passwordEncoder.matches(request.getSignPassword(), user.getPassword())) {
            throw new ServiceException("签字密码不正确");
        }
        List<DutyHandoverItem> items = loadItems(handoverId);
        Set<Long> checked = request.getCheckedItemIds() == null
                ? Collections.emptySet() : new HashSet<>(request.getCheckedItemIds());
        Set<Long> allIds = items.stream().map(DutyHandoverItem::getItemId).collect(Collectors.toSet());
        if (!checked.equals(allIds)) {
            throw new ServiceException("请逐项核对全部交接事项后再签字");
        }
        for (DutyHandoverItem item : items) {
            item.setCheckedFlag(true);
            itemMapper.updateById(item);
        }
        handover.setCheckedTotal(items.size());
        handover.setFaceVerified(false);
        handover.setConfirmationMethod("PASSWORD");
        handover.setConfirmedAt(LocalDateTime.now(BUSINESS_ZONE));
        return transition(handover, STATUS_CONFIRMED, "CONFIRM", request.getOpinion());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO assignItem(Long handoverId, Long itemId, DutyHandoverAssignRequest request) {
        DutyHandover handover = getCurrentOrg(handoverId);
        if (!STATUS_CONFIRMED.equals(handover.getHandoverStatus())) {
            throw new ServiceException("交接单签字后才可指派");
        }
        assertManager();
        DutyHandoverItem item = itemMapper.selectById(itemId);
        if (item == null || !Objects.equals(item.getHandoverId(), handoverId)) {
            throw new ServiceException("交接事项不存在");
        }
        SysUser assignee = userMapper.selectById(request.getAssigneeId());
        if (assignee == null || !Objects.equals(assignee.getOrgId(), handover.getOrgId())
                || !Integer.valueOf(1).equals(assignee.getStatus())) {
            throw new ServiceException("指派对象必须是当前单位的有效用户");
        }
        if (item.getRecordId() != null) {
            DutyRecord record = recordMapper.selectById(item.getRecordId());
            if (record == null) {
                throw new ServiceException("关联事项不存在或已删除");
            }
            if (!"PENDING".equals(record.getRecordStatus()) && !"PROCESSING".equals(record.getRecordStatus())) {
                throw new ServiceException("仅待处理或处理中的关联事项可以指派");
            }
            DutyRecordAssignRequest assignRequest = new DutyRecordAssignRequest();
            assignRequest.setRecordId(record.getRecordId());
            assignRequest.setAssigneeId(assignee.getUserId());
            assignRequest.setRemark("交接班接班指派");
            recordService.assign(assignRequest);
        }
        item.setAssignedToId(assignee.getUserId());
        item.setAssignedToName(assignee.getNickName());
        item.setAssignedAt(LocalDateTime.now());
        itemMapper.updateById(item);
        return toVO(handover, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverAttachmentVO uploadAttachment(Long handoverId, MultipartFile file) {
        getWritableDraft(handoverId);
        if (file == null || file.isEmpty()) {
            throw new ServiceException("请选择要上传的附件");
        }
        String originalName = StringUtils.hasText(file.getOriginalFilename())
                ? Paths.get(file.getOriginalFilename()).getFileName().toString() : "附件";
        originalName = originalName.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_");
        if (originalName.length() > 120) {
            originalName = originalName.substring(originalName.length() - 120);
        }
        String suffix = "";
        int dot = originalName.lastIndexOf('.');
        if (dot >= 0) {
            suffix = originalName.substring(dot);
        }
        String storedName = UUID.randomUUID().toString().replace("-", "") + suffix;
        Path root = attachmentRoot();
        try {
            Files.createDirectories(root);
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, root.resolve(storedName), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new ServiceException("附件保存失败");
        }
        DutyHandoverAttachment attachment = new DutyHandoverAttachment();
        attachment.setHandoverId(handoverId);
        attachment.setFileName(originalName);
        attachment.setStoredName(storedName);
        attachment.setFileSize(file.getSize());
        attachment.setContentType(file.getContentType());
        attachment.setUploadedBy(requireUserId());
        attachment.setCreateTime(LocalDateTime.now());
        attachmentMapper.insert(attachment);
        return toAttachmentVO(attachment);
    }

    @Override
    public ResponseEntity<Resource> downloadAttachment(Long attachmentId) {
        DutyHandoverAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("附件不存在");
        }
        getReadable(attachment.getHandoverId());
        Path file = attachmentRoot().resolve(attachment.getStoredName()).normalize();
        if (!file.startsWith(attachmentRoot()) || !Files.exists(file)) {
            throw new ServiceException("附件文件不存在");
        }
        try {
            InputStream inputStream = Files.newInputStream(file);
            String encodedName = URLEncoder.encode(attachment.getFileName(), StandardCharsets.UTF_8)
                    .replace("+", "%20");
            MediaType mediaType = StringUtils.hasText(attachment.getContentType())
                    ? MediaType.parseMediaType(attachment.getContentType()) : MediaType.APPLICATION_OCTET_STREAM;
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedName)
                    .contentType(mediaType)
                    .body(new InputStreamResource(inputStream));
        } catch (IOException e) {
            throw new ServiceException("附件读取失败");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDraft(Long handoverId) {
        DutyHandover handover = getWritableDraft(handoverId);
        if (!STATUS_DRAFT.equals(handover.getHandoverStatus())) {
            throw new ServiceException("已提交过的交接单不能删除，请补正后重新提交");
        }
        removeAttachments(handoverId);
        itemMapper.delete(new LambdaQueryWrapper<DutyHandoverItem>()
                .eq(DutyHandoverItem::getHandoverId, handoverId));
        handoverMapper.deleteById(handover.getHandoverId());
    }

    @Override
    public List<UserOption> leaderCandidates() {
        Long orgId = requireCurrentOrgId();
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getOrgId, orgId)
                .eq(SysUser::getStatus, 1)
                .orderByAsc(SysUser::getUserId));
        List<UserOption> result = new ArrayList<>();
        for (SysUser user : users) {
            if (!Objects.equals(user.getUserId(), requireUserId()) && isEligibleIncoming(user.getUserId())) {
                UserOption option = new UserOption();
                option.setUserId(user.getUserId());
                option.setNickName(user.getNickName());
                option.setOrgId(user.getOrgId());
                option.setDeptId(user.getDeptId());
                result.add(option);
            }
        }
        return result;
    }

    /**
     * 汇总当前单位未闭环且未被其他在途交接单收录的记录。
     */
    private void collectUnclosedRecords(DutyHandover handover) {
        List<DutyHandover> activeHandovers = handoverMapper.selectList(new LambdaQueryWrapper<DutyHandover>()
                .eq(DutyHandover::getOrgId, handover.getOrgId())
                .in(DutyHandover::getHandoverStatus, List.of(STATUS_DRAFT, STATUS_REVIEW, STATUS_PENDING, STATUS_RETURNED)));
        Set<Long> activeIds = activeHandovers.stream().map(DutyHandover::getHandoverId).collect(Collectors.toSet());
        activeIds.remove(handover.getHandoverId());
        Set<Long> claimedRecordIds = new HashSet<>();
        if (!activeIds.isEmpty()) {
            claimedRecordIds.addAll(itemMapper.selectList(new LambdaQueryWrapper<DutyHandoverItem>()
                            .in(DutyHandoverItem::getHandoverId, activeIds)
                            .isNotNull(DutyHandoverItem::getRecordId))
                    .stream().map(DutyHandoverItem::getRecordId).collect(Collectors.toSet()));
        }
        List<DutyRecord> records = recordMapper.selectList(new LambdaQueryWrapper<DutyRecord>()
                .eq(DutyRecord::getOrgId, handover.getOrgId())
                .in(DutyRecord::getRecordStatus, List.of("PENDING", "PROCESSING", "PENDING_REVIEW"))
                .orderByDesc(DutyRecord::getFocusFlag)
                .orderByDesc(DutyRecord::getHappenTime));
        int sort = 0;
        int focus = 0;
        int total = 0;
        for (DutyRecord record : records) {
            if (claimedRecordIds.contains(record.getRecordId())) {
                continue;
            }
            DutyHandoverItem item = new DutyHandoverItem();
            item.setHandoverId(handover.getHandoverId());
            item.setRecordId(record.getRecordId());
            boolean focusFlag = Boolean.TRUE.equals(record.getFocusFlag());
            item.setItemGroup(focusFlag ? "FOCUS" : "UNCLOSED");
            item.setManualFlag(false);
            item.setRecordNo(record.getRecordNo());
            item.setRecordTitle(record.getRecordTitle());
            item.setRecordStatus(record.getRecordStatus());
            item.setSource(record.getSource());
            item.setOwnerName(record.getOwnerName());
            item.setAssigneeName(record.getAssigneeName());
            item.setFocusFlag(focusFlag);
            item.setCheckedFlag(false);
            item.setSortOrder(sort++);
            item.setCreateTime(LocalDateTime.now());
            itemMapper.insert(item);
            total++;
            if (focusFlag) {
                focus++;
            }
        }
        handover.setItemTotal(total);
        handover.setFocusTotal(focus);
        handoverMapper.updateById(handover);
    }

    private void refreshCounts(DutyHandover handover) {
        List<DutyHandoverItem> items = loadItems(handover.getHandoverId());
        handover.setItemTotal(items.size());
        handover.setFocusTotal((int) items.stream()
                .filter(item -> "FOCUS".equals(item.getItemGroup())).count());
        handoverMapper.updateById(handover);
    }

    private int nextSortOrder(Long handoverId) {
        List<DutyHandoverItem> items = loadItems(handoverId);
        return items.stream().map(DutyHandoverItem::getSortOrder)
                .filter(Objects::nonNull).max(Integer::compareTo).orElse(0) + 1;
    }

    private void fillShift(DutyHandover handover, Long orgId, LocalDateTime now) {
        List<DutyShift> shifts = shiftMapper.selectList(new LambdaQueryWrapper<DutyShift>()
                .eq(DutyShift::getOrgId, orgId)
                .eq(DutyShift::getStatus, 1)
                .orderByAsc(DutyShift::getSortOrder));
        LocalTime time = now.toLocalTime();
        DutyShift matched = shifts.stream().filter(shift -> covers(shift, time)).findFirst().orElse(null);
        handover.setShiftId(matched == null ? null : matched.getShiftId());
        handover.setShiftName(matched == null ? "未匹配班次" : matched.getShiftName());
    }

    private boolean covers(DutyShift shift, LocalTime time) {
        if (shift.getStartTime() == null || shift.getEndTime() == null) {
            return false;
        }
        if (Integer.valueOf(1).equals(shift.getCrossDay())) {
            return !time.isBefore(shift.getStartTime()) || time.isBefore(shift.getEndTime());
        }
        return !time.isBefore(shift.getStartTime()) && time.isBefore(shift.getEndTime());
    }

    private String nextHandoverNo(Long orgId, LocalDateTime now) {
        String prefix = "JJ-" + now.format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        String latest = handoverMapper.selectMaxHandoverNo(orgId, prefix);
        int next = 1;
        if (StringUtils.hasText(latest)) {
            try {
                next = Integer.parseInt(latest.substring(latest.lastIndexOf('-') + 1)) + 1;
            } catch (NumberFormatException ignored) {
                next = 1;
            }
        }
        return prefix + String.format("%03d", next);
    }

    private DutyHandover getReadable(Long handoverId) {
        DutyHandover handover = handoverMapper.selectById(handoverId);
        if (handover == null) {
            throw new ServiceException("交接单不存在或已被删除");
        }
        if (!readableOrgIds().contains(handover.getOrgId())) {
            throw new AccessDeniedException("无权访问其他单位的交接单");
        }
        return handover;
    }

    private DutyHandover getCurrentOrg(Long handoverId) {
        assertLocalView();
        DutyHandover handover = handoverMapper.selectOne(new LambdaQueryWrapper<DutyHandover>()
                .eq(DutyHandover::getHandoverId, handoverId)
                .eq(DutyHandover::getOrgId, requireCurrentOrgId())
                .last("FOR UPDATE"));
        if (handover == null) {
            throw new ServiceException("交接单不存在或不属于当前单位");
        }
        return handover;
    }

    private void assertLocalView() {
        if (isReadOnly()) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
    }

    private boolean isReadOnly() {
        return SecurityUtils.getCurrentIncludeChildren().orElse(false);
    }

    private DutyHandover getWritableDraft(Long handoverId) {
        DutyHandover handover = getCurrentOrg(handoverId);
        assertManager();
        if (!Objects.equals(handover.getOutgoingLeaderId(), requireUserId())) {
            throw new AccessDeniedException("只有交班人可以编辑交接单");
        }
        if (!STATUS_DRAFT.equals(handover.getHandoverStatus()) && !STATUS_RETURNED.equals(handover.getHandoverStatus())) {
            throw new ServiceException("只有草稿或退回补正的交接单可以编辑");
        }
        return handover;
    }

    private Set<Long> readableOrgIds() {
        Long orgId = requireCurrentOrgId();
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            return orgScopeService.getOrgAndDescendantIds(orgId);
        }
        return Set.of(orgId);
    }

    private void assertManager() {
        if (currentRoles(requireUserId()).stream().noneMatch(MANAGER_ROLES::contains)) {
            throw new AccessDeniedException("仅值班长或管理员可以操作交接班");
        }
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

    private String requireUserName(Long userId) {
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : user.getNickName();
    }

    private List<DutyHandoverItem> loadItems(Long handoverId) {
        return itemMapper.selectList(new LambdaQueryWrapper<DutyHandoverItem>()
                .eq(DutyHandoverItem::getHandoverId, handoverId)
                .orderByAsc(DutyHandoverItem::getSortOrder)
                .orderByAsc(DutyHandoverItem::getItemId));
    }

    private void removeAttachments(Long handoverId) {
        List<DutyHandoverAttachment> attachments = attachmentMapper.selectList(
                new LambdaQueryWrapper<DutyHandoverAttachment>()
                        .eq(DutyHandoverAttachment::getHandoverId, handoverId));
        for (DutyHandoverAttachment attachment : attachments) {
            try {
                Path file = attachmentRoot().resolve(attachment.getStoredName()).normalize();
                if (file.startsWith(attachmentRoot())) {
                    Files.deleteIfExists(file);
                }
            } catch (IOException ignored) {
                // 文件清理失败不阻断业务数据删除
            }
            attachmentMapper.deleteById(attachment.getAttachmentId());
        }
    }

    private Path attachmentRoot() {
        return Paths.get(uploadDir, "duty-handover").toAbsolutePath().normalize();
    }

    private String urgency(DutyHandover handover) {
        LocalDateTime due = handover.getDueAt();
        if (due == null || (!STATUS_REVIEW.equals(handover.getHandoverStatus())
                && !STATUS_PENDING.equals(handover.getHandoverStatus()))) {
            return "NONE";
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        if (!due.isAfter(now)) return "OVERDUE";
        return due.isAfter(now.plusMinutes(30)) ? "NONE" : "DUE_SOON";
    }

    private String pendingAction(DutyHandover handover) {
        if (isReadOnly()) return null;
        Long userId = requireUserId();
        List<String> permissions = SecurityUtils.getCurrentAuthorities();
        boolean outgoing = Objects.equals(handover.getOutgoingLeaderId(), userId);
        boolean incoming = Objects.equals(handover.getIncomingLeaderId(), userId);
        return switch (handover.getHandoverStatus()) {
            case STATUS_REVIEW -> !outgoing && !incoming && permissions.contains(REVIEW_PERMISSION) ? "REVIEW" : null;
            case STATUS_PENDING -> incoming && !outgoing && permissions.contains(SIGN_PERMISSION) ? "SIGN" : null;
            case STATUS_RETURNED -> outgoing && permissions.contains(CREATE_PERMISSION) ? "REVISE" : null;
            default -> null;
        };
    }

    private DutyHandoverVO toVO(DutyHandover handover, boolean detail) {
        DutyHandoverVO vo = new DutyHandoverVO();
        vo.setHandoverId(handover.getHandoverId());
        vo.setHandoverNo(handover.getHandoverNo());
        vo.setHandoverDate(handover.getHandoverDate());
        vo.setShiftId(handover.getShiftId());
        vo.setShiftName(handover.getShiftName());
        vo.setOutgoingLeaderId(handover.getOutgoingLeaderId());
        vo.setOutgoingLeaderName(handover.getOutgoingLeaderName());
        vo.setIncomingLeaderId(handover.getIncomingLeaderId());
        vo.setIncomingLeaderName(handover.getIncomingLeaderName());
        vo.setHandoverStatus(handover.getHandoverStatus());
        vo.setNotes(handover.getNotes());
        vo.setItemTotal(handover.getItemTotal());
        vo.setFocusTotal(handover.getFocusTotal());
        vo.setCheckedTotal(handover.getCheckedTotal());
        vo.setFaceVerified(handover.getFaceVerified());
        vo.setConfirmationMethod(handover.getConfirmationMethod());
        vo.setDueAt(handover.getDueAt());
        vo.setUrgency(urgency(handover));
        vo.setPendingAction(pendingAction(handover));
        vo.setSubmittedAt(handover.getSubmittedAt());
        vo.setConfirmedAt(handover.getConfirmedAt());
        vo.setCreateTime(handover.getCreateTime());
        if (detail) {
            vo.setEvents(handoverMapper.selectEvents(handover.getHandoverId()));
            List<DutyHandoverItem> items = loadItems(handover.getHandoverId());
            Map<Long, DutyRecord> current = loadCurrentRecords(handover.getOrgId(), items);
            vo.setItems(items.stream().map(item -> toItemVO(item,
                    item.getRecordId() == null ? null : current.get(item.getRecordId()))).toList());
            vo.setAttachments(attachmentMapper.selectList(new LambdaQueryWrapper<DutyHandoverAttachment>()
                            .eq(DutyHandoverAttachment::getHandoverId, handover.getHandoverId())
                            .orderByAsc(DutyHandoverAttachment::getAttachmentId))
                    .stream().map(this::toAttachmentVO).collect(Collectors.toList()));
        } else {
            vo.setItems(Collections.emptyList());
            vo.setAttachments(Collections.emptyList());
        }
        return vo;
    }

    private Map<Long, DutyRecord> loadCurrentRecords(Long orgId, List<DutyHandoverItem> items) {
        List<Long> ids = items.stream().map(DutyHandoverItem::getRecordId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return recordMapper.selectList(new LambdaQueryWrapper<DutyRecord>()
                        .eq(DutyRecord::getOrgId, orgId).in(DutyRecord::getRecordId, ids)).stream()
                .collect(Collectors.toMap(DutyRecord::getRecordId, record -> record));
    }

    private DutyHandoverItemVO toItemVO(DutyHandoverItem item, DutyRecord current) {
        DutyHandoverItemVO vo = new DutyHandoverItemVO();
        vo.setItemId(item.getItemId());
        vo.setRecordId(item.getRecordId());
        vo.setItemGroup(item.getItemGroup());
        vo.setManualFlag(item.getManualFlag());
        vo.setRecordNo(item.getRecordNo());
        vo.setRecordTitle(item.getRecordTitle());
        vo.setRecordStatus(item.getRecordStatus());
        vo.setSource(item.getSource());
        vo.setOwnerName(item.getOwnerName());
        vo.setAssigneeName(item.getAssigneeName());
        vo.setFocusFlag(item.getFocusFlag());
        vo.setRemark(item.getRemark());
        vo.setCheckedFlag(item.getCheckedFlag());
        vo.setAssignedToId(item.getAssignedToId());
        vo.setAssignedToName(item.getAssignedToName());
        vo.setAssignedAt(item.getAssignedAt());
        if (current != null) {
            vo.setCurrentRecordStatus(current.getRecordStatus());
            vo.setCurrentAssigneeName(current.getAssigneeName());
            vo.setCurrentReviewStatus(current.getReviewStatus());
        }
        return vo;
    }

    private DutyHandoverAttachmentVO toAttachmentVO(DutyHandoverAttachment attachment) {
        DutyHandoverAttachmentVO vo = new DutyHandoverAttachmentVO();
        vo.setAttachmentId(attachment.getAttachmentId());
        vo.setFileName(attachment.getFileName());
        vo.setFileSize(attachment.getFileSize());
        vo.setContentType(attachment.getContentType());
        return vo;
    }
}
