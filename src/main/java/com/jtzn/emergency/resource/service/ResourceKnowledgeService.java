package com.jtzn.emergency.resource.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.attachment.AttachmentBizType;
import com.jtzn.emergency.common.attachment.service.AttachmentService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.integration.pojo.PortResult;
import com.jtzn.emergency.integration.port.CrossProvinceSharePort;
import com.jtzn.emergency.resource.entity.KnowledgeDoc;
import com.jtzn.emergency.resource.entity.KnowledgeVersion;
import com.jtzn.emergency.resource.entity.ResourceShareRecord;
import com.jtzn.emergency.resource.entity.ResourceShareRule;
import com.jtzn.emergency.resource.mapper.KnowledgeDocMapper;
import com.jtzn.emergency.resource.mapper.KnowledgeVersionMapper;
import com.jtzn.emergency.resource.mapper.ResourceShareRecordMapper;
import com.jtzn.emergency.resource.mapper.ResourceShareRuleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

    private final KnowledgeDocMapper docMapper;
    private final KnowledgeVersionMapper versionMapper;
    private final ResourceShareRuleMapper shareRuleMapper;
    private final ResourceShareRecordMapper shareRecordMapper;
    private final ResourceMaterialService materialService;
    private final AttachmentService attachmentService;
    private final ResourceSupport support;
    private final CrossProvinceSharePort crossProvinceSharePort;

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
        if (request.getDocId() == null) {
            request.setOrgId(support.currentOrgId());
            request.setOwnerName(support.userName());
            request.setVersion(StringUtils.hasText(request.getVersion()) ? request.getVersion() : "V1.0");
            request.setDocStatus("DRAFT");
            request.setDownloads(0);
            request.setDataSource("MANUAL");
            docMapper.insert(request);
            appendVersion(request, "首次建档", "DRAFT");
            return request.getDocId();
        }
        KnowledgeDoc entity = requireDoc(request.getDocId());
        if ("PENDING".equals(entity.getDocStatus())) {
            throw new ServiceException("待审核文献不能直接编辑，请等待审核完成");
        }
        // 白名单更新：只允许改内容字段，客户端不能覆盖 downloads/publishTime/dataSource 等系统字段
        String version = "PUBLISHED".equals(entity.getDocStatus())
                ? nextVersion(entity.getVersion()) : entity.getVersion();
        docMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<KnowledgeDoc>()
                .eq(KnowledgeDoc::getDocId, entity.getDocId())
                .set(KnowledgeDoc::getTitle, request.getTitle())
                .set(KnowledgeDoc::getCategory, request.getCategory())
                .set(KnowledgeDoc::getTags, request.getTags())
                .set(KnowledgeDoc::getSummary, request.getSummary())
                .set(KnowledgeDoc::getContent, request.getContent())
                .set(KnowledgeDoc::getDocStatus, "DRAFT")
                .set(KnowledgeDoc::getVersion, version)
                // 退回编辑必须显式清空审核痕迹与共享标记，否则重新提交后仍带旧审核人/旧共享状态
                .set(KnowledgeDoc::getReviewer, null)
                .set(KnowledgeDoc::getReviewNote, null)
                .set(KnowledgeDoc::getShared, 0));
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
        doc.setDocStatus("PENDING");
        docMapper.updateById(doc);
    }

    @Transactional(rollbackFor = Exception.class)
    public void auditDoc(Long docId, boolean approved, String remark, Boolean shared) {
        support.assertLocalWrite();
        KnowledgeDoc doc = requireDoc(docId);
        if (!"PENDING".equals(doc.getDocStatus())) {
            throw new ServiceException("该文献不在待审核状态");
        }
        doc.setReviewer(support.userName());
        doc.setReviewNote(remark);
        if (approved) {
            doc.setDocStatus("PUBLISHED");
            doc.setPublishTime(LocalDateTime.now(BUSINESS_ZONE));
            doc.setShared(Boolean.TRUE.equals(shared) ? 1 : 0);
        } else {
            doc.setDocStatus("REJECTED");
        }
        docMapper.updateById(doc);
        appendVersion(doc, approved ? "审核通过并发布" : "审核退回", doc.getDocStatus());
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteDoc(Long docId) {
        support.assertLocalWrite();
        requireDoc(docId);
        attachmentService.deleteByBiz(AttachmentBizType.KNOWLEDGE.name(), docId);
        versionMapper.delete(new LambdaQueryWrapper<KnowledgeVersion>()
                .eq(KnowledgeVersion::getDocId, docId));
        docMapper.deleteById(docId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void incrementDownload(Long docId) {
        KnowledgeDoc doc = docMapper.selectById(docId);
        if (doc == null || !support.readableOrgIds().contains(doc.getOrgId())) {
            throw new ServiceException("文献不存在");
        }
        doc.setDownloads((doc.getDownloads() == null ? 0 : doc.getDownloads()) + 1);
        docMapper.updateById(doc);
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
        return shareRecordMapper.selectList(new LambdaQueryWrapper<ResourceShareRecord>()
                .in(ResourceShareRecord::getOrgId, support.readableOrgIds())
                .orderByDesc(ResourceShareRecord::getCreateTime));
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
                csv.writeLine("资源名称", "分类", "规格型号", "数量", "单位", "存放位置", "负责人", "联系方式");
                for (Map<String, Object> row : rows) {
                    csv.writeLine(safe(row.get("materialName")), safe(row.get("categoryName")), safe(row.get("spec")),
                            String.valueOf(row.get("quantity")), safe(row.get("unit")), safe(row.get("location")),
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
            status = PortResult.SUCCESS.equals(result.result()) ? "SENT"
                    : PortResult.FAILED.equals(result.result()) ? "FAILED" : "PENDING";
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

    private String formatShareTextBody(List<Map<String, Object>> rows) {
        StringBuilder text = new StringBuilder("【应急资源信息共享】")
                .append(LocalDateTime.now(BUSINESS_ZONE).toLocalDate()).append(' ')
                .append(support.orgName(support.currentOrgId()))
                .append('\n');
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = rows.get(i);
            text.append(i + 1).append(". ").append(plain(row.get("materialName"))).append(' ')
                    .append(plain(row.get("spec"))).append("：").append(plain(row.get("quantity")))
                    .append(plain(row.get("unit"))).append("，存放于 ").append(plain(row.get("location")))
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
     * 共享范围摘要：写入台账前按列宽安全截断，超长时改为「…等共 N 项」。
     */
    private String shareScope(List<Map<String, Object>> rows) {
        String text = rows.stream()
                .map(row -> plain(row.get("materialName")) + " " + plain(row.get("quantity")) + plain(row.get("unit")))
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

    private String safe(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        String stripped = text.stripLeading();
        return (!stripped.isEmpty() && "=+-@＝＋－＠".indexOf(stripped.charAt(0)) >= 0) ? "'" + text : text;
    }
}
