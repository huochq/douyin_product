package com.douyin.assistant.module.product.controller;

import com.douyin.assistant.common.model.ApiResponse;
import com.douyin.assistant.module.product.mapper.ProductScoreMapper;
import com.douyin.assistant.module.product.mapper.CollectTaskMapper;
import com.douyin.assistant.module.product.model.ProductScore;
import com.douyin.assistant.module.product.model.CollectTask;
import com.douyin.assistant.module.product.service.ScoringService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final ProductScoreMapper scoreMapper;
    private final CollectTaskMapper taskMapper;
    private final ScoringService scoringService;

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
        data.put("recommendCount", scoreMapper.selectCount(
                new LambdaQueryWrapper<ProductScore>().ge(ProductScore::getRecommendIndex, 60)));

        data.put("levelACount", scoreMapper.selectCount(
                new LambdaQueryWrapper<ProductScore>().eq(ProductScore::getRecommendLevel, "A")));
        data.put("levelBCount", scoreMapper.selectCount(
                new LambdaQueryWrapper<ProductScore>().eq(ProductScore::getRecommendLevel, "B")));
        data.put("levelCCount", scoreMapper.selectCount(
                new LambdaQueryWrapper<ProductScore>().eq(ProductScore::getRecommendLevel, "C")));
        data.put("levelDCount", scoreMapper.selectCount(
                new LambdaQueryWrapper<ProductScore>().eq(ProductScore::getRecommendLevel, "D")));

        List<CollectTask> recentTasks = taskMapper.selectList(
                new LambdaQueryWrapper<CollectTask>().orderByDesc(CollectTask::getStartedAt).last("LIMIT 1"));
        if (!recentTasks.isEmpty()) {
            CollectTask last = recentTasks.get(0);
            data.put("lastCollectTime", last.getFinishedAt());
            data.put("lastCollectStatus", last.getStatus());
        }
        return ApiResponse.ok(data);
    }

    @GetMapping("/trend")
    @Cacheable(value = "dpa", key = "'dashboard:trend'")
    public ApiResponse<List<ProductScore>> trend() {
        LocalDateTime since = LocalDateTime.now().minusHours(24);
        return ApiResponse.ok(scoreMapper.selectList(
                new LambdaQueryWrapper<ProductScore>()
                        .ge(ProductScore::getCalculatedAt, since)
                        .orderByAsc(ProductScore::getCalculatedAt)));
    }

    @PostMapping("/recalculate")
    public ApiResponse<String> recalculate() {
        scoringService.calculateAll();
        return ApiResponse.ok("评分计算完成");
    }
}
