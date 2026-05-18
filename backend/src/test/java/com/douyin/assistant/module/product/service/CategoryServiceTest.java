package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.mapper.CategoryMapper;
import com.douyin.assistant.module.product.model.Category;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("品类服务测试")
class CategoryServiceTest {

    @Mock private CategoryMapper categoryMapper;

    private CategoryService categoryService;

    @BeforeEach
    void setup() {
        categoryService = new CategoryService();
        ReflectionTestUtils.setField(categoryService, "baseMapper", categoryMapper);
    }

    @Test
    @DisplayName("listActive 返回活跃品类")
    void listActive() {
        Category cat = new Category();
        cat.setId(1L);
        cat.setIsActive(1);
        when(categoryMapper.selectList(any())).thenReturn(List.of(cat));

        List<Category> result = categoryService.listActive();

        assertThat(result).hasSize(1);
        verify(categoryMapper).selectList(any());
    }

    @Test
    @DisplayName("updateWeights 正常更新")
    void updateWeights() {
        Category cat = new Category();
        cat.setId(1L);
        cat.setName("美妆");
        when(categoryMapper.selectById(1L)).thenReturn(cat);
        when(categoryMapper.updateById(any())).thenReturn(1);

        Category result = categoryService.updateWeights(1L, 30, 20, 30, 20, 15);

        assertThat(result.getWeightSales()).isEqualTo(30);
        assertThat(result.getWeightConversion()).isEqualTo(20);
        assertThat(result.getWeightCommission()).isEqualTo(30);
        assertThat(result.getWeightCompetition()).isEqualTo(20);
        verify(categoryMapper).updateById(cat);
    }

    @Test
    @DisplayName("updateWeights 品类不存在 → IllegalArgumentException")
    void notFound() {
        when(categoryMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> categoryService.updateWeights(99L, 25, 25, 25, 25, 15))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("品类不存在");
    }

    @Test
    @DisplayName("updateWeights 权重超过100 → IllegalArgumentException")
    void weightTooHigh() {
        Category cat = new Category();
        cat.setId(1L);
        when(categoryMapper.selectById(1L)).thenReturn(cat);

        assertThatThrownBy(() -> categoryService.updateWeights(1L, 150, 25, 25, 25, 15))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("0-100");
    }

    @Test
    @DisplayName("updateWeights 权重小于0 → IllegalArgumentException")
    void weightNegative() {
        Category cat = new Category();
        cat.setId(1L);
        when(categoryMapper.selectById(1L)).thenReturn(cat);

        assertThatThrownBy(() -> categoryService.updateWeights(1L, -1, 25, 25, 25, 15))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("0-100");
    }

    @Test
    @DisplayName("updateWeights 边界值0和100 → 正常更新")
    void boundaryWeights() {
        Category cat = new Category();
        cat.setId(1L);
        when(categoryMapper.selectById(1L)).thenReturn(cat);
        when(categoryMapper.updateById(any())).thenReturn(1);

        Category result = categoryService.updateWeights(1L, 0, 100, 0, 0, 0);
        assertThat(result.getWeightSales()).isEqualTo(0);
        assertThat(result.getWeightConversion()).isEqualTo(100);
    }
}
