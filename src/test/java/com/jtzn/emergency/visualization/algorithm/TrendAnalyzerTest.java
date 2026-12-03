package com.jtzn.emergency.visualization.algorithm;

import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 趋势分析算法单元测试。
 */
class TrendAnalyzerTest {

    @Test
    void forecastsConstantSeriesWithSmoothing() {
        List<String> months = List.of("2025-01", "2025-02", "2025-03");
        List<Double> values = List.of(10.0, 10.0, 10.0);
        List<Double> forecast = TrendAnalyzer.forecast(months, values, 0.3, 3);
        assertEquals(3, forecast.size());
        assertEquals(10.0, forecast.get(0), 0.001);
        assertEquals(10.0, forecast.get(2), 0.001);
    }

    @Test
    void smoothsRisingSeries() {
        List<String> months = List.of("2025-01", "2025-02", "2025-03", "2025-04", "2025-05");
        List<Double> values = List.of(1.0, 2.0, 3.0, 4.0, 5.0);
        List<Double> forecast = TrendAnalyzer.forecast(months, values, 0.5, 1);
        assertEquals(4.0625, forecast.get(0), 0.0001);
    }

    @Test
    void appliesSeasonalFactorWhenEnoughMonths() {
        List<String> months = new ArrayList<>();
        List<Double> values = new ArrayList<>();
        for (int year = 2024; year <= 2025; year++) {
            for (int month = 1; month <= 12; month++) {
                months.add(String.format("%d-%02d", year, month));
                values.add(month == 1 ? 20.0 : 10.0);
            }
        }
        Map<Integer, Double> factors = TrendAnalyzer.seasonalFactors(months, values);
        assertEquals(12, factors.size());
        assertTrue(factors.get(1) > 1.6);
        assertEquals(0.92, factors.get(2), 0.01);
        List<Double> forecast = TrendAnalyzer.forecast(months, values, 0.3, 3);
        assertTrue(forecast.get(0) > 12);
    }

    @Test
    void regressesLinearSeries() {
        TrendAnalyzer.Regression regression = TrendAnalyzer.linearRegression(List.of(1.0, 2.0, 3.0));
        assertEquals(1.0, regression.slope(), 0.0001);
        assertEquals(1.0, regression.intercept(), 0.0001);
        assertEquals(1.0, regression.r2(), 0.0001);
    }

    @Test
    void fillsMissingMonthsWithZero() {
        Map<String, Double> values = new LinkedHashMap<>();
        values.put("2025-01", 2.0);
        values.put("2025-03", 5.0);
        TrendAnalyzer.MonthSeries series = TrendAnalyzer.monthlySeries(
                YearMonth.of(2025, 1), YearMonth.of(2025, 4), values);
        assertEquals(List.of("2025-01", "2025-02", "2025-03", "2025-04"), series.months());
        assertEquals(List.of(2.0, 0.0, 5.0, 0.0), series.values());
    }
}
