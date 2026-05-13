package com.douyin.assistant.module.product.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.douyin.assistant.common.model.ApiResponse;
import com.douyin.assistant.module.product.mapper.CollectTaskMapper;
import com.douyin.assistant.module.product.model.CollectTask;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/collect")
@RequiredArgsConstructor
public class CollectController {

    private final CollectTaskMapper taskMapper;
    private final StringRedisTemplate redisTemplate;

    @GetMapping("/tasks")
    public ApiResponse<Page<CollectTask>> tasks(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<CollectTask> result = taskMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<CollectTask>().orderByDesc(CollectTask::getStartedAt));
        return ApiResponse.ok(result);
    }

    @PostMapping("/trigger")
    public ApiResponse<String> trigger() {
        redisTemplate.convertAndSend("dpa:trigger",
                "{\"triggeredAt\":\"" + LocalDateTime.now() + "\"}");
        return ApiResponse.ok("采集任务已触发");
    }
}
