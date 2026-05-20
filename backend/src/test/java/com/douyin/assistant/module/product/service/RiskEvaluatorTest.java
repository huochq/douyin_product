package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.Product;
import com.douyin.assistant.module.product.model.ProductMetric;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class RiskEvaluatorTest {

    private Product product(double shopScore, double productRating, double returnRate) {
        Product p = new Product();
        p.setShopScore(BigDecimal.valueOf(shopScore));
        p.setProductRating(BigDecimal.valueOf(productRating));
        p.setReturnRate(BigDecimal.valueOf(returnRate));
        return p;
    }

    private ProductMetric metric(int promoterCount) {
        ProductMetric m = new ProductMetric();
        m.setPromoterCount(promoterCount);
        return m;
    }

    @Test
    void lowShopScore_returnsRed() {
        assertEquals(RiskEvaluator.RED, RiskEvaluator.evaluateQuality(product(3.5, 4.5, 5)));
    }

    @Test
    void highReturnRate_returnsRed() {
        assertEquals(RiskEvaluator.RED, RiskEvaluator.evaluateQuality(product(4.8, 4.5, 25)));
    }

    @Test
    void lowProductRating_returnsYellow() {
        assertEquals(RiskEvaluator.YELLOW, RiskEvaluator.evaluateQuality(product(4.8, 3.0, 5)));
    }

    @Test
    void allGood_returnsGreen() {
        assertEquals(RiskEvaluator.GREEN, RiskEvaluator.evaluateQuality(product(4.8, 4.5, 5)));
    }

    @Test
    void nullFields_returnsGreen() {
        Product p = new Product();
        assertEquals(RiskEvaluator.GREEN, RiskEvaluator.evaluateQuality(p));
    }

    @Test
    void highPromoterCount_returnsYellow() {
        assertEquals(RiskEvaluator.YELLOW, RiskEvaluator.evaluateCompetition(metric(200), 150.0));
    }

    @Test
    void lowPromoterCount_returnsGreen() {
        assertEquals(RiskEvaluator.GREEN, RiskEvaluator.evaluateCompetition(metric(100), 150.0));
    }

    @Test
    void nullMetric_returnsGreen() {
        assertEquals(RiskEvaluator.GREEN, RiskEvaluator.evaluateCompetition(null, 150.0));
    }

    @Test
    void combineRisk_redOverridesAll() {
        assertEquals(RiskEvaluator.RED, RiskEvaluator.combineRisk(RiskEvaluator.RED, RiskEvaluator.YELLOW));
        assertEquals(RiskEvaluator.RED, RiskEvaluator.combineRisk(RiskEvaluator.GREEN, RiskEvaluator.RED));
    }

    @Test
    void combineRisk_yellowOverridesGreen() {
        assertEquals(RiskEvaluator.YELLOW, RiskEvaluator.combineRisk(RiskEvaluator.YELLOW, RiskEvaluator.GREEN));
    }

    @Test
    void combineRisk_allGreen() {
        assertEquals(RiskEvaluator.GREEN, RiskEvaluator.combineRisk(RiskEvaluator.GREEN, RiskEvaluator.GREEN));
    }

    @Test
    void buildRiskDetail() {
        assertEquals("{\"quality\":\"red\",\"competition\":\"yellow\"}",
                RiskEvaluator.buildRiskDetail("red", "yellow"));
    }

    @Test
    void evaluateCompetition_promoterTwiceP80_returnsRed() {
        ProductMetric m = new ProductMetric();
        m.setPromoterCount(201);
        assertEquals(RiskEvaluator.RED, RiskEvaluator.evaluateCompetition(m, 100));
    }

    @Test
    void evaluateCompetition_promoterAboveP80_returnsYellow() {
        ProductMetric m = new ProductMetric();
        m.setPromoterCount(150);
        assertEquals(RiskEvaluator.YELLOW, RiskEvaluator.evaluateCompetition(m, 100));
    }

    @Test
    void evaluateCompetition_promoterBelowP80_returnsGreen() {
        ProductMetric m = new ProductMetric();
        m.setPromoterCount(50);
        assertEquals(RiskEvaluator.GREEN, RiskEvaluator.evaluateCompetition(m, 100));
    }
}
