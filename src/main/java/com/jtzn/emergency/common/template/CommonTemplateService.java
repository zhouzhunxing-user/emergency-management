package com.jtzn.emergency.common.template;

import java.util.Map;

/**
 * 标准跨模块文案模板接口：通知标题/内容、报告摘要段、导入表头。
 * <p>
 * 应急值守、应急评估、数据可视化等模块只依赖本接口，不再反向依赖应急资源模块，
 * 从根上切断「应急值守 ↔ 应急资源」的循环依赖。实现类仍为资源模块的
 * {@code TemplateService}（按机构优先、全局兜底）。
 */
public interface CommonTemplateService {

    /**
     * 渲染通知标题。
     *
     * @param orgId 机构ID
     * @param code  场景编码
     * @param vars  变量
     * @return 标题，无模板时返回 null
     */
    String title(Long orgId, String code, Map<String, String> vars);

    /**
     * 渲染通知内容。
     *
     * @param orgId 机构ID
     * @param code  场景编码
     * @param vars  变量
     * @return 内容，无模板时返回 null
     */
    String content(Long orgId, String code, Map<String, String> vars);

    /**
     * 渲染报告摘要段。
     *
     * @param orgId 机构ID
     * @param code  报告模板编码
     * @param vars  变量
     * @return 摘要，无模板时返回 null
     */
    String report(Long orgId, String code, Map<String, String> vars);

    /**
     * 导入模板表头。
     *
     * @param orgId 机构ID
     * @param code  模板编码
     * @return 表头文本
     */
    String headers(Long orgId, String code);

    /**
     * 按变量渲染模板文本。
     *
     * @param template 模板文本
     * @param vars     变量
     * @return 渲染结果
     */
    String render(String template, Map<String, String> vars);
}
