package com.jtzn.emergency.resource.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.common.attachment.AttachmentBizType;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalEngineService;
import com.jtzn.emergency.common.approval.ApprovalInstance;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.approval.ApprovalStartCommand;
import com.jtzn.emergency.common.notice.NoticeMessage;
import com.jtzn.emergency.common.notice.NoticeService;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.common.attachment.service.AttachmentService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysUser;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysUserMapper;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.CrossProvinceSharePort;
import com.jtzn.emergency.resource.entity.KnowledgeDoc;
import com.jtzn.emergency.resource.entity.KnowledgeVersion;
import com.jtzn.emergency.resource.entity.ResourceShareRecord;
import com.jtzn.emergency.resource.entity.ResourceShareRule;
import com.jtzn.emergency.resource.entity.ResourceShareTarget;
import com.jtzn.emergency.resource.mapper.KnowledgeDocMapper;
import com.jtzn.emergency.resource.mapper.KnowledgeVersionMapper;
import com.jtzn.emergency.resource.mapper.ResourceShareRecordMapper;
import com.jtzn.emergency.resource.mapper.ResourceShareRuleMapper;
import com.jtzn.emergency.resource.mapper.ResourceShareTargetMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.StringWriter;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 应急知识文献与资源共享。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceKnowledgeService {

    /** 业务时区：所有落库时间统一按北京时间，避免服务器时区漂移。 */
    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Shanghai");
    /** 共享台账 scope 列长度上限（留出余量，避免超长导致插入 500）。 */
    private static final int SCOPE_MAX = 950;
    /** 共享台账 target 列长度上限。 */
    private static final int TARGET_MAX = 200;
    /** 共享物资ID列表列长度上限。 */
    private static final int MATERIAL_IDS_MAX = 500;

    private final KnowledgeDocMapper docMapper;
    private final KnowledgeVersionMapper versionMapper;
    private final ResourceShareRuleMapper shareRuleMapper;
    private final ResourceShareRecordMapper shareRecordMapper;
    private final ResourceMaterialService materialService;
    private final AttachmentService attachmentService;
    private final ResourceSupport support;
    private final CrossProvinceSharePort crossProvinceSharePort;
    private final ResourceShareTargetMapper shareTargetMapper;
    private final SysOrgMapper sysOrgMapper;
    private final NoticeService noticeService;
    private final CommonTemplateService templateService;
    private final ApprovalPort approvalPort;
    private final SysUserMapper sysUserMapper;

    @Autowired(required = false)
    private ApprovalEngineService approvalEngineService;
    @Autowired(required = false)
    private com.jtzn.emergency.integration.port.KnowledgeSharePort knowledgeSharePort;

    // ------------------------------------------------------------------ 文献

    public List<KnowledgeDoc> listDocs(String keyword, String category, String status, Boolean sharedOnly) {
        // 本级/下级机构文献 + 全平台「已发布且对外共享」文献，实现真共享跨机构可读
        List<KnowledgeDoc> list = docMapper.selectList(new LambdaQueryWrapper<KnowledgeDoc>()
                .and(wrapper -> wrapper.in(KnowledgeDoc::getOrgId, support.readableOrgIds())
                        .or(shared -> shared.eq(KnowledgeDoc::getDocStatus, "PUBLISHED")
                                .eq(KnowledgeDoc::getShared, 1)))
                .eq(StringUtils.hasText(category), KnowledgeDoc::getCategory, category)
                .eq(StringUtils.hasText(status), KnowledgeDoc::getDocStatus, status)
                .eq(Boolean.TRUE.equals(sharedOnly), KnowledgeDoc::getShared, 1)
                .orderByDesc(KnowledgeDoc::getUpdateTime));
        String key = keyword == null ? "" : keyword.strip();
        return key.isEmpty() ? list : list.stream().filter(item -> contains(item.getTitle(), key)
                || contains(item.getTags(), key) || contains(item.getSummary(), key)).toList();
    }

    public Map<String, Object> docDetail(Long docId) {
        KnowledgeDoc doc = requireReadableDoc(docId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("doc", doc);
        result.put("versions", versionMapper.selectList(new LambdaQueryWrapper<KnowledgeVersion>()
                .eq(KnowledgeVersion::getDocId, docId)
                .orderByDesc(KnowledgeVersion::getVersionId)));
        result.put("attachments", attachmentService.list(AttachmentBizType.KNOWLEDGE.name(), docId));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveDoc(KnowledgeDoc request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getTitle())) {
            throw new ServiceException("文献标题不能为空");
        }
        if (!StringUtils.hasText(request.getCategory())) {
            throw new ServiceException("请选择文献分类");
        }
        boolean hasReviewPerm = support.hasPermission("resource:knowledge:review");
        if (request.getDocId() == null) {
            boolean directPublish = hasReviewPerm && Boolean.TRUE.equals(request.getPublishNow());
            request.setOrgId(support.currentOrgId());
            request.setOwnerName(support.userName());
            request.setVersion(StringUtils.hasText(request.getVersion()) ? request.getVersion() : "V1.0");
            request.setDownloads(0);
            request.setDataSource("MANUAL");
            if (directPublish) {
                request.setDocStatus("PUBLISHED");
                request.setShared(Integer.valueOf(1).equals(request.getShared()) ? 1 : 0);
                request.setReviewer(support.userName());
                request.setReviewNote("有审核权人员新建并直接发布");
                request.setPublishTime(LocalDateTime.now(BUSINESS_ZONE));
                docMapper.insert(request);
                appendVersion(request, "首次建档并发布", "PUBLISHED");
                writeDocApproval(request, "APPROVE", "NEW", "PUBLISHED", "有审核权人员新建并直接发布");
            } else {
                request.setDocStatus("DRAFT");
                request.setShared(0);
                request.setReviewer(null);
                request.setReviewNote(null);
                request.setPublishTime(null);
                docMapper.insert(request);
                appendVersion(request, "首次建档", "DRAFT");
            }
            return request.getDocId();
        }
        KnowledgeDoc entity = requireDoc(request.getDocId());
        if ("PENDING".equals(entity.getDocStatus())) {
            throw new ServiceException("待审核文献不能直接编辑，请等待审核完成");
        }
        String oldStatus = entity.getDocStatus();
        boolean wasPublished = "PUBLISHED".equals(oldStatus);
        boolean directPublish = hasReviewPerm && (wasPublished || Boolean.TRUE.equals(request.getPublishNow()));
        // 白名单更新：只允许改内容字段，客户端不能覆盖 downloads/dataSource 等系统字段
        String version = wasPublished ? nextVersion(entity.getVersion()) : entity.getVersion();
        if (directPublish) {
            int nextShared = request.getShared() != null
                    ? (Integer.valueOf(1).equals(request.getShared()) ? 1 : 0)
                    : (Integer.valueOf(1).equals(entity.getShared()) ? 1 : 0);
            LocalDateTime publishTime = entity.getPublishTime() != null
                    ? entity.getPublishTime()
                    : LocalDateTime.now(BUSINESS_ZONE);
            String reviewNote = wasPublished
                    ? "有审核权人员修订已发布文献，自动复核保持发布"
                    : "有审核权人员保存并直接发布";
            docMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<KnowledgeDoc>()
                    .eq(KnowledgeDoc::getDocId, entity.getDocId())
                    .set(KnowledgeDoc::getTitle, request.getTitle())
                    .set(KnowledgeDoc::getCategory, request.getCategory())
                    .set(KnowledgeDoc::getTags, request.getTags())
                    .set(KnowledgeDoc::getSummary, request.getSummary())
                    .set(KnowledgeDoc::getContent, request.getContent())
                    .set(KnowledgeDoc::getDocStatus, "PUBLISHED")
                    .set(KnowledgeDoc::getVersion, version)
                    .set(KnowledgeDoc::getReviewer, support.userName())
                    .set(KnowledgeDoc::getReviewNote, reviewNote)
                    .set(KnowledgeDoc::getPublishTime, publishTime)
                    .set(KnowledgeDoc::getShared, nextShared));
            entity.setTitle(request.getTitle());
            entity.setVersion(version);
            entity.setDocStatus("PUBLISHED");
            appendVersion(entity, wasPublished ? "修订并保持发布" : "保存并发布", "PUBLISHED");
            writeDocApproval(entity, "APPROVE", oldStatus, "PUBLISHED", reviewNote);
            return entity.getDocId();
        }
        docMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<KnowledgeDoc>()
                .eq(KnowledgeDoc::getDocId, entity.getDocId())
                .set(KnowledgeDoc::getTitle, request.getTitle())
                .set(KnowledgeDoc::getCategory, request.getCategory())
                .set(KnowledgeDoc::getTags, request.getTags())
                .set(KnowledgeDoc::getSummary, request.getSummary())
                .set(KnowledgeDoc::getContent, request.getContent())
                .set(KnowledgeDoc::getDocStatus, "DRAFT")
                .set(KnowledgeDoc::getVersion, version)
                // 退回编辑清空审核痕迹，共享意向按请求保留（未发布前仍不对外可见）
                .set(KnowledgeDoc::getReviewer, null)
                .set(KnowledgeDoc::getReviewNote, null)
                .set(KnowledgeDoc::getShared, Integer.valueOf(1).equals(request.getShared()) ? 1 : 0));
        // F-13：版本记录必须取库内实体（含真实 orgId），不能用客户端请求体。
        // 否则请求体未传 orgId 时 emg_resource_knowledge_version.org_id（NOT NULL）写入直接 500，
        // 传伪造 orgId 则把版本记录挂到别的机构名下。
        entity.setVersion(version);
        entity.setDocStatus("DRAFT");
        appendVersion(entity, "内容更新", "DRAFT");
        return entity.getDocId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void submitDoc(Long docId) {
        support.assertLocalWrite();
        KnowledgeDoc doc = requireDoc(docId);
        if (!Set.of("DRAFT", "REJECTED").contains(doc.getDocStatus())) {
            throw new ServiceException("当前状态不能提交审核");
        }
        String oldStatus = doc.getDocStatus();
        doc.setDocStatus("PENDING");
        docMapper.updateById(doc);
        if (approvalEngineService != null) {
            ApprovalInstance inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                    .orgId(doc.getOrgId())
                    .bizType("KNOWLEDGE_DOC")
                    .bizId(doc.getDocId())
                    .bizNo("KN-" + doc.getDocId())
                    .bizTitle(doc.getTitle())
                    .applicantId(support.userId())
                    .applicantName(support.userName())
                    .fromStatus(oldStatus)
                    .routePath("/resource/knowledge?docId=" + doc.getDocId())
                    .remark("提交文献审核")
                    .build());
            if (ApprovalEngineService.STATUS_PENDING.equals(inst.getStatus())) {
                notifyDocFlow(doc, "已提交审核，等待审核", "PENDING",
                        noticeService.receiversByPermission(doc.getOrgId(), "resource:knowledge:review"), true);
            }
        } else {
            writeDocApproval(doc, "SUBMIT", oldStatus, "PENDING", null);
            notifyDocFlow(doc, "已提交审核，等待审核", "PENDING",
                    noticeService.receiversByPermission(doc.getOrgId(), "resource:knowledge:review"), true);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void auditDoc(Long docId, boolean approved, String remark, Boolean shared) {
        support.assertLocalWrite();
        KnowledgeDoc doc = requireDoc(docId);
        if (!"PENDING".equals(doc.getDocStatus())) {
            throw new ServiceException("该文献不在待审核状态");
        }
        ApprovalInstance handled = approvalEngineService == null ? null : (approved
                ? approvalEngineService.approveByBiz("KNOWLEDGE_DOC", docId, remark)
                : approvalEngineService.rejectByBiz("KNOWLEDGE_DOC", docId, remark));
        if (handled != null) {
            // 若审批全部通过且前端勾选了「同时共享」，同步更新共享标记
            if (approved && Boolean.TRUE.equals(shared)
                    && ApprovalEngineService.STATUS_APPROVED.equals(handled.getStatus())) {
                docMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<KnowledgeDoc>()
                        .eq(KnowledgeDoc::getDocId, docId)
                        .set(KnowledgeDoc::getShared, 1));
            }
            return;
        }
        // 兼容升级前存量待审核文献
        if (!approved && !StringUtils.hasText(remark)) {
            throw new ServiceException("请填写驳回原因");
        }
        String targetStatus = approved ? "PUBLISHED" : "REJECTED";
        LocalDateTime publishTime = approved ? LocalDateTime.now(BUSINESS_ZONE) : null;
        int sharedFlag = approved && Boolean.TRUE.equals(shared) ? 1 : 0;
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<KnowledgeDoc> wrapper =
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<KnowledgeDoc>()
                        .eq(KnowledgeDoc::getDocId, docId)
                        .eq(KnowledgeDoc::getDocStatus, "PENDING")
                        .set(KnowledgeDoc::getDocStatus, targetStatus)
                        .set(KnowledgeDoc::getReviewer, support.userName())
                        .set(KnowledgeDoc::getReviewNote, remark);
        if (approved) {
            wrapper.set(KnowledgeDoc::getPublishTime, publishTime)
                    .set(KnowledgeDoc::getShared, sharedFlag);
        }
        int claimed = docMapper.update(null, wrapper);
        if (claimed != 1) {
            throw new ServiceException("该文献状态已变更，请刷新后重试");
        }
        doc.setReviewer(support.userName());
        doc.setReviewNote(remark);
        doc.setDocStatus(targetStatus);
        if (approved) {
            doc.setPublishTime(publishTime);
            doc.setShared(sharedFlag);
        }
        appendVersion(doc, approved ? "审核通过并发布" : "审核退回", doc.getDocStatus());
        writeDocApproval(doc, approved ? "APPROVE" : "REJECT", "PENDING", doc.getDocStatus(), remark);
        notifyDocFlow(doc, approved ? "审核通过并已发布" : "审核退回：" + (remark == null ? "请修订后重新提交" : remark),
                doc.getDocStatus(), authorUserIds(doc), false);
    }

    /** 统一审批引擎回调：知识文献审核通过/退回/撤回。 */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalDecision(Long orgId, Long docId, String action, String operatorName, String remark) {
        KnowledgeDoc doc = docMapper.selectById(docId);
        if (doc == null || !Objects.equals(doc.getOrgId(), orgId) || !"PENDING".equals(doc.getDocStatus())) {
            return;
        }
        boolean approved = "APPROVE".equals(action);
        boolean withdrawn = "WITHDRAW".equals(action);
        String targetStatus = withdrawn ? "DRAFT" : (approved ? "PUBLISHED" : "REJECTED");
        LocalDateTime publishTime = approved ? LocalDateTime.now(BUSINESS_ZONE) : null;
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<KnowledgeDoc> wrapper =
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<KnowledgeDoc>()
                        .eq(KnowledgeDoc::getDocId, docId)
                        .eq(KnowledgeDoc::getDocStatus, "PENDING")
                        .set(KnowledgeDoc::getDocStatus, targetStatus)
                        .set(KnowledgeDoc::getReviewer, withdrawn ? null : operatorName)
                        .set(KnowledgeDoc::getReviewNote, withdrawn ? null : remark);
        if (approved) {
            wrapper.set(KnowledgeDoc::getPublishTime, publishTime);
        }
        int claimed = docMapper.update(null, wrapper);
        if (claimed != 1) {
            return;
        }
        doc.setDocStatus(targetStatus);
        doc.setReviewer(withdrawn ? null : operatorName);
        doc.setReviewNote(withdrawn ? null : remark);
        if (approved) {
            doc.setPublishTime(publishTime);
        }
        if (withdrawn) {
            appendVersion(doc, "撤回审核申请", "DRAFT");
            return;
        }
        appendVersion(doc, approved ? "审核通过并发布" : "审核退回", targetStatus);
        notifyDocFlow(doc, approved ? "审核通过并已发布" : "审核退回：" + (remark == null ? "请修订后重新提交" : remark),
                targetStatus, authorUserIds(doc), false);
    }

    /**
     * 写知识文献统一审批留痕。
     *
     * @param doc        文献
     * @param action     动作
     * @param fromStatus 动作前状态
     * @param toStatus   动作后状态
     * @param remark     审核意见
     */
    private void writeDocApproval(KnowledgeDoc doc, String action, String fromStatus, String toStatus, String remark) {
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(doc.getOrgId())
                .bizType("KNOWLEDGE_DOC")
                .bizId(doc.getDocId())
                .bizNo("KN-" + doc.getDocId())
                .bizTitle(doc.getTitle())
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operatorId(support.userId())
                .operatorName(support.userName())
                .remark(remark)
                .build();
        switch (action) {
            case "SUBMIT" -> approvalPort.submit(cmd);
            case "APPROVE" -> approvalPort.approve(cmd);
            default -> approvalPort.reject(cmd);
        }
    }

    /**
     * 知识文献流转站内信（提交审核 / 审核结果），失败不影响主流程。
     *
     * @param doc         文献
     * @param action      动作描述
     * @param status      当前状态
     * @param receivers   接收人
     * @param excludeSelf 是否排除当前操作人
     */
    private void notifyDocFlow(KnowledgeDoc doc, String action, String status, java.util.List<Long> receivers,
                               boolean excludeSelf) {
        if (receivers == null || receivers.isEmpty()) {
            return;
        }
        java.util.Set<Long> targets = new java.util.LinkedHashSet<>(receivers);
        if (excludeSelf) {
            targets.remove(support.userId());
        }
        targets.remove(null);
        if (targets.isEmpty()) {
            return;
        }
        try {
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("orgName", support.orgName(doc.getOrgId()));
            vars.put("docTitle", doc.getTitle());
            vars.put("docNo", "KN-" + doc.getDocId());
            vars.put("action", action);
            String title = templateService.title(doc.getOrgId(), "KNOWLEDGE_AUDIT_FLOW", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("KNOWLEDGE_AUDIT_FLOW")
                    .orgId(doc.getOrgId())
                    .bizType("KNOWLEDGE_DOC")
                    .bizId(doc.getDocId())
                    .bizPath("/resource/knowledge?docId=" + doc.getDocId())
                    .title(title)
                    .content(templateService.content(doc.getOrgId(), "KNOWLEDGE_AUDIT_FLOW", vars))
                    .dedupKey("KNOWLEDGE_FLOW:" + doc.getDocId() + ":" + doc.getVersion() + ":" + status
                            + ":" + System.currentTimeMillis())
                    .receiverIds(new ArrayList<>(targets))
                    .build());
        } catch (RuntimeException ex) {
            log.warn("知识文献通知失败：docId={}", doc.getDocId(), ex);
        }
    }

    /**
     * 文献作者账号：优先按创建人，其次按维护人姓名在本机构匹配启用账号。
     *
     * @param doc 文献
     * @return 用户ID列表
     */
    private java.util.List<Long> authorUserIds(KnowledgeDoc doc) {
        if (doc.getCreateBy() != null) {
            return java.util.List.of(doc.getCreateBy());
        }
        if (!StringUtils.hasText(doc.getOwnerName())) {
            return java.util.List.of();
        }
        SysUser user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getOrgId, doc.getOrgId())
                .eq(SysUser::getNickName, doc.getOwnerName())
                .eq(SysUser::getStatus, 1)
                .last("LIMIT 1"));
        return user == null ? java.util.List.of() : java.util.List.of(user.getUserId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteDoc(Long docId) {
        support.assertLocalWrite();
        KnowledgeDoc doc = requireDoc(docId);
        if ("PENDING".equals(doc.getDocStatus())) {
            throw new ServiceException("待审核文献不能删除，请等待审核完成");
        }
        attachmentService.deleteByBiz(AttachmentBizType.KNOWLEDGE.name(), docId);
        versionMapper.delete(new LambdaQueryWrapper<KnowledgeVersion>()
                .eq(KnowledgeVersion::getDocId, docId));
        docMapper.deleteById(docId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void incrementDownload(Long docId) {
        // 与 docDetail 保持同一可读口径：本级/下级机构文献或已发布且对外共享的文献
        requireReadableDoc(docId);
        docMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<KnowledgeDoc>()
                .eq(KnowledgeDoc::getDocId, docId)
                .setSql("downloads = COALESCE(downloads, 0) + 1"));
    }

    // ------------------------------------------------------------------ 共享

    public List<ResourceShareRule> listShareRules() {
        return shareRuleMapper.selectList(new LambdaQueryWrapper<ResourceShareRule>()
                .in(ResourceShareRule::getOrgId, support.readableOrgIds())
                .orderByDesc(ResourceShareRule::getCreateTime));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveShareRule(ResourceShareRule request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getRuleName())) {
            throw new ServiceException("规则名称不能为空");
        }
        if (request.getRuleId() == null) {
            request.setOrgId(support.currentOrgId());
            shareRuleMapper.insert(request);
            return request.getRuleId();
        }
        ResourceShareRule entity = shareRuleMapper.selectById(request.getRuleId());
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("共享规则不存在或无权操作");
        }
        request.setOrgId(entity.getOrgId());
        shareRuleMapper.updateById(request);
        return entity.getRuleId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteShareRule(Long ruleId) {
        support.assertLocalWrite();
        ResourceShareRule entity = shareRuleMapper.selectById(ruleId);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("共享规则不存在或无权操作");
        }
        shareRuleMapper.deleteById(ruleId);
    }

    public List<ResourceShareRecord> listShareRecords() {
        return listShareRecords("ALL");
    }

    /**
     * 共享记录查询：按视角区分我发出的与我收到的，并批量回填发起机构名称。
     *
     * @param direction OUTBOUND-我发出的 / INBOUND-我收到的 / ALL-两者并集
     * @return 共享记录列表
     */
    /**
     * 通过行业知识共享端口拉取并幂等同步至本机构知识库（同名文献自动跳过）。
     *
     * @return 同步结果（imported / skipped / total）
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> syncIndustryDocs() {
        support.assertLocalWrite();
        if (knowledgeSharePort == null) {
            throw new ServiceException("行业知识共享通道暂不可用");
        }
        List<Map<String, Object>> rows = knowledgeSharePort.pull(
                "HIGHWAY_EMG_STD", java.time.LocalDate.now(BUSINESS_ZONE).minusYears(1),
                java.time.LocalDate.now(BUSINESS_ZONE));
        Long orgId = support.currentOrgId();
        Set<String> existingTitles = docMapper.selectList(new LambdaQueryWrapper<KnowledgeDoc>()
                        .eq(KnowledgeDoc::getOrgId, orgId))
                .stream().map(KnowledgeDoc::getTitle).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        int imported = 0;
        int skipped = 0;
        for (Map<String, Object> row : rows) {
            String title = row.get("title") == null ? "" : String.valueOf(row.get("title")).strip();
            if (!StringUtils.hasText(title) || existingTitles.contains(title)) {
                skipped++;
                continue;
            }
            KnowledgeDoc doc = new KnowledgeDoc();
            doc.setOrgId(orgId);
            doc.setTitle(title);
            doc.setCategory(row.get("category") == null ? "预案规范" : String.valueOf(row.get("category")));
            doc.setTags(row.get("tags") == null ? "" : String.valueOf(row.get("tags")));
            doc.setSummary(row.get("summary") == null ? "" : String.valueOf(row.get("summary")));
            doc.setContent(row.get("content") == null ? "" : String.valueOf(row.get("content")));
            doc.setDocStatus("PUBLISHED");
            doc.setShared(0);
            doc.setVersion("v1.0");
            doc.setReviewer(support.userName());
            doc.setReviewNote("行业标准知识库同步入库");
            doc.setPublishTime(LocalDateTime.now(BUSINESS_ZONE));
            doc.setDownloads(0);
            docMapper.insert(doc);
            appendVersion(doc, "行业知识同步入库", "PUBLISHED");
            existingTitles.add(title);
            imported++;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", rows.size());
        result.put("imported", imported);
        result.put("skipped", skipped);
        return result;
    }

    public List<ResourceShareRecord> listShareRecords(String direction) {
        return listShareRecords(direction, null, null);
    }

    public List<ResourceShareRecord> listShareRecords(String direction, String keyword, String status) {
        Set<Long> readable = support.readableOrgIds();
        String dir = direction == null ? "" : direction.strip().toUpperCase();
        LambdaQueryWrapper<ResourceShareRecord> wrapper = new LambdaQueryWrapper<>();
        if ("OUTBOUND".equals(dir)) {
            wrapper.in(ResourceShareRecord::getOrgId, readable);
        } else if ("INBOUND".equals(dir)) {
            wrapper.in(ResourceShareRecord::getTargetOrgId, readable);
        } else {
            wrapper.and(w -> w.in(ResourceShareRecord::getOrgId, readable)
                    .or().in(ResourceShareRecord::getTargetOrgId, readable));
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(ResourceShareRecord::getRecordStatus, status.strip());
        }
        wrapper.orderByDesc(ResourceShareRecord::getCreateTime);
        List<ResourceShareRecord> records = shareRecordMapper.selectList(wrapper);
        Set<Long> orgIds = records.stream().map(ResourceShareRecord::getOrgId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
        if (!orgIds.isEmpty()) {
            List<SysOrg> orgs = sysOrgMapper.selectBatchIds(orgIds);
            if (orgs != null) {
                Map<Long, String> names = orgs.stream()
                        .collect(Collectors.toMap(SysOrg::getOrgId, SysOrg::getOrgName, (a, b) -> a));
                for (ResourceShareRecord record : records) {
                    record.setOrgName(names.get(record.getOrgId()));
                }
            }
        }
        String kw = keyword == null ? "" : keyword.strip();
        return kw.isEmpty() ? records : records.stream()
                .filter(r -> contains(r.getOrgName(), kw) || contains(r.getTarget(), kw)
                        || contains(r.getScope(), kw) || contains(r.getChannel(), kw))
                .toList();
    }

    /**
     * 接收机构确认接收平台内共享记录：仅目标机构本级可确认，且只允许从 SENT 抢占到 RECEIVED。
     *
     * @param recordId 共享记录ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void ackShareRecord(Long recordId) {
        support.assertLocalWrite();
        ResourceShareRecord record = recordId == null ? null : shareRecordMapper.selectById(recordId);
        if (record == null) {
            throw new ServiceException("共享记录不存在");
        }
        if (!Objects.equals(record.getTargetOrgId(), support.currentOrgId())) {
            throw new ServiceException("仅接收机构可确认接收该共享记录");
        }
        if ("RECEIVED".equals(record.getRecordStatus())) {
            throw new ServiceException("该共享记录已确认接收");
        }
        if (!"SENT".equals(record.getRecordStatus())) {
            throw new ServiceException("仅已送达的平台内共享可确认接收");
        }
        int claimed = shareRecordMapper.update(null, new LambdaUpdateWrapper<ResourceShareRecord>()
                .eq(ResourceShareRecord::getRecordId, recordId)
                .eq(ResourceShareRecord::getRecordStatus, "SENT")
                .set(ResourceShareRecord::getRecordStatus, "RECEIVED")
                .set(ResourceShareRecord::getAckTime, LocalDateTime.now(BUSINESS_ZONE)));
        if (claimed != 1) {
            throw new ServiceException("该共享记录状态已变更，请刷新后重试");
        }
    }

    /**
     * 选择性导出共享资源，同时记录共享台账。
     *
     * @param materialIds 选中的物资
     * @param target      接收方
     * @param channel     渠道
     * @param mode        共享方式
     * @param format      导出格式
     * @return CSV 内容
     */
    @Transactional(rollbackFor = Exception.class)
    public String exportShare(List<Long> materialIds, String target, String channel, String mode, String format) {
        support.assertLocalWrite();
        if (materialIds == null || materialIds.isEmpty()) {
            throw new ServiceException("请勾选需要共享的资源");
        }
        if (!StringUtils.hasText(target)) {
            throw new ServiceException("请填写接收方");
        }
        List<Map<String, Object>> rows = shareableMaterials(materialIds);
        if (rows.isEmpty()) {
            throw new ServiceException("勾选的资源不存在或已停用");
        }
        boolean isText = "TEXT".equalsIgnoreCase(format);
        String content;
        if (isText) {
            content = formatShareTextBody(rows);
        } else {
            StringWriter output = new StringWriter();
            try (var csv = CsvUtil.getWriter(output)) {
                csv.writeLine("资源名称", "分类", "规格型号", "总库存", "可调拨数量", "单位",
                        "存放位置（仓库/货位）", "负责人", "联系方式");
                for (Map<String, Object> row : rows) {
                    csv.writeLine(safe(row.get("materialName")), safe(row.get("categoryName")), safe(row.get("spec")),
                            String.valueOf(row.get("quantity")), String.valueOf(shareQtyOf(row)),
                            safe(row.get("unit")), safe(shareLocationOf(row)),
                            safe(row.get("ownerName")), safe(row.get("ownerPhone")));
                }
            }
            content = "\uFEFF" + output;
        }
        ResourceShareRecord record = new ResourceShareRecord();
        record.setOrgId(support.currentOrgId());
        record.setTarget(truncate(target.strip(), TARGET_MAX));
        record.setChannel(StringUtils.hasText(channel) ? channel : "业务版移动端");
        record.setShareMode(StringUtils.hasText(mode) ? mode : "MANUAL");
        record.setScope(shareScope(rows));
        record.setFormat(isText ? "TEXT" : "CSV");
        record.setShareTime(LocalDateTime.now(BUSINESS_ZONE));
        record.setRecordStatus("PENDING");
        record.setOperator(support.userName());
        shareRecordMapper.insert(record);
        String status = "PENDING".equals(mode) ? "PENDING" : "SENT";
        if ("邻省推送".equals(record.getChannel())) {
            PortResult result = crossProvinceSharePort.push(record.getRecordId());
            // 模拟推送必须落到 SIMULATED（前端展示「已推送（模拟）」），绝不再卡在 PENDING
            status = PortResult.SUCCESS.equals(result.result()) ? "SENT"
                    : PortResult.FAILED.equals(result.result()) ? "FAILED" : "SIMULATED";
        }
        record.setRecordStatus(status);
        shareRecordMapper.updateById(record);
        log.info("资源共享导出：orgId={}，target={}，format={}，count={}", record.getOrgId(), target, record.getFormat(), rows.size());
        return content;
    }

    /**
     * 生成可直接粘贴到 QQ/微信群的共享文本，并同步记录共享台账。
     *
     * @param materialIds 选中的物资
     * @param target      接收方（可空，默认“群消息共享”）
     * @param channel     渠道（可空，默认“微信群”）
     * @return 共享文本
     */
    @Transactional(rollbackFor = Exception.class)
    public String shareText(List<Long> materialIds, String target, String channel) {
        support.assertLocalWrite();
        if (materialIds == null || materialIds.isEmpty()) {
            throw new ServiceException("请勾选需要共享的资源");
        }
        List<Map<String, Object>> rows = shareableMaterials(materialIds);
        if (rows.isEmpty()) {
            throw new ServiceException("勾选的资源不存在或已停用");
        }
        String text = formatShareTextBody(rows);
        ResourceShareRecord record = new ResourceShareRecord();
        record.setOrgId(support.currentOrgId());
        record.setTarget(truncate(StringUtils.hasText(target) ? target.strip() : "群消息共享", TARGET_MAX));
        record.setChannel(normalizeChannel(channel));
        record.setShareMode("MANUAL");
        record.setScope(shareScope(rows));
        record.setFormat("TEXT");
        record.setShareTime(LocalDateTime.now(BUSINESS_ZONE));
        record.setRecordStatus("SENT");
        record.setOperator(support.userName());
        shareRecordMapper.insert(record);
        return text;
    }

    /**
     * 共享目标目录：平台内机构 + 预置/自建外部协作单位，前端分组多选下拉的数据源。
     * <p>
     * 平台内机构排除当前登录机构；外部单位取全平台预置（org_id=0）与本机构自建（org_id=当前机构）。
     *
     * @return 分组目标列表
     */
    public Map<String, Object> shareTargets() {
        Long currentOrgId = support.currentOrgId();
        List<Map<String, Object>> internalOrgs = sysOrgMapper.selectList(
                        new LambdaQueryWrapper<SysOrg>()
                                .eq(SysOrg::getStatus, 1)
                                .ne(SysOrg::getOrgId, currentOrgId)
                                .orderByAsc(SysOrg::getSortOrder)
                                .orderByAsc(SysOrg::getOrgId))
                .stream()
                .map(org -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("targetName", org.getOrgName());
                    row.put("orgId", org.getOrgId());
                    row.put("group", "INTERNAL");
                    return row;
                })
                .toList();
        List<Map<String, Object>> externalTargets = shareTargetMapper.selectList(
                        new LambdaQueryWrapper<ResourceShareTarget>()
                                .in(ResourceShareTarget::getOrgId, List.of(0L, currentOrgId))
                                .eq(ResourceShareTarget::getStatus, 1)
                                .orderByAsc(ResourceShareTarget::getSortOrder)
                                .orderByAsc(ResourceShareTarget::getTargetId))
                .stream()
                .map(target -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("targetId", target.getTargetId());
                    row.put("targetName", target.getTargetName());
                    row.put("targetType", target.getTargetType());
                    row.put("channelDefault", target.getChannelDefault());
                    row.put("contactInfo", target.getContactInfo());
                    row.put("group", "EXTERNAL");
                    return row;
                })
                .toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("internalOrgs", internalOrgs);
        result.put("externalTargets", externalTargets);
        return result;
    }

    /**
     * 维护本机构常用外部协作单位，避免每次手打。
     *
     * @param request 单位信息
     * @return 主键ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long saveShareTarget(ResourceShareTarget request) {
        support.assertLocalWrite();
        if (request == null || !StringUtils.hasText(request.getTargetName())) {
            throw new ServiceException("请填写协作单位名称");
        }
        String name = request.getTargetName().strip();
        if (name.length() > 120) {
            throw new ServiceException("协作单位名称不能超过 120 字");
        }
        Long orgId = support.currentOrgId();
        long exists = shareTargetMapper.selectCount(new LambdaQueryWrapper<ResourceShareTarget>()
                .eq(ResourceShareTarget::getOrgId, orgId)
                .eq(ResourceShareTarget::getTargetName, name));
        if (exists > 0) {
            throw new ServiceException("当前机构已维护同名协作单位");
        }
        ResourceShareTarget entity = new ResourceShareTarget();
        entity.setOrgId(orgId);
        entity.setTargetName(name);
        entity.setTargetType(StringUtils.hasText(request.getTargetType())
                ? request.getTargetType().strip() : "EXTERNAL_PARTNER");
        entity.setChannelDefault(StringUtils.hasText(request.getChannelDefault())
                ? request.getChannelDefault().strip() : "邻省推送");
        entity.setContactInfo(request.getContactInfo());
        entity.setSortOrder(request.getSortOrder() == null ? 100 : request.getSortOrder());
        entity.setStatus(1);
        entity.setCreateTime(LocalDateTime.now(BUSINESS_ZONE));
        shareTargetMapper.insert(entity);
        return entity.getTargetId();
    }

    /**
     * 一键发起共享：按目标逐条落共享台账并完成推送闭环。
     * <p>
     * 平台内机构直接标记 SENT 并给目标机构相关岗位发站内信；
     * 邻省/外部单位走跨省端口，SUCCESS→SENT、SIMULATED→SIMULATED、FAILED→FAILED，
     * 模拟推送绝不再卡死在 PENDING。
     *
     * @param materialIds 选中的物资
     * @param targets     目标单位
     * @param channel     渠道
     * @param remark      备注
     * @return 推送结果汇总
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> pushShare(List<Long> materialIds, List<ShareTarget> targets, String channel,
                                         String remark) {
        support.assertLocalWrite();
        if (materialIds == null || materialIds.isEmpty()) {
            throw new ServiceException("请勾选需要共享的资源");
        }
        if (targets == null || targets.isEmpty()) {
            throw new ServiceException("请选择接收单位");
        }
        List<Map<String, Object>> rows = shareableMaterials(materialIds);
        if (rows.isEmpty()) {
            throw new ServiceException("勾选的资源不存在或已停用");
        }
        List<Map<String, Object>> results = new ArrayList<>();
        int sent = 0;
        int simulated = 0;
        int failed = 0;
        for (ShareTarget target : targets) {
            if (target == null || !StringUtils.hasText(target.targetName())) {
                continue;
            }
            String targetName = target.targetName().strip();
            ResourceShareRecord record = new ResourceShareRecord();
            record.setOrgId(support.currentOrgId());
            record.setTarget(truncate(targetName, TARGET_MAX));
            record.setTargetOrgId(target.targetOrgId());
            record.setChannel(StringUtils.hasText(channel) ? channel.strip() : "业务版移动端");
            record.setShareMode("PUSH");
            record.setScope(shareScope(rows));
            record.setMaterialIds(materialIdsOf(rows));
            record.setFormat("TEXT");
            record.setShareTime(LocalDateTime.now(BUSINESS_ZONE));
            record.setRecordStatus("PENDING");
            record.setOperator(support.userName());
            shareRecordMapper.insert(record);
            String status;
            if (target.targetOrgId() != null) {
                // 平台内机构：站内直达，不存在「外部推送」语义
                status = "SENT";
                notifyIncomingShare(target.targetOrgId(), record, rows);
            } else {
                PortResult result = crossProvinceSharePort.push(record.getRecordId());
                status = PortResult.SUCCESS.equals(result.result()) ? "SENT"
                        : PortResult.FAILED.equals(result.result()) ? "FAILED" : "SIMULATED";
            }
            record.setRecordStatus(status);
            shareRecordMapper.updateById(record);
            if ("SENT".equals(status)) {
                sent++;
            } else if ("SIMULATED".equals(status)) {
                simulated++;
            } else {
                failed++;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("recordId", record.getRecordId());
            item.put("target", record.getTarget());
            item.put("status", status);
            results.add(item);
        }
        log.info("一键共享：orgId={}，目标={}，成功={}，模拟={}，失败={}，备注={}",
                support.currentOrgId(), targets.size(), sent, simulated, failed, remark);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("records", results);
        summary.put("sent", sent);
        summary.put("simulated", simulated);
        summary.put("failed", failed);
        return summary;
    }

    /**
     * 平台内共享：给目标机构拥有共享查看或物资查看权限的人员发站内信。
     *
     * @param targetOrgId 目标机构
     * @param record      共享台账
     * @param rows        共享物资
     */
    private void notifyIncomingShare(Long targetOrgId, ResourceShareRecord record,
                                     List<Map<String, Object>> rows) {
        try {
            java.util.Set<Long> receivers = new java.util.LinkedHashSet<>();
            receivers.addAll(noticeService.receiversByPermission(targetOrgId, "resource:share:view"));
            receivers.addAll(noticeService.receiversByPermission(targetOrgId, "resource:material:list"));
            receivers.remove(null);
            if (receivers.isEmpty()) {
                return;
            }
            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("orgName", support.orgName(targetOrgId));
            vars.put("fromOrgName", support.orgName(record.getOrgId()));
            vars.put("count", String.valueOf(rows.size()));
            vars.put("summary", record.getScope());
            String title = templateService.title(targetOrgId, "RESOURCE_SHARE_INCOMING", vars);
            if (!StringUtils.hasText(title)) {
                return;
            }
            noticeService.push(NoticeMessage.builder()
                    .sceneCode("RESOURCE_SHARE_INCOMING")
                    .orgId(targetOrgId)
                    .bizType("RESOURCE_SHARE")
                    .bizId(record.getRecordId())
                    .bizPath("/resource/share?tab=records&direction=INBOUND")
                    .title(title)
                    .content(templateService.content(targetOrgId, "RESOURCE_SHARE_INCOMING", vars))
                    .dedupKey("RES_SHARE_IN:" + record.getRecordId())
                    .receiverIds(new ArrayList<>(receivers))
                    .build());
        } catch (RuntimeException ex) {
            log.warn("平台内共享站内信发送失败：recordId={}，targetOrgId={}", record.getRecordId(), targetOrgId, ex);
        }
    }

    /**
     * 一键共享的目标单位。
     *
     * @param targetName 单位名称
     * @param targetOrgId 平台内机构ID，外部单位为空
     * @param targetType  外部单位类型
     */
    public record ShareTarget(String targetName, Long targetOrgId, String targetType) {
    }

    private String formatShareTextBody(List<Map<String, Object>> rows) {
        StringBuilder text = new StringBuilder("【应急资源信息共享】")
                .append(LocalDateTime.now(BUSINESS_ZONE).toLocalDate()).append(' ')
                .append(support.orgName(support.currentOrgId()))
                .append('\n');
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = rows.get(i);
            text.append(i + 1).append(". ").append(plain(row.get("materialName"))).append(' ')
                    .append(plain(row.get("spec"))).append("：").append(plain(shareQtyOf(row)))
                    .append(plain(row.get("unit"))).append("，存放于 ").append(shareLocationOf(row))
                    .append("，负责人 ").append(plain(row.get("ownerName"))).append(' ')
                    .append(plain(row.get("ownerPhone"))).append('\n');
        }
        text.append("请各单位按需对接，收到请回复。");
        return text.toString();
    }

    /**
     * 只保留当前可读机构范围内的「启用」物资，停用/已删除物资不允许再对外共享。
     */
    private List<Map<String, Object>> shareableMaterials(List<Long> materialIds) {
        java.util.Set<Long> readable = support.readableOrgIds();
        return materialService.listMaterials(null, null, null, false).stream()
                .filter(row -> materialIds.contains((Long) row.get("materialId")))
                .filter(row -> Integer.valueOf(1).equals(row.get("status")))
                .filter(row -> row.get("orgId") == null || readable.contains((Long) row.get("orgId")))
                .toList();
    }

    /**
     * 共享位置：仓库名与货位组合展示，均空时给出「未标注」。
     *
     * @param row 物资行
     * @return 展示文本
     */
    private String shareLocationOf(Map<String, Object> row) {
        String warehouse = plain(row.get("warehouseName")).strip();
        String location = plain(row.get("location")).strip();
        boolean hasWarehouse = !warehouse.isEmpty() && !"—".equals(warehouse);
        boolean hasLocation = !location.isEmpty();
        if (hasWarehouse && hasLocation) {
            return warehouse + " · " + location;
        }
        if (hasWarehouse) {
            return warehouse;
        }
        return hasLocation ? location : "未标注";
    }

    /**
     * 对外可共享数量：优先取可调拨量（库存刨除本级自留），缺失时回退库存总数。
     *
     * @param row 物资行
     * @return 可共享数量
     */
    private Object shareQtyOf(Map<String, Object> row) {
        Object transferable = row.get("transferableQty");
        return transferable != null ? transferable : row.get("quantity");
    }

    /**
     * 共享物资ID列表：按行去重逗号拼接，按列宽安全截断（不截断半个ID）。
     *
     * @param rows 物资行
     * @return 逗号分隔ID
     */
    private String materialIdsOf(List<Map<String, Object>> rows) {
        StringBuilder joined = new StringBuilder();
        Set<String> seen = new java.util.LinkedHashSet<>();
        for (Map<String, Object> row : rows) {
            Object id = row.get("materialId");
            if (id == null || !seen.add(String.valueOf(id))) {
                continue;
            }
            String next = joined.length() == 0 ? String.valueOf(id) : "," + id;
            if (joined.length() + next.length() > MATERIAL_IDS_MAX) {
                break;
            }
            joined.append(next);
        }
        return joined.toString();
    }

    /**
     * 共享范围摘要：写入台账前按列宽安全截断，超长时改为「…等共 N 项」。
     */
    private String shareScope(List<Map<String, Object>> rows) {
        String text = rows.stream()
                .map(row -> plain(row.get("materialName")) + " " + plain(shareQtyOf(row)) + plain(row.get("unit")))
                .collect(Collectors.joining("、"));
        if (text.length() <= SCOPE_MAX) {
            return text;
        }
        String suffix = "…等共" + rows.size() + "项";
        int keep = Math.max(0, SCOPE_MAX - suffix.length());
        return text.substring(0, keep) + suffix;
    }

    /** 群消息渠道归一：历史「邻省推送」实为微信群转发，统一落「微信群」。 */
    private String normalizeChannel(String channel) {
        if (!StringUtils.hasText(channel)) {
            return "微信群";
        }
        String value = channel.strip();
        return "邻省推送".equals(value) ? "微信群" : value;
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    /** 纯文本展示用：不做 CSV 公式注入转义，避免正文出现多余的英文单引号。 */
    private String plain(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    // ------------------------------------------------------------------ 内部

    private KnowledgeDoc requireReadableDoc(Long docId) {
        KnowledgeDoc doc = docMapper.selectById(docId);
        if (doc == null) {
            throw new ServiceException("文献不存在或不在当前范围");
        }
        boolean readable = support.readableOrgIds().contains(doc.getOrgId());
        // 已发布且对外共享的文献全平台可读
        boolean sharedPublished = "PUBLISHED".equals(doc.getDocStatus())
                && Integer.valueOf(1).equals(doc.getShared());
        if (!readable && !sharedPublished) {
            throw new ServiceException("文献不存在或不在当前范围");
        }
        return doc;
    }

    private KnowledgeDoc requireDoc(Long docId) {
        KnowledgeDoc doc = requireReadableDoc(docId);
        if (!support.currentOrgId().equals(doc.getOrgId())) {
            throw new ServiceException("上级只读：请切换为本级机构后操作");
        }
        return doc;
    }

    private void appendVersion(KnowledgeDoc doc, String note, String status) {
        KnowledgeVersion version = new KnowledgeVersion();
        version.setDocId(doc.getDocId());
        version.setOrgId(doc.getOrgId());
        version.setVersion(doc.getVersion());
        version.setChangeNote(note);
        version.setOperator(support.userName());
        version.setVersionStatus(status);
        versionMapper.insert(version);
    }

    private String nextVersion(String current) {
        if (!StringUtils.hasText(current) || !current.startsWith("V")) {
            return "V1.0";
        }
        String[] parts = current.substring(1).split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) + 1 : 1;
            return "V" + major + "." + minor;
        } catch (NumberFormatException ex) {
            return "V1.0";
        }
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }

    /** 统一走 CsvExportUtils，防公式注入口径全平台一致。 */
    private String safe(Object value) {
        return com.jtzn.emergency.common.export.CsvExportUtils.safe(value);
    }
}
