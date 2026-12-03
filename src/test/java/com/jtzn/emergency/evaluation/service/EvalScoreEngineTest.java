package com.jtzn.emergency.evaluation.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtzn.emergency.evaluation.entity.EvalIndicator;
import com.jtzn.emergency.evaluation.entity.EvalScore;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 计分引擎单元测试。
 */
class EvalScoreEngineTest {

    private final EvalScoreEngine engine = new EvalScoreEngine(new ObjectMapper());
    private static final String GRADE = "[{\"name\":\"优秀\",\"min\":90},{\"name\":\"良好\",\"min\":80},"
            + "{\"name\":\"一般\",\"min\":70},{\"name\":\"待提升\",\"min\":0}]";

    @Test
    void calculatesDimensionAndTotalByWeight() {
        EvalIndicator dimensionA = dimension(1L, "队伍", 60, indicator(11L, 1, 100L), indicator(12L, 3, 80L));
        EvalIndicator dimensionB = dimension(2L, "资源", 40, indicator(21L, 1, 90L));
        Map<Long, EvalScore> scores = Map.of(
                11L, score(11L, 100), 12L, score(12L, 80), 21L, score(21L, 90));
        EvalScoreEngine.Summary summary = engine.calculate(List.of(dimensionA, dimensionB), scores, GRADE);
        assertEquals(new BigDecimal("85.0"), summary.dimensionScores().get(1L));
        assertEquals(new BigDecimal("87.0"), summary.totalScore());
        assertEquals("良好", summary.grade());
    }

    @Test
    void excludesNotApplicableIndicators() {
        EvalIndicator dimension = dimension(1L, "队伍", 100,
                indicator(11L, 1, 100L), indicator(12L, 1, 0L));
        EvalScore na = score(12L, null);
        na.setNotApplicable(1);
        EvalScoreEngine.Summary summary = engine.calculate(List.of(dimension),
                Map.of(11L, score(11L, 70), 12L, na), GRADE);
        assertEquals(new BigDecimal("70.0"), summary.totalScore());
        assertEquals("一般", summary.grade());
    }

    @Test
    void returnsNullWhenNoScores() {
        EvalIndicator dimension = dimension(1L, "队伍", 100, indicator(11L, 1, 0L));
        EvalScoreEngine.Summary summary = engine.calculate(List.of(dimension), Map.of(), GRADE);
        assertNull(summary.totalScore());
        assertNull(summary.grade());
    }

    @Test
    void picksHeaviestHarmLevel() {
        EvalIndicator hazard = dimension(9L, "危害性", 0,
                indicator(91L, 0, 0L), indicator(92L, 0, 0L), indicator(93L, 0, 0L));
        EvalScore one = score(91L, 25);
        one.setGradeLabel("轻微");
        EvalScore two = score(92L, 75);
        two.setGradeLabel("较大");
        EvalScore three = score(93L, 50);
        three.setGradeLabel("一般");
        String level = engine.harmLevel(List.of(hazard), Map.of(91L, one, 92L, two, 93L, three));
        assertEquals("较大", level);
    }

    private EvalIndicator dimension(Long id, String name, int weight, EvalIndicator... children) {
        EvalIndicator indicator = new EvalIndicator();
        indicator.setIndicatorId(id);
        indicator.setIndicatorName(name);
        indicator.setLevel(1);
        indicator.setWeight(BigDecimal.valueOf(weight));
        List<EvalIndicator> list = new ArrayList<>(List.of(children));
        indicator.setChildren(list);
        return indicator;
    }

    private EvalIndicator indicator(Long id, int weight, long score) {
        EvalIndicator indicator = new EvalIndicator();
        indicator.setIndicatorId(id);
        indicator.setIndicatorName("指标" + id);
        indicator.setLevel(2);
        indicator.setWeight(BigDecimal.valueOf(weight));
        indicator.setScoreType("MANUAL");
        return indicator;
    }

    private EvalScore score(Long indicatorId, Integer value) {
        EvalScore score = new EvalScore();
        score.setIndicatorId(indicatorId);
        score.setScore(value == null ? null : BigDecimal.valueOf(value));
        score.setNotApplicable(0);
        return score;
    }
}
