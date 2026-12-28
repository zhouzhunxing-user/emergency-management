package com.jtzn.emergency.visualization.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.attachment.pojo.AttachmentVO;
import com.jtzn.emergency.common.attachment.service.AttachmentService;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalEngineService;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.approval.ApprovalStartCommand;
import com.jtzn.emergency.common.approval.ApprovalInstance;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.common.sequence.BizNoGenerator;
import com.jtzn.emergency.evaluation.entity.EvalReplay;
import com.jtzn.emergency.evaluation.entity.EvalReplayNode;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalReplayMapper;
import com.jtzn.emergency.evaluation.mapper.EvalReplayNodeMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.visualization.entity.Report;
import com.jtzn.emergency.visualization.entity.ReportVersion;
import com.jtzn.emergency.visualization.mapper.ReportMapper;
import com.jtzn.emergency.visualization.mapper.ReportVersionMapper;
import com.jtzn.emergency.visualization.pojo.ReportContent;
import com.jtzn.emergency.visualization.pojo.request.GenerateReportRequest;
import com.jtzn.emergency.visualization.pojo.request.ReportEditRequest;
import com.jtzn.emergency.visualization.pojo.request.ReportPageQuery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 报告：草稿生成、编辑与版本、确认、撤回、归档、外部报告上传与查询。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportService {

    /** 业务时区：统一按北京时间记录确认/归档时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Set<String> REPORTABLE = Set.of("CONFIRMED", "REPORTED", "ARCHIVED");
    private static final int MAX_PAGE_SIZE = 100;

    private final ReportMapper reportMapper;
    private final ReportVersionMapper versionMapper;
    private final EvalTaskMapper taskMapper;
    private final EvalReplayMapper replayMapper;
    private final EvalReplayNodeMapper nodeMapper;
    private final ReportDraftBuilder draftBuilder;
    private final AttachmentService attachmentService;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final BizScope bizScope;
    private final ObjectMapper objectMapper;
    private final BizNoGenerator bizNoGenerator;
    /** 报告类型白名单：含体系、综合能力、4类能力专项、预案、效果、损失、过程再现与外部上传。 */
    private static final Set<String> REPORT_TYPES = Set.of("EVAL_SYSTEM", "EVAL_CAPABILITY",
            "EVAL_TEAM", "EVAL_RESOURCE", "EVAL_EQUIPMENT", "EVAL_TECH",
            "EVAL_PLAN", "EVAL_EFFECT", "EVAL_LOSS", "EVAL_REPLAY", "EXTERNAL");
    private static final Set<String> CAPABILITY_SPECIALTY_TYPES = Set.of(
            "EVAL_TEAM", "EVAL_RESOURCE", "EVAL_EQUIPMENT", "EVAL_TECH");

    private final ApprovalPort approvalPort;
    private final NoticeService noticeService;
    private final CommonTemplateService templateService;

    /** 电子签章端口（可选注入，兼容历史单测构造函数） */
    @Autowired(required = false)
    private com.jtzn.emergency.integration.port.EsignPort esignPort;

    /** 统一审批引擎（可选注入，兼容历史单测构造函数） */
    @Autowired(required = false)
    private ApprovalEngineService approvalEngineService;

    /**
     * 从评估任务生成报告草稿：已生成时直接返回原报告。
     *
     * @param taskId 任务ID
     * @return 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createForTask(Long taskId) {
        EvalTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("评估任务不存在");
        }
        bizScope.assertReadable(task.getOrgId());
        if ("CANCELLED".equals(task.getStatus())) {
            throw new ServiceException("已取消的任务不能生成报告");
        }
        rejectHistory(task);
        if (!REPORTABLE.contains(task.getStatus())) {
            throw new ServiceException("请先确认评估结果再生成报告");
        }
        requireLocalOrg(task.getOrgId(), "只能为本机构的评估任务生成报告");
        if (task.getReportId() != null) {
            Report existing = reportMapper.selectById(task.getReportId());
            if (existing == null) {
                // 草稿报告已被删除：把任务退回已确认，重新生成
                taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                        .eq(EvalTask::getTaskId, taskId)
                        .eq(EvalTask::getStatus, "REPORTED")
                        .set(EvalTask::getStatus, "CONFIRMED")
                        .set(EvalTask::getReportId, null));
                task.setReportId(null);
                task.setStatus("CONFIRMED");
            } else if ("DRAFT".equals(existing.getStatus())) {
                // 草稿允许按最新评估结果重同步，不再「生成即锁死」
                resyncDraft(existing.getReportId());
                return existing.getReportId();
            } else {
                return existing.getReportId();
            }
        }
        // 依赖下游 CAS 更新与发号器保证并发幂等，不再借用值班配置行锁
        if (orgMapper.selectById(task.getOrgId()) == null) {
            throw new ServiceException("评估任务归属机构不存在");
        }
        ReportDraftBuilder.Draft draft = draftBuilder.forTask(task);
        Report report = newReport(task.getOrgId(), draft, "EVAL_TASK", taskId, task.getPeriod());
        reportMapper.insert(report);
        insertVersion(report, 1, "系统根据评估任务生成");
        int updated = taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                .eq(EvalTask::getTaskId, taskId)
                .eq(EvalTask::getStatus, "CONFIRMED")
                .isNull(EvalTask::getReportId)
                .set(EvalTask::getStatus, "REPORTED")
                .set(EvalTask::getReportId, report.getReportId()));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        return report.getReportId();
    }

    /**
     * 按最新评估结果重同步草稿报告，并递增版本留痕。
     *
     * @param reportId 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void resyncDraft(Long reportId) {
        Report report = requireEditable(reportId);
        if (!"DRAFT".equals(report.getStatus())) {
            throw new ServiceException("只有草稿报告可以重同步");
        }
        if (report.getRelatedId() == null) {
            throw new ServiceException("该报告未关联评估任务或事件，无法重同步");
        }
        if ("EVAL_REPLAY".equals(report.getRelatedType())) {
            resyncReplayDraft(report);
            return;
        }
        if (!"EVAL_TASK".equals(report.getRelatedType())) {
            throw new ServiceException("只有评估任务报告可以重同步");
        }
        EvalTask task = taskMapper.selectById(report.getRelatedId());
        if (task == null || !Objects.equals(task.getOrgId(), report.getOrgId())) {
            throw new ServiceException("关联评估任务不存在或不属于本机构");
        }
        rejectHistory(task);
        if (!REPORTABLE.contains(task.getStatus())) {
            throw new ServiceException("评估任务尚未确认，无法重同步报告");
        }
        ReportDraftBuilder.Draft draft = draftBuilder.forTask(task, report.getReportType());
        applyDraft(report, draft, "按最新评估结果重同步草稿");
        if ("CONFIRMED".equals(task.getStatus())) {
            taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                    .eq(EvalTask::getTaskId, task.getTaskId())
                    .eq(EvalTask::getStatus, "CONFIRMED")
                    .set(EvalTask::getStatus, "REPORTED")
                    .set(EvalTask::getReportId, reportId));
        }
    }

    /**
     * 过程再现草稿重同步：回查关联事件的最新评估任务与再现节点，重写正文并递增版本。
     *
     * @param report 报告
     */
    private void resyncReplayDraft(Report report) {
        EvalReplay replay = replayMapper.selectById(report.getRelatedId());
        if (replay == null || !Objects.equals(replay.getReportId(), report.getReportId())) {
            throw new ServiceException("关联的事件过程再现不存在或已解绑");
        }
        EvalTask task = latestTaskOfEvent(replay.getEventId());
        if (task == null) {
            throw new ServiceException("事件缺少评估任务，无法重同步再现报告");
        }
        rejectHistory(task);
        List<EvalReplayNode> nodes = nodeMapper.selectList(new LambdaQueryWrapper<EvalReplayNode>()
                .eq(EvalReplayNode::getReplayId, replay.getReplayId())
                .orderByAsc(EvalReplayNode::getNodeTime)
                .orderByAsc(EvalReplayNode::getNodeId));
        ReportDraftBuilder.Draft draft = draftBuilder.forReplay(task, replay, nodes);
        applyDraft(report, draft, "按最新事件过程再现重同步草稿");
    }

    /**
     * 用草稿内容覆盖报告并留痕新版本（CAS 校验仍为草稿）。
     *
     * @param report 报告
     * @param draft  草稿内容
     * @param note   版本说明
     */
    private void applyDraft(Report report, ReportDraftBuilder.Draft draft, String note) {
        int nextVersion = (report.getVersionNo() == null ? 1 : report.getVersionNo()) + 1;
        int updated = reportMapper.update(null, new LambdaUpdateWrapper<Report>()
                .eq(Report::getReportId, report.getReportId())
                .eq(Report::getStatus, "DRAFT")
                .set(Report::getTitle, draft.title())
                .set(Report::getSummary, draft.summary())
                .set(Report::getContentJson, draft.contentJson())
                .set(Report::getDataStatusJson, draft.dataStatusJson())
                .set(Report::getPeriod, draft.period())
                .set(Report::getVersionNo, nextVersion));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        report.setTitle(draft.title());
        report.setSummary(draft.summary());
        report.setContentJson(draft.contentJson());
        report.setVersionNo(nextVersion);
        insertVersion(report, nextVersion, note);
    }

    /**
     * 删除草稿报告，并解除评估任务/过程再现的绑定。
     *
     * @param reportId 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteDraft(Long reportId) {
        Report report = requireEditable(reportId);
        if (!"DRAFT".equals(report.getStatus())) {
            throw new ServiceException("只有草稿报告可以删除");
        }
        int deleted = reportMapper.delete(new LambdaQueryWrapper<Report>()
                .eq(Report::getReportId, reportId)
                .eq(Report::getStatus, "DRAFT"));
        if (deleted == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        versionMapper.delete(new LambdaQueryWrapper<ReportVersion>()
                .eq(ReportVersion::getReportId, reportId));
        // 无条件清理附件：系统生成（GENERATED）草稿同样可能挂补充附件，0 行时内部安全无操作
        attachmentService.deleteByBiz("REPORT", reportId);
        if ("EVAL_TASK".equals(report.getRelatedType()) && report.getRelatedId() != null) {
            EvalTask task = taskMapper.selectById(report.getRelatedId());
            if (task != null) {
                taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                        .eq(EvalTask::getTaskId, task.getTaskId())
                        .set(EvalTask::getReportId, null)
                        .set(EvalTask::getStatus, "REPORTED".equals(task.getStatus())
                                ? "CONFIRMED" : task.getStatus()));
            }
        }
        if ("EVAL_REPLAY".equals(report.getRelatedType()) && report.getRelatedId() != null) {
            replayMapper.update(null, new LambdaUpdateWrapper<EvalReplay>()
                    .eq(EvalReplay::getReplayId, report.getRelatedId())
                    .set(EvalReplay::getReportId, null));
        }
    }

    /**
     * 生成事件流程再现报告草稿。
     *
     * @param taskId 任务ID
     * @return 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createForReplay(Long taskId) {
        EvalTask task = taskMapper.selectById(taskId);
        if (task == null || task.getEventId() == null) {
            throw new ServiceException("评估任务不存在或未关联事件");
        }
        if ("CANCELLED".equals(task.getStatus())) {
            throw new ServiceException("已取消的任务不能生成再现报告");
        }
        rejectHistory(task);
        bizScope.assertReadable(task.getOrgId());
        requireLocalOrg(task.getOrgId(), "只能为本机构的事件生成再现报告");
        EvalReplay replay = replayMapper.selectOne(new LambdaQueryWrapper<EvalReplay>()
                .eq(EvalReplay::getEventId, task.getEventId()).last("LIMIT 1"));
        if (replay == null) {
            throw new ServiceException("暂无事件过程再现节点，请先同步事件流程");
        }
        if (replay.getReportId() != null) {
            Report existing = reportMapper.selectById(replay.getReportId());
            if (existing == null) {
                // 报告已被删除：清空失效关联后继续重新生成，不能把孤儿 ID 直接返回给前端
                replayMapper.update(null, new LambdaUpdateWrapper<EvalReplay>()
                        .eq(EvalReplay::getReplayId, replay.getReplayId())
                        .set(EvalReplay::getReportId, null));
                replay.setReportId(null);
            } else {
                if ("DRAFT".equals(existing.getStatus())) {
                    // 草稿允许按最新再现节点重同步，与 createForTask 行为一致
                    resyncDraft(existing.getReportId());
                }
                return existing.getReportId();
            }
        }
        // 依赖发号器保证唯一，不再借用值班配置行锁
        if (orgMapper.selectById(task.getOrgId()) == null) {
            throw new ServiceException("评估任务归属机构不存在");
        }
        List<EvalReplayNode> nodes = nodeMapper.selectList(new LambdaQueryWrapper<EvalReplayNode>()
                .eq(EvalReplayNode::getReplayId, replay.getReplayId())
                .orderByAsc(EvalReplayNode::getNodeTime)
                .orderByAsc(EvalReplayNode::getNodeId));
        ReportDraftBuilder.Draft draft = draftBuilder.forReplay(task, replay, nodes);
        Report report = newReport(task.getOrgId(), draft, "EVAL_REPLAY", replay.getReplayId(), task.getPeriod());
        reportMapper.insert(report);
        insertVersion(report, 1, "系统根据过程再现生成");
        replay.setReportId(report.getReportId());
        replayMapper.updateById(replay);
        return report.getReportId();
    }

    /**
     * 生成报告草稿，可覆盖标题与摘要。
     *
     * @param request 报告类型与评估任务
     * @return 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long generate(GenerateReportRequest request) {
        if (request == null || request.getTaskId() == null) {
            throw new ServiceException("请选择关联的评估任务");
        }
        EvalTask task = taskMapper.selectById(request.getTaskId());
        if (task == null) {
            throw new ServiceException("评估任务不存在");
        }
        rejectHistory(task);
        String expected = draftBuilder.reportTypeOf(task.getEvalType());
        String type = StringUtils.hasText(request.getReportType()) ? request.getReportType().strip() : expected;
        boolean existed;
        Long reportId;
        if ("EVAL_REPLAY".equals(type)) {
            EvalReplay replay = replayMapper.selectOne(new LambdaQueryWrapper<EvalReplay>()
                    .eq(EvalReplay::getEventId, task.getEventId()).last("LIMIT 1"));
            existed = replay != null && replay.getReportId() != null;
            reportId = createForReplay(task.getTaskId());
        } else if ("CAPABILITY".equals(task.getEvalType()) && CAPABILITY_SPECIALTY_TYPES.contains(type)) {
            Report existing = reportMapper.selectOne(new LambdaQueryWrapper<Report>()
                    .eq(Report::getRelatedType, "EVAL_TASK")
                    .eq(Report::getRelatedId, task.getTaskId())
                    .eq(Report::getReportType, type)
                    .last("LIMIT 1"));
            existed = existing != null;
            reportId = createForCapabilitySpecialty(task.getTaskId(), type);
        } else {
            if (!expected.equals(type)) {
                throw new ServiceException("报告类型与评估任务不一致");
            }
            existed = task.getReportId() != null;
            reportId = createForTask(task.getTaskId());
        }
        if (!existed && (StringUtils.hasText(request.getTitle()) || StringUtils.hasText(request.getSummary()))) {
            applyOverrides(reportId, request.getTitle(), request.getSummary());
        }
        return reportId;
    }

    /**
     * 基于已确认的能力评估任务生成队伍/资源/装备/技术四类专项报告草稿。
     *
     * @param taskId        能力评估任务ID
     * @param specialtyType 专项报告类型编码
     * @return 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createForCapabilitySpecialty(Long taskId, String specialtyType) {
        if (!CAPABILITY_SPECIALTY_TYPES.contains(specialtyType)) {
            throw new ServiceException("不支持的能力专项报告类型");
        }
        EvalTask task = taskMapper.selectById(taskId);
        if (task == null || !"CAPABILITY".equals(task.getEvalType())) {
            throw new ServiceException("关联的能力评估任务不存在");
        }
        bizScope.assertReadable(task.getOrgId());
        rejectHistory(task);
        if (!REPORTABLE.contains(task.getStatus())) {
            throw new ServiceException("请先确认能力评估结果再生成专项报告");
        }
        requireLocalOrg(task.getOrgId(), "只能为本机构的评估任务生成专项报告");
        Report existing = reportMapper.selectOne(new LambdaQueryWrapper<Report>()
                .eq(Report::getRelatedType, "EVAL_TASK")
                .eq(Report::getRelatedId, taskId)
                .eq(Report::getReportType, specialtyType)
                .last("LIMIT 1"));
        if (existing != null) {
            if ("DRAFT".equals(existing.getStatus())) {
                resyncDraft(existing.getReportId());
            }
            return existing.getReportId();
        }
        ReportDraftBuilder.Draft draft = draftBuilder.forTask(task, specialtyType);
        Report report = newReport(task.getOrgId(), draft, "EVAL_TASK", taskId, task.getPeriod());
        reportMapper.insert(report);
        insertVersion(report, 1, "系统根据能力评估任务生成专项报告");
        return report.getReportId();
    }

    /**
     * 报告分页。
     *
     * @param request 查询条件
     * @return 分页结果
     */
    public PageResult<Report> page(ReportPageQuery request) {
        int pageNum = request == null || request.getPageNum() == null ? 1 : Math.max(request.getPageNum(), 1);
        int pageSize = request == null || request.getPageSize() == null ? 20
                : Math.min(Math.max(request.getPageSize(), 1), MAX_PAGE_SIZE);
        LambdaQueryWrapper<Report> wrapper = new LambdaQueryWrapper<>();
        List<Long> readable = bizScope.readableOrgIds();
        if (readable != null) {
            wrapper.in(Report::getOrgId, readable);
        }
        if (request != null && StringUtils.hasText(request.getStatus())) {
            wrapper.eq(Report::getStatus, request.getStatus().strip());
        }
        if (request != null && StringUtils.hasText(request.getReportType())) {
            wrapper.eq(Report::getReportType, request.getReportType().strip());
        }
        if (request != null && StringUtils.hasText(request.getKeyword())) {
            String keyword = request.getKeyword().strip();
            // 关键词检索覆盖 标题 / 编号 / 摘要 / 正文 JSON，外部上传报告也能按内容命中
            wrapper.and(item -> item.like(Report::getTitle, keyword)
                    .or().like(Report::getReportNo, keyword)
                    .or().like(Report::getSummary, keyword)
                    .or().like(Report::getContentJson, keyword));
        }
        long total = reportMapper.selectCount(wrapper);
        wrapper.orderByDesc(Report::getUpdateTime).orderByDesc(Report::getReportId);
        wrapper.last("LIMIT " + (pageNum - 1) * pageSize + "," + pageSize);
        List<Report> records = total == 0 ? List.of() : reportMapper.selectList(wrapper);
        decorateOrgBatch(records);
        return new PageResult<>(records, total);
    }

    private void decorateOrgBatch(List<Report> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<Long> orgIds = records.stream().map(Report::getOrgId)
                .filter(Objects::nonNull).distinct().toList();
        java.util.Map<Long, String> orgNames = new java.util.HashMap<>();
        if (!orgIds.isEmpty()) {
            List<com.jtzn.emergency.system.entity.SysOrg> orgs = orgMapper.selectBatchIds(orgIds);
            if (orgs != null) {
                orgs.forEach(org -> orgNames.put(org.getOrgId(), org.getOrgName()));
            }
        }
        for (Report record : records) {
            if (record.getOrgId() != null) {
                record.setOrgName(orgNames.getOrDefault(record.getOrgId(), ""));
            }
        }
    }

    /**
     * 报告详情，包含版本列表与附件。
     *
     * @param reportId 报告ID
     * @return 报告
     */
    public Report get(Long reportId) {
        Report report = reportMapper.selectById(reportId);
        if (report == null) {
            throw new ServiceException("报告不存在");
        }
        bizScope.assertReadable(report.getOrgId());
        report.setVersions(versionMapper.selectList(new LambdaQueryWrapper<ReportVersion>()
                .eq(ReportVersion::getReportId, reportId)
                .orderByDesc(ReportVersion::getVersionNo)));
        report.setAttachments(attachmentService.list("REPORT", reportId));
        decorateOrg(report);
        report.setRelatedLabel(relatedLabel(report));
        return report;
    }

    /**
     * 保存报告编辑内容，同时保存一个版本。
     *
     * @param reportId 报告ID
     * @param request  编辑内容
     */
    @Transactional(rollbackFor = Exception.class)
    public void update(Long reportId, ReportEditRequest request) {
        Report report = requireEditable(reportId);
        if (!"DRAFT".equals(report.getStatus())) {
            throw new ServiceException("只有草稿报告可以编辑");
        }
        if (request == null || !StringUtils.hasText(request.getTitle())) {
            throw new ServiceException("报告标题不能为空");
        }
        ReportContent content = request.getContent() == null ? new ReportContent() : request.getContent();
        if ("GENERATED".equals(report.getSource()) && (content.getTables() == null || content.getTables().isEmpty())) {
            // 系统生成报告的数据表由后端产出，前端未回传时保留原表，避免编辑正文把数据表清空
            ReportContent original = parseContent(report);
            content.setTables(original.getTables() == null ? new ArrayList<>() : original.getTables());
        }
        String contentJson = writeContent(content);
        int nextVersion = (report.getVersionNo() == null ? 1 : report.getVersionNo()) + 1;
        ReportVersion version = new ReportVersion();
        version.setReportId(reportId);
        version.setVersionNo(nextVersion);
        version.setTitle(request.getTitle().strip());
        version.setSummary(request.getSummary());
        version.setContentJson(contentJson);
        version.setChangeNote(StringUtils.hasText(request.getChangeNote())
                ? request.getChangeNote().strip() : "编辑报告");
        version.setEditorId(bizScope.userId());
        version.setEditorName(userName());
        version.setEditedAt(LocalDateTime.now(BUSINESS_ZONE));
        versionMapper.insert(version);
        // 显式 set 保证清空摘要/正文时能真正落库；CAS 校验仍为草稿，防并发覆盖已确认内容
        int updated = reportMapper.update(null, new LambdaUpdateWrapper<Report>()
                .eq(Report::getReportId, reportId)
                .eq(Report::getStatus, "DRAFT")
                .set(Report::getTitle, request.getTitle().strip())
                .set(Report::getSummary, request.getSummary())
                .set(Report::getContentJson, contentJson)
                .set(Report::getVersionNo, nextVersion));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
    }

    /**
     * 审核确认报告。
     *
     * @param reportId 报告ID
     * @param note     确认意见
     */
    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long reportId, String note) {
        confirm(reportId, note, false);
    }

    /**
     * 审核确认报告，支持在具备归档权限时同事务直接归档。
     *
     * @param reportId   报告ID
     * @param note       确认意见
     * @param archiveNow 是否确认后立即归档
     */
    /**
     * 提交报告进入统一审批流（DRAFT -> PENDING；若流程为免审直通则直接 CONFIRMED）。
     *
     * @param reportId 报告ID
     * @param note     提交说明（可选）
     */
    @Transactional(rollbackFor = Exception.class)
    public void submitForApproval(Long reportId, String note) {
        Report report = requireEditable(reportId);
        if (!"DRAFT".equals(report.getStatus())) {
            throw new ServiceException("只有草稿报告可以提交审批");
        }
        int updated = reportMapper.update(null, new LambdaUpdateWrapper<Report>()
                .eq(Report::getReportId, reportId)
                .eq(Report::getStatus, "DRAFT")
                .set(Report::getStatus, "PENDING"));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        String remark = StringUtils.hasText(note) ? note.strip() : "提交报告审核";
        if (approvalEngineService != null) {
            ApprovalInstance inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                    .orgId(report.getOrgId())
                    .bizType("EVAL_REPORT")
                    .bizId(report.getReportId())
                    .bizNo(report.getReportNo())
                    .bizTitle(report.getTitle())
                    .fromStatus("DRAFT")
                    .applicantId(bizScope.userId())
                    .applicantName(bizScope.userName())
                    .routePath("/visualization/reports?tab=report&reportId=" + report.getReportId())
                    .remark(remark)
                    .build());
            if (inst != null && ApprovalEngineService.STATUS_PENDING.equals(inst.getStatus())) {
                notifyReportFlow(report, "已提交审批，请审核确认", "PENDING",
                        noticeService.receiversByPermission(report.getOrgId(), "visual:report:confirm"), true);
            }
        } else {
            writeReportApproval(report, "SUBMIT", "DRAFT", "PENDING", remark);
            notifyReportFlow(report, "已提交审批，请审核确认", "PENDING",
                    noticeService.receiversByPermission(report.getOrgId(), "visual:report:confirm"), true);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long reportId, String note, boolean archiveNow) {
        Report report = requireEditable(reportId);
        String currentStatus = report.getStatus();
        if ("CONFIRMED".equals(currentStatus) && archiveNow) {
            archive(reportId);
            return;
        }
        if (!"DRAFT".equals(currentStatus) && !"PENDING".equals(currentStatus)) {
            throw new ServiceException("只有草稿、待审批或已确认报告可以确认归档");
        }
        String trimmedNote = StringUtils.hasText(note) ? note.strip() : "同意";
        if (archiveNow && "DRAFT".equals(currentStatus)) {
            applyReportConfirmed(report, currentStatus, bizScope.userId(), trimmedNote, true, true);
            return;
        }
        if (approvalEngineService != null) {
            ApprovalInstance inst;
            if ("DRAFT".equals(currentStatus)) {
                int updated = reportMapper.update(null, new LambdaUpdateWrapper<Report>()
                        .eq(Report::getReportId, reportId)
                        .eq(Report::getStatus, "DRAFT")
                        .set(Report::getStatus, "PENDING"));
                if (updated == 0) {
                    throw new ServiceException("单据状态已变更，请刷新后重试");
                }
                inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                        .orgId(report.getOrgId())
                        .bizType("EVAL_REPORT")
                        .bizId(report.getReportId())
                        .bizNo(report.getReportNo())
                        .bizTitle(report.getTitle())
                        .fromStatus("DRAFT")
                        .applicantId(bizScope.userId())
                        .applicantName(bizScope.userName())
                        .routePath("/visualization/reports?tab=report&reportId=" + report.getReportId())
                        .remark("提交并确认报告")
                        .build());
                if (inst != null && ApprovalEngineService.STATUS_PENDING.equals(inst.getStatus())) {
                    inst = approvalEngineService.approveByBiz("EVAL_REPORT", reportId, trimmedNote);
                }
            } else if (approvalEngineService.hasPendingInstance("EVAL_REPORT", reportId)) {
                inst = approvalEngineService.approveByBiz("EVAL_REPORT", reportId, trimmedNote);
            } else {
                applyReportConfirmed(report, currentStatus, bizScope.userId(), trimmedNote, archiveNow, true);
                return;
            }
            if (archiveNow && inst != null && ApprovalEngineService.STATUS_APPROVED.equals(inst.getStatus())) {
                Report latest = reportMapper.selectById(reportId);
                if (latest != null && "CONFIRMED".equals(latest.getStatus())) {
                    archive(reportId);
                }
            }
            return;
        }
        applyReportConfirmed(report, currentStatus, bizScope.userId(), trimmedNote, archiveNow, true);
    }

    /**
     * 统一审批引擎回调：评估报告审批终态回写。
     */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalDecision(Long orgId, Long reportId, String decision, Long operatorId, String remark) {
        Report report = reportMapper.selectById(reportId);
        if (report == null || (orgId != null && !orgId.equals(report.getOrgId()))) {
            return;
        }
        if (!"PENDING".equals(report.getStatus())) {
            return;
        }
        if ("APPROVE".equals(decision)) {
            Long opId = operatorId != null ? operatorId : bizScope.userId();
            String finalNote = StringUtils.hasText(remark) ? remark.strip() : "审批通过";
            applyReportConfirmed(report, "PENDING", opId, finalNote, true, false);
        } else if ("REJECT".equals(decision) || "WITHDRAW".equals(decision)) {
            int updated = reportMapper.update(null, new LambdaUpdateWrapper<Report>()
                    .eq(Report::getReportId, reportId)
                    .eq(Report::getStatus, "PENDING")
                    .set(Report::getStatus, "DRAFT")
                    .set(Report::getConfirmedBy, null)
                    .set(Report::getConfirmedAt, null)
                    .set(Report::getConfirmNote, null));
            if (updated == 1) {
                String label = "REJECT".equals(decision) ? "审批驳回，退回草稿" : "已撤回审批，退回草稿";
                notifyReportFlow(report, label, "DRAFT", reportEditors(report), false);
            }
        }
    }

    private void applyReportConfirmed(Report report, String fromStatus, Long operatorId, String note,
                                      boolean archiveNow, boolean writeLegacyLog) {
        Long reportId = report.getReportId();
        int updated = reportMapper.update(null, new LambdaUpdateWrapper<Report>()
                .eq(Report::getReportId, reportId)
                .eq(Report::getStatus, fromStatus)
                .set(Report::getStatus, "CONFIRMED")
                .set(Report::getConfirmedBy, operatorId)
                .set(Report::getConfirmedAt, LocalDateTime.now(BUSINESS_ZONE))
                .set(Report::getConfirmNote, note));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        if (writeLegacyLog) {
            writeReportApproval(report, "APPROVE", fromStatus, "CONFIRMED", note);
        }
        if (esignPort != null) {
            try {
                esignPort.sign("REPORT:" + report.getReportNo(), operatorId);
            } catch (RuntimeException ex) {
                log.warn("评估报告电子签章留痕失败：reportId={}", reportId, ex);
            }
        }
        if (archiveNow) {
            archive(reportId);
        }
        notifyReportFlow(report, archiveNow ? "已审核确认并归档" : "已审核确认", archiveNow ? "ARCHIVED" : "CONFIRMED",
                reportEditors(report), false);
    }

    /**
     * 撤回待审批、已确认或已归档状态，回到草稿。
     *
     * @param reportId 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long reportId) {
        Report report = requireEditable(reportId);
        String currentStatus = report.getStatus();
        if (!"CONFIRMED".equals(currentStatus) && !"PENDING".equals(currentStatus) && !"ARCHIVED".equals(currentStatus)) {
            throw new ServiceException("只有待审批、已确认或已归档的报告可以撤回");
        }
        if (("CONFIRMED".equals(currentStatus) || "ARCHIVED".equals(currentStatus))
                && !SecurityUtils.hasAuthority("visual:report:confirm")
                && !SecurityUtils.hasAuthority("visual:report:archive")) {
            throw new AccessDeniedException("缺少报告确认或归档权限，无法撤回该报告");
        }
        int updated = reportMapper.update(null, new LambdaUpdateWrapper<Report>()
                .eq(Report::getReportId, reportId)
                .eq(Report::getStatus, currentStatus)
                .set(Report::getStatus, "DRAFT")
                .set(Report::getConfirmedBy, null)
                .set(Report::getConfirmedAt, null)
                .set(Report::getConfirmNote, null)
                .set(Report::getArchivedBy, null)
                .set(Report::getArchivedAt, null));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        if ("ARCHIVED".equals(currentStatus) && "EVAL_TASK".equals(report.getRelatedType()) && report.getRelatedId() != null) {
            taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                    .eq(EvalTask::getTaskId, report.getRelatedId())
                    .eq(EvalTask::getStatus, "ARCHIVED")
                    .set(EvalTask::getStatus, "REPORTED"));
        }
        if ("PENDING".equals(currentStatus) && approvalEngineService != null
                && approvalEngineService.hasPendingInstance("EVAL_REPORT", reportId)) {
            approvalEngineService.cancelByBiz("EVAL_REPORT", reportId, "撤回审批");
        } else {
            writeReportApproval(report, "WITHDRAW", currentStatus, "DRAFT", null);
        }
        String msg = "PENDING".equals(currentStatus) ? "已撤回审批，退回草稿"
                : "ARCHIVED".equals(currentStatus) ? "已撤回归档，退回草稿"
                : "已撤回确认，退回草稿";
        notifyReportFlow(report, msg, "DRAFT", reportEditors(report), false);
    }

    /**
     * 归档报告。
     *
     * @param reportId 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void archive(Long reportId) {
        Report report = requireEditable(reportId);
        if (!"CONFIRMED".equals(report.getStatus())) {
            throw new ServiceException("只有已确认的报告可以归档");
        }
        int updated = reportMapper.update(null, new LambdaUpdateWrapper<Report>()
                .eq(Report::getReportId, reportId)
                .eq(Report::getStatus, "CONFIRMED")
                .set(Report::getStatus, "ARCHIVED")
                .set(Report::getArchivedBy, bizScope.userId())
                .set(Report::getArchivedAt, LocalDateTime.now(BUSINESS_ZONE)));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        // 归档同步评估任务状态，避免任务停留在已出报告
        if ("EVAL_TASK".equals(report.getRelatedType()) && report.getRelatedId() != null) {
            taskMapper.update(null, new LambdaUpdateWrapper<EvalTask>()
                    .eq(EvalTask::getTaskId, report.getRelatedId())
                    .in(EvalTask::getStatus, Set.of("CONFIRMED", "REPORTED"))
                    .set(EvalTask::getStatus, "ARCHIVED"));
        }
        writeReportApproval(report, "ARCHIVE", "CONFIRMED", "ARCHIVED", null);
    }

    /**
     * 评估报告统一审批留痕（bizType = EVAL_REPORT）：确认记 APPROVE、撤回记 WITHDRAW、归档记 ARCHIVE。
     *
     * @param report 报告
     * @param action 动作
     * @param from   动作前状态
     * @param to     动作后状态
     * @param remark 意见
     */
    private void writeReportApproval(Report report, String action, String from, String to, String remark) {
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(report.getOrgId())
                .bizType("EVAL_REPORT")
                .bizId(report.getReportId())
                .bizNo(report.getReportNo())
                .bizTitle(report.getTitle())
                .fromStatus(from)
                .toStatus(to)
                .operatorId(bizScope.userId())
                .operatorName(bizScope.userName())
                .remark(remark)
                .build();
        switch (action) {
            case "APPROVE" -> approvalPort.approve(cmd);
            case "WITHDRAW" -> approvalPort.withdraw(cmd);
            default -> approvalPort.cancel(cmd);
        }
    }

    /**
     * 报告编辑相关人：作者账号 + 拥有报告编辑权限的人员，合并去重。
     *
     * @param report 报告
     * @return 用户ID列表
     */
    private java.util.List<Long> reportEditors(Report report) {
        java.util.Set<Long> ids = new java.util.LinkedHashSet<>();
        if (report.getAuthorId() != null) {
            ids.add(report.getAuthorId());
        }
        java.util.List<Long> byPermission = noticeService.receiversByPermission(report.getOrgId(), "visual:report:edit");
        if (byPermission != null) {
            ids.addAll(byPermission);
        }
        ids.remove(null);
        return new java.util.ArrayList<>(ids);
    }

    /**
     * 评估报告确认流转站内信，失败不影响主流程。
     *
     * @param report      报告
     * @param action      动作描述
     * @param status      当前状态
     * @param receivers   接收人
     * @param excludeSelf 是否排除当前操作人
     */
    private void notifyReportFlow(Report report, String action, String status, java.util.List<Long> receivers,
                                  boolean excludeSelf) {
        if (receivers == null || receivers.isEmpty()) {
            return;
        }
        java.util.Set<Long> targets = new java.util.LinkedHashSet<>(receivers);
        if (excludeSelf) {
            targets.remove(bizScope.userId());
        }
        targets.remove(null);
        if (targets.isEmpty()) {
            return;
        }
        try {
            java.util.Map<String, String> vars = new java.util.LinkedHashMap<>();
            vars.put("orgName", bizScope.orgName(report.getOrgId()));
            vars.put("reportTitle", report.getTitle());
            vars.put("reportNo", report.getReportNo());
            vars.put("action", action);
            String title = templateService.title(report.getOrgId(), "REPORT_CONFIRM_FLOW", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("REPORT_CONFIRM_FLOW")
                    .orgId(report.getOrgId())
                    .bizType("EVAL_REPORT")
                    .bizId(report.getReportId())
                    .bizPath("/visualization/reports?tab=report&reportId=" + report.getReportId())
                    .title(title)
                    .content(templateService.content(report.getOrgId(), "REPORT_CONFIRM_FLOW", vars))
                    .dedupKey("REPORT_CONFIRM:" + report.getReportId() + ":" + status)
                    .receiverIds(new java.util.ArrayList<>(targets))
                    .build());
        } catch (RuntimeException ex) {
            log.warn("评估报告通知失败：reportId={}", report.getReportId(), ex);
        }
    }

    /**
     * 上传外部报告，状态为草稿。
     *
     * @param title 标题
     * @param file  报告文件
     * @return 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long uploadExternal(String title, String reportType, MultipartFile file) {
        bizScope.assertLocalWrite();
        if (!StringUtils.hasText(title)) {
            throw new ServiceException("报告标题不能为空");
        }
        if (file == null || file.isEmpty()) {
            throw new ServiceException("请选择报告文件");
        }
        long orgId = bizScope.currentOrgId();
        if (orgMapper.selectById(orgId) == null) {
            throw new ServiceException("当前机构不存在");
        }
        Report report = new Report();
        report.setReportNo(nextReportNo());
        report.setOrgId(orgId);
        // 分类归档：线下盖章 PDF 可精准归入体系/能力/资源/预案/效果/损失目录，默认外部报告
        report.setReportType(StringUtils.hasText(reportType) && REPORT_TYPES.contains(reportType.strip())
                ? reportType.strip() : "EXTERNAL");
        report.setTitle(title.strip());
        report.setStatus("DRAFT");
        report.setSource("UPLOADED");
        report.setAuthorId(bizScope.userId());
        report.setAuthorName(userName());
        report.setVersionNo(1);
        reportMapper.insert(report);
        insertVersion(report, 1, "上传外部报告");
        Long attachmentId = attachmentService.upload("REPORT", report.getReportId(), "报告文件", file);
        report.setFileAttachmentId(attachmentId);
        reportMapper.updateById(report);
        return report.getReportId();
    }

    /**
     * 替换外部上传草稿报告的原件文件，并递增版本留痕。
     *
     * @param reportId 报告ID
     * @param file     新文件
     */
    @Transactional(rollbackFor = Exception.class)
    public void replaceExternalFile(Long reportId, MultipartFile file) {
        Report report = requireEditable(reportId);
        if (!"UPLOADED".equals(report.getSource())) {
            throw new ServiceException("仅外部上传的报告支持替换原件");
        }
        if (!"DRAFT".equals(report.getStatus())) {
            throw new ServiceException("只有草稿状态的外部报告可以替换原件");
        }
        if (file == null || file.isEmpty()) {
            throw new ServiceException("请选择要上传的新报告文件");
        }
        Long attachmentId = attachmentService.upload("REPORT", reportId, "报告文件", file);
        int nextVersion = (report.getVersionNo() == null ? 1 : report.getVersionNo()) + 1;
        reportMapper.update(null, new LambdaUpdateWrapper<Report>()
                .eq(Report::getReportId, reportId)
                .eq(Report::getStatus, "DRAFT")
                .set(Report::getFileAttachmentId, attachmentId)
                .set(Report::getVersionNo, nextVersion));
        report.setFileAttachmentId(attachmentId);
        report.setVersionNo(nextVersion);
        insertVersion(report, nextVersion, "替换外部报告原件：" + (file.getOriginalFilename() == null ? "" : file.getOriginalFilename()));
    }

    /**
     * 打印视图数据：报告详情加机构名称与打印时间。
     *
     * @param reportId 报告ID
     * @return 报告
     */
    public Report printData(Long reportId) {
        Report report = get(reportId);
        report.setPrintedAt(LocalDateTime.now(BUSINESS_ZONE).format(MINUTE));
        return report;
    }

    /**
     * 报告正文解析，供 Word 导出使用。
     *
     * @param report 报告
     * @return 正文
     */
    public ReportContent parseContent(Report report) {
        if (report == null || !StringUtils.hasText(report.getContentJson())) {
            return new ReportContent();
        }
        try {
            return objectMapper.readValue(report.getContentJson(), ReportContent.class);
        } catch (Exception ex) {
            log.error("解析报告正文失败：reportId={}", report.getReportId(), ex);
            return new ReportContent();
        }
    }

    /**
     * 关联对象名称，供 Word 导出使用。
     *
     * @param report 报告
     * @return 关联对象说明
     */
    public String relatedLabel(Report report) {
        if (report.getRelatedId() == null) {
            return "无";
        }
        if ("EVAL_TASK".equals(report.getRelatedType())) {
            EvalTask task = taskMapper.selectById(report.getRelatedId());
            return task == null ? "评估任务" : joinLabel(task.getTaskNo(), task.getTitle());
        }
        if ("EVAL_REPLAY".equals(report.getRelatedType())) {
            EvalReplay replay = replayMapper.selectById(report.getRelatedId());
            EvalTask task = replay == null ? null : latestTaskOfEvent(replay.getEventId());
            return joinLabel("事件过程再现", task == null ? null : task.getObjectName());
        }
        return String.valueOf(report.getRelatedId());
    }

    /**
     * 事件最近一条评估任务，用于再现报告展示事件标题。
     *
     * @param eventId 事件ID
     * @return 评估任务，无则 null
     */
    private EvalTask latestTaskOfEvent(Long eventId) {
        if (eventId == null) {
            return null;
        }
        return taskMapper.selectOne(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getEventId, eventId)
                // 已取消与历史导入合成任务不能作为事件当前评估任务，否则重同步与标签会取错
                .ne(EvalTask::getStatus, "CANCELLED")
                .and(wrapper -> wrapper.isNull(EvalTask::getIsHistory)
                        .or().eq(EvalTask::getIsHistory, 0))
                .orderByDesc(EvalTask::getTaskId)
                .last("LIMIT 1"));
    }

    private String joinLabel(String prefix, String title) {
        return StringUtils.hasText(title) ? prefix + " · " + title : prefix;
    }

    /**
     * 历史导入记录只用于存量统计，不支持生成正式评估报告。
     *
     * @param task 评估任务
     */
    private void rejectHistory(EvalTask task) {
        if (task != null && Integer.valueOf(1).equals(task.getIsHistory())) {
            throw new ServiceException("历史导入记录不支持生成评估报告");
        }
    }

    private Report requireEditable(Long reportId) {        Report report = reportMapper.selectById(reportId);
        if (report == null) {
            throw new ServiceException("报告不存在");
        }
        bizScope.assertReadable(report.getOrgId());
        requireLocalOrg(report.getOrgId(), "只能操作本机构的报告");
        return report;
    }

    private void requireLocalOrg(Long orgId, String message) {
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), orgId)) {
            throw new ServiceException(message);
        }
    }

    private void applyOverrides(Long reportId, String title, String summary) {
        Report report = reportMapper.selectById(reportId);
        if (report == null) {
            return;
        }
        if (StringUtils.hasText(title)) {
            report.setTitle(title.strip());
        }
        if (StringUtils.hasText(summary)) {
            report.setSummary(summary.strip());
        }
        reportMapper.updateById(report);
        ReportVersion first = versionMapper.selectOne(new LambdaQueryWrapper<ReportVersion>()
                .eq(ReportVersion::getReportId, reportId)
                .eq(ReportVersion::getVersionNo, 1)
                .last("LIMIT 1"));
        if (first != null) {
            first.setTitle(report.getTitle());
            first.setSummary(report.getSummary());
            versionMapper.updateById(first);
        }
    }

    private String writeContent(ReportContent content) {
        try {
            return objectMapper.writeValueAsString(content == null ? new ReportContent() : content);
        } catch (Exception ex) {
            throw new ServiceException("报告正文格式不正确");
        }
    }

    private void decorateOrg(Report report) {
        SysOrg org = orgMapper.selectById(report.getOrgId());
        report.setOrgName(org == null ? "" : org.getOrgName());
    }

    private Report newReport(Long orgId, ReportDraftBuilder.Draft draft, String relatedType, Long relatedId,
                             String period) {
        Report report = new Report();
        report.setReportNo(nextReportNo());
        report.setOrgId(orgId);
        report.setReportType(draft.reportType());
        report.setTitle(draft.title());
        report.setPeriod(draft.period());
        report.setRelatedType(relatedType);
        report.setRelatedId(relatedId);
        report.setStatus("DRAFT");
        report.setSummary(draft.summary());
        report.setContentJson(draft.contentJson());
        report.setDataStatusJson(draft.dataStatusJson());
        report.setSource("GENERATED");
        report.setAuthorId(bizScope.userId());
        report.setAuthorName(userName());
        report.setVersionNo(1);
        return report;
    }

    private void insertVersion(Report report, int versionNo, String note) {
        ReportVersion version = new ReportVersion();
        version.setReportId(report.getReportId());
        version.setVersionNo(versionNo);
        version.setTitle(report.getTitle());
        version.setSummary(report.getSummary());
        version.setContentJson(report.getContentJson());
        version.setChangeNote(note);
        version.setEditorId(bizScope.userId());
        version.setEditorName(userName());
        version.setEditedAt(LocalDateTime.now(BUSINESS_ZONE));
        versionMapper.insert(version);
    }

    private String nextReportNo() {
        // 统一号段发号：report_no 全局唯一，按全局号段原子递增
        return bizNoGenerator.nextDailyNo("BG", 0L, 3);
    }

    private String userName() {
        Long userId = bizScope.userId();
        SysUser user = userId == null ? null : userMapper.selectById(userId);
        return user == null ? "系统" : user.getNickName();
    }
}
