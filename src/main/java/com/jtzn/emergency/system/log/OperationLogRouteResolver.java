package com.jtzn.emergency.system.log;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 操作日志路由解析：按请求路径与方法推导模块、动作、对象类型，并判断是否需要留痕。
 */
@Component
public class OperationLogRouteResolver {

    /** 只读查询路径后缀，不参与留痕 */
    private static final Set<String> READ_SUFFIXES = Set.of("page", "list", "summary", "options", "candidates",
            "preview", "detail", "tree", "statistics", "stats", "trend", "assignee-options", "leader-candidates",
            "group", "region-risk", "analyze");

    /** 有业务含义的访问入口；选项、轮询、审计自身查询及公开查询不采集。 */
    private static final Set<String> ACCESSED_GETS = Set.of("/dashboard/summary", "/emgDutySchedule",
            "/emgDutyAttendance/daily", "/emgDutyAttendance/list", "/emgDutyAttendance/exceptions",
            "/emgDutyAttendance/applications", "/emgDutyCall/list", "/emgDutyCall/voice-stats",
            "/emgDutyComplaint/list", "/emgDutyDirectory/employees", "/emgDutyDirectory/contacts",
            "/emgDutyPatrol/list", "/emgDutyConfig/patrol-plans", "/emgDutyAssurance/list",
            "/emgDutyTransfer/list", "/emgDutyDocument/list", "/emgDutyDocument/page");

    /** 不需要留痕的前缀 */
    private static final List<String> IGNORED_PREFIXES = List.of("/sys/auth/");

    /** 路径前缀对应的模块与对象类型，按最长前缀匹配 */
    private static final Map<String, String[]> ROUTES = new LinkedHashMap<>();

    /** 路径后缀对应的动作，按顺序匹配 */
    private static final Map<String, String> ACTIONS = new LinkedHashMap<>();

    static {
        ROUTES.put("/dashboard", new String[]{"工作台", "概览"});
        ROUTES.put("/emgDutyRecord", new String[]{"信息记录", "值班记录"});
        ROUTES.put("/emgDutySchedule", new String[]{"值班安排", "排班方案"});
        ROUTES.put("/emgDutyHandover", new String[]{"交接班", "交接单"});
        ROUTES.put("/emgDutyCall", new String[]{"通信受理", "通话记录"});
        ROUTES.put("/emgDutyTransfer", new String[]{"通信受理", "转接任务"});
        ROUTES.put("/emgDutyDocument", new String[]{"信息记录", "收发文"});
        ROUTES.put("/emgDutyDirectory", new String[]{"通信受理", "通讯录"});
        ROUTES.put("/emgDutyComplaint", new String[]{"通信受理", "投诉工单"});
        ROUTES.put("/emgDutyPatrol/cameras", new String[]{"日常巡查", "视频点位"});
        ROUTES.put("/emgDutyPatrol", new String[]{"日常巡查", "巡查任务"});
        ROUTES.put("/emgDutyAttendance/registry/people", new String[]{"考勤管理", "人员台账"});
        ROUTES.put("/emgDutyAttendance/registry/devices", new String[]{"考勤管理", "设备台账"});
        ROUTES.put("/emgDutyAttendance/applications", new String[]{"考勤管理", "考勤申请"});
        ROUTES.put("/emgDutyConfig/patrol-plans", new String[]{"业务配置", "巡查计划"});
        ROUTES.put("/emgDutyAttendance", new String[]{"考勤管理", "考勤记录"});
        ROUTES.put("/emgDutyConfig", new String[]{"业务配置", "值守配置"});
        ROUTES.put("/open/attendance", new String[]{"考勤管理", "考勤推送"});
        ROUTES.put("/open/integration", new String[]{"业务配置", "外部数据推送"});
        ROUTES.put("/emgIntegration", new String[]{"业务配置", "外部接入"});
        ROUTES.put("/emgAttachment", new String[]{"附件管理", "附件"});
        ROUTES.put("/emgApproval/flows", new String[]{"审批管理", "审批流程"});
        ROUTES.put("/emgApproval/instances", new String[]{"审批管理", "审批实例"});
        ROUTES.put("/emgApproval", new String[]{"审批管理", "审批记录"});
        // 应急资源 6 个入口
        ROUTES.put("/emgResourceLedger", new String[]{"应急资源", "资源台账"});
        ROUTES.put("/emgResourceLedger/orgs", new String[]{"应急资源", "应急机构"});
        ROUTES.put("/emgResourceLedger/org-links", new String[]{"应急资源", "机构协同"});
        ROUTES.put("/emgResourceLedger/teams", new String[]{"应急资源", "救援队伍"});
        ROUTES.put("/emgResourceLedger/staff", new String[]{"应急资源", "应急人员"});
        ROUTES.put("/emgResourceLedger/certs", new String[]{"应急资源", "人员资质"});
        ROUTES.put("/emgResourceLedger/tasks", new String[]{"应急资源", "人员任务"});
        ROUTES.put("/emgResourceLedger/experts", new String[]{"应急资源", "应急专家"});
        ROUTES.put("/emgResourceLedger/companies", new String[]{"应急资源", "运输企业"});
        ROUTES.put("/emgResourceLedger/vehicles", new String[]{"应急资源", "运输车辆"});
        ROUTES.put("/emgResourceLedger/drivers", new String[]{"应急资源", "驾驶员"});
        ROUTES.put("/emgResourceMaterial", new String[]{"应急资源", "应急物资"});
        ROUTES.put("/emgResourceKnowledge", new String[]{"应急资源", "知识共享"});
        ROUTES.put("/emgResourceOverview", new String[]{"应急资源", "资源总览"});
        ROUTES.put("/emgResourceSetting", new String[]{"应急资源", "资源配置"});
        ROUTES.put("/emgResourceAttachment", new String[]{"应急资源", "资源附件"});
        // 应急预案 9 个入口
        ROUTES.put("/emgPlanDoc", new String[]{"应急预案", "应急预案"});
        ROUTES.put("/emgPlanEvent", new String[]{"应急预案", "应急事件"});
        ROUTES.put("/emgPlanTemplate", new String[]{"应急预案", "预案模板"});
        ROUTES.put("/emgPlanDrill", new String[]{"应急预案", "预案演练"});
        ROUTES.put("/emgPlanCase", new String[]{"应急预案", "应急案例"});
        ROUTES.put("/emgPlanRefDoc", new String[]{"应急预案", "参考文件"});
        ROUTES.put("/emgPlanOverview", new String[]{"应急预案", "预案总览"});
        ROUTES.put("/emgPlanSetting", new String[]{"应急预案", "预案配置"});
        ROUTES.put("/emgPlanAttachment", new String[]{"应急预案", "预案附件"});
        ROUTES.put("/emgEventOutcome", new String[]{"应急预案", "处置结果"});
        // 应急值守补充 3 个入口
        ROUTES.put("/emgDutyAssurance", new String[]{"应急值守", "保障任务"});
        ROUTES.put("/emgDutyNoticeRule", new String[]{"业务配置", "通知规则"});
        ROUTES.put("/emgDutyNotice", new String[]{"应急值守", "站内通知"});
        ROUTES.put("/emgEvalIndicator", new String[]{"应急评估", "指标体系"});
        ROUTES.put("/emgEvalSetting", new String[]{"应急评估", "评估设置"});
        ROUTES.put("/emgEvalTask", new String[]{"应急评估", "评估任务"});
        ROUTES.put("/emgEvalReplay", new String[]{"应急评估", "过程再现"});
        ROUTES.put("/emgEvalLoss", new String[]{"应急评估", "灾害损失"});
        ROUTES.put("/emgEvalStrategy", new String[]{"应急评估", "策略评估"});
        ROUTES.put("/emgVisualStat", new String[]{"数据可视化", "统计查询"});
        ROUTES.put("/emgVisualDashboard", new String[]{"数据可视化", "综合态势"});
        ROUTES.put("/emgVisualAnalysis", new String[]{"数据可视化", "数据分析"});
        ROUTES.put("/emgVisualRegion", new String[]{"数据可视化", "区域坐标"});
        ROUTES.put("/emgReport", new String[]{"报告管理", "评估报告"});
        ROUTES.put("/sys/user", new String[]{"系统管理", "用户"});
        ROUTES.put("/sys/org", new String[]{"系统管理", "机构"});
        ROUTES.put("/sys/dept", new String[]{"系统管理", "部门"});
        ROUTES.put("/sys/role", new String[]{"系统管理", "角色"});
        ROUTES.put("/sys/menu", new String[]{"系统管理", "菜单"});
        ROUTES.put("/sys/dict", new String[]{"系统管理", "字典"});
        ROUTES.put("/sys/audit", new String[]{"系统管理", "审计日志"});
        ROUTES.put("/sysScheduledJob", new String[]{"业务配置", "定时任务"});

        ACTIONS.put("/reset-password", "重置密码");
        ACTIONS.put("/export", "导出");
        ACTIONS.put("/archive", "归档");
        ACTIONS.put("/approval", "审批");
        // 审批与流转动作词典：避免 /approve、/reject 等全部落入「新增」
        ACTIONS.put("/audit", "审核");
        ACTIONS.put("/approve", "审核通过");
        ACTIONS.put("/reject", "审核退回");
        ACTIONS.put("/accept", "验收");
        ACTIONS.put("/return", "退回");
        ACTIONS.put("/cancel", "取消");
        ACTIONS.put("/close", "办结");
        ACTIONS.put("/finish", "完成");
        ACTIONS.put("/outbound", "出库");
        ACTIONS.put("/sign", "签收");
        ACTIONS.put("/guidance", "下发指导意见");
        ACTIONS.put("/distribution", "分发");
        ACTIONS.put("/acknowledge", "签收");
        ACTIONS.put("/actions", "办理");
        ACTIONS.put("/confirm", "签字确认");
        ACTIONS.put("/submit", "提交");
        ACTIONS.put("/publish", "发布");
        ACTIONS.put("/withdraw", "撤回");
        ACTIONS.put("/revoke", "撤回确认");
        ACTIONS.put("/assign", "转派");
        ACTIONS.put("/process", "处理");
        ACTIONS.put("/review", "复核");
        ACTIONS.put("/report", "上报");
        ACTIONS.put("/register", "登记");
        ACTIONS.put("/manual", "手工补录");
        ACTIONS.put("/complete", "确认正常");
        ACTIONS.put("/assignment", "设置岗位");
        ACTIONS.put("/import", "导入");
        ACTIONS.put("/generate", "生成");
        ACTIONS.put("/draft", "发起");
        ACTIONS.put("/focus", "关注");
        ACTIONS.put("/attachment", "上传附件");
        ACTIONS.put("/adjust", "调整");
        ACTIONS.put("/copy", "复制");
        ACTIONS.put("/leader", "设置组长");
        ACTIONS.put("/menus", "分配菜单");
        ACTIONS.put("/roles", "分配角色");
        ACTIONS.put("/password", "重置密码");
        ACTIONS.put("/override", "恢复默认");
        ACTIONS.put("/reset", "恢复默认");
        ACTIONS.put("/status", "启停");
        ACTIONS.put("/handle", "处理异常");
        ACTIONS.put("/cell", "调整");
        ACTIONS.put("/push", "推送");
        ACTIONS.put("/items", "添加事项");
        ACTIONS.put("/resync", "重同步");
        ACTIONS.put("/upload", "上传");
        ACTIONS.put("/dial", "发起外呼");
        ACTIONS.put("/answer", "接听");
        ACTIONS.put("/hangup", "挂断");
        ACTIONS.put("/control", "通话控制");
        ACTIONS.put("/conference", "电话会议");
        ACTIONS.put("/group-call", "发起群呼");
        ACTIONS.put("/transcribe", "语音转写");
        ACTIONS.put("/ignore", "忽略");
        ACTIONS.put("/makeup-planned", "补签");
        ACTIONS.put("/makeup", "补签");
        ACTIONS.put("/feedback", "提交反馈");
        ACTIONS.put("/link-event", "关联事件");
    }

    /**
     * 判断请求是否需要留痕：写请求、导出和主要业务访问；认证流程单独记录。
     *
     * @param httpMethod 请求方法
     * @param uri        请求路径
     * @return 是否需要留痕
     */
    public boolean shouldLog(String httpMethod, String uri) {
        if (!StringUtils.hasText(uri) || !StringUtils.hasText(httpMethod)) {
            return false;
        }
        for (String prefix : IGNORED_PREFIXES) {
            if (uri.startsWith(prefix)) {
                return false;
            }
        }
        String cleanUri = uri.endsWith("/") && uri.length() > 1 ? uri.substring(0, uri.length() - 1) : uri;
        if ("/open/complaints/progress".equals(cleanUri)) return false;
        if ("GET".equalsIgnoreCase(httpMethod)) {
            return cleanUri.endsWith("/export")
                    || cleanUri.endsWith("/export/word")
                    || cleanUri.endsWith("/export/pdf")
                    || cleanUri.endsWith("/print")
                    || isAccess(httpMethod, cleanUri);
        }
        if (isAccess(httpMethod, cleanUri)) return true;
        if ("POST".equalsIgnoreCase(httpMethod) && READ_SUFFIXES.contains(lastSegment(cleanUri))) {
            return false;
        }
        return "POST".equalsIgnoreCase(httpMethod) || "PUT".equalsIgnoreCase(httpMethod)
                || "DELETE".equalsIgnoreCase(httpMethod) || "PATCH".equalsIgnoreCase(httpMethod);
    }

    /** 是否为受审计的业务读取；使用精确路径，避免记录轮询、校验选项和公开请求。 */
    public boolean isAccess(String method, String uri) {
        if ("GET".equalsIgnoreCase(method)) {
            return ACCESSED_GETS.contains(uri)
                    || uri.matches("/emgDuty(Record|Complaint|Handover|Transfer|Document)/[0-9]+")
                    || uri.matches("/emgDutyPatrol/[0-9]+/reviews")
                    || uri.matches("/emgDuty(Record|Handover)/attachment/[0-9]+/download");
        }
        return "POST".equalsIgnoreCase(method)
                && ("/emgDutyRecord/page".equals(uri) || "/emgDutyHandover/page".equals(uri));
    }

    /**
     * 推导模块名称。
     *
     * @param uri 请求路径
     * @return 模块名称
     */
    public String moduleOf(String uri) {
        String[] route = match(uri);
        return route == null ? "系统" : route[0];
    }

    /**
     * 推导对象类型。
     *
     * @param uri 请求路径
     * @return 对象类型
     */
    public String objectTypeOf(String uri) {
        String[] route = match(uri);
        return route == null ? null : route[1];
    }

    /**
     * 推导动作名称。
     *
     * @param httpMethod 请求方法
     * @param uri        请求路径
     * @return 动作名称
     */
    public String actionOf(String httpMethod, String uri) {
        String cleanUri = uri.endsWith("/") && uri.length() > 1 ? uri.substring(0, uri.length() - 1) : uri;
        if (isAccess(httpMethod, cleanUri)) return cleanUri.endsWith("/download") ? "下载附件" : "访问";
        if (cleanUri.endsWith("/export/word")) return "导出Word";
        if (cleanUri.endsWith("/export/pdf")) return "导出PDF";
        if (cleanUri.endsWith("/print")) return "打印";
        if (cleanUri.startsWith("/sysScheduledJob/run/")) return "手动执行";
        if (cleanUri.startsWith("/sysScheduledJob/reset/")) return "恢复默认";
        if ("/sysScheduledJob/save".equals(cleanUri)) return "保存配置";
        if (cleanUri.contains("/items/") && cleanUri.endsWith("/assign")) {
            return "指派";
        }
        if ("POST".equalsIgnoreCase(httpMethod) && "/emgDutyRecord".equals(cleanUri)) {
            return "登记";
        }
        for (Map.Entry<String, String> entry : ACTIONS.entrySet()) {
            if (cleanUri.endsWith(entry.getKey())) {
                return entry.getValue();
            }
        }
        if ("DELETE".equalsIgnoreCase(httpMethod)) {
            return "删除";
        }
        if ("PUT".equalsIgnoreCase(httpMethod) || "PATCH".equalsIgnoreCase(httpMethod)) {
            return "修改";
        }
        return "新增";
    }

    /**
     * 按最长前缀匹配模块与对象类型。
     *
     * @param uri 请求路径
     * @return 模块与对象类型
     */
    private String[] match(String uri) {
        String[] matched = null;
        int length = -1;
        for (Map.Entry<String, String[]> entry : ROUTES.entrySet()) {
            if ((uri.equals(entry.getKey()) || uri.startsWith(entry.getKey() + "/")) && entry.getKey().length() > length) {
                matched = entry.getValue();
                length = entry.getKey().length();
            }
        }
        return matched;
    }

    /**
     * 取路径最后一段。
     *
     * @param uri 请求路径
     * @return 最后一段
     */
    private String lastSegment(String uri) {
        int index = uri.lastIndexOf('/');
        return index >= 0 ? uri.substring(index + 1) : uri;
    }
}
