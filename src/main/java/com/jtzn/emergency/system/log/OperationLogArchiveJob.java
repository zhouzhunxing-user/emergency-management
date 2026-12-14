package com.jtzn.emergency.system.log;

import com.jtzn.emergency.system.mapper.SysOperationLogMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 自动归档不依赖用户会话，不删除记录；每个批次独立提交。
 * <p>
 * 调度入口统一由 {@code system.scheduler.ScheduledJobEngine} 触发，本类不再持有 @Scheduled。
 */
@Slf4j
@Component
public class OperationLogArchiveJob {

    private static final int BATCH_SIZE = 500;
    private static final int MAX_BATCHES = 10;
    private final SysOperationLogMapper mapper;
    private final Policy policy;

    public OperationLogArchiveJob(SysOperationLogMapper mapper,
                                  @Value("${emergency.audit.archive.enabled:true}") boolean enabled,
                                  @Value("${emergency.audit.archive.keep-days:90}") int keepDays) {
        if (keepDays < 1 || keepDays > 3650) throw new IllegalArgumentException("审计日志保留天数须为 1–3650");
        this.mapper = mapper;
        this.policy = new Policy(enabled, keepDays, BATCH_SIZE);
    }

    /**
     * 兼容旧调用：执行一次归档（不再自动调度）。
     */
    public void run() {
        runAndCount();
    }

    /**
     * 执行一次归档并返回归档条数。
     *
     * @return 本次归档条数
     */
    public int runAndCount() {
        if (!policy.enabled()) return 0;
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        LocalDateTime cutoff = now.minusDays(policy.keepDays());
        int total = 0;
        for (int i = 0; i < MAX_BATCHES; i++) {
            int updated = mapper.archiveExpired(cutoff, now, BATCH_SIZE);
            total += updated;
            if (updated < BATCH_SIZE) break;
        }
        if (total > 0) log.info("自动归档审计日志 {} 条；归档截止时间 {}", total, cutoff);
        return total;
    }

    public Policy policy() {
        return policy;
    }

    public record Policy(boolean enabled, int keepDays, int manualBatchSize) { }
}
