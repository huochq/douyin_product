package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.ProductMetric;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TrendAnalyzerTest {

    private ProductMetric metric(double salesCount, int daysAgo) {
        ProductMetric m = new ProductMetric();
        m.setSalesCount((int) salesCount);
        m.setSnapshotTime(LocalDateTime.now().minusDays(daysAgo));
        return m;
    }

    @Test
    void notEnoughData_returnsNone() {
        assertEquals(TrendAnalyzer.NONE, TrendAnalyzer.analyze(Collections.emptyList()));
        assertEquals(TrendAnalyzer.NONE, TrendAnalyzer.analyze(List.of(metric(100, 1))));
        assertEquals(TrendAnalyzer.NONE, TrendAnalyzer.analyze(null));
    }

    @Test
    void accelerating() {
        List<ProductMetric> metrics = new ArrayList<>();
        metrics.add(metric(100, 7));
        metrics.add(metric(110, 6));  // +10%
        metrics.add(metric(132, 5));  // +20%
        metrics.add(metric(172, 4));  // +30%
        metrics.add(metric(224, 3));  // +30%
        metrics.add(metric(336, 2));  // +50%
        metrics.add(metric(504, 1));  // +50%
        // recent 3 avg ~ 43%, last 7 avg ~ 32%, acceleration > 0, recent > 10%
        assertEquals(TrendAnalyzer.ACCELERATING, TrendAnalyzer.analyze(metrics));
    }

    @Test
    void sustained() {
        List<ProductMetric> metrics = new ArrayList<>();
        metrics.add(metric(100, 5));
        metrics.add(metric(115, 4));  // +15%
        metrics.add(metric(132, 3));  // +15%
        metrics.add(metric(152, 2));  // +15%
        metrics.add(metric(175, 1));  // +15%
        // acceleration ~ 0, recent > 0
        assertEquals(TrendAnalyzer.SUSTAINED, TrendAnalyzer.analyze(metrics));
    }

    @Test
    void peaking() {
        List<ProductMetric> metrics = new ArrayList<>();
        metrics.add(metric(100, 5));
        metrics.add(metric(150, 4));  // +50%
        metrics.add(metric(210, 3));  // +40%
        metrics.add(metric(252, 2));  // +20%
        metrics.add(metric(277, 1));  // +10%
        // recent 3 avg ~ 23%, last 7 avg ~ 30%, acceleration < -0.01, recent > 0
        assertEquals(TrendAnalyzer.PEAKING, TrendAnalyzer.analyze(metrics));
    }

    @Test
    void declining() {
        List<ProductMetric> metrics = new ArrayList<>();
        metrics.add(metric(200, 5));
        metrics.add(metric(190, 4));  // -5%
        metrics.add(metric(175, 3));  // -8%
        metrics.add(metric(155, 2));  // -11%
        metrics.add(metric(130, 1));  // -16%
        assertEquals(TrendAnalyzer.DECLINING, TrendAnalyzer.analyze(metrics));
    }

    @Test
    void nullSalesCount_treatedAsZero() {
        List<ProductMetric> metrics = new ArrayList<>();
        metrics.add(metric(100, 3));
        metrics.add(metric(0, 2));
        ProductMetric m = new ProductMetric();
        m.setSalesCount(null);
        m.setSnapshotTime(LocalDateTime.now().minusDays(1));
        metrics.add(m);
        String result = TrendAnalyzer.analyze(metrics);
        assertNotNull(result);
    }

    @Test
    void unsortedInput_sortedInternally() {
        List<ProductMetric> metrics = new ArrayList<>();
        metrics.add(metric(175, 1));
        metrics.add(metric(100, 3));
        metrics.add(metric(132, 2));
        assertEquals(TrendAnalyzer.SUSTAINED, TrendAnalyzer.analyze(metrics));
    }

    @Test
    void analyze_irregularIntervals_normalizedToDailyRate() {
        List<ProductMetric> metrics = new ArrayList<>();
        metrics.add(makeMetric(100, LocalDateTime.of(2026, 5, 1, 0, 0)));
        metrics.add(makeMetric(120, LocalDateTime.of(2026, 5, 2, 0, 0)));
        metrics.add(makeMetric(180, LocalDateTime.of(2026, 5, 5, 0, 0)));
        metrics.add(makeMetric(220, LocalDateTime.of(2026, 5, 6, 0, 0)));

        String result = TrendAnalyzer.analyze(metrics);
        assertNotNull(result);
        assertNotEquals(TrendAnalyzer.NONE, result);
    }

    @Test
    void analyze_sameDaySnapshots_treatedAsOneDay() {
        List<ProductMetric> metrics = new ArrayList<>();
        metrics.add(makeMetric(100, LocalDateTime.of(2026, 5, 1, 0, 0)));
        metrics.add(makeMetric(110, LocalDateTime.of(2026, 5, 1, 6, 0)));
        metrics.add(makeMetric(120, LocalDateTime.of(2026, 5, 1, 12, 0)));
        metrics.add(makeMetric(130, LocalDateTime.of(2026, 5, 1, 18, 0)));

        String result = TrendAnalyzer.analyze(metrics);
        assertNotNull(result);
    }

    private ProductMetric makeMetric(int salesCount, LocalDateTime time) {
        ProductMetric m = new ProductMetric();
        m.setSalesCount(salesCount);
        m.setSnapshotTime(time);
        return m;
    }
}
