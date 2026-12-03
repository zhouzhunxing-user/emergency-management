package com.jtzn.emergency.event.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 统计口径纯计算单元测试。
 */
class EventStatCalculatorTest {

    @Test
    void calculatesRiskIndexByFormula() {
        assertEquals(new BigDecimal("42.0"),
                EventStatCalculator.riskIndex(2, 1, new BigDecimal("80")));
        assertEquals(new BigDecimal("7.0"),
                EventStatCalculator.riskIndex(1, 0, null));
    }

    @Test
    void capsRiskIndexAtHundred() {
        assertEquals(new BigDecimal("100.0"),
                EventStatCalculator.riskIndex(10, 5, new BigDecimal("800")));
    }

    @Test
    void gradesRiskByThreshold() {
        assertEquals("高风险", EventStatCalculator.riskLevel(new BigDecimal("70.0")));
        assertEquals("中风险", EventStatCalculator.riskLevel(new BigDecimal("45.0")));
        assertEquals("中风险", EventStatCalculator.riskLevel(new BigDecimal("69.9")));
        assertEquals("低风险", EventStatCalculator.riskLevel(new BigDecimal("44.9")));
        assertEquals("低风险", EventStatCalculator.riskLevel(null));
    }

    @Test
    void dividesLossBandsByAmount() {
        assertEquals("重大", EventStatCalculator.lossBand(new BigDecimal("50")));
        assertEquals("较大", EventStatCalculator.lossBand(new BigDecimal("49.99")));
        assertEquals("较大", EventStatCalculator.lossBand(new BigDecimal("20")));
        assertEquals("一般", EventStatCalculator.lossBand(new BigDecimal("19.99")));
        assertEquals("一般", EventStatCalculator.lossBand(new BigDecimal("5")));
        assertEquals("轻微", EventStatCalculator.lossBand(new BigDecimal("4.99")));
        assertEquals("无损失", EventStatCalculator.lossBand(BigDecimal.ZERO));
        assertEquals("无损失", EventStatCalculator.lossBand(null));
    }

    @Test
    void calculatesPercentAndConvertsYuanToWan() {
        assertEquals(new BigDecimal("25.0"), EventStatCalculator.percent(1, 4));
        assertNull(EventStatCalculator.percent(1, 0));
        assertEquals(new BigDecimal("1.23"), EventStatCalculator.toWan(new BigDecimal("12345")));
        assertEquals(new BigDecimal("0.00"), EventStatCalculator.toWan(null));
    }
}
