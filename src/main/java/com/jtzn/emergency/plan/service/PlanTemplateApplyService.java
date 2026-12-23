package com.jtzn.emergency.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.jtzn.emergency.common.approval.ApprovalEngineService;
import com.jtzn.emergency.common.approval.ApprovalInstance;
import com.jtzn.emergency.common.approval.ApprovalStartCommand;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.plan.entity.PlanTemplateApply;
import com.jtzn.emergency.plan.entity.PlanTemplateLog;
import com.jtzn.emergency.plan.mapper.PlanTemplateApplyMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateLogMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 应急预案模板使用申请服务：敏感信息 AES-GCM 加密存储、本机构统一审批流闭环、有效期管理与使用统计。
 */
@Service
@RequiredArgsConstructor
public class PlanTemplateApplyService {

    public static final String BIZ_TYPE = "PLAN_TEMPLATE_APPLY";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final PlanTemplateApplyMapper applyMapper;
    private final PlanTemplateMapper templateMapper;
    private final PlanTemplateLogMapper templateLogMapper;
    private final PlanSupport support;
    private final PlanFieldCrypto crypto;

    @Autowired(required = false)
    private ApprovalEngineService approvalEngineService;

    void setApprovalEngineService(ApprovalEngineService approvalEngineService) {
        this.approvalEngineService = approvalEngineService;
    }

    public List<PlanTemplateApply> list(String status, Long templateId, String keyword) {
        Set<Long> readable = support.readableOrgIds();
        List<PlanTemplateApply> rows = applyMapper.selectList(new LambdaQueryWrapper<PlanTemplateApply>()
                .in(PlanTemplateApply::getOrgId, readable)
                .eq(templateId != null, PlanTemplateApply::getTemplateId, templateId)
                .orderByDesc(PlanTemplateApply::getApplyId));
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Map<Long, String> orgNames = support.orgNames(
                rows.stream().map(PlanTemplateApply::getOrgId).collect(Collectors.toSet()));
        String kw = StringUtils.hasText(keyword) ? keyword.strip().toLowerCase() : null;
        String statusFilter = StringUtils.hasText(status) ? status.strip().toUpperCase() : null;

        return rows.stream()
                .peek(row -> enrich(row, today, orgNames.get(row.getOrgId())))
                .filter(row -> {
                    if (statusFilter != null) {
                        if ("EXPIRED".equals(statusFilter)) {
                            if (!Boolean.TRUE.equals(row.getExpired())) {
                                return false;
                            }
                        } else if (!statusFilter.equals(row.getDynamicStatus()) && !statusFilter.equals(row.getStatus())) {
                            return false;
                        }
                    }
                    if (kw != null) {
                        String haystack = (safe(row.getApplyNo()) + " " + safe(row.getTemplateName()) + " "
                                + safe(row.getTemplateCode()) + " " + safe(row.getApplicantName()) + " "
                                + safe(row.getApplicantUnitMask()) + " " + safe(row.getUsageSceneMask())).toLowerCase();
                        return haystack.contains(kw);
                    }
                    return true;
                })
                .toList();
    }

    public PlanTemplateApply detail(Long id) {
        PlanTemplateApply row = requireReadable(id);
        enrich(row, LocalDate.now(BUSINESS_ZONE), support.orgName(row.getOrgId()));
        return row;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(Long templateId, String applicantUnit, String usageScene, LocalDate validUntil) {
        support.assertLocalWrite();
        if (templateId == null) {
            throw new ServiceException("请选择需要申请使用的预案模板");
        }
        if (!StringUtils.hasText(applicantUnit)) {
            throw new ServiceException("请填写申请单位");
        }
        String cleanUnit = applicantUnit.strip();
        if (cleanUnit.length() > 150) {
            throw new ServiceException("申请单位不能超过 150 字");
        }
        if (!StringUtils.hasText(usageScene)) {
            throw new ServiceException("请填写使用场景说明");
        }
        String cleanScene = usageScene.strip();
        if (cleanScene.length() > 300) {
            throw new ServiceException("使用场景说明不能超过 300 字");
        }
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        if (validUntil == null || validUntil.isBefore(today)) {
            throw new ServiceException("申请有效期不得早于今日");
        }

        PlanTemplate template = templateMapper.selectById(templateId);
        Long localOrgId = support.currentOrgId();
        // 模板彻底机构隔离：仅允许对本机构自有且已发布的模板发起使用申请
        if (template == null || !Objects.equals(localOrgId, template.getOrgId())) {
            throw new ServiceException("目标预案模板不存在或当前机构无权访问");
        }
        if (!"PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("仅已发布的预案模板支持发起使用申请");
        }

        PlanTemplateApply apply = new PlanTemplateApply();
        // 本级审批：申请单机构固定为申请人所在当前机构，绝不跨机构越权审批
        apply.setOrgId(localOrgId);
        apply.setApplyNo(support.nextNo("MBSQ"));
        apply.setTemplateId(template.getTemplateId());
        apply.setTemplateCode(template.getTemplateCode());
        apply.setTemplateName(template.getTemplateName());
        apply.setApplicantId(support.userId());
        apply.setApplicantName(support.userName());
        apply.setApplicantUnitCipher(crypto.encrypt(cleanUnit));
        apply.setApplicantUnitMask(crypto.maskText(cleanUnit, 120));
        apply.setUsageSceneCipher(crypto.encrypt(cleanScene));
        apply.setUsageSceneMask(crypto.maskText(cleanScene, 200));
        apply.setValidUntil(validUntil);
        apply.setStatus("PENDING");
        applyMapper.insert(apply);

        boolean shouldNotify = true;
        if (approvalEngineService != null) {
            ApprovalInstance inst = approvalEngineService.startInstance(ApprovalStartCommand.builder()
                    .orgId(localOrgId)
                    .bizType(BIZ_TYPE)
                    .bizId(apply.getApplyId())
                    .bizNo(apply.getApplyNo())
                    .bizTitle("模板使用申请：" + template.getTemplateName())
                    .applicantId(apply.getApplicantId())
                    .applicantName(apply.getApplicantName())
                    .fromStatus("PENDING")
                    .routePath("/plan/templates?tab=apply&applyId=" + apply.getApplyId())
                    .remark("提交预案模板使用申请")
                    .build());
            if (inst != null && ApprovalEngineService.STATUS_APPROVED.equals(inst.getStatus())) {
                shouldNotify = false;
                onApprovalDecision(localOrgId, apply.getApplyId(), "APPROVE", apply.getApplicantName(), "审批流免审自动通过");
            } else if (inst != null && !ApprovalEngineService.STATUS_PENDING.equals(inst.getStatus())) {
                shouldNotify = false;
            }
        }
        if (shouldNotify) {
            support.notifyByPermission(localOrgId, "PLAN_TEMPLATE_APPLY_SUBMIT", "plan:template:approve",
                    BIZ_TYPE, apply.getApplyId(), "/plan/templates?tab=apply&applyId=" + apply.getApplyId(),
                    "PLAN_TEMPLATE_APPLY_SUBMIT:%d:%d".formatted(apply.getApplyId(), System.currentTimeMillis()),
                    support.vars("orgName", support.orgName(localOrgId),
                            "applyNo", apply.getApplyNo(),
                            "applicant", apply.getApplicantName(),
                            "templateName", apply.getTemplateName(),
                            "validUntil", validUntil.toString()));
        }
        return apply.getApplyId();
    }

    /**
     * 强卡控：使用模板编制预案前必须已取得本机构有效的模板使用授权。
     *
     * @param orgId      机构ID
     * @param templateId 模板ID
     */
    public void assertAuthorizedForUse(Long orgId, Long templateId) {
        if (orgId == null || templateId == null) {
            throw new ServiceException("使用该预案模板编制预案前，请先提交本机构模板使用申请并等待审批通过");
        }
        List<PlanTemplateApply> rows = applyMapper.selectList(new LambdaQueryWrapper<PlanTemplateApply>()
                .eq(PlanTemplateApply::getOrgId, orgId)
                .eq(PlanTemplateApply::getTemplateId, templateId));
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        boolean hasActiveApproved = rows.stream()
                .anyMatch(row -> "APPROVED".equals(row.getStatus())
                        && row.getValidUntil() != null
                        && !row.getValidUntil().isBefore(today));
        if (hasActiveApproved) {
            return;
        }
        boolean hasPending = rows.stream().anyMatch(row -> "PENDING".equals(row.getStatus()));
        if (hasPending) {
            throw new ServiceException("该预案模板的使用申请尚在审批中，审批通过后方可用于预案编制");
        }
        boolean hasExpiredApproved = rows.stream()
                .anyMatch(row -> "APPROVED".equals(row.getStatus())
                        && (row.getValidUntil() == null || row.getValidUntil().isBefore(today)));
        if (hasExpiredApproved) {
            throw new ServiceException("该预案模板的使用授权已过期，请调整有效期或重新提交使用申请");
        }
        throw new ServiceException("使用该预案模板编制预案前，请先提交本机构模板使用申请并等待审批通过");
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateValidity(Long id, LocalDate validUntil, String remark) {
        support.assertLocalWrite();
        PlanTemplateApply apply = requireLocal(id);
        if (!"APPROVED".equals(apply.getStatus())) {
            throw new ServiceException("仅已通过的模板使用申请允许调整有效期");
        }
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        if (validUntil == null || validUntil.isBefore(today)) {
            throw new ServiceException("新有效期不得早于今日");
        }
        String note = "调整有效期至 " + validUntil + (StringUtils.hasText(remark) ? "：" + remark.strip() : "");
        String mergedRemark = StringUtils.hasText(apply.getApproveRemark())
                ? apply.getApproveRemark() + "；" + note
                : note;
        if (mergedRemark.length() > 500) {
            mergedRemark = mergedRemark.substring(0, 497) + "...";
        }
        int updated = applyMapper.update(null, new LambdaUpdateWrapper<PlanTemplateApply>()
                .eq(PlanTemplateApply::getApplyId, id)
                .eq(PlanTemplateApply::getStatus, "APPROVED")
                .set(PlanTemplateApply::getValidUntil, validUntil)
                .set(PlanTemplateApply::getApproveRemark, mergedRemark));
        if (updated == 0) {
            throw new ServiceException("申请单状态已变更，请刷新后重试");
        }
        PlanTemplate tpl = templateMapper.selectById(apply.getTemplateId());
        if (tpl != null && Objects.equals(support.currentOrgId(), tpl.getOrgId())) {
            PlanTemplateLog log = new PlanTemplateLog();
            log.setOrgId(tpl.getOrgId());
            log.setTemplateId(tpl.getTemplateId());
            log.setAction("APPLY_VALIDITY");
            log.setVersion(tpl.getVersion());
            log.setOperator(support.userName());
            log.setNote("申请单 " + apply.getApplyNo() + " " + note);
            templateLogMapper.insert(log);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long id) {
        support.assertLocalWrite();
        PlanTemplateApply apply = requireLocal(id);
        if (!"PENDING".equals(apply.getStatus())) {
            throw new ServiceException("仅待审批的申请允许撤回");
        }
        if (!Objects.equals(support.userId(), apply.getApplicantId())) {
            throw new ServiceException("仅申请人本人可以撤回该申请");
        }
        int updated = applyMapper.update(null, new LambdaUpdateWrapper<PlanTemplateApply>()
                .eq(PlanTemplateApply::getApplyId, id)
                .eq(PlanTemplateApply::getStatus, "PENDING")
                .set(PlanTemplateApply::getStatus, "WITHDRAWN")
                .set(PlanTemplateApply::getApprover, support.userName())
                .set(PlanTemplateApply::getApproveTime, LocalDateTime.now(BUSINESS_ZONE))
                .set(PlanTemplateApply::getApproveRemark, "申请人撤回"));
        if (updated == 0) {
            throw new ServiceException("申请单状态已变更，请刷新后重试");
        }
        if (approvalEngineService != null) {
            approvalEngineService.cancelByBiz(BIZ_TYPE, id, "申请人撤回");
        }
    }

    /**
     * 统一审批引擎回调：原子回写本机构申请单状态与审批留痕。
     */
    @Transactional(rollbackFor = Exception.class)
    public void onApprovalDecision(Long orgId, Long applyId, String decision, String operatorName, String remark) {
        PlanTemplateApply apply = applyMapper.selectById(applyId);
        if (apply == null) {
            throw new ServiceException("模板使用申请不存在");
        }
        if (!Objects.equals(orgId, apply.getOrgId())) {
            throw new ServiceException("禁止跨机构审批模板使用申请");
        }
        String targetStatus = switch (decision) {
            case "APPROVE" -> "APPROVED";
            case "REJECT" -> "REJECTED";
            case "WITHDRAW" -> "WITHDRAWN";
            default -> throw new ServiceException("不支持的审批动作：" + decision);
        };
        if (targetStatus.equals(apply.getStatus())) {
            return;
        }
        String cleanRemark = StringUtils.hasText(remark) ? remark.strip() : null;
        if (cleanRemark != null && cleanRemark.length() > 500) {
            cleanRemark = cleanRemark.substring(0, 497) + "...";
        }
        applyMapper.update(null, new LambdaUpdateWrapper<PlanTemplateApply>()
                .eq(PlanTemplateApply::getApplyId, applyId)
                .eq(PlanTemplateApply::getStatus, "PENDING")
                .set(PlanTemplateApply::getStatus, targetStatus)
                .set(PlanTemplateApply::getApprover, operatorName)
                .set(PlanTemplateApply::getApproveTime, LocalDateTime.now(BUSINESS_ZONE))
                .set(PlanTemplateApply::getApproveRemark, cleanRemark));
    }

    public Map<String, Object> stats() {
        Set<Long> readable = support.readableOrgIds();
        List<PlanTemplateApply> rows = applyMapper.selectList(new LambdaQueryWrapper<PlanTemplateApply>()
                .in(PlanTemplateApply::getOrgId, readable));
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        long pending = 0;
        long activeApproved = 0;
        long expired = 0;
        long rejected = 0;
        long withdrawn = 0;
        Map<Long, Long> applyCountByTpl = new HashMap<>();
        Map<Long, String> tplNameMap = new HashMap<>();
        Map<Long, String> tplCodeMap = new HashMap<>();

        for (PlanTemplateApply row : rows) {
            applyCountByTpl.merge(row.getTemplateId(), 1L, Long::sum);
            tplNameMap.putIfAbsent(row.getTemplateId(), row.getTemplateName());
            tplCodeMap.putIfAbsent(row.getTemplateId(), row.getTemplateCode());
            switch (safe(row.getStatus())) {
                case "PENDING" -> pending++;
                case "APPROVED" -> {
                    if (row.getValidUntil() != null && row.getValidUntil().isBefore(today)) {
                        expired++;
                    } else {
                        activeApproved++;
                    }
                }
                case "REJECTED" -> rejected++;
                case "WITHDRAWN" -> withdrawn++;
                default -> {
                }
            }
        }

        Map<Long, Integer> usageCountMap = new HashMap<>();
        if (!applyCountByTpl.isEmpty()) {
            List<PlanTemplate> tpls = templateMapper.selectBatchIds(applyCountByTpl.keySet());
            for (PlanTemplate tpl : tpls) {
                usageCountMap.put(tpl.getTemplateId(), tpl.getUsageCount() == null ? 0 : tpl.getUsageCount());
            }
        }

        List<Map<String, Object>> topTemplates = applyCountByTpl.entrySet().stream()
                .sorted(Comparator.<Map.Entry<Long, Long>>comparingLong(Map.Entry::getValue).reversed()
                        .thenComparing(e -> usageCountMap.getOrDefault(e.getKey(), 0), Comparator.reverseOrder()))
                .limit(10)
                .map(entry -> {
                    Long tplId = entry.getKey();
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("templateId", tplId);
                    item.put("templateCode", tplCodeMap.getOrDefault(tplId, ""));
                    item.put("templateName", tplNameMap.getOrDefault(tplId, ""));
                    item.put("applyCount", entry.getValue());
                    item.put("usageCount", usageCountMap.getOrDefault(tplId, 0));
                    return item;
                })
                .toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", rows.size());
        result.put("pending", pending);
        result.put("activeApproved", activeApproved);
        result.put("expired", expired);
        result.put("rejected", rejected);
        result.put("withdrawn", withdrawn);
        result.put("topTemplates", topTemplates);
        return result;
    }

    private void enrich(PlanTemplateApply row, LocalDate today, String orgName) {
        row.setOrgName(orgName);
        boolean isExpired = "APPROVED".equals(row.getStatus())
                && row.getValidUntil() != null
                && row.getValidUntil().isBefore(today);
        row.setExpired(isExpired);
        row.setDynamicStatus(isExpired ? "EXPIRED" : row.getStatus());

        Long currentUserId = support.userId();
        boolean isApplicant = currentUserId != null && Objects.equals(currentUserId, row.getApplicantId());
        boolean isLocalApprover = Objects.equals(support.currentOrgId(), row.getOrgId())
                && support.hasPermission("plan:template:approve");
        if (isApplicant || isLocalApprover) {
            row.setApplicantUnitPlain(crypto.decrypt(row.getApplicantUnitCipher()));
            row.setUsageScenePlain(crypto.decrypt(row.getUsageSceneCipher()));
        } else {
            row.setApplicantUnitPlain(null);
            row.setUsageScenePlain(null);
        }
    }

    private PlanTemplateApply requireReadable(Long id) {
        PlanTemplateApply row = applyMapper.selectById(id);
        if (row == null || !support.readableOrgIds().contains(row.getOrgId())) {
            throw new ServiceException("模板使用申请不存在或无权查看");
        }
        return row;
    }

    private PlanTemplateApply requireLocal(Long id) {
        PlanTemplateApply row = applyMapper.selectById(id);
        if (row == null) {
            throw new ServiceException("模板使用申请不存在");
        }
        if (!Objects.equals(support.currentOrgId(), row.getOrgId())) {
            throw new ServiceException("只能维护本机构的模板使用申请");
        }
        return row;
    }

    private static String safe(String val) {
        return val == null ? "" : val;
    }
}
