package com.jtzn.emergency.duty.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.file.AttachmentSecurityPolicy;
import com.jtzn.emergency.common.file.FileStorageService;
import com.jtzn.emergency.common.sequence.BizNoGenerator;
import com.jtzn.emergency.duty.entity.DutyGroup;
import com.jtzn.emergency.duty.entity.DutyGroupMember;
import com.jtzn.emergency.duty.entity.DutyHandoverItem;
import com.jtzn.emergency.duty.entity.DutyComplaint;
import com.jtzn.emergency.duty.entity.DutyPatrolTask;
import com.jtzn.emergency.duty.entity.DutyRecord;
import com.jtzn.emergency.duty.entity.DutyTransferTask;
import com.jtzn.emergency.duty.entity.DutyRecordAttachment;
import com.jtzn.emergency.duty.entity.DutyRecordLog;
import com.jtzn.emergency.duty.mapper.DutyGroupMapper;
import com.jtzn.emergency.duty.mapper.DutyGroupMemberMapper;
import com.jtzn.emergency.duty.mapper.DutyComplaintMapper;
import com.jtzn.emergency.duty.mapper.DutyHandoverItemMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordAttachmentMapper;
import com.jtzn.emergency.duty.mapper.DutyTransferTaskMapper;
import com.jtzn.emergency.duty.mapper.DutyPatrolTaskMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordLogMapper;
import com.jtzn.emergency.duty.mapper.DutyRecordMapper;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordAddRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordLinkEventRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordAssignRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordEditRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordFocusRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordProcessRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordReviewRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordQueryRequest;
import com.jtzn.emergency.duty.pojo.request.dutyRecord.DutyRecordSourceCommand;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordAttachmentVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordLogVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordSummaryVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordTypeCountVO;
import com.jtzn.emergency.duty.pojo.response.dutyRecord.DutyRecordVO;
import com.jtzn.emergency.duty.service.DutyRecordService;
import com.jtzn.emergency.duty.support.DutyShiftResolver;
import com.jtzn.emergency.event.service.EventQueryService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.service.PlanEventService;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.system.mapper.SysUserRoleMapper;
import com.jtzn.emergency.system.pojo.response.UserOption;
import com.jtzn.emergency.system.service.OrgScopeService;
import com.jtzn.emergency.system.service.UserDataScope;
import com.jtzn.emergency.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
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
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 信息记录服务实现，统一按 JWT 当前机构过滤数据。
 */
@Service
@RequiredArgsConstructor
public class DutyRecordServiceImpl extends ServiceImpl<DutyRecordMapper, DutyRecord> implements DutyRecordService {

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_PROCESSING = "PROCESSING";
    private static final String STATUS_PENDING_REVIEW = "PENDING_REVIEW";
    private static final String STATUS_COMPLETED = "COMPLETED";
    private static final String STATUS_ARCHIVED = "ARCHIVED";
    private static final String REVIEW_PENDING = "PENDING";
    private static final String REVIEW_APPROVED = "APPROVED";
    private static final String REVIEW_RETURNED = "RETURNED";
    private static final String REVIEW_NOT_REQUIRED = "NOT_REQUIRED";
    /** 登记信息记录所需权限码 */
    private static final String PERM_CREATE = "emg:duty:record:create";
    /** 编辑记录所需权限码 */
    private static final String PERM_EDIT = "emg:duty:record:edit";
    /** 删除记录所需权限码 */
    private static final String PERM_DELETE = "emg:duty:record:delete";
    /** 处理记录所需权限码 */
    private static final String PERM_PROCESS = "emg:duty:record:process";
    /** 转派记录所需权限码 */
    private static final String PERM_ASSIGN = "emg:duty:record:assign";
    /** 复核权限码 */
    private static final String PERM_REVIEW = "emg:duty:record:review";
    /** 重点关注权限码 */
    private static final String PERM_FOCUS = "emg:duty:record:focus";
    /** 归档权限码 */
    private static final String PERM_ARCHIVE = "emg:duty:record:archive";
    /** 业务时区，所有业务时间统一按 Asia/Shanghai 计算 */
    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Shanghai");
    /** 外部系统接入、无登录态时的操作人留痕名称 */
    private static final String INBOUND_OPERATOR_NAME = "系统接入";
    /** 由独立业务菜单闭环办理的外置来源：信息记录仅作全量镜像展示，禁止在本页直接处置/修改/删除 */
    private static final Set<String> EXTERNAL_MANAGED_SOURCES = Set.of("CUSTOMER", "TRANSFER", "ASSURANCE");

    private final SysUserRoleMapper userRoleMapper;
    private final SysUserMapper userMapper;
    private final DutyShiftResolver shiftResolver;
    private final DutyGroupMemberMapper groupMemberMapper;
    private final DutyGroupMapper groupMapper;
    private final DutyHandoverItemMapper handoverItemMapper;
    private final DutyRecordAttachmentMapper attachmentMapper;
    private final DutyRecordLogMapper recordLogMapper;
    private final OrgScopeService orgScopeService;
    private final UserDataScope userDataScope;
    private final DutyPatrolTaskMapper patrolTaskMapper;
    private final ObjectMapper objectMapper;
    private final PlanEventService planEventService;
    private final EventQueryService eventQueryService;
    private final BizNoGenerator bizNoGenerator;
    private final FileStorageService fileStorageService;

    @Autowired(required = false)
    private DutyComplaintMapper complaintMapper;

    @Autowired(required = false)
    private DutyTransferTaskMapper transferTaskMapper;

    @Value("${emergency.file.upload-dir:./uploads}")
    private String uploadDir;

    /** 值守通用附件单文件大小上限，默认 10MB，可由配置覆盖 */
    @Value("${emergency.file.duty-max-bytes:10485760}")
    private long maxAttachmentBytes;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyRecordVO add(DutyRecordAddRequest param) {
        assertLocalView();
        Long userId = requireUserId();
        // 不再按角色名硬编码拦截系统管理员，统一由权限码判定
        if (!canRegister()) {
            throw new AccessDeniedException("当前账号没有信息记录登记权限");
        }
        if ("PHONE".equals(param.getRecordType())) {
            throw new ServiceException("业务电话请在通信安排模块登记");
        }
        LocalDateTime happenTime = param.getHappenTime() == null
                ? LocalDateTime.now(BUSINESS_ZONE) : param.getHappenTime();
        DutyRecord entity = new DutyRecord();
        entity.setRecordTitle(param.getRecordTitle().trim());
        entity.setRecordType(param.getRecordType());
        entity.setRecordContent(param.getRecordContent());
        entity.setSource("MANUAL");
        entity.setOwnerId(userId);
        entity.setOwnerName(currentUserName(userId));
        fillAssignee(entity, param.getAssigneeId());
        entity.setOrgId(requireCurrentOrgId());
        fillShift(entity, param.getShiftId(), happenTime);
        boolean directClose = Boolean.TRUE.equals(param.getDirectClose());
        if (directClose && Boolean.TRUE.equals(param.getFocusFlag())) {
            throw new ServiceException("重点关注事项不能直接办结，请走复核流程");
        }
        entity.setRecordStatus(directClose ? STATUS_COMPLETED : STATUS_PENDING);
        if (directClose) {
            entity.setReviewStatus(REVIEW_NOT_REQUIRED);
            entity.setCompletedAt(LocalDateTime.now(BUSINESS_ZONE));
            entity.setProcessResult(StringUtils.hasText(param.getRemark()) ? param.getRemark().trim() : "登记即办结");
        }
        entity.setFocusFlag(Boolean.TRUE.equals(param.getFocusFlag()));
        entity.setHappenTime(happenTime);
        entity.setLocation(param.getLocation());
        entity.setInvolvedUnit(param.getInvolvedUnit());
        entity.setContactName(param.getContactName());
        entity.setContactPhone(param.getContactPhone());
        entity.setExtraFields(writeExtraFields(param.getExtraFields()));
        entity.setRemark(param.getRemark());
        entity.setRecordNo(nextRecordNo(entity.getOrgId(), happenTime));
        this.save(entity);
        syncAttachments(entity.getRecordId(), param.getAttachmentIds());
        addLog(entity.getRecordId(), directClose ? "登记并直接办结" : "登记事项",
                "来源：手工登记 · 所属班次：" + entity.getShiftName()
                        + (directClose ? " · 免复核直接闭环" : ""));
        return findById(entity.getRecordId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void edit(DutyRecordEditRequest param) {
        DutyRecord entity = lockCurrentRecord(param.getRecordId());
        assertNotExternalManaged(entity);
        assertWritableRecord(entity, PERM_EDIT);
        assertOpen(entity, "编辑");
        entity.setRecordTitle(param.getRecordTitle().trim());
        entity.setRecordType(param.getRecordType());
        entity.setRecordContent(param.getRecordContent());
        fillAssignee(entity, param.getAssigneeId());
        if (param.getHappenTime() != null) {
            entity.setHappenTime(param.getHappenTime());
            fillShift(entity, param.getShiftId(), param.getHappenTime());
        }
        entity.setFocusFlag(Boolean.TRUE.equals(param.getFocusFlag()));
        entity.setLocation(param.getLocation());
        entity.setInvolvedUnit(param.getInvolvedUnit());
        entity.setContactName(param.getContactName());
        entity.setContactPhone(param.getContactPhone());
        entity.setExtraFields(writeExtraFields(param.getExtraFields()));
        entity.setRemark(param.getRemark());
        this.updateById(entity);
        syncAttachments(entity.getRecordId(), param.getAttachmentIds());
        addLog(entity.getRecordId(), "编辑事项", "修改事项基本信息");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteById(Long id) {
        DutyRecord entity = lockCurrentRecord(id);
        assertNotExternalManaged(entity);
        assertWritableRecord(entity, PERM_DELETE);
        assertOpen(entity, "删除");
        if (entity.getSourceRefId() != null || REVIEW_RETURNED.equals(entity.getReviewStatus())) {
            throw new ServiceException("已关联来源或已退回整改的事项不能删除");
        }
        if (handoverItemMapper.selectCount(new LambdaQueryWrapper<DutyHandoverItem>()
                .eq(DutyHandoverItem::getRecordId, id)) > 0) {
            throw new ServiceException("该事项已被交接班引用，不能删除");
        }
        removeAttachments(id, true);
        recordLogMapper.delete(new LambdaQueryWrapper<DutyRecordLog>().eq(DutyRecordLog::getRecordId, id));
        if (!this.removeById(id)) {
            throw new ServiceException("记录不存在或已被删除");
        }
    }

    @Override
    public DutyRecordVO findById(Long id) {
        DutyRecord entity = getRequired(id);
        assertReadableRecord(entity);
        Map<Long, LegacyExternalRef> legacyRefs = resolveLegacyExternalRefs(List.of(entity));
        return toVO(entity, true, legacyRefs.get(entity.getRecordId()));
    }

    @Override
    public IPage<DutyRecordVO> page(DutyRecordQueryRequest param) {
        DutyRecordQueryRequest safeParam = param == null ? new DutyRecordQueryRequest() : param;
        LambdaQueryWrapper<DutyRecord> wrapper = buildQueryWrapper(safeParam);
        IPage<DutyRecord> pageResult = this.getBaseMapper().selectPage(
                PageUtils.createPage(PageUtils.normalizePageNum(safeParam.getPageNum()),
                        PageUtils.normalizePageSize(safeParam.getPageSize())), wrapper);
        return convertPage(pageResult);
    }

    @Override
    public List<DutyRecordVO> list(DutyRecordQueryRequest param) {
        List<DutyRecord> rows = this.list(buildQueryWrapper(param == null ? new DutyRecordQueryRequest() : param));
        Map<Long, LegacyExternalRef> legacyRefs = resolveLegacyExternalRefs(rows);
        return rows.stream()
                .map(entity -> toVO(entity, false, legacyRefs.get(entity.getRecordId())))
                .collect(Collectors.toList());
    }

    @Override
    public DutyRecordSummaryVO summary(LocalDate date) {
        LocalDate statDate = date == null ? LocalDate.now(BUSINESS_ZONE) : date;
        Long userId = requireUserId();
        DutyRecordSummaryVO summary = new DutyRecordSummaryVO();
        summary.setToday(countByWrapper(visibleWrapper(userId)
                .ge(DutyRecord::getHappenTime, statDate.atStartOfDay())
                .lt(DutyRecord::getHappenTime, statDate.plusDays(1).atStartOfDay())));
        summary.setPending(countByWrapper(visibleWrapper(userId).eq(DutyRecord::getRecordStatus, STATUS_PENDING)));
        summary.setMine(countByWrapper(visibleWrapper(userId).and(scope -> scope
                .eq(DutyRecord::getOwnerId, userId).or().eq(DutyRecord::getAssigneeId, userId))));
        summary.setUnclosed(countByWrapper(visibleWrapper(userId).in(DutyRecord::getRecordStatus,
                List.of(STATUS_PENDING, STATUS_PROCESSING, STATUS_PENDING_REVIEW))));
        summary.setFocus(countByWrapper(visibleWrapper(userId).eq(DutyRecord::getFocusFlag, true)));
        return summary;
    }

    @Override
    public DutyRecordTypeCountVO typeCounts() {
        Long userId = requireUserId();
        List<DutyRecord> rows = this.list(visibleWrapper(userId)
                .select(DutyRecord::getRecordType, DutyRecord::getSource, DutyRecord::getRecordStatus,
                        DutyRecord::getReviewStatus, DutyRecord::getLastSubmitterId,
                        DutyRecord::getFocusFlag));
        DutyRecordTypeCountVO vo = new DutyRecordTypeCountVO();
        vo.setTotal(rows.size());
        for (DutyRecord row : rows) {
            if (row.getRecordType() != null) {
                vo.getCounts().merge(row.getRecordType(), 1L, Long::sum);
            }
            if (List.of(STATUS_PENDING, STATUS_PROCESSING, STATUS_PENDING_REVIEW)
                    .contains(row.getRecordStatus())) {
                vo.setOpen(vo.getOpen() + 1);
            }
            if (Boolean.TRUE.equals(row.getFocusFlag())) {
                vo.setFocus(vo.getFocus() + 1);
            }
            if (STATUS_PENDING_REVIEW.equals(row.getRecordStatus())
                    && REVIEW_PENDING.equals(row.getReviewStatus())
                    && (row.getSource() == null || !EXTERNAL_MANAGED_SOURCES.contains(row.getSource()))) {
                // 允许自审：本人提交的待复核同样计入角标，排除外置模块镜像记录
                vo.setReviewPending(vo.getReviewPending() + 1);
            }
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void process(DutyRecordProcessRequest param) {
        DutyRecord entity = lockCurrentRecord(param.getRecordId());
        assertNotExternalManaged(entity);
        assertProcessable(entity, PERM_PROCESS);
        assertOpen(entity, "处理");
        boolean directClose = Boolean.TRUE.equals(param.getDirectClose());
        if (directClose) {
            if (!canDirectClose(entity.getSource(), entity.getFocusFlag(), entity.getReviewStatus())) {
                throw new ServiceException("重点关注、巡查整改或退回整改事项不能直接办结，请提交复核");
            }
            LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
            LambdaUpdateWrapper<DutyRecord> update = recordUpdate(entity)
                    .set(DutyRecord::getProcessResult, param.getProcessResult())
                    .set(DutyRecord::getProcessFollowUp, param.getProcessFollowUp())
                    .set(DutyRecord::getRecordStatus, STATUS_COMPLETED)
                    .set(DutyRecord::getReviewStatus, REVIEW_NOT_REQUIRED)
                    .set(DutyRecord::getCompletedAt, now)
                    .set(DutyRecord::getLastSubmitterId, requireUserId())
                    .set(DutyRecord::getReviewComment, null)
                    .set(DutyRecord::getReviewerId, null)
                    .set(DutyRecord::getReviewedAt, null)
                    .set(DutyRecord::getCorrectionDeadline, null);
            getBaseMapper().update(null, update);
            addLog(entity.getRecordId(), "直接办结", abbreviate(param.getProcessResult(), 200));
            return;
        }
        boolean complete = Boolean.TRUE.equals(param.getComplete());
        LambdaUpdateWrapper<DutyRecord> update = recordUpdate(entity)
                .set(DutyRecord::getProcessResult, param.getProcessResult())
                .set(DutyRecord::getProcessFollowUp, param.getProcessFollowUp())
                .set(DutyRecord::getRecordStatus, complete ? STATUS_PENDING_REVIEW : STATUS_PROCESSING)
                .set(DutyRecord::getCompletedAt, null);
        if (complete) {
            update.set(DutyRecord::getReviewStatus, REVIEW_PENDING)
                    .set(DutyRecord::getLastSubmitterId, requireUserId())
                    .set(DutyRecord::getReviewComment, null)
                    .set(DutyRecord::getReviewerId, null)
                    .set(DutyRecord::getReviewedAt, null);
        }
        getBaseMapper().update(null, update);
        addLog(entity.getRecordId(), complete ? "提交复核" : "更新处理进展",
                abbreviate(param.getProcessResult(), 200));
    }

    private boolean canDirectClose(String source, Boolean focusFlag, String reviewStatus) {
        if (Boolean.TRUE.equals(focusFlag)) {
            return false;
        }
        if ("PATROL".equals(source) || REVIEW_RETURNED.equals(reviewStatus)) {
            return false;
        }
        return source == null || !EXTERNAL_MANAGED_SOURCES.contains(source);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void review(DutyRecordReviewRequest param) {
        assertAuthority(PERM_REVIEW);
        DutyRecord entity = lockCurrentRecord(param.getRecordId());
        assertNotExternalManaged(entity);
        if (!STATUS_PENDING_REVIEW.equals(entity.getRecordStatus()) || !REVIEW_PENDING.equals(entity.getReviewStatus())) {
            throw new ServiceException("仅待复核事项可以复核");
        }
        Long userId = requireUserId();
        // 允许自审：有复核权限即可办理，操作日志留痕
        boolean approved = Boolean.TRUE.equals(param.getApproved());
        if (!approved && !StringUtils.hasText(param.getComment())) {
            throw new ServiceException("退回整改时必须填写整改意见");
        }
        if (!approved && param.getCorrectionDeadline() == null) {
            throw new ServiceException("退回整改时必须设置整改期限");
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        if (!approved && !param.getCorrectionDeadline().isAfter(now)) {
            throw new ServiceException("整改期限必须晚于当前时间");
        }
        String comment = StringUtils.hasText(param.getComment()) ? param.getComment().trim() : null;
        LambdaUpdateWrapper<DutyRecord> update = recordUpdate(entity)
                .set(DutyRecord::getReviewStatus, approved ? REVIEW_APPROVED : REVIEW_RETURNED)
                .set(DutyRecord::getReviewComment, comment)
                .set(DutyRecord::getReviewerId, userId)
                .set(DutyRecord::getReviewedAt, now)
                .set(DutyRecord::getCorrectionDeadline, approved ? null : param.getCorrectionDeadline())
                .set(DutyRecord::getRecordStatus, approved ? STATUS_COMPLETED : STATUS_PROCESSING)
                .set(DutyRecord::getCompletedAt, approved ? now : null);
        // 复核结果同步到来源巡查任务：通过即验收完成，退回回到整改中并同步新的整改期限
        patrolTaskMapper.update(null, new LambdaUpdateWrapper<DutyPatrolTask>()
                .eq(DutyPatrolTask::getRecordId, entity.getRecordId())
                .set(DutyPatrolTask::getTaskStatus, approved ? "ACCEPTED" : "RECTIFYING")
                .set(approved, DutyPatrolTask::getAcceptedAt, now)
                .set(!approved, DutyPatrolTask::getDeadline, param.getCorrectionDeadline()));
        if (!approved && entity.getAssigneeId() == null) {
            update.set(DutyRecord::getAssigneeId, entity.getOwnerId())
                    .set(DutyRecord::getAssigneeName, entity.getOwnerName());
        }
        getBaseMapper().update(null, update);
        String action = approved ? "复核通过" : "退回整改";
        String remark = approved ? comment : comment + "；整改期限：" + param.getCorrectionDeadline();
        addLog(entity.getRecordId(), action, remark);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assign(DutyRecordAssignRequest param) {
        DutyRecord entity = lockCurrentRecord(param.getRecordId());
        assertNotExternalManaged(entity);
        assertProcessable(entity, PERM_ASSIGN);
        assertOpen(entity, "转派");
        SysUser assignee = userMapper.selectById(param.getAssigneeId());
        if (assignee == null || !Objects.equals(assignee.getOrgId(), requireCurrentOrgId())
                || !Integer.valueOf(1).equals(assignee.getStatus())) {
            throw new ServiceException("责任人必须是当前单位的有效用户");
        }
        entity.setAssigneeId(assignee.getUserId());
        entity.setAssigneeName(assignee.getNickName());
        this.updateById(entity);
        addLog(entity.getRecordId(), "转派事项",
                "转派给 " + assignee.getNickName()
                        + (StringUtils.hasText(param.getRemark()) ? " · " + param.getRemark() : ""));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignInternal(Long recordId, Long assigneeId, String remark) {
        DutyRecord entity = lockCurrentRecord(recordId);
        assertOpen(entity, "转派");
        SysUser assignee = userMapper.selectById(assigneeId);
        if (assignee == null || !Objects.equals(assignee.getOrgId(), entity.getOrgId())
                || !Integer.valueOf(1).equals(assignee.getStatus())) {
            throw new ServiceException("责任人必须是本单位的有效用户");
        }
        entity.setAssigneeId(assignee.getUserId());
        entity.setAssigneeName(assignee.getNickName());
        this.updateById(entity);
        addLog(entity.getRecordId(), "转派事项",
                "转派给 " + assignee.getNickName()
                        + (StringUtils.hasText(remark) ? " · " + remark : ""));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void focus(DutyRecordFocusRequest param) {
        DutyRecord entity = lockCurrentRecord(param.getRecordId());
        assertAuthority(PERM_FOCUS);
        if (STATUS_ARCHIVED.equals(entity.getRecordStatus())) {
            throw new ServiceException("已归档事项不能调整关注标记");
        }
        entity.setFocusFlag(Boolean.TRUE.equals(param.getFocusFlag()));
        this.updateById(entity);
        addLog(entity.getRecordId(), entity.getFocusFlag() ? "标记重点关注" : "取消重点关注", null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void archive(Long id) {
        DutyRecord entity = lockCurrentRecord(id);
        assertAuthority(PERM_ARCHIVE);
        if (!STATUS_COMPLETED.equals(entity.getRecordStatus())) {
            throw new ServiceException("只有已办结事项才能归档");
        }
        if (REVIEW_PENDING.equals(entity.getReviewStatus())) {
            throw new ServiceException("事项尚未复核，不能归档");
        }
        if (REVIEW_RETURNED.equals(entity.getReviewStatus())) {
            throw new ServiceException("退回整改事项不能归档");
        }
        entity.setRecordStatus(STATUS_ARCHIVED);
        entity.setArchivedAt(LocalDateTime.now(BUSINESS_ZONE));
        this.updateById(entity);
        addLog(id, "归档事项", "事项归档，后续只读");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyRecordVO createFromInboundSource(Long orgId, Long actorId, DutyRecordSourceCommand command) {
        // 外部推送（HMAC 验签）没有 JWT 登录态：机构只认入参，绝不回退到「当前登录机构」，
        // 否则有会话跨机构调用时会把台账写到当前登录机构，形成跨机构信息记录。
        if (orgId == null) {
            throw new ServiceException("外部接入缺少目标机构");
        }
        LocalDateTime happenTime = command.getHappenTime() == null
                ? LocalDateTime.now(BUSINESS_ZONE) : command.getHappenTime();
        DutyRecord entity = new DutyRecord();
        entity.setOrgId(orgId);
        entity.setRecordTitle(command.getRecordTitle());
        entity.setRecordType(command.getRecordType());
        entity.setRecordContent(command.getRecordContent());
        entity.setSource(command.getSource());
        entity.setSourceNo(command.getSourceNo());
        entity.setSourceSummary(command.getSourceSummary());
        entity.setSourceRefId(command.getSourceRefId());
        entity.setOwnerId(actorId);
        entity.setOwnerName(actorId == null ? INBOUND_OPERATOR_NAME : currentUserName(actorId));
        fillAssignee(entity, command.getAssigneeId());
        fillShift(entity, null, happenTime);
        entity.setRecordStatus(STATUS_PENDING);
        entity.setFocusFlag(Boolean.TRUE.equals(command.getFocusFlag()));
        entity.setHappenTime(happenTime);
        entity.setLocation(command.getLocation());
        entity.setInvolvedUnit(command.getInvolvedUnit());
        entity.setContactName(command.getContactName());
        entity.setContactPhone(command.getContactPhone());
        entity.setExtraFields(writeExtraFields(command.getExtraFields()));
        entity.setCorrectionDeadline(command.getCorrectionDeadline());
        entity.setRecordNo(nextRecordNo(entity.getOrgId(), happenTime));
        this.save(entity);
        // 系统接入没有登录用户，日志操作人留空并如实标注，避免冒用任意值班员身份
        DutyRecordLog log = new DutyRecordLog();
        log.setRecordId(entity.getRecordId());
        log.setAction("登记事项");
        log.setOperatorId(actorId);
        log.setOperatorName(actorId == null ? INBOUND_OPERATOR_NAME : currentUserName(actorId));
        log.setRemark(abbreviate("来源：" + sourceName(command.getSource()) + " · 所属班次："
                + entity.getShiftName() + " · 已同步至信息记录", 500));
        log.setCreateTime(LocalDateTime.now(BUSINESS_ZONE));
        recordLogMapper.insert(log);
        // 外部接入不查详情：findById 带机构可读范围校验，系统接入场景会直接抛「无权访问」
        return toVO(entity, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyRecordVO createFromSource(DutyRecordSourceCommand command) {
        assertLocalView();
        Long userId = requireUserId();
        // 调用方（来电 comm:register、巡查 patrol:execute）已完成鉴权，这里不再二次按记录登记权限拦截，
        // 也不按角色名硬编码排除系统管理员，否则值班长用管理员账号受理来电会直接失败
        LocalDateTime happenTime = command.getHappenTime() == null
                ? LocalDateTime.now(BUSINESS_ZONE) : command.getHappenTime();
        DutyRecord entity = new DutyRecord();
        entity.setRecordTitle(command.getRecordTitle());
        entity.setRecordType(command.getRecordType());
        entity.setRecordContent(command.getRecordContent());
        entity.setSource(command.getSource());
        entity.setSourceNo(command.getSourceNo());
        entity.setSourceSummary(command.getSourceSummary());
        entity.setSourceRefId(command.getSourceRefId());
        entity.setOwnerId(userId);
        entity.setOwnerName(currentUserName(userId));
        entity.setOrgId(requireCurrentOrgId());
        fillAssignee(entity, command.getAssigneeId());
        fillShift(entity, null, happenTime);
        boolean directClose = Boolean.TRUE.equals(command.getDirectClose());
        if (directClose && !canDirectClose(command.getSource(), command.getFocusFlag(), null)) {
            throw new ServiceException("重点关注或巡查整改事项不能直接办结，请走复核流程");
        }
        entity.setRecordStatus(directClose ? STATUS_COMPLETED : STATUS_PENDING);
        if (directClose) {
            entity.setReviewStatus(REVIEW_NOT_REQUIRED);
            entity.setCompletedAt(LocalDateTime.now(BUSINESS_ZONE));
            entity.setProcessResult("当场已处理完毕（免复核直接办结）");
        }
        entity.setFocusFlag(Boolean.TRUE.equals(command.getFocusFlag()));
        entity.setHappenTime(happenTime);
        entity.setLocation(command.getLocation());
        entity.setInvolvedUnit(command.getInvolvedUnit());
        entity.setContactName(command.getContactName());
        entity.setContactPhone(command.getContactPhone());
        entity.setExtraFields(writeExtraFields(command.getExtraFields()));
        entity.setCorrectionDeadline(command.getCorrectionDeadline());
        entity.setRecordNo(nextRecordNo(entity.getOrgId(), happenTime));
        this.save(entity);
        addLog(entity.getRecordId(), directClose ? "登记并直接办结" : "登记事项",
                "来源：" + sourceName(command.getSource()) + " · 所属班次："
                        + entity.getShiftName() + (directClose ? " · 免复核直接闭环" : " · 已同步至信息记录"));
        return findById(entity.getRecordId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DutyRecordAttachmentVO uploadAttachment(MultipartFile file) {
        assertLocalView();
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
        // 扩展名白名单 + 高危 MIME 拦截必须在落盘之前完成，避免绕过校验后留下危险文件
        AttachmentSecurityPolicy.validateUpload(originalName, file.getContentType());
        String suffix = "";
        int dot = originalName.lastIndexOf('.');
        if (dot >= 0) {
            suffix = originalName.substring(dot);
        }
        FileStorageService.StoredFile stored = fileStorageService.store(file, "duty-record");
        String storedName = stored.storedName();
        DutyRecordAttachment attachment = new DutyRecordAttachment();
        attachment.setFileName(originalName);
        attachment.setStoredName(storedName);
        attachment.setFileSize(file.getSize());
        attachment.setContentType(file.getContentType());
        attachment.setUploadedBy(requireUserId());
        attachment.setCreateTime(LocalDateTime.now(BUSINESS_ZONE));
        try {
            attachmentMapper.insert(attachment);
        } catch (RuntimeException ex) {
            // 台账入库失败必须回滚已落盘文件，否则每次失败都留一个孤儿文件
            fileStorageService.delete("duty-record/" + storedName);
            throw ex;
        }
        return toAttachmentVO(attachment);
    }

    @Override
    public ResponseEntity<Resource> downloadAttachment(Long attachmentId) {
        DutyRecordAttachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null || attachment.getRecordId() == null) {
            throw new ServiceException("附件不存在");
        }
        assertReadableRecord(getRequired(attachment.getRecordId()));
        Path file = fileStorageService.load("duty-record/" + attachment.getStoredName());
        try {
            InputStream inputStream = Files.newInputStream(file);
            // 统一按扩展名映射安全媒体类型，不信任库里存的历史 contentType（可能是 text/html）
            return AttachmentSecurityPolicy.applyDownloadHeaders(ResponseEntity.ok(), attachment.getFileName())
                    .body(new InputStreamResource(inputStream));
        } catch (IOException e) {
            throw new ServiceException("附件读取失败");
        }
    }

    @Override
    public List<UserOption> assigneeOptions() {
        Long orgId = requireCurrentOrgId();
        return userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getOrgId, orgId)
                        .eq(SysUser::getStatus, 1)
                        .orderByAsc(SysUser::getUserId))
                .stream().map(user -> {
                    UserOption option = new UserOption();
                    option.setUserId(user.getUserId());
                    option.setNickName(user.getNickName());
                    option.setOrgId(user.getOrgId());
                    option.setDeptId(user.getDeptId());
                    return option;
                }).collect(Collectors.toList());
    }

    @Override
    public Map<Long, DutyRecordVO> batchQueryAsMap(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return new HashMap<>();
        }
        LambdaQueryWrapper<DutyRecord> wrapper = buildQueryWrapper(new DutyRecordQueryRequest())
                .in(DutyRecord::getRecordId, ids);
        return this.list(wrapper).stream()
                .collect(Collectors.toMap(DutyRecord::getRecordId,
                        entity -> toVO(entity, false), (a, b) -> a));
    }

    /**
     * 构建带机构范围与筛选条件的查询。
     *
     * @param param 查询参数
     * @return 查询条件
     */
    private LambdaQueryWrapper<DutyRecord> buildQueryWrapper(DutyRecordQueryRequest param) {
        Long userId = requireUserId();
        LambdaQueryWrapper<DutyRecord> wrapper = visibleWrapper(userId, Boolean.TRUE.equals(param.getGroupView()));
        if (Boolean.TRUE.equals(param.getTodo())) {
            wrapper.eq(DutyRecord::getAssigneeId, userId)
                    .in(DutyRecord::getRecordStatus, List.of(STATUS_PENDING, STATUS_PROCESSING));
        } else if (Boolean.TRUE.equals(param.getMine())) {
            wrapper.and(scope -> scope.eq(DutyRecord::getOwnerId, userId)
                    .or().eq(DutyRecord::getAssigneeId, userId));
        }
        if (StringUtils.hasText(param.getKeyword())) {
            String keyword = param.getKeyword().trim();
            wrapper.and(scope -> scope.like(DutyRecord::getRecordNo, keyword)
                    .or().like(DutyRecord::getRecordTitle, keyword)
                    .or().like(DutyRecord::getRecordContent, keyword)
                    .or().like(DutyRecord::getOwnerName, keyword)
                    .or().like(DutyRecord::getAssigneeName, keyword));
        }
        wrapper.eq(StringUtils.hasText(param.getRecordType()), DutyRecord::getRecordType, param.getRecordType());
        wrapper.eq(StringUtils.hasText(param.getSource()), DutyRecord::getSource, param.getSource());
        wrapper.eq(StringUtils.hasText(param.getRecordStatus()), DutyRecord::getRecordStatus, param.getRecordStatus());
        wrapper.eq(StringUtils.hasText(param.getReviewStatus()), DutyRecord::getReviewStatus, param.getReviewStatus());
        if (REVIEW_PENDING.equals(param.getReviewStatus())) {
            // 与「待我复核」角标口径一致：排除外置模块镜像记录
            wrapper.notIn(DutyRecord::getSource, EXTERNAL_MANAGED_SOURCES);
        }
        if (Boolean.TRUE.equals(param.getOpenOnly())) {
            wrapper.in(DutyRecord::getRecordStatus,
                    List.of(STATUS_PENDING, STATUS_PROCESSING, STATUS_PENDING_REVIEW));
        }
        wrapper.eq(param.getShiftDate() != null, DutyRecord::getShiftDate, param.getShiftDate());
        wrapper.eq(param.getFocusFlag() != null, DutyRecord::getFocusFlag, param.getFocusFlag());
        wrapper.eq(param.getOwnerId() != null, DutyRecord::getOwnerId, param.getOwnerId());
        wrapper.eq(param.getAssigneeId() != null, DutyRecord::getAssigneeId, param.getAssigneeId());
        wrapper.orderByDesc(DutyRecord::getHappenTime).orderByDesc(DutyRecord::getRecordId);
        return wrapper;
    }

    /**
     * 构建当前用户可见范围的条件：机构范围 + 值班员本人/被指派。
     *
     * @param userId 当前用户
     * @return 查询条件
     */
    private LambdaQueryWrapper<DutyRecord> visibleWrapper(Long userId) {
        return visibleWrapper(userId, false);
    }

    /**
     * 构建当前用户可见范围的条件：机构范围 + 值班员本人/被指派，组视图放宽到本班组记录。
     *
     * @param userId    当前用户
     * @param groupView 是否查看本班组全部（只读视图，不改写权限判断）
     * @return 查询条件
     */
    private LambdaQueryWrapper<DutyRecord> visibleWrapper(Long userId, boolean groupView) {
        LambdaQueryWrapper<DutyRecord> wrapper = buildScopeWrapper(userId);
        // D-24：信息记录对本单位全员可读（含下级视图读本级及下级），班组之间知情共享；
        // 写权限仍由 assertWritableRecord / assertProcessable / canOperate 按个人权责把控
        if (!groupView) {
            return wrapper;
        }
        Set<Long> memberIds = groupMemberIds(userId);
        if (memberIds.isEmpty()) {
            wrapper.apply("1 = 0");
            return wrapper;
        }
        wrapper.and(scope -> scope.in(DutyRecord::getOwnerId, memberIds)
                .or().eq(DutyRecord::getAssigneeId, userId));
        return wrapper;
    }

    /**
     * 查询当前用户所在班组的全部成员ID，含本人。
     *
     * @param userId 当前用户
     * @return 班组成员ID集合，未加入班组时为空
     */
    private Set<Long> groupMemberIds(Long userId) {
        List<DutyGroupMember> mine = groupMemberMapper.selectList(new LambdaQueryWrapper<DutyGroupMember>()
                .eq(DutyGroupMember::getUserId, userId));
        if (mine.isEmpty()) {
            return Collections.emptySet();
        }
        Set<Long> groupIds = mine.stream().map(DutyGroupMember::getGroupId).collect(Collectors.toSet());
        Set<Long> memberIds = groupMemberMapper.selectList(new LambdaQueryWrapper<DutyGroupMember>()
                        .in(DutyGroupMember::getGroupId, groupIds))
                .stream().map(DutyGroupMember::getUserId).collect(Collectors.toCollection(LinkedHashSet::new));
        // 组长可能未登记在班组成员表，补齐避免「本组全部」漏掉组长本人的记录
        groupMapper.selectBatchIds(groupIds).stream()
                .map(DutyGroup::getLeaderId).filter(Objects::nonNull).forEach(memberIds::add);
        memberIds.add(userId);
        return memberIds;
    }

    /**
     * 构建仅含机构范围的条件。
     *
     * @param userId 当前用户
     * @return 查询条件
     */
    private LambdaQueryWrapper<DutyRecord> buildScopeWrapper(Long userId) {
        Long currentOrgId = requireCurrentOrgId();
        Set<Long> orgIds = new LinkedHashSet<>();
        orgIds.add(currentOrgId);
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            orgIds.addAll(orgScopeService.getOrgAndDescendantIds(currentOrgId));
        }
        return new LambdaQueryWrapper<DutyRecord>().in(DutyRecord::getOrgId, orgIds);
    }

    /**
     * 获取记录或抛出业务异常。
     *
     * @param id 记录ID
     * @return 记录
     */
    private DutyRecord getRequired(Long id) {
        DutyRecord entity = this.getBaseMapper().selectById(id);
        if (entity == null) {
            throw new ServiceException("记录不存在或已被删除");
        }
        return entity;
    }

    /**
     * 校验记录属于当前机构，含下级视图不允许直接操作下级记录。
     *
     * @param entity 记录
     */
    private void assertCurrentOrg(DutyRecord entity) {
        if (!requireCurrentOrgId().equals(entity.getOrgId())) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
    }

    private DutyRecord lockCurrentRecord(Long id) {
        assertLocalView();
        DutyRecord entity = getBaseMapper().selectOne(new LambdaQueryWrapper<DutyRecord>()
                .eq(DutyRecord::getRecordId, id)
                .eq(DutyRecord::getOrgId, requireCurrentOrgId())
                .last("FOR UPDATE"));
        if (entity == null) {
            throw new ServiceException("事项不存在或不属于当前单位");
        }
        return entity;
    }

    private LambdaUpdateWrapper<DutyRecord> recordUpdate(DutyRecord entity) {
        return new LambdaUpdateWrapper<DutyRecord>()
                .eq(DutyRecord::getRecordId, entity.getRecordId())
                .eq(DutyRecord::getOrgId, entity.getOrgId())
                .set(DutyRecord::getUpdateBy, requireUserId())
                .set(DutyRecord::getUpdateTime, LocalDateTime.now(BUSINESS_ZONE));
    }

    private void assertOpen(DutyRecord entity, String action) {
        if (!STATUS_PENDING.equals(entity.getRecordStatus()) && !STATUS_PROCESSING.equals(entity.getRecordStatus())) {
            throw new ServiceException("待复核、已办结或已归档事项不能" + action);
        }
    }

    private void assertLocalView() {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new AccessDeniedException("含下级监管视图只读，请切换为本级后再操作");
        }
    }

    /**
     * 校验记录可读：当前机构始终可读，含下级监管视图可读下级记录。
     *
     * @param entity 记录
     */
    private void assertReadableRecord(DutyRecord entity) {
        boolean sameOrg = requireCurrentOrgId().equals(entity.getOrgId());
        boolean includeChildren = SecurityUtils.getCurrentIncludeChildren().orElse(false);
        boolean inScope = sameOrg || (includeChildren
                && orgScopeService.getOrgAndDescendantIds(requireCurrentOrgId()).contains(entity.getOrgId()));
        if (!inScope) {
            throw new AccessDeniedException("无权访问其他机构的信息记录");
        }
        // D-24：本单位（含下级视图）内记录全员可读，不再按本人/被指派/本班组收窄
    }

    /**
     * 编辑、删除：仅当前机构，值班员只能写本人登记、被指派的记录；已转派后原记录人只读。
     *
     * @param entity 记录
     */
    private void assertWritableRecord(DutyRecord entity, String permission) {
        assertCurrentOrg(entity);
        // 先看操作权，再看数据范围：数据范围只决定"能改本单位全部还是仅本人"，不能替代操作权限
        assertAuthority(permission);
        Long userId = requireUserId();
        if (userDataScope.seesWholeOrg()) {
            return;
        }
        if (!canOperate(entity, userId)) {
            throw new AccessDeniedException("当前账号或记录归属不允许执行该操作");
        }
    }

    /** 值班员、值班长、管理员都能登记；值班长单独值守时必须能自己记。 */
    private boolean canRegister() {
        return SecurityUtils.hasAuthority(PERM_CREATE);
    }

    /**
     * 处理、转派：值班员本人/被指派，或本级值班长；已转派后原记录人只读。
     *
     * @param entity 记录
     */
    private void assertProcessable(DutyRecord entity, String permission) {
        assertCurrentOrg(entity);
        assertAuthority(permission);
        Long userId = requireUserId();
        if (userDataScope.seesWholeOrg()) {
            return;
        }
        if (!canOperate(entity, userId)) {
            throw new AccessDeniedException("当前账号或记录归属不允许执行该操作");
        }
    }

    /**
     * 校验当前用户拥有指定操作权限。
     *
     * @param permission 权限码
     */
    private void assertAuthority(String permission) {
        if (!SecurityUtils.hasAuthority(permission)) {
            throw new AccessDeniedException("当前账号没有该操作权限");
        }
    }

    private boolean isOwnerOrAssignee(DutyRecord entity, Long userId) {
        return userId.equals(entity.getOwnerId()) || userId.equals(entity.getAssigneeId());
    }

    /**
     * 值班员对记录是否可写：已转派给他人时仅责任人可写，未转派时记录人或责任人可写。
     *
     * @param entity 记录
     * @param userId 当前用户
     * @return 是否可写
     */
    private boolean canOperate(DutyRecord entity, Long userId) {
        if (isTransferred(entity)) {
            return userId.equals(entity.getAssigneeId());
        }
        return isOwnerOrAssignee(entity, userId);
    }

    /**
     * 记录是否已转派给他人并被接手：责任人与记录人不一致且记录已离开 PENDING 状态。
     * 记录仍在 PENDING（对方尚未接手处理）期间不算锁定，创建人仍可编辑与重新指派，避免选错人后无法自救。
     *
     * @param entity 记录
     * @return 是否已转派
     */
    private boolean isTransferred(DutyRecord entity) {
        return entity.getAssigneeId() != null
                && !Objects.equals(entity.getAssigneeId(), entity.getOwnerId())
                && !STATUS_PENDING.equals(entity.getRecordStatus());
    }

    /**
     * 填充责任人快照。
     *
     * @param entity     记录
     * @param assigneeId 责任人ID
     */
    private void fillAssignee(DutyRecord entity, Long assigneeId) {
        if (assigneeId == null) {
            entity.setAssigneeId(null);
            entity.setAssigneeName(null);
            return;
        }
        SysUser assignee = userMapper.selectById(assigneeId);
        // 以记录自身机构为准：外部接入没有登录态，责任人必须属于目标机构而不是当前会话机构
        Long targetOrgId = entity.getOrgId() != null ? entity.getOrgId() : requireCurrentOrgId();
        if (assignee == null || !Objects.equals(assignee.getOrgId(), targetOrgId)
                || !Integer.valueOf(1).equals(assignee.getStatus())) {
            throw new ServiceException("责任人必须是当前单位的有效用户");
        }
        entity.setAssigneeId(assigneeId);
        entity.setAssigneeName(assignee.getNickName());
    }

    /**
     * 填充班次快照，优先使用显式班次，否则按发生时间匹配当前机构启用的班次。
     *
     * @param entity     记录
     * @param shiftId    班次ID
     * @param happenTime 发生时间
     */
    private void fillShift(DutyRecord entity, Long shiftId, LocalDateTime happenTime) {
        DutyShiftResolver.ResolvedShift shift =
                shiftResolver.resolve(entity.getOrgId(), happenTime, shiftId);
        entity.setShiftId(shift.shiftId());
        entity.setShiftDate(shift.shiftDate());
        entity.setShiftName(shift.shiftName());
    }

    /**
     * 生成按机构、按日递增的事项编号。
     *
     * @param orgId      机构ID
     * @param happenTime 发生时间
     * @return 事项编号
     */
    private String nextRecordNo(Long orgId, LocalDateTime happenTime) {
        // 统一号段发号：按机构、按业务日期原子递增，不再扫最大号（并发下会撞号）
        return bizNoGenerator.nextDailyNo("XX", orgId, 3, happenTime.toLocalDate());
    }

    private void syncAttachments(Long recordId, List<Long> attachmentIds) {
        List<DutyRecordAttachment> existing = attachmentMapper.selectList(
                new LambdaQueryWrapper<DutyRecordAttachment>().eq(DutyRecordAttachment::getRecordId, recordId));
        Set<Long> wanted = attachmentIds == null ? Collections.emptySet() : new HashSet<>(attachmentIds);
        for (DutyRecordAttachment attachment : existing) {
            if (!wanted.contains(attachment.getAttachmentId())) {
                deleteAttachmentFile(attachment);
                attachmentMapper.deleteById(attachment.getAttachmentId());
            }
        }
        if (wanted.isEmpty()) {
            return;
        }
        Long userId = requireUserId();
        List<DutyRecordAttachment> uploads = attachmentMapper.selectBatchIds(wanted);
        for (DutyRecordAttachment upload : uploads) {
            if (upload.getRecordId() == null && Objects.equals(upload.getUploadedBy(), userId)) {
                upload.setRecordId(recordId);
                attachmentMapper.updateById(upload);
            }
        }
    }

    private void removeAttachments(Long recordId, boolean deleteFiles) {
        List<DutyRecordAttachment> attachments = attachmentMapper.selectList(
                new LambdaQueryWrapper<DutyRecordAttachment>().eq(DutyRecordAttachment::getRecordId, recordId));
        for (DutyRecordAttachment attachment : attachments) {
            if (deleteFiles) {
                deleteAttachmentFile(attachment);
            }
            attachmentMapper.deleteById(attachment.getAttachmentId());
        }
    }

    private void deleteAttachmentFile(DutyRecordAttachment attachment) {
        fileStorageService.delete("duty-record/" + attachment.getStoredName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void linkEvent(Long recordId, DutyRecordLinkEventRequest request) {
        DutyRecord record = getById(recordId);
        if (record == null) {
            throw new ServiceException("记录不存在");
        }
        if (!Objects.equals(requireCurrentOrgId(), record.getOrgId())) {
            throw new ServiceException("只能关联本机构的记录");
        }
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            throw new ServiceException("含下级监管视图只读，请切换为本级后再操作");
        }
        if (STATUS_ARCHIVED.equals(record.getRecordStatus())) {
            throw new ServiceException("已归档事项不可再关联事件");
        }
        if (record.getEventId() != null) {
            throw new ServiceException("该事项已关联事件，不可重复覆盖");
        }
        if (request == null) {
            throw new ServiceException("请选择事件或填写新事件");
        }
        Long eventId = request.getEventId();
        String eventNo;
        if (eventId != null) {
            PlanEvent event = eventQueryService.requireLocal(eventId);
            if ("CANCELED".equals(event.getStatus())) {
                throw new ServiceException("已作废的事件不能关联");
            }
            eventQueryService.bindRecord(eventId, recordId);
            eventNo = event.getEventNo();
        } else {
            if (!StringUtils.hasText(request.getTitle()) || !StringUtils.hasText(request.getCategory())) {
                throw new ServiceException("请填写事件标题与事件类别");
            }
            PlanEvent event = new PlanEvent();
            event.setTitle(request.getTitle().trim());
            event.setCategory(request.getCategory());
            event.setLevel(request.getLevel());
            event.setImpactDegree(request.getImpactDegree());
            event.setRoad(request.getRoad());
            event.setDirection(request.getDirection());
            event.setRegion(request.getRegion());
            event.setOccurredAt(request.getOccurredAt() == null ? record.getHappenTime() : request.getOccurredAt());
            event.setLocation(StringUtils.hasText(request.getLocation()) ? request.getLocation() : record.getLocation());
            event.setDescription(StringUtils.hasText(request.getDescription())
                    ? request.getDescription() : record.getRecordContent());
            event.setSourceSystem("应急值守");
            event.setSourceType("DUTY_RECORD");
            event.setRecordId(recordId);
            event.setReporter(StringUtils.hasText(record.getOwnerName())
                    ? record.getOwnerName() : currentUserName(SecurityUtils.getCurrentUserId().orElse(null)));
            eventId = planEventService.create(event);
            eventNo = event.getEventNo();
        }
        record.setEventId(eventId);
        updateById(record);
        addLog(recordId, "LINK_EVENT", "关联事件 " + eventNo);
    }

    private Path attachmentRoot() {
        return Paths.get(uploadDir, "duty-record").toAbsolutePath().normalize();
    }

    private void addLog(Long recordId, String action, String remark) {
        DutyRecordLog log = new DutyRecordLog();
        log.setRecordId(recordId);
        log.setAction(action);
        Long userId = requireUserId();
        log.setOperatorId(userId);
        log.setOperatorName(currentUserName(userId));
        log.setRemark(abbreviate(remark, 500));
        log.setCreateTime(LocalDateTime.now(BUSINESS_ZONE));
        recordLogMapper.insert(log);
    }

    private String writeExtraFields(Map<String, String> extraFields) {
        if (extraFields == null || extraFields.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(extraFields);
        } catch (Exception e) {
            throw new ServiceException("扩展字段格式不正确");
        }
    }

    private Map<String, String> readExtraFields(String json) {
        if (!StringUtils.hasText(json)) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, String>>() {
            });
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private String sourceName(String source) {
        if ("VOICE".equals(source)) {
            return "语音来电";
        }
        if ("CUSTOMER".equals(source)) {
            return "客服工单";
        }
        if ("PATROL".equals(source)) {
            return "巡查发现";
        }
        if ("TRANSFER".equals(source)) {
            return "转接咨诉";
        }
        if ("ASSURANCE".equals(source)) {
            return "保障任务";
        }
        if ("SYSTEM".equals(source)) {
            return "系统推送";
        }
        return "手工登记";
    }

    private List<String> currentRoles(Long userId) {
        return userRoleMapper.selectRoleCodesByUserId(userId);
    }

    private String currentUserName(Long userId) {
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : user.getNickName();
    }

    private Long requireUserId() {
        return SecurityUtils.getCurrentUserId().orElseThrow(() -> new AccessDeniedException("登录已失效"));
    }

    private Long requireCurrentOrgId() {
        return SecurityUtils.getCurrentOrgId().orElseThrow(() -> new AccessDeniedException("当前机构信息缺失"));
    }

    private long countByWrapper(LambdaQueryWrapper<DutyRecord> wrapper) {
        return super.count(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void closeFromTransfer(Long recordId, String remark) {
        syncFromExternalSource(null, recordId, "TRANSFER", null, STATUS_COMPLETED,
                null, null, remark, LocalDateTime.now(BUSINESS_ZONE),
                SecurityUtils.getCurrentUserId().orElse(null),
                "转接咨诉联动", StringUtils.hasText(remark) ? remark : "转接咨诉办结联动");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindExternalSourceRef(Long recordId, String source, String sourceNo, Long sourceRefId) {
        if (recordId == null) {
            return;
        }
        DutyRecord record = this.getById(recordId);
        if (record == null) {
            return;
        }
        if (StringUtils.hasText(source)) {
            record.setSource(source);
        }
        if (StringUtils.hasText(sourceNo)) {
            record.setSourceNo(sourceNo);
        }
        if (sourceRefId != null) {
            record.setSourceRefId(sourceRefId);
        }
        this.updateById(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncFromExternalSource(Long orgId, Long recordId, String source, Long sourceRefId,
                                       String targetRecordStatus, Long assigneeId, String assigneeName,
                                       String processResult, LocalDateTime completedAt,
                                       Long actorId, String actionLabel, String logRemark) {
        DutyRecord record = null;
        if (recordId != null) {
            LambdaQueryWrapper<DutyRecord> query = new LambdaQueryWrapper<DutyRecord>()
                    .eq(DutyRecord::getRecordId, recordId);
            if (orgId != null) {
                query.eq(DutyRecord::getOrgId, orgId);
            }
            record = this.getBaseMapper().selectOne(query.last("FOR UPDATE"));
        } else if (StringUtils.hasText(source) && sourceRefId != null) {
            LambdaQueryWrapper<DutyRecord> query = new LambdaQueryWrapper<DutyRecord>()
                    .eq(DutyRecord::getSource, source)
                    .eq(DutyRecord::getSourceRefId, sourceRefId);
            if (orgId != null) {
                query.eq(DutyRecord::getOrgId, orgId);
            }
            record = this.getBaseMapper().selectOne(query.orderByDesc(DutyRecord::getRecordId).last("LIMIT 1 FOR UPDATE"));
        }
        if (record == null || STATUS_ARCHIVED.equals(record.getRecordStatus())) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        if (StringUtils.hasText(targetRecordStatus)) {
            record.setRecordStatus(targetRecordStatus);
            if (STATUS_COMPLETED.equals(targetRecordStatus)) {
                record.setReviewStatus(REVIEW_APPROVED);
                record.setCorrectionDeadline(null);
                record.setCompletedAt(completedAt != null ? completedAt : now);
                record.setReviewerId(actorId);
                record.setReviewedAt(now);
                record.setReviewComment(StringUtils.hasText(actionLabel)
                        ? actionLabel + "自动联动" : "业务模块办结自动联动");
            } else if (STATUS_PENDING_REVIEW.equals(targetRecordStatus)) {
                // 外置模块由原菜单验收/反馈，不进入信息记录的「待我复核」队列
                record.setReviewStatus("NOT_REQUIRED");
                record.setCompletedAt(null);
            } else {
                record.setCompletedAt(null);
                if (REVIEW_PENDING.equals(record.getReviewStatus())) {
                    record.setReviewStatus(null);
                }
            }
        }
        if (assigneeId != null) {
            record.setAssigneeId(assigneeId);
            record.setAssigneeName(StringUtils.hasText(assigneeName) ? assigneeName : currentUserName(assigneeId));
        }
        if (StringUtils.hasText(processResult)) {
            record.setProcessResult(abbreviate(processResult.strip(), 2000));
        }
        record.setUpdateTime(now);
        if (actorId != null) {
            record.setUpdateBy(actorId);
        }
        this.updateById(record);
        if (StringUtils.hasText(actionLabel) || StringUtils.hasText(logRemark)) {
            DutyRecordLog entry = new DutyRecordLog();
            entry.setRecordId(record.getRecordId());
            entry.setAction(StringUtils.hasText(actionLabel) ? actionLabel : "业务联动更新");
            entry.setOperatorId(actorId);
            entry.setOperatorName(actorId == null ? INBOUND_OPERATOR_NAME : currentUserName(actorId));
            entry.setRemark(abbreviate(logRemark, 500));
            entry.setCreateTime(now);
            recordLogMapper.insert(entry);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncContentFromExternalSource(Long orgId, Long recordId, String source, Long sourceRefId,
                                              String title, String content,
                                              Long actorId, String actionLabel, String logRemark) {
        DutyRecord record = null;
        if (recordId != null) {
            LambdaQueryWrapper<DutyRecord> query = new LambdaQueryWrapper<DutyRecord>()
                    .eq(DutyRecord::getRecordId, recordId);
            if (orgId != null) {
                query.eq(DutyRecord::getOrgId, orgId);
            }
            record = this.getBaseMapper().selectOne(query.last("FOR UPDATE"));
        } else if (StringUtils.hasText(source) && sourceRefId != null) {
            LambdaQueryWrapper<DutyRecord> query = new LambdaQueryWrapper<DutyRecord>()
                    .eq(DutyRecord::getSource, source)
                    .eq(DutyRecord::getSourceRefId, sourceRefId);
            if (orgId != null) {
                query.eq(DutyRecord::getOrgId, orgId);
            }
            record = this.getBaseMapper().selectOne(query.orderByDesc(DutyRecord::getRecordId).last("LIMIT 1 FOR UPDATE"));
        }
        if (record == null || STATUS_ARCHIVED.equals(record.getRecordStatus())) {
            return;
        }
        boolean changed = false;
        if (StringUtils.hasText(title)) {
            String trimmedTitle = abbreviate(title.strip(), 200);
            if (!Objects.equals(record.getRecordTitle(), trimmedTitle)) {
                record.setRecordTitle(trimmedTitle);
                changed = true;
            }
        }
        if (StringUtils.hasText(content)) {
            String trimmedContent = abbreviate(content.strip(), 2000);
            if (!Objects.equals(record.getRecordContent(), trimmedContent)) {
                record.setRecordContent(trimmedContent);
                changed = true;
            }
        }
        if (!changed) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        record.setUpdateTime(now);
        if (actorId != null) {
            record.setUpdateBy(actorId);
        }
        this.updateById(record);
        if (StringUtils.hasText(actionLabel) || StringUtils.hasText(logRemark)) {
            DutyRecordLog entry = new DutyRecordLog();
            entry.setRecordId(record.getRecordId());
            entry.setAction(StringUtils.hasText(actionLabel) ? actionLabel : "业务联动更新");
            entry.setOperatorId(actorId);
            entry.setOperatorName(actorId == null ? INBOUND_OPERATOR_NAME : currentUserName(actorId));
            entry.setRemark(abbreviate(logRemark, 500));
            entry.setCreateTime(now);
            recordLogMapper.insert(entry);
        }
    }

    private boolean isExternalManaged(DutyRecord entity) {
        if (entity == null) {
            return false;
        }
        if (entity.getSource() != null && EXTERNAL_MANAGED_SOURCES.contains(entity.getSource())) {
            return true;
        }
        if (entity.getRecordId() == null || "MANUAL".equals(entity.getSource())) {
            return false;
        }
        // 兼容历史数据：曾以 VOICE 等来源建账但实际关联到投诉工单或转接咨诉的记录
        if (complaintMapper != null) {
            Long complaintCount = complaintMapper.selectCount(new LambdaQueryWrapper<DutyComplaint>()
                    .eq(DutyComplaint::getRecordId, entity.getRecordId())
                    .notIn(DutyComplaint::getStatus, List.of("CLOSED", "CANCELLED")));
            if (complaintCount != null && complaintCount > 0) {
                return true;
            }
        }
        if (transferTaskMapper != null) {
            Long transferCount = transferTaskMapper.selectCount(new LambdaQueryWrapper<DutyTransferTask>()
                    .eq(DutyTransferTask::getRecordId, entity.getRecordId())
                    .notIn(DutyTransferTask::getStatus, List.of("CLOSED", "CANCELLED")));
            if (transferCount != null && transferCount > 0) {
                return true;
            }
        }
        return false;
    }

    private void assertNotExternalManaged(DutyRecord entity) {
        if (isExternalManaged(entity)) {
            throw new ServiceException("该事项由对应业务模块办理，请前往原模块操作");
        }
    }

    private record LegacyExternalRef(String source, String sourceNo, Long sourceRefId) {
    }

    /**
     * 批量识别历史以 VOICE 等来源入库、但实际已关联投诉工单或转接咨诉的记录，
     * 避免 N+1 查询，并让前端列表/详情统一按外置只读镜像展示「前往办理」。
     */
    private Map<Long, LegacyExternalRef> resolveLegacyExternalRefs(List<DutyRecord> records) {
        if (records == null || records.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> candidateIds = records.stream()
                .filter(Objects::nonNull)
                .filter(r -> r.getRecordId() != null
                        && !"MANUAL".equals(r.getSource())
                        && (r.getSource() == null || !EXTERNAL_MANAGED_SOURCES.contains(r.getSource())))
                .map(DutyRecord::getRecordId)
                .distinct()
                .collect(Collectors.toList());
        if (candidateIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, LegacyExternalRef> result = new HashMap<>();
        if (complaintMapper != null) {
            List<DutyComplaint> tickets = complaintMapper.selectList(new LambdaQueryWrapper<DutyComplaint>()
                    .in(DutyComplaint::getRecordId, candidateIds)
                    .notIn(DutyComplaint::getStatus, List.of("CLOSED", "CANCELLED")));
            if (tickets != null) {
                for (DutyComplaint ticket : tickets) {
                    if (ticket.getRecordId() != null) {
                        result.putIfAbsent(ticket.getRecordId(),
                                new LegacyExternalRef("CUSTOMER", ticket.getComplaintNo(), ticket.getComplaintId()));
                    }
                }
            }
        }
        if (transferTaskMapper != null) {
            List<DutyTransferTask> tasks = transferTaskMapper.selectList(new LambdaQueryWrapper<DutyTransferTask>()
                    .in(DutyTransferTask::getRecordId, candidateIds)
                    .notIn(DutyTransferTask::getStatus, List.of("CLOSED", "CANCELLED")));
            if (tasks != null) {
                for (DutyTransferTask task : tasks) {
                    if (task.getRecordId() != null) {
                        result.putIfAbsent(task.getRecordId(),
                                new LegacyExternalRef("TRANSFER", task.getTaskNo(), task.getTaskId()));
                    }
                }
            }
        }
        return result;
    }

    private DutyRecordVO toVO(DutyRecord entity, boolean detail) {
        return toVO(entity, detail, null);
    }

    private DutyRecordVO toVO(DutyRecord entity, boolean detail, LegacyExternalRef legacyRef) {
        DutyRecordVO vo = new DutyRecordVO();
        BeanUtil.copyProperties(entity, vo, CopyOptions.create().setIgnoreProperties("extraFields"));
        vo.setExtraFields(readExtraFields(entity.getExtraFields()));
        if (legacyRef != null) {
            vo.setSource(legacyRef.source());
            if (StringUtils.hasText(legacyRef.sourceNo())) {
                vo.setSourceNo(legacyRef.sourceNo());
            }
            vo.setSourceRefId(legacyRef.sourceRefId());
            vo.setOperable(false);
        } else {
            vo.setOperable(isWritableRecord(entity));
        }
        if (entity.getEventId() != null) {
            vo.setEventNo(eventQueryService.eventNo(entity.getEventId()));
        }
        if (detail) {
            vo.setAttachments(attachmentMapper.selectList(new LambdaQueryWrapper<DutyRecordAttachment>()
                            .eq(DutyRecordAttachment::getRecordId, entity.getRecordId())
                            .orderByAsc(DutyRecordAttachment::getAttachmentId))
                    .stream().map(this::toAttachmentVO).collect(Collectors.toList()));
            vo.setTimeline(recordLogMapper.selectList(new LambdaQueryWrapper<DutyRecordLog>()
                            .eq(DutyRecordLog::getRecordId, entity.getRecordId())
                            .orderByAsc(DutyRecordLog::getLogId))
                    .stream().map(this::toLogVO).collect(Collectors.toList()));
        }
        return vo;
    }

    /**
     * 当前登录用户对该记录是否可写：含下级监管视图只读；
     * 全机构数据范围可写全部，否则按记录归属（转派接手后仅责任人可写，PENDING 允许创建人自救）。
     *
     * @param entity 记录
     * @return 是否可写
     */
    private boolean isWritableRecord(DutyRecord entity) {
        if (SecurityUtils.getCurrentIncludeChildren().orElse(false)) {
            return false;
        }
        if (entity.getSource() != null && EXTERNAL_MANAGED_SOURCES.contains(entity.getSource())) {
            return false;
        }
        Long orgId = SecurityUtils.getCurrentOrgId().orElse(null);
        Long userId = SecurityUtils.getCurrentUserId().orElse(null);
        if (orgId == null || userId == null || !Objects.equals(orgId, entity.getOrgId())) {
            return false;
        }
        if (userDataScope.seesWholeOrg()) {
            return true;
        }
        return canOperate(entity, userId);
    }

    private DutyRecordAttachmentVO toAttachmentVO(DutyRecordAttachment attachment) {
        DutyRecordAttachmentVO vo = new DutyRecordAttachmentVO();
        vo.setAttachmentId(attachment.getAttachmentId());
        vo.setFileName(attachment.getFileName());
        vo.setFileSize(attachment.getFileSize());
        vo.setContentType(attachment.getContentType());
        return vo;
    }

    private DutyRecordLogVO toLogVO(DutyRecordLog log) {
        DutyRecordLogVO vo = new DutyRecordLogVO();
        vo.setLogId(log.getLogId());
        vo.setAction(log.getAction());
        vo.setOperatorName(log.getOperatorName());
        vo.setRemark(log.getRemark());
        vo.setCreateTime(log.getCreateTime());
        return vo;
    }

    private IPage<DutyRecordVO> convertPage(IPage<DutyRecord> page) {
        Map<Long, LegacyExternalRef> legacyRefs = resolveLegacyExternalRefs(page.getRecords());
        List<DutyRecordVO> voList = page.getRecords().stream()
                .map(entity -> toVO(entity, false, legacyRefs.get(entity.getRecordId())))
                .collect(Collectors.toList());
        IPage<DutyRecordVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }
}
