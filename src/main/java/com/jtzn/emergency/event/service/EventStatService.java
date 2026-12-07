package com.jtzn.emergency.event.service;

import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.event.mapper.EventStatMapper;
import com.jtzn.emergency.event.pojo.request.EventStatQuery;
import com.jtzn.emergency.event.pojo.response.EventStatGroupVO;
import com.jtzn.emergency.event.pojo.response.EventStatRegionVO;
import com.jtzn.emergency.event.pojo.response.EventStatRowVO;
import com.jtzn.emergency.event.pojo.response.EventStatSummaryVO;
import com.jtzn.emergency.event.pojo.response.EventStatTrendVO;
import com.jtzn.emergency.event.pojo.response.MetricCompareVO;
import com.jtzn.emergency.visualization.service.VisualRegionService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 事件统计的唯一取数入口，评估与可视化模块都通过本类取数。
 * <p>
 * 口径见《开发总纲》4.1.2 节：事件总数按发生时间归入期间；
 * 时长、损失、伤亡只统计处置结果已登记的事件，并返回样本数。
 */
@Service
@RequiredArgsConstructor
public class EventStatService {

    private static final String REGION_OTHER = "其他";
    private static final int MAX_PAGE_SIZE = 200;
    /** 业务时区：默认统计期间按北京时间计算 */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final EventStatMapper statMapper;
    private final VisualRegionService regionService;
    private final BizScope bizScope;

    /**
     * 核心指标与样本数。
     *
     * @param query 查询条件
     * @return 核心指标
     */
    public EventStatSummaryVO summary(EventStatQuery query) {
        EventStatQuery prepared = prepare(query);
        Map<String, Object> row = statMapper.selectSummary(prepared);
        EventStatSummaryVO vo = new EventStatSummaryVO();
        vo.setEventCount(longValue(row, "eventCount"));
        vo.setMajorCount(longValue(row, "majorCount"));
        vo.setOutcomeSampleCount(longValue(row, "outcomeSampleCount"));
        vo.setReportSampleCount(longValue(row, "reportSampleCount"));
        vo.setArriveSampleCount(longValue(row, "arriveSampleCount"));
        vo.setDisposeSampleCount(longValue(row, "disposeSampleCount"));
        vo.setLossSampleCount(longValue(row, "lossSampleCount"));
        vo.setCostSampleCount(longValue(row, "costSampleCount"));
        vo.setAvgReportMinutes(round(doubleValue(row, "avgReportMinutes")));
        vo.setAvgArriveMinutes(round(doubleValue(row, "avgArriveMinutes")));
        vo.setAvgDisposeMinutes(round(doubleValue(row, "avgDisposeMinutes")));
        vo.setDirectLoss(money(row, "directLoss"));
        vo.setIndirectLoss(money(row, "indirectLoss"));
        vo.setDisposalCost(EventStatCalculator.toWan(decimalValue(row, "disposalCost")));
        vo.setCasualtyCount(longValue(row, "casualtyCount"));
        long effectTasks = statMapper.countEffectTasks(prepared);
        vo.setEffectTaskCount(effectTasks);
        vo.setEffectCoverageRate(EventStatCalculator.percent(effectTasks, vo.getOutcomeSampleCount()));
        return vo;
    }

    /**
     * 按时间粒度的趋势序列。
     *
     * @param query 查询条件
     * @return 趋势序列
     */
    public List<EventStatTrendVO> trend(EventStatQuery query) {
        EventStatQuery prepared = prepare(query);
        List<EventStatTrendVO> result = new ArrayList<>();
        for (Map<String, Object> row : statMapper.selectTrend(prepared)) {
            EventStatTrendVO vo = new EventStatTrendVO();
            vo.setPeriod(stringValue(row, "period"));
            vo.setEventCount(longValue(row, "eventCount"));
            vo.setMajorCount(longValue(row, "majorCount"));
            vo.setAvgReportMinutes(round(doubleValue(row, "avgReportMinutes")));
            vo.setAvgDisposeMinutes(round(doubleValue(row, "avgDisposeMinutes")));
            result.add(vo);
        }
        return result;
    }

    /**
     * 分组统计，支持单维度与组合维度。
     *
     * @param query 查询条件
     * @return 分组结果
     */
    public List<EventStatGroupVO> groupBy(EventStatQuery query) {
        EventStatQuery prepared = prepare(query);
        List<EventStatGroupVO> result = new ArrayList<>();
        for (Map<String, Object> row : statMapper.selectGroups(prepared)) {
            EventStatGroupVO vo = new EventStatGroupVO();
            vo.setGroup(groupText(stringValue(row, "groupName")));
            vo.setSubGroup(blankToNull(stringValue(row, "subGroup")));
            vo.setEventCount(longValue(row, "eventCount"));
            vo.setMajorCount(longValue(row, "majorCount"));
            vo.setDirectLoss(money(row, "directLoss"));
            vo.setDisposalCost(EventStatCalculator.toWan(decimalValue(row, "disposalCost")));
            vo.setAvgReportMinutes(round(doubleValue(row, "avgReportMinutes")));
            vo.setAvgDisposeMinutes(round(doubleValue(row, "avgDisposeMinutes")));
            vo.setCasualtyCount(longValue(row, "casualtyCount"));
            result.add(vo);
        }
        return result;
    }

    /**
     * 区域风险：坐标表里没有的区域合并为“其他”，风险指数最高 100。
     *
     * @param query 查询条件
     * @return 区域风险排行
     */
    public List<EventStatRegionVO> regionRisk(EventStatQuery query) {
        EventStatQuery prepared = prepare(query);
        Set<String> known = regionService.knownRegionNames();
        Map<String, RegionBucket> buckets = new LinkedHashMap<>();
        for (Map<String, Object> row : statMapper.selectRegionAggregates(prepared)) {
            String raw = stringValue(row, "regionName");
            RegionBucket bucket = buckets.computeIfAbsent(displayRegion(raw, known), key -> new RegionBucket());
            bucket.eventCount += longValue(row, "eventCount");
            bucket.majorCount += longValue(row, "majorCount");
            bucket.directLoss = bucket.directLoss.add(decimalValue(row, "directLoss"));
        }
        for (Map<String, Object> row : statMapper.selectRegionCategoryCounts(prepared)) {
            String raw = stringValue(row, "regionName");
            RegionBucket bucket = buckets.computeIfAbsent(displayRegion(raw, known), key -> new RegionBucket());
            String category = stringValue(row, "category");
            if (StringUtils.hasText(category)) {
                bucket.categoryCounts.merge(category, longValue(row, "categoryCount"), Long::sum);
            }
        }
        List<EventStatRegionVO> result = new ArrayList<>();
        for (Map.Entry<String, RegionBucket> entry : buckets.entrySet()) {
            RegionBucket bucket = entry.getValue();
            EventStatRegionVO vo = new EventStatRegionVO();
            vo.setRegion(entry.getKey());
            vo.setEventCount(bucket.eventCount);
            vo.setMajorCount(bucket.majorCount);
            vo.setDirectLoss(bucket.directLoss.setScale(2, RoundingMode.HALF_UP));
            vo.setRiskIndex(EventStatCalculator.riskIndex(bucket.eventCount, bucket.majorCount, bucket.directLoss));
            vo.setRiskLevel(EventStatCalculator.riskLevel(vo.getRiskIndex()));
            vo.setTopCategory(bucket.topCategory());
            result.add(vo);
        }
        result.sort((left, right) -> {
            int byRisk = right.getRiskIndex().compareTo(left.getRiskIndex());
            if (byRisk != 0) {
                return byRisk;
            }
            int byCount = Long.compare(right.getEventCount(), left.getEventCount());
            return byCount != 0 ? byCount : left.getRegion().compareTo(right.getRegion());
        });
        return result;
    }

    /**
     * 下钻的事件分页列表。
     *
     * @param query    查询条件
     * @param pageNum  页码，从 1 开始
     * @param pageSize 每页条数
     * @return 事件分页
     */
    public PageResult<EventStatRowVO> pageEvents(EventStatQuery query, int pageNum, int pageSize) {
        EventStatQuery prepared = prepare(query);
        int safePage = Math.max(pageNum, 1);
        int safeSize = Math.min(Math.max(pageSize, 1), MAX_PAGE_SIZE);
        long total = statMapper.countEvents(prepared);
        List<EventStatRowVO> records = total == 0 ? List.of()
                : statMapper.selectEventPage(prepared, (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(records, total);
    }

    /**
     * 当期与基准期的指标对比。
     *
     * @param current  当期条件
     * @param baseline 基准期条件
     * @return 指标对比列表
     */
    public List<MetricCompareVO> compare(EventStatQuery current, EventStatQuery baseline) {
        EventStatSummaryVO now = summary(current);
        EventStatSummaryVO base = summary(baseline);
        List<MetricCompareVO> result = new ArrayList<>();
        result.add(compareMetric("eventCount", "事件总数", "起", number(now.getEventCount()), number(base.getEventCount())));
        result.add(compareMetric("majorCount", "较大及以上", "起", number(now.getMajorCount()), number(base.getMajorCount())));
        result.add(compareMetric("avgReportMinutes", "平均上报时长", "分钟",
                number(now.getAvgReportMinutes()), number(base.getAvgReportMinutes())));
        result.add(compareMetric("avgArriveMinutes", "平均到场时长", "分钟",
                number(now.getAvgArriveMinutes()), number(base.getAvgArriveMinutes())));
        result.add(compareMetric("avgDisposeMinutes", "平均处置时长", "分钟",
                number(now.getAvgDisposeMinutes()), number(base.getAvgDisposeMinutes())));
        result.add(compareMetric("directLoss", "直接经济损失", "万元", now.getDirectLoss(), base.getDirectLoss()));
        result.add(compareMetric("indirectLoss", "间接经济损失", "万元", now.getIndirectLoss(), base.getIndirectLoss()));
        result.add(compareMetric("disposalCost", "处置成本", "万元", now.getDisposalCost(), base.getDisposalCost()));
        result.add(compareMetric("casualtyCount", "伤亡人数", "人", number(now.getCasualtyCount()), number(base.getCasualtyCount())));
        return result;
    }

    /**
     * 当前范围内出现的事件类别，用于筛选栏选项。
     *
     * @return 类别列表
     */
    public List<String> categories() {
        EventStatQuery query = prepare(new EventStatQuery());
        query.setCategory(null);
        query.setLevel(null);
        query.setRegion(null);
        query.setLossBand(null);
        return statMapper.selectDistinctCategories(query);
    }

    /**
     * 规范化查询条件：机构范围、期间、粒度与分组方式。
     *
     * @param query 原始条件
     * @return 可直接执行的查询条件
     */
    public EventStatQuery prepare(EventStatQuery query) {
        // 克隆入参，绝不原地篡改调用方对象
        EventStatQuery prepared = query == null ? new EventStatQuery() : copy(query);
        List<Long> readable = bizScope.readableOrgIds() == null ? List.of() : bizScope.readableOrgIds();
        List<Long> requested = prepared.getOrgIds();
        if (requested == null || requested.isEmpty()) {
            prepared.setOrgIds(readable);
        } else {
            // 只要存在任一越界机构即拒绝，避免跨机构 IDOR
            for (Long orgId : requested) {
                if (orgId == null || !readable.contains(orgId)) {
                    throw new AccessDeniedException("无权访问指定机构的统计数据");
                }
            }
            prepared.setOrgIds(new ArrayList<>(requested));
        }
        if (prepared.getIncludeHistory() == null) {
            prepared.setIncludeHistory(true);
        }
        prepared.setGranularity(StringUtils.hasText(prepared.getGranularity())
                ? prepared.getGranularity().strip().toUpperCase(Locale.ROOT) : "MONTH");
        prepared.setGroupBy(StringUtils.hasText(prepared.getGroupBy())
                ? prepared.getGroupBy().strip().toUpperCase(Locale.ROOT) : "TYPE");
        if (prepared.getFrom() == null || prepared.getTo() == null) {
            LocalDate today = LocalDate.now(BUSINESS_ZONE);
            prepared.setFrom(today.minusMonths(11).withDayOfMonth(1).atStartOfDay());
            prepared.setTo(today.atTime(23, 59, 59));
        }
        return prepared;
    }

    /** 深拷贝查询条件，保证 prepare() 不修改调用方入参。 */
    private EventStatQuery copy(EventStatQuery source) {
        EventStatQuery target = new EventStatQuery();
        BeanUtils.copyProperties(source, target);
        target.setOrgIds(source.getOrgIds() == null ? null : new ArrayList<>(source.getOrgIds()));
        return target;
    }

    private MetricCompareVO compareMetric(String key, String label, String unit,
                                          BigDecimal current, BigDecimal baseline) {
        MetricCompareVO vo = new MetricCompareVO();
        vo.setKey(key);
        vo.setLabel(label);
        vo.setUnit(unit);
        BigDecimal now = current == null ? BigDecimal.ZERO : current;
        BigDecimal base = baseline == null ? BigDecimal.ZERO : baseline;
        vo.setCurrentValue(now);
        vo.setBaselineValue(base);
        vo.setDiff(now.subtract(base).setScale(2, RoundingMode.HALF_UP));
        if (base.compareTo(BigDecimal.ZERO) == 0) {
            vo.setNewAdded(now.compareTo(BigDecimal.ZERO) != 0);
        } else {
            vo.setChangeRate(now.subtract(base).multiply(BigDecimal.valueOf(100))
                    .divide(base, 1, RoundingMode.HALF_UP));
        }
        return vo;
    }

    private String displayRegion(String raw, Set<String> known) {
        if (!StringUtils.hasText(raw)) {
            return REGION_OTHER;
        }
        String name = raw.strip();
        return known.contains(name) ? name : REGION_OTHER;
    }

    private String groupText(String value) {
        return StringUtils.hasText(value) ? value.strip() : "未填写";
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }

    private BigDecimal number(Number value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }

    private Long longValue(Map<String, Object> row, String key) {
        Object value = row == null ? null : row.get(key);
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private Double doubleValue(Map<String, Object> row, String key) {
        Object value = row == null ? null : row.get(key);
        return value instanceof Number number ? number.doubleValue() : null;
    }

    private BigDecimal decimalValue(Map<String, Object> row, String key) {
        Object value = row == null ? null : row.get(key);
        return value instanceof Number number ? new BigDecimal(number.toString()) : BigDecimal.ZERO;
    }

    private BigDecimal money(Map<String, Object> row, String key) {
        return decimalValue(row, key).setScale(2, RoundingMode.HALF_UP);
    }

    private String stringValue(Map<String, Object> row, String key) {
        Object value = row == null ? null : row.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private Double round(Double value) {
        return value == null ? null : Math.round(value * 10) / 10.0;
    }

    /** 区域聚合中间结果 */
    private static final class RegionBucket {
        private long eventCount;
        private long majorCount;
        private BigDecimal directLoss = BigDecimal.ZERO;
        private final Map<String, Long> categoryCounts = new LinkedHashMap<>();

        private String topCategory() {
            return categoryCounts.entrySet().stream()
                    .max((left, right) -> {
                        int byCount = Long.compare(left.getValue(), right.getValue());
                        return byCount != 0 ? byCount : right.getKey().compareTo(left.getKey());
                    })
                    .map(Map.Entry::getKey)
                    .orElse(null);
        }
    }
}
