package com.douyin.assistant.module.product.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProfitCalculatorTest {

    @Test
    void calc_allHigh_shouldReturnHighProfit() {
        int result = ProfitCalculator.calc(80, 75, 70, 3.0);
        assertTrue(result >= 70);
    }

    @Test
    void calc_lowCommission_highReturnRate_shouldReturnLowProfit() {
        int result = ProfitCalculator.calc(20, 20, 30, 25.0);
        assertTrue(result < 30);
    }

    @Test
    void calc_nullConversionRate_usesDefault50() {
        int withNull = ProfitCalculator.calc(70, 60, null, 5.0);
        int withFifty = ProfitCalculator.calc(70, 60, 50, 5.0);
        assertEquals(withFifty, withNull);
    }

    @Test
    void returnPenalty_tieredCorrectly() {
        assertEquals(0, ProfitCalculator.returnPenalty(3.0));
        assertEquals(0, ProfitCalculator.returnPenalty(5.0));
        assertEquals(10, ProfitCalculator.returnPenalty(7.5));
        assertEquals(25, ProfitCalculator.returnPenalty(15.0));
        assertEquals(50, ProfitCalculator.returnPenalty(25.0));
    }

    @Test
    void calc_nullReturnRate_noPenalty() {
        int result = ProfitCalculator.calc(80, 80, 80, null);
        assertEquals(80, result);
    }
}
