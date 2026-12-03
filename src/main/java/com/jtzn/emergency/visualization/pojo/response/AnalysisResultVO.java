package com.jtzn.emergency.visualization.pojo.response;

import com.jtzn.emergency.event.pojo.response.MetricCompareVO;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 数据分析结果：对比指标、分组对比、趋势预测、结构变化、区域风险变化与分析结论。
 */
@Data
public class AnalysisResultVO {

    /** 当期与基准期的核心指标对比 */
    private List<MetricCompareVO> metrics;
    /** 按分析维度的分组对比 */
    private List<GroupCompare> groupCompare;
    /** 最近二十四个月的实际值与后三个月预测值 */
    private List<TrendPoint> trend;
    /** 事件类型的占比变化 */
    private List<StructureChange> structure;
    /** 区域风险指数变化 */
    private List<RegionTrend> regionTrend;
    /** 自动生成的分析结论，最多 4 条 */
    private List<String> conclusions;
    /** 预测方法说明 */
    private String forecastMethod;

    /** 分组对比 */
    @Data
    public static class GroupCompare {
        private String group;
        private Long currentCount;
        private Long baselineCount;
        private Long diff;
        private BigDecimal changeRate;
        private Boolean newAdded;
    }

    /** 趋势与预测点 */
    @Data
    public static class TrendPoint {
        private String period;
        private Double actual;
        private Double forecast;
    }

    /** 类型结构变化 */
    @Data
    public static class StructureChange {
        private String group;
        private BigDecimal currentRate;
        private BigDecimal baselineRate;
        private Boolean newType;
    }

    /** 区域风险变化 */
    @Data
    public static class RegionTrend {
        private String region;
        private BigDecimal currentRisk;
        private BigDecimal baselineRisk;
        private BigDecimal change;
        private String trend;
    }
}
