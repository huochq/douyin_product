package com.douyin.assistant.module.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.douyin.assistant.module.product.mapper.ProductMapper;
import com.douyin.assistant.module.product.mapper.ProductMetricMapper;
import com.douyin.assistant.module.product.mapper.ProductScoreMapper;
import com.douyin.assistant.module.product.model.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScoringService {

    private final ProductMapper productMapper;
    private final ProductMetricMapper metricMapper;
    private final ProductScoreMapper scoreMapper;
    private final CategoryService categoryService;
    private final MatchingService matchingService;
    private final StringRedisTemplate redisTemplate;

    public void calculateAll() {
        cleanOldScores();

        List<Category> categories = categoryService.listActive();
        for (Category cat : categories) {
            try {
                calculateForCategory(cat);
            } catch (Exception e) {
                log.error("Scoring failed for category {}: {}", cat.getName(), e.getMessage(), e);
            }
        }
        clearCache();
        log.info("Scoring calculation completed for {} categories", categories.size());
    }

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

            // P2: Matching recommendation
            MatchingService.MatchResult match = matchingService.calculate(p, score);
            score.setRecommendIndex(match.getRecommendIndex());
            score.setMatchLabel(match.getMatchLabel());

            scoreMapper.insert(score);
        }
    }

    private double calcSalesRaw(ProductMetric m) {
        if (m == null || m.getSalesCount() == null) return 0;
        return m.getSalesCount().doubleValue();
    }

    private double calcCommissionRaw(Product p) {
        BigDecimal price = p.getPrice();
        BigDecimal rate = p.getCommissionRate();
        if (price == null || rate == null) return 0;
        return price.multiply(rate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP).doubleValue();
    }

    private double calcCompetitionRaw(ProductMetric m) {
        if (m == null || m.getPromoterCount() == null) return 0;
        return m.getPromoterCount().doubleValue();
    }

    private double calcQualityRaw(Product p) {
        double score = 50.0;
        if (p.getShopScore() != null) score += (p.getShopScore().doubleValue() / 5.0) * 20;
        if (p.getProductRating() != null) score += (p.getProductRating().doubleValue() / 5.0) * 20;
        if (p.getReturnRate() != null) score -= p.getReturnRate().doubleValue();
        return Math.max(0, score);
    }

    private int percentileRank(List<Double> values, double target) {
        if (values.isEmpty()) return 0;
        long below = values.stream().filter(v -> v < target).count();
        return (int) ((below * 100.0) / values.size());
    }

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

    private void cleanOldScores() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(7);
        scoreMapper.delete(new LambdaQueryWrapper<ProductScore>()
                .lt(ProductScore::getCalculatedAt, cutoff));
    }

    private void clearCache() {
        String[] prefixes = {"dpa:products:", "dpa:product:", "dpa:videos:", "dpa:metrics:",
                "dpa:dashboard:summary", "dpa:dashboard:trend"};
        for (String prefix : prefixes) {
            var keys = redisTemplate.keys(prefix + "*");
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        }
    }
}
