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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScoringService {

    private final ProductMapper productMapper;
    private final ProductMetricMapper metricMapper;
    private final ProductScoreMapper scoreMapper;
    private final CategoryService categoryService;
    private final StringRedisTemplate redisTemplate;

    public void calculateAll() {
        try {
            List<Category> categories = categoryService.listActive();
            for (Category cat : categories) {
                calculateForCategory(cat);
            }
            clearCache();
            log.info("Scoring calculation completed for {} categories", categories.size());
        } catch (Exception e) {
            log.error("Scoring calculation failed", e);
        }
    }

    private void calculateForCategory(Category cat) {
        List<Product> products = productMapper.selectList(
                new LambdaQueryWrapper<Product>().eq(Product::getCategoryId, cat.getId()));

        BigDecimal w1 = BigDecimal.valueOf(cat.getWeightSales());
        BigDecimal w2 = BigDecimal.valueOf(cat.getWeightConversion());
        BigDecimal w3 = BigDecimal.valueOf(cat.getWeightCommission());
        BigDecimal w4 = BigDecimal.valueOf(cat.getWeightCompetition());
        BigDecimal total = w1.add(w2).add(w3).add(w4);
        if (total.compareTo(BigDecimal.ZERO) == 0) return;

        BigDecimal nw1 = w1.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw2 = w2.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw3 = w3.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw4 = w4.divide(total, 4, RoundingMode.HALF_UP);

        for (Product product : products) {
            List<ProductMetric> metrics = metricMapper.selectList(
                    new LambdaQueryWrapper<ProductMetric>()
                            .eq(ProductMetric::getProductId, product.getId())
                            .orderByDesc(ProductMetric::getSnapshotTime)
                            .last("LIMIT 2"));

            if (metrics.isEmpty()) continue;

            ProductMetric latest = metrics.get(0);
            int salesScore = calcSalesScore(metrics);
            int conversionScore = calcConversionScore(latest);
            int commissionScore = calcCommissionScore(product);
            int competitionScore = calcCompetitionScore(latest);

            BigDecimal composite = BigDecimal.valueOf(salesScore).multiply(nw1)
                    .add(BigDecimal.valueOf(conversionScore).multiply(nw2))
                    .add(BigDecimal.valueOf(commissionScore).multiply(nw3))
                    .add(BigDecimal.valueOf(competitionScore).multiply(nw4));

            String type = classify(composite.intValue(), salesScore, competitionScore);

            String detail = String.format(
                    "{\"sales\":%d,\"conversion\":%d,\"commission\":%d,\"competition\":%d}",
                    salesScore, conversionScore, commissionScore, competitionScore);

            ProductScore score = new ProductScore();
            score.setProductId(product.getId());
            score.setCategoryId(cat.getId());
            score.setTotalScore(composite.setScale(2, RoundingMode.HALF_UP));
            score.setScoreDetail(detail);
            score.setProductType(type);
            score.setCalculatedAt(LocalDateTime.now());

            scoreMapper.insert(score);
        }
    }

    private int calcSalesScore(List<ProductMetric> metrics) {
        if (metrics.size() < 2) return 0;
        int prev = metrics.get(1).getSalesCount();
        int curr = metrics.get(0).getSalesCount();
        if (prev == 0) return curr > 0 ? 50 : 0;
        double growth = (double) (curr - prev) / prev * 100;
        return Math.min(100, (int) (growth / 2));
    }

    private int calcConversionScore(ProductMetric m) {
        BigDecimal rate = m.getConversionRate();
        if (rate == null) return 0;
        return Math.min(100, rate.multiply(BigDecimal.valueOf(10)).intValue());
    }

    private int calcCommissionScore(Product product) {
        BigDecimal rate = product.getCommissionRate();
        if (rate == null) return 0;
        return Math.min(100, rate.multiply(BigDecimal.valueOf(3)).intValue());
    }

    private int calcCompetitionScore(ProductMetric m) {
        Integer count = m.getPromoterCount();
        if (count == null || count == 0) return 100;
        return Math.max(0, 100 - count / 10);
    }

    private String classify(int composite, int salesScore, int competitionScore) {
        if (composite >= 80 && salesScore >= 70) return "hot";
        if (composite >= 60 && salesScore >= 60) return "rising";
        if (competitionScore >= 75 && composite >= 50) return "blueocean";
        return "rising";
    }

    private void clearCache() {
        var keys = redisTemplate.keys("dpa:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }
}
