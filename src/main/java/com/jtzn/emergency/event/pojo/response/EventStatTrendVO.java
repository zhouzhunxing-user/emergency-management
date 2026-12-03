package com.jtzn.emergency.event.pojo.response;

import lombok.Data;

/**
 * 按时间粒度的趋势序列，一个期间一行。
 */
@Data
public class EventStatTrendVO {

    /** 期间标识，日/周/月/季/年 */
    private String period;
    /** 事件数 */
    private Long eventCount;
    /** 较大及以上数量 */
    private Long majorCount;
    /** 平均上报时长（分钟） */
    private Double avgReportMinutes;
    /** 平均处置时长（分钟） */
    private Double avgDisposeMinutes;
}
