package com.jtzn.emergency.system.service.impl;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 机构默认角色基线：新建机构时据此创建「管理员 / 值班长 / 值班员」三个角色并授权。
 * <p>
 * 值守与业务配置部分以 V62__duty_role_permission_baseline.sql 为基础，
 * V66 起交接班办理按钮只给值班长、管理员只保留查看与导出，改动须同步两处。
 * 系统管理部分管理员仅保留用户/机构/角色/部门/审计、本机构菜单覆写与字典数据维护，
 * 菜单新增/删除、删除机构、平台级定时任务与全局考勤同步批次均收归平台超管，
 * 改动须同步 V157 迁移脚本。
 * 无权限码的顶级目录由菜单查询自动附带，不在此列。
 */
final class OrgRoleBaseline {

    static final String BUSINESS_ADMIN = "BUSINESS_ADMIN";
    static final String DUTY_LEADER = "DUTY_LEADER";
    static final String DUTY_OPERATOR = "DUTY_OPERATOR";

    private static final String DASHBOARD = "emg:dashboard:view";
    /** 全局考勤同步批次仅系统管理员可见 */
    private static final String SYNC_LOG = "emg:duty:attendance:sync-log";
    /** 平台级定时任务管理仅系统管理员可见 */
    private static final String GLOBAL_JOB = "emg:config:job:global";
    /** 机构管理员可查看并覆写本机构菜单、维护本机构字典数据，但不能新增/删除平台菜单模板与机构 */
    private static final Set<String> ADMIN_EXCLUDED_SYS = Set.of(
            "sys:org:create", "sys:org:delete", "sys:menu:create", "sys:menu:delete");
    /** 交接班办理按钮只给值班长，管理员只保留查看与导出 */
    private static final Set<String> HANDOVER_LEADER_ONLY = Set.of(
            "emg:duty:handover:create", "emg:duty:handover:sign",
            "emg:duty:handover:assign", "emg:duty:handover:delete");

    /** 评估模块查看权限：值班长、值班员与管理员共有的页面与只读按钮 */
    private static final Set<String> EVAL_VIEW = Set.of(
            "emg:evaluation:overview:list", "emg:evaluation:system:list",
            "emg:evaluation:capability:list", "emg:evaluation:plan:list",
            "emg:evaluation:effect:list", "emg:evaluation:loss:list",
            "eval:export", "eval:task:view", "eval:indicator:view", "eval:setting:view");

    private static final Set<String> ADMIN_EXACT = Set.of(
            DASHBOARD, "sys:system:view", "emg:approval:center:list", "emg:approval:center:handle");
    private static final Set<String> ADMIN_FAMILIES = Set.of(
            "sys:user:", "sys:org:", "sys:role:", "sys:dept:", "sys:audit:", "sys:menu:", "sys:dict:");

    /** 值班长：本班运行管理。排班只做“设置组长”，生成/调整/发布/撤回留给管理员 */
    private static final Set<String> LEADER_DUTY = Set.of(
            "emg:duty:schedule:list", "emg:duty:schedule:leader", "emg:duty:schedule:export",
            "emg:duty:attendance:list", "emg:duty:attendance:handle", "emg:duty:attendance:export",
            "emg:duty:attendance:apply", "emg:duty:attendance:approve",
            "emg:duty:attendance:assess", "emg:duty:attendance:makeup",
            "emg:duty:attendance:registry:list", "emg:duty:attendance:registry:edit", "emg:duty:attendance:registry:export",
            "emg:duty:record:list", "emg:duty:record:view", "emg:duty:record:create", "emg:duty:record:edit",
            "emg:duty:record:delete", "emg:duty:record:process", "emg:duty:record:assign", "emg:duty:record:focus",
            "emg:duty:record:archive", "emg:duty:record:export", "emg:duty:record:attachment", "emg:duty:record:review",
            "emg:duty:document:list", "emg:duty:document:create", "emg:duty:document:approve", "emg:duty:document:distribute",
            "emg:duty:document:export", "emg:duty:document:attachment",
            "emg:duty:comm:list", "emg:duty:comm:register",
            "emg:duty:comm:call", "emg:duty:comm:monitor",
            "emg:duty:complaint:dispatch", "emg:duty:complaint:work",
            "emg:duty:directory:list", "emg:duty:directory:edit", "emg:duty:directory:export",
            "emg:duty:transfer:dispatch", "emg:duty:transfer:approve", "emg:duty:transfer:work",
            "emg:duty:patrol:list", "emg:duty:patrol:report", "emg:duty:patrol:create", "emg:duty:patrol:assign",
            "emg:duty:patrol:review", "emg:duty:patrol:stats",
            "emg:duty:assurance:list", "emg:duty:assurance:create", "emg:duty:assurance:assign",
            "emg:duty:assurance:work", "emg:duty:assurance:accept", "emg:duty:assurance:export",
            "emg:duty:handover:list", "emg:duty:handover:create", "emg:duty:handover:sign", "emg:duty:handover:assign",
            "emg:duty:handover:export", "emg:duty:handover:delete", "emg:duty:handover:stats",
            "emg:duty:handover:feedback");

    private static final Set<String> LEADER_EXTRA = Set.of(DASHBOARD, "sys:system:view", "sys:audit:list", "sys:audit:export",
            "emg:approval:center:list", "emg:approval:center:handle",
            "emg:visual:dashboard:list", "emg:visual:query:list", "emg:visual:analysis:list",
            "emg:visual:map:list", "emg:visual:report:list",
            "visual:export", "visual:report:list", "visual:report:export");

    /** 值班长：资源查看、审批与共享导出 */
    private static final Set<String> RESOURCE_LEADER = Set.of(
            "resource:overview:view", "resource:overview:export", "resource:ledger:view",
            "resource:material:list", "resource:knowledge:list",
            "resource:stock:approve", "resource:transfer:approve", "resource:transfer:sign",
            "resource:transfer:return", "resource:check:approve", "resource:share:export",
            "resource:staff:export", "resource:transport:export", "resource:transfer:exception");

    /** 值班员：资源查看、调拨申请与出入库登记 */
    private static final Set<String> RESOURCE_OPERATOR = Set.of(
            "resource:overview:view", "resource:ledger:view", "resource:material:list",
            "resource:knowledge:list", "resource:transfer:create", "resource:stock:in", "resource:stock:out",
            "resource:transfer:exception");

    /** 值班长：预案查看、审核发布、事件匹配生成推送与回溯评价 */
    private static final Set<String> PLAN_LEADER = Set.of(
            "plan:doc:list", "plan:doc:approve", "plan:doc:publish", "plan:doc:export",
            "plan:template:list", "plan:template:feedback", "plan:template:approve", "plan:template:apply",
            "plan:event:list", "plan:event:confirm", "plan:event:generate", "plan:event:push",
            "plan:event:review", "plan:event:close",
            "plan:trace:view", "plan:trace:export", "event:outcome:edit", "event:link",
            "plan:event:match", "plan:case:export", "plan:drill:list");

    /** 值班员：预案查看、编制提交与事件登记 */
    private static final Set<String> PLAN_OPERATOR = Set.of(
            "plan:doc:list", "plan:doc:compose", "plan:doc:create", "plan:doc:edit", "plan:doc:submit",
            "plan:doc:export", "plan:template:list", "plan:template:apply", "plan:event:list", "plan:event:create",
            "plan:trace:view", "plan:trace:export", "event:link", "plan:event:match", "plan:drill:list");

    /** 值班员：执行层。能看排班和交接班，能登记/办理/上报，不能审核、归档、分派、签字 */
    private static final Set<String> OPERATOR = Set.of(
            DASHBOARD, "emg:approval:center:list",
            "emg:visual:dashboard:list", "emg:visual:query:list", "emg:visual:analysis:list",
            "emg:visual:map:list", "emg:visual:report:list",
            "visual:export", "visual:report:list", "visual:report:export",
            "emg:duty:schedule:list",
            "emg:duty:attendance:list", "emg:duty:attendance:apply",
            "emg:duty:record:list", "emg:duty:record:view", "emg:duty:record:create", "emg:duty:record:edit",
            "emg:duty:record:delete", "emg:duty:record:process", "emg:duty:record:assign", "emg:duty:record:export",
            "emg:duty:record:attachment",
            "emg:duty:document:list", "emg:duty:document:create", "emg:duty:document:distribute",
            "emg:duty:document:attachment",
            "emg:duty:comm:list", "emg:duty:comm:register", "emg:duty:comm:call",
            "emg:duty:complaint:work",
            "emg:duty:directory:list", "emg:duty:directory:edit", "emg:duty:directory:export",
            "emg:duty:transfer:dispatch", "emg:duty:transfer:work",
            "emg:duty:patrol:list", "emg:duty:patrol:report",
            "emg:duty:assurance:list", "emg:duty:assurance:work",
            "emg:duty:handover:list");

    /**
     * 默认角色定义。
     *
     * @param code       角色编码，业务代码按此编码识别角色，不可随意改动
     * @param nameSuffix 角色名后缀，前缀取机构名称
     * @param dataScope  数据范围：1全部，2本单位，3本单位及下级，4仅本人
     * @param remark     备注
     * @param perms      该角色拥有的菜单权限码判定
     */
    record Role(String code, String nameSuffix, int dataScope, String remark, Predicate<String> perms) {
    }

    static final List<Role> ROLES = List.of(
            new Role(BUSINESS_ADMIN, "管理员", 2, "本级全部权限", OrgRoleBaseline::adminPerms),
            new Role(DUTY_LEADER, "值班长", 2, "本级值守监督",
                    perms -> LEADER_DUTY.contains(perms) || LEADER_EXTRA.contains(perms)
                            || RESOURCE_LEADER.contains(perms) || PLAN_LEADER.contains(perms)
                            || EVAL_VIEW.contains(perms)),
            new Role(DUTY_OPERATOR, "值班员", 4, "本级本人事项",
                    perms -> OPERATOR.contains(perms) || RESOURCE_OPERATOR.contains(perms)
                            || PLAN_OPERATOR.contains(perms) || EVAL_VIEW.contains(perms)));

    private OrgRoleBaseline() {
    }

    /** 管理员：值守、资源、预案、评估、可视化与业务配置按钮（全局考勤同步批次、平台级定时任务、交接班办理按钮除外）+ 系统管理（不含菜单新增/删除与机构增删） */
    private static boolean adminPerms(String perms) {
        if (ADMIN_EXACT.contains(perms)) {
            return true;
        }
        if (perms.startsWith("sys:")) {
            return !ADMIN_EXCLUDED_SYS.contains(perms)
                    && ADMIN_FAMILIES.stream().anyMatch(perms::startsWith);
        }
        return (perms.startsWith("emg:duty:") && !SYNC_LOG.equals(perms)
                && !HANDOVER_LEADER_ONLY.contains(perms))
                || (perms.startsWith("emg:config:") && !GLOBAL_JOB.equals(perms))
                || perms.startsWith("resource:") || perms.startsWith("plan:") || perms.startsWith("event:")
                || perms.startsWith("emg:evaluation:") || perms.startsWith("eval:")
                || perms.startsWith("emg:visual:") || perms.startsWith("visual:");
    }
}
