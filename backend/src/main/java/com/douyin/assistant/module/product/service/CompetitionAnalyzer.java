package com.douyin.assistant.module.product.service;

public class CompetitionAnalyzer {

    private static final double W_PROMOTER = 0.35;
    private static final double W_TREND = 0.30;
    private static final double W_DIFF = 0.20;
    private static final double W_PRICE = 0.15;

    public static int calc(int promoterPercentile, int compTrendScore,
                           int diffSpaceScore, int priceAdvantageScore) {
        int promoterInverted = 100 - promoterPercentile;

        double raw = promoterInverted * W_PROMOTER
                + compTrendScore * W_TREND
                + diffSpaceScore * W_DIFF
                + priceAdvantageScore * W_PRICE;

        return Math.max(0, Math.min(100, (int) Math.round(raw)));
    }

    public static int competitionTrendScore(String trend) {
        if (trend == null) return 60;
        return switch (trend) {
            case "declining" -> 100;
            case "stable" -> 60;
            case "increasing" -> 30;
            case "surging" -> 10;
            default -> 60;
        };
    }

    public static int diffSpaceScore(int promoterPercentile) {
        if (promoterPercentile < 50) return 80;
        if (promoterPercentile <= 80) return 50;
        return 20;
    }

    public static int priceAdvantageScore(int priceVsAvgPercent) {
        if (priceVsAvgPercent <= 70) return 80;
        if (priceVsAvgPercent <= 120) return 50;
        return 30;
    }
}
