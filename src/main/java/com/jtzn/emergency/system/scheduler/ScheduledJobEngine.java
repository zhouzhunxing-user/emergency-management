package com.jtzn.emergency.system.scheduler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.jtzn.emergency.system.entity.SysOrg;
import com.jtzn.emergency.system.entity.SysScheduledJob;
import com.jtzn.emergency.system.entity.SysScheduledJobRun;
import com.jtzn.emergency.system.entity.SysScheduledJobState;
import com.jtzn.emergency.system.mapper.SysOrgMapper;
import com.jtzn.emergency.system.mapper.SysScheduledJobMapper;
import com.jtzn.emergency.system.mapper.SysScheduledJobRunMapper;
import com.jtzn.emergency.system.mapper.SysScheduledJobStateMapper;
import com.jtzn.emergency.system.pojo.response.ScheduledJobRunVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 统一动态调度引擎：全系统唯一保留 @Scheduled 的心跳入口。
 * <p>
 * 每次 tick 只做 3 次轻量查询（任务配置、运行状态、启用机构），全部在内存完成合并与到点判定；
 * 配置保存后下一次 tick 直接生效，无需重启。单个机构/单个任务异常隔离，不影响其他执行。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledJobEngine {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final int MESSAGE_LIMIT = 500;
    private static final String SOURCE_AUTO = "AUTO";
    private static final String SOURCE_MANUAL = "MANUAL";
    private static final String STATUS_SUCCESS = "SUCCESS";
    private static final String STATUS_FAILED = "FAILED";
    private static final String SCOPE_GLOBAL = "GLOBAL";
    private static final String TRIGGER_DAILY = "DAILY";

    private final SysScheduledJobMapper jobMapper;
    private final SysScheduledJobStateMapper stateMapper;
    private final SysScheduledJobRunMapper runMapper;
    private final SysOrgMapper orgMapper;
    private final ScheduledJobHandlers handlers;

    /** (orgId:jobCode) 非阻塞重入锁，防止同一机构同一任务并发重入 */
    private final ConcurrentHashMap<String, Boolean> running = new ConcurrentHashMap<>();

    /**
     * 心跳入口：每 60 秒（可配）合并判定一次。
     */
    @Scheduled(initialDelayString = "${emergency.scheduler.initial-delay-ms:30000}",
            fixedDelayString = "${emergency.scheduler.tick-ms:60000}")
    public void tick() {
        try {
            tickAt(LocalDateTime.now(BUSINESS_ZONE));
        } catch (RuntimeException ex) {
            log.error("定时任务心跳执行失败", ex);
        }
    }

    /**
     * 按指定时间执行一次合并判定（包内可见，便于单测）。
     *
     * @param now 判定时间（北京时间）
     */
    void tickAt(LocalDateTime now) {
        List<SysScheduledJob> jobs = jobMapper.selectList(new LambdaQueryWrapper<SysScheduledJob>()
                .orderByAsc(SysScheduledJob::getSortOrder)
                .orderByAsc(SysScheduledJob::getJobId));
        if (jobs.isEmpty()) {
            return;
        }
        Map<String, SysScheduledJob> templates = new LinkedHashMap<>();
        Map<String, SysScheduledJob> overrides = new HashMap<>();
        for (SysScheduledJob job : jobs) {
            if (Long.valueOf(0L).equals(job.getOrgId())) {
                templates.putIfAbsent(job.getJobCode(), job);
            } else {
                overrides.put(lockKey(job.getOrgId(), job.getJobCode()), job);
            }
        }
        Map<String, SysScheduledJobState> states = new HashMap<>();
        for (SysScheduledJobState state : stateMapper.selectList(null)) {
            states.put(lockKey(state.getOrgId(), state.getJobCode()), state);
        }
        List<SysOrg> orgs = orgMapper.selectList(new LambdaQueryWrapper<SysOrg>()
                .eq(SysOrg::getStatus, 1));
        for (SysScheduledJob template : templates.values()) {
            if (SCOPE_GLOBAL.equals(template.getScopeType())) {
                if (isDue(template, states.get(lockKey(0L, template.getJobCode())), now)) {
                    runSafely(template, 0L, SOURCE_AUTO, null, null, now);
                }
                continue;
            }
            for (SysOrg org : orgs) {
                SysScheduledJob effective = overrides.getOrDefault(
                        lockKey(org.getOrgId(), template.getJobCode()), template);
                if (!"ORG".equals(effective.getScopeType())) {
                    continue;
                }
                if (isDue(effective, states.get(lockKey(org.getOrgId(), template.getJobCode())), now)) {
                    runSafely(effective, org.getOrgId(), SOURCE_AUTO, null, null, now);
                }
            }
        }
    }

    /**
     * 精确到点判定（北京时间）。
     *
     * @param job   生效配置
     * @param state 该机构该任务的最新状态，可为 null
     * @param now   当前时间
     * @return 是否到点应执行
     */
    static boolean isDue(SysScheduledJob job, SysScheduledJobState state, LocalDateTime now) {
        if (job == null || !Integer.valueOf(1).equals(job.getEnabled())) {
            return false;
        }
        if (TRIGGER_DAILY.equals(job.getTriggerType())) {
            if (job.getDailyTime() == null || job.getDailyTime().isBlank()) {
                return false;
            }
            LocalTime dailyTime;
            try {
                dailyTime = LocalTime.parse(job.getDailyTime());
            } catch (DateTimeParseException ex) {
                return false;
            }
            LocalDateTime todayTarget = LocalDateTime.of(now.toLocalDate(), dailyTime);
            if (now.isBefore(todayTarget)) {
                return false;
            }
            // 当天已跑过不重跑；盘中改晚时间时 lastAutoRunAt 早于新目标会自动补跑
            return state == null || state.getLastAutoRunAt() == null
                    || state.getLastAutoRunAt().isBefore(todayTarget);
        }
        int intervalMinutes = job.getIntervalMinutes() == null ? 0 : job.getIntervalMinutes();
        if (intervalMinutes <= 0) {
            return false;
        }
        return state == null || state.getLastAutoRunAt() == null
                || !state.getLastAutoRunAt().plusMinutes(intervalMinutes).isAfter(now);
    }

    /**
     * 手动立即执行：仅对传入的单个机构执行一次，记录 MANUAL 流水与操作人。
     *
     * @param job          生效配置
     * @param orgId        目标机构ID（GLOBAL任务为0）
     * @param operatorId   操作人ID
     * @param operatorName 操作人姓名
     * @return 本次执行流水
     */
    public ScheduledJobRunVO executeManual(SysScheduledJob job, Long orgId, Long operatorId, String operatorName) {
        return runJob(job, orgId, SOURCE_MANUAL, operatorId, operatorName, LocalDateTime.now(BUSINESS_ZONE));
    }

    private void runSafely(SysScheduledJob job, Long orgId, String triggerSource,
                           Long operatorId, String operatorName, LocalDateTime now) {
        try {
            runJob(job, orgId, triggerSource, operatorId, operatorName, now);
        } catch (RuntimeException ex) {
            // 单机构/单任务隔离：此处兜底写库等非执行体异常，绝不中断其他机构与其他任务
            log.error("定时任务执行异常：jobCode={}，orgId={}", job.getJobCode(), orgId, ex);
        }
    }

    private ScheduledJobRunVO runJob(SysScheduledJob job, Long orgId, String triggerSource,
                                     Long operatorId, String operatorName, LocalDateTime execAt) {
        String key = lockKey(orgId, job.getJobCode());
        if (running.putIfAbsent(key, Boolean.TRUE) != null) {
            throw new IllegalStateException("任务正在执行中，请稍后重试");
        }
        try {
            LocalDateTime startedAt = LocalDateTime.now(BUSINESS_ZONE);
            long begin = System.currentTimeMillis();
            int affected = 0;
            String status;
            String message;
            try {
                ScheduledJobHandler handler = handlers.handler(job.getJobCode());
                if (handler == null) {
                    throw new IllegalStateException("未注册任务处理器：" + job.getJobCode());
                }
                affected = handler.execute(orgId, execAt);
                status = STATUS_SUCCESS;
                message = "处理 " + affected + " 条";
            } catch (RuntimeException ex) {
                status = STATUS_FAILED;
                message = truncate(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
                log.warn("定时任务执行失败：jobCode={}，orgId={}", job.getJobCode(), orgId, ex);
            }
            long durationMs = Math.max(0L, System.currentTimeMillis() - begin);
            LocalDateTime finishedAt = LocalDateTime.now(BUSINESS_ZONE);
            SysScheduledJobRun run = new SysScheduledJobRun();
            run.setOrgId(orgId);
            run.setJobCode(job.getJobCode());
            run.setTriggerSource(triggerSource);
            run.setStatus(status);
            run.setAffectedCount(affected);
            run.setDurationMs(durationMs);
            run.setMessage(message);
            run.setStartedAt(startedAt);
            run.setFinishedAt(finishedAt);
            run.setOperatorId(operatorId);
            run.setOperatorName(operatorName);
            runMapper.insert(run);
            if (SOURCE_AUTO.equals(triggerSource)) {
                stateMapper.upsertAuto(orgId, job.getJobCode(), startedAt, status, affected, durationMs, message);
            } else {
                // 手动执行不覆盖 last_auto_run_at，避免打乱定时节奏
                stateMapper.upsertManual(orgId, job.getJobCode(), startedAt, status, affected, durationMs, message);
            }
            ScheduledJobRunVO vo = new ScheduledJobRunVO();
            vo.setRunId(run.getRunId());
            vo.setOrgId(orgId);
            vo.setJobCode(job.getJobCode());
            vo.setTriggerSource(triggerSource);
            vo.setStatus(status);
            vo.setAffectedCount(affected);
            vo.setDurationMs(durationMs);
            vo.setMessage(message);
            vo.setStartedAt(startedAt);
            vo.setFinishedAt(finishedAt);
            vo.setOperatorId(operatorId);
            vo.setOperatorName(operatorName);
            return vo;
        } finally {
            running.remove(key);
        }
    }

    private static String lockKey(Long orgId, String jobCode) {
        return orgId + ":" + jobCode;
    }

    private static String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= MESSAGE_LIMIT ? text : text.substring(0, MESSAGE_LIMIT);
    }
}
