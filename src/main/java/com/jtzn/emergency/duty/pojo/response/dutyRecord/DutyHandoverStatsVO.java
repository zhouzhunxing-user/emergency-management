package com.jtzn.emergency.duty.pojo.response.dutyRecord;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 交接班统计结果。
 */
@Data
public class DutyHandoverStatsVO {

    /** 交接单总数 */
    private long total;

    /** 已签字归档 */
    private long confirmed;

    /** 待审核 */
    private long pendingReview;

    /** 待接班确认（交班已提交、接班人尚未签字） */
    private long pendingConfirm;

    /** 待补正或已退回 */
    private long returned;

    /** 草稿 */
    private long draft;

    /** 已超期未确认 */
    private long overdue;

    /** 平均确认耗时（小时） */
    private BigDecimal avgConfirmHours;

    /** 近六个月趋势 */
    private List<Trend> monthly = new ArrayList<>();

    /**
     * 月度趋势。
     */
    @Data
    public static class Trend {

        /** 月份 yyyy-MM */
        private String month;

        /** 交接单数 */
        private long total;

        /** 已确认数 */
        private long confirmed;

        /**
         * 构造月度趋势。
         *
         * @param month     月份
         * @param total     总数
         * @param confirmed 已确认数
         */
        public Trend(String month, long total, long confirmed) {
            this.month = month;
            this.total = total;
            this.confirmed = confirmed;
        }
    }
}
