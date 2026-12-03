package com.jtzn.emergency.visualization.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.common.attachment.pojo.AttachmentVO;
import com.jtzn.emergency.common.attachment.service.AttachmentService;
import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.evaluation.entity.EvalReplay;
import com.jtzn.emergency.evaluation.entity.EvalReplayNode;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalReplayMapper;
import com.jtzn.emergency.evaluation.mapper.EvalReplayNodeMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.exception.ServiceException;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 报告：草稿生成、编辑与版本、确认、撤回、归档、外部报告上传与查询。
 */
@Service
@RequiredArgsConstructor
public class ReportService {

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
        if (!REPORTABLE.contains(task.getStatus())) {
            throw new ServiceException("请先确认评估结果再生成报告");
        }
        if (task.getReportId() != null) {
            return task.getReportId();
        }
        if ("CANCELLED".equals(task.getStatus())) {
            throw new ServiceException("已取消的任务不能生成报告");
        }
        requireLocalOrg(task.getOrgId(), "只能为本机构的评估任务生成报告");
        ReportDraftBuilder.Draft draft = draftBuilder.forTask(task);
        Report report = newReport(task.getOrgId(), draft, "EVAL_TASK", taskId, task.getPeriod());
        reportMapper.insert(report);
        insertVersion(report, 1, "系统根据评估任务生成");
        task.setReportId(report.getReportId());
        task.setStatus("REPORTED");
        taskMapper.updateById(task);
        return report.getReportId();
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
        bizScope.assertReadable(task.getOrgId());
        requireLocalOrg(task.getOrgId(), "只能为本机构的事件生成再现报告");
        EvalReplay replay = replayMapper.selectOne(new LambdaQueryWrapper<EvalReplay>()
                .eq(EvalReplay::getEventId, task.getEventId()).last("LIMIT 1"));
        if (replay == null || !"CONFIRMED".equals(replay.getStatus())) {
            throw new ServiceException("请先完成事件过程再现");
        }
        if (replay.getReportId() != null) {
            return replay.getReportId();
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
        String expected = draftBuilder.reportTypeOf(task.getEvalType());
        String type = StringUtils.hasText(request.getReportType()) ? request.getReportType().strip() : expected;
        boolean existed;
        Long reportId;
        if ("EVAL_REPLAY".equals(type)) {
            EvalReplay replay = replayMapper.selectOne(new LambdaQueryWrapper<EvalReplay>()
                    .eq(EvalReplay::getEventId, task.getEventId()).last("LIMIT 1"));
            existed = replay != null && replay.getReportId() != null;
            reportId = createForReplay(task.getTaskId());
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
            wrapper.and(item -> item.like(Report::getTitle, keyword).or().like(Report::getReportNo, keyword));
        }
        long total = reportMapper.selectCount(wrapper);
        wrapper.orderByDesc(Report::getUpdateTime).orderByDesc(Report::getReportId);
        wrapper.last("LIMIT " + (pageNum - 1) * pageSize + "," + pageSize);
        List<Report> records = total == 0 ? List.of() : reportMapper.selectList(wrapper);
        records.forEach(this::decorateOrg);
        return new PageResult<>(records, total);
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
        String contentJson = writeContent(request.getContent());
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
        version.setEditedAt(LocalDateTime.now());
        versionMapper.insert(version);
        report.setTitle(request.getTitle().strip());
        report.setSummary(request.getSummary());
        report.setContentJson(contentJson);
        report.setVersionNo(nextVersion);
        reportMapper.updateById(report);
    }

    /**
     * 审核确认报告。
     *
     * @param reportId 报告ID
     * @param note     确认意见
     */
    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long reportId, String note) {
        Report report = requireEditable(reportId);
        if (!"DRAFT".equals(report.getStatus())) {
            throw new ServiceException("只有草稿报告可以审核确认");
        }
        if (!StringUtils.hasText(note)) {
            throw new ServiceException("请填写确认意见");
        }
        report.setStatus("CONFIRMED");
        report.setConfirmedBy(bizScope.userId());
        report.setConfirmedAt(LocalDateTime.now());
        report.setConfirmNote(note.strip());
        reportMapper.updateById(report);
    }

    /**
     * 撤回确认，回到草稿。
     *
     * @param reportId 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long reportId) {
        Report report = requireEditable(reportId);
        if (!"CONFIRMED".equals(report.getStatus())) {
            throw new ServiceException("只有已确认的报告可以撤回");
        }
        report.setStatus("DRAFT");
        report.setConfirmedBy(null);
        report.setConfirmedAt(null);
        report.setConfirmNote(null);
        reportMapper.updateById(report);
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
        report.setStatus("ARCHIVED");
        report.setArchivedBy(bizScope.userId());
        report.setArchivedAt(LocalDateTime.now());
        reportMapper.updateById(report);
    }

    /**
     * 上传外部报告，状态为草稿。
     *
     * @param title 标题
     * @param file  报告文件
     * @return 报告ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long uploadExternal(String title, MultipartFile file) {
        bizScope.assertLocalWrite();
        if (!StringUtils.hasText(title)) {
            throw new ServiceException("报告标题不能为空");
        }
        if (file == null || file.isEmpty()) {
            throw new ServiceException("请选择报告文件");
        }
        Report report = new Report();
        report.setReportNo(nextReportNo());
        report.setOrgId(bizScope.currentOrgId());
        report.setReportType("EXTERNAL");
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
     * 打印视图数据：报告详情加机构名称与打印时间。
     *
     * @param reportId 报告ID
     * @return 报告
     */
    public Report printData(Long reportId) {
        Report report = get(reportId);
        report.setPrintedAt(LocalDateTime.now().format(MINUTE));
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
            return task == null ? "评估任务" : task.getTitle();
        }
        if ("EVAL_REPLAY".equals(report.getRelatedType())) {
            return "事件流程再现";
        }
        return String.valueOf(report.getRelatedId());
    }

    private Report requireEditable(Long reportId) {
        Report report = reportMapper.selectById(reportId);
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
        version.setEditedAt(LocalDateTime.now());
        versionMapper.insert(version);
    }

    private String nextReportNo() {
        String date = LocalDate.now().format(DATE);
        String prefix = "BG-" + date + "-";
        long count = reportMapper.selectCount(new LambdaQueryWrapper<Report>()
                .likeRight(Report::getReportNo, prefix));
        return prefix + String.format("%03d", count + 1);
    }

    private String userName() {
        Long userId = bizScope.userId();
        SysUser user = userId == null ? null : userMapper.selectById(userId);
        return user == null ? "系统" : user.getNickName();
    }
}
