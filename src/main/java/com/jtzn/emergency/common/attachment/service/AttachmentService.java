package com.jtzn.emergency.common.attachment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.attachment.AttachmentBizType;
import com.jtzn.emergency.common.attachment.entity.Attachment;
import com.jtzn.emergency.common.attachment.mapper.AttachmentMapper;
import com.jtzn.emergency.common.attachment.pojo.AttachmentVO;
import com.jtzn.emergency.common.file.FileStorageService;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.resource.entity.KnowledgeDoc;
import com.jtzn.emergency.resource.mapper.KnowledgeDocMapper;
import com.jtzn.emergency.security.SecurityUtils;
import com.jtzn.emergency.evaluation.entity.EvalReplay;
import com.jtzn.emergency.evaluation.entity.EvalReplayNode;
import com.jtzn.emergency.evaluation.entity.EvalScore;
import com.jtzn.emergency.evaluation.entity.EvalTask;
import com.jtzn.emergency.evaluation.mapper.EvalReplayMapper;
import com.jtzn.emergency.evaluation.mapper.EvalReplayNodeMapper;
import com.jtzn.emergency.evaluation.mapper.EvalScoreMapper;
import com.jtzn.emergency.evaluation.mapper.EvalTaskMapper;
import com.jtzn.emergency.event.entity.EventOutcome;
import com.jtzn.emergency.event.mapper.EventOutcomeMapper;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.visualization.entity.Report;
import com.jtzn.emergency.visualization.mapper.ReportMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * 统一附件服务：评估、事件、报告、知识文献等新模块共用。
 */
@Slf4j
@Service("commonAttachmentService")
@RequiredArgsConstructor
public class AttachmentService {

    private final AttachmentMapper attachmentMapper;
    private final FileStorageService fileStorageService;
    private final BizScope bizScope;
    private final SysUserMapper userMapper;
    /** 知识文献附件需要回查文献归属与发布共享状态；单向依赖，无循环引用。 */
    private final KnowledgeDocMapper knowledgeDocMapper;
    /** 处置结果附件需要回查结果归属；单向依赖，无循环引用。 */
    private final EventOutcomeMapper eventOutcomeMapper;
    /** 评估证据附件需要回查评分与任务状态；单向依赖，无循环引用。 */
    private final EvalScoreMapper evalScoreMapper;
    private final EvalTaskMapper evalTaskMapper;
    /** 过程再现附件需要回查节点与再现状态；单向依赖，无循环引用。 */
    private final EvalReplayNodeMapper evalReplayNodeMapper;
    private final EvalReplayMapper evalReplayMapper;
    /** 报告附件需要回查报告归属与草稿状态；单向依赖，无循环引用。 */
    private final ReportMapper reportMapper;

    private static final String KNOWLEDGE = "KNOWLEDGE";
    private static final String REPORT = "REPORT";
    private static final String EVENT_OUTCOME = "EVENT_OUTCOME";
    private static final String EVAL_EVIDENCE = "EVAL_EVIDENCE";
    private static final String EVAL_REPLAY = "EVAL_REPLAY";
    /** 评估模块读权限集合，与控制器侧放行口径保持一致 */
    private static final List<String> EVAL_READ_PERMISSIONS = List.of(
            "eval:task:view", "emg:evaluation:overview:list", "emg:evaluation:system:list",
            "emg:evaluation:capability:list", "emg:evaluation:plan:list",
            "emg:evaluation:effect:list", "emg:evaluation:loss:list");
    /** 报告读权限：报告中心或任一评估页面均可查看报告附件 */
    private static final List<String> REPORT_READ_PERMISSIONS = List.of(
            "visual:report:list", "emg:visual:report:list", "eval:task:view",
            "eval:report:generate", "emg:evaluation:overview:list", "emg:evaluation:system:list",
            "emg:evaluation:capability:list", "emg:evaluation:plan:list",
            "emg:evaluation:effect:list", "emg:evaluation:loss:list");
    /** 报告写/删权限：报告编辑、原件上传或评估报告生成 */
    private static final List<String> REPORT_WRITE_PERMISSIONS = List.of(
            "visual:report:edit", "visual:report:upload", "eval:report:generate");

    /**
     * 查询某业务对象的附件。
     *
     * @param bizType 业务类型
     * @param bizId   业务对象ID
     * @return 附件列表
     */
    public List<AttachmentVO> list(String bizType, Long bizId) {
        AttachmentBizType type = AttachmentBizType.of(bizType);
        if (bizId == null) {
            throw new ServiceException("业务对象ID不能为空");
        }
        if (KNOWLEDGE.equals(type.name())) {
            assertKnowledgeReadable(bizId);
        }
        if (EVENT_OUTCOME.equals(type.name())) {
            assertEventOutcomeReadable(bizId);
        }
        if (EVAL_EVIDENCE.equals(type.name())) {
            assertEvalEvidenceReadable(bizId);
        }
        if (EVAL_REPLAY.equals(type.name())) {
            assertEvalReplayReadable(bizId);
        }
        if (REPORT.equals(type.name())) {
            assertReportReadable(bizId);
        }
        List<Attachment> rows = attachmentMapper.selectList(new LambdaQueryWrapper<Attachment>()
                .eq(Attachment::getBizType, type.name())
                .eq(Attachment::getBizId, bizId)
                .orderByAsc(Attachment::getAttachmentId));
        if (KNOWLEDGE.equals(type.name())) {
            // F-14：跨机构「已发布 + 对外共享」文献已由 assertKnowledgeReadable 放行，
            // 其附件归属必然是文献所属机构，不能再按 readableOrgIds 二次过滤，
            // 否则下级/兄弟机构打开共享文献详情时附件列表恒为空。
            return rows.stream().map(this::toVO).toList();
        }
        List<Long> readable = bizScope.readableOrgIds();
        return rows.stream()
                .filter(row -> readable == null || readable.contains(row.getOrgId()))
                .map(this::toVO)
                .toList();
    }

    /**
     * 上传附件，含下级视图下拒绝。
     *
     * @param bizType  业务类型
     * @param bizId    业务对象ID
     * @param category 附件分类，可空
     * @param file     文件
     * @return 附件ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long upload(String bizType, Long bizId, String category, MultipartFile file) {
        AttachmentBizType type = AttachmentBizType.of(bizType);
        if (bizId == null) {
            throw new ServiceException("业务对象ID不能为空");
        }
        bizScope.assertLocalWrite();
        if (KNOWLEDGE.equals(type.name())) {
            assertKnowledgeWritable(bizId);
        }
        if (EVENT_OUTCOME.equals(type.name())) {
            assertEventOutcomeWritable(bizId);
        }
        if (EVAL_EVIDENCE.equals(type.name())) {
            assertEvalEvidenceWritable(bizId);
        }
        if (EVAL_REPLAY.equals(type.name())) {
            assertEvalReplayWritable(bizId);
        }
        if (REPORT.equals(type.name())) {
            assertReportWritable(bizId);
        }
        Long orgId = bizScope.currentOrgId();
        FileStorageService.StoredFile stored = fileStorageService.store(file, type.name());
        Attachment attachment = new Attachment();
        attachment.setOrgId(orgId);
        attachment.setBizType(type.name());
        attachment.setBizId(bizId);
        attachment.setFileName(stored.originalName());
        attachment.setStoredName(stored.storedName());
        attachment.setFilePath(stored.relativePath());
        attachment.setFileSize(stored.size());
        attachment.setContentType(stored.contentType());
        attachment.setCategory(StringUtils.hasText(category) ? category.trim() : null);
        attachment.setUploadUserId(bizScope.userId());
        attachment.setUploadUserName(userName(bizScope.userId()));
        try {
            attachmentMapper.insert(attachment);
        } catch (RuntimeException ex) {
            fileStorageService.delete(stored.relativePath());
            throw ex;
        }
        log.info("附件上传：bizType={}，bizId={}，id={}", type.name(), bizId, attachment.getAttachmentId());
        return attachment.getAttachmentId();
    }

    /**
     * 下载附件。
     *
     * @param attachmentId 附件ID
     * @return 文件响应
     */
    public ResponseEntity<Resource> download(Long attachmentId) {
        Attachment attachment = requireAttachment(attachmentId);
        if (KNOWLEDGE.equals(attachment.getBizType())) {
            assertKnowledgeReadable(attachment.getBizId());
        } else if (EVENT_OUTCOME.equals(attachment.getBizType())) {
            assertEventOutcomeReadable(attachment.getBizId());
        } else if (EVAL_EVIDENCE.equals(attachment.getBizType())) {
            assertEvalEvidenceReadable(attachment.getBizId());
        } else if (EVAL_REPLAY.equals(attachment.getBizType())) {
            assertEvalReplayReadable(attachment.getBizId());
        } else if (REPORT.equals(attachment.getBizType())) {
            assertReportReadable(attachment.getBizId());
        } else if (!bizScope.readableOrgIds().contains(attachment.getOrgId())) {
            throw new AccessDeniedException("附件不存在或不在当前范围");
        }
        Path file = fileStorageService.load(attachment.getFilePath());
        try {
            InputStream inputStream = java.nio.file.Files.newInputStream(file);
            String encodedName = URLEncoder.encode(attachment.getFileName(), StandardCharsets.UTF_8)
                    .replace("+", "%20");
            MediaType mediaType = StringUtils.hasText(attachment.getContentType())
                    ? MediaType.parseMediaType(attachment.getContentType())
                    : MediaType.APPLICATION_OCTET_STREAM;
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedName)
                    .contentType(mediaType)
                    .body(new InputStreamResource(inputStream));
        } catch (IOException ex) {
            log.error("附件读取失败：id={}", attachmentId, ex);
            throw new ServiceException("附件读取失败");
        }
    }

    /**
     * 删除附件：仅上传人本人或平台管理员可删。
     *
     * @param attachmentId 附件ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long attachmentId) {
        Attachment attachment = requireAttachment(attachmentId);
        if (!bizScope.readableOrgIds().contains(attachment.getOrgId())) {
            throw new AccessDeniedException("附件不存在或不在当前范围");
        }
        bizScope.assertLocalWrite();
        boolean knowledge = KNOWLEDGE.equals(attachment.getBizType());
        if (knowledge) {
            // 文献附件严格限定本机构，并需文献仍可维护（待审文献禁止增删附件）
            assertKnowledgeWritable(attachment.getBizId());
            if (!Objects.equals(bizScope.currentOrgId(), attachment.getOrgId())) {
                throw new AccessDeniedException("只能维护本机构文献的附件");
            }
            boolean manageable = SecurityUtils.hasAuthority("resource:knowledge:edit")
                    || SecurityUtils.hasAuthority("resource:knowledge:delete");
            if (!manageable && !Objects.equals(bizScope.userId(), attachment.getUploadUserId())) {
                throw new AccessDeniedException("只能删除本人上传的附件");
            }
        } else if (EVENT_OUTCOME.equals(attachment.getBizType())) {
            // 处置结果附件：按事件权限 + 本机构归属判定，不再依赖平台管理员身份
            assertEventOutcomeWritable(attachment.getBizId());
            if (!Objects.equals(bizScope.currentOrgId(), attachment.getOrgId())) {
                throw new AccessDeniedException("只能删除本机构处置结果的附件");
            }
        } else if (EVAL_EVIDENCE.equals(attachment.getBizType())) {
            // 评估证据：按评估写权限 + 任务草稿态判定，彻底告别 SYS_ADMIN 硬编码
            assertEvalEvidenceWritable(attachment.getBizId());
            if (!Objects.equals(bizScope.currentOrgId(), attachment.getOrgId())) {
                throw new AccessDeniedException("只能删除本机构评估证据附件");
            }
        } else if (EVAL_REPLAY.equals(attachment.getBizType())) {
            assertEvalReplayWritable(attachment.getBizId());
            if (!Objects.equals(bizScope.currentOrgId(), attachment.getOrgId())) {
                throw new AccessDeniedException("只能删除本机构过程再现附件");
            }
        } else if (REPORT.equals(attachment.getBizType())) {
            // 报告附件按报告读写权限 + 本机构 + 草稿态判定，彻底移除平台管理员兜底
            assertReportWritable(attachment.getBizId());
            if (!Objects.equals(bizScope.currentOrgId(), attachment.getOrgId())) {
                throw new AccessDeniedException("只能删除本机构报告的附件");
            }
        } else if (!Objects.equals(bizScope.userId(), attachment.getUploadUserId())) {
            // 其它业务类型：仅限本人上传，业务管理员不再有跨用户兜底删除权
            throw new AccessDeniedException("只能删除本人上传的附件");
        }
        attachmentMapper.deleteById(attachmentId);
        fileStorageService.delete(attachment.getFilePath());
        log.info("附件删除：id={}，bizType={}，bizId={}", attachmentId, attachment.getBizType(), attachment.getBizId());
    }

    /**
     * 知识文献附件可读：需文献查看权限，且文献在本级/下级范围内，或为「已发布且对外共享」。
     *
     * @param docId 文献ID
     */
    /**
     * 处置结果附件读权限：具备事件查看类权限，且结果在当前会话可读机构内。
     *
     * @param outcomeId 处置结果ID
     */
    private void assertEventOutcomeReadable(Long outcomeId) {
        boolean allowed = SecurityUtils.hasAuthority("plan:event:list")
                || SecurityUtils.hasAuthority("plan:trace:view")
                || SecurityUtils.hasAuthority("event:outcome:edit");
        if (!allowed) {
            throw new AccessDeniedException("没有查看处置结果附件的权限");
        }
        EventOutcome outcome = eventOutcomeMapper.selectById(outcomeId);
        if (outcome == null) {
            throw new ServiceException("处置结果不存在");
        }
        if (!bizScope.readableOrgIds().contains(outcome.getOrgId())) {
            throw new AccessDeniedException("处置结果不存在或不在当前范围");
        }
    }

    /**
     * 处置结果附件写权限：具备处置结果编辑权限，且结果归属当前会话机构。
     *
     * @param outcomeId 处置结果ID
     */
    private void assertEventOutcomeWritable(Long outcomeId) {
        if (!SecurityUtils.hasAuthority("event:outcome:edit")) {
            throw new AccessDeniedException("没有维护处置结果附件的权限");
        }
        EventOutcome outcome = eventOutcomeMapper.selectById(outcomeId);
        if (outcome == null) {
            throw new ServiceException("处置结果不存在");
        }
        if (!Objects.equals(bizScope.currentOrgId(), outcome.getOrgId())) {
            throw new AccessDeniedException("只能维护本机构处置结果的附件");
        }
    }

    /**
     * 评估证据附件可读：具备任一评估读权限，且评分所属任务在当前可读机构内。
     *
     * @param scoreId 评分ID
     */
    private void assertEvalEvidenceReadable(Long scoreId) {
        if (!hasEvalReadPermission()) {
            throw new AccessDeniedException("没有查看评估证据材料的权限");
        }
        EvalTask task = evalTaskOfScore(scoreId);
        if (!bizScope.readableOrgIds().contains(task.getOrgId())) {
            throw new AccessDeniedException("评估评分记录不存在或不在当前范围");
        }
    }

    /**
     * 评估证据附件可写：具备评分权（灾害损失任务可用成本/损失编辑权），任务属本机构且仍为草稿。
     *
     * @param scoreId 评分ID
     */
    private void assertEvalEvidenceWritable(Long scoreId) {
        EvalTask task = evalTaskOfScore(scoreId);
        boolean allowed = SecurityUtils.hasAuthority("eval:task:score")
                || ("LOSS".equals(task.getEvalType())
                && (SecurityUtils.hasAuthority("eval:cost:edit") || SecurityUtils.hasAuthority("eval:loss:edit")));
        if (!allowed) {
            throw new AccessDeniedException("没有维护评估证据材料的权限");
        }
        if (!Objects.equals(bizScope.currentOrgId(), task.getOrgId())) {
            throw new AccessDeniedException("只能维护本机构评估任务的证据材料");
        }
        if (!"DRAFT".equals(task.getStatus())) {
            throw new ServiceException("评估任务已确认或已出报告，不能增删证据材料，请先撤回确认");
        }
    }

    /**
     * 过程再现附件可读：具备任一评估读权限，且节点所属再现记录在当前可读机构内。
     *
     * @param nodeId 节点ID
     */
    private void assertEvalReplayReadable(Long nodeId) {
        if (!hasEvalReadPermission()) {
            throw new AccessDeniedException("没有查看过程再现材料的权限");
        }
        EvalReplay replay = replayOfNode(nodeId);
        if (!bizScope.readableOrgIds().contains(replay.getOrgId())) {
            throw new AccessDeniedException("过程再现不存在或不在当前范围");
        }
    }

    /**
     * 过程再现附件可写：具备再现编辑权，本机构、再现未确认，且关联事件尚无已确认的评估任务。
     *
     * @param nodeId 节点ID
     */
    private void assertEvalReplayWritable(Long nodeId) {
        if (!SecurityUtils.hasAuthority("eval:replay:edit")) {
            throw new AccessDeniedException("没有维护过程再现材料的权限");
        }
        EvalReplay replay = replayOfNode(nodeId);
        if (!Objects.equals(bizScope.currentOrgId(), replay.getOrgId())) {
            throw new AccessDeniedException("只能维护本机构的过程再现材料");
        }
        if ("CONFIRMED".equals(replay.getStatus())) {
            throw new ServiceException("过程再现已确认，不能增删材料，请先重新编辑");
        }
        long evaluated = evalTaskMapper.selectCount(new LambdaQueryWrapper<EvalTask>()
                .eq(EvalTask::getEventId, replay.getEventId())
                .in(EvalTask::getStatus, List.of("CONFIRMED", "REPORTED", "ARCHIVED")));
        if (evaluated > 0) {
            throw new ServiceException("该事件评估已确认，不能再修改过程再现材料");
        }
    }

    /**
     * 评分对应的评估任务，评分或任务不存在时抛业务异常。
     *
     * @param scoreId 评分ID
     * @return 评估任务
     */
    private EvalTask evalTaskOfScore(Long scoreId) {
        EvalScore score = scoreId == null ? null : evalScoreMapper.selectById(scoreId);
        EvalTask task = score == null ? null : evalTaskMapper.selectById(score.getTaskId());
        if (task == null) {
            throw new ServiceException("评估评分记录不存在或不在当前范围");
        }
        return task;
    }

    /**
     * 节点对应的过程再现记录，节点或再现不存在时抛业务异常。
     *
     * @param nodeId 节点ID
     * @return 过程再现
     */
    private EvalReplay replayOfNode(Long nodeId) {
        EvalReplayNode node = nodeId == null ? null : evalReplayNodeMapper.selectById(nodeId);
        EvalReplay replay = node == null ? null : evalReplayMapper.selectById(node.getReplayId());
        if (replay == null) {
            throw new ServiceException("过程再现节点不存在或不在当前范围");
        }
        return replay;
    }

    /** 当前用户是否具备任一评估读权限。 */
    private boolean hasEvalReadPermission() {
        for (String permission : EVAL_READ_PERMISSIONS) {
            if (SecurityUtils.hasAuthority(permission)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 报告附件可读：具备报告或评估读权限，且报告在当前会话可读机构内。
     *
     * @param reportId 报告ID
     */
    private void assertReportReadable(Long reportId) {
        if (!hasAnyAuthority(REPORT_READ_PERMISSIONS)) {
            throw new AccessDeniedException("没有查看报告附件的权限");
        }
        Report report = requireReport(reportId);
        if (!bizScope.readableOrgIds().contains(report.getOrgId())) {
            throw new AccessDeniedException("报告不存在或不在当前范围");
        }
    }

    /**
     * 报告附件可写：具备报告写权限，报告属本机构且仍为草稿（已确认/已归档严禁增删原件）。
     *
     * @param reportId 报告ID
     */
    private void assertReportWritable(Long reportId) {
        if (!hasAnyAuthority(REPORT_WRITE_PERMISSIONS)) {
            throw new AccessDeniedException("没有维护报告附件的权限");
        }
        Report report = requireReport(reportId);
        if (!Objects.equals(bizScope.currentOrgId(), report.getOrgId())) {
            throw new AccessDeniedException("只能维护本机构报告的附件");
        }
        if (!"DRAFT".equals(report.getStatus())) {
            throw new ServiceException("报告已确认或已归档，不能增删附件，请先撤回为草稿");
        }
    }

    /** 回查报告，不存在时抛业务异常。 */
    private Report requireReport(Long reportId) {
        Report report = reportId == null ? null : reportMapper.selectById(reportId);
        if (report == null) {
            throw new ServiceException("报告不存在或不在当前范围");
        }
        return report;
    }

    /** 当前用户是否具备给定权限中的任意一个。 */
    private boolean hasAnyAuthority(List<String> permissions) {
        for (String permission : permissions) {
            if (SecurityUtils.hasAuthority(permission)) {
                return true;
            }
        }
        return false;
    }

    private void assertKnowledgeReadable(Long docId) {
        if (!SecurityUtils.hasAuthority("resource:knowledge:list")) {
            throw new AccessDeniedException("没有文献查看权限");
        }
        KnowledgeDoc doc = docId == null ? null : knowledgeDocMapper.selectById(docId);
        if (doc == null) {
            throw new ServiceException("文献不存在或不在当前范围");
        }
        boolean readable = bizScope.readableOrgIds().contains(doc.getOrgId());
        boolean sharedPublished = "PUBLISHED".equals(doc.getDocStatus())
                && Integer.valueOf(1).equals(doc.getShared());
        if (!readable && !sharedPublished) {
            throw new ServiceException("文献不存在或不在当前范围");
        }
    }

    /**
     * 知识文献附件可写：需文献维护权限，文献属本机构且不处于待审核状态。
     *
     * @param docId 文献ID
     */
    private void assertKnowledgeWritable(Long docId) {
        boolean writable = SecurityUtils.hasAuthority("resource:knowledge:create")
                || SecurityUtils.hasAuthority("resource:knowledge:edit")
                || SecurityUtils.hasAuthority("resource:knowledge:delete");
        if (!writable) {
            throw new AccessDeniedException("没有文献维护权限");
        }
        KnowledgeDoc doc = docId == null ? null : knowledgeDocMapper.selectById(docId);
        if (doc == null) {
            throw new ServiceException("文献不存在或不在当前范围");
        }
        if (!Objects.equals(bizScope.currentOrgId(), doc.getOrgId())) {
            throw new AccessDeniedException("上级只读：请切换为本级机构后操作");
        }
        if ("PENDING".equals(doc.getDocStatus())) {
            throw new ServiceException("待审核文献不能增删附件，请等待审核完成");
        }
    }

    /**
     * 按业务对象清理全部统一附件（主业务删除时级联清理）。
     *
     * @param bizType 业务类型
     * @param bizId   业务对象ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteByBiz(String bizType, Long bizId) {
        AttachmentBizType type = AttachmentBizType.of(bizType);
        if (bizId == null) {
            return;
        }
        List<Attachment> rows = attachmentMapper.selectList(new LambdaQueryWrapper<Attachment>()
                .eq(Attachment::getBizType, type.name())
                .eq(Attachment::getBizId, bizId));
        for (Attachment row : rows) {
            attachmentMapper.deleteById(row.getAttachmentId());
            fileStorageService.delete(row.getFilePath());
        }
    }

    /**
     * 查询附件，不存在时抛出业务异常。
     *
     * @param attachmentId 附件ID
     * @return 附件
     */
    private Attachment requireAttachment(Long attachmentId) {
        Attachment attachment = attachmentMapper.selectById(attachmentId);
        if (attachment == null) {
            throw new ServiceException("附件不存在");
        }
        return attachment;
    }

    /**
     * 上传人姓名。
     *
     * @param userId 用户ID
     * @return 姓名
     */
    private String userName(Long userId) {
        SysUser user = userMapper.selectById(userId);
        return user == null ? "系统" : user.getNickName();
    }

    /**
     * 实体转展示对象。
     *
     * @param attachment 附件
     * @return 展示对象
     */
    private AttachmentVO toVO(Attachment attachment) {
        AttachmentVO vo = new AttachmentVO();
        vo.setAttachmentId(attachment.getAttachmentId());
        vo.setBizType(attachment.getBizType());
        vo.setBizId(attachment.getBizId());
        vo.setFileName(attachment.getFileName());
        vo.setFileSize(attachment.getFileSize());
        vo.setContentType(attachment.getContentType());
        vo.setCategory(attachment.getCategory());
        vo.setUploadUserId(attachment.getUploadUserId());
        vo.setUploadUserName(attachment.getUploadUserName());
        vo.setCreateTime(attachment.getCreateTime());
        return vo;
    }
}
