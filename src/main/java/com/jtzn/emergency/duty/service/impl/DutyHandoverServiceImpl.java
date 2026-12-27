package com.jtzn.emergency.duty.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jtzn.emergency.duty.entity.DutyAssuranceTask;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.entity.DutyComplaintLog;
import com.jtzn.emergency.duty.entity.DutyHandover;
import com.jtzn.emergency.duty.entity.DutyHandoverAttachment;
import com.jtzn.emergency.duty.entity.DutyHandoverItem;
import com.jtzn.emergency.duty.entity.DutyPatrolTask;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.entity.DutyShift;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.mapper.DutyComplaintLogMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverAttachmentMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverItemMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverMapper;
import com.jtzn.emergency.duty.mapper.DutyCallMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolTaskMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.duty.mapper.DutyShiftMapper;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverConfirmRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverDraftRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverItemAddRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyHandoverSubmitRequest;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverAttachmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverItemVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverStatsVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverTrackVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyHandoverVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyPendingShiftVO;
import com.jtzn.emergency.duty.pojo.response.dutySchedule.DutyShiftContextVO;
import com.jtzn.emergency.common.file.AttachmentSecurityPolicy;
import com.jtzn.emergency.common.file.FileStorageService;
import com.jtzn.emergency.duty.service.DutyConfigService;
import com.jtzn.emergency.duty.service.DutyHandoverService;
import com.jtzn.emergency.duty.service.DutyDocumentService;
import com.jtzn.emergency.duty.service.DutyNoticeService;
import com.jtzn.emergency.duty.service.DutyRecordService;
import com.jtzn.emergency.duty.service.DutyScheduleService;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.duty.support.DutyTime;
import com.jtzn.emergency.common.sequence.BizNoGenerator;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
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

    private final DutyHandoverMapper handoverMapper;
    private final DutyHandoverItemMapper itemMapper;
    private final DutyHandoverAttachmentMapper attachmentMapper;
    private final DutyRecordMapper recordMapper;
    private final DutyPatrolTaskMapper patrolTaskMapper;
    private final DutyCallMapper callMapper;
    private final DutyShiftMapper shiftMapper;
    private final SysOrgMapper orgMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final OrgScopeService orgScopeService;
    private final DutyNoticeService dutyNoticeService;
    private final BizNoGenerator bizNoGenerator;
    private final DutyRecordService recordService;
    private final DutyScheduleService scheduleService;
    private final DutyConfigService dutyConfigService;
    private final PasswordEncoder passwordEncoder;
    private final FileStorageService fileStorageService;
    private final com.jtzn.emergency.duty.mapper.DutyAssuranceTaskMapper assuranceTaskMapper;
    private final com.jtzn.emergency.duty.mapper.DutyTransferTaskMapper transferTaskMapper;
    private final DutyDocumentService documentService;

    @Autowired(required = false)
    private com.jtzn.emergency.duty.mapper.DutyComplaintMapper complaintMapper;

    @Autowired(required = false)
    private DutyComplaintLogMapper complaintLogMapper;

    @Autowired(required = false)
    private com.jtzn.emergency.integration.port.EsignPort esignPort;

    /** 值守通用附件单文件大小上限，默认 10MB，可由配置覆盖 */
    @Value("${emergency.file.duty-max-bytes:10485760}")
    private long maxAttachmentBytes;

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
                // 放开自审：持有审核权的交接双方本人也要进待办
                todo.or(q -> q.eq(DutyHandover::getHandoverStatus, STATUS_REVIEW));
            }
            if (permissions.contains(SIGN_PERMISSION)) {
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
    public DutyShiftContextVO shiftContext() {
        return scheduleService.shiftContext();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO createDraft(DutyHandoverDraftRequest request) {
        assertLocalView();
        Long userId = requireUserId();
        Long orgId = requireCurrentOrgId();
        assertManager();
        if (orgMapper.lockDutyConfiguration(orgId) == null) {
            throw new ServiceException("当前机构不存在");
        }
        boolean forShift = request != null && request.getDutyDate() != null && request.getShiftId() != null;
        DutyHandover existing;
        DutyShiftContextVO context;
        String createOpinion;
        if (forShift) {
            existing = handoverMapper.selectOne(new LambdaQueryWrapper<DutyHandover>()
                    .eq(DutyHandover::getOrgId, orgId)
                    .eq(DutyHandover::getHandoverDate, request.getDutyDate())
                    .eq(DutyHandover::getShiftId, request.getShiftId())
                    .eq(DutyHandover::getOutgoingLeaderId, userId)
                    .orderByDesc(DutyHandover::getHandoverId)
                    .last("LIMIT 1"));
            if (existing != null) {
                if (STATUS_CONFIRMED.equals(existing.getHandoverStatus())) {
                    throw new ServiceException("该班次已经交班，无需重复发起");
                }
                return toVO(existing, true);
            }
            assertShiftLeader(orgId, request.getDutyDate(), request.getShiftId(), userId);
            context = scheduleService.shiftContext(request.getDutyDate(), request.getShiftId());
            if (!context.isReady()) {
                throw new ServiceException(StringUtils.hasText(context.getHint())
                        ? context.getHint() : "该班次不在已发布排班内，无法交班");
            }
            createOpinion = "补交 " + request.getDutyDate() + " " + context.getShiftName();
        } else {
            context = scheduleService.shiftContext();
            assertInitiator(context);
            // 按当日与班次复用已有交接单，避免重复建单；已确认的班次不允许再次发起
            LocalDate targetDate = context.isReady() ? context.getDutyDate() : LocalDate.now(BUSINESS_ZONE);
            existing = handoverMapper.selectOne(new LambdaQueryWrapper<DutyHandover>()
                    .eq(DutyHandover::getOrgId, orgId)
                    .eq(DutyHandover::getHandoverDate, targetDate)
                    .eq(context.isReady(), DutyHandover::getShiftId, context.getShiftId())
                    .eq(StringUtils.hasText(context.getShiftName()), DutyHandover::getShiftName,
                            context.getShiftName())
                    .orderByDesc(DutyHandover::getHandoverId)
                    .last("LIMIT 1"));
            if (existing != null) {
                if (STATUS_CONFIRMED.equals(existing.getHandoverStatus())) {
                    throw new ServiceException("当前班次已完成交接，请勿重复发起");
                }
                return toVO(existing, true);
            }
            createOpinion = context.isReady() ? null : "排班未就绪，按值班长身份发起";
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        DutyHandover handover = new DutyHandover();
        handover.setOrgId(orgId);
        handover.setHandoverNo(nextHandoverNo(orgId, now));
        handover.setHandoverDate(context.isReady() ? context.getDutyDate() : now.toLocalDate());
        fillShift(handover, context, orgId, now);
        handover.setOutgoingLeaderId(userId);
        handover.setOutgoingLeaderName(requireUserName(userId));
        handover.setHandoverStatus(STATUS_DRAFT);
        handover.setItemTotal(0);
        handover.setFocusTotal(0);
        handover.setCheckedTotal(0);
        handover.setFaceVerified(false);
        handoverMapper.insert(handover);
        collectUnclosedRecords(handover);
        addEvent(handover, "CREATE", createOpinion, now);
        return toVO(handover, true);
    }

    @Override
    public List<DutyPendingShiftVO> pendingShifts() {
        Long userId = requireUserId();
        Long orgId = requireCurrentOrgId();
        List<DutyPendingShiftVO> shifts = handoverMapper.selectPendingShifts(
                orgId, userId, LocalDateTime.now(BUSINESS_ZONE));
        for (DutyPendingShiftVO shift : shifts) {
            DutyShiftContextVO context = scheduleService.shiftContext(shift.getDutyDate(), shift.getShiftId());
            shift.setNextLeaderId(context.getNextLeaderId());
            shift.setNextLeaderName(context.getNextLeaderName());
            shift.setNextHint(context.getNextHint());
        }
        return shifts;
    }

    @Override
    public List<UserOption> assigneeOptions(Long handoverId) {
        Long orgId = requireCurrentOrgId();
        DutyHandover handover = handoverId == null ? null : getCurrentOrg(handoverId);
        Set<Long> candidateIds = assigneeCandidateIds(orgId, handover);
        if (candidateIds.isEmpty()) {
            return new ArrayList<>();
        }
        List<SysUser> users = userMapper.selectBatchIds(candidateIds).stream()
                .filter(user -> Objects.equals(user.getOrgId(), orgId) && Integer.valueOf(1).equals(user.getStatus()))
                .sorted(Comparator.comparing(SysUser::getUserId))
                .toList();
        List<UserOption> result = new ArrayList<>();
        for (SysUser user : users) {
            UserOption option = new UserOption();
            option.setUserId(user.getUserId());
            option.setNickName(user.getNickName());
            option.setOrgId(user.getOrgId());
            option.setDeptId(user.getDeptId());
            result.add(option);
        }
        return result;
    }

    /**
     * D-19：接班指派候选人 = 接班班组全部成员（优先发布快照，缺失回退当前班组成员）。
     * 解析不到接班班组时回退机构内有记录处理权或交接确认权的启用用户，仍为空则回退全部启用用户，
     * 避免代班场景下「只能指派给本班组组员」把流程卡死。
     *
     * @param orgId    机构ID
     * @param handover 交接单，可为空
     * @return 候选人用户ID
     */
    private Set<Long> assigneeCandidateIds(Long orgId, DutyHandover handover) {
        Set<Long> ids = new LinkedHashSet<>();
        if (handover != null && handover.getHandoverDate() != null && handover.getShiftId() != null) {
            DutyShiftContextVO context = scheduleService.shiftContext(handover.getHandoverDate(), handover.getShiftId());
            if (context.isReady() && context.getNextGroupId() != null) {
                ids.addAll(nextGroupMemberIds(context.getNextGroupId(), context.getNextScheduleId()));
            }
        }
        if (!ids.isEmpty()) {
            return ids;
        }
        ids.addAll(dutyNoticeService.receiversByPermission(orgId, "emg:duty:record:process"));
        ids.addAll(dutyNoticeService.receiversByPermission(orgId, SIGN_PERMISSION));
        if (!ids.isEmpty()) {
            return ids;
        }
        return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getOrgId, orgId)
                        .eq(SysUser::getStatus, 1))
                .stream().map(SysUser::getUserId).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * 接班班组人员：优先发布快照中的历史名单，无快照时回退当前班组成员与组长。
     *
     * @param groupId    接班班组ID
     * @param scheduleId 接班班组所在排班ID，可为空
     * @return 用户ID
     */
    private List<Long> nextGroupMemberIds(Long groupId, Long scheduleId) {
        if (scheduleId != null) {
            List<Long> snapshot = handoverMapper.selectSnapshotMemberIds(scheduleId, groupId);
            if (snapshot != null && !snapshot.isEmpty()) {
                return snapshot;
            }
        }
        List<Long> members = handoverMapper.selectGroupMemberIds(groupId);
        return members == null ? List.of() : members;
    }

    /**
     * 校验指定班次确由当前值班长当班，且班次已经结束。
     *
     * @param orgId    机构ID
     * @param dutyDate 值班日期
     * @param shiftId  班次ID
     * @param userId   当前用户
     */
    private void assertShiftLeader(Long orgId, LocalDate dutyDate, Long shiftId, Long userId) {
        Long scheduledLeader = handoverMapper.selectShiftLeaderId(orgId, dutyDate, shiftId);
        if (!Objects.equals(scheduledLeader, userId)) {
            throw new AccessDeniedException("该班次不是你当班，无法交班");
        }
        LocalDateTime endAt = handoverMapper.selectShiftEndAt(orgId, dutyDate, shiftId);
        if (endAt != null && endAt.isAfter(LocalDateTime.now(BUSINESS_ZONE))) {
            throw new ServiceException("该班次还未结束，暂不能交班");
        }
    }

    /**
     * 交接班只能由值班长办理：排班就绪时必须是当班值班长，未就绪时退化为具备值班长角色的人发起。
     *
     * @param context 当前班次上下文
     */
    private void assertInitiator(DutyShiftContextVO context) {
        Long userId = requireUserId();
        if (!SecurityUtils.hasAuthority("emg:duty:handover:create")) {
            throw new AccessDeniedException("当前账号没有发起交接班的权限");
        }
        if (context.isReady() && !Objects.equals(context.getLeaderId(), userId)) {
            throw new AccessDeniedException("当前班次值班长为 " + displayName(context.getLeaderName())
                    + "，交接班只能由当班值班长发起");
        }
    }

    private String displayName(String name) {
        return StringUtils.hasText(name) ? name : "未设置";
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
        item.setCreateTime(LocalDateTime.now(BUSINESS_ZONE));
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
        // 与排班下一班组长不一致时不再拒绝，改为必须填写代班说明
        Long expected = expectedIncoming(handover);
        boolean substitute = expected != null && !Objects.equals(expected, incoming.getUserId());
        String handoverNote = cleanOpinion(request.getHandoverNote());
        if (substitute && handoverNote == null) {
            throw new ServiceException("接班人与排班下一班组长（" + displayName(requireUserName(expected))
                    + "）不一致，请填写代班说明");
        }
        if (handoverNote != null && handoverNote.length() > 500) {
            throw new ServiceException("代班说明不能超过500字");
        }
        boolean reviewRequired = isReviewRequired(handover.getOrgId());
        // 允许交接双方自审，只要求本机构存在拥有审核权限的启用人员，避免开审核后无人可审卡死
        if (reviewRequired && !handoverMapper.hasReviewer(handover.getOrgId())) {
            throw new ServiceException("当前单位没有交接审核权限的人员，请联系管理员分配审核权限");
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
        handover.setHandoverNote(handoverNote);
        handover.setNotes(notes);
        handover.setHandoverStatus(reviewRequired ? STATUS_REVIEW : STATUS_PENDING);
        handover.setSubmittedAt(now);
        handover.setDueAt(now.plusMinutes(Math.max(1, dueMinutes)));
        handoverMapper.updateById(handover);
        addEvent(handover, resubmitted ? "RESUBMIT" : "SUBMIT",
                substitute ? "代班说明：" + handoverNote : null, now);
        if (reviewRequired) {
            notifySubmitted(handover);
        } else {
            notifyIncomingSign(handover);
        }
        return toVO(handover, true);
    }

    /**
     * 机构是否要求交接主管审核，默认关闭。
     *
     * @param orgId 机构ID
     * @return 是否需要审核
     */
    private boolean isReviewRequired(Long orgId) {
        return Integer.valueOf(1).equals(dutyConfigService.getAttendanceRule(orgId).getHandoverReviewRequired());
    }

    /**
     * 无需主管审核时，提交后直接通知接班人核对签字。
     *
     * @param handover 交接单
     */
    private void notifyIncomingSign(DutyHandover handover) {
        if (handover.getIncomingLeaderId() == null) {
            return;
        }
        dutyNoticeService.push(NoticeMessage.builder()
                .sceneCode("HANDOVER_APPROVED")
                .orgId(handover.getOrgId())
                .bizType("HANDOVER")
                .bizId(handover.getHandoverId())
                .bizPath("/duty/handovers?handoverId=" + handover.getHandoverId())
                .title("交接单 " + handover.getHandoverNo() + " 待签字")
                .content("交接单已提交，请核对交接事项后签字归档")
                .dedupKey("HANDOVER_SIGN:" + handover.getHandoverId() + ":" + System.currentTimeMillis())
                .receiverIds(List.of(handover.getIncomingLeaderId()))
                .excludeUserId(requireUserId())
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO approve(Long handoverId, String opinion) {
        DutyHandover handover = getCurrentOrg(handoverId);
        if (!STATUS_REVIEW.equals(handover.getHandoverStatus())) {
            throw new ServiceException("仅待审核的交接单可以批准");
        }
        assertReviewer(handover);
        SysUser incoming = userMapper.selectById(handover.getIncomingLeaderId());
        if (Objects.equals(handover.getOutgoingLeaderId(), handover.getIncomingLeaderId())
                || incoming == null || !Objects.equals(incoming.getOrgId(), handover.getOrgId())
                || !Integer.valueOf(1).equals(incoming.getStatus()) || !isEligibleIncoming(incoming.getUserId())) {
            throw new ServiceException("接班人不再符合接班条件，请退回补正");
        }
        if (handover.getDueAt() == null) {
            handover.setDueAt(LocalDateTime.now(BUSINESS_ZONE).plusMinutes(Math.max(1, dueMinutes)));
        }
        DutyHandoverVO vo = transition(handover, STATUS_PENDING, "APPROVE", opinion);
        notifyApproved(handover);
        return vo;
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
            assertReviewer(handover);
            action = "REVIEW_RETURN";
        } else if (STATUS_PENDING.equals(handover.getHandoverStatus())) {
            assertIncoming(handover);
            action = "RECEIVE_RETURN";
        } else {
            throw new ServiceException("只有待审核或待签字的交接单可以退回");
        }
        handover.setDueAt(null);
        DutyHandoverVO vo = transition(handover, STATUS_RETURNED, action, opinion);
        notifyReturned(handover, opinion);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO withdraw(Long handoverId) {
        DutyHandover handover = getCurrentOrg(handoverId);
        // 签字前都可撤回：审核中与已提交待接班都允许交班人改
        if (STATUS_CONFIRMED.equals(handover.getHandoverStatus())) {
            throw new ServiceException("已签字归档的交接单不能撤回");
        }
        if (!STATUS_REVIEW.equals(handover.getHandoverStatus())
                && !STATUS_PENDING.equals(handover.getHandoverStatus())) {
            throw new ServiceException("当前状态的交接单无需撤回");
        }
        assertManager();
        if (!Objects.equals(handover.getOutgoingLeaderId(), requireUserId())) {
            throw new AccessDeniedException("只有交班人本人可以撤回交接单");
        }
        handover.setDueAt(null);
        return transition(handover, STATUS_DRAFT, "WITHDRAW", null);
    }

    private DutyHandoverVO transition(DutyHandover handover, String status, String action, String opinion) {
        handover.setHandoverStatus(status);
        handoverMapper.updateById(handover);
        addEvent(handover, action, opinion, LocalDateTime.now(BUSINESS_ZONE));
        return toVO(handover, true);
    }

    private boolean isEligibleIncoming(Long userId) {
        return roleMenuMapper.selectPermissionsByUserId(userId).containsAll(
                List.of(SIGN_PERMISSION, "emg:duty:handover:list"));
    }

    private void assertReviewer(DutyHandover handover) {
        // 允许自审：只校验审核权限码，交接双方本人有审核权也可办理，操作日志留痕
        if (!SecurityUtils.getCurrentAuthorities().contains(REVIEW_PERMISSION)) {
            throw new AccessDeniedException("当前账号没有交接审核权限");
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

    /**
     * 提交后通知独立审核人，排除交接双方与操作人。
     *
     * @param handover 交接单
     */
    private void notifySubmitted(DutyHandover handover) {
        List<Long> reviewers = dutyNoticeService.receiversByPermission(handover.getOrgId(), REVIEW_PERMISSION);
        // 放开自审后交接双方也可能持有审核权，仅排除操作人自己
        Long actorId = requireUserId();
        reviewers.remove(actorId);
        dutyNoticeService.push(NoticeMessage.builder()
                .sceneCode("HANDOVER_SUBMIT")
                .orgId(handover.getOrgId())
                .bizType("HANDOVER")
                .bizId(handover.getHandoverId())
                .bizPath("/duty/handovers?handoverId=" + handover.getHandoverId())
                .title("交接单 " + handover.getHandoverNo() + " 待审核")
                .content(handover.getOutgoingLeaderName() + " 已提交"
                        + (handover.getShiftName() == null ? "" : handover.getShiftName() + " ")
                        + "交接单，请审核")
                .dedupKey("HANDOVER_SUBMIT:" + handover.getHandoverId() + ":" + System.currentTimeMillis())
                .receiverIds(reviewers)
                .excludeUserId(actorId)
                .build());
    }

    /**
     * 审核通过后通知接班人核对签字。
     *
     * @param handover 交接单
     */
    private void notifyApproved(DutyHandover handover) {
        if (handover.getIncomingLeaderId() == null) {
            return;
        }
        dutyNoticeService.push(NoticeMessage.builder()
                .sceneCode("HANDOVER_APPROVED")
                .orgId(handover.getOrgId())
                .bizType("HANDOVER")
                .bizId(handover.getHandoverId())
                .bizPath("/duty/handovers?handoverId=" + handover.getHandoverId())
                .title("交接单 " + handover.getHandoverNo() + " 待签字")
                .content("审核已通过，请核对交接事项后签字归档")
                .dedupKey("HANDOVER_APPROVED:" + handover.getHandoverId() + ":" + System.currentTimeMillis())
                .receiverIds(List.of(handover.getIncomingLeaderId()))
                .excludeUserId(requireUserId())
                .build());
    }

    /**
     * 退回后通知交班人补正。
     *
     * @param handover 交接单
     * @param opinion  退回意见
     */
    private void notifyReturned(DutyHandover handover, String opinion) {
        if (handover.getOutgoingLeaderId() == null) {
            return;
        }
        dutyNoticeService.push(NoticeMessage.builder()
                .sceneCode("HANDOVER_RETURNED")
                .orgId(handover.getOrgId())
                .bizType("HANDOVER")
                .bizId(handover.getHandoverId())
                .bizPath("/duty/handovers?handoverId=" + handover.getHandoverId())
                .title("交接单 " + handover.getHandoverNo() + " 被退回补正")
                .content(opinion)
                .dedupKey("HANDOVER_RETURNED:" + handover.getHandoverId() + ":" + System.currentTimeMillis())
                .receiverIds(List.of(handover.getOutgoingLeaderId()))
                .excludeUserId(requireUserId())
                .build());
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
                || (StringUtils.hasText(request.getSignPassword())
                && !passwordEncoder.matches(request.getSignPassword(), user.getPassword()))) {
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
        handover.setConfirmationMethod("SESSION_SIGN");
        handover.setConfirmedAt(LocalDateTime.now(BUSINESS_ZONE));
        DutyHandoverVO vo = transition(handover, STATUS_CONFIRMED, "CONFIRM", request.getOpinion());
        if (esignPort != null) {
            try {
                esignPort.sign("HANDOVER:" + handover.getHandoverNo(), user.getUserId());
            } catch (RuntimeException ex) {
                // 签章登记失败不阻断交接班确认
            }
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void closeItem(Long handoverId, Long itemId) {
        DutyHandover handover = getCurrentOrg(handoverId);
        if (!STATUS_CONFIRMED.equals(handover.getHandoverStatus())) {
            throw new ServiceException("交接单签字后才可标记闭环");
        }
        assertManager();
        DutyHandoverItem item = itemMapper.selectById(itemId);
        if (item == null || !Objects.equals(item.getHandoverId(), handoverId)) {
            throw new ServiceException("交接事项不存在");
        }
        if (!Boolean.TRUE.equals(item.getManualFlag())) {
            throw new ServiceException("关联业务事项请在原业务模块办理，仅手工补充事项支持直接标记闭环");
        }
        if ("COMPLETED".equals(item.getRecordStatus())) {
            return;
        }
        item.setRecordStatus("COMPLETED");
        itemMapper.updateById(item);
        addEvent(handover, "ITEM_CLOSE", item.getRecordTitle(), LocalDateTime.now(BUSINESS_ZONE));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO assignItem(Long handoverId, Long itemId, DutyHandoverAssignRequest request) {
        DutyHandover handover = getCurrentOrg(handoverId);
        if (!STATUS_CONFIRMED.equals(handover.getHandoverStatus())) {
            throw new ServiceException("交接单签字后才可指派");
        }
        if (!Objects.equals(handover.getIncomingLeaderId(), requireUserId())) {
            throw new AccessDeniedException("只有接班值班长本人可以指派");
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
        // D-19：不再限定「本班组组员」，代班场景下接班班组成员即为合法候选人
        if (!assigneeCandidateIds(handover.getOrgId(), handover).contains(assignee.getUserId())) {
            throw new ServiceException("只能指派给接班班组成员或具备记录处理权的值班人员");
        }
        String source = item.getSource();
        if ("CALL".equals(source) || "DOCUMENT".equals(source)) {
            throw new ServiceException("待登记来电/收发文不支持在交接单直接指派，请点击前往原模块办理");
        }
        if (item.getRecordId() != null) {
            DutyRecord record = recordMapper.selectById(item.getRecordId());
            if (record == null) {
                throw new ServiceException("关联事项不存在或已删除");
            }
            if (!"PENDING".equals(record.getRecordStatus()) && !"PROCESSING".equals(record.getRecordStatus())) {
                throw new ServiceException("仅待处理或处理中的关联事项可以指派");
            }
            // 交接指派已由 emg:duty:handover:assign 校验，内部指派不再二次校验转派权限
            recordService.assignInternal(record.getRecordId(), assignee.getUserId(), "交接班接班指派");
        } else if (item.getSourceRefId() != null && "PATROL".equals(source)) {
            DutyPatrolTask task = patrolTaskMapper.selectById(item.getSourceRefId());
            if (task == null || !Objects.equals(task.getOrgId(), handover.getOrgId())) {
                throw new ServiceException("关联巡查任务不存在或已删除");
            }
            if (!"TODO".equals(task.getTaskStatus())) {
                throw new ServiceException("该巡查任务已执行，不能再改派");
            }
            task.setOwnerId(assignee.getUserId());
            task.setOwnerName(assignee.getNickName());
            patrolTaskMapper.updateById(task);
        } else if (item.getSourceRefId() != null && "ASSURANCE".equals(source)) {
            DutyAssuranceTask task = assuranceTaskMapper.selectById(item.getSourceRefId());
            if (task == null || !Objects.equals(task.getOrgId(), handover.getOrgId())) {
                throw new ServiceException("关联保障任务不存在或已删除");
            }
            if (!Set.of("ASSIGNED", "IN_PROGRESS", "RETURNED").contains(task.getStatus())) {
                throw new ServiceException("该保障任务当前状态不可改派");
            }
            task.setOwnerId(assignee.getUserId());
            task.setOwnerName(assignee.getNickName());
            assuranceTaskMapper.updateById(task);
        } else if (item.getSourceRefId() != null && "TRANSFER".equals(source)) {
            DutyTransferTask task = transferTaskMapper.selectById(item.getSourceRefId());
            if (task == null || !Objects.equals(task.getOrgId(), handover.getOrgId())) {
                throw new ServiceException("关联转接咨诉不存在或已删除");
            }
            if (!Set.of("ASSIGNED", "IN_PROGRESS").contains(task.getStatus())) {
                throw new ServiceException("该转接咨诉当前状态不可改派");
            }
            var transferCandidates = transferTaskMapper.selectCandidates(handover.getOrgId());
            boolean eligible = transferCandidates != null && transferCandidates.stream()
                    .anyMatch(candidate -> Objects.equals(candidate.userId(), assignee.getUserId()));
            if (!eligible) {
                throw new ServiceException("指派对象需具备转接咨诉办理权限");
            }
            task.setAssigneeId(assignee.getUserId());
            task.setAssigneeName(assignee.getNickName());
            transferTaskMapper.updateById(task);
        } else if (item.getSourceRefId() != null && "COMPLAINT".equals(source)) {
            if (complaintMapper == null) {
                throw new ServiceException("投诉工单模块未启用，无法指派");
            }
            DutyComplaint ticket = complaintMapper.selectById(item.getSourceRefId());
            if (ticket == null || !Objects.equals(ticket.getOrgId(), handover.getOrgId())) {
                throw new ServiceException("关联投诉工单不存在或已删除");
            }
            if (!Set.of("ACCEPTED", "ASSIGNED", "INVESTIGATING").contains(ticket.getStatus())) {
                throw new ServiceException("该投诉工单已处理完成，不能再改派");
            }
            var complaintCandidates = complaintMapper.selectCandidates(handover.getOrgId(), assignee.getUserId());
            boolean eligible = complaintCandidates != null && complaintCandidates.stream()
                    .anyMatch(candidate -> Objects.equals(candidate.userId(), assignee.getUserId()));
            if (!eligible) {
                throw new ServiceException("指派对象需具备投诉工单办理权限");
            }
            ticket.setAssigneeId(assignee.getUserId());
            ticket.setAssigneeName(assignee.getNickName());
            if ("ACCEPTED".equals(ticket.getStatus())) {
                ticket.setStatus("ASSIGNED");
            }
            complaintMapper.updateById(ticket);
            if (complaintLogMapper != null) {
                DutyComplaintLog entry = new DutyComplaintLog();
                entry.setOrgId(handover.getOrgId());
                entry.setComplaintId(ticket.getComplaintId());
                entry.setAction("ASSIGN");
                SysUser operator = userMapper.selectById(requireUserId());
                entry.setActorName(operator == null ? null : operator.getNickName());
                entry.setAssigneeName(assignee.getNickName());
                entry.setRemark("交接班接班指派");
                complaintLogMapper.insert(entry);
            }
        }
        item.setAssignedToId(assignee.getUserId());
        item.setAssignedToName(assignee.getNickName());
        item.setAssignedAt(LocalDateTime.now(BUSINESS_ZONE));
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
        if (file.getSize() > maxAttachmentBytes) {
            throw new ServiceException("单个附件不能超过 " + (maxAttachmentBytes / 1024 / 1024) + "MB");
        }
        FileStorageService.StoredFile stored = fileStorageService.store(file, "duty-handover");
        String storedName = stored.storedName();
        DutyHandoverAttachment attachment = new DutyHandoverAttachment();
        attachment.setHandoverId(handoverId);
        attachment.setFileName(stored.originalName());
        attachment.setStoredName(storedName);
        attachment.setFileSize(stored.size());
        attachment.setContentType(stored.contentType());
        attachment.setUploadedBy(requireUserId());
        attachment.setCreateTime(LocalDateTime.now(DutyTime.BUSINESS_ZONE));
        try {
            attachmentMapper.insert(attachment);
        } catch (RuntimeException ex) {
            // 附件表登记失败必须清理已落盘文件，避免孤儿文件堆积
            fileStorageService.delete("duty-handover/" + storedName);
            throw ex;
        }
        return toAttachmentVO(attachment);
    }

    @Override
    public ResponseEntity<Resource> downloadAttachment(Long attachmentId) {
        DutyHandoverAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("附件不存在");
        }
        getReadable(attachment.getHandoverId());
        InputStream inputStream = fileStorageService.openStream("duty-handover/" + attachment.getStoredName());
        // 统一按扩展名映射安全媒体类型，不信任库里存的历史 contentType
        return AttachmentSecurityPolicy.applyDownloadHeaders(ResponseEntity.ok(), attachment.getFileName())
                .body(new InputStreamResource(inputStream));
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
    public List<UserOption> leaderCandidates(Long handoverId) {
        Long orgId = requireCurrentOrgId();
        Long selfId = requireUserId();
        Long expected = expectedIncoming(handoverId == null ? null : getReadable(handoverId));
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getOrgId, orgId)
                .eq(SysUser::getStatus, 1)
                .orderByAsc(SysUser::getUserId));
        List<UserOption> result = new ArrayList<>();
        for (SysUser user : users) {
            if (Objects.equals(user.getUserId(), selfId) || !isEligibleIncoming(user.getUserId())) {
                continue;
            }
            UserOption option = new UserOption();
            option.setUserId(user.getUserId());
            option.setNickName(user.getNickName());
            option.setOrgId(user.getOrgId());
            option.setDeptId(user.getDeptId());
            result.add(option);
        }
        // 排班下一班组长置顶推荐，其余按姓名排序；排班未就绪或该组长不可签时只按姓名排
        result.sort(Comparator.comparing((UserOption option) -> !Objects.equals(option.getUserId(), expected))
                .thenComparing(UserOption::getNickName, Comparator.nullsLast(String::compareTo)));
        return result;
    }

    /**
     * 按排班应当接班的值班长：下一班班组组长且具备签字权限；排班未就绪或与交班人同一人时不做约束。
     *
     * @param handover 交接单，为空时按当前时刻解析
     * @return 接班值班长ID，不约束时为 null
     */
    private Long expectedIncoming(DutyHandover handover) {
        DutyShiftContextVO context = handover == null || handover.getShiftId() == null
                ? scheduleService.shiftContext()
                : scheduleService.shiftContext(handover.getHandoverDate(), handover.getShiftId());
        if (!context.isReady() || context.getNextLeaderId() == null
                || Objects.equals(context.getNextLeaderId(), handover == null ? requireUserId() : handover.getOutgoingLeaderId())
                || !isEligibleIncoming(context.getNextLeaderId())) {
            return null;
        }
        return context.getNextLeaderId();
    }

    /**
     * 把「本单应当接班的值班长」填进 VO：按交接单自身的日期与班次解析，
     * 避免前端用当前时刻推算导致过零点、补交场景下前后端推荐对象打架。
     *
     * @param vo       交接单响应
     * @param handover 交接单实体
     */
    private void fillExpectedIncoming(DutyHandoverVO vo, DutyHandover handover) {
        if (handover.getHandoverDate() == null || handover.getShiftId() == null) {
            return;
        }
        DutyShiftContextVO context;
        try {
            context = scheduleService.shiftContext(handover.getHandoverDate(), handover.getShiftId());
        } catch (RuntimeException ex) {
            return;
        }
        if (context == null) {
            return;
        }
        // 审核开关跟随本单所属班次，避免前端用“当前时段”的开关渲染历史单
        vo.setReviewRequired(context.isReviewRequired());
        if (!context.isReady() || context.getNextLeaderId() == null
                || Objects.equals(context.getNextLeaderId(), handover.getOutgoingLeaderId())) {
            return;
        }
        vo.setExpectedIncomingLeaderId(context.getNextLeaderId());
        vo.setExpectedIncomingLeaderName(context.getNextLeaderName());
    }

    private SysUser eligibleUser(Long userId, Long orgId) {
        SysUser user = userMapper.selectById(userId);
        return user != null && Objects.equals(user.getOrgId(), orgId) && Integer.valueOf(1).equals(user.getStatus())
                ? user : null;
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
        // 外置模块（投诉工单/转接咨诉/保障任务）由各自专用采集方法汇总，信息记录镜像在此过滤以实现交接班零重复
        Set<String> mirroredSources = Set.of("CUSTOMER", "TRANSFER", "ASSURANCE");
        Set<Long> externalLinkedRecordIds = new HashSet<>();
        if (complaintMapper != null) {
            List<com.jtzn.emergency.duty.entity.DutyComplaint> openTickets = complaintMapper.selectList(
                    new LambdaQueryWrapper<com.jtzn.emergency.duty.entity.DutyComplaint>()
                            .eq(com.jtzn.emergency.duty.entity.DutyComplaint::getOrgId, handover.getOrgId())
                            .notIn(com.jtzn.emergency.duty.entity.DutyComplaint::getStatus, List.of("CLOSED", "CANCELLED"))
                            .isNotNull(com.jtzn.emergency.duty.entity.DutyComplaint::getRecordId));
            if (openTickets != null) {
                openTickets.forEach(ticket -> externalLinkedRecordIds.add(ticket.getRecordId()));
            }
        }
        if (transferTaskMapper != null) {
            List<com.jtzn.emergency.duty.entity.DutyTransferTask> openTransfers = transferTaskMapper.selectList(
                    new LambdaQueryWrapper<com.jtzn.emergency.duty.entity.DutyTransferTask>()
                            .eq(com.jtzn.emergency.duty.entity.DutyTransferTask::getOrgId, handover.getOrgId())
                            .notIn(com.jtzn.emergency.duty.entity.DutyTransferTask::getStatus, List.of("CLOSED", "CANCELLED"))
                            .isNotNull(com.jtzn.emergency.duty.entity.DutyTransferTask::getRecordId));
            if (openTransfers != null) {
                openTransfers.forEach(task -> externalLinkedRecordIds.add(task.getRecordId()));
            }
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
            if (claimedRecordIds.contains(record.getRecordId())
                    || mirroredSources.contains(record.getSource())
                    || externalLinkedRecordIds.contains(record.getRecordId())) {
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
            item.setCreateTime(LocalDateTime.now(BUSINESS_ZONE));
            itemMapper.insert(item);
            total++;
            if (focusFlag) {
                focus++;
            }
        }
        total += collectPendingPatrolTasks(handover, activeIds, sort);
        int sortAfterPatrol = sort + total;
        // 待登记来电必须交班，否则下一班看不到尚未登记的来电
        total += collectWaitingCalls(handover, activeIds, sortAfterPatrol);
        sortAfterPatrol = sort + total;
        // 保障任务 / 转接咨诉 / 待办公文一并交班，彻底杜绝交接漏项
        total += collectOpenAssuranceTasks(handover, activeIds, sortAfterPatrol);
        sortAfterPatrol = sort + total;
        total += collectOpenTransfers(handover, activeIds, sortAfterPatrol);
        sortAfterPatrol = sort + total;
        total += collectOpenComplaints(handover, activeIds, sortAfterPatrol);
        sortAfterPatrol = sort + total;
        total += collectPendingDocuments(handover, activeIds, sortAfterPatrol);
        handover.setItemTotal(total);
        handover.setFocusTotal(focus);
        handoverMapper.updateById(handover);
    }

    /**
     * 待登记来电一并交班：只汇总当前机构仍为 WAITING 的通话，
     * 并排除已被其他在途交接单以 source = CALL 认领的来电，避免重复交接。
     *
     * @param handover          交接单
     * @param activeHandoverIds 其它在途交接单
     * @param sortOrder         起始排序
     * @return 新增条数
     */
    private int collectWaitingCalls(DutyHandover handover, Set<Long> activeHandoverIds, int sortOrder) {
        Set<Long> claimed = activeHandoverIds.isEmpty() ? Set.of()
                : itemMapper.selectList(new LambdaQueryWrapper<DutyHandoverItem>()
                        .in(DutyHandoverItem::getHandoverId, activeHandoverIds)
                        .eq(DutyHandoverItem::getSource, "CALL")
                        .isNotNull(DutyHandoverItem::getSourceRefId))
                .stream().map(DutyHandoverItem::getSourceRefId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<com.jtzn.emergency.duty.entity.DutyCall> calls = callMapper.selectList(
                new LambdaQueryWrapper<com.jtzn.emergency.duty.entity.DutyCall>()
                        .eq(com.jtzn.emergency.duty.entity.DutyCall::getOrgId, handover.getOrgId())
                        .eq(com.jtzn.emergency.duty.entity.DutyCall::getCallStatus, "WAITING")
                        .orderByAsc(com.jtzn.emergency.duty.entity.DutyCall::getCallTime));
        int count = 0;
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        for (com.jtzn.emergency.duty.entity.DutyCall call : calls) {
            if (claimed.contains(call.getCallId())) {
                continue;
            }
            DutyHandoverItem item = new DutyHandoverItem();
            item.setHandoverId(handover.getHandoverId());
            item.setSource("CALL");
            item.setSourceRefId(call.getCallId());
            item.setItemGroup("UNCLOSED");
            item.setManualFlag(false);
            item.setRecordNo(StringUtils.hasText(call.getWorkOrderNo())
                    ? call.getWorkOrderNo() : "CALL-" + call.getCallId());
            item.setRecordTitle((StringUtils.hasText(call.getCallerName()) ? call.getCallerName() : "未知来电")
                    + " · " + (StringUtils.hasText(call.getCallSummary())
                    ? abbreviate(call.getCallSummary(), 40) : "待登记通话"));
            item.setRecordStatus("WAITING");
            item.setOwnerName(call.getReceiverName());
            item.setRemark(("CUSTOMER".equals(call.getChannel()) ? "客服" : "语音") + "来电尚未登记");
            item.setFocusFlag(false);
            item.setCheckedFlag(false);
            item.setSortOrder(sortOrder++);
            item.setCreateTime(now);
            itemMapper.insert(item);
            count++;
        }
        return count;
    }

    /**
     * 截断长文本，避免交接事项标题超出列宽。
     */
    private String abbreviate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength) + "…";
    }

    /**
     * 未办结的保障任务一并交班。
     *
     * @param handover         交接单
     * @param activeHandoverIds 其它在途交接单
     * @param sortOrder        起始排序
     * @return 新增条数
     */
    private int collectOpenAssuranceTasks(DutyHandover handover, Set<Long> activeHandoverIds, int sortOrder) {
        Set<Long> claimed = activeHandoverIds.isEmpty() ? Set.of()
                : itemMapper.selectList(new LambdaQueryWrapper<DutyHandoverItem>()
                        .in(DutyHandoverItem::getHandoverId, activeHandoverIds)
                        .eq(DutyHandoverItem::getSource, "ASSURANCE")
                        .isNotNull(DutyHandoverItem::getSourceRefId))
                .stream().map(DutyHandoverItem::getSourceRefId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<com.jtzn.emergency.duty.entity.DutyAssuranceTask> tasks = assuranceTaskMapper.selectList(
                new LambdaQueryWrapper<com.jtzn.emergency.duty.entity.DutyAssuranceTask>()
                        .eq(com.jtzn.emergency.duty.entity.DutyAssuranceTask::getOrgId, handover.getOrgId())
                        .in(com.jtzn.emergency.duty.entity.DutyAssuranceTask::getStatus,
                                List.of("ASSIGNED", "IN_PROGRESS", "RETURNED", "PENDING_ACCEPT"))
                        .orderByAsc(com.jtzn.emergency.duty.entity.DutyAssuranceTask::getDueAt));
        int count = 0;
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        for (com.jtzn.emergency.duty.entity.DutyAssuranceTask task : tasks) {
            if (claimed.contains(task.getTaskId())) {
                continue;
            }
            DutyHandoverItem item = new DutyHandoverItem();
            item.setHandoverId(handover.getHandoverId());
            item.setSourceRefId(task.getTaskId());
            item.setItemGroup("UNCLOSED");
            item.setManualFlag(false);
            item.setRecordNo(task.getTaskNo());
            item.setRecordTitle(task.getTitle());
            item.setRecordStatus(task.getStatus());
            item.setSource("ASSURANCE");
            item.setOwnerName(task.getOwnerName());
            item.setAssigneeName(task.getOwnerName());
            item.setFocusFlag(false);
            item.setCheckedFlag(false);
            item.setRemark(task.getDueAt() == null ? "保障任务未办结"
                    : "时限 " + task.getDueAt().format(DateTimeFormatter.ofPattern("MM-dd HH:mm")) + "，尚未办结");
            item.setSortOrder(sortOrder++);
            item.setCreateTime(now);
            itemMapper.insert(item);
            count++;
        }
        return count;
    }

    /**
     * 未闭环的转接咨诉一并交班。
     *
     * @param handover          交接单
     * @param activeHandoverIds 其它在途交接单
     * @param sortOrder         起始排序
     * @return 新增条数
     */
    private int collectOpenTransfers(DutyHandover handover, Set<Long> activeHandoverIds, int sortOrder) {
        Set<Long> claimed = activeHandoverIds.isEmpty() ? Set.of()
                : itemMapper.selectList(new LambdaQueryWrapper<DutyHandoverItem>()
                        .in(DutyHandoverItem::getHandoverId, activeHandoverIds)
                        .eq(DutyHandoverItem::getSource, "TRANSFER")
                        .isNotNull(DutyHandoverItem::getSourceRefId))
                .stream().map(DutyHandoverItem::getSourceRefId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<com.jtzn.emergency.duty.entity.DutyTransferTask> tasks = transferTaskMapper.selectList(
                new LambdaQueryWrapper<com.jtzn.emergency.duty.entity.DutyTransferTask>()
                        .eq(com.jtzn.emergency.duty.entity.DutyTransferTask::getOrgId, handover.getOrgId())
                        .notIn(com.jtzn.emergency.duty.entity.DutyTransferTask::getStatus,
                                List.of("CLOSED", "CANCELLED"))
                        .orderByAsc(com.jtzn.emergency.duty.entity.DutyTransferTask::getDueAt));
        int count = 0;
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        for (com.jtzn.emergency.duty.entity.DutyTransferTask task : tasks) {
            if (claimed.contains(task.getTaskId())) {
                continue;
            }
            DutyHandoverItem item = new DutyHandoverItem();
            item.setHandoverId(handover.getHandoverId());
            item.setSourceRefId(task.getTaskId());
            item.setItemGroup("UNCLOSED");
            item.setManualFlag(false);
            item.setRecordNo(task.getTaskNo());
            item.setRecordTitle(task.getTitle());
            item.setRecordStatus(task.getStatus());
            item.setSource("TRANSFER");
            item.setAssigneeName(task.getAssigneeName());
            item.setFocusFlag(false);
            item.setCheckedFlag(false);
            item.setRemark(task.getDueAt() == null ? "转接咨诉未闭环"
                    : "时限 " + task.getDueAt().format(DateTimeFormatter.ofPattern("MM-dd HH:mm")) + "，尚未闭环");
            item.setSortOrder(sortOrder++);
            item.setCreateTime(now);
            itemMapper.insert(item);
            count++;
        }
        return count;
    }

    /**
     * 未关闭/未作废的投诉工单一并交班。
     */
    private int collectOpenComplaints(DutyHandover handover, Set<Long> activeHandoverIds, int sortOrder) {
        if (complaintMapper == null) {
            return 0;
        }
        Set<Long> claimed = activeHandoverIds.isEmpty() ? Set.of()
                : itemMapper.selectList(new LambdaQueryWrapper<DutyHandoverItem>()
                        .in(DutyHandoverItem::getHandoverId, activeHandoverIds)
                        .eq(DutyHandoverItem::getSource, "COMPLAINT")
                        .isNotNull(DutyHandoverItem::getSourceRefId))
                .stream().map(DutyHandoverItem::getSourceRefId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<com.jtzn.emergency.duty.entity.DutyComplaint> tickets = complaintMapper.selectList(
                new LambdaQueryWrapper<com.jtzn.emergency.duty.entity.DutyComplaint>()
                        .eq(com.jtzn.emergency.duty.entity.DutyComplaint::getOrgId, handover.getOrgId())
                        .notIn(com.jtzn.emergency.duty.entity.DutyComplaint::getStatus, List.of("CLOSED", "CANCELLED"))
                        .orderByAsc(com.jtzn.emergency.duty.entity.DutyComplaint::getComplaintTime));
        int count = 0;
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        for (com.jtzn.emergency.duty.entity.DutyComplaint ticket : tickets) {
            if (claimed.contains(ticket.getComplaintId())) {
                continue;
            }
            DutyHandoverItem item = new DutyHandoverItem();
            item.setHandoverId(handover.getHandoverId());
            item.setSourceRefId(ticket.getComplaintId());
            item.setItemGroup("UNCLOSED");
            item.setManualFlag(false);
            item.setRecordNo(ticket.getComplaintNo());
            item.setRecordTitle(ticket.getTitle());
            item.setRecordStatus(ticket.getStatus());
            item.setSource("COMPLAINT");
            item.setAssigneeName(ticket.getAssigneeName());
            item.setFocusFlag(false);
            item.setCheckedFlag(false);
            item.setRemark("投诉工单尚未办结");
            item.setSortOrder(sortOrder++);
            item.setCreateTime(now);
            itemMapper.insert(item);
            count++;
        }
        return count;
    }

    /**
     * 待审批/待签收的收发文一并交班。
     *
     * @param handover          交接单
     * @param activeHandoverIds 其它在途交接单
     * @param sortOrder         起始排序
     * @return 新增条数
     */
    private int collectPendingDocuments(DutyHandover handover, Set<Long> activeHandoverIds, int sortOrder) {
        Set<Long> claimed = activeHandoverIds.isEmpty() ? Set.of()
                : itemMapper.selectList(new LambdaQueryWrapper<DutyHandoverItem>()
                        .in(DutyHandoverItem::getHandoverId, activeHandoverIds)
                        .eq(DutyHandoverItem::getSource, "DOCUMENT")
                        .isNotNull(DutyHandoverItem::getSourceRefId))
                .stream().map(DutyHandoverItem::getSourceRefId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<Map<String, Object>> docs;
        try {
            docs = documentService.pendingHandoverDocs(handover.getOrgId());
        } catch (RuntimeException ex) {
            // 收发文异常绝不阻断交接单生成
            return 0;
        }
        int count = 0;
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        for (Map<String, Object> doc : docs) {
            Object idValue = doc.get("documentId");
            Long docId = idValue instanceof Number number ? number.longValue() : null;
            if (docId == null || claimed.contains(docId)) {
                continue;
            }
            DutyHandoverItem item = new DutyHandoverItem();
            item.setHandoverId(handover.getHandoverId());
            item.setSourceRefId(docId);
            item.setItemGroup("UNCLOSED");
            item.setManualFlag(false);
            item.setRecordNo(String.valueOf(doc.getOrDefault("documentNo", "")));
            item.setRecordTitle(String.valueOf(doc.getOrDefault("title", "收发文")));
            item.setRecordStatus(String.valueOf(doc.getOrDefault("status", "")));
            item.setSource("DOCUMENT");
            item.setFocusFlag(false);
            item.setCheckedFlag(false);
            item.setRemark("PENDING_APPROVAL".equals(String.valueOf(doc.get("status"))) ? "收发文待审批" : "收发文待签收");
            item.setSortOrder(sortOrder++);
            item.setCreateTime(now);
            itemMapper.insert(item);
            count++;
        }
        return count;
    }

    /**
     * 已到时但还没执行的巡查任务一并交给下一班。任务都是到了计划时间才生成的，
     * 所以 TODO 即“该做没做”；被上报后走台账记录那条路，重新汇总时这里自然消失。
     */
    private int collectPendingPatrolTasks(DutyHandover handover, Set<Long> activeHandoverIds, int sortOrder) {
        Set<Long> claimedTaskIds = activeHandoverIds.isEmpty() ? Set.of()
                : itemMapper.selectList(new LambdaQueryWrapper<DutyHandoverItem>()
                        .in(DutyHandoverItem::getHandoverId, activeHandoverIds)
                        .eq(DutyHandoverItem::getSource, "PATROL")
                        .isNotNull(DutyHandoverItem::getSourceRefId))
                .stream().map(DutyHandoverItem::getSourceRefId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        List<DutyPatrolTask> tasks = patrolTaskMapper.selectList(new LambdaQueryWrapper<DutyPatrolTask>()
                .eq(DutyPatrolTask::getOrgId, handover.getOrgId())
                .eq(DutyPatrolTask::getTaskStatus, "TODO")
                // 只交接到点且已生效的巡查任务，未来任务与未审批计划不进交接单
                .and(wrapper -> wrapper.isNull(DutyPatrolTask::getPlanTime)
                        .or().le(DutyPatrolTask::getPlanTime, now))
                .and(wrapper -> wrapper.isNull(DutyPatrolTask::getPlanReviewStatus)
                        .or().eq(DutyPatrolTask::getPlanReviewStatus, "APPROVED"))
                .orderByAsc(DutyPatrolTask::getPlanTime));
        int count = 0;
        for (DutyPatrolTask task : tasks) {
            if (claimedTaskIds.contains(task.getTaskId())) {
                continue;
            }
            boolean video = StringUtils.hasText(task.getCameraCode());
            DutyHandoverItem item = new DutyHandoverItem();
            item.setHandoverId(handover.getHandoverId());
            item.setSourceRefId(task.getTaskId());
            item.setItemGroup("UNCLOSED");
            item.setManualFlag(false);
            item.setRecordNo("PATROL-" + task.getTaskId());
            item.setRecordTitle(task.getPointName() + (video ? "（视频）" : "") + "巡查");
            item.setRecordStatus("TODO");
            item.setSource("PATROL");
            item.setOwnerName(task.getOwnerName());
            item.setFocusFlag(false);
            item.setCheckedFlag(false);
            item.setRemark(task.getPlanTime() == null ? "巡查任务尚未执行"
                    : "计划 " + task.getPlanTime().format(DateTimeFormatter.ofPattern("MM-dd HH:mm")) + "，尚未执行");
            item.setSortOrder(sortOrder++);
            item.setCreateTime(now);
            itemMapper.insert(item);
            count++;
        }
        return count;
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

    private void fillShift(DutyHandover handover, DutyShiftContextVO context, Long orgId, LocalDateTime now) {
        if (context.isReady()) {
            handover.setShiftId(context.getShiftId());
            handover.setShiftName(context.getShiftName());
            return;
        }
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
        // 统一号段发号：按机构、按交接日期原子递增，不再扫最大号
        return bizNoGenerator.nextDailyNo("JJ", orgId, 3, now.toLocalDate());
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

    @Override
    public DutyHandoverStatsVO stats() {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        YearMonth startMonth = YearMonth.from(now).minusMonths(5);
        List<DutyHandover> list = handoverMapper.selectList(new LambdaQueryWrapper<DutyHandover>()
                .in(DutyHandover::getOrgId, readableOrgIds())
                .ge(DutyHandover::getHandoverDate, startMonth.atDay(1)));
        DutyHandoverStatsVO vo = new DutyHandoverStatsVO();
        long total = list.size();
        long confirmed = 0;
        long pendingReview = 0;
        long pendingConfirm = 0;
        long returned = 0;
        long draft = 0;
        long overdue = 0;
        long confirmMinutes = 0;
        long confirmCount = 0;
        Map<String, long[]> monthly = new java.util.LinkedHashMap<>();
        for (int i = 0; i < 6; i++) {
            monthly.put(startMonth.plusMonths(i).toString(), new long[]{0, 0});
        }
        for (DutyHandover handover : list) {
            if (STATUS_CONFIRMED.equals(handover.getHandoverStatus())) {
                confirmed++;
            } else if (STATUS_REVIEW.equals(handover.getHandoverStatus())) {
                pendingReview++;
            } else if (STATUS_PENDING.equals(handover.getHandoverStatus())) {
                pendingConfirm++;
            } else if (STATUS_RETURNED.equals(handover.getHandoverStatus())) {
                returned++;
            } else if (STATUS_DRAFT.equals(handover.getHandoverStatus())) {
                draft++;
            }
            if (!STATUS_CONFIRMED.equals(handover.getHandoverStatus())
                    && handover.getDueAt() != null && handover.getDueAt().isBefore(now)) {
                overdue++;
            }
            if (handover.getSubmittedAt() != null && handover.getConfirmedAt() != null
                    && !handover.getConfirmedAt().isBefore(handover.getSubmittedAt())) {
                confirmMinutes += java.time.Duration.between(
                        handover.getSubmittedAt(), handover.getConfirmedAt()).toMinutes();
                confirmCount++;
            }
            if (handover.getHandoverDate() != null) {
                long[] bucket = monthly.get(YearMonth.from(handover.getHandoverDate()).toString());
                if (bucket != null) {
                    bucket[0]++;
                    if (STATUS_CONFIRMED.equals(handover.getHandoverStatus())) {
                        bucket[1]++;
                    }
                }
            }
        }
        vo.setTotal(total);
        vo.setConfirmed(confirmed);
        vo.setPendingReview(pendingReview);
        vo.setPendingConfirm(pendingConfirm);
        vo.setReturned(returned);
        vo.setDraft(draft);
        vo.setOverdue(overdue);
        vo.setAvgConfirmHours(confirmCount == 0 ? null
                : java.math.BigDecimal.valueOf(confirmMinutes / 60.0 / confirmCount)
                .setScale(1, java.math.RoundingMode.HALF_UP));
        monthly.forEach((month, bucket) -> vo.getMonthly().add(
                new DutyHandoverStatsVO.Trend(month, bucket[0], bucket[1])));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyHandoverVO feedback(Long handoverId, String remark) {
        DutyHandover handover = getCurrentOrg(handoverId);
        if (!STATUS_CONFIRMED.equals(handover.getHandoverStatus())) {
            throw new ServiceException("交接单签字后才可提交反馈");
        }
        Long userId = requireUserId();
        if (!Objects.equals(userId, handover.getOutgoingLeaderId())
                && !Objects.equals(userId, handover.getIncomingLeaderId())) {
            throw new AccessDeniedException("仅交接双方可以提交反馈");
        }
        if (!StringUtils.hasText(remark)) {
            throw new ServiceException("请填写反馈内容");
        }
        addEvent(handover, "FEEDBACK", remark, LocalDateTime.now(BUSINESS_ZONE));
        return toVO(handover, true);
    }

    private Set<Long> readableOrgIds() {
        Long orgId = requireCurrentOrgId();
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            return orgScopeService.getOrgAndDescendantIds(orgId);
        }
        return Set.of(orgId);
    }

    private void assertManager() {
        // 具体动作由接口权限码精确控制，这里只拦完全没有交接班权限的账号
        if (!SecurityUtils.hasAuthority("emg:duty:handover:create")
                && !SecurityUtils.hasAuthority(SIGN_PERMISSION)
                && !SecurityUtils.hasAuthority("emg:duty:handover:assign")
                && !SecurityUtils.hasAuthority(REVIEW_PERMISSION)) {
            throw new AccessDeniedException("当前账号没有交接班操作权限");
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
            fileStorageService.delete("duty-handover/" + attachment.getStoredName());
            attachmentMapper.deleteById(attachment.getAttachmentId());
        }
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
            case STATUS_REVIEW -> permissions.contains(REVIEW_PERMISSION) ? "REVIEW" : null;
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
        vo.setHandoverNote(handover.getHandoverNote());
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
        // D-19：本单应当接班的值班长随 VO 下发，过零点/补交时前端不必再自行推算
        fillExpectedIncoming(vo, handover);
        if (detail) {
            vo.setEvents(handoverMapper.selectEvents(handover.getHandoverId()));
            List<DutyHandoverItem> items = loadItems(handover.getHandoverId());
            Map<Long, DutyRecord> current = loadCurrentRecords(handover.getOrgId(), items);
            Map<Long, DutyPatrolTask> currentTasks = loadCurrentPatrolTasks(items);
            Map<String, Map<Long, String>> sourceStatuses = loadSourceStatuses(items);
            vo.setItems(items.stream().map(item -> toItemVO(item,
                    item.getRecordId() == null ? null : current.get(item.getRecordId()),
                    !"PATROL".equals(item.getSource()) || item.getSourceRefId() == null
                            ? null : currentTasks.get(item.getSourceRefId()),
                    item.getSourceRefId() == null ? null
                            : sourceStatuses.getOrDefault(item.getSource(), Collections.emptyMap())
                                    .get(item.getSourceRefId()))).toList());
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

    private DutyHandoverItemVO toItemVO(DutyHandoverItem item, DutyRecord current, DutyPatrolTask task,
                                        String sourceStatus) {
        DutyHandoverItemVO vo = new DutyHandoverItemVO();
        vo.setItemId(item.getItemId());
        vo.setRecordId(item.getRecordId());
        vo.setSourceRefId(item.getSourceRefId());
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
        } else if (task != null) {
            vo.setCurrentRecordStatus(task.getTaskStatus());
            vo.setCurrentAssigneeName(task.getOwnerName());
        } else if (sourceStatus != null) {
            vo.setCurrentRecordStatus(sourceStatus);
        }
        return vo;
    }

    /** 待办巡查任务的当前值，用于在交接单里展示任务是否已被执行。 */
    private Map<Long, DutyPatrolTask> loadCurrentPatrolTasks(List<DutyHandoverItem> items) {
        Set<Long> taskIds = items.stream()
                .filter(item -> "PATROL".equals(item.getSource())
                        && item.getRecordId() == null && item.getSourceRefId() != null)
                .map(DutyHandoverItem::getSourceRefId).collect(Collectors.toSet());
        if (taskIds.isEmpty()) {
            return Map.of();
        }
        return patrolTaskMapper.selectBatchIds(taskIds).stream()
                .collect(Collectors.toMap(DutyPatrolTask::getTaskId, Function.identity(), (a, b) -> a));
    }

    /** 批量读取来电/保障任务/转接咨诉/收发文四类关联业务的当前状态。 */
    private Map<String, Map<Long, String>> loadSourceStatuses(List<DutyHandoverItem> items) {
        Map<String, Set<Long>> idsBySource = new java.util.HashMap<>();
        for (DutyHandoverItem item : items) {
            String source = item.getSource();
            if (item.getRecordId() != null || item.getSourceRefId() == null || source == null) {
                continue;
            }
            if (Set.of("CALL", "ASSURANCE", "TRANSFER", "COMPLAINT", "DOCUMENT").contains(source)) {
                idsBySource.computeIfAbsent(source, key -> new HashSet<>()).add(item.getSourceRefId());
            }
        }
        if (idsBySource.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Map<Long, String>> result = new java.util.HashMap<>();
        Set<Long> callIds = idsBySource.get("CALL");
        if (callIds != null && !callIds.isEmpty()) {
            Map<Long, String> map = new java.util.HashMap<>();
            List<com.jtzn.emergency.duty.entity.DutyCall> calls = callMapper.selectBatchIds(callIds);
            if (calls != null) {
                calls.forEach(call -> map.put(call.getCallId(), call.getCallStatus()));
            }
            result.put("CALL", map);
        }
        Set<Long> assuranceIds = idsBySource.get("ASSURANCE");
        if (assuranceIds != null && !assuranceIds.isEmpty()) {
            Map<Long, String> map = new java.util.HashMap<>();
            List<com.jtzn.emergency.duty.entity.DutyAssuranceTask> tasks = assuranceTaskMapper.selectBatchIds(assuranceIds);
            if (tasks != null) {
                tasks.forEach(task -> map.put(task.getTaskId(), task.getStatus()));
            }
            result.put("ASSURANCE", map);
        }
        Set<Long> transferIds = idsBySource.get("TRANSFER");
        if (transferIds != null && !transferIds.isEmpty()) {
            Map<Long, String> map = new java.util.HashMap<>();
            List<com.jtzn.emergency.duty.entity.DutyTransferTask> tasks = transferTaskMapper.selectBatchIds(transferIds);
            if (tasks != null) {
                tasks.forEach(task -> map.put(task.getTaskId(), task.getStatus()));
            }
            result.put("TRANSFER", map);
        }
        Set<Long> complaintIds = idsBySource.get("COMPLAINT");
        if (complaintMapper != null && complaintIds != null && !complaintIds.isEmpty()) {
            Map<Long, String> map = new java.util.HashMap<>();
            List<com.jtzn.emergency.duty.entity.DutyComplaint> tickets = complaintMapper.selectBatchIds(complaintIds);
            if (tickets != null) {
                tickets.forEach(ticket -> map.put(ticket.getComplaintId(), ticket.getStatus()));
            }
            result.put("COMPLAINT", map);
        }
        Set<Long> documentIds = idsBySource.get("DOCUMENT");
        if (documentIds != null && !documentIds.isEmpty()) {
            Map<Long, String> docs = documentService.statusMap(documentIds);
            result.put("DOCUMENT", docs == null ? Collections.emptyMap() : docs);
        }
        return result;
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
