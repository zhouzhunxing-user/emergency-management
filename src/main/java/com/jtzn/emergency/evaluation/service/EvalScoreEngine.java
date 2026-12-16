package com.jtzn.emergency.evaluation.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.evaluation.entity.EvalIndicator;
import com.jtzn.emergency.evaluation.entity.EvalScore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 评估计分引擎：按 3.4.3 节计算维度得分、总分、等级与危害等级。
 */
@Service
@RequiredArgsConstructor
public class EvalScoreEngine {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final List<String> HARM_ORDER = List.of("轻微", "一般", "较大", "重大");

    private final ObjectMapper objectMapper;

    /**
     * 计分结果。
     *
     * @param totalScore      总分，无有效评分时为 null
     * @param grade           等级
     * @param dimensionScores 维度得分
     */
    public record Summary(BigDecimal totalScore, String grade, Map<Long, BigDecimal> dimensionScores) {
    }

    /**
     * 按维度权重与指标权重计算总分。
     *
     * @param dimensions       维度与指标
     * @param scores           指标评分，键为指标ID
     * @param gradeConfig      等级线 JSON
     * @return 计分结果
     */
    public Summary calculate(List<EvalIndicator> dimensions, Map<Long, EvalScore> scores, String gradeConfig) {
        Map<Long, BigDecimal> dimensionScores = new LinkedHashMap<>();
        BigDecimal weightedTotal = BigDecimal.ZERO;
        BigDecimal weightSum = BigDecimal.ZERO;
        for (EvalIndicator dimension : dimensions) {
            if (dimension.getWeight() == null || dimension.getWeight().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal weightedScore = BigDecimal.ZERO;
            BigDecimal indicatorWeightSum = BigDecimal.ZERO;
            for (EvalIndicator indicator : safeChildren(dimension)) {
                EvalScore score = scores.get(indicator.getIndicatorId());
                if (score == null || Integer.valueOf(1).equals(score.getNotApplicable()) || score.getScore() == null) {
                    continue;
                }
                BigDecimal weight = indicator.getWeight() == null ? BigDecimal.ZERO : indicator.getWeight();
                if (weight.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                weightedScore = weightedScore.add(score.getScore().multiply(weight));
                indicatorWeightSum = indicatorWeightSum.add(weight);
            }
            if (indicatorWeightSum.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal dimensionScore = weightedScore.divide(indicatorWeightSum, 1, RoundingMode.HALF_UP);
            dimensionScores.put(dimension.getIndicatorId(), dimensionScore);
            weightedTotal = weightedTotal.add(dimensionScore.multiply(dimension.getWeight()));
            weightSum = weightSum.add(dimension.getWeight());
        }
        if (weightSum.compareTo(BigDecimal.ZERO) <= 0) {
            return new Summary(null, null, dimensionScores);
        }
        BigDecimal total = weightedTotal.divide(weightSum, 1, RoundingMode.HALF_UP);
        return new Summary(total, gradeOf(total, gradeConfig), dimensionScores);
    }

    /**
     * 按等级线解析等级。
     *
     * @param total       总分
     * @param gradeConfig 等级线 JSON
     * @return 等级名称
     */
    public String gradeOf(BigDecimal total, String gradeConfig) {
        if (total == null) {
            return null;
        }
        try {
            JsonNode array = objectMapper.readTree(gradeConfig == null ? "[]" : gradeConfig);
            if (array.isArray()) {
                String grade = null;
                BigDecimal best = null;
                for (JsonNode node : array) {
                    BigDecimal min = BigDecimal.valueOf(node.path("min").asDouble(0));
                    if (total.compareTo(min) >= 0 && (best == null || min.compareTo(best) > 0)) {
                        best = min;
                        grade = node.path("name").asText();
                    }
                }
                if (grade != null) {
                    return grade;
                }
            }
        } catch (Exception ignored) {
            // 配置异常时按默认等级线处理
        }
        if (total.compareTo(BigDecimal.valueOf(90)) >= 0) return "优秀";
        if (total.compareTo(BigDecimal.valueOf(80)) >= 0) return "良好";
        if (total.compareTo(BigDecimal.valueOf(70)) >= 0) return "一般";
        return "待提升";
    }

    /**
     * 预案危害等级：取不计分维度中最重的一档。
     *
     * @param dimensions 维度与指标
     * @param scores     指标评分
     * @return 危害等级
     */
    public String harmLevel(List<EvalIndicator> dimensions, Map<Long, EvalScore> scores) {
        String result = null;
        for (EvalIndicator dimension : dimensions) {
            if (dimension.getWeight() != null && dimension.getWeight().compareTo(BigDecimal.ZERO) > 0) {
                continue;
            }
            for (EvalIndicator indicator : safeChildren(dimension)) {
                EvalScore score = scores.get(indicator.getIndicatorId());
                if (score == null || Integer.valueOf(1).equals(score.getNotApplicable())
                        || score.getGradeLabel() == null) {
                    continue;
                }
                if (result == null || indexOfHarm(score.getGradeLabel()) > indexOfHarm(result)) {
                    result = score.getGradeLabel();
                }
            }
        }
        return result;
    }

    /**
     * 校验并补全百分制分数。
     *
     * @param value 分数
     * @return 分数
     */
    public BigDecimal normalizeScore(BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return value.compareTo(HUNDRED) > 0 ? HUNDRED : value.setScale(1, RoundingMode.HALF_UP);
    }

    private int indexOfHarm(String label) {
        int index = HARM_ORDER.indexOf(label);
        return index < 0 ? -1 : index;
    }

    private List<EvalIndicator> safeChildren(EvalIndicator dimension) {
        return dimension.getChildren() == null ? new ArrayList<>() : dimension.getChildren();
    }
}
