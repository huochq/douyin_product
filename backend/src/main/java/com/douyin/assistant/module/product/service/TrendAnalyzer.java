package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.ProductMetric;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class TrendAnalyzer {

    public static final String ACCELERATING = "accelerating";
    public static final String SUSTAINED = "sustained";
    public static final String PEAKING = "peaking";
    public static final String DECLINING = "declining";
    public static final String NONE = "none";

    public static String analyze(List<ProductMetric> metrics) {
        if (metrics == null || metrics.size() < 3) return NONE;

        List<ProductMetric> sorted = new ArrayList<>(metrics);
        sorted.sort(Comparator.comparing(ProductMetric::getSnapshotTime));

        List<Double> growthRates = new ArrayList<>();
        for (int i = 1; i < sorted.size(); i++) {
            double prev = sorted.get(i - 1).getSalesCount() != null ? sorted.get(i - 1).getSalesCount() : 0;
            double curr = sorted.get(i).getSalesCount() != null ? sorted.get(i).getSalesCount() : 0;

            double rawGrowth;
            if (prev <= 0) {
                rawGrowth = curr > 0 ? 1.0 : 0.0;
            } else {
                rawGrowth = (curr - prev) / prev;
            }

            // Normalize to daily rate
            long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(
                    sorted.get(i - 1).getSnapshotTime(), sorted.get(i).getSnapshotTime());
            if (daysBetween <= 0) daysBetween = 1;
            growthRates.add(rawGrowth / daysBetween);
        }

        if (growthRates.isEmpty()) return NONE;

        int n = growthRates.size();
        double recentAvg = avg(growthRates, Math.max(0, n - 3), n);
        double longerAvg = avg(growthRates, Math.max(0, n - 7), n);
        double acceleration = recentAvg - longerAvg;

        if (recentAvg < 0) return DECLINING;
        if (acceleration > 0.01 && recentAvg > 0.1) return ACCELERATING;
        if (acceleration < -0.01 && recentAvg > 0) return PEAKING;
        return SUSTAINED;
    }

    private static double avg(List<Double> values, int from, int to) {
        if (from >= to) return 0;
        double sum = 0;
        for (int i = from; i < to; i++) sum += values.get(i);
        return sum / (to - from);
    }
}
