package com.douyin.assistant.module.product.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.douyin.assistant.common.config.GlobalExceptionHandler;
import com.douyin.assistant.module.product.mapper.CollectTaskMapper;
import com.douyin.assistant.module.product.model.CollectTask;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("采集任务接口测试")
class CollectControllerTest {

    @Mock private CollectTaskMapper taskMapper;
    @Mock private StringRedisTemplate redisTemplate;

    @InjectMocks private CollectController collectController;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setup() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        mockMvc = MockMvcBuilders.standaloneSetup(collectController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(objectMapper))
                .build();
    }

    @Test
    @DisplayName("GET /api/collect/tasks → 200 + 任务列表")
    void tasks() throws Exception {
        CollectTask task = new CollectTask();
        task.setId(1L);
        task.setSpiderName("juliang");
        task.setStatus("success");
        task.setItemCount(100);
        task.setStartedAt(LocalDateTime.of(2026, 5, 8, 10, 0));
        task.setFinishedAt(LocalDateTime.of(2026, 5, 8, 10, 5));

        Page<CollectTask> page = new Page<>(1, 20, 1);
        page.setRecords(List.of(task));
        when(taskMapper.selectPage(any(), any())).thenReturn(page);

        mockMvc.perform(get("/api/collect/tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].spiderName").value("juliang"))
                .andExpect(jsonPath("$.data.records[0].status").value("success"))
                .andExpect(jsonPath("$.data.records[0].itemCount").value(100));
    }

    @Test
    @DisplayName("GET /api/collect/tasks 支持分页参数")
    void tasksPagination() throws Exception {
        Page<CollectTask> page = new Page<>(2, 10, 30);
        when(taskMapper.selectPage(any(), any())).thenReturn(page);

        mockMvc.perform(get("/api/collect/tasks")
                        .param("page", "2")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.current").value(2))
                .andExpect(jsonPath("$.data.size").value(10));
    }

    @Test
    @DisplayName("POST /api/collect/trigger → 200 + 发布Redis消息")
    void trigger() throws Exception {
        mockMvc.perform(post("/api/collect/trigger"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("采集任务已触发"));

        verify(redisTemplate).convertAndSend(eq("dpa:trigger"), any(String.class));
    }
}
