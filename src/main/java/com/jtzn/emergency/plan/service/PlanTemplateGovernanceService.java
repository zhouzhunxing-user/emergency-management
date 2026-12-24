package com.jtzn.emergency.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.plan.entity.PlanTemplateBackup;
import com.jtzn.emergency.plan.entity.PlanTemplateLog;
import com.jtzn.emergency.plan.entity.PlanTemplateRule;
import com.jtzn.emergency.plan.mapper.PlanTemplateBackupMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateLogMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateRuleMapper;
import com.jtzn.emergency.plan.pojo.PlanNode;
import com.jtzn.emergency.plan.pojo.PlanResourceRef;
import com.jtzn.emergency.plan.pojo.PlanStaffRule;
import com.jtzn.emergency.plan.pojo.PlanTask;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 应急预案模板治理服务：可配置校验规则（平台默认+本机构覆盖）与模板快照备份/恢复。
 */
@Service
@RequiredArgsConstructor
public class PlanTemplateGovernanceService {

    public static final Set<String> VALID_RULE_TYPES = Set.of(
            "MIN_NODES", "REQUIRE_TASKS", "REQUIRE_RESOURCES", "REQUIRE_STAFF", "REQUIRE_SCOPE", "REQUIRE_KEYWORDS");
    public static final Set<String> VALID_SEVERITIES = Set.of("BLOCK", "WARN");

    private final PlanTemplateRuleMapper ruleMapper;
    private final PlanTemplateBackupMapper backupMapper;
    private final PlanTemplateMapper templateMapper;
    private final PlanTemplateLogMapper logMapper;
    private final PlanSupport support;
    private final ObjectMapper objectMapper;

    public record ValidationResult(boolean passed, List<String> errors, List<String> warnings) {
    }

    // ------------------------------------------------------------------ 可配置校验规则

    public List<PlanTemplateRule> listEffectiveRules() {
        return loadEffectiveRules(support.currentOrgId());
    }

    public List<PlanTemplateRule> loadEffectiveRules(Long orgId) {
        List<PlanTemplateRule> defaults = ruleMapper.selectList(new LambdaQueryWrapper<PlanTemplateRule>()
                .eq(PlanTemplateRule::getOrgId, 0L)
                .orderByAsc(PlanTemplateRule::getRuleId));
        List<PlanTemplateRule> locals = orgId == null || orgId == 0L ? List.of()
                : ruleMapper.selectList(new LambdaQueryWrapper<PlanTemplateRule>()
                .eq(PlanTemplateRule::getOrgId, orgId)
                .orderByAsc(PlanTemplateRule::getRuleId));

        Set<String> defaultCodes = defaults.stream().map(PlanTemplateRule::getRuleCode).collect(Collectors.toSet());
        Map<String, PlanTemplateRule> localByCode = new LinkedHashMap<>();
        for (PlanTemplateRule local : locals) {
            local.setPlatformDefault(false);
            local.setOverridden(defaultCodes.contains(local.getRuleCode()));
            localByCode.put(local.getRuleCode(), local);
        }

        List<PlanTemplateRule> merged = new ArrayList<>();
        for (PlanTemplateRule def : defaults) {
            PlanTemplateRule override = localByCode.remove(def.getRuleCode());
            if (override != null) {
                merged.add(override);
            } else {
                def.setPlatformDefault(true);
                def.setOverridden(false);
                merged.add(def);
            }
        }
        merged.addAll(localByCode.values());
        return merged;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveRule(PlanTemplateRule request) {
        support.assertLocalWrite();
        if (request == null) {
            throw new ServiceException("校验规则参数不能为空");
        }
        String ruleCode = StringUtils.hasText(request.getRuleCode()) ? request.getRuleCode().strip().toUpperCase() : "";
        String ruleName = StringUtils.hasText(request.getRuleName()) ? request.getRuleName().strip() : "";
        String ruleType = StringUtils.hasText(request.getRuleType()) ? request.getRuleType().strip().toUpperCase() : "";
        String severity = StringUtils.hasText(request.getSeverity()) ? request.getSeverity().strip().toUpperCase() : "BLOCK";
        int threshold = request.getThresholdVal() == null ? 1 : request.getThresholdVal();
        int enabled = request.getEnabled() == null ? 1 : (request.getEnabled() == 0 ? 0 : 1);
        String desc = StringUtils.hasText(request.getDescription()) ? request.getDescription().strip() : null;

        if (!VALID_RULE_TYPES.contains(ruleType)) {
            throw new ServiceException("不支持的校验规则类型：" + ruleType);
        }
        if (!VALID_SEVERITIES.contains(severity)) {
            throw new ServiceException("校验级别仅支持 BLOCK 或 WARN");
        }
        if (threshold < 1) {
            throw new ServiceException("阈值必须大于等于 1");
        }
        if (desc != null && desc.length() > 300) {
            throw new ServiceException("规则说明不能超过 300 字");
        }

        Long localOrgId = support.currentOrgId();
        if (request.getRuleId() == null) {
            if (!StringUtils.hasText(ruleCode)) {
                String base = "RULE_" + ruleType + "_" + (System.currentTimeMillis() % 1_000_000);
                ruleCode = base;
                int suffix = 1;
                while (ruleMapper.selectOne(new LambdaQueryWrapper<PlanTemplateRule>()
                        .eq(PlanTemplateRule::getOrgId, localOrgId)
                        .eq(PlanTemplateRule::getRuleCode, ruleCode)
                        .last("LIMIT 1")) != null) {
                    String candidate = base + "_" + suffix++;
                    ruleCode = candidate.length() > 50 ? candidate.substring(0, 50) : candidate;
                }
            } else if (ruleCode.length() > 50) {
                throw new ServiceException("规则编码不能超过 50 字");
            }
        } else if (!StringUtils.hasText(ruleCode) || ruleCode.length() > 50) {
            throw new ServiceException("请填写 1~50 字的规则编码");
        }
        if (!StringUtils.hasText(ruleName) || ruleName.length() > 120) {
            throw new ServiceException("请填写 1~120 字的规则名称");
        }
        if (request.getRuleId() != null) {
            PlanTemplateRule existing = ruleMapper.selectById(request.getRuleId());
            if (existing == null) {
                throw new ServiceException("校验规则不存在");
            }
            if (Objects.equals(0L, existing.getOrgId())) {
                // 禁止直接修改平台默认规则：自动复制生成或更新本机构覆盖记录
                PlanTemplateRule localOverride = ruleMapper.selectOne(new LambdaQueryWrapper<PlanTemplateRule>()
                        .eq(PlanTemplateRule::getOrgId, localOrgId)
                        .eq(PlanTemplateRule::getRuleCode, existing.getRuleCode())
                        .last("LIMIT 1"));
                if (localOverride != null) {
                    updateRuleFields(localOverride.getRuleId(), ruleName, ruleType, threshold, severity, enabled, desc);
                    return localOverride.getRuleId();
                }
                PlanTemplateRule copy = new PlanTemplateRule();
                copy.setOrgId(localOrgId);
                copy.setRuleCode(existing.getRuleCode());
                copy.setRuleName(ruleName);
                copy.setRuleType(ruleType);
                copy.setThresholdVal(threshold);
                copy.setSeverity(severity);
                copy.setEnabled(enabled);
                copy.setDescription(desc);
                ruleMapper.insert(copy);
                return copy.getRuleId();
            }
            if (!Objects.equals(localOrgId, existing.getOrgId())) {
                throw new ServiceException("只能维护本机构的校验规则");
            }
            updateRuleFields(existing.getRuleId(), ruleName, ruleType, threshold, severity, enabled, desc);
            return existing.getRuleId();
        }

        Long dup = ruleMapper.selectCount(new LambdaQueryWrapper<PlanTemplateRule>()
                .eq(PlanTemplateRule::getOrgId, localOrgId)
                .eq(PlanTemplateRule::getRuleCode, ruleCode));
        if (dup > 0) {
            throw new ServiceException("本机构已存在编码为 " + ruleCode + " 的校验规则");
        }
        PlanTemplateRule entity = new PlanTemplateRule();
        entity.setOrgId(localOrgId);
        entity.setRuleCode(ruleCode);
        entity.setRuleName(ruleName);
        entity.setRuleType(ruleType);
        entity.setThresholdVal(threshold);
        entity.setSeverity(severity);
        entity.setEnabled(enabled);
        entity.setDescription(desc);
        ruleMapper.insert(entity);
        return entity.getRuleId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteRule(Long ruleId) {
        support.assertLocalWrite();
        PlanTemplateRule existing = ruleMapper.selectById(ruleId);
        if (existing == null) {
            throw new ServiceException("校验规则不存在");
        }
        if (Objects.equals(0L, existing.getOrgId())) {
            throw new ServiceException("平台默认规则不允许删除，可编辑生成本机构覆盖规则或停用");
        }
        if (!Objects.equals(support.currentOrgId(), existing.getOrgId())) {
            throw new ServiceException("只能删除本机构的校验规则");
        }
        ruleMapper.deleteById(ruleId);
    }

    public ValidationResult validateById(Long templateId) {
        PlanTemplate template = requireReadableTemplate(templateId);
        return validateTemplate(template, support.currentOrgId());
    }

    public ValidationResult validateTemplate(PlanTemplate template, Long orgId) {
        List<PlanTemplateRule> rules = loadEffectiveRules(orgId);
        List<PlanNode> nodes = template.getNodes() != null ? template.getNodes()
                : support.parseList(template.getNodesJson(), PlanNode.class);
        List<PlanTask> tasks = template.getTasks() != null ? template.getTasks()
                : support.parseList(template.getTasksJson(), PlanTask.class);
        List<PlanResourceRef> resources = template.getResources() != null ? template.getResources()
                : support.parseList(template.getResourcesJson(), PlanResourceRef.class);
        List<PlanStaffRule> staff = template.getStaff() != null ? template.getStaff()
                : support.parseList(template.getStaffJson(), PlanStaffRule.class);

        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        for (PlanTemplateRule rule : rules) {
            if (!Integer.valueOf(1).equals(rule.getEnabled())) {
                continue;
            }
            int threshold = rule.getThresholdVal() == null ? 1 : Math.max(1, rule.getThresholdVal());
            String failure = evaluateRule(rule, threshold, template, nodes, tasks, resources, staff);
            if (failure != null) {
                if ("BLOCK".equalsIgnoreCase(rule.getSeverity())) {
                    errors.add(failure);
                } else {
                    warnings.add(failure);
                }
            }
        }
        return new ValidationResult(errors.isEmpty(), errors, warnings);
    }

    public void assertPublishable(PlanTemplate template, Long orgId) {
        ValidationResult result = validateTemplate(template, orgId);
        if (!result.passed()) {
            throw new ServiceException("模板未通过合规校验，无法发布：" + String.join("；", result.errors()));
        }
    }

    private String evaluateRule(PlanTemplateRule rule, int threshold, PlanTemplate template,
                                List<PlanNode> nodes, List<PlanTask> tasks,
                                List<PlanResourceRef> resources, List<PlanStaffRule> staff) {
        return switch (rule.getRuleType()) {
            case "MIN_NODES" -> nodes.size() < threshold
                    ? "%s（当前 %d 个，要求不少于 %d 个）".formatted(rule.getRuleName(), nodes.size(), threshold)
                    : null;
            case "REQUIRE_TASKS" -> tasks.size() < threshold
                    ? "%s（当前 %d 条，要求不少于 %d 条）".formatted(rule.getRuleName(), tasks.size(), threshold)
                    : null;
            case "REQUIRE_RESOURCES" -> {
                boolean combinedResStaff = "TPL_REQUIRE_RES_STAFF".equals(rule.getRuleCode());
                int count = combinedResStaff ? (resources.size() + staff.size()) : resources.size();
                yield count < threshold
                        ? "%s（当前 %d 条，要求不少于 %d 条）".formatted(rule.getRuleName(), count, threshold)
                        : null;
            }
            case "REQUIRE_STAFF" -> staff.size() < threshold
                    ? "%s（当前 %d 条，要求不少于 %d 条）".formatted(rule.getRuleName(), staff.size(), threshold)
                    : null;
            case "REQUIRE_SCOPE" -> (!StringUtils.hasText(template.getLevels()) || !StringUtils.hasText(template.getImpactScope()))
                    ? "%s（请同时填写适用级别与影响范围）".formatted(rule.getRuleName())
                    : null;
            case "REQUIRE_KEYWORDS" -> !StringUtils.hasText(template.getKeywords())
                    ? "%s（请补充检索关键字）".formatted(rule.getRuleName())
                    : null;
            default -> null;
        };
    }

    private void updateRuleFields(Long ruleId, String ruleName, String ruleType,
                                  int threshold, String severity, int enabled, String desc) {
        ruleMapper.update(null, new LambdaUpdateWrapper<PlanTemplateRule>()
                .eq(PlanTemplateRule::getRuleId, ruleId)
                .set(PlanTemplateRule::getRuleName, ruleName)
                .set(PlanTemplateRule::getRuleType, ruleType)
                .set(PlanTemplateRule::getThresholdVal, threshold)
                .set(PlanTemplateRule::getSeverity, severity)
                .set(PlanTemplateRule::getEnabled, enabled)
                .set(PlanTemplateRule::getDescription, desc));
    }

    // ------------------------------------------------------------------ 模板备份与恢复

    public Map<String, Object> listBackups(Long templateId) {
        Set<Long> readable = support.readableOrgIds();
        List<PlanTemplateBackup> rows = backupMapper.selectList(new LambdaQueryWrapper<PlanTemplateBackup>()
                .in(PlanTemplateBackup::getOrgId, readable)
                .eq(templateId != null, PlanTemplateBackup::getTemplateId, templateId)
                .orderByDesc(PlanTemplateBackup::getBackupId));
        Map<Long, String> orgNames = support.orgNames(
                rows.stream().map(PlanTemplateBackup::getOrgId).collect(Collectors.toSet()));
        rows.forEach(row -> row.setOrgName(orgNames.get(row.getOrgId())));

        long backedTemplateCount = rows.stream().map(PlanTemplateBackup::getTemplateId).distinct().count();
        LocalDateTime latestTime = rows.isEmpty() ? null : rows.get(0).getCreateTime();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalBackups", rows.size());
        summary.put("backedTemplateCount", backedTemplateCount);
        summary.put("latestBackupTime", latestTime);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("records", rows);
        res.put("summary", summary);
        return res;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long manualBackup(Long templateId) {
        support.assertLocalWrite();
        PlanTemplate template = requireLocalTemplate(templateId);
        Long backupId = createBackup(template, "MANUAL");
        writeLog(template, "BACKUP", "手动创建模板快照备份（备份ID #" + backupId + "）");
        return backupId;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createBackup(PlanTemplate template, String backupType) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("templateId", template.getTemplateId());
        snapshot.put("templateCode", template.getTemplateCode());
        snapshot.put("templateName", template.getTemplateName());
        snapshot.put("category", template.getCategory());
        snapshot.put("eventType", template.getEventType());
        snapshot.put("levels", template.getLevels());
        snapshot.put("impacts", template.getImpacts());
        snapshot.put("impactScope", template.getImpactScope());
        snapshot.put("roads", template.getRoads());
        snapshot.put("direction", template.getDirection());
        snapshot.put("region", template.getRegion());
        snapshot.put("envFactors", template.getEnvFactors());
        snapshot.put("keywords", template.getKeywords());
        snapshot.put("version", template.getVersion());
        snapshot.put("shareScope", template.getShareScope());
        snapshot.put("description", template.getDescription());
        snapshot.put("nodesJson", template.getNodesJson());
        snapshot.put("tasksJson", template.getTasksJson());
        snapshot.put("resourcesJson", template.getResourcesJson());
        snapshot.put("staffJson", template.getStaffJson());
        snapshot.put("variablesJson", template.getVariablesJson());

        String json = support.toJson(snapshot);
        PlanTemplateBackup backup = new PlanTemplateBackup();
        backup.setOrgId(template.getOrgId());
        backup.setTemplateId(template.getTemplateId());
        backup.setTemplateCode(template.getTemplateCode());
        backup.setTemplateName(template.getTemplateName());
        backup.setVersion(template.getVersion());
        backup.setBackupType(StringUtils.hasText(backupType) ? backupType : "MANUAL");
        backup.setSnapshotJson(json);
        backup.setFileSize((long) json.getBytes(StandardCharsets.UTF_8).length);
        backup.setOperatorName(support.userName());
        backup.setBackupStatus("NORMAL");
        backupMapper.insert(backup);
        return backup.getBackupId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void restoreBackup(Long backupId) {
        support.assertLocalWrite();
        PlanTemplateBackup backup = backupMapper.selectById(backupId);
        if (backup == null) {
            throw new ServiceException("备份快照不存在");
        }
        if (!Objects.equals(support.currentOrgId(), backup.getOrgId())) {
            throw new ServiceException("只能恢复本机构的模板备份快照");
        }
        PlanTemplate template = requireLocalTemplate(backup.getTemplateId());
        if ("PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("当前模板处于已发布状态，请先停用模板后再执行快照恢复");
        }
        Map<String, Object> snap;
        try {
            snap = objectMapper.readValue(backup.getSnapshotJson(), new TypeReference<>() {
            });
        } catch (Exception ex) {
            throw new ServiceException("备份快照内容损坏，无法恢复");
        }
        templateMapper.update(null, new LambdaUpdateWrapper<PlanTemplate>()
                .eq(PlanTemplate::getTemplateId, template.getTemplateId())
                .set(PlanTemplate::getTemplateName, strOrDefault(snap.get("templateName"), template.getTemplateName()))
                .set(PlanTemplate::getCategory, strOrDefault(snap.get("category"), template.getCategory()))
                .set(PlanTemplate::getEventType, strOrDefault(snap.get("eventType"), template.getEventType()))
                .set(PlanTemplate::getLevels, strNullable(snap.get("levels")))
                .set(PlanTemplate::getImpacts, strNullable(snap.get("impacts")))
                .set(PlanTemplate::getImpactScope, strNullable(snap.get("impactScope")))
                .set(PlanTemplate::getRoads, strNullable(snap.get("roads")))
                .set(PlanTemplate::getDirection, strNullable(snap.get("direction")))
                .set(PlanTemplate::getRegion, strNullable(snap.get("region")))
                .set(PlanTemplate::getEnvFactors, strNullable(snap.get("envFactors")))
                .set(PlanTemplate::getKeywords, strNullable(snap.get("keywords")))
                .set(PlanTemplate::getDescription, strNullable(snap.get("description")))
                // 彻底取消跨机构共享模板：快照恢复后共享范围恒为本级 LOCAL
                .set(PlanTemplate::getShareScope, "LOCAL")
                .set(PlanTemplate::getStatus, "DRAFT")
                .set(PlanTemplate::getNodesJson, strNullable(snap.get("nodesJson")))
                .set(PlanTemplate::getTasksJson, strNullable(snap.get("tasksJson")))
                .set(PlanTemplate::getResourcesJson, strNullable(snap.get("resourcesJson")))
                .set(PlanTemplate::getStaffJson, strNullable(snap.get("staffJson")))
                .set(PlanTemplate::getVariablesJson, strNullable(snap.get("variablesJson"))));
        writeLog(template, "RESTORE",
                "从备份快照 #" + backupId + "（版本 " + strOrDefault(backup.getVersion(), "-") + "）恢复模板内容");
    }

    public PlanTemplateBackup getDownloadableBackup(Long backupId) {
        PlanTemplateBackup backup = backupMapper.selectById(backupId);
        if (backup == null || !support.readableOrgIds().contains(backup.getOrgId())) {
            throw new ServiceException("备份快照不存在或无权下载");
        }
        return backup;
    }

    private PlanTemplate requireReadableTemplate(Long id) {
        PlanTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw new ServiceException("模板不存在");
        }
        boolean readable = support.readableOrgIds().contains(template.getOrgId());
        if (!readable) {
            throw new ServiceException("模板不存在或无权查看");
        }
        return template;
    }

    private PlanTemplate requireLocalTemplate(Long id) {
        PlanTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw new ServiceException("模板不存在");
        }
        if (!Objects.equals(support.currentOrgId(), template.getOrgId())) {
            throw new ServiceException("只能维护本机构的模板");
        }
        return template;
    }

    private void writeLog(PlanTemplate template, String action, String note) {
        PlanTemplateLog log = new PlanTemplateLog();
        log.setOrgId(template.getOrgId());
        log.setTemplateId(template.getTemplateId());
        log.setAction(action);
        log.setVersion(template.getVersion());
        log.setOperator(support.userName());
        log.setNote(note);
        logMapper.insert(log);
    }

    private static String strNullable(Object val) {
        return val == null ? null : String.valueOf(val);
    }

    private static String strOrDefault(Object val, String fallback) {
        if (val == null) {
            return fallback;
        }
        String s = String.valueOf(val);
        return StringUtils.hasText(s) ? s : fallback;
    }
}
