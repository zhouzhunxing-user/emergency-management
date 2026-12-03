package com.jtzn.emergency.evaluation.calculator;

import com.jtzn.emergency.evaluation.service.EvalMetricsService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/**
 * 内置自动取数实现注册检查。
 */
class BuiltinIndicatorCalculatorsTest {

    @Test
    void coversAllSixteenCodesExactlyOnce() {
        EvalMetricsService metrics = mock(EvalMetricsService.class);
        List<IndicatorCalculator> calculators = List.of(
                new DutyAttendRateCalculator(metrics),
                new RecordOntimeRateCalculator(metrics),
                new StaffCertRateCalculator(metrics),
                new StaffSufficiencyCalculator(metrics),
                new MaterialWarnRateCalculator(metrics),
                new DrillCompletionRateCalculator(metrics),
                new CameraOnlineRateCalculator(metrics),
                new EquipmentIntactRateCalculator(metrics),
                new TeamArriveSpeedCalculator(metrics),
                new TeamCommandTimeCalculator(metrics),
                new DispatchResponseTimeCalculator(metrics),
                new SchemeGenerateTimeCalculator(metrics),
                new PlanResGapRateCalculator(metrics),
                new PlanDisposeEfficiencyCalculator(metrics),
                new ComplaintSatisfactionCalculator(metrics),
                new ArrivePunctualityCalculator(metrics));
        Set<String> codes = calculators.stream().map(IndicatorCalculator::code).collect(Collectors.toSet());
        assertEquals(16, calculators.size());
        assertEquals(16, codes.size());
    }
}
