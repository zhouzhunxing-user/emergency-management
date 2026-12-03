package com.jtzn.emergency.plan.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanBasisDoc;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.plan.entity.PlanVersion;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateMapper;
import com.jtzn.emergency.plan.mapper.PlanVersionMapper;
import com.jtzn.emergency.plan.pojo.PlanNode;
import com.jtzn.emergency.plan.pojo.PlanResourceRef;
import com.jtzn.emergency.plan.pojo.PlanStaffRule;
import com.jtzn.emergency.plan.pojo.PlanTask;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 应急预案：新增、修订、审核、发布、废止、版本、批量生成与匹配。
 */
@Service
@RequiredArgsConstructor
public class PlanDocService {

    private final PlanDocMapper planMapper;
    private final PlanVersionMapper versionMapper;
    private final PlanTemplateMapper templateMapper;
    private final PlanBasisDocService basisDocService;
    private final PlanTemplateService templateService;
    private final PlanSettingService settingService;
    private final PlanSupport support;

    /**
     * 批量生成请求。
     */
    public record BatchRequest(Long templateId, String region, List<String> roads, List<String> directions) {
    }

    public List<PlanDoc> list(String keyword, String category, String eventType, String level, String status) {
        String key = keyword == null ? "" : keyword.strip();
        List<PlanDoc> list = planMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                .in(PlanDoc::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(category), PlanDoc::getCategory, category)
                .eq(StringUtils.hasText(eventType), PlanDoc::getEventType, eventType)
                .eq(StringUtils.hasText(status), PlanDoc::getStatus, status)
                .orderByDesc(PlanDoc::getUpdateTime));
        return list.stream().filter(item -> key.isEmpty() || contains(item.getPlanName(), key)
                        || contains(item.getPlanCode(), key) || contains(item.getRoads(), key)
                        || contains(item.getKeywords(), key))
                .filter(item -> !StringUtils.hasText(level) || support.split(item.getLevels()).contains(level))
                .peek(item -> item.setOrgName(support.orgName(item.getOrgId())))
                .toList();
    }

    public PlanDoc detail(Long id) {
        PlanDoc doc = require(id);
        if (!support.readableOrgIds().contains(doc.getOrgId())) {
            throw new ServiceException("预案不存在或无权查看");
        }
        doc.setNodes(support.parseList(doc.getNodesJson(), PlanNode.class));
        doc.setTasks(support.parseList(doc.getTasksJson(), PlanTask.class));
        doc.setResources(support.parseList(doc.getResourcesJson(), PlanResourceRef.class));
        doc.setStaff(support.parseList(doc.getStaffJson(), PlanStaffRule.class));
        doc.setOrgName(support.orgName(doc.getOrgId()));
        List<Long> basisIds = support.split(doc.getBasisDocIds()).stream().map(this::parseId)
                .filter(Objects::nonNull).toList();
        List<PlanBasisDoc> docs = basisDocService.byIds(basisIds);
        doc.setBasisDocs(docs);
        doc.setVersions(versions(id));
        return doc;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(PlanDoc request) {
        support.assertLocalWrite();
        validate(request);
        fillJson(request);
        if (request.getPlanId() == null) {
            request.setOrgId(support.currentOrgId());
            request.setPlanCode(support.nextNoByMaxId("YA", maxPlanId()));
            request.setVersion(StringUtils.hasText(request.getVersion()) ? request.getVersion() : "V1.0");
            request.setStatus("DRAFT");
            request.setOwnerName(support.userName());
            request.setOwnerId(support.userId());
            request.setSource(StringUtils.hasText(request.getSource())
                    ? request.getSource()
                    : (request.getTemplateId() == null ? "MANUAL" : "TEMPLATE"));
            request.setDataSource(StringUtils.hasText(request.getDataSource()) ? request.getDataSource() : "MANUAL");
            planMapper.insert(request);
            if (request.getTemplateId() != null) {
                templateService.incrementUsage(request.getTemplateId());
            }
            writeVersion(request, "CREATE", "新建预案");
            return request.getPlanId();
        }
        PlanDoc entity = requireLocal(request.getPlanId());
        if ("ABOLISHED".equals(entity.getStatus())) {
            throw new ServiceException("已废止预案不能修改");
        }
        if ("PUBLISHED".equals(entity.getStatus())) {
            // 已发布预案修改时生成修订稿，原版本继续生效，审核发布后替换。
            request.setPlanId(null);
            request.setOrgId(entity.getOrgId());
            request.setPlanCode(entity.getPlanCode());
            request.setTemplateId(entity.getTemplateId());
            request.setRevisionOf(entity.getPlanId());
            request.setSource(entity.getSource());
            request.setDataSource("MANUAL");
            request.setOwnerId(entity.getOwnerId());
            request.setOwnerName(entity.getOwnerName());
            request.setVersion(nextVersion(entity.getVersion()));
            request.setStatus("DRAFT");
            request.setPublishBy(null);
            request.setPublishTime(null);
            request.setApprover(null);
            request.setApproveTime(null);
            request.setApproveRemark(null);
            planMapper.insert(request);
            writeVersion(request, "CREATE", "基于已发布版本 " + entity.getVersion() + " 创建修订稿");
            return request.getPlanId();
        }
        request.setOrgId(entity.getOrgId());
        request.setPlanCode(entity.getPlanCode());
        request.setTemplateId(entity.getTemplateId());
        request.setSource(entity.getSource());
        request.setDataSource(entity.getDataSource());
        request.setOwnerId(entity.getOwnerId());
        request.setOwnerName(entity.getOwnerName());
        request.setVersion(entity.getVersion());
        request.setStatus("DRAFT");
        planMapper.updateById(request);
        writeVersion(request, "UPDATE", "修改预案");
        return entity.getPlanId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void submit(Long id) {
        support.assertLocalWrite();
        PlanDoc doc = requireLocal(id);
        if (!"DRAFT".equals(doc.getStatus())) {
            throw new ServiceException("只有草稿可以提交审核");
        }
        if (support.parseList(doc.getNodesJson(), PlanNode.class).isEmpty()) {
            throw new ServiceException("请先补全处置流程节点");
        }
        doc.setStatus("PENDING");
        planMapper.updateById(doc);
        writeVersion(doc, "SUBMIT", "提交审核");
        support.notifyByPermission(doc.getOrgId(), "PLAN_SUBMIT", "plan:doc:approve", "PLAN_DOC", doc.getPlanId(),
                "/plan/library", "PLAN_SUBMIT:%d:%s".formatted(doc.getPlanId(), doc.getVersion()),
                support.vars("orgName", support.orgName(doc.getOrgId()), "planName", doc.getPlanName(),
                        "planNo", doc.getPlanCode(), "owner", doc.getOwnerName(), "version", doc.getVersion()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id, boolean approved, String remark) {
        support.assertLocalWrite();
        PlanDoc doc = requireLocal(id);
        if (!"PENDING".equals(doc.getStatus())) {
            throw new ServiceException("该预案不在待审核状态");
        }
        if (doc.getOwnerId() != null && Objects.equals(doc.getOwnerId(), support.userId())) {
            throw new ServiceException("不能审核本人编制的预案，请由其他审核人处理");
        }
        doc.setApprover(support.userName());
        doc.setApproveTime(LocalDateTime.now());
        doc.setApproveRemark(remark);
        if (approved) {
            doc.setStatus("TO_PUBLISH");
        } else {
            doc.setStatus("DRAFT");
        }
        planMapper.updateById(doc);
        writeVersion(doc, approved ? "APPROVE" : "REJECT", approved ? "审核通过，待发布" : "审核退回：" + safe(remark));
        support.notifyToUser(doc.getOrgId(), doc.getOwnerId(), "PLAN_APPROVE_RESULT", "PLAN_DOC", doc.getPlanId(),
                "/plan/library", "PLAN_APPROVE:%d:%s".formatted(doc.getPlanId(), doc.getVersion()),
                support.vars("orgName", support.orgName(doc.getOrgId()), "planName", doc.getPlanName(),
                        "planNo", doc.getPlanCode(), "version", doc.getVersion(),
                        "result", approved ? "审核通过，待发布" : "审核退回"));
    }

    @Transactional(rollbackFor = Exception.class)
    public void publish(Long id, LocalDate effectiveDate) {
        support.assertLocalWrite();
        PlanDoc doc = requireLocal(id);
        if (!"TO_PUBLISH".equals(doc.getStatus())) {
            throw new ServiceException("只有审核通过的预案可以发布");
        }
        LocalDate effective = effectiveDate == null ? LocalDate.now() : effectiveDate;
        int cycle = settingService.of(doc.getOrgId()).getReviewCycleMonths();
        if (doc.getRevisionOf() != null) {
            PlanDoc origin = planMapper.selectById(doc.getRevisionOf());
            if (origin != null && "PUBLISHED".equals(origin.getStatus())) {
                origin.setStatus("ABOLISHED");
                origin.setAbolishReason("修订版本 " + doc.getVersion() + " 已发布");
                origin.setExpireDate(effective);
                planMapper.updateById(origin);
                writeVersion(origin, "ABOLISH", "被修订版本 " + doc.getVersion() + " 替代");
            }
        }
        doc.setStatus("PUBLISHED");
        doc.setEffectiveDate(effective);
        doc.setReviewDueDate(effective.plusMonths(cycle));
        doc.setPublishBy(support.userName());
        doc.setPublishTime(LocalDateTime.now());
        planMapper.updateById(doc);
        writeVersion(doc, "PUBLISH", "发布生效，复审日期 " + doc.getReviewDueDate());
        support.notifyByPermission(doc.getOrgId(), "PLAN_PUBLISHED", "plan:doc:list", "PLAN_DOC", doc.getPlanId(),
                "/plan/library", "PLAN_PUBLISHED:%d:%s".formatted(doc.getPlanId(), doc.getVersion()),
                support.vars("orgName", support.orgName(doc.getOrgId()), "planName", doc.getPlanName(),
                        "planNo", doc.getPlanCode(), "version", doc.getVersion(),
                        "effectiveDate", effective.toString()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void abolish(Long id, String reason) {
        support.assertLocalWrite();
        PlanDoc doc = requireLocal(id);
        if (!"PUBLISHED".equals(doc.getStatus())) {
            throw new ServiceException("只有已发布预案可以废止");
        }
        if (!StringUtils.hasText(reason)) {
            throw new ServiceException("请填写废止原因");
        }
        doc.setStatus("ABOLISHED");
        doc.setAbolishReason(reason);
        planMapper.updateById(doc);
        writeVersion(doc, "ABOLISH", "废止：" + reason);
    }

    /**
     * 复审登记：重置复审到期日，闭环复审提醒。
     */
    @Transactional(rollbackFor = Exception.class)
    public void review(Long id, String remark) {
        support.assertLocalWrite();
        PlanDoc doc = requireLocal(id);
        if (!"PUBLISHED".equals(doc.getStatus())) {
            throw new ServiceException("只有已发布预案可以登记复审");
        }
        int cycle = settingService.of(doc.getOrgId()).getReviewCycleMonths();
        LocalDate today = LocalDate.now();
        doc.setLastReviewDate(today);
        doc.setReviewDueDate(today.plusMonths(cycle));
        planMapper.updateById(doc);
        writeVersion(doc, "REVIEW", "完成复审，下次复审日期 " + doc.getReviewDueDate()
                + (StringUtils.hasText(remark) ? "；" + remark : ""));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        support.assertLocalWrite();
        PlanDoc doc = requireLocal(id);
        if ("PUBLISHED".equals(doc.getStatus())) {
            throw new ServiceException("已发布预案不能删除，请先废止");
        }
        versionMapper.delete(new LambdaQueryWrapper<PlanVersion>()
                .eq(PlanVersion::getPlanId, id));
        planMapper.deleteById(id);
    }

    public List<PlanVersion> versions(Long id) {
        return versionMapper.selectList(new LambdaQueryWrapper<PlanVersion>()
                .eq(PlanVersion::getPlanId, id)
                .orderByDesc(PlanVersion::getVersionId));
    }

    /**
     * 基于模板半自动化生成预案初稿。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createFromTemplate(PlanDoc request) {
        if (request.getTemplateId() == null) {
            throw new ServiceException("请选择预案模板");
        }
        PlanTemplate template = templateMapper.selectById(request.getTemplateId());
        if (template == null || !Objects.equals(support.currentOrgId(), template.getOrgId())) {
            throw new ServiceException("模板不存在或不属于本机构");
        }
        if (!"PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("只能基于已发布模板生成预案");
        }
        PlanDoc doc = new PlanDoc();
        doc.setPlanName(StringUtils.hasText(request.getPlanName()) ? request.getPlanName()
                : template.getTemplateName().replace("模板", "预案"));
        doc.setCategory(template.getCategory());
        doc.setEventType(template.getEventType());
        doc.setLevels(template.getLevels());
        doc.setImpacts(template.getImpacts());
        doc.setImpactScope(template.getImpactScope());
        doc.setRoads(StringUtils.hasText(request.getRoads()) ? request.getRoads() : template.getRoads());
        doc.setDirection(StringUtils.hasText(request.getDirection()) ? request.getDirection() : template.getDirection());
        doc.setRegion(StringUtils.hasText(request.getRegion()) ? request.getRegion() : template.getRegion());
        doc.setEnvFactors(template.getEnvFactors());
        doc.setKeywords(template.getKeywords());
        doc.setDescription(StringUtils.hasText(request.getDescription()) ? request.getDescription()
                : template.getDescription());
        doc.setTemplateId(template.getTemplateId());
        doc.setBasisDocIds(request.getBasisDocIds());
        doc.setNodes(support.parseList(template.getNodesJson(), PlanNode.class));
        doc.setTasks(support.parseList(template.getTasksJson(), PlanTask.class));
        doc.setResources(support.parseList(template.getResourcesJson(), PlanResourceRef.class));
        doc.setStaff(support.parseList(template.getStaffJson(), PlanStaffRule.class));
        return save(doc);
    }

    /**
     * 按路段与方向组合批量生成草稿。
     */
    @Transactional(rollbackFor = Exception.class)
    public List<Long> batchGenerate(BatchRequest request) {
        support.assertLocalWrite();
        if (request.templateId() == null) {
            throw new ServiceException("请选择预案模板");
        }
        if (request.roads() == null || request.roads().isEmpty()) {
            throw new ServiceException("请至少填写一个路段");
        }
        List<String> directions = request.directions() == null || request.directions().isEmpty()
                ? List.of("双向") : request.directions();
        PlanTemplate template = templateMapper.selectById(request.templateId());
        if (template == null || !Objects.equals(support.currentOrgId(), template.getOrgId())) {
            throw new ServiceException("模板不存在或不属于本机构");
        }
        if (!"PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("只能基于已发布模板批量生成");
        }
        Set<String> exists = new LinkedHashSet<>();
        planMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                        .eq(PlanDoc::getOrgId, support.currentOrgId()))
                .forEach(item -> exists.add(item.getPlanName() + "|" + item.getRoads() + "|" + item.getDirection()));
        List<Long> ids = new ArrayList<>();
        for (String road : request.roads()) {
            if (!StringUtils.hasText(road)) {
                continue;
            }
            for (String direction : directions) {
                String name = template.getTemplateName().replace("模板", "预案")
                        + "（" + road.strip() + "·" + direction + "）";
                if (exists.contains(name + "|" + road.strip() + "|" + direction)) {
                    continue;
                }
                PlanDoc doc = new PlanDoc();
                doc.setPlanName(name);
                doc.setCategory(template.getCategory());
                doc.setEventType(template.getEventType());
                doc.setLevels(template.getLevels());
                doc.setImpacts(template.getImpacts());
                doc.setImpactScope("路段级");
                doc.setRoads(road.strip());
                doc.setDirection(direction);
                doc.setRegion(StringUtils.hasText(request.region()) ? request.region() : template.getRegion());
                doc.setEnvFactors(template.getEnvFactors());
                doc.setKeywords(template.getKeywords());
                doc.setDescription(template.getDescription());
                doc.setTemplateId(template.getTemplateId());
                doc.setNodes(support.parseList(template.getNodesJson(), PlanNode.class));
                doc.setTasks(support.parseList(template.getTasksJson(), PlanTask.class));
                doc.setResources(support.parseList(template.getResourcesJson(), PlanResourceRef.class));
                doc.setStaff(support.parseList(template.getStaffJson(), PlanStaffRule.class));
                doc.setSource("BATCH");
                ids.add(save(doc));
                exists.add(name + "|" + road.strip() + "|" + direction);
            }
        }
        if (ids.isEmpty()) {
            throw new ServiceException("所选组合均已存在对应预案，无需重复生成");
        }
        return ids;
    }

    /**
     * 按事件类别、级别、影响程度、路段与关键字查询已发布预案。
     */
    public List<Map<String, Object>> match(String category, String level, String impact, String road,
                                           String region, String keyword) {
        PlanEvent probe = new PlanEvent();
        probe.setOrgId(support.currentOrgId());
        probe.setCategory(category);
        probe.setLevel(level);
        probe.setImpactDegree(impact);
        probe.setRoad(road);
        probe.setRegion(region);
        probe.setTitle(keyword);
        return matchForEvent(probe);
    }

    /**
     * 按事件属性匹配已发布预案，返回按分值倒序的候选。
     */
    public List<Map<String, Object>> matchForEvent(PlanEvent event) {
        List<PlanDoc> published = planMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                .eq(PlanDoc::getOrgId, event.getOrgId())
                .eq(PlanDoc::getStatus, "PUBLISHED"));
        List<PlanDoc> sameType = published.stream()
                .filter(item -> Objects.equals(item.getEventType(), event.getCategory()))
                .toList();
        // 指定事件类别时只返回同类别预案，避免把无关预案当作匹配结果。
        List<PlanDoc> pool = StringUtils.hasText(event.getCategory()) ? sameType : published;
        List<Map<String, Object>> rows = new ArrayList<>();
        for (PlanDoc plan : pool) {
            int score = 0;
            if (Objects.equals(plan.getEventType(), event.getCategory())) {
                score += 40;
            }
            if (StringUtils.hasText(event.getLevel()) && support.split(plan.getLevels()).contains(event.getLevel())) {
                score += 20;
            }
            if (StringUtils.hasText(event.getImpactDegree())
                    && support.split(plan.getImpacts()).contains(event.getImpactDegree())) {
                score += 10;
            }
            if (StringUtils.hasText(event.getRoad()) && contains(plan.getRoads(), event.getRoad())) {
                score += 10;
            }
            if (StringUtils.hasText(event.getRegion()) && contains(plan.getRegion(), event.getRegion())) {
                score += 5;
            }
            long keywordHits = support.split(plan.getKeywords()).stream()
                    .filter(key -> contains(event.getTitle(), key) || contains(event.getDescription(), key)
                            || contains(event.getKeywords(), key))
                    .count();
            score += (int) Math.min(15, keywordHits * 3);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("plan", plan);
            row.put("score", score);
            rows.add(row);
        }
        rows.sort((a, b) -> Integer.compare((int) b.get("score"), (int) a.get("score")));
        return rows;
    }

    /**
     * 按模板找本单位已发布预案，供方案生成时优先使用预案内容。
     */
    public PlanDoc publishedByTemplate(Long orgId, Long templateId) {
        List<PlanDoc> list = planMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                .eq(PlanDoc::getOrgId, orgId)
                .eq(PlanDoc::getStatus, "PUBLISHED")
                .eq(PlanDoc::getTemplateId, templateId)
                .orderByDesc(PlanDoc::getPublishTime)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    public Map<String, Object> stats() {
        Set<Long> orgIds = support.readableOrgIds();
        List<PlanDoc> list = planMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                .in(PlanDoc::getOrgId, orgIds));
        LocalDate today = LocalDate.now();
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", list.size());
        stats.put("published", list.stream().filter(item -> "PUBLISHED".equals(item.getStatus())).count());
        stats.put("pending", list.stream().filter(item -> "PENDING".equals(item.getStatus())
                || "TO_PUBLISH".equals(item.getStatus())).count());
        stats.put("drafts", list.stream().filter(item -> "DRAFT".equals(item.getStatus())).count());
        stats.put("abolished", list.stream().filter(item -> "ABOLISHED".equals(item.getStatus())).count());
        stats.put("reviewDue", list.stream().filter(item -> "PUBLISHED".equals(item.getStatus())
                && item.getReviewDueDate() != null && !item.getReviewDueDate().isAfter(today.plusDays(30))).count());
        return stats;
    }

    public String exportCsv() {
        List<PlanDoc> list = list(null, null, null, null, null);
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("所属单位", "预案编号", "预案名称", "类型", "事件类别", "适用级别", "影响程度", "影响范围",
                    "适用路段", "版本", "状态", "生效日期", "复审日期", "编制人", "更新时间");
            for (PlanDoc item : list) {
                csv.writeLine(safe(item.getOrgName()), safe(item.getPlanCode()), safe(item.getPlanName()),
                        safe(item.getCategory()), safe(item.getEventType()), safe(item.getLevels()),
                        safe(item.getImpacts()), safe(item.getImpactScope()), safe(item.getRoads()),
                        safe(item.getVersion()), statusText(item.getStatus()),
                        item.getEffectiveDate() == null ? "" : item.getEffectiveDate().toString(),
                        item.getReviewDueDate() == null ? "" : item.getReviewDueDate().toString(),
                        safe(item.getOwnerName()),
                        item.getUpdateTime() == null ? "" : item.getUpdateTime().toString());
            }
        }
        return output.toString();
    }

    /**
     * 机构范围内发布的预案数量，供总览类页面使用。
     */
    public long publishedCount(Long orgId) {
        return planMapper.selectCount(new LambdaQueryWrapper<PlanDoc>()
                .eq(PlanDoc::getOrgId, orgId)
                .eq(PlanDoc::getStatus, "PUBLISHED"));
    }

    public PlanDoc require(Long id) {
        PlanDoc doc = planMapper.selectById(id);
        if (doc == null) {
            throw new ServiceException("预案不存在");
        }
        return doc;
    }

    public PlanDoc requireLocal(Long id) {
        PlanDoc doc = require(id);
        if (!Objects.equals(support.currentOrgId(), doc.getOrgId())) {
            throw new ServiceException("只能维护本机构的预案");
        }
        return doc;
    }

    private void validate(PlanDoc request) {
        if (!StringUtils.hasText(request.getPlanName())) {
            throw new ServiceException("预案名称不能为空");
        }
        if (!StringUtils.hasText(request.getCategory())) {
            throw new ServiceException("请选择预案类型");
        }
        if (!StringUtils.hasText(request.getEventType())) {
            throw new ServiceException("请选择事件类别");
        }
        if (support.split(request.getLevels()).isEmpty()) {
            throw new ServiceException("请选择适用事件级别");
        }
        if (support.split(request.getImpacts()).isEmpty()) {
            throw new ServiceException("请选择影响程度");
        }
        if (!StringUtils.hasText(request.getRoads()) || !StringUtils.hasText(request.getRegion())) {
            throw new ServiceException("请填写适用路段和管辖区域");
        }
        if (request.getNodes() == null || request.getNodes().isEmpty()) {
            throw new ServiceException("至少需要一个处置流程节点");
        }
        int index = 1;
        for (PlanNode node : request.getNodes()) {
            if (!StringUtils.hasText(node.getName())) {
                throw new ServiceException("处置流程节点名称不能为空");
            }
            node.setNo(index++);
        }
        boolean special = !"总体预案".equals(request.getCategory());
        if (special && (request.getResources() == null || request.getResources().isEmpty())) {
            throw new ServiceException("专项预案与现场处置方案至少需要一项联动物资");
        }
        if (request.getResources() != null) {
            for (PlanResourceRef ref : request.getResources()) {
                if (!StringUtils.hasText(ref.getName())) {
                    throw new ServiceException("联动物资名称不能为空");
                }
                if (ref.getQty() == null || ref.getQty().compareTo(BigDecimal.ZERO) <= 0) {
                    throw new ServiceException("联动物资数量需大于 0");
                }
            }
        }
    }

    private void fillJson(PlanDoc request) {
        request.setNodesJson(support.toJson(request.getNodes()));
        request.setTasksJson(support.toJson(request.getTasks()));
        request.setResourcesJson(support.toJson(request.getResources()));
        request.setStaffJson(support.toJson(request.getStaff()));
    }

    private void writeVersion(PlanDoc doc, String action, String note) {
        PlanVersion version = new PlanVersion();
        version.setOrgId(doc.getOrgId());
        version.setPlanId(doc.getPlanId());
        version.setVersion(doc.getVersion());
        version.setStatus(action);
        version.setOperator(support.userName());
        version.setChangeNote(note);
        version.setContentJson(support.toJson(snapshot(doc)));
        versionMapper.insert(version);
    }

    private Map<String, Object> snapshot(PlanDoc doc) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("planName", doc.getPlanName());
        map.put("levels", doc.getLevels());
        map.put("impacts", doc.getImpacts());
        map.put("roads", doc.getRoads());
        map.put("region", doc.getRegion());
        map.put("description", doc.getDescription());
        map.put("nodes", doc.getNodes() == null ? support.parseList(doc.getNodesJson(), PlanNode.class) : doc.getNodes());
        map.put("tasks", doc.getTasks() == null ? support.parseList(doc.getTasksJson(), PlanTask.class) : doc.getTasks());
        map.put("resources", doc.getResources() == null
                ? support.parseList(doc.getResourcesJson(), PlanResourceRef.class) : doc.getResources());
        map.put("staff", doc.getStaff() == null
                ? support.parseList(doc.getStaffJson(), PlanStaffRule.class) : doc.getStaff());
        return map;
    }

    private String nextVersion(String version) {
        if (!StringUtils.hasText(version) || !version.startsWith("V")) {
            return "V1.1";
        }
        String[] parts = version.substring(1).split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return "V%d.%d".formatted(major, minor + 1);
        } catch (NumberFormatException ex) {
            return "V1.1";
        }
    }

    private Long parseId(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Long maxPlanId() {
        List<PlanDoc> last = planMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                .orderByDesc(PlanDoc::getPlanId)
                .last("LIMIT 1"));
        return last.isEmpty() ? null : last.get(0).getPlanId();
    }

    private String statusText(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PENDING" -> "待审核";
            case "TO_PUBLISH" -> "待发布";
            case "PUBLISHED" -> "已发布";
            case "ABOLISHED" -> "已废止";
            default -> status;
        };
    }

    private boolean contains(String source, String key) {
        return source != null && key != null && source.contains(key);
    }

    private String safe(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
