package com.douyin.assistant.module.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.douyin.assistant.module.product.mapper.*;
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
    private final ProductShopMetricMapper shopMetricMapper;
    private final CreatorProfileMapper creatorProfileMapper;
    private final ContentStrategyRuleMapper strategyRuleMapper;
    private final CategoryService categoryService;
    private final StringRedisTemplate redisTemplate;

    public void calculateAll() {
        cleanOldScores();

        CreatorProfile profile = creatorProfileMapper.selectActive();
        List<ContentStrategyRule> strategies = strategyRuleMapper.selectList(
                new LambdaQueryWrapper<ContentStrategyRule>()
                        .eq(ContentStrategyRule::getActive, 1)
                        .orderByDesc(ContentStrategyRule::getPriority));

        List<Category> categories = categoryService.listActive();
        for (Category cat : categories) {
            try {
                calculateForCategory(cat, profile, strategies);
            } catch (Exception e) {
                log.error("Scoring failed for category {}: {}", cat.getName(), e.getMessage(), e);
            }
        }
        clearCache();
        log.info("Scoring calculation completed for {} categories", categories.size());
    }

    @Transactional
    protected void calculateForCategory(Category cat, CreatorProfile profile,
                                         List<ContentStrategyRule> strategies) {
        List<Product> products = productMapper.selectByCategoryId(cat.getId());
        if (products.isEmpty()) return;

        List<ProductMetric> latestMetrics = metricMapper.selectLatestByCategoryId(cat.getId());
        Map<Long, ProductMetric> metricMap = latestMetrics.stream()
                .collect(Collectors.toMap(ProductMetric::getProductId, m -> m, (a, b) -> a));

        LocalDateTime since = LocalDateTime.now().minusDays(14);
        List<ProductMetric> historicalMetrics = metricMapper.selectMetricsByCategoryIdSince(cat.getId(), since);
        Map<Long, List<ProductMetric>> metricsByProduct = historicalMetrics.stream()
                .collect(Collectors.groupingBy(ProductMetric::getProductId));

        Map<Long, ProductShopMetric> shopMetricMap = new HashMap<>();
        try {
            List<ProductShopMetric> shopMetrics = shopMetricMapper.selectLatestByCategoryId(cat.getId());
            if (shopMetrics != null) {
                shopMetricMap = shopMetrics.stream()
                        .collect(Collectors.toMap(ProductShopMetric::getProductId, s -> s, (a, b) -> a));
            }
        } catch (Exception e) {
            log.debug("P3 shop metrics not available for category {}", cat.getName());
        }

        CategoryStats stats = calcCategoryStats(products, metricMap, shopMetricMap);

        BigDecimal w1 = BigDecimal.valueOf(cat.getWeightSales());
        BigDecimal w2 = BigDecimal.valueOf(cat.getWeightConversion());
        BigDecimal w3 = BigDecimal.valueOf(cat.getWeightCommission());
        BigDecimal w4 = BigDecimal.valueOf(cat.getWeightCompetition());
        BigDecimal w5 = BigDecimal.valueOf(cat.getWeightQuality() != null ? cat.getWeightQuality() : 15);
        BigDecimal total = w1.add(w2).add(w3).add(w4).add(w5);
        if (total.compareTo(BigDecimal.ZERO) == 0) return;

        BigDecimal nw1 = w1.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw2 = w2.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw3 = w3.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw4 = w4.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw5 = w5.divide(total, 4, RoundingMode.HALF_UP);

        for (Product p : products) {
            ProductMetric m = metricMap.get(p.getId());
            List<ProductMetric> history = metricsByProduct.getOrDefault(p.getId(), Collections.emptyList());
            ProductShopMetric sm = shopMetricMap.get(p.getId());

            // 1. Market Heat
            String trendSignal = TrendAnalyzer.analyze(history);
            int salesTrendScore = MarketHeatCalculator.trendToScore(trendSignal);
            int salesP = percentileRankWithFallback(stats.salesValues, calcSalesRaw(m), "sales");
            Integer searchHeat = sm != null ? sm.getSearchPopularityIndex() : null;
            Integer catTrendScore = sm != null ? parseCatTrendScore(sm.getCategoryTrendDirection()) : null;
            int marketHeat = MarketHeatCalculator.calc(salesTrendScore, salesP, searchHeat, catTrendScore);

            // 2. Profit Potential
            int commissionAmountP = percentileRankWithFallback(stats.commissionAmountValues, calcCommissionAmountRaw(p), "commission");
            int commissionRateP = percentileRankWithFallback(stats.commissionRateValues, calcCommissionRateRaw(p), "rate");
            Integer conversionRateP = m != null && m.getConversionRate() != null
                    ? percentileRankWithFallback(stats.conversionValues, m.getConversionRate().doubleValue(), "conversion") : null;
            Double returnRate = p.getReturnRate() != null ? p.getReturnRate().doubleValue() : null;
            int profitPotential = ProfitCalculator.calc(commissionAmountP, commissionRateP, conversionRateP, returnRate);

            // 3. Competitive Position
            int promoterP = percentileRankWithFallback(stats.promoterValues, calcPromoterRaw(m), "promoter");
            String compTrend = analyzeCompetitionTrend(history);
            int compTrendScore = CompetitionAnalyzer.competitionTrendScore(compTrend);
            int diffSpace = CompetitionAnalyzer.diffSpaceScore(promoterP);
            int priceP = percentileRankWithFallback(stats.priceValues, p.getPrice() != null ? p.getPrice().doubleValue() : 0, "price");
            int priceAdvantage = CompetitionAnalyzer.priceAdvantageScore(priceP);
            int competitivePosition = CompetitionAnalyzer.calc(promoterP, compTrendScore, diffSpace, priceAdvantage);

            // 4. Content Fit
            String text = combineText(p);
            ContentStrategyMatcher.Result contentResult = ContentStrategyMatcher.calc(text, strategies);
            int contentFit = contentResult.getScore();

            // 5. Audience Match
            int audienceMatch = profile != null ? AudienceMatcher.calc(p, profile) : 50;

            // Weighted total
            BigDecimal composite = BigDecimal.valueOf(marketHeat).multiply(nw1)
                    .add(BigDecimal.valueOf(profitPotential).multiply(nw2))
                    .add(BigDecimal.valueOf(competitivePosition).multiply(nw3))
                    .add(BigDecimal.valueOf(contentFit).multiply(nw4))
                    .add(BigDecimal.valueOf(audienceMatch).multiply(nw5));
            int totalScore = composite.setScale(0, RoundingMode.HALF_UP).intValue();

            // Risk
            double categoryPromoterP80 = stats.promoterP80;
            String qualityRisk = RiskEvaluator.evaluateQuality(p);
            String competitionRisk = RiskEvaluator.evaluateCompetition(m, categoryPromoterP80);
            String riskLevel = RiskEvaluator.combineRisk(qualityRisk, competitionRisk);
            String riskDetail = RiskEvaluator.buildRiskDetail(qualityRisk, competitionRisk);

            // Decision Card
            String recommendLevel = DecisionCardBuilder.recommendLevel(totalScore, marketHeat, audienceMatch, riskLevel);
            String portfolioRole = DecisionCardBuilder.portfolioRole(
                    commissionAmountP,
                    conversionRateP != null ? conversionRateP : 50,
                    contentFit, priceP,
                    p.getBrandName());
            String timingSignal = DecisionCardBuilder.timingSignal(trendSignal, competitivePosition);

            String timingNote = DecisionCardBuilder.buildTimingNote(trendSignal, competitivePosition);
            String riskNote = DecisionCardBuilder.buildRiskNote(riskLevel,
                    p.getShopScore() != null ? p.getShopScore().doubleValue() : null,
                    p.getReturnRate() != null ? p.getReturnRate().doubleValue() : null);
            String competitiveNote = DecisionCardBuilder.buildCompetitiveNote(promoterP);
            String testSuggestion = DecisionCardBuilder.buildTestSuggestion(recommendLevel);
            String actionBrief = DecisionCardBuilder.buildActionBrief(
                    timingNote, contentResult.getContentType(), contentResult.getContentAngle(),
                    contentResult.getTargetAudience(), competitiveNote, riskNote, testSuggestion);

            // Legacy compatibility
            String productType = classifyLegacy(totalScore, salesP, promoterP, m, riskLevel);
            String actionLabel = computeActionLabel(productType, trendSignal, riskLevel);
            int recommendIndex = calcRecommendIndex(totalScore, riskLevel);
            String matchLabel = computeMatchLabel(recommendIndex, actionLabel);

            String scoreDetail = String.format(
                    "{\"marketHeat\":%d,\"profitPotential\":%d,\"competitivePosition\":%d,\"contentFit\":%d,\"audienceMatch\":%d}",
                    marketHeat, profitPotential, competitivePosition, contentFit, audienceMatch);

            ProductScore score = new ProductScore();
            score.setProductId(p.getId());
            score.setCategoryId(cat.getId());
            score.setTotalScore(BigDecimal.valueOf(totalScore));
            score.setScoreDetail(scoreDetail);
            score.setProductType(productType);
            score.setTrendSignal(trendSignal);
            score.setRiskLevel(riskLevel);
            score.setRiskDetail(riskDetail);
            score.setActionLabel(actionLabel);
            score.setRecommendIndex(recommendIndex);
            score.setMatchLabel(matchLabel);
            score.setRecommendLevel(recommendLevel);
            score.setPortfolioRole(portfolioRole);
            score.setTimingSignal(timingSignal);
            score.setActionBrief(actionBrief);
            score.setCalculatedAt(LocalDateTime.now());

            scoreMapper.insert(score);
        }
    }

    private double calcSalesRaw(ProductMetric m) {
        if (m == null || m.getSalesCount() == null) return 0;
        return m.getSalesCount().doubleValue();
    }

    private double calcCommissionAmountRaw(Product p) {
        if (p.getPrice() == null || p.getCommissionRate() == null) return 0;
        return p.getPrice().multiply(p.getCommissionRate())
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP).doubleValue();
    }

    private double calcCommissionRateRaw(Product p) {
        if (p.getCommissionRate() == null) return 0;
        return p.getCommissionRate().doubleValue();
    }

    private double calcPromoterRaw(ProductMetric m) {
        if (m == null || m.getPromoterCount() == null) return 0;
        return m.getPromoterCount().doubleValue();
    }

    private int percentileRankWithFallback(List<Double> values, double target, String dimension) {
        if (values.size() >= 5) {
            return percentileRank(values, target);
        }
        return absoluteScore(target, dimension);
    }

    private int absoluteScore(double value, String dimension) {
        return switch (dimension) {
            case "sales" -> value <= 0 ? 0 : value < 50 ? 25 : value < 200 ? 50 : value < 1000 ? 75 : 100;
            case "commission" -> value <= 0 ? 0 : value < 5 ? 25 : value < 15 ? 50 : value < 30 ? 75 : 100;
            case "rate" -> value <= 0 ? 0 : value < 10 ? 25 : value < 20 ? 50 : value < 30 ? 75 : 100;
            case "conversion" -> value <= 0 ? 0 : value < 2 ? 25 : value < 5 ? 50 : value < 10 ? 75 : 100;
            case "promoter" -> value <= 0 ? 80 : value < 20 ? 60 : value < 50 ? 40 : value < 200 ? 20 : 10;
            case "price" -> value <= 0 ? 50 : value < 20 ? 20 : value < 50 ? 40 : value < 100 ? 60 : value < 200 ? 80 : 95;
            default -> 50;
        };
    }

    private int percentileRank(List<Double> values, double target) {
        if (values.isEmpty()) return 0;
        long below = values.stream().filter(v -> v < target).count();
        return (int) ((below * 100.0) / values.size());
    }

    private CategoryStats calcCategoryStats(List<Product> products, Map<Long, ProductMetric> metricMap,
                                             Map<Long, ProductShopMetric> shopMetricMap) {
        CategoryStats s = new CategoryStats();
        for (Product p : products) {
            ProductMetric m = metricMap.get(p.getId());
            s.salesValues.add(calcSalesRaw(m));
            s.commissionAmountValues.add(calcCommissionAmountRaw(p));
            s.commissionRateValues.add(calcCommissionRateRaw(p));
            s.conversionValues.add(m != null && m.getConversionRate() != null ? m.getConversionRate().doubleValue() : 0);
            s.promoterValues.add(calcPromoterRaw(m));
            s.priceValues.add(p.getPrice() != null ? p.getPrice().doubleValue() : 0);
        }
        Collections.sort(s.promoterValues);
        s.promoterP80 = percentileValue(s.promoterValues, 80);
        return s;
    }

    private double percentileValue(List<Double> sortedValues, int percentile) {
        if (sortedValues.isEmpty()) return 0;
        int index = (int) Math.ceil(percentile / 100.0 * sortedValues.size()) - 1;
        return sortedValues.get(Math.max(0, Math.min(index, sortedValues.size() - 1)));
    }

    private String analyzeCompetitionTrend(List<ProductMetric> history) {
        if (history == null || history.size() < 3) return "stable";
        List<ProductMetric> sorted = new ArrayList<>(history);
        sorted.sort(Comparator.comparing(ProductMetric::getSnapshotTime));

        List<Double> rates = new ArrayList<>();
        for (int i = 1; i < sorted.size(); i++) {
            double prev = sorted.get(i - 1).getPromoterCount() != null ? sorted.get(i - 1).getPromoterCount() : 0;
            double curr = sorted.get(i).getPromoterCount() != null ? sorted.get(i).getPromoterCount() : 0;
            if (prev <= 0) { rates.add(curr > 0 ? 1.0 : 0.0); continue; }
            rates.add((curr - prev) / prev);
        }
        if (rates.isEmpty()) return "stable";

        double avgRate = rates.stream().mapToDouble(d -> d).average().orElse(0);
        if (avgRate < -0.05) return "declining";
        if (avgRate < 0.05) return "stable";
        if (avgRate < 0.2) return "increasing";
        return "surging";
    }

    private String classifyLegacy(int totalScore, int salesP, int promoterP, ProductMetric m, String riskLevel) {
        if ("red".equals(riskLevel)) return "avoid";
        if (totalScore >= 80 && salesP >= 70) return "hot";
        if (totalScore >= 60 && salesP >= 50) return "rising";
        if (promoterP <= 20 && totalScore >= 50) {
            if (m != null && m.getSalesCount() != null && m.getSalesCount() > 0) return "blueocean";
        }
        if (totalScore >= 30) return "watch";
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

    private int calcRecommendIndex(int totalScore, String riskLevel) {
        double penalty = switch (riskLevel) {
            case "red" -> 0.6;
            case "yellow" -> 0.2;
            default -> 0;
        };
        return Math.max(0, (int) Math.round(totalScore * (1 - penalty)));
    }

    private String computeMatchLabel(int index, String actionLabel) {
        if ("别碰".equals(actionLabel)) return "不推荐";
        if (index >= 80) return "强烈推荐";
        if (index >= 60) return "推荐测试";
        if (index >= 40) return "可以关注";
        return "低匹配";
    }

    private Integer parseCatTrendScore(String direction) {
        if (direction == null) return null;
        return switch (direction) {
            case "up", "上升" -> 80;
            case "stable", "稳定" -> 50;
            case "down", "下降" -> 20;
            default -> null;
        };
    }

    private String combineText(Product p) {
        String title = p.getTitle() != null ? p.getTitle() : "";
        String cat = p.getThirdCategory() != null ? p.getThirdCategory() :
                p.getSecondCategory() != null ? p.getSecondCategory() :
                        p.getFirstCategory() != null ? p.getFirstCategory() : "";
        return title + cat;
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

    private static class CategoryStats {
        List<Double> salesValues = new ArrayList<>();
        List<Double> commissionAmountValues = new ArrayList<>();
        List<Double> commissionRateValues = new ArrayList<>();
        List<Double> conversionValues = new ArrayList<>();
        List<Double> promoterValues = new ArrayList<>();
        List<Double> priceValues = new ArrayList<>();
        double promoterP80;
    }
}
