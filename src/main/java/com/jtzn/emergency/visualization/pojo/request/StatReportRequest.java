package com.jtzn.emergency.visualization.pojo.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 统计报表请求。
 */
@Data
public class StatReportRequest {

    /** 模板：STAT_MONTH、STAT_YEAR、STAT_REGION、STAT_CUSTOM */
    private String template;
    /** 期间：月度 yyyy-MM，年度 yyyy */
    private String period;
    /** 自定义期间开始 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime from;
    /** 自定义期间结束 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime to;
    /** 自定义维度：TYPE、TIME、REGION、LEVEL */
    private String dimension;
    /** 统计指标，至少一项；为空时使用默认七项 */
    private List<String> metrics;
    /** 可选地域筛选 */
    private String region;
    /** 可选事件类型筛选 */
    private String category;
    /** 可选事件等级筛选 */
    private String level;
    /** 导出格式：EXCEL（默认）/ WORD / PDF */
    private String format;
}
