package com.jtzn.emergency.event.service;

import com.jtzn.emergency.common.page.PageResult;
import com.jtzn.emergency.common.scope.BizScope;
import com.jtzn.emergency.event.mapper.EventStatMapper;
import com.jtzn.emergency.event.pojo.request.EventStatQuery;
import com.jtzn.emergency.event.pojo.response.EventStatRegionVO;
import com.jtzn.emergency.event.pojo.response.EventStatRowVO;
import com.jtzn.emergency.event.pojo.response.EventStatSummaryVO;
import com.jtzn.emergency.event.pojo.response.MetricCompareVO;
import com.jtzn.emergency.visualization.service.VisualRegionService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 统计服务单元测试：以已知汇总数据核对指标、样本数与风险聚合。
 */
class EventStatServiceTest {

    private final EventStatMapper statMapper = mock(EventStatMapper.class);
    private final VisualRegionService regionService = mock(VisualRegionService.class);
    private final BizScope bizScope = mock(BizScope.class);
    private final EventStatService service = new EventStatService(statMapper, regionService, bizScope);

    @Test
    void buildsSummaryWithRoundedMetricsAndCoverage() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("eventCount", 10L);
        row.put("majorCount", 3L);
        row.put("outcomeSampleCount", 8L);
        row.put("reportSampleCount", 10L);
        row.put("arriveSampleCount", 7L);
        row.put("disposeSampleCount", 7L);
        row.put("lossSampleCount", 5L);
        row.put("costSampleCount", 2L);
        row.put("avgReportMinutes", new BigDecimal("12.34"));
        row.put("avgArriveMinutes", 20.0);
        row.put("avgDisposeMinutes", new BigDecimal("95.56"));
        row.put("directLoss", new BigDecimal("123.456"));
        row.put("indirectLoss", new BigDecimal("20"));
        row.put("disposalCost", new BigDecimal("30000"));
        row.put("casualtyCount", 4L);
        when(statMapper.selectSummary(any())).thenReturn(row);
        when(statMapper.countEffectTasks(any())).thenReturn(4L);
        when(bizScope.readableOrgIds()).thenReturn(List.of(4L));

        EventStatSummaryVO summary = service.summary(new EventStatQuery());

        assertEquals(10L, summary.getEventCount());
        assertEquals(3L, summary.getMajorCount());
        assertEquals(12.3, summary.getAvgReportMinutes(), 0.001);
        assertEquals(95.6, summary.getAvgDisposeMinutes(), 0.001);
        assertEquals(new BigDecimal("123.46"), summary.getDirectLoss());
        assertEquals(new BigDecimal("3.00"), summary.getDisposalCost());
        assertEquals(4L, summary.getCasualtyCount());
        assertEquals(new BigDecimal("50.0"), summary.getEffectCoverageRate());
    }

    @Test
    void comparesCurrentAgainstBaseline() {
        Map<String, Object> current = new LinkedHashMap<>();
        current.put("eventCount", 9L);
        current.put("majorCount", 2L);
        current.put("outcomeSampleCount", 6L);
        current.put("directLoss", new BigDecimal("40"));
        current.put("indirectLoss", BigDecimal.ZERO);
        current.put("disposalCost", BigDecimal.ZERO);
        current.put("casualtyCount", 1L);
        Map<String, Object> baseline = new LinkedHashMap<>();
        baseline.put("eventCount", 6L);
        baseline.put("majorCount", 0L);
        baseline.put("outcomeSampleCount", 4L);
        baseline.put("directLoss", BigDecimal.ZERO);
        baseline.put("indirectLoss", BigDecimal.ZERO);
        baseline.put("disposalCost", BigDecimal.ZERO);
        baseline.put("casualtyCount", 0L);
        when(statMapper.selectSummary(any())).thenReturn(current, baseline);
        when(statMapper.countEffectTasks(any())).thenReturn(0L);

        List<MetricCompareVO> metrics = service.compare(new EventStatQuery(), new EventStatQuery());

        MetricCompareVO eventCount = metrics.stream()
                .filter(item -> "eventCount".equals(item.getKey())).findFirst().orElseThrow();
        assertEquals(new BigDecimal("50.0"), eventCount.getChangeRate());
        assertEquals(new BigDecimal("3.00"), eventCount.getDiff());
        MetricCompareVO majorCount = metrics.stream()
                .filter(item -> "majorCount".equals(item.getKey())).findFirst().orElseThrow();
        assertTrue(majorCount.getNewAdded());
        assertNull(majorCount.getChangeRate());
        MetricCompareVO loss = metrics.stream()
                .filter(item -> "directLoss".equals(item.getKey())).findFirst().orElseThrow();
        assertTrue(loss.getNewAdded());
        assertEquals(new BigDecimal("40.00"), loss.getDiff());
    }

    @Test
    void mergesUnknownRegionsIntoOtherAndRanksByRisk() {
        when(regionService.knownRegionNames()).thenReturn(Set.of("保定段"));
        Map<String, Object> known = new LinkedHashMap<>();
        known.put("regionName", "保定段");
        known.put("eventCount", 2L);
        known.put("majorCount", 1L);
        known.put("directLoss", new BigDecimal("80"));
        Map<String, Object> unknown = new LinkedHashMap<>();
        unknown.put("regionName", "未知区");
        unknown.put("eventCount", 1L);
        unknown.put("majorCount", 0L);
        unknown.put("directLoss", BigDecimal.ZERO);
        when(statMapper.selectRegionAggregates(any())).thenReturn(List.of(known, unknown));
        Map<String, Object> knownCategory = new LinkedHashMap<>();
        knownCategory.put("regionName", "保定段");
        knownCategory.put("category", "交通事故");
        knownCategory.put("categoryCount", 2L);
        Map<String, Object> unknownCategory = new LinkedHashMap<>();
        unknownCategory.put("regionName", "未知区");
        unknownCategory.put("category", "恶劣天气");
        unknownCategory.put("categoryCount", 1L);
        when(statMapper.selectRegionCategoryCounts(any())).thenReturn(List.of(knownCategory, unknownCategory));

        List<EventStatRegionVO> regions = service.regionRisk(new EventStatQuery());

        assertEquals(2, regions.size());
        EventStatRegionVO first = regions.get(0);
        assertEquals("保定段", first.getRegion());
        assertEquals(new BigDecimal("42.0"), first.getRiskIndex());
        assertEquals("交通事故", first.getTopCategory());
        EventStatRegionVO other = regions.get(1);
        assertEquals("其他", other.getRegion());
        assertEquals(new BigDecimal("7.0"), other.getRiskIndex());
    }

    @Test
    void returnsEmptyPageWhenNoEvents() {
        when(statMapper.countEvents(any())).thenReturn(0L);
        PageResult<EventStatRowVO> page = service.pageEvents(new EventStatQuery(), 1, 20);
        assertEquals(0, page.getTotal());
        assertTrue(page.getRecords().isEmpty());
    }
}
