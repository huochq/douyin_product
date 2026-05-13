package com.douyin.assistant.module.product.controller;

import com.douyin.assistant.common.config.GlobalExceptionHandler;
import com.douyin.assistant.module.product.mapper.CollectTaskMapper;
import com.douyin.assistant.module.product.mapper.ProductScoreMapper;
import com.douyin.assistant.module.product.model.CollectTask;
import com.douyin.assistant.module.product.model.ProductScore;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("看板接口测试")
class DashboardControllerTest {

    @Mock private ProductScoreMapper scoreMapper;
    @Mock private CollectTaskMapper taskMapper;

    @InjectMocks private DashboardController dashboardController;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setup() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        mockMvc = MockMvcBuilders.standaloneSetup(dashboardController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(objectMapper))
                .build();
    }

    @Test
    @DisplayName("GET /api/dashboard/summary → 200 + 概览数据")
    void summary() throws Exception {
        when(scoreMapper.selectCount(any())).thenReturn(10L, 25L, 5L);

        CollectTask task = new CollectTask();
        task.setId(1L);
        task.setSpiderName("juliang");
        task.setStatus("success");
        task.setFinishedAt(LocalDateTime.of(2026, 5, 8, 10, 0));
        when(taskMapper.selectList(any())).thenReturn(List.of(task));

        mockMvc.perform(get("/api/dashboard/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.hotCount").value(10))
                .andExpect(jsonPath("$.data.risingCount").value(25))
                .andExpect(jsonPath("$.data.blueoceanCount").value(5))
                .andExpect(jsonPath("$.data.lastCollectStatus").value("success"));
    }

    @Test
    @DisplayName("GET /api/dashboard/summary 无采集记录 → 仅返回计数")
    void summaryNoTasks() throws Exception {
        when(scoreMapper.selectCount(any())).thenReturn(0L, 0L, 0L);
        when(taskMapper.selectList(any())).thenReturn(List.of());

        mockMvc.perform(get("/api/dashboard/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hotCount").value(0))
                .andExpect(jsonPath("$.data.lastCollectTime").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/dashboard/trend → 200 + 趋势数据")
    void trend() throws Exception {
        ProductScore s = new ProductScore();
        s.setId(1L);
        s.setProductId(1L);
        s.setTotalScore(new BigDecimal("85.50"));
        s.setProductType("hot");
        s.setCalculatedAt(LocalDateTime.now());
        when(scoreMapper.selectList(any())).thenReturn(List.of(s));

        mockMvc.perform(get("/api/dashboard/trend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].productType").value("hot"));
    }
}
