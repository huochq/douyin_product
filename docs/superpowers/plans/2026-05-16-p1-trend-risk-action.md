# P1: 趋势加速、风险评估、行动建议 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add trend acceleration detection, risk assessment, and action recommendation labels to the scoring system, with upgraded frontend views to display them.

**Architecture:** Two new utility classes (TrendAnalyzer, RiskEvaluator) for testable pure-function logic. Results stored in new columns on `product_score`. Frontend views get colored badges for action labels, risk levels, and trend signals. ProductService N+1 query is fixed along the way.

**Tech Stack:** Java 17, Spring Boot 3.x, MyBatis-Plus, JUnit 5, Vue 3, Element Plus, ECharts

**Prerequisites:** Database must be rebuilt from `sql/init.sql` (schema changed in both P0 and P1).

---

## File Structure

**New files:**
- `backend/src/main/java/com/douyin/assistant/module/product/service/TrendAnalyzer.java` — Trend acceleration computation
- `backend/src/main/java/com/douyin/assistant/module/product/service/RiskEvaluator.java` — Risk assessment
- `backend/src/test/java/com/douyin/assistant/module/product/service/TrendAnalyzerTest.java` — Unit tests
- `backend/src/test/java/com/douyin/assistant/module/product/service/RiskEvaluatorTest.java` — Unit tests

**Modified files:**
- `sql/init.sql` — Add trend_signal, risk_level, risk_detail, action_label to product_score
- `backend/.../model/ProductScore.java` — Add 4 new fields
- `backend/.../mapper/ProductMetricMapper.java` — Add 14-day history query
- `backend/.../service/ScoringService.java` — Integrate trend, risk, action label
- `backend/.../service/ProductService.java` — Fix N+1 query, parse scoreDetail
- `backend/.../controller/DashboardController.java` — Add watch/avoid/action counts
- `frontend/src/api/index.js` — Add watch/avoid API, getDashboardSummary update
- `frontend/src/stores/index.js` — Support watch/avoid types in product store
- `frontend/src/router/index.js` — Add watch/avoid routes
- `frontend/src/App.vue` — Add watch/avoid nav items
- `frontend/src/views/product/HotRank.vue` — Add action label, risk tag, trend signal
- `frontend/src/views/product/RisingList.vue` — Same
- `frontend/src/views/product/BlueOcean.vue` — Same
- `frontend/src/views/product/ProductDetail.vue` — Add trend/risk/action display, fix scoreDetail
- `frontend/src/views/Dashboard.vue` — Upgrade summary with action labels

---

### Task 1: Schema + Model 变更

**Files:**
- Modify: `sql/init.sql:78-89`
- Modify: `backend/src/main/java/com/douyin/assistant/module/product/model/ProductScore.java`

- [ ] **Step 1: Update product_score table in init.sql**

Replace the product_score CREATE TABLE (lines 78-89) with:

```sql
CREATE TABLE IF NOT EXISTS product_score (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    total_score DECIMAL(5,2) NOT NULL COMMENT '综合评分(0-100)',
    score_detail JSON COMMENT '各维度得分明细',
    product_type ENUM('hot','rising','blueocean','watch','avoid','low') NOT NULL,
    trend_signal VARCHAR(15) DEFAULT 'none' COMMENT '趋势信号: accelerating/sustained/peaking/declining/none',
    risk_level VARCHAR(10) DEFAULT 'green' COMMENT '风险等级: red/yellow/green',
    risk_detail JSON COMMENT '品质和竞争风险详情',
    action_label VARCHAR(20) COMMENT '行动建议: 立即跟进/提前布局/可以测试/观望/别碰',
    calculated_at DATETIME NOT NULL,
    UNIQUE INDEX uk_product_calculated (product_id, calculated_at),
    INDEX idx_type_score (product_type, total_score DESC),
    INDEX idx_calculated (calculated_at),
    INDEX idx_action_label (action_label)
) ENGINE=InnoDB COMMENT='选品评分表';
```

- [ ] **Step 2: Update ProductScore.java**

Replace the full content of `ProductScore.java` with:

```java
package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("product_score")
public class ProductScore {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long productId;
    private Long categoryId;
    private BigDecimal totalScore;
    private String scoreDetail;
    private String productType;
    private String trendSignal;
    private String riskLevel;
    private String riskDetail;
    private String actionLabel;
    private LocalDateTime calculatedAt;
}
```

- [ ] **Step 3: Commit**

```bash
git add sql/init.sql backend/src/main/java/com/douyin/assistant/module/product/model/ProductScore.java
git commit -m "feat: add trend_signal, risk_level, action_label to product_score schema and model"
```

---

### Task 2: Mapper 新增 14 天历史查询

**Files:**
- Modify: `backend/src/main/java/com/douyin/assistant/module/product/mapper/ProductMetricMapper.java`

- [ ] **Step 1: Add historical metrics query**

Add this method to `ProductMetricMapper.java` after the existing `selectLatestByCategoryId` method:

```java
@Select("SELECT pm.* FROM product_metric pm " +
        "INNER JOIN product p ON pm.product_id = p.id " +
        "WHERE p.category_id = #{categoryId} " +
        "AND pm.snapshot_time >= #{since} " +
        "ORDER BY pm.product_id, pm.snapshot_time ASC")
List<ProductMetric> selectMetricsByCategoryIdSince(
        @Param("categoryId") Long categoryId,
        @Param("since") LocalDateTime since);
```

Also add the `LocalDateTime` import if not present:

```java
import java.time.LocalDateTime;
```

- [ ] **Step 2: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/mapper/ProductMetricMapper.java
git commit -m "feat: add 14-day historical metrics query for trend detection"
```

---

### Task 3: TrendAnalyzer 趋势检测（TDD）

**Files:**
- Create: `backend/src/test/java/com/douyin/assistant/module/product/service/TrendAnalyzerTest.java`
- Create: `backend/src/main/java/com/douyin/assistant/module/product/service/TrendAnalyzer.java`

- [ ] **Step 1: Write the test class**

Create `backend/src/test/java/com/douyin/assistant/module/product/service/TrendAnalyzerTest.java`:

```java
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
        // recent 3 avg ≈ 43%, last 7 avg ≈ 32%, acceleration > 0, recent > 10%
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
        // acceleration ≈ 0, recent > 0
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
        // recent 3 avg ≈ 23%, last 7 avg ≈ 30%, acceleration < -0.01, recent > 0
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
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd E:/work/01_gitProject/myDemo/douyin-product-assistant/backend && mvn test -pl . -Dtest=TrendAnalyzerTest -Dsurefire.failIfNoSpecifiedTests=false 2>&1 | tail -5`

Expected: Compilation error — TrendAnalyzer class does not exist.

- [ ] **Step 3: Write TrendAnalyzer implementation**

Create `backend/src/main/java/com/douyin/assistant/module/product/service/TrendAnalyzer.java`:

```java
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
            if (prev <= 0) {
                growthRates.add(curr > 0 ? 1.0 : 0.0);
            } else {
                growthRates.add((curr - prev) / prev);
            }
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
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd E:/work/01_gitProject/myDemo/douyin-product-assistant/backend && mvn test -pl . -Dtest=TrendAnalyzerTest 2>&1 | tail -10`

Expected: All 7 tests PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/TrendAnalyzer.java backend/src/test/java/com/douyin/assistant/module/product/service/TrendAnalyzerTest.java
git commit -m "feat: add TrendAnalyzer for trend acceleration detection with tests"
```

---

### Task 4: RiskEvaluator 风险评估（TDD）

**Files:**
- Create: `backend/src/test/java/com/douyin/assistant/module/product/service/RiskEvaluatorTest.java`
- Create: `backend/src/main/java/com/douyin/assistant/module/product/service/RiskEvaluator.java`

- [ ] **Step 1: Write the test class**

Create `backend/src/test/java/com/douyin/assistant/module/product/service/RiskEvaluatorTest.java`:

```java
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
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd E:/work/01_gitProject/myDemo/douyin-product-assistant/backend && mvn test -pl . -Dtest=RiskEvaluatorTest -Dsurefire.failIfNoSpecifiedTests=false 2>&1 | tail -5`

Expected: Compilation error — RiskEvaluator class does not exist.

- [ ] **Step 3: Write RiskEvaluator implementation**

Create `backend/src/main/java/com/douyin/assistant/module/product/service/RiskEvaluator.java`:

```java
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
        if (m.getPromoterCount().doubleValue() > categoryPromoterP80) return YELLOW;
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
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd E:/work/01_gitProject/myDemo/douyin-product-assistant/backend && mvn test -pl . -Dtest=RiskEvaluatorTest 2>&1 | tail -10`

Expected: All 12 tests PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/RiskEvaluator.java backend/src/test/java/com/douyin/assistant/module/product/service/RiskEvaluatorTest.java
git commit -m "feat: add RiskEvaluator for quality and competition risk assessment with tests"
```

---

### Task 5: ScoringService 集成趋势、风险、行动建议

**Files:**
- Modify: `backend/src/main/java/com/douyin/assistant/module/product/service/ScoringService.java`

This is the core integration task. We modify `calculateForCategory` to use TrendAnalyzer and RiskEvaluator, update `classify` to use risk level, and add `computeActionLabel`.

- [ ] **Step 1: Add imports to ScoringService.java**

Add these imports after the existing imports:

```java
import java.util.Collections;
```

No other new imports needed — `TrendAnalyzer` and `RiskEvaluator` are in the same package.

- [ ] **Step 2: Replace calculateForCategory method**

Replace the entire `calculateForCategory` method (lines 46-112) with:

```java
@Transactional
protected void calculateForCategory(Category cat) {
    List<Product> products = productMapper.selectByCategoryId(cat.getId());
    if (products.isEmpty()) return;

    List<ProductMetric> latestMetrics = metricMapper.selectLatestByCategoryId(cat.getId());
    Map<Long, ProductMetric> metricMap = latestMetrics.stream()
            .collect(Collectors.toMap(ProductMetric::getProductId, m -> m, (a, b) -> a));

    // 14-day historical metrics for trend detection
    LocalDateTime since = LocalDateTime.now().minusDays(14);
    List<ProductMetric> historicalMetrics = metricMapper.selectMetricsByCategoryIdSince(cat.getId(), since);
    Map<Long, List<ProductMetric>> metricsByProduct = historicalMetrics.stream()
            .collect(Collectors.groupingBy(ProductMetric::getProductId));

    // Category promoter distribution for competition risk
    List<Double> promoterCounts = new ArrayList<>();
    for (Product p : products) {
        ProductMetric m = metricMap.get(p.getId());
        promoterCounts.add(m != null && m.getPromoterCount() != null
                ? m.getPromoterCount().doubleValue() : 0.0);
    }
    Collections.sort(promoterCounts);
    double categoryPromoterP80 = percentileValue(promoterCounts, 80);

    BigDecimal w1 = BigDecimal.valueOf(cat.getWeightSales());
    BigDecimal w2 = BigDecimal.valueOf(cat.getWeightConversion());
    BigDecimal w3 = BigDecimal.valueOf(cat.getWeightCommission());
    BigDecimal w4 = BigDecimal.valueOf(cat.getWeightCompetition());
    BigDecimal w5 = BigDecimal.valueOf(cat.getWeightQuality() != null ? cat.getWeightQuality() : 15);
    BigDecimal total = w1.add(w2).add(w3).add(w4).add(w5);
    if (total.compareTo(BigDecimal.ZERO) == 0) return;

    BigDecimal nw1 = w1.divide(total, 4, RoundingMode.HALF_UP);
    BigDecimal nw2 = w2.divide(total, 4, RoundingMode.HALF_UP);
    BigDecimal nw4 = w4.divide(total, 4, RoundingMode.HALF_UP);
    BigDecimal nw5 = w5.divide(total, 4, RoundingMode.HALF_UP);

    List<Double> salesValues = new ArrayList<>();
    List<Double> commissionValues = new ArrayList<>();
    List<Double> competitionValues = new ArrayList<>();
    List<Double> qualityValues = new ArrayList<>();

    for (Product p : products) {
        ProductMetric m = metricMap.get(p.getId());
        salesValues.add(calcSalesRaw(m));
        commissionValues.add(calcCommissionRaw(p));
        competitionValues.add(calcCompetitionRaw(m));
        qualityValues.add(calcQualityRaw(p));
    }

    for (int i = 0; i < products.size(); i++) {
        Product p = products.get(i);
        ProductMetric m = metricMap.get(p.getId());

        int salesScore = percentileRank(salesValues, salesValues.get(i));
        int commissionScore = percentileRank(commissionValues, commissionValues.get(i));
        int competitionScore = 100 - percentileRank(competitionValues, competitionValues.get(i));
        int qualityScore = percentileRank(qualityValues, qualityValues.get(i));

        BigDecimal composite = BigDecimal.valueOf(salesScore).multiply(nw1)
                .add(BigDecimal.valueOf(commissionScore).multiply(nw2))
                .add(BigDecimal.valueOf(competitionScore).multiply(nw4))
                .add(BigDecimal.valueOf(qualityScore).multiply(nw5));

        // P1: Trend detection
        List<ProductMetric> productHistory = metricsByProduct.getOrDefault(p.getId(), Collections.emptyList());
        String trendSignal = TrendAnalyzer.analyze(productHistory);

        // P1: Risk assessment
        String qualityRisk = RiskEvaluator.evaluateQuality(p);
        String competitionRisk = RiskEvaluator.evaluateCompetition(m, categoryPromoterP80);
        String riskLevel = RiskEvaluator.combineRisk(qualityRisk, competitionRisk);
        String riskDetail = RiskEvaluator.buildRiskDetail(qualityRisk, competitionRisk);

        // P1: Classify with risk awareness
        String type = classify(composite.intValue(), salesScore, competitionScore, m, riskLevel);

        // P1: Action label
        String actionLabel = computeActionLabel(type, trendSignal, riskLevel);

        String detail = String.format(
                "{\"sales\":%d,\"commission\":%d,\"competition\":%d,\"quality\":%d}",
                salesScore, commissionScore, competitionScore, qualityScore);

        ProductScore score = new ProductScore();
        score.setProductId(p.getId());
        score.setCategoryId(cat.getId());
        score.setTotalScore(composite.setScale(2, RoundingMode.HALF_UP));
        score.setScoreDetail(detail);
        score.setProductType(type);
        score.setTrendSignal(trendSignal);
        score.setRiskLevel(riskLevel);
        score.setRiskDetail(riskDetail);
        score.setActionLabel(actionLabel);
        score.setCalculatedAt(LocalDateTime.now());

        scoreMapper.insert(score);
    }
}
```

- [ ] **Step 3: Replace classify method**

Replace the `classify` method (lines 145-157) with:

```java
private String classify(int composite, int salesScore, int competitionScore,
                        ProductMetric m, String riskLevel) {
    if ("red".equals(riskLevel)) return "avoid";

    if (composite >= 80 && salesScore >= 70) return "hot";
    if (composite >= 60 && salesScore >= 50) return "rising";
    if (competitionScore >= 80 && composite >= 50) {
        if (m != null && m.getSalesCount() != null && m.getSalesCount() > 0) return "blueocean";
    }
    if (composite >= 30) return "watch";
    return "low";
}
```

Note: The old `classify` signature included `Product p` — now we use `riskLevel` instead of checking product fields directly.

- [ ] **Step 4: Add computeActionLabel and percentileValue methods**

Add these two methods before `cleanOldScores`:

```java
private String computeActionLabel(String type, String trendSignal, String riskLevel) {
    if ("red".equals(riskLevel)) return "别碰";

    return switch (type) {
        case "hot" -> TrendAnalyzer.ACCELERATING.equals(trendSignal) ? "立即跟进" : "提前布局";
        case "rising" -> TrendAnalyzer.ACCELERATING.equals(trendSignal) ? "立即跟进" : "提前布局";
        case "blueocean" -> "可以测试";
        case "watch" -> "观望";
        case "avoid" -> "别碰";
        default -> "观望";
    };
}

private double percentileValue(List<Double> sortedValues, int percentile) {
    if (sortedValues.isEmpty()) return 0;
    int index = (int) Math.ceil(percentile / 100.0 * sortedValues.size()) - 1;
    return sortedValues.get(Math.max(0, Math.min(index, sortedValues.size() - 1)));
}
```

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/ScoringService.java
git commit -m "feat: integrate trend analysis, risk assessment, and action labels into scoring"
```

---

### Task 6: ProductService 修复 N+1 查询 + 解析 scoreDetail

**Files:**
- Modify: `backend/src/main/java/com/douyin/assistant/module/product/service/ProductService.java`

- [ ] **Step 1: Replace listByType method**

Replace the `listByType` method (lines 24-46) with a batch-query version:

```java
@Cacheable(value = "dpa", key = "'products:' + #type + ':' + #page + ':' + #size + ':' + #categoryId")
public Page<Map<String, Object>> listByType(String type, int page, int size, Long categoryId) {
    LambdaQueryWrapper<ProductScore> qw = new LambdaQueryWrapper<ProductScore>()
            .eq(ProductScore::getProductType, type)
            .orderByDesc(ProductScore::getTotalScore);
    if (categoryId != null) {
        qw.eq(ProductScore::getCategoryId, categoryId);
    }

    Page<ProductScore> scorePage = scoreMapper.selectPage(new Page<>(page, size), qw);
    Page<Map<String, Object>> result = new Page<>(scorePage.getCurrent(), scorePage.getSize(), scorePage.getTotal());

    if (scorePage.getRecords().isEmpty()) {
        result.setRecords(List.of());
        return result;
    }

    // Batch fetch products instead of N+1
    List<Long> productIds = scorePage.getRecords().stream()
            .map(ProductScore::getProductId).toList();
    Map<Long, Product> productMap = productMapper.selectBatchIds(productIds).stream()
            .collect(java.util.stream.Collectors.toMap(Product::getId, p -> p));

    List<Map<String, Object>> records = scorePage.getRecords().stream().map(score -> {
        Map<String, Object> map = new HashMap<>();
        map.put("score", score);
        map.put("product", productMap.get(score.getProductId()));
        return map;
    }).toList();

    result.setRecords(records);
    return result;
}
```

Also add the `Collectors` import if not present:
```java
import java.util.stream.Collectors;
```

And `List` import:
```java
import java.util.List;
```

- [ ] **Step 2: Replace getDetail to parse scoreDetail JSON**

Replace the `getDetail` method (lines 48-66) with:

```java
@Cacheable(value = "dpa", key = "'product:' + #id")
public Map<String, Object> getDetail(Long id) {
    Map<String, Object> detail = new HashMap<>();
    detail.put("product", productMapper.selectById(id));

    List<ProductScore> scores = scoreMapper.selectList(
            new LambdaQueryWrapper<ProductScore>()
                    .eq(ProductScore::getProductId, id)
                    .orderByDesc(ProductScore::getCalculatedAt).last("LIMIT 1"));
    ProductScore latestScore = scores.isEmpty() ? null : scores.get(0);
    detail.put("score", latestScore);

    // Parse scoreDetail JSON string into map for frontend
    if (latestScore != null && latestScore.getScoreDetail() != null) {
        try {
            com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
            detail.put("scoreDetail", om.readValue(latestScore.getScoreDetail(), java.util.Map.class));
        } catch (Exception e) {
            detail.put("scoreDetail", latestScore.getScoreDetail());
        }
    }

    List<ProductMetric> metrics = metricMapper.selectList(
            new LambdaQueryWrapper<ProductMetric>()
                    .eq(ProductMetric::getProductId, id)
                    .orderByDesc(ProductMetric::getSnapshotTime).last("LIMIT 1"));
    detail.put("latestMetric", metrics.isEmpty() ? null : metrics.get(0));

    return detail;
}
```

- [ ] **Step 3: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/ProductService.java
git commit -m "fix: N+1 query in listByType, parse scoreDetail JSON in getDetail"
```

---

### Task 7: DashboardController 新增 watch/avoid/action 统计

**Files:**
- Modify: `backend/src/main/java/com/douyin/assistant/module/product/controller/DashboardController.java`

- [ ] **Step 1: Add watch, avoid, and action label counts to summary**

Replace the `summary` method (lines 27-45) with:

```java
@GetMapping("/summary")
@Cacheable(value = "dpa", key = "'dashboard:summary'")
public ApiResponse<Map<String, Object>> summary() {
    Map<String, Object> data = new HashMap<>();
    data.put("hotCount", scoreMapper.selectCount(
            new LambdaQueryWrapper<ProductScore>().eq(ProductScore::getProductType, "hot")));
    data.put("risingCount", scoreMapper.selectCount(
            new LambdaQueryWrapper<ProductScore>().eq(ProductScore::getProductType, "rising")));
    data.put("blueoceanCount", scoreMapper.selectCount(
            new LambdaQueryWrapper<ProductScore>().eq(ProductScore::getProductType, "blueocean")));
    data.put("watchCount", scoreMapper.selectCount(
            new LambdaQueryWrapper<ProductScore>().eq(ProductScore::getProductType, "watch")));
    data.put("avoidCount", scoreMapper.selectCount(
            new LambdaQueryWrapper<ProductScore>().eq(ProductScore::getProductType, "avoid")));
    data.put("followNowCount", scoreMapper.selectCount(
            new LambdaQueryWrapper<ProductScore>().eq(ProductScore::getActionLabel, "立即跟进")));

    List<CollectTask> recentTasks = taskMapper.selectList(
            new LambdaQueryWrapper<CollectTask>().orderByDesc(CollectTask::getStartedAt).last("LIMIT 1"));
    if (!recentTasks.isEmpty()) {
        CollectTask last = recentTasks.get(0);
        data.put("lastCollectTime", last.getFinishedAt());
        data.put("lastCollectStatus", last.getStatus());
    }
    return ApiResponse.ok(data);
}
```

- [ ] **Step 2: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/controller/DashboardController.java
git commit -m "feat: add watch/avoid/follow counts to dashboard summary"
```

---

### Task 8: 前端 API + Store + Router

**Files:**
- Modify: `frontend/src/api/index.js`
- Modify: `frontend/src/stores/index.js`
- Modify: `frontend/src/router/index.js`
- Modify: `frontend/src/App.vue`

- [ ] **Step 1: Add watch/avoid API functions**

In `frontend/src/api/index.js`, add after line 13 (after `getBlueoceanProducts`):

```javascript
export const getWatchProducts = (params) => http.get('/products/watch', { params })
export const getAvoidProducts = (params) => http.get('/products/avoid', { params })
```

- [ ] **Step 2: Update product store to support watch/avoid**

In `frontend/src/stores/index.js`, replace the `fetchProducts` function (lines 42-51) with:

```javascript
async function fetchProducts(type, params = {}) {
    const fetcher = {
      hot: api.getHotProducts,
      rising: api.getRisingProducts,
      blueocean: api.getBlueoceanProducts,
      watch: api.getWatchProducts,
      avoid: api.getAvoidProducts,
    }[type]
    const res = await fetcher(params)
    products.value = res.data.records
    total.value = res.data.total
}
```

- [ ] **Step 3: Add watch/avoid routes**

In `frontend/src/router/index.js`, add after the blueocean route (after line 7):

```javascript
{ path: '/watch', name: 'watch', component: () => import('../views/product/WatchList.vue') },
{ path: '/avoid', name: 'avoid', component: () => import('../views/product/AvoidList.vue') },
```

- [ ] **Step 4: Add nav items in App.vue**

In `frontend/src/App.vue`, add after the blueocean menu item (after line 23) and before the settings item:

```html
<el-menu-item index="/watch">
  <el-icon><View /></el-icon>
  <span>观望池</span>
</el-menu-item>
<el-menu-item index="/avoid">
  <el-icon><WarningFilled /></el-icon>
  <span>避坑清单</span>
</el-menu-item>
```

Update the icons import (line 41) to include the new icons:

```javascript
import { DataAnalysis, TrendCharts, TopRight, Compass, Setting, List, View, WarningFilled } from '@element-plus/icons-vue'
```

- [ ] **Step 5: Create WatchList.vue**

Create `frontend/src/views/product/WatchList.vue`:

```vue
<template>
  <div>
    <el-select v-model="categoryId" clearable placeholder="品类筛选" style="margin-bottom: 16px" @change="loadData">
      <el-option v-for="c in categoryStore.categories" :key="c.id" :label="c.name" :value="c.id" />
    </el-select>
    <el-table :data="productStore.products" stripe>
      <el-table-column prop="product.title" label="商品名称" />
      <el-table-column prop="product.price" label="价格" width="100" />
      <el-table-column prop="product.commissionRate" label="佣金%" width="80" />
      <el-table-column prop="score.totalScore" label="综合评分" width="100" sortable />
      <el-table-column label="趋势" width="90" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.trendSignal === 'accelerating'" type="danger" size="small">↑↑ 起量</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'sustained'" type="success" size="small">↑ 持续</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'peaking'" type="warning" size="small">→ 见顶</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'declining'" type="info" size="small">↓ 衰退</el-tag>
          <el-tag v-else type="info" size="small">-</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100">
        <template #default="{ row }">
          <router-link :to="`/product/${row.product.id}`">查看详情</router-link>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination style="margin-top: 16px" :current-page="page" :page-size="20" :total="productStore.total"
      layout="prev, pager, next" @current-change="(p) => { page = p; loadData() }" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useProductStore, useCategoryStore } from '../../stores'

const productStore = useProductStore()
const categoryStore = useCategoryStore()
const page = ref(1)
const categoryId = ref(null)

async function loadData() {
  await productStore.fetchProducts('watch', { page: page.value, size: 20, categoryId: categoryId.value })
}

onMounted(() => {
  categoryStore.fetchCategories()
  loadData()
})
</script>
```

- [ ] **Step 6: Create AvoidList.vue**

Create `frontend/src/views/product/AvoidList.vue`:

```vue
<template>
  <div>
    <el-alert title="以下商品存在品质或竞争风险，建议谨慎对待" type="warning" :closable="false" style="margin-bottom: 16px" />
    <el-table :data="productStore.products" stripe>
      <el-table-column prop="product.title" label="商品名称" />
      <el-table-column prop="product.price" label="价格" width="100" />
      <el-table-column prop="score.totalScore" label="综合评分" width="100" sortable />
      <el-table-column label="风险" width="100" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.riskLevel === 'red'" type="danger" size="small">高风险</el-tag>
          <el-tag v-else-if="row.score?.riskLevel === 'yellow'" type="warning" size="small">注意</el-tag>
          <el-tag v-else type="success" size="small">安全</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="风险详情" width="200">
        <template #default="{ row }">
          <span v-if="parseRiskDetail(row.score?.riskDetail)?.quality === 'red'" style="color: #F56C6C">品质差 </span>
          <span v-if="parseRiskDetail(row.score?.riskDetail)?.quality === 'yellow'" style="color: #E6A23C">品质一般 </span>
          <span v-if="parseRiskDetail(row.score?.riskDetail)?.competition === 'yellow'" style="color: #E6A23C">竞争激烈</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100">
        <template #default="{ row }">
          <router-link :to="`/product/${row.product.id}`">查看详情</router-link>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination style="margin-top: 16px" :current-page="page" :page-size="20" :total="productStore.total"
      layout="prev, pager, next" @current-change="(p) => { page = p; loadData() }" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useProductStore } from '../../stores'

const productStore = useProductStore()
const page = ref(1)

function parseRiskDetail(detail) {
  if (!detail || typeof detail === 'string') {
    try { return JSON.parse(detail) } catch { return null }
  }
  return detail
}

async function loadData() {
  await productStore.fetchProducts('avoid', { page: page.value, size: 20 })
}

onMounted(() => loadData())
</script>
```

- [ ] **Step 7: Commit**

```bash
git add frontend/src/api/index.js frontend/src/stores/index.js frontend/src/router/index.js frontend/src/App.vue frontend/src/views/product/WatchList.vue frontend/src/views/product/AvoidList.vue
git commit -m "feat: add watch/avoid views, routes, nav items, and API functions"
```

---

### Task 9: 前端商品列表升级 — HotRank + RisingList + BlueOcean

**Files:**
- Modify: `frontend/src/views/product/HotRank.vue`
- Modify: `frontend/src/views/product/RisingList.vue`
- Modify: `frontend/src/views/product/BlueOcean.vue`

- [ ] **Step 1: Upgrade HotRank.vue**

Replace the full content of `frontend/src/views/product/HotRank.vue` with:

```vue
<template>
  <div>
    <el-select v-model="categoryId" clearable placeholder="品类筛选" style="margin-bottom: 16px" @change="loadData">
      <el-option v-for="c in categoryStore.categories" :key="c.id" :label="c.name" :value="c.id" />
    </el-select>
    <el-table :data="productStore.products" stripe @expand-change="onExpand">
      <el-table-column type="expand">
        <template #default="{ row }">
          <div v-if="row._videos" style="padding: 10px 50px">
            <p v-for="v in row._videos" :key="v.id">
              <a :href="v.videoUrl" target="_blank">{{ v.authorName }} - {{ v.videoId }}</a>
              (点赞 {{ v.likes }} / 评论 {{ v.comments }})
            </p>
          </div>
        </template>
      </el-table-column>
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="product.title" label="商品名称" min-width="200" show-overflow-tooltip />
      <el-table-column prop="product.price" label="价格" width="90" />
      <el-table-column prop="product.commissionRate" label="佣金%" width="80" />
      <el-table-column prop="score.totalScore" label="综合分" width="90" sortable />
      <el-table-column label="趋势" width="90" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.trendSignal === 'accelerating'" type="danger" size="small">↑↑ 起量</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'sustained'" type="success" size="small">↑ 持续</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'peaking'" type="warning" size="small">→ 见顶</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'declining'" type="info" size="small">↓ 衰退</el-tag>
          <el-tag v-else type="info" size="small">-</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="行动建议" width="110" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.actionLabel === '立即跟进'" type="danger" effect="dark" size="small">立即跟进</el-tag>
          <el-tag v-else-if="row.score?.actionLabel === '提前布局'" type="warning" size="small">提前布局</el-tag>
          <el-tag v-else-if="row.score?.actionLabel === '可以测试'" size="small">可以测试</el-tag>
          <el-tag v-else-if="row.score?.actionLabel === '别碰'" effect="dark" size="small" style="background: #303133; color: white; border-color: #303133">别碰</el-tag>
          <el-tag v-else type="info" size="small">{{ row.score?.actionLabel || '观望' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="风险" width="80" align="center">
        <template #default="{ row }">
          <span v-if="row.score?.riskLevel === 'red'" style="color: #F56C6C; font-weight: bold">● 高</span>
          <span v-else-if="row.score?.riskLevel === 'yellow'" style="color: #E6A23C">● 中</span>
          <span v-else style="color: #67C23A">● 低</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100">
        <template #default="{ row }">
          <router-link :to="`/product/${row.product.id}`">查看详情</router-link>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination style="margin-top: 16px" :current-page="page" :page-size="20" :total="productStore.total"
      layout="prev, pager, next" @current-change="(p) => { page = p; loadData() }" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useProductStore, useCategoryStore } from '../../stores'
import { getProductVideos } from '../../api'

const productStore = useProductStore()
const categoryStore = useCategoryStore()
const page = ref(1)
const categoryId = ref(null)

async function loadData() {
  await productStore.fetchProducts('hot', { page: page.value, size: 20, categoryId: categoryId.value })
}

async function onExpand(row, expandedRows) {
  if (row._videos || !expandedRows.length) return
  const res = await getProductVideos(row.product.id)
  row._videos = res.data
}

onMounted(() => {
  categoryStore.fetchCategories()
  loadData()
})
</script>
```

- [ ] **Step 2: Upgrade RisingList.vue**

Replace the full content of `frontend/src/views/product/RisingList.vue` with:

```vue
<template>
  <div>
    <el-select v-model="categoryId" clearable placeholder="品类筛选" style="margin-bottom: 16px" @change="loadData">
      <el-option v-for="c in categoryStore.categories" :key="c.id" :label="c.name" :value="c.id" />
    </el-select>
    <el-table :data="productStore.products" stripe>
      <el-table-column type="index" label="#" width="50" />
      <el-table-column prop="product.title" label="商品名称" min-width="200" show-overflow-tooltip />
      <el-table-column prop="product.price" label="价格" width="90" />
      <el-table-column prop="product.commissionRate" label="佣金%" width="80" />
      <el-table-column prop="score.totalScore" label="综合分" width="90" sortable />
      <el-table-column label="趋势" width="90" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.trendSignal === 'accelerating'" type="danger" size="small">↑↑ 起量</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'sustained'" type="success" size="small">↑ 持续</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'peaking'" type="warning" size="small">→ 见顶</el-tag>
          <el-tag v-else-if="row.score?.trendSignal === 'declining'" type="info" size="small">↓ 衰退</el-tag>
          <el-tag v-else type="info" size="small">-</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="行动建议" width="110" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.score?.actionLabel === '立即跟进'" type="danger" effect="dark" size="small">立即跟进</el-tag>
          <el-tag v-else-if="row.score?.actionLabel === '提前布局'" type="warning" size="small">提前布局</el-tag>
          <el-tag v-else-if="row.score?.actionLabel === '可以测试'" size="small">可以测试</el-tag>
          <el-tag v-else-if="row.score?.actionLabel === '别碰'" effect="dark" size="small" style="background: #303133; color: white; border-color: #303133">别碰</el-tag>
          <el-tag v-else type="info" size="small">{{ row.score?.actionLabel || '观望' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="风险" width="80" align="center">
        <template #default="{ row }">
          <span v-if="row.score?.riskLevel === 'red'" style="color: #F56C6C; font-weight: bold">● 高</span>
          <span v-else-if="row.score?.riskLevel === 'yellow'" style="color: #E6A23C">● 中</span>
          <span v-else style="color: #67C23A">● 低</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100">
        <template #default="{ row }">
          <router-link :to="`/product/${row.product.id}`">查看详情</router-link>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination style="margin-top: 16px" :current-page="page" :page-size="20" :total="productStore.total"
      layout="prev, pager, next" @current-change="(p) => { page = p; loadData() }" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useProductStore, useCategoryStore } from '../../stores'

const productStore = useProductStore()
const categoryStore = useCategoryStore()
const page = ref(1)
const categoryId = ref(null)

async function loadData() {
  await productStore.fetchProducts('rising', { page: page.value, size: 20, categoryId: categoryId.value })
}

onMounted(() => {
  categoryStore.fetchCategories()
  loadData()
})
</script>
```

- [ ] **Step 3: Upgrade BlueOcean.vue**

Replace the full content of `frontend/src/views/product/BlueOcean.vue` with:

```vue
<template>
  <div>
    <el-select v-model="categoryId" clearable placeholder="品类筛选" style="margin-bottom: 16px" @change="loadData">
      <el-option v-for="c in categoryStore.categories" :key="c.id" :label="c.name" :value="c.id" />
    </el-select>

    <div v-for="cat in groupedByCategory" :key="cat.name" style="margin-bottom: 24px">
      <h3>{{ cat.name }}</h3>
      <el-table :data="cat.items" stripe>
        <el-table-column prop="product.title" label="商品名称" min-width="200" show-overflow-tooltip />
        <el-table-column prop="product.price" label="价格" width="90" />
        <el-table-column prop="score.totalScore" label="综合分" width="90" sortable />
        <el-table-column label="行动建议" width="110" align="center">
          <template #default="{ row }">
            <el-tag size="small">可以测试</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="风险" width="80" align="center">
          <template #default="{ row }">
            <span v-if="row.score?.riskLevel === 'red'" style="color: #F56C6C; font-weight: bold">● 高</span>
            <span v-else-if="row.score?.riskLevel === 'yellow'" style="color: #E6A23C">● 中</span>
            <span v-else style="color: #67C23A">● 低</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <router-link :to="`/product/${row.product.id}`">查看详情</router-link>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-pagination style="margin-top: 16px" :current-page="page" :page-size="20" :total="productStore.total"
      layout="prev, pager, next" @current-change="(p) => { page = p; loadData() }" />
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useProductStore, useCategoryStore } from '../../stores'

const productStore = useProductStore()
const categoryStore = useCategoryStore()
const page = ref(1)
const categoryId = ref(null)

async function loadData() {
  await productStore.fetchProducts('blueocean', { page: page.value, size: 20, categoryId: categoryId.value })
}

const groupedByCategory = computed(() => {
  const map = {}
  productStore.products.forEach(item => {
    const catId = item.product?.categoryId
    const cat = categoryStore.categories.find(c => c.id === catId)
    const name = cat?.name || '其他'
    if (!map[name]) map[name] = { name, items: [] }
    map[name].items.push(item)
  })
  return Object.values(map)
})

onMounted(() => {
  categoryStore.fetchCategories()
  loadData()
})
</script>
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/views/product/HotRank.vue frontend/src/views/product/RisingList.vue frontend/src/views/product/BlueOcean.vue
git commit -m "feat: add trend signal, action label, and risk tag to product list views"
```

---

### Task 10: 前端商品详情升级 — ProductDetail

**Files:**
- Modify: `frontend/src/views/product/ProductDetail.vue`

- [ ] **Step 1: Rewrite ProductDetail.vue with trend/risk/action display**

Replace the full content of `frontend/src/views/product/ProductDetail.vue` with:

```vue
<template>
  <div v-loading="loading">
    <el-page-header @back="$router.back()" style="margin-bottom: 20px">
      <template #content>商品详情</template>
    </el-page-header>

    <template v-if="detail">
      <!-- Action label banner -->
      <el-alert v-if="detail.score?.actionLabel"
        :title="actionBannerTitle"
        :type="actionBannerType"
        :description="actionBannerDesc"
        show-icon
        :closable="false"
        style="margin-bottom: 20px" />

      <!-- 基本信息 + 评分 -->
      <el-row :gutter="20" style="margin-bottom: 20px">
        <el-col :span="16">
          <el-card>
            <template #header>基本信息</template>
            <el-descriptions :column="2" border>
              <el-descriptions-item label="商品名称">{{ detail.product.title }}</el-descriptions-item>
              <el-descriptions-item label="价格">¥{{ detail.product.price }}</el-descriptions-item>
              <el-descriptions-item label="佣金比例">{{ detail.product.commissionRate }}%</el-descriptions-item>
              <el-descriptions-item label="商家评分">{{ detail.product.shopScore ?? '-' }}</el-descriptions-item>
              <el-descriptions-item label="商品评分">{{ detail.product.productRating ?? '-' }}</el-descriptions-item>
              <el-descriptions-item label="退货率">{{ detail.product.returnRate != null ? detail.product.returnRate + '%' : '-' }}</el-descriptions-item>
              <el-descriptions-item label="来源">{{ detail.product.source }}</el-descriptions-item>
              <el-descriptions-item label="来源ID">{{ detail.product.sourceId }}</el-descriptions-item>
            </el-descriptions>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card>
            <template #header>评分信息</template>
            <div v-if="detail.score" style="text-align: center">
              <el-progress type="dashboard" :percentage="Number(detail.score.totalScore)" :width="120"
                :color="scoreColor">
                <template #default="{ percentage }">
                  <span style="font-size: 24px; font-weight: bold">{{ percentage }}</span>
                </template>
              </el-progress>
              <div style="margin-top: 12px">
                <el-tag :type="typeTagMap[detail.score.productType] || 'info'" size="large">
                  {{ typeLabelMap[detail.score.productType] || detail.score.productType }}
                </el-tag>
              </div>
              <el-descriptions :column="1" style="margin-top: 12px" size="small" border>
                <el-descriptions-item label="销量分">{{ parsedDetail.sales ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="佣金分">{{ parsedDetail.commission ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="竞争分">{{ parsedDetail.competition ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="质量分">{{ parsedDetail.quality ?? '-' }}</el-descriptions-item>
              </el-descriptions>
            </div>
            <el-empty v-else description="暂无评分数据" />
          </el-card>
        </el-col>
      </el-row>

      <!-- Trend + Risk section -->
      <el-row :gutter="20" style="margin-bottom: 20px" v-if="detail.score">
        <el-col :span="12">
          <el-card>
            <template #header>趋势信号</template>
            <div style="text-align: center; padding: 10px 0">
              <el-tag :type="trendTagType" size="large" effect="dark">{{ trendLabel }}</el-tag>
              <p style="margin-top: 10px; color: #909399; font-size: 13px">{{ trendDesc }}</p>
            </div>
          </el-card>
        </el-col>
        <el-col :span="12">
          <el-card>
            <template #header>风险评估</template>
            <div style="padding: 10px 0">
              <el-descriptions :column="2" border size="small">
                <el-descriptions-item label="品质风险">
                  <el-tag :type="riskTagType(parsedRiskDetail.quality)" size="small">{{ riskLabel(parsedRiskDetail.quality) }}</el-tag>
                </el-descriptions-item>
                <el-descriptions-item label="竞争风险">
                  <el-tag :type="riskTagType(parsedRiskDetail.competition)" size="small">{{ riskLabel(parsedRiskDetail.competition) }}</el-tag>
                </el-descriptions-item>
                <el-descriptions-item label="综合风险" :span="2">
                  <el-tag :type="riskTagType(detail.score.riskLevel)" size="small" effect="dark">{{ riskLabel(detail.score.riskLevel) }}</el-tag>
                </el-descriptions-item>
              </el-descriptions>
            </div>
          </el-card>
        </el-col>
      </el-row>

      <!-- 指标趋势图 -->
      <el-card style="margin-bottom: 20px">
        <template #header>指标趋势</template>
        <div v-if="metrics.length" ref="chartRef" style="height: 350px"></div>
        <el-empty v-else description="暂无指标数据" />
      </el-card>

      <!-- 关联视频 -->
      <el-card>
        <template #header>关联视频</template>
        <el-table v-if="videos.length" :data="videos" stripe>
          <el-table-column prop="authorName" label="作者" width="120" />
          <el-table-column prop="videoId" label="视频ID" width="200" />
          <el-table-column label="链接">
            <template #default="{ row }">
              <a :href="row.videoUrl" target="_blank">{{ row.videoUrl }}</a>
            </template>
          </el-table-column>
          <el-table-column prop="likes" label="点赞" width="80" />
          <el-table-column prop="comments" label="评论" width="80" />
          <el-table-column prop="shares" label="分享" width="80" />
          <el-table-column prop="publishedAt" label="发布时间" width="170" />
        </el-table>
        <el-empty v-else description="暂无关联视频" />
      </el-card>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, watch, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { getProductDetail, getProductVideos, getProductMetrics } from '../../api'
import * as echarts from 'echarts'

const route = useRoute()
const loading = ref(false)
const detail = ref(null)
const metrics = ref([])
const videos = ref([])
const chartRef = ref(null)
let chart = null

const typeLabelMap = { hot: '爆品', rising: '预爆品', blueocean: '蓝海', watch: '观望', avoid: '避坑', low: '低分' }
const typeTagMap = { hot: 'danger', rising: 'warning', blueocean: '', watch: 'info', avoid: 'danger', low: 'info' }

const scoreColor = computed(() => {
  const s = detail.value?.score?.totalScore ?? 0
  if (s >= 80) return '#f56c6c'
  if (s >= 60) return '#e6a23c'
  return '#409eff'
})

const parsedDetail = computed(() => {
  const d = detail.value?.scoreDetail
  if (!d) return {}
  if (typeof d === 'string') {
    try { return JSON.parse(d) } catch { return {} }
  }
  return d
})

const parsedRiskDetail = computed(() => {
  const d = detail.value?.score?.riskDetail
  if (!d) return {}
  if (typeof d === 'string') {
    try { return JSON.parse(d) } catch { return {} }
  }
  return d
})

const trendLabel = computed(() => {
  const map = { accelerating: '↑↑ 起量中', sustained: '↑ 持续增长', peaking: '→ 增速见顶', declining: '↓ 衰退中', none: '- 数据不足' }
  return map[detail.value?.score?.trendSignal] || '-'
})

const trendTagType = computed(() => {
  const map = { accelerating: 'danger', sustained: 'success', peaking: 'warning', declining: 'info', none: 'info' }
  return map[detail.value?.score?.trendSignal] || 'info'
})

const trendDesc = computed(() => {
  const map = {
    accelerating: '正在起飞，是跟进窗口期',
    sustained: '稳定增长，可以跟进',
    peaking: '还在涨但放缓，窗口在关闭',
    declining: '进入衰退期，不建议跟进',
    none: '需要更多历史数据来判断趋势'
  }
  return map[detail.value?.score?.trendSignal] || ''
})

const actionBannerTitle = computed(() => detail.value?.score?.actionLabel || '')
const actionBannerType = computed(() => {
  const map = { '立即跟进': 'error', '提前布局': 'warning', '可以测试': 'success', '观望': 'info', '别碰': 'error' }
  return map[detail.value?.score?.actionLabel] || 'info'
})
const actionBannerDesc = computed(() => {
  const map = {
    '立即跟进': '趋势明确，建议尽快拍摄带货视频',
    '提前布局': '有潜力，可以提前准备素材',
    '可以测试': '低竞争机会，可以小范围测试',
    '观望': '数据一般，继续观察',
    '别碰': '存在风险，不建议跟进'
  }
  return map[detail.value?.score?.actionLabel] || ''
})

function riskTagType(level) {
  return { red: 'danger', yellow: 'warning', green: 'success' }[level] || 'info'
}

function riskLabel(level) {
  return { red: '高风险', yellow: '注意', green: '安全' }[level] || '未知'
}

async function loadData(id) {
  loading.value = true
  try {
    const [detailRes, videosRes, metricsRes] = await Promise.all([
      getProductDetail(id),
      getProductVideos(id),
      getProductMetrics(id),
    ])
    detail.value = detailRes.data
    videos.value = videosRes.data
    metrics.value = metricsRes.data
    await nextTick()
    renderChart()
  } finally {
    loading.value = false
  }
}

function renderChart() {
  if (!metrics.value.length || !chartRef.value) return
  if (!chart) {
    chart = echarts.init(chartRef.value)
  }
  const times = metrics.value.map(m => m.snapshotTime?.slice(0, 16)?.replace('T', ' '))
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['销量', '转化率(%)', '竞争分'] },
    xAxis: { type: 'category', data: times },
    yAxis: { type: 'value' },
    series: [
      { name: '销量', type: 'line', data: metrics.value.map(m => m.salesCount), smooth: true },
      { name: '转化率(%)', type: 'line', data: metrics.value.map(m => m.conversionRate), smooth: true },
      { name: '竞争分', type: 'line', data: metrics.value.map(m => m.competitionScore), smooth: true },
    ],
    grid: { left: 60, right: 30, bottom: 30, top: 40 },
  })
}

onMounted(() => loadData(route.params.id))
onUnmounted(() => chart?.dispose())

watch(() => route.params.id, (newId) => {
  if (newId) loadData(newId)
})
</script>
```

- [ ] **Step 2: Commit**

```bash
git add frontend/src/views/product/ProductDetail.vue
git commit -m "feat: upgrade ProductDetail with trend signal, risk assessment, and action banner"
```

---

### Task 11: 前端看板升级 — Dashboard

**Files:**
- Modify: `frontend/src/views/Dashboard.vue`

- [ ] **Step 1: Rewrite Dashboard.vue with action labels and more stats**

Replace the full content of `frontend/src/views/Dashboard.vue` with:

```vue
<template>
  <div>
    <!-- Row 1: Type counts -->
    <el-row :gutter="16" style="margin-bottom: 16px">
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="爆品" :value="dashboard.summary.hotCount || 0">
            <template #suffix>
              <router-link to="/hot" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="预爆品" :value="dashboard.summary.risingCount || 0">
            <template #suffix>
              <router-link to="/rising" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="蓝海" :value="dashboard.summary.blueoceanCount || 0">
            <template #suffix>
              <router-link to="/blueocean" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="观望" :value="dashboard.summary.watchCount || 0">
            <template #suffix>
              <router-link to="/watch" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="避坑" :value="dashboard.summary.avoidCount || 0">
            <template #suffix>
              <router-link to="/avoid" style="font-size: 12px">查看</router-link>
            </template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" body-style="text-align: center">
          <el-statistic title="需立即跟进" :value="dashboard.summary.followNowCount || 0">
            <template #prefix"><span style="color: #F56C6C">!</span></template>
          </el-statistic>
        </el-card>
      </el-col>
    </el-row>

    <el-card style="margin-bottom: 20px">
      <template #header>近24小时趋势</template>
      <div ref="chartRef" style="height: 350px"></div>
    </el-card>

    <el-card v-if="dashboard.summary.lastCollectStatus">
      <template #header>采集状态</template>
      <p>最近采集时间：{{ dashboard.summary.lastCollectTime }}</p>
      <el-tag :type="dashboard.summary.lastCollectStatus === 'success' ? 'success' : 'danger'">
        {{ dashboard.summary.lastCollectStatus === 'success' ? '采集成功' : '采集失败' }}
      </el-tag>
    </el-card>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import { useDashboardStore } from '../stores'
import * as echarts from 'echarts'

const dashboard = useDashboardStore()
const chartRef = ref(null)
let chart = null
let timer = null

async function refresh() {
  await dashboard.fetchSummary()
  await dashboard.fetchTrend()
  renderChart()
}

function renderChart() {
  if (!chart) {
    chart = echarts.init(chartRef.value)
  }

  const typeData = {}
  dashboard.trend.forEach(s => {
    const time = s.calculatedAt?.slice(11, 16)
    if (!typeData[time]) typeData[time] = {}
    if (!typeData[time][s.productType]) typeData[time][s.productType] = []
    typeData[time][s.productType].push(s.totalScore)
  })

  const times = Object.keys(typeData).sort()
  const types = ['hot', 'rising', 'blueocean']
  const typeNames = { hot: '爆品', rising: '预爆品', blueocean: '蓝海' }
  const typeColors = { hot: '#F56C6C', rising: '#E6A23C', blueocean: '#409EFF' }

  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: Object.values(typeNames) },
    xAxis: { type: 'category', data: times },
    yAxis: { type: 'value' },
    series: types.map(t => ({
      name: typeNames[t],
      type: 'line',
      data: times.map(time => {
        const vals = typeData[time]?.[t]
        return vals ? Math.round(vals.reduce((a, b) => a + b, 0) / vals.length * 100) / 100 : null
      }),
      smooth: true,
      itemStyle: { color: typeColors[t] },
      connectNulls: true,
    }))
  })
}

onMounted(() => {
  refresh()
  timer = setInterval(refresh, 60000)
})

onUnmounted(() => {
  clearInterval(timer)
  chart?.dispose()
})
</script>
```

- [ ] **Step 2: Commit**

```bash
git add frontend/src/views/Dashboard.vue
git commit -m "feat: upgrade dashboard with action labels, watch/avoid counts, and improved trend chart"
```

---

## Self-Review

**1. Spec coverage:**
- Spec 2.2 (趋势加速度检测): Task 3 (TrendAnalyzer) + Task 5 (integration) ✓
- Spec 2.3 (风险评估): Task 4 (RiskEvaluator) + Task 5 (integration) ✓
- Spec 2.4 (分类规则): Task 5 (classify with risk) ✓
- Spec P1 item 7 (行动建议标签): Task 5 (computeActionLabel) ✓
- Spec P1 item 8 (看板展示升级): Tasks 8-11 (frontend views) ✓

**2. Placeholder scan:** No TBD, TODO, or placeholder patterns found. All steps have complete code.

**3. Type consistency:**
- `TrendAnalyzer.analyze()` returns String constants (ACCELERATING, etc.) — used in ScoringService and frontend consistently
- `RiskEvaluator` returns RED/YELLOW/GREEN — used in ScoringService and frontend consistently
- ProductScore fields: trendSignal, riskLevel, riskDetail, actionLabel — used consistently across model, service, and frontend
- `classify()` signature changed from (int, int, int, Product, ProductMetric) to (int, int, int, ProductMetric, String) — only called once in ScoringService, consistent
- Frontend `parsedDetail` computed property handles both string and object `scoreDetail` formats
