package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 巡查统计结果。
 */
@Data
public class DutyPatrolStatsVO {

    /** 统计任务总数 */
    private long total;

    /** 待执行 */
    private long todo;

    /** 正常完成 */
    private long normal;

    /** 整改中 */
    private long rectifying;

    /** 已验收 */
    private long accepted;

    /** 待复核 */
    private long pendingReview;

    /** 已逾期未完成 */
    private long overdue;

    /** 高优先级任务 */
    private long highPriority;

    /** 完成率百分比 */
    private BigDecimal completionRate;

    /** 发现问题占比 */
    private BigDecimal issueRate;

    /** 整改平均耗时（小时） */
    private BigDecimal avgRectifyHours;

    /** 近六个月趋势 */
    private List<Trend> monthly = new ArrayList<>();

    /**
     * 月度趋势。
     */
    @Data
    public static class Trend {

        /** 月份 yyyy-MM */
        private String month;

        /** 任务数 */
        private long total;

        /** 已验收 */
        private long accepted;

        /**
         * 构造月度趋势。
         *
         * @param month    月份
         * @param total    任务数
         * @param accepted 已验收数
         */
        public Trend(String month, long total, long accepted) {
            this.month = month;
            this.total = total;
            this.accepted = accepted;
        }
    }
}
