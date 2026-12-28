package com.jtzn.emergency.evaluation.support;

/**
 * 评估模块权限表达式常量：统一读权限集合与评分写权限集合，避免各控制器口径分裂。
 * <p>
 * 读权限放宽到 6 个评估子页菜单权限，保证只授某一子页的自定义角色不再 403；
 * 写权限包含体系/能力/预案评估的评分权与灾害损失的成本、损失编辑权。
 */
public final class EvalPermissions {

    /** 评估模块全部读接口放行集合 */
    public static final String READ_ALL = "hasAnyAuthority('eval:task:view', "
            + "'emg:evaluation:overview:list', 'emg:evaluation:system:list', "
            + "'emg:evaluation:capability:list', 'emg:evaluation:plan:list', "
            + "'emg:evaluation:effect:list', 'emg:evaluation:loss:list')";

    /** 评分与结论保存权限：体系/能力/预案评估、成本编辑、损失编辑任一即可 */
    public static final String WRITE_SCORE = "hasAnyAuthority('eval:task:score', 'eval:cost:edit', 'eval:loss:edit')";

    /** 删除草稿评估任务权限：有评分/成本/损失编辑权或任务确认权任一即可（业务层仅放行草稿/历史已取消状态且受本机构隔离） */
    public static final String DELETE_TASK = "hasAnyAuthority('eval:task:score', 'eval:cost:edit', 'eval:loss:edit', 'eval:task:confirm')";

    /**
     * 评估任务分页：额外放行仅配报告生成权的角色，便于其拉取可选评估任务列表。
     */
    public static final String READ_TASK_PAGE = "hasAnyAuthority('eval:task:view', "
            + "'emg:evaluation:overview:list', 'emg:evaluation:system:list', "
            + "'emg:evaluation:capability:list', 'emg:evaluation:plan:list', "
            + "'emg:evaluation:effect:list', 'emg:evaluation:loss:list', "
            + "'visual:report:generate')";

    private EvalPermissions() {
    }
}
