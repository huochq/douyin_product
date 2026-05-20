package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.Product;
import com.douyin.assistant.module.product.model.ProductMetric;

public class RiskEvaluator {

    public static final String RED = "red";
    public static final String YELLOW = "yellow";
    public static final String GREEN = "green";

    public static String evaluateQuality(Product p) {
        if (p.getShopScore() != null && p.getShopScore().doubleValue() < 4.0) return RED;
        if (p.getReturnRate() != null && p.getReturnRate().doubleValue() > 20) return RED;
        if (p.getProductRating() != null && p.getProductRating().doubleValue() < 3.5) return YELLOW;
        return GREEN;
    }

    public static String evaluateCompetition(ProductMetric m, double categoryPromoterP80) {
        if (m == null || m.getPromoterCount() == null) return GREEN;
        double count = m.getPromoterCount().doubleValue();
        if (count > categoryPromoterP80 * 2) return RED;
        if (count > categoryPromoterP80) return YELLOW;
        return GREEN;
    }

    public static String combineRisk(String qualityRisk, String competitionRisk) {
        if (RED.equals(qualityRisk) || RED.equals(competitionRisk)) return RED;
        if (YELLOW.equals(qualityRisk) || YELLOW.equals(competitionRisk)) return YELLOW;
        return GREEN;
    }

    public static String buildRiskDetail(String qualityRisk, String competitionRisk) {
        return String.format("{\"quality\":\"%s\",\"competition\":\"%s\"}", qualityRisk, competitionRisk);
    }
}
