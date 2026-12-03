package com.jtzn.emergency.visualization.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.evaluation.entity.EvalReplay;
import com.jtzn.emergency.evaluation.entity.EvalReplayNode;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalReplayMapper;
import com.jtzn.emergency.evaluation.mapper.EvalReplayNodeMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.visualization.entity.Report;
import com.jtzn.emergency.visualization.entity.ReportVersion;
import com.jtzn.emergency.visualization.mapper.ReportMapper;
import com.jtzn.emergency.visualization.mapper.ReportVersionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 报告：从评估任务与过程再现生成草稿，按 ID 查询。
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final Set<String> REPORTABLE = Set.of("CONFIRMED", "REPORTED", "ARCHIVED");

    private final ReportMapper reportMapper;
    private final ReportVersionMapper versionMapper;
    private final EvalTaskMapper taskMapper;
    private final EvalReplayMapper replayMapper;
    private final EvalReplayNodeMapper nodeMapper;
    private final ReportDraftBuilder draftBuilder;
    private final SysUserMapper userMapper;
    private final BizScope bizScope;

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
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), task.getOrgId())) {
            throw new ServiceException("只能为本机构的评估任务生成报告");
        }
        ReportDraftBuilder.Draft draft = draftBuilder.forTask(task);
        Report report = newReport(task.getOrgId(), draft, "EVAL_TASK", taskId, task.getPeriod());
        reportMapper.insert(report);
        insertVersion(report, "系统根据评估任务生成");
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
        bizScope.assertLocalWrite();
        if (!Objects.equals(bizScope.currentOrgId(), task.getOrgId())) {
            throw new ServiceException("只能为本机构的事件生成再现报告");
        }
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
        insertVersion(report, "系统根据过程再现生成");
        replay.setReportId(report.getReportId());
        replayMapper.updateById(replay);
        return report.getReportId();
    }

    /**
     * 报告详情，包含版本列表。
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
        return report;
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

    private void insertVersion(Report report, String note) {
        ReportVersion version = new ReportVersion();
        version.setReportId(report.getReportId());
        version.setVersionNo(1);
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
