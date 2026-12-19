package com.jtzn.emergency.common.sequence;

import com.jtzn.emergency.common.sequence.mapper.BizSeqMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 统一业务发号器：所有「PREFIX-yyyyMMdd-001」型单号必须走本类。
 * <p>
 * 实现要点：
 * <ul>
 *   <li>号段持久化在 {@code emg_biz_seq}，按 (bizKey, orgScope, periodKey) 唯一；</li>
 *   <li>通过 {@code INSERT ... ON DUPLICATE KEY UPDATE current_val = current_val + 1} 做单行原子递增，
 *       独立短事务（{@link Propagation#REQUIRES_NEW}）尽快释放锁，<b>绝不再借用 {@code sys_org} 行锁</b>；</li>
 *   <li>业务时间统一北京时间 {@code Asia/Shanghai}。</li>
 * </ul>
 * 号段允许出现空洞（事务回滚不回收序号），业务单号只要求唯一不要求连续。
 */
@Component
@RequiredArgsConstructor
public class BizNoGenerator {

    /** 业务时区：北京时间 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");

    private final BizSeqMapper bizSeqMapper;

    /**
     * 按日发号，格式 {@code PREFIX-yyyyMMdd-001}。
     *
     * @param prefix   号段前缀，如 BZ、RK
     * @param orgScope 机构范围，机构内递增传 orgId，全局递增传 null/0
     * @param width    序号位数，最小 1
     * @return 业务单号
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public String nextDailyNo(String prefix, Long orgScope, int width) {
        return next(prefix, orgScope, LocalDate.now(BUSINESS_ZONE).format(DAY), width);
    }

    /**
     * 按指定业务日期发号，格式 {@code PREFIX-yyyyMMdd-001}。
     * <p>
     * 补录历史业务（如按来电发生时间登记）必须用业务日期而不是系统当天，
     * 否则单号与业务时间对不上。
     *
     * @param prefix   号段前缀
     * @param orgScope 机构范围
     * @param width    序号位数，最小 1
     * @param bizDate  业务日期
     * @return 业务单号
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public String nextDailyNo(String prefix, Long orgScope, int width, LocalDate bizDate) {
        LocalDate day = bizDate == null ? LocalDate.now(BUSINESS_ZONE) : bizDate;
        return next(prefix, orgScope, day.format(DAY), width);
    }

    /**
     * 按月发号，格式 {@code PREFIX-yyyyMM-001}。
     *
     * @param prefix   号段前缀
     * @param orgScope 机构范围
     * @param width    序号位数，最小 1
     * @return 业务单号
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public String nextMonthlyNo(String prefix, Long orgScope, int width) {
        return next(prefix, orgScope, LocalDate.now(BUSINESS_ZONE).format(MONTH), width);
    }

    /**
     * 将本月号段下限抬升到业务表已占用的最大序号，避免历史预置单号与空号段表撞号。
     * <p>
     * 只升不降（GREATEST），并发或重复调用安全。
     *
     * @param prefix   号段前缀
     * @param orgScope 机构范围
     * @param floor    已占用的最大序号，小于等于 0 时不处理
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void raiseMonthlyFloor(String prefix, Long orgScope, int floor) {
        if (!StringUtils.hasText(prefix) || floor <= 0) {
            return;
        }
        String bizKey = prefix.strip().toUpperCase(java.util.Locale.ROOT);
        long scope = orgScope == null ? 0L : orgScope;
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        bizSeqMapper.raiseFloor(bizKey, scope, LocalDate.now(BUSINESS_ZONE).format(MONTH), floor, now);
    }

    /**
     * 号段递增并拼装单号。
     *
     * @param prefix    号段前缀
     * @param orgScope  机构范围
     * @param periodKey 周期键
     * @param width     序号位数
     * @return 业务单号
     */
    private String next(String prefix, Long orgScope, String periodKey, int width) {
        if (!StringUtils.hasText(prefix)) {
            throw new IllegalArgumentException("号段前缀不能为空");
        }
        String bizKey = prefix.strip().toUpperCase(java.util.Locale.ROOT);
        long scope = orgScope == null ? 0L : orgScope;
        bizSeqMapper.increase(bizKey, scope, periodKey, LocalDateTime.now(BUSINESS_ZONE));
        Integer current = bizSeqMapper.current(bizKey, scope, periodKey);
        int seq = current == null || current < 1 ? 1 : current;
        int digits = Math.max(1, width);
        return bizKey + "-" + periodKey + "-" + String.format("%0" + digits + "d", seq);
    }
}
