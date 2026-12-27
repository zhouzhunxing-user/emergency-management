package com.jtzn.emergency.visualization.algorithm;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 趋势分析算法：一次指数平滑、同月季节因子与最小二乘线性回归。
 * <p>
 * 仅使用 Java 标准库，算法口径见《开发总纲》4.3 节。
 */
public final class TrendAnalyzer {

    /** 默认平滑系数 */
    public static final double DEFAULT_ALPHA = 0.3;
    /** 季节因子所需的最少月份数 */
    public static final int SEASONAL_MIN_MONTHS = 24;

    private TrendAnalyzer() {
    }

    /**
     * 线性回归结果。
     *
     * @param slope     斜率
     * @param intercept 截距
     * @param r2        拟合度
     */
    public record Regression(double slope, double intercept, double r2) {
    }

    /**
     * 阻尼 Holt 双参数线性指数平滑预测：数据不少于 24 个月且跨 2 年时叠加同月季节因子。
     * 解决短期样本不足 24 个月时预测退化为水平直线的问题。
     *
     * @param months  月份标识，格式 yyyy-MM
     * @param values  按月的事件数
     * @param alpha   水平平滑系数
     * @param periods 预测月数
     * @return 每个预测月的值
     */
    public static List<Double> forecast(List<String> months, List<Double> values, double alpha, int periods) {
        List<Double> result = new ArrayList<>();
        if (values == null || values.isEmpty()) {
            for (int index = 0; index < periods; index++) {
                result.add(0.0);
            }
            return result;
        }
        double level = values.get(0) == null ? 0.0 : values.get(0);
        double trend = values.size() >= 2
                ? ((values.get(1) == null ? 0.0 : values.get(1)) - level)
                : 0.0;
        double beta = 0.15;
        double phi = 0.85;
        for (int index = 1; index < values.size(); index++) {
            double value = values.get(index) == null ? 0.0 : values.get(index);
            double prevLevel = level;
            level = alpha * value + (1 - alpha) * (prevLevel + phi * trend);
            trend = beta * (level - prevLevel) + (1 - beta) * phi * trend;
        }
        // 仅当真实跨度足够长且非零观测横跨至少 2 个年份时才启用季节因子
        Map<Integer, Double> factors = seasonalEligible(months, values)
                ? seasonalFactors(months, values) : Collections.emptyMap();
        YearMonth last = lastMonth(months);
        double dampSum = 0.0;
        for (int step = 1; step <= periods; step++) {
            dampSum += Math.pow(phi, step);
            double forecast = level + dampSum * trend;
            if (last != null) {
                int month = last.plusMonths(step).getMonthValue();
                forecast *= factors.getOrDefault(month, 1.0);
            }
            result.add(Double.isFinite(forecast) ? Math.max(0, forecast) : 0.0);
        }
        return result;
    }

    /**
     * 是否启用季节因子：月份数达到 24 且非零观测覆盖至少 2 个不同年份。
     * <p>
     * 纯前导补 0 凑满 24 个月不应触发季节性，否则会把 0 值当成真实季节波动。
     *
     * @param months 月份标识，格式 yyyy-MM
     * @param values 按月的事件数
     * @return 满足条件返回 true
     */
    public static boolean seasonalEligible(List<String> months, List<Double> values) {
        if (months == null || values == null || months.size() != values.size()
                || values.size() < SEASONAL_MIN_MONTHS) {
            return false;
        }
        Set<Integer> years = new HashSet<>();
        for (int index = 0; index < values.size(); index++) {
            Double value = values.get(index);
            if (value == null || value <= 0) {
                continue;
            }
            YearMonth month = parseMonth(months.get(index));
            if (month != null) {
                years.add(month.getYear());
            }
        }
        return years.size() >= 2;
    }

    /**
     * 同月季节因子：各月平均值除以整体平均值。
     *
     * @param months 月份标识，格式 yyyy-MM
     * @param values 按月的事件数
     * @return 月份（1 至 12）到季节因子的映射
     */
    public static Map<Integer, Double> seasonalFactors(List<String> months, List<Double> values) {
        if (months == null || values == null || months.size() != values.size() || values.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Integer, double[]> buckets = new LinkedHashMap<>();
        double total = 0;
        for (int index = 0; index < values.size(); index++) {
            YearMonth month = parseMonth(months.get(index));
            if (month == null) {
                continue;
            }
            double value = values.get(index) == null ? 0 : values.get(index);
            double[] bucket = buckets.computeIfAbsent(month.getMonthValue(), key -> new double[2]);
            bucket[0] += value;
            bucket[1] += 1;
            total += value;
        }
        if (buckets.isEmpty()) {
            return Collections.emptyMap();
        }
        double overall = total / values.size();
        if (overall <= 0) {
            return Collections.emptyMap();
        }
        Map<Integer, Double> factors = new HashMap<>();
        for (Map.Entry<Integer, double[]> entry : buckets.entrySet()) {
            double average = entry.getValue()[0] / entry.getValue()[1];
            factors.put(entry.getKey(), average / overall);
        }
        return factors;
    }

    /**
     * 最小二乘线性回归。
     *
     * @param values 按时间排列的序列
     * @return 斜率、截距与拟合度
     */
    public static Regression linearRegression(List<Double> values) {
        if (values == null || values.size() < 2) {
            double only = values == null || values.isEmpty() ? 0 : values.get(0);
            return new Regression(0, only, 0);
        }
        int size = values.size();
        double meanX = (size - 1) / 2.0;
        double meanY = values.stream().mapToDouble(value -> value == null ? 0 : value).average().orElse(0);
        double numerator = 0;
        double denominator = 0;
        for (int index = 0; index < size; index++) {
            double value = values.get(index) == null ? 0 : values.get(index);
            numerator += (index - meanX) * (value - meanY);
            denominator += Math.pow(index - meanX, 2);
        }
        double slope = denominator == 0 ? 0 : numerator / denominator;
        double intercept = meanY - slope * meanX;
        double ssRes = 0;
        double ssTot = 0;
        for (int index = 0; index < size; index++) {
            double value = values.get(index) == null ? 0 : values.get(index);
            double predicted = intercept + slope * index;
            ssRes += Math.pow(value - predicted, 2);
            ssTot += Math.pow(value - meanY, 2);
        }
        double r2 = ssTot == 0 ? 1 : 1 - ssRes / ssTot;
        return new Regression(slope, intercept, r2);
    }

    /**
     * 补齐按月序列：从起始月到结束月，缺失月份补 0。
     *
     * @param from   起始月
     * @param to     结束月
     * @param values 月份到事件数的映射，键格式 yyyy-MM
     * @return 完整月份与数值
     */
    public static MonthSeries monthlySeries(YearMonth from, YearMonth to, Map<String, Double> values) {
        List<String> months = new ArrayList<>();
        List<Double> data = new ArrayList<>();
        YearMonth cursor = from;
        while (!cursor.isAfter(to)) {
            String key = cursor.toString();
            months.add(key);
            data.add(values.getOrDefault(key, 0.0));
            cursor = cursor.plusMonths(1);
        }
        return new MonthSeries(months, data);
    }

    /**
     * 完整月份序列。
     *
     * @param months 月份
     * @param values 数值
     */
    public record MonthSeries(List<String> months, List<Double> values) {
    }

    private static YearMonth lastMonth(List<String> months) {
        if (months == null || months.isEmpty()) {
            return null;
        }
        return parseMonth(months.get(months.size() - 1));
    }

    private static YearMonth parseMonth(String text) {
        if (text == null || text.length() < 7) {
            return null;
        }
        try {
            return YearMonth.parse(text.substring(0, 7));
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
