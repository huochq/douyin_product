package com.douyin.assistant.module.product.controller;

import com.douyin.assistant.common.config.GlobalExceptionHandler;
import com.douyin.assistant.module.product.model.Category;
import com.douyin.assistant.module.product.service.CategoryService;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("品类接口测试")
class CategoryControllerTest {

    @Mock private CategoryService categoryService;

    @InjectMocks private CategoryController categoryController;

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setup() {
        objectMapper = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(categoryController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(objectMapper))
                .build();
    }

    @Test
    @DisplayName("GET /api/categories → 返回活跃品类")
    void list() throws Exception {
        Category cat = new Category();
        cat.setId(1L);
        cat.setName("美妆");
        cat.setCode("beauty");
        cat.setWeightSales(30);
        cat.setWeightConversion(20);
        cat.setWeightCommission(25);
        cat.setWeightCompetition(25);
        when(categoryService.listActive()).thenReturn(List.of(cat));

        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].name").value("美妆"))
                .andExpect(jsonPath("$.data[0].code").value("beauty"));
    }

    @Test
    @DisplayName("PUT /api/categories/{id}/weights → 更新权重")
    void updateWeights() throws Exception {
        Category cat = new Category();
        cat.setId(1L);
        cat.setName("美妆");
        cat.setWeightSales(30);
        cat.setWeightConversion(20);
        cat.setWeightCommission(30);
        cat.setWeightCompetition(20);
        when(categoryService.updateWeights(1L, 30, 20, 30, 20, 15)).thenReturn(cat);

        mockMvc.perform(put("/api/categories/1/weights")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("weight_sales", 30, "weight_conversion", 20,
                                        "weight_commission", 30, "weight_competition", 20))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.weightSales").value(30))
                .andExpect(jsonPath("$.data.weightCommission").value(30));
    }

    @Test
    @DisplayName("PUT /api/categories/{id}/weights 不存在 → 400")
    void updateWeightsNotFound() throws Exception {
        when(categoryService.updateWeights(99L, 25, 25, 25, 25, 15))
                .thenThrow(new IllegalArgumentException("品类不存在: 99"));

        mockMvc.perform(put("/api/categories/99/weights")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("weight_sales", 25, "weight_conversion", 25,
                                        "weight_commission", 25, "weight_competition", 25))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("品类不存在: 99"));
    }

    @Test
    @DisplayName("PUT /api/categories/{id}/weights 权重超范围 → 400")
    void updateWeightsInvalid() throws Exception {
        when(categoryService.updateWeights(1L, 150, 25, 25, 25, 15))
                .thenThrow(new IllegalArgumentException("权重值必须在 0-100 之间"));

        mockMvc.perform(put("/api/categories/1/weights")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("weight_sales", 150, "weight_conversion", 25,
                                        "weight_commission", 25, "weight_competition", 25))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("权重值必须在 0-100 之间"));
    }
}
