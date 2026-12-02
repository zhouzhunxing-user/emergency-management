package com.jtzn.emergency.plan.service;

import cn.hutool.core.text.csv.CsvUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanTemplate;
import com.jtzn.emergency.plan.entity.PlanTemplateFeedback;
import com.jtzn.emergency.plan.entity.PlanTemplateLog;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateFeedbackMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateLogMapper;
import com.jtzn.emergency.plan.mapper.PlanTemplateMapper;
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
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 应急预案模板：结构维护、发布停用、修改留痕与使用反馈。
 */
@Service
@RequiredArgsConstructor
public class PlanTemplateService {

    private final PlanTemplateMapper templateMapper;
    private final PlanTemplateLogMapper logMapper;
    private final PlanTemplateFeedbackMapper feedbackMapper;
    private final PlanDocMapper planDocMapper;
    private final PlanSupport support;

    public List<PlanTemplate> list(String keyword, String eventType, String status) {
        String key = keyword == null ? "" : keyword.strip();
        List<PlanTemplate> list = templateMapper.selectList(new LambdaQueryWrapper<PlanTemplate>()
                .in(PlanTemplate::getOrgId, support.readableOrgIds())
                .eq(StringUtils.hasText(status), PlanTemplate::getStatus, status)
                .eq(StringUtils.hasText(eventType), PlanTemplate::getEventType, eventType)
                .orderByDesc(PlanTemplate::getUpdateTime));
        return list.stream().filter(item -> key.isEmpty() || contains(item.getTemplateName(), key)
                        || contains(item.getTemplateCode(), key) || contains(item.getKeywords(), key))
                .peek(item -> item.setOrgName(support.orgName(item.getOrgId())))
                .toList();
    }

    public PlanTemplate detail(Long id) {
        PlanTemplate template = require(id);
        if (!support.readableOrgIds().contains(template.getOrgId())) {
            throw new ServiceException("模板不存在或无权查看");
        }
        template.setNodes(support.parseList(template.getNodesJson(), PlanNode.class));
        template.setTasks(support.parseList(template.getTasksJson(), PlanTask.class));
        template.setResources(support.parseList(template.getResourcesJson(), PlanResourceRef.class));
        template.setStaff(support.parseList(template.getStaffJson(), PlanStaffRule.class));
        template.setVariables(support.parseList(template.getVariablesJson(),
                com.jtzn.emergency.plan.pojo.PlanVariable.class));
        template.setOrgName(support.orgName(template.getOrgId()));
        return template;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(PlanTemplate request) {
        support.assertLocalWrite();
        validate(request);
        fillJson(request);
        if (request.getTemplateId() == null) {
            request.setOrgId(support.currentOrgId());
            request.setTemplateCode(StringUtils.hasText(request.getTemplateCode()) ? request.getTemplateCode()
                    : support.nextNoByMaxId("MB", maxTemplateId()));
            request.setVersion(StringUtils.hasText(request.getVersion()) ? request.getVersion() : "V1.0");
            request.setStatus("DRAFT");
            request.setUsageCount(0);
            request.setOwnerName(support.userName());
            templateMapper.insert(request);
            writeLog(request, "CREATE", "新增模板");
            return request.getTemplateId();
        }
        PlanTemplate entity = require(request.getTemplateId());
        if (!Objects.equals(support.currentOrgId(), entity.getOrgId())) {
            throw new ServiceException("只能修改本机构的模板");
        }
        if ("DISABLED".equals(entity.getStatus())) {
            throw new ServiceException("已停用模板需先启用后再修改");
        }
        request.setOrgId(entity.getOrgId());
        request.setTemplateCode(entity.getTemplateCode());
        boolean wasPublished = "PUBLISHED".equals(entity.getStatus());
        request.setStatus(wasPublished ? "DRAFT" : entity.getStatus());
        request.setOwnerName(entity.getOwnerName());
        request.setUsageCount(entity.getUsageCount());
        request.setVersion(nextVersion(entity.getVersion()));
        templateMapper.updateById(request);
        writeLog(request, "UPDATE", wasPublished ? "模板修改，需重新发布后生效"
                : "模板内容修改，版本升至 " + request.getVersion());
        return entity.getTemplateId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void publish(Long id, LocalDate effectiveDate) {
        support.assertLocalWrite();
        PlanTemplate template = requireLocal(id);
        if (!"DRAFT".equals(template.getStatus()) && !"DISABLED".equals(template.getStatus())) {
            throw new ServiceException("仅草稿或已停用模板可发布");
        }
        if (template.getNodesJson() == null || support.parseList(template.getNodesJson(), PlanNode.class).isEmpty()) {
            throw new ServiceException("模板缺少处置流程节点，不能发布");
        }
        template.setStatus("PUBLISHED");
        template.setEffectiveDate(effectiveDate == null ? LocalDate.now() : effectiveDate);
        templateMapper.updateById(template);
        writeLog(template, "PUBLISH", "发布模板");
        support.notifyByPermission(template.getOrgId(), "PLAN_TEMPLATE_PUBLISHED", "plan:doc:create",
                "PLAN_TEMPLATE", template.getTemplateId(), "/plan/templates",
                "PLAN_TEMPLATE_PUBLISHED:%d:%s".formatted(template.getTemplateId(), template.getVersion()),
                support.vars("orgName", support.orgName(template.getOrgId()),
                        "templateName", template.getTemplateName(),
                        "templateCode", template.getTemplateCode(),
                        "version", template.getVersion()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void disable(Long id) {
        support.assertLocalWrite();
        PlanTemplate template = requireLocal(id);
        if (!"PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("仅已发布模板可停用");
        }
        template.setStatus("DISABLED");
        templateMapper.updateById(template);
        writeLog(template, "DISABLE", "停用模板");
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        support.assertLocalWrite();
        PlanTemplate template = requireLocal(id);
        if ("PUBLISHED".equals(template.getStatus())) {
            throw new ServiceException("已发布模板不能删除，请先停用");
        }
        long used = planDocMapper.selectCount(new LambdaQueryWrapper<PlanDoc>()
                .eq(PlanDoc::getTemplateId, id));
        if (used > 0) {
            throw new ServiceException("该模板已被预案引用，不能删除");
        }
        logMapper.delete(new LambdaQueryWrapper<PlanTemplateLog>()
                .eq(PlanTemplateLog::getTemplateId, id));
        feedbackMapper.delete(new LambdaQueryWrapper<PlanTemplateFeedback>()
                .eq(PlanTemplateFeedback::getTemplateId, id));
        templateMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void addFeedback(Long id, PlanTemplateFeedback request) {
        support.assertLocalWrite();
        PlanTemplate template = requireLocal(id);
        if (request.getScore() != null
                && (request.getScore().compareTo(BigDecimal.ONE) < 0
                || request.getScore().compareTo(BigDecimal.valueOf(5)) > 0)) {
            throw new ServiceException("评分需在 1—5 之间");
        }
        request.setFeedbackId(null);
        request.setOrgId(template.getOrgId());
        request.setTemplateId(id);
        request.setUserName(support.userName());
        request.setFeedbackDate(request.getFeedbackDate() == null ? LocalDate.now() : request.getFeedbackDate());
        feedbackMapper.insert(request);
        writeLog(template, "FEEDBACK", "提交模板使用反馈");
    }

    public List<PlanTemplateLog> logs(Long id) {
        require(id);
        return logMapper.selectList(new LambdaQueryWrapper<PlanTemplateLog>()
                .eq(PlanTemplateLog::getTemplateId, id)
                .orderByDesc(PlanTemplateLog::getLogId));
    }

    public List<PlanTemplateFeedback> feedbacks(Long id) {
        require(id);
        return feedbackMapper.selectList(new LambdaQueryWrapper<PlanTemplateFeedback>()
                .eq(PlanTemplateFeedback::getTemplateId, id)
                .orderByDesc(PlanTemplateFeedback::getFeedbackId));
    }

    public String exportLogsCsv(Long id) {
        PlanTemplate template = detail(id);
        StringWriter output = new StringWriter();
        try (var csv = CsvUtil.getWriter(output)) {
            csv.writeLine("模板编号", template.getTemplateCode(), "模板名称", template.getTemplateName());
            csv.writeLine("序号", "时间", "动作", "版本", "操作人", "说明");
            List<PlanTemplateLog> logs = logs(id);
            for (int i = 0; i < logs.size(); i++) {
                PlanTemplateLog log = logs.get(i);
                csv.writeLine(String.valueOf(i + 1),
                        log.getCreateTime() == null ? "" : log.getCreateTime().toString(),
                        actionText(log.getAction()), safe(log.getVersion()), safe(log.getOperator()),
                        safe(log.getNote()));
            }
        }
        return output.toString();
    }

    /**
     * 事件匹配可用的已发布模板。
     */
    public List<PlanTemplate> publishedForMatch(Long orgId, String eventType) {
        return templateMapper.selectList(new LambdaQueryWrapper<PlanTemplate>()
                .eq(PlanTemplate::getOrgId, orgId)
                .eq(PlanTemplate::getStatus, "PUBLISHED")
                .eq(StringUtils.hasText(eventType), PlanTemplate::getEventType, eventType)
                .orderByDesc(PlanTemplate::getUsageCount));
    }

    public void incrementUsage(Long id) {
        PlanTemplate template = templateMapper.selectById(id);
        if (template == null) {
            return;
        }
        template.setUsageCount((template.getUsageCount() == null ? 0 : template.getUsageCount()) + 1);
        templateMapper.updateById(template);
    }

    private void validate(PlanTemplate request) {
        if (!StringUtils.hasText(request.getTemplateName())) {
            throw new ServiceException("模板名称不能为空");
        }
        if (!StringUtils.hasText(request.getCategory())) {
            throw new ServiceException("请选择预案类型");
        }
        if (!StringUtils.hasText(request.getEventType())) {
            throw new ServiceException("请选择事件类别");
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
    }

    private void fillJson(PlanTemplate request) {
        request.setNodesJson(support.toJson(request.getNodes()));
        request.setTasksJson(support.toJson(request.getTasks()));
        request.setResourcesJson(support.toJson(request.getResources()));
        request.setStaffJson(support.toJson(request.getStaff()));
        request.setVariablesJson(support.toJson(request.getVariables()));
    }

    private PlanTemplate require(Long id) {
        PlanTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw new ServiceException("模板不存在");
        }
        return template;
    }

    private Long maxTemplateId() {
        List<PlanTemplate> last = templateMapper.selectList(new LambdaQueryWrapper<PlanTemplate>()
                .orderByDesc(PlanTemplate::getTemplateId)
                .last("LIMIT 1"));
        return last.isEmpty() ? null : last.get(0).getTemplateId();
    }

    private PlanTemplate requireLocal(Long id) {
        PlanTemplate template = require(id);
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

    private String actionText(String action) {
        return switch (action == null ? "" : action) {
            case "CREATE" -> "新增";
            case "UPDATE" -> "修改";
            case "PUBLISH" -> "发布";
            case "DISABLE" -> "停用";
            case "FEEDBACK" -> "反馈";
            default -> action;
        };
    }

    private boolean contains(String source, String key) {
        return source != null && source.contains(key);
    }

    private String safe(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
