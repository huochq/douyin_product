package com.douyin.assistant.module.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.douyin.assistant.module.product.mapper.*;
import com.douyin.assistant.module.product.model.*;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductMapper productMapper;
    private final ProductMetricMapper metricMapper;
    private final ProductVideoMapper videoMapper;
    private final ProductScoreMapper scoreMapper;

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
                .collect(Collectors.toMap(Product::getId, p -> p));

        List<Map<String, Object>> records = scorePage.getRecords().stream().map(score -> {
            Map<String, Object> map = new HashMap<>();
            map.put("score", score);
            map.put("product", productMap.get(score.getProductId()));
            return map;
        }).toList();

        result.setRecords(records);
        return result;
    }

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

    @Cacheable(value = "dpa", key = "'videos:' + #productId")
    public List<ProductVideo> getVideos(Long productId) {
        return videoMapper.selectList(
                new LambdaQueryWrapper<ProductVideo>().eq(ProductVideo::getProductId, productId));
    }

    @Cacheable(value = "dpa", key = "'metrics:' + #productId")
    public List<ProductMetric> getMetrics(Long productId) {
        return metricMapper.selectList(
                new LambdaQueryWrapper<ProductMetric>()
                        .eq(ProductMetric::getProductId, productId)
                        .orderByAsc(ProductMetric::getSnapshotTime));
    }

    @Cacheable(value = "dpa", key = "'products:recommend:' + #page + ':' + #size + ':' + #categoryId")
    public Page<Map<String, Object>> listByRecommend(int page, int size, Long categoryId) {
        LambdaQueryWrapper<ProductScore> qw = new LambdaQueryWrapper<ProductScore>()
                .gt(ProductScore::getRecommendIndex, 0)
                .orderByDesc(ProductScore::getRecommendIndex);
        if (categoryId != null) {
            qw.eq(ProductScore::getCategoryId, categoryId);
        }

        Page<ProductScore> scorePage = scoreMapper.selectPage(new Page<>(page, size), qw);
        Page<Map<String, Object>> result = new Page<>(scorePage.getCurrent(), scorePage.getSize(), scorePage.getTotal());

        if (scorePage.getRecords().isEmpty()) {
            result.setRecords(List.of());
            return result;
        }

        List<Long> productIds = scorePage.getRecords().stream()
                .map(ProductScore::getProductId).toList();
        Map<Long, Product> productMap = productMapper.selectBatchIds(productIds).stream()
                .collect(Collectors.toMap(Product::getId, p -> p));

        List<Map<String, Object>> records = scorePage.getRecords().stream().map(score -> {
            Map<String, Object> map = new HashMap<>();
            map.put("score", score);
            map.put("product", productMap.get(score.getProductId()));
            return map;
        }).toList();

        result.setRecords(records);
        return result;
    }
}
