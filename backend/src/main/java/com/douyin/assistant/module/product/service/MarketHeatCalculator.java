package com.douyin.assistant.module.product.service;

public class MarketHeatCalculator {

    private static final double W_TREND = 0.40;
    private static final double W_SALES = 0.25;
    private static final double W_SEARCH = 0.20;
    private static final double W_CATEGORY = 0.15;

    public static int calc(int salesTrendScore, int salesPercentile,
                           Integer searchHeatIndex, Integer categoryTrendScore) {
        int search = searchHeatIndex != null ? searchHeatIndex : 50;
        int catTrend = categoryTrendScore != null ? categoryTrendScore : 50;

        double raw = salesTrendScore * W_TREND
                + salesPercentile * W_SALES
                + search * W_SEARCH
                + catTrend * W_CATEGORY;

        return Math.max(0, Math.min(100, (int) Math.round(raw)));
    }

    public static int trendToScore(String trendSignal) {
        if (trendSignal == null) return 50;
        return switch (trendSignal) {
            case "accelerating" -> 100;
            case "sustained" -> 70;
            case "peaking" -> 40;
            case "declining" -> 10;
            default -> 50;
        };
    }
}
