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
import jakarta.annotation.PreDestroy;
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
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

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
    /** 自动调度工作线程数：慢任务在独立守护线程执行，不阻塞心跳继续巡查其他到点任务 */
    private static final int WORKER_THREADS = 4;
    /** 等待队列上限：队列打满时拒绝提交并立即释放重入占位，由下一轮心跳重试 */
    private static final int WORKER_QUEUE_CAPACITY = 256;

    private final SysScheduledJobMapper jobMapper;
    private final SysScheduledJobStateMapper stateMapper;
    private final SysScheduledJobRunMapper runMapper;
    private final SysOrgMapper orgMapper;
    private final ScheduledJobHandlers handlers;

    /** (orgId:jobCode) 非阻塞重入锁，防止同一机构同一任务并发重入 */
    private final ConcurrentHashMap<String, Boolean> running = new ConcurrentHashMap<>();

    /** 到期自动任务的执行器；单测可通过 {@link #setExecutorForTest(Executor)} 注入同步执行器 */
    private Executor executor = newWorkerPool();

    private static ExecutorService newWorkerPool() {
        AtomicInteger sequence = new AtomicInteger(1);
        return new ThreadPoolExecutor(
                WORKER_THREADS,
                WORKER_THREADS,
                60L,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(WORKER_QUEUE_CAPACITY),
                runnable -> {
                    Thread thread = new Thread(runnable, "scheduled-job-worker-" + sequence.getAndIncrement());
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
    }

    /**
     * 单测注入点：注入同步执行器（如 {@code Runnable::run}）让 tickAt 的断言稳定、无异步竞态。
     *
     * @param executor 执行器，为空时退回同步执行
     */
    void setExecutorForTest(Executor executor) {
        this.executor = executor == null ? Runnable::run : executor;
    }

    /**
     * 应用关闭时优雅停掉工作线程池，等待已提交任务收尾。
     */
    @PreDestroy
    public void shutdown() {
        if (executor instanceof ExecutorService service) {
            service.shutdown();
        }
    }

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
                    dispatchAuto(template, 0L, now);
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
                    dispatchAuto(effective, org.getOrgId(), now);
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

    /**
     * 到期自动任务：提交前原子占位防重入，异步执行结束（含提交异常）必定释放占位。
     *
     * @param job   生效配置
     * @param orgId 目标机构ID（GLOBAL任务为0）
     * @param now   判定时间
     */
    private void dispatchAuto(SysScheduledJob job, Long orgId, LocalDateTime now) {
        String key = lockKey(orgId, job.getJobCode());
        if (running.putIfAbsent(key, Boolean.TRUE) != null) {
            // 上一轮尚未结束，跳过本次心跳，等待下一轮再判定
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    runJobLocked(job, orgId, SOURCE_AUTO, null, null, now);
                } catch (RuntimeException ex) {
                    // 单机构/单任务隔离：此处兜底写库等非执行体异常，绝不中断其他机构与其他任务
                    log.error("定时任务执行异常：jobCode={}，orgId={}", job.getJobCode(), orgId, ex);
                } finally {
                    running.remove(key);
                }
            });
        } catch (RuntimeException ex) {
            // 线程池拒绝/已关闭等提交异常：必须立即释放占位，严禁锁永久泄漏
            running.remove(key);
            log.error("定时任务提交失败：jobCode={}，orgId={}", job.getJobCode(), orgId, ex);
        }
    }

    private ScheduledJobRunVO runJob(SysScheduledJob job, Long orgId, String triggerSource,
                                     Long operatorId, String operatorName, LocalDateTime execAt) {
        String key = lockKey(orgId, job.getJobCode());
        if (running.putIfAbsent(key, Boolean.TRUE) != null) {
            throw new IllegalStateException("任务正在执行中，请稍后重试");
        }
        try {
            return runJobLocked(job, orgId, triggerSource, operatorId, operatorName, execAt);
        } finally {
            running.remove(key);
        }
    }

    /**
     * 已持有重入占位后执行任务并落流水；调用方负责释放 {@code running} 占位。
     */
    private ScheduledJobRunVO runJobLocked(SysScheduledJob job, Long orgId, String triggerSource,
                                           Long operatorId, String operatorName, LocalDateTime execAt) {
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
