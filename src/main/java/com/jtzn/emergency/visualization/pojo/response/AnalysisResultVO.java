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
    /** 最小二乘线性回归趋势摘要（有效样本不足 2 个月时为 null） */
    private RegressionSummary regression;
    /** 未来 1-3 个月短期高发预测（高发类型、高发区域、高发时段） */
    private java.util.Map<String, Object> shortTermForecast;
    /** 空间区域扩散趋势分析 */
    private List<SpatialDiffusion> spatialDiffusion;

    /** 空间区域扩散趋势项 */
    @Data
    public static class SpatialDiffusion {
        private String region;
        private Long currentCount;
        private Long baselineCount;
        private BigDecimal currentShare;
        private BigDecimal baselineShare;
        private BigDecimal shareChange;
        private String status;
        private String advice;
    }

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
        /** 线性回归趋势拟合值（含未来 3 个月外推，负值截断为 0） */
        private Double regression;
    }

    /** 最小二乘线性回归趋势摘要 */
    @Data
    public static class RegressionSummary {
        /** 月均变化斜率，保留 2 位小数 */
        private Double slope;
        /** 截距，保留 2 位小数 */
        private Double intercept;
        /** 拟合度 R²，截断到 [0,1] 后保留 3 位小数 */
        private Double r2;
        /** 趋势方向：上升趋势 / 下降趋势 / 总体平稳 */
        private String direction;
        /** 参与回归拟合的月份数 */
        private Integer sampleMonths;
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
