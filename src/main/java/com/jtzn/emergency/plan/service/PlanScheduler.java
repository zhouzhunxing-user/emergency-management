package com.jtzn.emergency.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.plan.entity.PlanDoc;
import com.jtzn.emergency.plan.entity.PlanDrill;
import com.jtzn.emergency.plan.entity.PlanSetting;
import com.jtzn.emergency.plan.mapper.PlanDocMapper;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 应急预案调度：复审到期提醒、演练计划提醒。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlanScheduler {

    /** 业务时区：统一北京时间 */
    private static final java.time.ZoneId BUSINESS_ZONE = java.time.ZoneId.of("Asia/Shanghai");

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");

    private final SysOrgMapper orgMapper;
    private final PlanSettingService settingService;
    private final PlanDocMapper planDocMapper;
    private final PlanDrillService drillService;
    private final PlanSupport support;

    /**
     * 每天 08:30 扫描全量启用机构的待复审预案与临近演练计划（不漏扫尚未单独保存配置的新机构）。
     */
    @Scheduled(cron = "${emergency.plan.remind-cron:0 30 8 * * ?}", zone = "Asia/Shanghai")
    public void scanReminders() {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        List<SysOrg> orgs = orgMapper.selectList(new LambdaQueryWrapper<SysOrg>()
                .eq(SysOrg::getStatus, 1));
        for (SysOrg org : orgs) {
            try {
                PlanSetting setting = settingService.of(org.getOrgId());
                scanReview(setting, today);
                scanDrill(setting, today);
            } catch (RuntimeException ex) {
                log.warn("预案提醒扫描失败，orgId={}", org.getOrgId(), ex);
            }
        }
    }

    private void scanReview(PlanSetting setting, LocalDate today) {
        int warnDays = setting.getReviewWarnDays() == null ? 30 : setting.getReviewWarnDays();
        List<PlanDoc> plans = planDocMapper.selectList(new LambdaQueryWrapper<PlanDoc>()
                .eq(PlanDoc::getOrgId, setting.getOrgId())
                .eq(PlanDoc::getStatus, "PUBLISHED")
                .isNotNull(PlanDoc::getReviewDueDate)
                .le(PlanDoc::getReviewDueDate, today.plusDays(warnDays)));
        for (PlanDoc plan : plans) {
            java.util.LinkedHashSet<Long> receivers = new java.util.LinkedHashSet<>();
            receivers.addAll(support.receiversByPermission(plan.getOrgId(), "plan:doc:approve"));
            receivers.addAll(support.receiversByPermission(plan.getOrgId(), "plan:doc:publish"));
            java.util.Map<String, String> vars = support.vars("orgName", support.orgName(plan.getOrgId()),
                    "planName", plan.getPlanName(), "planNo", plan.getPlanCode(),
                    "cycle", String.valueOf(setting.getReviewCycleMonths()),
                    "dueDate", String.valueOf(plan.getReviewDueDate()));
            // 复审提醒同时发给审核人与发布人，合并去重后逐人投递
            for (Long userId : receivers) {
                support.notifyToUser(plan.getOrgId(), userId, "PLAN_REVIEW_REMIND", "PLAN_DOC", plan.getPlanId(),
                        "/plan/library", "PLAN_REVIEW_REMIND:%d:%s:%d".formatted(plan.getPlanId(),
                                today.format(MONTH), userId), vars);
            }
        }
    }

    private void scanDrill(PlanSetting setting, LocalDate today) {
        int warnDays = setting.getDrillWarnDays() == null ? 7 : setting.getDrillWarnDays();
        List<PlanDrill> drills = drillService.upcoming(setting.getOrgId(), today, today.plusDays(warnDays));
        for (PlanDrill drill : drills) {
            support.notifyByPermission(drill.getOrgId(), "PLAN_DRILL_REMIND", "plan:drill:edit", "PLAN_DRILL",
                    drill.getDrillId(), "/plan/library?tab=drill",
                    "PLAN_DRILL_REMIND:%d:%s".formatted(drill.getDrillId(), drill.getPlannedDate()),
                    support.vars("orgName", support.orgName(drill.getOrgId()), "drillName", drill.getDrillName(),
                            "plannedDate", String.valueOf(drill.getPlannedDate()),
                            "organizer", drill.getOrganizer()));
        }
    }
}
