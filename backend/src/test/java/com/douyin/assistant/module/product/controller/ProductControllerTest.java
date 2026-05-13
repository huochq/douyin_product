package com.douyin.assistant.module.product.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.douyin.assistant.common.config.GlobalExceptionHandler;
import com.douyin.assistant.module.product.model.*;
import com.douyin.assistant.module.product.service.ProductService;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("商品接口测试")
class ProductControllerTest {

    @Mock private ProductService productService;

    @InjectMocks private ProductController productController;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setup() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        mockMvc = MockMvcBuilders.standaloneSetup(productController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(objectMapper))
                .build();
    }

    @Test
    @DisplayName("GET /api/products/hot → 200 + 爆品列表")
    void hotList() throws Exception {
        Page<Map<String, Object>> page = buildScorePage("hot");
        when(productService.listByType(eq("hot"), eq(1), eq(20), isNull())).thenReturn(page);

        mockMvc.perform(get("/api/products/hot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records").isArray())
                .andExpect(jsonPath("$.data.records[0].score.productType").value("hot"));
    }

    @Test
    @DisplayName("GET /api/products/rising → 200 + 预爆品列表")
    void risingList() throws Exception {
        Page<Map<String, Object>> page = buildScorePage("rising");
        when(productService.listByType(eq("rising"), eq(1), eq(20), isNull())).thenReturn(page);

        mockMvc.perform(get("/api/products/rising"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].score.productType").value("rising"));
    }

    @Test
    @DisplayName("GET /api/products/blueocean → 200 + 蓝海列表")
    void blueoceanList() throws Exception {
        Page<Map<String, Object>> page = buildScorePage("blueocean");
        when(productService.listByType(eq("blueocean"), eq(1), eq(20), isNull())).thenReturn(page);

        mockMvc.perform(get("/api/products/blueocean"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].score.productType").value("blueocean"));
    }

    @Test
    @DisplayName("GET /api/products/hot?categoryId=1 → 带品类筛选")
    void hotWithCategory() throws Exception {
        Page<Map<String, Object>> page = new Page<>(1, 20, 0);
        when(productService.listByType(eq("hot"), eq(1), eq(20), eq(1L))).thenReturn(page);

        mockMvc.perform(get("/api/products/hot").param("categoryId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    @DisplayName("GET /api/products/{id} → 200 + 商品详情")
    void detail() throws Exception {
        Map<String, Object> detail = new HashMap<>();
        detail.put("product", buildProduct(1L));
        detail.put("score", buildScore(1L, "hot"));
        detail.put("latestMetric", buildMetric());
        when(productService.getDetail(1L)).thenReturn(detail);

        mockMvc.perform(get("/api/products/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.product.id").value(1))
                .andExpect(jsonPath("$.data.score.productType").value("hot"))
                .andExpect(jsonPath("$.data.latestMetric").exists());
    }

    @Test
    @DisplayName("GET /api/products/{id}/videos → 200 + 视频列表")
    void videos() throws Exception {
        ProductVideo video = new ProductVideo();
        video.setId(1L);
        video.setProductId(1L);
        video.setVideoId("v123");
        video.setVideoUrl("https://douyin.com/video/v123");
        video.setAuthorName("测试达人");
        when(productService.getVideos(1L)).thenReturn(List.of(video));

        mockMvc.perform(get("/api/products/1/videos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].videoId").value("v123"))
                .andExpect(jsonPath("$.data[0].authorName").value("测试达人"));
    }

    @Test
    @DisplayName("GET /api/products/{id}/metrics → 200 + 指标列表")
    void metrics() throws Exception {
        when(productService.getMetrics(1L)).thenReturn(List.of(buildMetric()));

        mockMvc.perform(get("/api/products/1/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isArray());
    }

    // ========== helpers ==========

    private Page<Map<String, Object>> buildScorePage(String type) {
        Map<String, Object> record = new HashMap<>();
        record.put("score", buildScore(1L, type));
        record.put("product", buildProduct(1L));

        Page<Map<String, Object>> page = new Page<>(1, 20, 1);
        page.setRecords(List.of(record));
        return page;
    }

    private ProductScore buildScore(Long productId, String type) {
        ProductScore s = new ProductScore();
        s.setId(1L);
        s.setProductId(productId);
        s.setCategoryId(1L);
        s.setTotalScore(new BigDecimal("85.50"));
        s.setProductType(type);
        s.setScoreDetail("{\"sales\":80,\"conversion\":90,\"commission\":70,\"competition\":85}");
        s.setCalculatedAt(LocalDateTime.now());
        return s;
    }

    private Product buildProduct(Long id) {
        Product p = new Product();
        p.setId(id);
        p.setCategoryId(1L);
        p.setSourceId("sp_" + id);
        p.setTitle("测试商品" + id);
        p.setPrice(new BigDecimal("99.90"));
        p.setCommissionRate(new BigDecimal("15.00"));
        p.setSource("juliang");
        return p;
    }

    private ProductMetric buildMetric() {
        ProductMetric m = new ProductMetric();
        m.setId(1L);
        m.setProductId(1L);
        m.setSalesCount(1000);
        m.setConversionRate(new BigDecimal("8.50"));
        m.setPromoterCount(200);
        m.setSnapshotTime(LocalDateTime.now());
        return m;
    }
}
