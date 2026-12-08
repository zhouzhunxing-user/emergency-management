package com.jtzn.emergency.system.log;

import com.jtzn.emergency.system.mapper.SysOperationLogMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** 自动归档不依赖用户会话，不删除记录；每个批次独立提交。 */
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

    @Scheduled(initialDelayString = "${emergency.audit.archive.initial-delay-ms:60000}",
            fixedDelayString = "${emergency.audit.archive.poll-ms:3600000}")
    public void run() {
        if (!policy.enabled()) return;
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
        LocalDateTime cutoff = now.minusDays(policy.keepDays());
        int total = 0;
        for (int i = 0; i < MAX_BATCHES; i++) {
            int updated = mapper.archiveExpired(cutoff, now, BATCH_SIZE);
            total += updated;
            if (updated < BATCH_SIZE) break;
        }
        if (total > 0) log.info("自动归档审计日志 {} 条；归档截止时间 {}", total, cutoff);
    }

    public Policy policy() {
        return policy;
    }

    public record Policy(boolean enabled, int keepDays, int manualBatchSize) { }
}
