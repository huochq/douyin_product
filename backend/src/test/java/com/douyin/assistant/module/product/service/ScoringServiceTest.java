package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.ProductMetric;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScoringServiceTest {

    @Test
    void marketHeat_trendAccelerating_highSales_shouldBeHigh() {
        int heat = MarketHeatCalculator.calc(
                MarketHeatCalculator.trendToScore("accelerating"), 90, 80, 70);
        assertTrue(heat >= 80);
    }

    @Test
    void profit_highCommission_lowReturn_shouldBeHigh() {
        int profit = ProfitCalculator.calc(85, 80, 70, 3.0);
        assertTrue(profit >= 70);
    }

    @Test
    void competition_lowPromoter_shouldBeHigh() {
        int comp = CompetitionAnalyzer.calc(15, 60, 80, 70);
        assertTrue(comp >= 60);
    }

    @Test
    void decisionCard_highScore_shouldBeLevelA() {
        String level = DecisionCardBuilder.recommendLevel(88, 80, 75);
        assertEquals("A", level);
    }

    @Test
    void decisionCard_riskRed_shouldBeLevelD() {
        String level = DecisionCardBuilder.recommendLevel(88, 80, 75, "red");
        assertEquals("D", level);
    }

    @Test
    void trendAnalyzer_normalGrowth_shouldDetect() {
        List<ProductMetric> metrics = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ProductMetric m = new ProductMetric();
            m.setSalesCount(100 + i * 20);
            m.setSnapshotTime(LocalDateTime.of(2026, 5, i + 1, 0, 0));
            metrics.add(m);
        }
        assertEquals("accelerating", TrendAnalyzer.analyze(metrics));
    }

    @Test
    void riskEvaluator_promoter2xP80_shouldBeRed() {
        ProductMetric m = new ProductMetric();
        m.setPromoterCount(201);
        assertEquals("red", RiskEvaluator.evaluateCompetition(m, 100));
    }
}
