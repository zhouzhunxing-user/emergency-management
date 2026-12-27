package com.jtzn.emergency.plan.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.common.approval.ApprovalCommand;
import com.jtzn.emergency.common.approval.ApprovalEngineService;
import com.jtzn.emergency.common.approval.ApprovalInstance;
import com.jtzn.emergency.common.approval.ApprovalPort;
import com.jtzn.emergency.common.approval.ApprovalStartCommand;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanBasisDoc;
import com.jtzn.emergency.plan.entity.PlanCase;
import com.jtzn.emergency.plan.entity.PlanDisposal;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanDrill;
import com.jtzn.emergency.plan.entity.PlanEvent;
import com.jtzn.emergency.plan.entity.PlanReview;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.plan.entity.PlanVersion;
import com.jtzn.emergency.plan.mapper.PlanCaseMapper;
import com.jtzn.emergency.plan.mapper.PlanDisposalMapper;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.plan.mapper.PlanDrillMapper;
import com.jtzn.emergency.plan.mapper.PlanEventMapper;
import com.jtzn.emergency.plan.mapper.PlanReviewMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateMapper;
import com.jtzn.emergency.plan.mapper.PlanVersionMapper;
import com.jtzn.emergency.plan.pojo.PlanNode;
import com.jtzn.emergency.plan.pojo.PlanResourceRef;
import com.jtzn.emergency.plan.pojo.PlanStaffRule;
import com.jtzn.emergency.plan.pojo.PlanTask;
import com.jtzn.emergency.plan.pojo.PlanVariable;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 应急预案：新增、修订、审核、发布、废止、版本、批量生成与匹配。
 */
@Service
@RequiredArgsConstructor
public class PlanDocService {

    /** 业务时区：统一按北京时间记录与判断 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final PlanDocMapper planMapper;
    private final PlanVersionMapper versionMapper;
    private final PlanTemplateMapper templateMapper;
    private final PlanEventMapper eventMapper;
    private final PlanDisposalMapper disposalMapper;
    private final PlanDrillMapper drillMapper;
    private final PlanCaseMapper caseMapper;
    private final PlanBasisDocService basisDocService;
    private final PlanTemplateService templateService;
    private final PlanSettingService settingService;
    private final PlanSupport support;
    private final com.jtzn.emergency.system.mapper.SysOrgMapper orgMapper;
    private final PlanReviewMapper reviewMapper;
    private final ApprovalPort approvalPort;

    @Autowired(required = false)
    private ApprovalEngineService approvalEngineService;

    @Autowired(required = false)
    private PlanTemplateApplyService applyService;

    @Autowired(required = false)
    private com.jtzn.emergency.system.log.OperationLogRecorder operationLogRecorder;

    void setOperationLogRecorder(com.jtzn.emergency.system.log.OperationLogRecorder operationLogRecorder) {
        this.operationLogRecorder = operationLogRecorder;
    }

    void setApplyService(PlanTemplateApplyService applyService) {
        this.applyService = applyService;
    }

    /**
     * 批量生成请求。
     */
    public record BatchRequest(Long templateId, String region, List<String> roads, List<String> directions) {
    }

    public List<PlanDoc> list(String keyword, String category, String eventType, String level, String status) {
        return list(keyword, category, eventType, level, status, false);
    }

    public List<PlanDoc> list(String keyword, String category, String eventType, String level,
                              String status, Boolean reviewDueOnly) {
        String key = keyword == null ? "" : keyword.strip();
        List<PlanDoc> list = planMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                .in(PlanDoc::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(category), PlanDoc::getCategory, category)
                .eq(StringUtils.hasText(eventType), PlanDoc::getEventType, eventType)
                .eq(StringUtils.hasText(status), PlanDoc::getStatus, status)
                .orderByDesc(PlanDoc::getUpdateTime));
        LocalDate dueThreshold = LocalDate.now(BUSINESS_ZONE).plusDays(30);
        List<PlanDoc> filtered = list.stream().filter(item -> key.isEmpty() || contains(item.getPlanName(), key)
                        || contains(item.getPlanCode(), key) || contains(item.getRoads(), key)
                        || contains(item.getKeywords(), key))
                .filter(item -> !StringUtils.hasText(level) || support.split(item.getLevels()).contains(level))
                .filter(item -> !Boolean.TRUE.equals(reviewDueOnly)
                        || ("PUBLISHED".equals(item.getStatus()) && item.getReviewDueDate() != null
                        && !item.getReviewDueDate().isAfter(dueThreshold)))
                .toList();
        Map<Long, String> orgNames = support.orgNames(filtered.stream()
                .map(PlanDoc::getOrgId).filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
        filtered.forEach(item -> item.setOrgName(orgNames.get(item.getOrgId())));
        return filtered;
    }

    public PlanDoc detail(Long id) {
        PlanDoc doc = requireReadable(id);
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
        doc.setGuidances(guidances(id));
        return doc;
    }

    /**
     * 查询预案的上级指导意见（只读）。
     *
     * @param planId 预案ID
     * @return 指导意见列表，按时间正序
     */
    public List<PlanReview> guidances(Long planId) {
        if (planId == null) {
            return List.of();
        }
        requireReadable(planId);
        return reviewMapper.selectList(new LambdaQueryWrapper<PlanReview>()
                .eq(PlanReview::getPlanId, planId)
                .eq(PlanReview::getReviewType, "GUIDANCE")
                .orderByAsc(PlanReview::getCreateTime)
                .orderByAsc(PlanReview::getReviewId));
    }

    /**
     * 上级对下级预案下发指导意见。
     * <p>
     * 严守「本级只审批本级」红线：仅允许在含下级视角、对可读的下级预案下发意见，
     * <b>绝不修改下级预案的任何主数据字段（含 status）</b>，只写指导意见记录并站内信通知下级。
     *
     * @param planId  预案ID
     * @param comment 指导意见，1~1000 字
     * @return 指导意见记录ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long guidance(Long planId, String comment) {
        if (planId == null) {
            throw new ServiceException("请选择预案");
        }
        if (!StringUtils.hasText(comment)) {
            throw new ServiceException("请填写指导意见");
        }
        String text = comment.strip();
        if (text.length() > 1000) {
            throw new ServiceException("指导意见不能超过 1000 字");
        }
        if (!support.includeChildren()) {
            throw new ServiceException("请切换到含下级视角后再下发指导意见");
        }
        PlanDoc doc = planMapper.selectById(planId);
        if (doc == null || !support.readableOrgIds().contains(doc.getOrgId())) {
            throw new ServiceException("预案不存在或不在当前范围");
        }
        if (Objects.equals(doc.getOrgId(), support.currentOrgId())) {
            throw new ServiceException("本级预案请使用审核流程，指导意见仅用于下级预案");
        }
        if (!support.hasPermission("plan:doc:approve")) {
            throw new org.springframework.security.access.AccessDeniedException("当前账号没有下发指导意见的权限");
        }
        PlanReview review = new PlanReview();
        // 归属下级机构：下级按本级范围即可读到，上级在含下级视角也能看到
        review.setOrgId(doc.getOrgId());
        review.setPlanId(planId);
        review.setReviewType("GUIDANCE");
        review.setSuperiorOrgId(support.currentOrgId());
        review.setSuperiorOrgName(support.orgName(support.currentOrgId()));
        review.setReviewerName(support.userName());
        // expert_name 为历史 NOT NULL 列，指导意见沿用该列存指导人姓名
        review.setExpertName(support.userName());
        review.setExpertField("上级指导");
        review.setOpinion(text);
        review.setReviewDate(LocalDate.now(BUSINESS_ZONE));
        reviewMapper.insert(review);
        notifyGuidance(doc, review, text);
        // 注意：此处刻意不触碰 doc 的任何字段，下级预案状态保持原样
        return review.getReviewId();
    }

    /**
     * 指导意见站内信直达下级编制/管理人员。
     *
     * @param doc    下级预案
     * @param review 指导意见
     * @param text   意见正文
     */
    private void notifyGuidance(PlanDoc doc, PlanReview review, String text) {
        Map<String, String> vars = support.vars("orgName", support.orgName(doc.getOrgId()),
                "superiorOrgName", review.getSuperiorOrgName(), "planName", doc.getPlanName(),
                "planNo", doc.getPlanCode(), "comment", text);
        String path = "/plan/library?planId=" + doc.getPlanId();
        String dedup = "PLAN_GUIDANCE:" + doc.getPlanId() + ":" + review.getReviewId();
        // 编制人员与预案管理人都要收到：先合并两个权限码的接收人再去重投递，
        // 同时具备两个权限的用户只会收到 1 条，绝不重复刷屏
        support.notifyByPermissions(doc.getOrgId(), "PLAN_GUIDANCE",
                List.of("plan:doc:edit", "plan:doc:create"),
                "PLAN_DOC", doc.getPlanId(), path, dedup, vars);
    }

    /**
     * 安全加载可读预案详情；若历史预案不存在或已删除返回 null，供回溯比对容错。
     */
    public PlanDoc findDetailOrNull(Long id) {
        if (id == null) {
            return null;
        }
        PlanDoc doc = planMapper.selectById(id);
        if (doc == null || !support.readableOrgIds().contains(doc.getOrgId())) {
            return null;
        }
        doc.setNodes(support.parseList(doc.getNodesJson(), PlanNode.class));
        doc.setTasks(support.parseList(doc.getTasksJson(), PlanTask.class));
        doc.setResources(support.parseList(doc.getResourcesJson(), PlanResourceRef.class));
        doc.setStaff(support.parseList(doc.getStaffJson(), PlanStaffRule.class));
        doc.setOrgName(support.orgName(doc.getOrgId()));
        return doc;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(PlanDoc request) {
        support.assertLocalWrite();
        validateDraft(request);
        fillJson(request);
        if (request.getPlanId() == null) {
            // P-12：新建预案一律不允许携带 revisionOf，杜绝伪造修订关系跨机构废止
            request.setRevisionOf(null);
            request.setOrgId(support.currentOrgId());
            // 统一号段发号：原子递增，无需再锁机构行，删除历史单据也不会重号
            request.setPlanCode(support.nextNo("YA"));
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
        if ("PENDING".equals(entity.getStatus()) || "TO_PUBLISH".equals(entity.getStatus())) {
            throw new ServiceException("待审核或待发布预案不能直接编辑，请先撤回提交后再修改");
        }
        if ("PUBLISHED".equals(entity.getStatus())) {
            long inFlight = planMapper.selectCount(new LambdaQueryWrapper<PlanDoc>()
                    .eq(PlanDoc::getOrgId, entity.getOrgId())
                    .eq(PlanDoc::getRevisionOf, entity.getPlanId())
                    .in(PlanDoc::getStatus, List.of("DRAFT", "PENDING", "TO_PUBLISH")));
            if (inFlight > 0) {
                throw new ServiceException("该已发布预案已有在途修订稿，请直接维护现有修订稿后再提交");
            }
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
        // P-12：草稿只允许改内容，修订关系沿用服务端值；显式 set 保证清空字段能落库
        request.setRevisionOf(entity.getRevisionOf());
        request.setOrgId(entity.getOrgId());
        request.setPlanCode(entity.getPlanCode());
        request.setTemplateId(entity.getTemplateId());
        request.setSource(entity.getSource());
        request.setDataSource(entity.getDataSource());
        request.setOwnerId(entity.getOwnerId());
        request.setOwnerName(entity.getOwnerName());
        request.setVersion(entity.getVersion());
        request.setStatus("DRAFT");
        LambdaUpdateWrapper<PlanDoc> update = new LambdaUpdateWrapper<PlanDoc>()
                .eq(PlanDoc::getPlanId, entity.getPlanId())
                .set(PlanDoc::getPlanName, request.getPlanName())
                .set(PlanDoc::getCategory, request.getCategory())
                .set(PlanDoc::getEventType, request.getEventType())
                .set(PlanDoc::getLevels, request.getLevels())
                .set(PlanDoc::getImpacts, request.getImpacts())
                .set(PlanDoc::getImpactScope, request.getImpactScope())
                .set(PlanDoc::getRoads, request.getRoads())
                .set(PlanDoc::getDirection, request.getDirection())
                .set(PlanDoc::getRegion, request.getRegion())
                .set(PlanDoc::getEnvFactors, request.getEnvFactors())
                .set(PlanDoc::getKeywords, request.getKeywords())
                .set(PlanDoc::getDescription, request.getDescription())
                .set(PlanDoc::getBasisDocIds, request.getBasisDocIds())
                .set(PlanDoc::getNodesJson, request.getNodesJson())
                .set(PlanDoc::getTasksJson, request.getTasksJson())
                .set(PlanDoc::getResourcesJson, request.getResourcesJson())
                .set(PlanDoc::getStaffJson, request.getStaffJson());
        planMapper.update(null, update);
        writeVersion(request, "UPDATE", "修改预案");
        return entity.getPlanId();
    }

    /**
     * 基于演练评估发现的问题，从原已发布预案发起一份草稿修订稿。
     *
     * @param planId    原已发布预案ID
     * @param drillName 演练名称
     * @param issues    演练发现的问题摘要
     * @return 新生成的修订稿预案ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createRevisionFromDrill(Long planId, String drillName, String issues) {
        support.assertLocalWrite();
        PlanDoc entity = requireLocal(planId);
        if (!"PUBLISHED".equals(entity.getStatus())) {
            throw new ServiceException("仅已发布的预案可发起演练改进修订");
        }
        long inFlight = planMapper.selectCount(new LambdaQueryWrapper<PlanDoc>()
                .eq(PlanDoc::getOrgId, entity.getOrgId())
                .eq(PlanDoc::getRevisionOf, entity.getPlanId())
                .in(PlanDoc::getStatus, List.of("DRAFT", "PENDING", "TO_PUBLISH")));
        if (inFlight > 0) {
            throw new ServiceException("该已发布预案已有在途修订稿，请直接维护现有修订稿后再提交");
        }
        PlanDoc revision = new PlanDoc();
        revision.setOrgId(entity.getOrgId());
        revision.setPlanCode(entity.getPlanCode());
        revision.setPlanName(entity.getPlanName());
        revision.setCategory(entity.getCategory());
        revision.setEventType(entity.getEventType());
        revision.setLevels(entity.getLevels());
        revision.setImpacts(entity.getImpacts());
        revision.setImpactScope(entity.getImpactScope());
        revision.setRoads(entity.getRoads());
        revision.setDirection(entity.getDirection());
        revision.setRegion(entity.getRegion());
        revision.setEnvFactors(entity.getEnvFactors());
        revision.setKeywords(entity.getKeywords());
        revision.setTemplateId(entity.getTemplateId());
        revision.setRevisionOf(entity.getPlanId());
        revision.setBasisDocIds(entity.getBasisDocIds());
        revision.setVersion(nextVersion(entity.getVersion()));
        revision.setStatus("DRAFT");
        revision.setOwnerId(entity.getOwnerId());
        revision.setOwnerName(entity.getOwnerName());
        revision.setDescription(entity.getDescription());
        revision.setNodesJson(entity.getNodesJson());
        revision.setTasksJson(entity.getTasksJson());
        revision.setResourcesJson(entity.getResourcesJson());
        revision.setStaffJson(entity.getStaffJson());
        revision.setSource(entity.getSource());
        revision.setDataSource("MANUAL");
        planMapper.insert(revision);
        String issuePart = StringUtils.hasText(issues) ? "：" + issues.strip() : "";
        String changeNote = "来源于演练【" + (drillName == null ? "" : drillName.strip()) + "】评估改进修订" + issuePart;
        if (changeNote.length() > 500) {
            changeNote = changeNote.substring(0, 497) + "...";
        }
        writeVersion(revision, "CREATE", changeNote);
        return revision.getPlanId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void submit(Long id) {
        support.assertLocalWrite();
        PlanDoc doc = requireLocal(id);
        if (!"DRAFT".equals(doc.getStatus())) {
            throw new ServiceException("只有草稿可以提交审核");
        }
        validateForSubmit(doc);
        int updated = planMapper.update(null, new LambdaUpdateWrapper<PlanDoc>()
                .eq(PlanDoc::getPlanId, id)
                .eq(PlanDoc::getStatus, "DRAFT")
                .set(PlanDoc::getStatus, "PENDING"));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        doc.setStatus("PENDING");
        writeVersion(doc, "SUBMIT", "提交审核");
        if (approvalEngineService != null) {
            ApprovalInstance inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                    .orgId(doc.getOrgId())
                    .bizType("PLAN_DOC")
                    .bizId(doc.getPlanId())
                    .bizNo(doc.getPlanCode())
                    .bizTitle(doc.getPlanName())
                    .applicantId(support.userId())
                    .applicantName(support.userName())
                    .fromStatus("DRAFT")
                    .routePath("/plan/library?planId=" + doc.getPlanId())
                    .remark("提交审核")
                    .build());
            if (ApprovalEngineService.STATUS_PENDING.equals(inst.getStatus())) {
                support.notifyByPermission(doc.getOrgId(), "PLAN_SUBMIT", "plan:doc:approve", "PLAN_DOC", doc.getPlanId(),
                        "/plan/library", "PLAN_SUBMIT:%d:%s:%d".formatted(doc.getPlanId(), doc.getVersion(), System.currentTimeMillis()),
                        support.vars("orgName", support.orgName(doc.getOrgId()), "planName", doc.getPlanName(),
                                "planNo", doc.getPlanCode(), "owner", doc.getOwnerName(), "version", doc.getVersion()));
            }
        } else {
            writeApproval(doc, "SUBMIT", "DRAFT", "PENDING", null);
            support.notifyByPermission(doc.getOrgId(), "PLAN_SUBMIT", "plan:doc:approve", "PLAN_DOC", doc.getPlanId(),
                    "/plan/library", "PLAN_SUBMIT:%d:%s:%d".formatted(doc.getPlanId(), doc.getVersion(), System.currentTimeMillis()),
                    support.vars("orgName", support.orgName(doc.getOrgId()), "planName", doc.getPlanName(),
                            "planNo", doc.getPlanCode(), "owner", doc.getOwnerName(), "version", doc.getVersion()));
        }
    }

    /**
     * 撤回提交：将待审核或待发布预案退回草稿，清空旧审核字段并留痕。
     */
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long id) {
        support.assertLocalWrite();
        PlanDoc doc = requireLocal(id);
        if (!"PENDING".equals(doc.getStatus()) && !"TO_PUBLISH".equals(doc.getStatus())) {
            throw new ServiceException("仅待审核或待发布预案可撤回提交");
        }
        int updated = planMapper.update(null, new LambdaUpdateWrapper<PlanDoc>()
                .eq(PlanDoc::getPlanId, id)
                .in(PlanDoc::getStatus, List.of("PENDING", "TO_PUBLISH"))
                .set(PlanDoc::getStatus, "DRAFT")
                .set(PlanDoc::getApprover, null)
                .set(PlanDoc::getApproveTime, null)
                .set(PlanDoc::getApproveRemark, null));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        String previousStatus = doc.getStatus();
        doc.setStatus("DRAFT");
        doc.setApprover(null);
        doc.setApproveTime(null);
        doc.setApproveRemark(null);
        writeVersion(doc, "WITHDRAW", "撤回提交，退回草稿重新编辑");
        if (approvalEngineService != null) {
            approvalEngineService.cancelByBiz("PLAN_DOC", id, "撤回提交");
        } else {
            writeApproval(doc, "WITHDRAW", previousStatus, "DRAFT", null);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id, boolean approved, String remark) {
        approve(id, approved, remark, false, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void approve(Long id, boolean approved, String remark, boolean publishNow, LocalDate effectiveDate) {
        support.assertLocalWrite();
        if (approved && publishNow && !support.hasPermission("plan:doc:publish")) {
            throw new org.springframework.security.access.AccessDeniedException("当前账号没有发布预案权限");
        }
        PlanDoc doc = requireLocal(id);
        if (!"PENDING".equals(doc.getStatus())) {
            throw new ServiceException("该预案不在待审核状态");
        }
        ApprovalInstance handled = approvalEngineService == null ? null : (approved
                ? approvalEngineService.approveByBiz("PLAN_DOC", id, remark)
                : approvalEngineService.rejectByBiz("PLAN_DOC", id, remark));
        if (handled != null) {
            if (approved && publishNow && ApprovalEngineService.STATUS_APPROVED.equals(handled.getStatus())) {
                publish(id, effectiveDate);
            }
            return;
        }
        // 兼容升级前存量待审预案
        doc.setApprover(support.userName());
        doc.setApproveTime(LocalDateTime.now(BUSINESS_ZONE));
        doc.setApproveRemark(remark);
        String targetStatus = approved ? "TO_PUBLISH" : "DRAFT";
        int updated = planMapper.update(null, new LambdaUpdateWrapper<PlanDoc>()
                .eq(PlanDoc::getPlanId, id)
                .eq(PlanDoc::getStatus, "PENDING")
                .set(PlanDoc::getStatus, targetStatus)
                .set(PlanDoc::getApprover, doc.getApprover())
                .set(PlanDoc::getApproveTime, doc.getApproveTime())
                .set(PlanDoc::getApproveRemark, doc.getApproveRemark()));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        doc.setStatus(targetStatus);
        writeVersion(doc, approved ? "APPROVE" : "REJECT", approved ? "审核通过，待发布" : "审核退回：" + safe(remark));
        writeApproval(doc, approved ? "APPROVE" : "REJECT", "PENDING", targetStatus, remark);
        if (approved && publishNow) {
            publish(id, effectiveDate);
            return;
        }
        support.notifyToUser(doc.getOrgId(), doc.getOwnerId(), "PLAN_APPROVE_RESULT", "PLAN_DOC", doc.getPlanId(),
                "/plan/library", "PLAN_APPROVE:%d:%s:%d".formatted(doc.getPlanId(), doc.getVersion(), System.currentTimeMillis()),
                support.vars("orgName", support.orgName(doc.getOrgId()), "planName", doc.getPlanName(),
                        "planNo", doc.getPlanCode(), "version", doc.getVersion(),
                        "result", approved ? "审核通过，待发布" : "审核退回"));
    }

    /** 统一审批引擎回调：预案审批通过/退回/撤回。 */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalDecision(Long orgId, Long planId, String action, String operatorName, String remark) {
        PlanDoc doc = planMapper.selectById(planId);
        if (doc == null || !Objects.equals(doc.getOrgId(), orgId) || !"PENDING".equals(doc.getStatus())) {
            return;
        }
        boolean approved = "APPROVE".equals(action);
        boolean withdrawn = "WITHDRAW".equals(action);
        String targetStatus = approved ? "TO_PUBLISH" : "DRAFT";
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        int updated = planMapper.update(null, new LambdaUpdateWrapper<PlanDoc>()
                .eq(PlanDoc::getPlanId, planId)
                .eq(PlanDoc::getStatus, "PENDING")
                .set(PlanDoc::getStatus, targetStatus)
                .set(PlanDoc::getApprover, withdrawn ? null : operatorName)
                .set(PlanDoc::getApproveTime, withdrawn ? null : now)
                .set(PlanDoc::getApproveRemark, withdrawn ? null : remark));
        if (updated != 1) {
            return;
        }
        doc.setStatus(targetStatus);
        doc.setApprover(withdrawn ? null : operatorName);
        doc.setApproveTime(withdrawn ? null : now);
        doc.setApproveRemark(withdrawn ? null : remark);
        if (withdrawn) {
            writeVersion(doc, "WITHDRAW", "撤回提交，退回草稿重新编辑");
            return;
        }
        writeVersion(doc, approved ? "APPROVE" : "REJECT", approved ? "审核通过，待发布" : "审核退回：" + safe(remark));
        support.notifyToUser(doc.getOrgId(), doc.getOwnerId(), "PLAN_APPROVE_RESULT", "PLAN_DOC", doc.getPlanId(),
                "/plan/library", "PLAN_APPROVE:%d:%s:%d".formatted(doc.getPlanId(), doc.getVersion(), System.currentTimeMillis()),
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
        LocalDate effective = effectiveDate == null ? LocalDate.now(BUSINESS_ZONE) : effectiveDate;
        int cycle = settingService.of(doc.getOrgId()).getReviewCycleMonths();
        doc.setStatus("PUBLISHED");
        doc.setEffectiveDate(effective);
        doc.setReviewDueDate(effective.plusMonths(cycle));
        doc.setPublishBy(support.userName());
        doc.setPublishTime(LocalDateTime.now(BUSINESS_ZONE));
        // 先条件更新自身，成功后再废止原版本，避免并发下两边都成功/都不成功
        int updated = planMapper.update(null, new LambdaUpdateWrapper<PlanDoc>()
                .eq(PlanDoc::getPlanId, id)
                .eq(PlanDoc::getStatus, "TO_PUBLISH")
                .set(PlanDoc::getStatus, doc.getStatus())
                .set(PlanDoc::getEffectiveDate, doc.getEffectiveDate())
                .set(PlanDoc::getReviewDueDate, doc.getReviewDueDate())
                .set(PlanDoc::getPublishBy, doc.getPublishBy())
                .set(PlanDoc::getPublishTime, doc.getPublishTime()));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
        if (doc.getRevisionOf() != null) {
            PlanDoc origin = planMapper.selectById(doc.getRevisionOf());
            if (origin == null || !Objects.equals(doc.getOrgId(), origin.getOrgId())) {
                throw new ServiceException("修订来源预案不属于本机构");
            }
            int abolished = planMapper.update(null, new LambdaUpdateWrapper<PlanDoc>()
                    .eq(PlanDoc::getPlanId, origin.getPlanId())
                    .eq(PlanDoc::getStatus, "PUBLISHED")
                    .set(PlanDoc::getStatus, "ABOLISHED")
                    .set(PlanDoc::getAbolishReason, "修订版本 " + doc.getVersion() + " 已发布")
                    .set(PlanDoc::getExpireDate, effective));
            if (abolished > 0) {
                origin.setStatus("ABOLISHED");
                origin.setAbolishReason("修订版本 " + doc.getVersion() + " 已发布");
                origin.setExpireDate(effective);
                writeVersion(origin, "ABOLISH", "被修订版本 " + doc.getVersion() + " 替代");
            }
        }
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
        int updated = planMapper.update(null, new LambdaUpdateWrapper<PlanDoc>()
                .eq(PlanDoc::getPlanId, id)
                .eq(PlanDoc::getStatus, "PUBLISHED")
                .set(PlanDoc::getStatus, "ABOLISHED")
                .set(PlanDoc::getAbolishReason, reason));
        if (updated == 0) {
            throw new ServiceException("单据状态已变更，请刷新后重试");
        }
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
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        doc.setLastReviewDate(today);
        doc.setReviewDueDate(today.plusMonths(cycle));
        planMapper.updateById(doc);
        writeVersion(doc, "REVIEW", "完成复审，下次复审日期 " + doc.getReviewDueDate()
                + (StringUtils.hasText(remark) ? "；" + remark : ""));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        delete(id, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, String reason) {
        support.assertLocalWrite();
        PlanDoc doc = requireLocal(id);
        if (!"DRAFT".equals(doc.getStatus())) {
            throw new ServiceException("仅草稿预案可删除，已发布预案请先废止，历史已废止预案需保留备查");
        }
        long refs = eventMapper.selectCount(new LambdaQueryWrapper<PlanEvent>().eq(PlanEvent::getLinkedPlanId, id))
                + disposalMapper.selectCount(new LambdaQueryWrapper<PlanDisposal>().eq(PlanDisposal::getPlanId, id))
                + drillMapper.selectCount(new LambdaQueryWrapper<PlanDrill>().eq(PlanDrill::getPlanId, id))
                + caseMapper.selectCount(new LambdaQueryWrapper<PlanCase>().eq(PlanCase::getPlanId, id))
                + planMapper.selectCount(new LambdaQueryWrapper<PlanDoc>().eq(PlanDoc::getRevisionOf, id));
        if (refs > 0) {
            throw new ServiceException("该预案已被事件、处置方案、演练或案例引用，不能删除");
        }
        String reasonText = StringUtils.hasText(reason) ? reason.strip() : "未填写";
        if (operationLogRecorder != null) {
            operationLogRecorder.record("应急预案", "删除", "应急预案", String.valueOf(id),
                    "删除预案 [" + doc.getPlanCode() + "] " + doc.getPlanName() + "，原因：" + reasonText + "（已核查无关联引用）");
        }
        versionMapper.delete(new LambdaQueryWrapper<PlanVersion>()
                .eq(PlanVersion::getPlanId, id));
        planMapper.deleteById(id);
    }

    public List<PlanVersion> versions(Long id) {
        requireReadable(id);
        return versionMapper.selectList(new LambdaQueryWrapper<PlanVersion>()
                .eq(PlanVersion::getPlanId, id)
                .orderByDesc(PlanVersion::getVersionId));
    }

    /**
     * 基于本机构已发布且已取得有效使用授权的模板半自动化生成预案初稿（并替换模板变量）。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createFromTemplate(PlanDoc request) {
        support.assertLocalWrite();
        if (request.getTemplateId() == null) {
            throw new ServiceException("请选择预案模板");
        }
        PlanTemplate template = templateMapper.selectById(request.getTemplateId());
        if (template == null || !support.isTemplateVisibleTo(template, support.currentOrgId())) {
            throw new ServiceException("模板不存在或无权使用");
        }
        if (!"PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("只能基于已发布模板生成预案");
        }
        String roads = StringUtils.hasText(request.getRoads()) ? request.getRoads().strip() : template.getRoads();
        String direction = StringUtils.hasText(request.getDirection()) ? request.getDirection().strip() : template.getDirection();
        String region = StringUtils.hasText(request.getRegion()) ? request.getRegion().strip() : template.getRegion();
        String planName = StringUtils.hasText(request.getPlanName()) ? request.getPlanName().strip()
                : template.getTemplateName().replace("模板", "预案");
        Map<String, String> vars = buildTemplateVars(template, planName, roads, direction, region);
        if (request.getVariableValues() != null && !request.getVariableValues().isEmpty()) {
            request.getVariableValues().forEach((k, v) -> {
                if (StringUtils.hasText(k) && v != null) {
                    vars.put(k.strip(), v.strip());
                }
            });
        }

        PlanDoc doc = new PlanDoc();
        doc.setPlanName(applyVars(planName, vars));
        doc.setCategory(template.getCategory());
        doc.setEventType(template.getEventType());
        doc.setLevels(template.getLevels());
        doc.setImpacts(template.getImpacts());
        doc.setImpactScope(template.getImpactScope());
        doc.setRoads(applyVars(roads, vars));
        doc.setDirection(applyVars(direction, vars));
        doc.setRegion(applyVars(region, vars));
        doc.setEnvFactors(template.getEnvFactors());
        doc.setKeywords(applyVars(template.getKeywords(), vars));
        doc.setDescription(applyVars(StringUtils.hasText(request.getDescription()) ? request.getDescription()
                : template.getDescription(), vars));
        doc.setTemplateId(template.getTemplateId());
        doc.setBasisDocIds(request.getBasisDocIds());
        doc.setNodes(applyVarsToNodes(support.parseList(template.getNodesJson(), PlanNode.class), vars));
        doc.setTasks(applyVarsToTasks(support.parseList(template.getTasksJson(), PlanTask.class), vars));
        List<PlanResourceRef> refs = applyVarsToResources(
                support.parseList(template.getResourcesJson(), PlanResourceRef.class), vars);
        List<PlanStaffRule> rules = applyVarsToStaff(
                support.parseList(template.getStaffJson(), PlanStaffRule.class), vars);
        doc.setResources(refs);
        doc.setStaff(rules);
        return save(doc);
    }

    /**
     * 按路段与方向组合批量生成草稿（仅限本机构已发布且已取得有效使用授权的模板，并替换模板变量）。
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
        if (template == null || !support.isTemplateVisibleTo(template, support.currentOrgId())) {
            throw new ServiceException("模板不存在或无权使用");
        }
        if (!"PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("只能基于已发布模板批量生成");
        }
        Set<String> exists = new LinkedHashSet<>();
        // 已废止预案不参与查重，否则废止后无法重新生成同名预案
        planMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                        .eq(PlanDoc::getOrgId, support.currentOrgId())
                        .ne(PlanDoc::getStatus, "ABOLISHED"))
                .forEach(item -> exists.add(item.getPlanName() + "|" + item.getRoads() + "|" + item.getDirection()));
        List<Long> ids = new ArrayList<>();
        for (String road : request.roads()) {
            if (!StringUtils.hasText(road)) {
                continue;
            }
            String cleanRoad = road.strip();
            for (String direction : directions) {
                String name = template.getTemplateName().replace("模板", "预案")
                        + "（" + cleanRoad + "·" + direction + "）";
                String region = StringUtils.hasText(request.region()) ? request.region().strip() : template.getRegion();
                Map<String, String> vars = buildTemplateVars(template, name, cleanRoad, direction, region);
                // 按变量替换后的最终名称查重，避免占位符导致同名漏判
                String finalName = applyVars(name, vars);
                if (exists.contains(finalName + "|" + cleanRoad + "|" + direction)) {
                    continue;
                }
                PlanDoc doc = new PlanDoc();
                doc.setPlanName(finalName);
                doc.setCategory(template.getCategory());
                doc.setEventType(template.getEventType());
                doc.setLevels(template.getLevels());
                doc.setImpacts(template.getImpacts());
                doc.setImpactScope("路段级");
                doc.setRoads(cleanRoad);
                doc.setDirection(direction);
                doc.setRegion(applyVars(region, vars));
                doc.setEnvFactors(template.getEnvFactors());
                doc.setKeywords(applyVars(template.getKeywords(), vars));
                doc.setDescription(applyVars(template.getDescription(), vars));
                doc.setTemplateId(template.getTemplateId());
                doc.setNodes(applyVarsToNodes(support.parseList(template.getNodesJson(), PlanNode.class), vars));
                doc.setTasks(applyVarsToTasks(support.parseList(template.getTasksJson(), PlanTask.class), vars));
                List<PlanResourceRef> refs = applyVarsToResources(
                        support.parseList(template.getResourcesJson(), PlanResourceRef.class), vars);
                List<PlanStaffRule> rules = applyVarsToStaff(
                        support.parseList(template.getStaffJson(), PlanStaffRule.class), vars);
                doc.setResources(refs);
                doc.setStaff(rules);
                doc.setSource("BATCH");
                ids.add(save(doc));
                exists.add(finalName + "|" + cleanRoad + "|" + direction);
            }
        }
        if (ids.isEmpty()) {
            throw new ServiceException("所选组合均已存在对应预案，无需重复生成");
        }
        return ids;
    }

    /**
     * 按事件类别、级别、影响程度、路段与关键字查询已发布预案（兼容旧签名）。
     */
    public List<Map<String, Object>> match(String category, String level, String impact, String road,
                                           String region, String keyword) {
        return match(category, level, impact, null, road, region, keyword);
    }

    /**
     * 按事件类别、级别、影响程度、影响范围、路段与关键字查询已发布预案。
     */
    public List<Map<String, Object>> match(String category, String level, String impact, String impactScope,
                                           String road, String region, String keyword) {
        PlanEvent probe = new PlanEvent();
        probe.setOrgId(support.currentOrgId());
        probe.setCategory(category);
        probe.setLevel(level);
        probe.setImpactDegree(impact);
        probe.setImpactScope(impactScope);
        probe.setRoad(road);
        probe.setRegion(region);
        probe.setTitle(keyword);
        boolean filtered = StringUtils.hasText(category) || StringUtils.hasText(level)
                || StringUtils.hasText(impact) || StringUtils.hasText(impactScope)
                || StringUtils.hasText(road) || StringUtils.hasText(region) || StringUtils.hasText(keyword);
        List<Map<String, Object>> results = new ArrayList<>(matchForEvent(probe, support.readableOrgIds(), filtered));
        results.forEach(item -> item.putIfAbsent("sourceType", "PLAN"));
        // 联合检索本机构已发布模板库，满足 6.2.3.5 预案库+模板库联合匹配
        List<PlanTemplate> templates = templateMapper.selectList(new LambdaQueryWrapper<PlanTemplate>()
                .eq(PlanTemplate::getOrgId, support.currentOrgId())
                .eq(PlanTemplate::getStatus, "PUBLISHED")
                .eq(StringUtils.hasText(category), PlanTemplate::getEventType, category));
        if (templates != null) {
            for (PlanTemplate tpl : templates) {
                int score = 0;
                if (StringUtils.hasText(category) && Objects.equals(tpl.getEventType(), category)) {
                    score += 35;
                }
                if (StringUtils.hasText(level) && support.split(tpl.getLevels()).contains(level)) {
                    score += 20;
                }
                if (StringUtils.hasText(impact) && support.split(tpl.getImpacts()).contains(impact)) {
                    score += 10;
                }
                if (StringUtils.hasText(road) && contains(tpl.getRoads(), road)) {
                    score += 10;
                }
                if (StringUtils.hasText(region) && contains(tpl.getRegion(), region)) {
                    score += 5;
                }
                if (StringUtils.hasText(keyword)
                        && (contains(tpl.getTemplateName(), keyword) || contains(tpl.getKeywords(), keyword)
                        || contains(tpl.getDescription(), keyword))) {
                    score += 15;
                }
                if (filtered && score == 0) {
                    continue;
                }
                PlanDoc pseudo = new PlanDoc();
                pseudo.setPlanId(tpl.getTemplateId());
                pseudo.setPlanCode(tpl.getTemplateCode());
                pseudo.setPlanName(tpl.getTemplateName());
                pseudo.setCategory(tpl.getCategory());
                pseudo.setEventType(tpl.getEventType());
                pseudo.setLevels(tpl.getLevels());
                pseudo.setRoads(tpl.getRoads());
                pseudo.setRegion(tpl.getRegion());
                pseudo.setVersion(tpl.getVersion());
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("sourceType", "TEMPLATE");
                row.put("templateId", tpl.getTemplateId());
                row.put("plan", pseudo);
                row.put("score", Math.min(100, score));
                results.add(row);
            }
        }
        results.sort((a, b) -> {
            int typeCmp = Boolean.compare("TEMPLATE".equals(a.get("sourceType")), "TEMPLATE".equals(b.get("sourceType")));
            if (typeCmp != 0) {
                return typeCmp;
            }
            return Integer.compare((int) b.get("score"), (int) a.get("score"));
        });
        return results;
    }

    /**
     * 按事件属性匹配已发布预案，返回按分值倒序的候选。
     */
    public List<Map<String, Object>> matchForEvent(PlanEvent event) {
        return matchForEvent(event, Set.of(event.getOrgId()), false);
    }

    /**
     * 按事件属性在指定机构范围内匹配已发布预案。
     *
     * @param event    事件探针
     * @param orgIds   可匹配机构范围
     * @param dropZero 是否过滤 0 分无关预案
     * @return 候选列表
     */
    private List<Map<String, Object>> matchForEvent(PlanEvent event, Set<Long> orgIds, boolean dropZero) {
        List<PlanDoc> published = planMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                .in(PlanDoc::getOrgId, orgIds)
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
            if (StringUtils.hasText(event.getImpactScope())
                    && Objects.equals(event.getImpactScope().strip(),
                    plan.getImpactScope() == null ? null : plan.getImpactScope().strip())) {
                score += 10;
            }
            // 路段双向包含：预案路段串里含事件路段，或事件路段串里含预案路段
            if (StringUtils.hasText(event.getRoad())
                    && (contains(plan.getRoads(), event.getRoad()) || contains(event.getRoad(), plan.getRoads()))) {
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
            score = Math.min(100, score);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("plan", plan);
            row.put("score", score);
            if (dropZero && score == 0) {
                continue;
            }
            rows.add(row);
        }
        // 排序优先级：① 非「总体预案」（专项预案/现场处置方案）优先于「总体预案」（总体预案作兜底）
        // ② 同层内按匹配分值倒序 ③ 分数相同时，点位级事件「现场处置方案」优先于「专项预案」
        boolean pointLevel = StringUtils.hasText(event.getImpactScope())
                && "点位级".equals(event.getImpactScope().strip());
        rows.sort((a, b) -> {
            PlanDoc planA = (PlanDoc) a.get("plan");
            PlanDoc planB = (PlanDoc) b.get("plan");
            boolean aOverall = "总体预案".equals(planA.getCategory());
            boolean bOverall = "总体预案".equals(planB.getCategory());
            if (aOverall != bOverall) {
                return Boolean.compare(aOverall, bOverall);
            }
            int scoreCmp = Integer.compare((int) b.get("score"), (int) a.get("score"));
            if (scoreCmp != 0) {
                return scoreCmp;
            }
            if (pointLevel) {
                int aOnsite = "现场处置方案".equals(planA.getCategory()) ? 0 : 1;
                int bOnsite = "现场处置方案".equals(planB.getCategory()) ? 0 : 1;
                return Integer.compare(aOnsite, bOnsite);
            }
            return 0;
        });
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
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Map<Long, Integer> warnDaysCache = new HashMap<>();
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", list.size());
        stats.put("published", list.stream().filter(item -> "PUBLISHED".equals(item.getStatus())).count());
        stats.put("pending", list.stream().filter(item -> "PENDING".equals(item.getStatus())
                || "TO_PUBLISH".equals(item.getStatus())).count());
        stats.put("drafts", list.stream().filter(item -> "DRAFT".equals(item.getStatus())).count());
        stats.put("abolished", list.stream().filter(item -> "ABOLISHED".equals(item.getStatus())).count());
        stats.put("reviewDue", list.stream().filter(item -> "PUBLISHED".equals(item.getStatus())
                && item.getReviewDueDate() != null
                && !item.getReviewDueDate().isAfter(today.plusDays(
                        warnDaysCache.computeIfAbsent(item.getOrgId(),
                                org -> settingService.of(org).getReviewWarnDays())))).count());
        return stats;
    }

    public String exportCsv() {
        return exportCsv(null, null, null, null, null);
    }

    public String exportCsv(String keyword, String category, String eventType, String level, String status) {
        List<PlanDoc> list = list(keyword, category, eventType, level, status);
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("所属单位", "预案编号", "预案名称", "类型", "事件类别", "适用级别", "影响程度", "影响范围",
                    "适用路段", "版本", "状态", "生效日期", "复审日期", "编制人", "更新时间");
            for (PlanDoc item : list) {
                csv.writeLine(com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getOrgName()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getPlanCode()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getPlanName()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getCategory()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getEventType()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getLevels()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getImpacts()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getImpactScope()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getRoads()),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getVersion()),
                        statusText(item.getStatus()),
                        item.getEffectiveDate() == null ? "" : item.getEffectiveDate().toString(),
                        item.getReviewDueDate() == null ? "" : item.getReviewDueDate().toString(),
                        com.jtzn.emergency.common.export.CsvExportUtils.safe(item.getOwnerName()),
                        item.getUpdateTime() == null ? "" : item.getUpdateTime().toString());
            }
        }
        return "\uFEFF" + output.toString();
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

    public PlanDoc requireReadable(Long id) {
        PlanDoc doc = require(id);
        if (!support.readableOrgIds().contains(doc.getOrgId())) {
            throw new ServiceException("预案不存在或无权查看");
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

    /**
     * 草稿保存校验：放宽非必填约束，仅校验基础标识与已填写项的合法性。
     */
    private void validateDraft(PlanDoc request) {
        if (!StringUtils.hasText(request.getPlanName())) {
            throw new ServiceException("预案名称不能为空");
        }
        if (!StringUtils.hasText(request.getCategory())) {
            throw new ServiceException("请选择预案类型");
        }
        if (!StringUtils.hasText(request.getEventType())) {
            throw new ServiceException("请选择事件类别");
        }
        if (request.getNodes() != null) {
            List<PlanNode> cleaned = new ArrayList<>();
            int index = 1;
            for (PlanNode node : request.getNodes()) {
                if (node != null && StringUtils.hasText(node.getName())) {
                    node.setName(node.getName().strip());
                    node.setNo(index++);
                    cleaned.add(node);
                }
            }
            request.setNodes(cleaned);
        }
        if (request.getResources() != null) {
            List<PlanResourceRef> cleaned = new ArrayList<>();
            for (PlanResourceRef ref : request.getResources()) {
                if (ref == null || !StringUtils.hasText(ref.getName())) {
                    continue;
                }
                if (ref.getQty() == null || ref.getQty().compareTo(BigDecimal.ZERO) <= 0) {
                    throw new ServiceException("联动物资数量需大于 0");
                }
                ref.setName(ref.getName().strip());
                cleaned.add(ref);
            }
            request.setResources(cleaned);
        }
    }

    /**
     * 提交审核强校验：要求适用条件、流程节点与联动物资完整齐备。
     */
    private void validateForSubmit(PlanDoc doc) {
        if (!StringUtils.hasText(doc.getPlanName())) {
            throw new ServiceException("预案名称不能为空");
        }
        if (!StringUtils.hasText(doc.getCategory())) {
            throw new ServiceException("请选择预案类型");
        }
        if (!StringUtils.hasText(doc.getEventType())) {
            throw new ServiceException("请选择事件类别");
        }
        if (support.split(doc.getLevels()).isEmpty()) {
            throw new ServiceException("提交审核前请选择适用事件级别");
        }
        List<PlanNode> nodes = support.parseList(doc.getNodesJson(), PlanNode.class);
        if (nodes.isEmpty() || nodes.stream().noneMatch(n -> StringUtils.hasText(n.getName()))) {
            throw new ServiceException("提交审核前请至少补全一个处置流程节点");
        }
        List<PlanResourceRef> resources = support.parseList(doc.getResourcesJson(), PlanResourceRef.class);
        for (PlanResourceRef ref : resources) {
            if (!StringUtils.hasText(ref.getName())) {
                throw new ServiceException("联动物资名称不能为空");
            }
            if (ref.getQty() == null || ref.getQty().compareTo(BigDecimal.ZERO) <= 0) {
                throw new ServiceException("联动物资数量需大于 0");
            }
        }
    }

    private Map<String, String> buildTemplateVars(PlanTemplate template, String planName,
                                                  String roads, String direction, String region) {
        Map<String, String> vars = new LinkedHashMap<>();
        for (PlanVariable variable : support.parseList(template.getVariablesJson(), PlanVariable.class)) {
            if (variable != null && StringUtils.hasText(variable.getName())) {
                vars.put(variable.getName().strip(), variable.getValue() == null ? "" : variable.getValue().strip());
            }
        }
        if (StringUtils.hasText(roads)) {
            vars.put("路段", roads);
            vars.put("适用路段", roads);
        }
        if (StringUtils.hasText(direction)) {
            vars.put("方向", direction);
            vars.put("行车方向", direction);
        }
        if (StringUtils.hasText(region)) {
            vars.put("区域", region);
            vars.put("管辖区域", region);
        }
        if (StringUtils.hasText(planName)) {
            vars.put("预案名称", planName);
        }
        String orgName = support.orgName(support.currentOrgId());
        if (StringUtils.hasText(orgName)) {
            vars.put("机构", orgName);
            vars.put("机构名称", orgName);
        }
        return vars;
    }

    private String applyVars(String text, Map<String, String> vars) {
        if (!StringUtils.hasText(text) || vars.isEmpty()) {
            return text;
        }
        String result = text;
        for (Map.Entry<String, String> entry : vars.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue() == null ? "" : entry.getValue();
            result = result.replace("{{" + key + "}}", val).replace("${" + key + "}", val);
        }
        return result;
    }

    private List<PlanNode> applyVarsToNodes(List<PlanNode> nodes, Map<String, String> vars) {
        for (PlanNode node : nodes) {
            node.setName(applyVars(node.getName(), vars));
            node.setDuration(applyVars(node.getDuration(), vars));
            node.setOwner(applyVars(node.getOwner(), vars));
            node.setOutput(applyVars(node.getOutput(), vars));
            node.setStandard(applyVars(node.getStandard(), vars));
        }
        return nodes;
    }

    private List<PlanTask> applyVarsToTasks(List<PlanTask> tasks, Map<String, String> vars) {
        for (PlanTask task : tasks) {
            task.setTask(applyVars(task.getTask(), vars));
            task.setOwner(applyVars(task.getOwner(), vars));
            task.setDue(applyVars(task.getDue(), vars));
            task.setStandard(applyVars(task.getStandard(), vars));
        }
        return tasks;
    }

    private List<PlanResourceRef> applyVarsToResources(List<PlanResourceRef> resources, Map<String, String> vars) {
        for (PlanResourceRef ref : resources) {
            ref.setName(applyVars(ref.getName(), vars));
            ref.setNote(applyVars(ref.getNote(), vars));
        }
        return resources;
    }

    private List<PlanStaffRule> applyVarsToStaff(List<PlanStaffRule> staff, Map<String, String> vars) {
        for (PlanStaffRule rule : staff) {
            rule.setRole(applyVars(rule.getRole(), vars));
            rule.setPost(applyVars(rule.getPost(), vars));
            rule.setNote(applyVars(rule.getNote(), vars));
        }
        return staff;
    }

    private void fillJson(PlanDoc request) {
        request.setNodesJson(support.toJson(request.getNodes()));
        request.setTasksJson(support.toJson(request.getTasks()));
        request.setResourcesJson(support.toJson(request.getResources()));
        request.setStaffJson(support.toJson(request.getStaff()));
    }

    /**
     * 写预案统一审批留痕，与版本表协同保留完整审核轨迹。
     *
     * @param doc        预案
     * @param action     审批动作
     * @param fromStatus 动作前状态
     * @param toStatus   动作后状态
     * @param remark     审批意见
     */
    private void writeApproval(PlanDoc doc, String action, String fromStatus, String toStatus, String remark) {
        ApprovalCommand cmd = ApprovalCommand.builder()
                .orgId(doc.getOrgId())
                .bizType("PLAN_DOC")
                .bizId(doc.getPlanId())
                .bizNo(doc.getPlanCode())
                .bizTitle(doc.getPlanName())
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operatorId(support.userId())
                .operatorName(support.userName())
                .remark(remark)
                .build();
        switch (action) {
            case "SUBMIT" -> approvalPort.submit(cmd);
            case "APPROVE" -> approvalPort.approve(cmd);
            case "REJECT" -> approvalPort.reject(cmd);
            case "WITHDRAW" -> approvalPort.withdraw(cmd);
            default -> approvalPort.cancel(cmd);
        }
    }

    private void writeVersion(PlanDoc doc, String action, String note) {
        PlanVersion version = new PlanVersion();
        version.setOrgId(doc.getOrgId());
        version.setPlanId(doc.getPlanId());
        version.setVersion(doc.getVersion());
        version.setStatus(action);
        version.setOperator(support.userName());
        version.setChangeNote(note == null ? null
                : (note.length() <= 500 ? note : note.substring(0, 499) + "…"));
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
        return source != null && key != null && !key.isEmpty() && source.contains(key);
    }

    /** 纯文本转换：写库、拼标题、拼 JSON 等业务字段不得套用 CSV 公式转义前缀。 */
    private String safe(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
