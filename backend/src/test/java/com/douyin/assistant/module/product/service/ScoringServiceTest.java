package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.mapper.ProductMapper;
import com.douyin.assistant.module.product.mapper.ProductMetricMapper;
import com.douyin.assistant.module.product.mapper.ProductScoreMapper;
import com.douyin.assistant.module.product.model.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("选品评分算法测试")
class ScoringServiceTest {

    @Mock private ProductMapper productMapper;
    @Mock private ProductMetricMapper metricMapper;
    @Mock private ProductScoreMapper scoreMapper;
    @Mock private CategoryService categoryService;
    @Mock private StringRedisTemplate redisTemplate;

    @InjectMocks
    private ScoringService scoringService;

    // ========== 销量增速评分 ==========

    @Nested
    @DisplayName("calcSalesScore - 销量增速评分")
    class CalcSalesScoreTest {

        @Test
        @DisplayName("正常增长50% → 25分")
        void normalGrowth() {
            assertThat(invokeInt("calcSalesScore", List.of(metric(150), metric(100)))).isEqualTo(25);
        }

        @Test
        @DisplayName("高速增长400% → 上限100分")
        void highGrowthCapped() {
            assertThat(invokeInt("calcSalesScore", List.of(metric(500), metric(100)))).isEqualTo(100);
        }

        @Test
        @DisplayName("销量下降 → 负分")
        void negativeGrowth() {
            assertThat(invokeInt("calcSalesScore", List.of(metric(100), metric(200)))).isEqualTo(-25);
        }

        @Test
        @DisplayName("零增长 → 0分")
        void zeroGrowth() {
            assertThat(invokeInt("calcSalesScore", List.of(metric(100), metric(100)))).isEqualTo(0);
        }

        @Test
        @DisplayName("单条指标 → 0分")
        void singleMetric() {
            assertThat(invokeInt("calcSalesScore", List.of(metric(100)))).isEqualTo(0);
        }

        @Test
        @DisplayName("空列表 → 0分")
        void emptyMetrics() {
            assertThat(invokeInt("calcSalesScore", Collections.emptyList())).isEqualTo(0);
        }

        @Test
        @DisplayName("前值0且当前>0 → 50分")
        void prevZero() {
            assertThat(invokeInt("calcSalesScore", List.of(metric(100), metric(0)))).isEqualTo(50);
        }

        @Test
        @DisplayName("前值0且当前0 → 0分")
        void bothZero() {
            assertThat(invokeInt("calcSalesScore", List.of(metric(0), metric(0)))).isEqualTo(0);
        }
    }

    // ========== 转化率评分 ==========

    @Nested
    @DisplayName("calcConversionScore - 转化率评分")
    class CalcConversionScoreTest {

        @Test
        @DisplayName("5% → 50分")
        void normalRate() {
            ProductMetric m = new ProductMetric();
            m.setConversionRate(new BigDecimal("5.00"));
            assertThat(invokeInt("calcConversionScore", m)).isEqualTo(50);
        }

        @Test
        @DisplayName("15% → 上限100分")
        void highRate() {
            ProductMetric m = new ProductMetric();
            m.setConversionRate(new BigDecimal("15.00"));
            assertThat(invokeInt("calcConversionScore", m)).isEqualTo(100);
        }

        @Test
        @DisplayName("null → 0分")
        void nullRate() {
            ProductMetric m = new ProductMetric();
            assertThat(invokeInt("calcConversionScore", m)).isEqualTo(0);
        }

        @Test
        @DisplayName("0% → 0分")
        void zeroRate() {
            ProductMetric m = new ProductMetric();
            m.setConversionRate(BigDecimal.ZERO);
            assertThat(invokeInt("calcConversionScore", m)).isEqualTo(0);
        }
    }

    // ========== 佣金比例评分 ==========

    @Nested
    @DisplayName("calcCommissionScore - 佣金比例评分")
    class CalcCommissionScoreTest {

        @Test
        @DisplayName("10% → 30分")
        void normalCommission() {
            Product p = new Product();
            p.setCommissionRate(new BigDecimal("10.00"));
            assertThat(invokeInt("calcCommissionScore", p)).isEqualTo(30);
        }

        @Test
        @DisplayName("50% → 上限100分")
        void highCommission() {
            Product p = new Product();
            p.setCommissionRate(new BigDecimal("50.00"));
            assertThat(invokeInt("calcCommissionScore", p)).isEqualTo(100);
        }

        @Test
        @DisplayName("null → 0分")
        void nullCommission() {
            assertThat(invokeInt("calcCommissionScore", new Product())).isEqualTo(0);
        }
    }

    // ========== 竞争热度评分 ==========

    @Nested
    @DisplayName("calcCompetitionScore - 竞争热度评分（反向指标）")
    class CalcCompetitionScoreTest {

        @Test
        @DisplayName("null达人数 → 100分（无竞争）")
        void nullPromoters() {
            ProductMetric m = new ProductMetric();
            assertThat(invokeInt("calcCompetitionScore", m)).isEqualTo(100);
        }

        @Test
        @DisplayName("0个达人 → 100分")
        void zeroPromoters() {
            assertThat(invokeInt("calcCompetitionScore", metric(0, 0))).isEqualTo(100);
        }

        @Test
        @DisplayName("500个达人 → 50分")
        void moderate() {
            assertThat(invokeInt("calcCompetitionScore", metric(0, 500))).isEqualTo(50);
        }

        @Test
        @DisplayName("1000个达人 → 0分")
        void high() {
            assertThat(invokeInt("calcCompetitionScore", metric(0, 1000))).isEqualTo(0);
        }

        @Test
        @DisplayName("2000个达人 → 下限0分")
        void veryHigh() {
            assertThat(invokeInt("calcCompetitionScore", metric(0, 2000))).isEqualTo(0);
        }
    }

    // ========== 分类标签 ==========

    @Nested
    @DisplayName("classify - 分类标签规则")
    class ClassifyTest {

        @Test
        @DisplayName("综合85 + 销量75 → hot")
        void hot() {
            assertThat(invokeStr("classify", 85, 75, 50)).isEqualTo("hot");
        }

        @Test
        @DisplayName("综合65 + 销量60 → rising")
        void rising() {
            assertThat(invokeStr("classify", 65, 60, 50)).isEqualTo("rising");
        }

        @Test
        @DisplayName("竞争80 + 综合55 → blueocean")
        void blueocean() {
            assertThat(invokeStr("classify", 55, 40, 80)).isEqualTo("blueocean");
        }

        @Test
        @DisplayName("都不满足 → 默认rising")
        void defaultRising() {
            assertThat(invokeStr("classify", 30, 20, 30)).isEqualTo("rising");
        }

        @Test
        @DisplayName("优先级 hot > blueocean")
        void hotPriority() {
            assertThat(invokeStr("classify", 85, 75, 80)).isEqualTo("hot");
        }

        @Test
        @DisplayName("综合79 → 不够hot，降为rising")
        void hotBoundary() {
            assertThat(invokeStr("classify", 79, 75, 50)).isEqualTo("rising");
        }

        @Test
        @DisplayName("综合80但销量69 → 不够hot")
        void hotSalesBoundary() {
            assertThat(invokeStr("classify", 80, 69, 50)).isEqualTo("rising");
        }

        @Test
        @DisplayName("综合59 → 不够rising，检查blueocean")
        void risingBoundary() {
            assertThat(invokeStr("classify", 59, 65, 80)).isEqualTo("blueocean");
        }

        @Test
        @DisplayName("综合49 → 不够blueocean，默认rising")
        void blueoceanBoundary() {
            assertThat(invokeStr("classify", 49, 30, 80)).isEqualTo("rising");
        }
    }

    // ========== calculateAll 集成测试 ==========

    @Nested
    @DisplayName("calculateAll - 完整计算流程")
    class CalculateAllTest {

        @Test
        @DisplayName("单品类单商品 → 正确计算综合评分和分类")
        void singleCategorySingleProduct() {
            Category cat = category(1L, 30, 25, 20, 25);
            when(categoryService.listActive()).thenReturn(List.of(cat));

            Product p = product(1L, 1L, new BigDecimal("15.00"));
            when(productMapper.selectList(any())).thenReturn(List.of(p));

            // sales: (200-100)/100*100/2=50, conversion: min(100,8*10)=80
            // commission: min(100,15*3)=45, competition: max(0,100-100/10)=90
            when(metricMapper.selectList(any())).thenReturn(List.of(
                    metricWith(200, new BigDecimal("8.00"), 100),
                    metricWith(100, new BigDecimal("5.00"), 200)));
            when(redisTemplate.keys("dpa:*")).thenReturn(Set.of("dpa:k"));

            scoringService.calculateAll();

            ArgumentCaptor<ProductScore> captor = ArgumentCaptor.forClass(ProductScore.class);
            verify(scoreMapper).insert(captor.capture());

            ProductScore score = captor.getValue();
            assertThat(score.getProductId()).isEqualTo(1L);
            assertThat(score.getCategoryId()).isEqualTo(1L);
            // composite = 50*0.30 + 80*0.25 + 45*0.20 + 90*0.25 = 66.50
            assertThat(score.getTotalScore()).isEqualByComparingTo(new BigDecimal("66.50"));
            // classify(66, 50, 90) → not hot(66<80), not rising(50<60), blueocean(90>=75 && 66>=50)
            assertThat(score.getProductType()).isEqualTo("blueocean");
            assertThat(score.getScoreDetail()).contains("\"sales\":50", "\"conversion\":80",
                    "\"commission\":45", "\"competition\":90");
        }

        @Test
        @DisplayName("权重全0 → 跳过该品类（不计算评分）")
        void zeroWeightsSkipped() {
            when(categoryService.listActive()).thenReturn(List.of(category(1L, 0, 0, 0, 0)));
            when(productMapper.selectList(any())).thenReturn(List.of(product(1L, 1L, BigDecimal.TEN)));
            when(redisTemplate.keys("dpa:*")).thenReturn(null);

            scoringService.calculateAll();

            verify(scoreMapper, never()).insert(any());
        }

        @Test
        @DisplayName("无指标数据 → 跳过商品")
        void noMetricsSkipped() {
            when(categoryService.listActive()).thenReturn(List.of(category(1L, 25, 25, 25, 25)));
            when(productMapper.selectList(any())).thenReturn(List.of(product(1L, 1L, BigDecimal.TEN)));
            when(metricMapper.selectList(any())).thenReturn(Collections.emptyList());
            when(redisTemplate.keys("dpa:*")).thenReturn(null);

            scoringService.calculateAll();

            verify(scoreMapper, never()).insert(any());
        }

        @Test
        @DisplayName("异常被捕获 → 不抛出")
        void exceptionHandled() {
            when(categoryService.listActive()).thenThrow(new RuntimeException("DB down"));

            scoringService.calculateAll();

            verify(scoreMapper, never()).insert(any());
        }

        @Test
        @DisplayName("爆品判定：综合90 + 销量80 + 低竞争")
        void hotProduct() {
            Category cat = category(1L, 40, 20, 20, 20);
            when(categoryService.listActive()).thenReturn(List.of(cat));
            when(productMapper.selectList(any())).thenReturn(List.of(product(1L, 1L, new BigDecimal("20.00"))));
            // growth=(500-100)/100*100=400% → min(100,200)=100
            when(metricMapper.selectList(any())).thenReturn(List.of(
                    metricWith(500, new BigDecimal("10.00"), 50),
                    metricWith(100, new BigDecimal("5.00"), 200)));
            when(redisTemplate.keys("dpa:*")).thenReturn(null);

            scoringService.calculateAll();

            ArgumentCaptor<ProductScore> captor = ArgumentCaptor.forClass(ProductScore.class);
            verify(scoreMapper).insert(captor.capture());
            assertThat(captor.getValue().getProductType()).isEqualTo("hot");
        }

        @Test
        @DisplayName("预爆品判定：综合65 + 销量65")
        void risingProduct() {
            Category cat = category(1L, 50, 50, 0, 0);
            when(categoryService.listActive()).thenReturn(List.of(cat));
            when(productMapper.selectList(any())).thenReturn(List.of(product(1L, 1L, new BigDecimal("5.00"))));
            // growth=(180-100)/100*100=80% → 40, conversion: min(100,5*10)=50
            when(metricMapper.selectList(any())).thenReturn(List.of(
                    metricWith(180, new BigDecimal("5.00"), 500),
                    metricWith(100, new BigDecimal("3.00"), 600)));
            when(redisTemplate.keys("dpa:*")).thenReturn(null);

            scoringService.calculateAll();

            ArgumentCaptor<ProductScore> captor = ArgumentCaptor.forClass(ProductScore.class);
            verify(scoreMapper).insert(captor.capture());
            // composite = 40*0.5 + 50*0.5 + 0 + 0 = 45
            // classify(45, 40, 50): not hot(45<80), not rising(40<60), not blueocean(50<75) → default "rising"
            assertThat(captor.getValue().getProductType()).isEqualTo("rising");
        }
    }

    // ========== helpers ==========

    private int invokeInt(String method, Object... args) {
        return (int) ReflectionTestUtils.invokeMethod(scoringService, method, args);
    }

    private String invokeStr(String method, Object... args) {
        return (String) ReflectionTestUtils.invokeMethod(scoringService, method, args);
    }

    private ProductMetric metric(int salesCount) {
        return metricWith(salesCount, null, null);
    }

    private ProductMetric metric(int salesCount, int promoterCount) {
        return metricWith(salesCount, null, promoterCount);
    }

    private ProductMetric metricWith(int salesCount, BigDecimal conversionRate, Integer promoterCount) {
        ProductMetric m = new ProductMetric();
        m.setSalesCount(salesCount);
        m.setConversionRate(conversionRate);
        m.setPromoterCount(promoterCount);
        return m;
    }

    private Category category(Long id, int w1, int w2, int w3, int w4) {
        Category cat = new Category();
        cat.setId(id);
        cat.setName("测试品类");
        cat.setWeightSales(w1);
        cat.setWeightConversion(w2);
        cat.setWeightCommission(w3);
        cat.setWeightCompetition(w4);
        return cat;
    }

    private Product product(Long id, Long categoryId, BigDecimal commissionRate) {
        Product p = new Product();
        p.setId(id);
        p.setCategoryId(categoryId);
        p.setCommissionRate(commissionRate);
        return p;
    }
}
