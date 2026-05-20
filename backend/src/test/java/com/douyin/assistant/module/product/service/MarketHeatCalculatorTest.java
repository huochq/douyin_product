package com.douyin.assistant.module.product.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MarketHeatCalculatorTest {

    @Test
    void calc_allHighScores_shouldReturnHighHeat() {
        int result = MarketHeatCalculator.calc(100, 90, 80, 70);
        assertTrue(result >= 80);
    }

    @Test
    void calc_allLowScores_shouldReturnLowHeat() {
        int result = MarketHeatCalculator.calc(10, 10, 20, 20);
        assertTrue(result < 40);
    }

    @Test
    void calc_nullSearchHeat_usesDefault50() {
        int withNull = MarketHeatCalculator.calc(80, 70, null, 60);
        int withFifty = MarketHeatCalculator.calc(80, 70, 50, 60);
        assertEquals(withFifty, withNull);
    }

    @Test
    void calc_nullCategoryTrend_usesDefault50() {
        int withNull = MarketHeatCalculator.calc(80, 70, 60, null);
        int withFifty = MarketHeatCalculator.calc(80, 70, 60, 50);
        assertEquals(withFifty, withNull);
    }

    @Test
    void trendToScore_mappingCorrect() {
        assertEquals(100, MarketHeatCalculator.trendToScore("accelerating"));
        assertEquals(70, MarketHeatCalculator.trendToScore("sustained"));
        assertEquals(40, MarketHeatCalculator.trendToScore("peaking"));
        assertEquals(10, MarketHeatCalculator.trendToScore("declining"));
        assertEquals(50, MarketHeatCalculator.trendToScore("none"));
        assertEquals(50, MarketHeatCalculator.trendToScore("anything"));
    }
}
