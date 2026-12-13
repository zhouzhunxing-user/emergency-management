package com.jtzn.emergency.resource.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.common.template.CommonTemplateService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.resource.entity.ResourceTemplate;
import com.jtzn.emergency.resource.mapper.ResourceTemplateMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 业务模板统一服务：通知标题/内容、导入表头，按机构优先、全局兜底。
 */
@Service
@RequiredArgsConstructor
public class TemplateService implements CommonTemplateService {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

    /** 合法模板类型：通知 / 导入 / 预案 / 报告，报告类模板已正式启用。 */
    private static final Set<String> TEMPLATE_TYPES = Set.of("NOTICE", "IMPORT", "PLAN", "REPORT");

    private final ResourceTemplateMapper templateMapper;
    private final ResourceSupport support;

    public List<ResourceTemplate> list(String type) {
        return templateMapper.selectList(new LambdaQueryWrapper<ResourceTemplate>()
                .and(wrapper -> wrapper.eq(ResourceTemplate::getOrgId, 0L)
                        .or().eq(ResourceTemplate::getOrgId, support.currentOrgId()))
                .eq(StringUtils.hasText(type), ResourceTemplate::getTemplateType, type)
                .orderByAsc(ResourceTemplate::getTemplateType)
                .orderByAsc(ResourceTemplate::getTemplateCode)
                .orderByDesc(ResourceTemplate::getOrgId));
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(ResourceTemplate request) {
        support.assertLocalWrite();
        if (!StringUtils.hasText(request.getTemplateType()) || !StringUtils.hasText(request.getTemplateCode())
                || !StringUtils.hasText(request.getTemplateName())) {
            throw new ServiceException("模板类型、编码和名称不能为空");
        }
        String type = request.getTemplateType().strip();
        if (!TEMPLATE_TYPES.contains(type)) {
            throw new ServiceException("模板类型不合法，仅支持通知/导入/预案/报告四类模板");
        }
        request.setTemplateType(type);
        request.setTemplateCode(request.getTemplateCode().strip());
        try {
            if (request.getTemplateId() == null) {
                request.setOrgId(support.currentOrgId());
                request.setEnabled(request.getEnabled() == null ? 1 : request.getEnabled());
                templateMapper.insert(request);
                return request.getTemplateId();
            }
            ResourceTemplate entity = templateMapper.selectById(request.getTemplateId());
            if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
                throw new ServiceException("全局模板只读，不能修改");
            }
            request.setOrgId(entity.getOrgId());
            templateMapper.updateById(request);
            return entity.getTemplateId();
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            // uk_template_code(org_id, template_type, template_code) 冲突时给出可读提示，避免 500
            throw new ServiceException("当前机构已存在相同类型的模板编码，请检查");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        support.assertLocalWrite();
        ResourceTemplate entity = templateMapper.selectById(id);
        if (entity == null || !support.currentOrgId().equals(entity.getOrgId())) {
            throw new ServiceException("全局模板只读，不能删除");
        }
        // 逻辑删除后唯一键仍然占位，先把编码改写为「原名#D主键」释放编码，支持后续同编码重建
        templateMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ResourceTemplate>()
                .eq(ResourceTemplate::getTemplateId, id)
                .setSql("template_code = CONCAT(LEFT(template_code, 44), '#D', template_id)"));
        templateMapper.deleteById(id);
    }

    /**
     * 渲染通知标题。
     *
     * @param orgId 机构ID
     * @param code  场景编码
     * @param vars  变量
     * @return 标题，无模板时返回 null
     */
    @Override
    public String title(Long orgId, String code, Map<String, String> vars) {
        ResourceTemplate template = find(orgId, "NOTICE", code);
        return template == null ? null : render(template.getTitleTemplate(), vars);
    }

    /**
     * 渲染通知内容。
     *
     * @param orgId 机构ID
     * @param code  场景编码
     * @param vars  变量
     * @return 内容，无模板时返回 null
     */
    @Override
    public String content(Long orgId, String code, Map<String, String> vars) {
        ResourceTemplate template = find(orgId, "NOTICE", code);
        return template == null ? null : render(template.getContentTemplate(), vars);
    }

    /**
     * 渲染报告摘要段。
     *
     * @param orgId 机构ID
     * @param code  报告模板编码
     * @param vars  变量
     * @return 摘要，无模板时返回 null
     */
    @Override
    public String report(Long orgId, String code, Map<String, String> vars) {
        ResourceTemplate template = find(orgId, "REPORT", code);
        return template == null ? null : render(template.getContentTemplate(), vars);
    }

    /**
     * 导入模板表头，供导入校验使用。
     *
     * @param orgId 机构ID
     * @param code  模板编码
     * @return 表头文本
     */
    @Override
    public String headers(Long orgId, String code) {
        ResourceTemplate template = find(orgId, "IMPORT", code);
        return template == null ? null : template.getHeaders();
    }

    @Override
    public String render(String template, Map<String, String> vars) {
        if (!StringUtils.hasText(template)) {
            return null;
        }
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String value = vars.getOrDefault(matcher.group(1), "");
            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private ResourceTemplate find(Long orgId, String type, String code) {
        List<ResourceTemplate> list = templateMapper.selectList(new LambdaQueryWrapper<ResourceTemplate>()
                .eq(ResourceTemplate::getTemplateType, type)
                .eq(ResourceTemplate::getTemplateCode, code)
                .in(ResourceTemplate::getOrgId, List.of(0L, orgId))
                .eq(ResourceTemplate::getEnabled, 1)
                .orderByDesc(ResourceTemplate::getOrgId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    private boolean isGlobal(ResourceTemplate template) {
        return template != null && Objects.equals(template.getOrgId(), 0L);
    }
}
