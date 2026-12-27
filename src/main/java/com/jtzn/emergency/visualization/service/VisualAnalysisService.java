package com.jtzn.emergency.visualization.service;

import com.jtzn.emergency.event.pojo.request.EventStatQuery;
import com.jtzn.emergency.event.pojo.response.EventStatGroupVO;
import com.jtzn.emergency.event.pojo.response.EventStatRegionVO;
import com.jtzn.emergency.event.pojo.response.EventStatTrendVO;
import com.jtzn.emergency.event.service.EventStatService;
import com.jtzn.emergency.exception.ServiceException;
import com.jtzn.emergency.visualization.algorithm.TrendAnalyzer;
import com.jtzn.emergency.visualization.pojo.request.AnalysisRequest;
import com.jtzn.emergency.visualization.pojo.response.AnalysisResultVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 数据分析：组装对比、趋势预测、结构变化、区域风险与分析结论。
 */
@Service
@RequiredArgsConstructor
public class VisualAnalysisService {

    private static final int FORECAST_MONTHS = 3;
    private static final int MAX_GROUPS = 6;
    private static final Set<String> DIMENSIONS = Set.of("TYPE", "TIME", "REGION", "LEVEL", "ORG", "LOSS");

    private final EventStatService statService;

    /**
     * 执行分析。
     *
     * @param request 分析请求
     * @return 分析结果
     */
    public AnalysisResultVO analyze(AnalysisRequest request) {
        if (request == null || request.getCurrentFrom() == null || request.getCurrentTo() == null) {
            throw new ServiceException("请选择分析周期");
        }
        LocalDateTime currentFrom = request.getCurrentFrom();
        LocalDateTime currentTo = request.getCurrentTo();
        if (currentFrom.isAfter(currentTo)) {
            throw new ServiceException("本期开始时间不能晚于结束时间");
        }
        LocalDateTime baselineFrom = request.getBaselineFrom();
        LocalDateTime baselineTo = request.getBaselineTo();
        if ((baselineFrom == null) != (baselineTo == null)) {
            // 只传一端视为残缺条件，直接拒绝，避免悄悄替换成自动推算区间
            throw new ServiceException("请同时指定对比期开始与结束时间");
        }
        if (baselineFrom != null && baselineFrom.isAfter(baselineTo)) {
            throw new ServiceException("对比期开始时间不能晚于结束时间");
        }
        if (baselineFrom == null) {
            long seconds = Math.max(Duration.between(currentFrom, currentTo).getSeconds(), 1);
            baselineTo = currentFrom.minusSeconds(1);
            baselineFrom = baselineTo.minusSeconds(seconds);
        }
        String dimension = StringUtils.hasText(request.getDimension())
                ? request.getDimension().strip().toUpperCase(Locale.ROOT) : "TYPE";
        if (!DIMENSIONS.contains(dimension)) {
            throw new ServiceException("分析维度应为事件类型、时间、地域、事件等级、责任单位或损失等级");
        }

        EventStatQuery current = query(currentFrom, currentTo);
        EventStatQuery baseline = query(baselineFrom, baselineTo);
        List<EventStatGroupVO> currentTypes = statService.groupBy(groupQuery(current, "TYPE"));
        List<EventStatGroupVO> baselineTypes = statService.groupBy(groupQuery(baseline, "TYPE"));
        List<EventStatRegionVO> currentRegions = statService.regionRisk(current);
        List<EventStatRegionVO> baselineRegions = statService.regionRisk(baseline);
        List<EventStatGroupVO> currentHours = statService.groupBy(groupQuery(current, "HOUR"));

        AnalysisResultVO result = new AnalysisResultVO();
        result.setMetrics(statService.compare(current, baseline));
        result.setGroupCompare(groupCompare(
                statService.groupBy(groupQuery(current, dimension)),
                statService.groupBy(groupQuery(baseline, dimension))));
        result.setStructure(structure(currentTypes, baselineTypes));
        result.setRegionTrend(regionTrend(currentRegions, baselineRegions));
        result.setSpatialDiffusion(spatialDiffusion(currentRegions, baselineRegions));
        fillTrend(result, currentFrom, currentTo);
        result.setShortTermForecast(shortTermForecast(result.getTrend(), currentTypes, currentRegions, currentHours));
        result.setConclusions(conclusions(currentTypes, baselineTypes, currentRegions));
        return result;
    }

    private void fillTrend(AnalysisResultVO result, LocalDateTime currentTo) {
        fillTrend(result, currentTo.minusMonths(TrendAnalyzer.SEASONAL_MIN_MONTHS - 1), currentTo);
    }

    private void fillTrend(AnalysisResultVO result, LocalDateTime currentFrom, LocalDateTime currentTo) {
        YearMonth endMonth = YearMonth.from(currentTo);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        YearMonth todayMonth = YearMonth.from(today);
        boolean trimmed = false;
        // 当月未走完时，残缺月会拉低指数平滑水平，拟合截止月退至上一个月；
        // 判断依据用“今天是否已过当月月末”，避免用户把结束日选到本月月底时漏剔除
        if (endMonth.isAfter(todayMonth)
                || (endMonth.equals(todayMonth) && today.isBefore(todayMonth.atEndOfMonth()))) {
            endMonth = today.isBefore(todayMonth.atEndOfMonth())
                    ? todayMonth.minusMonths(1) : todayMonth;
            trimmed = true;
        }
        YearMonth minStart = endMonth.minusMonths(59);
        YearMonth requestedStart = YearMonth.from(currentFrom);
        YearMonth defaultStart = endMonth.minusMonths(TrendAnalyzer.SEASONAL_MIN_MONTHS - 1);
        YearMonth startMonth = requestedStart.isBefore(defaultStart)
                ? (requestedStart.isBefore(minStart) ? minStart : requestedStart)
                : defaultStart;
        EventStatQuery trendQuery = query(startMonth.atDay(1).atStartOfDay(),
                endMonth.atEndOfMonth().atTime(23, 59, 59));
        trendQuery.setGranularity("MONTH");
        Map<String, Double> counts = new LinkedHashMap<>();
        for (EventStatTrendVO point : statService.trend(trendQuery)) {
            counts.put(point.getPeriod(), point.getEventCount() == null ? 0 : point.getEventCount().doubleValue());
        }
        // 从最早的非零月份起算：前导 0 会稀释平滑水平，也会误触发季节因子
        YearMonth firstDataMonth = null;
        YearMonth cursor = startMonth;
        while (!cursor.isAfter(endMonth)) {
            Double value = counts.get(cursor.toString());
            if (value != null && value > 0) {
                firstDataMonth = cursor;
                break;
            }
            cursor = cursor.plusMonths(1);
        }

        List<String> months;
        List<Double> values;
        if (firstDataMonth == null) {
            months = List.of();
            values = List.of();
        } else {
            TrendAnalyzer.MonthSeries series = TrendAnalyzer.monthlySeries(firstDataMonth, endMonth, counts);
            months = series.months();
            values = series.values();
        }
        List<Double> forecasts = TrendAnalyzer.forecast(months, values,
                TrendAnalyzer.DEFAULT_ALPHA, FORECAST_MONTHS);
        // 有效样本不少于 2 个月才拟合回归线，样本不足时不伪造趋势
        TrendAnalyzer.Regression regression = values.size() >= 2
                ? TrendAnalyzer.linearRegression(values) : null;

        List<AnalysisResultVO.TrendPoint> trend = new ArrayList<>();
        for (int index = 0; index < months.size(); index++) {
            AnalysisResultVO.TrendPoint point = new AnalysisResultVO.TrendPoint();
            point.setPeriod(months.get(index));
            point.setActual(round(values.get(index)));
            if (regression != null) {
                point.setRegression(fittedValue(regression, index));
            }
            trend.add(point);
        }
        YearMonth forecastCursor = endMonth;
        for (int index = 0; index < FORECAST_MONTHS; index++) {
            forecastCursor = forecastCursor.plusMonths(1);
            AnalysisResultVO.TrendPoint point = new AnalysisResultVO.TrendPoint();
            point.setPeriod(forecastCursor.toString());
            point.setForecast(round(forecasts.get(index)));
            if (regression != null) {
                // 预测月自变量接着历史月继续外推：x = 历史月数 + step
                point.setRegression(fittedValue(regression, months.size() + index));
            }
            trend.add(point);
        }
        result.setTrend(trend);
        result.setRegression(regression == null ? null : regressionSummary(regression, values.size()));
        boolean seasonal = TrendAnalyzer.seasonalEligible(months, values);
        String method = seasonal
                ? "阻尼 Holt 线性指数平滑（α=0.3, β=0.15, φ=0.85），叠加同月季节因子"
                : "阻尼 Holt 线性指数平滑（α=0.3, β=0.15, φ=0.85）";
        if (regression != null) {
            method = method + "；叠加最小二乘线性回归趋势线";
        }
        result.setForecastMethod(trimmed ? method + "；已剔除未完结当月" : method);
    }

    /**
     * 回归拟合值：自变量为月份序号，负值截断为 0，保留 1 位小数。
     *
     * @param regression 回归结果
     * @param index      月份序号
     * @return 拟合值
     */
    private Double fittedValue(TrendAnalyzer.Regression regression, int index) {
        return round(Math.max(0.0, regression.intercept() + regression.slope() * index));
    }

    /**
     * 组装回归趋势摘要：斜率/截距 2 位小数，R² 截断到 [0,1] 后 3 位小数。
     *
     * @param regression   回归结果
     * @param sampleMonths 样本月份数
     * @return 摘要
     */
    private AnalysisResultVO.RegressionSummary regressionSummary(TrendAnalyzer.Regression regression,
                                                                int sampleMonths) {
        AnalysisResultVO.RegressionSummary summary = new AnalysisResultVO.RegressionSummary();
        summary.setSlope(Math.round(regression.slope() * 100.0) / 100.0);
        summary.setIntercept(Math.round(regression.intercept() * 100.0) / 100.0);
        double clamped = Math.max(0.0, Math.min(1.0, regression.r2()));
        summary.setR2(Math.round(clamped * 1000.0) / 1000.0);
        summary.setDirection(regression.slope() >= 0.1 ? "上升趋势"
                : regression.slope() <= -0.1 ? "下降趋势" : "总体平稳");
        summary.setSampleMonths(sampleMonths);
        return summary;
    }

    private List<AnalysisResultVO.GroupCompare> groupCompare(List<EventStatGroupVO> current,
                                                             List<EventStatGroupVO> baseline) {
        Map<String, Long> currentCounts = counts(current);
        Map<String, Long> baselineCounts = counts(baseline);
        List<String> groups = new ArrayList<>(union(currentCounts, baselineCounts));
        groups.sort((left, right) -> {
            int byCurrent = Long.compare(
                    currentCounts.getOrDefault(right, 0L), currentCounts.getOrDefault(left, 0L));
            return byCurrent != 0 ? byCurrent : left.compareTo(right);
        });
        List<AnalysisResultVO.GroupCompare> rows = new ArrayList<>();
        long otherNow = 0L;
        long otherBase = 0L;
        for (int i = 0; i < groups.size(); i++) {
            String group = groups.get(i);
            long now = currentCounts.getOrDefault(group, 0L);
            long base = baselineCounts.getOrDefault(group, 0L);
            if (i >= MAX_GROUPS) {
                otherNow += now;
                otherBase += base;
                continue;
            }
            rows.add(buildGroupCompareRow(group, now, base));
        }
        if (otherNow > 0 || otherBase > 0) {
            rows.add(buildGroupCompareRow("其他", otherNow, otherBase));
        }
        return rows;
    }

    private AnalysisResultVO.GroupCompare buildGroupCompareRow(String group, long now, long base) {
        AnalysisResultVO.GroupCompare row = new AnalysisResultVO.GroupCompare();
        row.setGroup(group);
        row.setCurrentCount(now);
        row.setBaselineCount(base);
        row.setDiff(now - base);
        if (base == 0) {
            row.setNewAdded(now > 0);
        } else {
            row.setChangeRate(BigDecimal.valueOf(now - base).multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(base), 1, RoundingMode.HALF_UP));
        }
        return row;
    }

    private Map<String, Object> shortTermForecast(List<AnalysisResultVO.TrendPoint> trend,
                                                  List<EventStatGroupVO> currentTypes,
                                                  List<EventStatRegionVO> currentRegions,
                                                  List<EventStatGroupVO> currentHours) {
        Map<String, Object> forecast = new LinkedHashMap<>();
        double totalNext = trend == null ? 0.0 : trend.stream()
                .filter(p -> p.getForecast() != null)
                .mapToDouble(AnalysisResultVO.TrendPoint::getForecast).sum();
        forecast.put("forecastNext3MonthsTotal", round(totalNext));
        forecast.put("topTypes", currentTypes == null ? List.of() : currentTypes.stream()
                .sorted((a, b) -> Long.compare(b.getEventCount() == null ? 0 : b.getEventCount(),
                        a.getEventCount() == null ? 0 : a.getEventCount()))
                .limit(3).map(EventStatGroupVO::getGroup).toList());
        forecast.put("topRegions", currentRegions == null ? List.of() : currentRegions.stream()
                .sorted((a, b) -> Long.compare(b.getEventCount() == null ? 0 : b.getEventCount(),
                        a.getEventCount() == null ? 0 : a.getEventCount()))
                .limit(3).map(EventStatRegionVO::getRegion).toList());
        forecast.put("peakHours", currentHours == null ? List.of() : currentHours.stream()
                .sorted((a, b) -> Long.compare(b.getEventCount() == null ? 0 : b.getEventCount(),
                        a.getEventCount() == null ? 0 : a.getEventCount()))
                .limit(3).map(EventStatGroupVO::getGroup).toList());
        return forecast;
    }

    private List<AnalysisResultVO.SpatialDiffusion> spatialDiffusion(List<EventStatRegionVO> current,
                                                                     List<EventStatRegionVO> baseline) {
        Map<String, Long> curMap = new LinkedHashMap<>();
        Map<String, Long> baseMap = new LinkedHashMap<>();
        long curTotal = 0L;
        long baseTotal = 0L;
        for (EventStatRegionVO r : current) {
            long c = r.getEventCount() == null ? 0L : r.getEventCount();
            curMap.put(r.getRegion(), c);
            curTotal += c;
        }
        for (EventStatRegionVO r : baseline) {
            long c = r.getEventCount() == null ? 0L : r.getEventCount();
            baseMap.put(r.getRegion(), c);
            baseTotal += c;
        }
        List<String> regions = new ArrayList<>(union(curMap.keySet(), baseMap.keySet()));
        List<AnalysisResultVO.SpatialDiffusion> rows = new ArrayList<>();
        for (String region : regions) {
            long now = curMap.getOrDefault(region, 0L);
            long base = baseMap.getOrDefault(region, 0L);
            BigDecimal nowShare = percent(now, curTotal);
            BigDecimal baseShare = percent(base, baseTotal);
            BigDecimal diff = nowShare.subtract(baseShare).setScale(1, RoundingMode.HALF_UP);
            AnalysisResultVO.SpatialDiffusion row = new AnalysisResultVO.SpatialDiffusion();
            row.setRegion(region);
            row.setCurrentCount(now);
            row.setBaselineCount(base);
            row.setCurrentShare(nowShare);
            row.setBaselineShare(baseShare);
            row.setShareChange(diff);
            if (base == 0 && now > 0) {
                row.setStatus("新增波及");
                row.setAdvice("纳入重点监测路段并预置应急力量");
            } else if (diff.compareTo(BigDecimal.valueOf(5)) >= 0) {
                row.setStatus("扩散上升");
                row.setAdvice("加强高频时段视频巡查与就近物资备勤");
            } else if (diff.compareTo(BigDecimal.valueOf(-5)) <= 0) {
                row.setStatus("回落收敛");
                row.setAdvice("维持常态化值守监测");
            } else {
                row.setStatus("基本稳定");
                row.setAdvice("保持既有勤务部署");
            }
            rows.add(row);
        }
        rows.sort((a, b) -> b.getShareChange().compareTo(a.getShareChange()));
        return rows;
    }

    private List<AnalysisResultVO.StructureChange> structure(List<EventStatGroupVO> current,
                                                             List<EventStatGroupVO> baseline) {
        Map<String, Long> currentCounts = counts(current);
        Map<String, Long> baselineCounts = counts(baseline);
        long currentTotal = currentCounts.values().stream().mapToLong(Long::longValue).sum();
        long baselineTotal = baselineCounts.values().stream().mapToLong(Long::longValue).sum();
        List<String> groups = new ArrayList<>(union(currentCounts, baselineCounts));
        groups.sort((left, right) -> Long.compare(
                currentCounts.getOrDefault(right, 0L), currentCounts.getOrDefault(left, 0L)));
        List<AnalysisResultVO.StructureChange> rows = new ArrayList<>();
        for (String group : groups) {
            AnalysisResultVO.StructureChange row = new AnalysisResultVO.StructureChange();
            long now = currentCounts.getOrDefault(group, 0L);
            long base = baselineCounts.getOrDefault(group, 0L);
            row.setGroup(group);
            row.setCurrentRate(percent(now, currentTotal));
            row.setBaselineRate(percent(base, baselineTotal));
            row.setNewType(base == 0 && now > 0);
            rows.add(row);
        }
        return rows;
    }

    private List<AnalysisResultVO.RegionTrend> regionTrend(List<EventStatRegionVO> current,
                                                           List<EventStatRegionVO> baseline) {
        Map<String, BigDecimal> currentRisks = new LinkedHashMap<>();
        for (EventStatRegionVO row : current) {
            currentRisks.put(row.getRegion(), row.getRiskIndex());
        }
        Map<String, BigDecimal> baselineRisks = new LinkedHashMap<>();
        for (EventStatRegionVO row : baseline) {
            baselineRisks.put(row.getRegion(), row.getRiskIndex());
        }
        List<String> regions = new ArrayList<>(union(currentRisks.keySet(), baselineRisks.keySet()));
        regions.sort((left, right) -> currentRisks.getOrDefault(right, BigDecimal.ZERO)
                .compareTo(currentRisks.getOrDefault(left, BigDecimal.ZERO)));
        List<AnalysisResultVO.RegionTrend> rows = new ArrayList<>();
        for (String region : regions) {
            BigDecimal now = currentRisks.getOrDefault(region, BigDecimal.ZERO);
            BigDecimal base = baselineRisks.getOrDefault(region, BigDecimal.ZERO);
            BigDecimal change = now.subtract(base).setScale(1, RoundingMode.HALF_UP);
            AnalysisResultVO.RegionTrend row = new AnalysisResultVO.RegionTrend();
            row.setRegion(region);
            row.setCurrentRisk(now);
            row.setBaselineRisk(base);
            row.setChange(change);
            row.setTrend(change.compareTo(BigDecimal.valueOf(10)) >= 0 ? "风险加剧"
                    : change.compareTo(BigDecimal.valueOf(-10)) <= 0 ? "风险缓解" : "平稳");
            rows.add(row);
        }
        return rows;
    }

    private List<String> conclusions(List<EventStatGroupVO> currentTypes,
                                     List<EventStatGroupVO> baselineTypes,
                                     List<EventStatRegionVO> currentRegions) {
        List<String> conclusions = new ArrayList<>();
        Map<String, Long> currentCounts = counts(currentTypes);
        Map<String, Long> baselineCounts = counts(baselineTypes);
        long total = currentCounts.values().stream().mapToLong(Long::longValue).sum();
        String topType = currentCounts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey).orElse(null);
        if (topType != null) {
            BigDecimal topShare = percent(currentCounts.get(topType), total);
            if (topShare != null) {
                conclusions.add(topType + "数量最多，共 " + currentCounts.get(topType) + " 起，占 "
                        + topShare + "%。");
            }
        }
        String fastest = null;
        long fastestDiff = 0;
        for (Map.Entry<String, Long> entry : currentCounts.entrySet()) {
            long diff = entry.getValue() - baselineCounts.getOrDefault(entry.getKey(), 0L);
            if (diff > fastestDiff) {
                fastestDiff = diff;
                fastest = entry.getKey();
            }
        }
        if (fastest != null) {
            conclusions.add(fastest + "较基准期增加 " + fastestDiff + " 起，上升最快。");
        } else {
            conclusions.add("各类别数量较基准期均未上升。");
        }
        if (!currentRegions.isEmpty()) {
            EventStatRegionVO topRegion = currentRegions.get(0);
            conclusions.add(topRegion.getRegion() + "风险指数 " + topRegion.getRiskIndex()
                    + "，为" + topRegion.getRiskLevel() + "。");
        }
        List<String> newTypes = new ArrayList<>();
        for (Map.Entry<String, Long> entry : currentCounts.entrySet()) {
            if (baselineCounts.getOrDefault(entry.getKey(), 0L) == 0 && entry.getValue() > 0) {
                newTypes.add(entry.getKey());
            }
        }
        if (!newTypes.isEmpty()) {
            conclusions.add("本期新出现的事件类别：" + String.join("、", newTypes) + "。");
        }
        return conclusions.size() > 4 ? conclusions.subList(0, 4) : conclusions;
    }

    private EventStatQuery query(LocalDateTime from, LocalDateTime to) {
        EventStatQuery query = new EventStatQuery();
        query.setFrom(from);
        query.setTo(to);
        query.setIncludeHistory(true);
        return query;
    }

    private EventStatQuery groupQuery(EventStatQuery base, String groupBy) {
        EventStatQuery query = new EventStatQuery();
        query.setFrom(base.getFrom());
        query.setTo(base.getTo());
        query.setIncludeHistory(true);
        query.setGroupBy(groupBy);
        return query;
    }

    private Map<String, Long> counts(List<EventStatGroupVO> rows) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (EventStatGroupVO row : rows) {
            result.merge(row.getGroup(), row.getEventCount() == null ? 0 : row.getEventCount(), Long::sum);
        }
        return result;
    }

    private Set<String> union(Map<String, ?> left, Map<String, ?> right) {
        Set<String> result = new LinkedHashSet<>(left.keySet());
        result.addAll(right.keySet());
        return result;
    }

    private Set<String> union(java.util.Collection<String> left, java.util.Collection<String> right) {
        Set<String> result = new LinkedHashSet<>(left);
        result.addAll(right);
        return result;
    }

    private BigDecimal percent(long value, long total) {
        // 与 EventStatCalculator.percent 保持一致：无样本返回 null，前端展示「—」
        if (total <= 0) {
            return null;
        }
        return BigDecimal.valueOf(value).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
    }

    private Double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
