package com.jtzn.emergency.evaluation.calculator;

import com.jtzn.emergency.evaluation.service.EvalMetricsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 内置的 16 个自动取数指标实现，按编码注册到 Spring 容器。
 */
final class BuiltinIndicatorCalculators {

    private BuiltinIndicatorCalculators() {
    }
}

@Component
@RequiredArgsConstructor
class DutyAttendRateCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "DUTY_ATTEND_RATE";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.dutyAttendRate(context);
    }
}

@Component
@RequiredArgsConstructor
class RecordOntimeRateCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "RECORD_ONTIME_RATE";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.recordOnTimeRate(context);
    }
}

@Component
@RequiredArgsConstructor
class StaffCertRateCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "STAFF_CERT_RATE";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.staffCertRate(context);
    }
}

@Component
@RequiredArgsConstructor
class StaffSufficiencyCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "STAFF_SUFFICIENCY";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.staffSufficiency(context);
    }
}

@Component
@RequiredArgsConstructor
class MaterialWarnRateCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "MATERIAL_WARN_RATE";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.materialWarnRate(context);
    }
}

@Component
@RequiredArgsConstructor
class DrillCompletionRateCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "DRILL_COMPLETION_RATE";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.drillCompletionRate(context);
    }
}

@Component
@RequiredArgsConstructor
class CameraOnlineRateCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "CAMERA_ONLINE_RATE";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.cameraOnlineRate(context);
    }
}

@Component
@RequiredArgsConstructor
class EquipmentIntactRateCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "EQUIPMENT_INTACT_RATE";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.equipmentIntactRate(context);
    }
}

@Component
@RequiredArgsConstructor
class TeamArriveSpeedCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "TEAM_ARRIVE_SPEED";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.teamArriveSpeed(context);
    }
}

@Component
@RequiredArgsConstructor
class TeamCommandTimeCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "TEAM_COMMAND_TIME";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.teamCommandTime(context);
    }
}

@Component
@RequiredArgsConstructor
class DispatchResponseTimeCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "DISPATCH_RESPONSE_TIME";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.dispatchResponseTime(context);
    }
}

@Component
@RequiredArgsConstructor
class SchemeGenerateTimeCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "SCHEME_GENERATE_TIME";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.schemeGenerateTime(context);
    }
}

@Component
@RequiredArgsConstructor
class PlanResGapRateCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "PLAN_RES_GAP_RATE";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.planResGapRate(context);
    }
}

@Component
@RequiredArgsConstructor
class PlanDisposeEfficiencyCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "PLAN_DISPOSE_EFFICIENCY";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.planDisposeEfficiency(context);
    }
}

@Component
@RequiredArgsConstructor
class ComplaintSatisfactionCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "COMPLAINT_SATISFACTION";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.complaintSatisfaction(context);
    }
}

@Component
@RequiredArgsConstructor
class ArrivePunctualityCalculator implements IndicatorCalculator {
    private final EvalMetricsService metrics;

    public String code() {
        return "ARRIVE_PUNCTUALITY";
    }

    public CalcResult calculate(EvalCalculatorContext context) {
        return metrics.arrivePunctuality(context);
    }
}
