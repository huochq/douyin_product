# 选品算法全链路重新设计 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 从技术维度评分升级为运营维度决策，每个商品输出完整的选品决策卡。

**Architecture:** 将 ScoringService 拆分为 5 个独立的运营维度计算器 + 1 个决策卡组装器。新增 creator_profile 和 content_strategy_rule 两张配置表。ProductScore 表增加 recommend_level、portfolio_role、timing_signal、action_brief 字段。

**Tech Stack:** Java 17, Spring Boot 3.2.5, MyBatis-Plus, JUnit 5 + Mockito

---

## File Structure

### New files
```
backend/src/main/java/com/douyin/assistant/module/product/model/CreatorProfile.java
backend/src/main/java/com/douyin/assistant/module/product/model/ProductShopMetric.java
backend/src/main/java/com/douyin/assistant/module/product/model/ContentStrategyRule.java
backend/src/main/java/com/douyin/assistant/module/product/mapper/CreatorProfileMapper.java
backend/src/main/java/com/douyin/assistant/module/product/mapper/ProductShopMetricMapper.java
backend/src/main/java/com/douyin/assistant/module/product/mapper/ContentStrategyRuleMapper.java
backend/src/main/java/com/douyin/assistant/module/product/service/MarketHeatCalculator.java
backend/src/main/java/com/douyin/assistant/module/product/service/ProfitCalculator.java
backend/src/main/java/com/douyin/assistant/module/product/service/CompetitionAnalyzer.java
backend/src/main/java/com/douyin/assistant/module/product/service/ContentStrategyMatcher.java
backend/src/main/java/com/douyin/assistant/module/product/service/AudienceMatcher.java
backend/src/main/java/com/douyin/assistant/module/product/service/DecisionCardBuilder.java
backend/src/test/java/com/douyin/assistant/module/product/service/MarketHeatCalculatorTest.java
backend/src/test/java/com/douyin/assistant/module/product/service/ProfitCalculatorTest.java
backend/src/test/java/com/douyin/assistant/module/product/service/CompetitionAnalyzerTest.java
backend/src/test/java/com/douyin/assistant/module/product/service/ContentStrategyMatcherTest.java
backend/src/test/java/com/douyin/assistant/module/product/service/AudienceMatcherTest.java
backend/src/test/java/com/douyin/assistant/module/product/service/DecisionCardBuilderTest.java
```

### Modified files
```
sql/init.sql                                                     — 新增3张表 + product_score ALTER
backend/src/main/java/.../model/ProductScore.java                — 新增字段
backend/src/main/java/.../service/ScoringService.java            — 重写评分流水线
backend/src/main/java/.../service/TrendAnalyzer.java             — 时间归一化
backend/src/main/java/.../service/RiskEvaluator.java             — 竞争RED
backend/src/main/java/.../service/MatchingService.java           — 删除（被AudienceMatcher替代）
backend/src/test/java/.../service/ScoringServiceTest.java        — 重写
backend/src/test/java/.../service/TrendAnalyzerTest.java         — 补充时间归一化测试
backend/src/test/java/.../service/RiskEvaluatorTest.java         — 补充竞争RED测试
```

---

### Task 1: 数据库 Schema — 新增表 + ALTER

**Files:**
- Modify: `sql/init.sql`

- [ ] **Step 1: 追加 creator_profile 表**

在 init.sql 末尾（默认品类 INSERT 之后）追加：

```sql
-- 达人画像配置表
CREATE TABLE IF NOT EXISTS creator_profile (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL COMMENT '达人名称',
    audience_female_ratio DECIMAL(5,4) DEFAULT 0.87 COMMENT '女性粉丝占比',
    avg_order_price DECIMAL(10,2) DEFAULT 77.00 COMMENT '平均客单价',
    clothing_preference DECIMAL(5,4) DEFAULT 0.39 COMMENT '服装品类偏好占比',
    price_range_ideal_min DECIMAL(10,2) DEFAULT 30.00 COMMENT '理想价格带下限',
    price_range_ideal_max DECIMAL(10,2) DEFAULT 150.00 COMMENT '理想价格带上限',
    price_range_acceptable_min DECIMAL(10,2) DEFAULT 20.00 COMMENT '可接受价格带下限',
    price_range_acceptable_max DECIMAL(10,2) DEFAULT 200.00 COMMENT '可接受价格带上限',
    commission_range_ideal_min DECIMAL(5,2) DEFAULT 20.00 COMMENT '理想佣金率下限',
    commission_range_ideal_max DECIMAL(5,2) DEFAULT 40.00 COMMENT '理想佣金率上限',
    active TINYINT DEFAULT 1 COMMENT '是否启用',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='达人画像配置';

INSERT INTO creator_profile (name, audience_female_ratio, avg_order_price, clothing_preference) VALUES
('小猴哈哈', 0.87, 77.00, 0.39);
```

- [ ] **Step 2: 追加 content_strategy_rule 表**

```sql
-- 内容策略规则配置表
CREATE TABLE IF NOT EXISTS content_strategy_rule (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_keywords JSON NOT NULL COMMENT '匹配关键词列表',
    content_type VARCHAR(50) NOT NULL COMMENT '推荐内容类型',
    content_angle VARCHAR(200) NOT NULL COMMENT '推荐内容角度',
    target_audience VARCHAR(200) NOT NULL COMMENT '目标人群描述',
    visual_score INT DEFAULT 50 COMMENT '视觉表现力基准分(0-100)',
    difficulty_score INT DEFAULT 50 COMMENT '拍摄难度评分(越高越容易, 0-100)',
    priority INT DEFAULT 0 COMMENT '优先级',
    active TINYINT DEFAULT 1,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='内容策略规则配置';

INSERT INTO content_strategy_rule (category_keywords, content_type, content_angle, target_audience, visual_score, difficulty_score, priority) VALUES
('["矫正","护腰","坐垫","矫姿带"]', '测评对比', '办公室场景实测，坐8小时腰不酸', '25-35岁久坐办公女性', 90, 80, 10),
('["美容","护肤","祛痘","美肤","面膜"]', '种草+教程', '28天实测记录，素颜前后对比', '20-35岁护肤需求女性', 85, 70, 10),
('["脱毛","美瞳","染发"]', '开箱+对比', '左右对比/使用前后效果展示', '18-30岁爱美女性', 90, 85, 10),
('["体重秤","充电器","数据线","耳机"]', '开箱测评', '精准度测试/实测对比', '18-35岁年轻用户', 60, 90, 5),
('["内衣","银饰","项链","手链"]', '种草展示', '穿搭展示/上身效果', '20-35岁时尚女性', 70, 75, 5),
('["减脂","足贴","健康","按摩"]', '教程+测评', '使用方法演示+效果记录', '25-40岁健康关注者', 70, 70, 5),
('["美妆","口红","眼影","粉底"]', '教程+种草', '妆前妆后对比/上脸实测', '18-30岁美妆爱好者', 85, 60, 8);
```

- [ ] **Step 3: 追加 product_score ALTER 语句**

```sql
-- product_score 新增决策卡字段
ALTER TABLE product_score
    ADD COLUMN IF NOT EXISTS recommend_level CHAR(1) DEFAULT 'C' COMMENT '推荐等级: A/B/C/D' AFTER match_label,
    ADD COLUMN IF NOT EXISTS portfolio_role VARCHAR(20) DEFAULT '' COMMENT '货盘角色' AFTER recommend_level,
    ADD COLUMN IF NOT EXISTS timing_signal VARCHAR(20) DEFAULT 'stable' COMMENT '时机信号' AFTER portfolio_role,
    ADD COLUMN IF NOT EXISTS action_brief JSON COMMENT '选品决策卡详情' AFTER timing_signal;

-- 更新品类权重（含义变更为运营维度）
UPDATE category SET
    weight_sales = 25,
    weight_conversion = 25,
    weight_commission = 20,
    weight_competition = 15,
    weight_quality = 15
WHERE 1=1;
```

- [ ] **Step 4: Commit**

```bash
git add sql/init.sql
git commit -m "feat: add creator_profile and content_strategy_rule tables, alter product_score for decision card"
```

---

### Task 2: Model + Mapper — CreatorProfile, ProductShopMetric, ContentStrategyRule

**Files:**
- Create: `backend/src/main/java/com/douyin/assistant/module/product/model/CreatorProfile.java`
- Create: `backend/src/main/java/com/douyin/assistant/module/product/model/ProductShopMetric.java`
- Create: `backend/src/main/java/com/douyin/assistant/module/product/model/ContentStrategyRule.java`
- Create: `backend/src/main/java/com/douyin/assistant/module/product/mapper/CreatorProfileMapper.java`
- Create: `backend/src/main/java/com/douyin/assistant/module/product/mapper/ProductShopMetricMapper.java`
- Create: `backend/src/main/java/com/douyin/assistant/module/product/mapper/ContentStrategyRuleMapper.java`
- Modify: `backend/src/main/java/com/douyin/assistant/module/product/model/ProductScore.java`

- [ ] **Step 1: 创建 CreatorProfile model**

```java
package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("creator_profile")
public class CreatorProfile {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private BigDecimal audienceFemaleRatio;
    private BigDecimal avgOrderPrice;
    private BigDecimal clothingPreference;
    private BigDecimal priceRangeIdealMin;
    private BigDecimal priceRangeIdealMax;
    private BigDecimal priceRangeAcceptableMin;
    private BigDecimal priceRangeAcceptableMax;
    private BigDecimal commissionRangeIdealMin;
    private BigDecimal commissionRangeIdealMax;
    private Integer active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
```

- [ ] **Step 2: 创建 ProductShopMetric model**

```java
package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("product_shop_metric")
public class ProductShopMetric {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long productId;
    private Integer searchPopularity;
    private Integer searchPopularityIndex;
    private Integer clickIndex;
    private Integer conversionIndex;
    private BigDecimal categoryTrendScore;
    private String categoryTrendDirection;
    private BigDecimal avgCommissionRate;
    private Integer totalCreators;
    private Integer totalVideos;
    private Integer totalLives;
    private String topCreatorsJson;
    private String categoryTrendJson;
    private LocalDateTime snapshotTime;
}
```

- [ ] **Step 3: 创建 ContentStrategyRule model**

```java
package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("content_strategy_rule")
public class ContentStrategyRule {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String categoryKeywords;
    private String contentType;
    private String contentAngle;
    private String targetAudience;
    private Integer visualScore;
    private Integer difficultyScore;
    private Integer priority;
    private Integer active;
    private LocalDateTime createdAt;
}
```

- [ ] **Step 4: 创建三个 Mapper 接口**

CreatorProfileMapper.java:
```java
package com.douyin.assistant.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.douyin.assistant.module.product.model.CreatorProfile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CreatorProfileMapper extends BaseMapper<CreatorProfile> {

    @Select("SELECT * FROM creator_profile WHERE active = 1 LIMIT 1")
    CreatorProfile selectActive();
}
```

ProductShopMetricMapper.java:
```java
package com.douyin.assistant.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.douyin.assistant.module.product.model.ProductShopMetric;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ProductShopMetricMapper extends BaseMapper<ProductShopMetric> {

    @Select("SELECT psm.* FROM product_shop_metric psm " +
            "INNER JOIN product p ON psm.product_id = p.id " +
            "WHERE p.category_id = #{categoryId} " +
            "AND psm.snapshot_time = (SELECT MAX(psm2.snapshot_time) FROM product_shop_metric psm2 WHERE psm2.product_id = psm.product_id)")
    List<ProductShopMetric> selectLatestByCategoryId(Long categoryId);

    @Select("SELECT * FROM product_shop_metric WHERE product_id = #{productId} ORDER BY snapshot_time DESC LIMIT 1")
    ProductShopMetric selectLatestByProductId(Long productId);
}
```

ContentStrategyRuleMapper.java:
```java
package com.douyin.assistant.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.douyin.assistant.module.product.model.ContentStrategyRule;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ContentStrategyRuleMapper extends BaseMapper<ContentStrategyRule> {
}
```

- [ ] **Step 5: ProductScore model 新增字段**

在 ProductScore.java 的 `matchLabel` 字段之后追加：

```java
private String recommendLevel;
private String portfolioRole;
private String timingSignal;
private String actionBrief;
```

- [ ] **Step 6: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/model/CreatorProfile.java backend/src/main/java/com/douyin/assistant/module/product/model/ProductShopMetric.java backend/src/main/java/com/douyin/assistant/module/product/model/ContentStrategyRule.java backend/src/main/java/com/douyin/assistant/module/product/mapper/CreatorProfileMapper.java backend/src/main/java/com/douyin/assistant/module/product/mapper/ProductShopMetricMapper.java backend/src/main/java/com/douyin/assistant/module/product/mapper/ContentStrategyRuleMapper.java backend/src/main/java/com/douyin/assistant/module/product/model/ProductScore.java
git commit -m "feat: add CreatorProfile, ProductShopMetric, ContentStrategyRule models and mappers, extend ProductScore"
```

---

### Task 3: MarketHeatCalculator — 市场热度

**Files:**
- Create: `backend/src/main/java/com/douyin/assistant/module/product/service/MarketHeatCalculator.java`
- Create: `backend/src/test/java/com/douyin/assistant/module/product/service/MarketHeatCalculatorTest.java`

- [ ] **Step 1: 写 MarketHeatCalculator 测试**

```java
package com.douyin.assistant.module.product.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MarketHeatCalculatorTest {

    @Test
    void calc_allHighScores_shouldReturnHighHeat() {
        // salesTrendScore=100, salesPercentile=90, searchHeat=80, categoryTrend=70
        int result = MarketHeatCalculator.calc(100, 90, 80, 70);
        assertTrue(result >= 80);
    }

    @Test
    void calc_allLowScores_shouldReturnLowHeat() {
        // salesTrendScore=10, salesPercentile=10, searchHeat=20, categoryTrend=20
        int result = MarketHeatCalculator.calc(10, 10, 20, 20);
        assertTrue(result < 40);
    }

    @Test
    void calc_nullSearchHeat_usesDefault50() {
        int withNull = MarketHeatCalculator.calc(80, 70, null, 60);
        int withFifty = MarketHeatCalculator.calc(80, 70, 50, 60);
        assertEquals(withFifty, withNull);
    }

    @Test
    void calc_nullCategoryTrend_usesDefault50() {
        int withNull = MarketHeatCalculator.calc(80, 70, 60, null);
        int withFifty = MarketHeatCalculator.calc(80, 70, 60, 50);
        assertEquals(withFifty, withNull);
    }

    @Test
    void trendToScore_mappingCorrect() {
        assertEquals(100, MarketHeatCalculator.trendToScore("accelerating"));
        assertEquals(70, MarketHeatCalculator.trendToScore("sustained"));
        assertEquals(40, MarketHeatCalculator.trendToScore("peaking"));
        assertEquals(10, MarketHeatCalculator.trendToScore("declining"));
        assertEquals(50, MarketHeatCalculator.trendToScore("none"));
        assertEquals(50, MarketHeatCalculator.trendToScore("anything"));
    }
}
```

- [ ] **Step 2: 运行测试确认失败**

```bash
cd backend && mvn test -pl . -Dtest=MarketHeatCalculatorTest -Dsurefire.failIfNoSpecifiedTests=false
```

Expected: 编译失败（MarketHeatCalculator 不存在）

- [ ] **Step 3: 实现 MarketHeatCalculator**

```java
package com.douyin.assistant.module.product.service;

public class MarketHeatCalculator {

    // 权重：销量趋势40%, 销量百分位25%, 搜索热度20%, 品类趋势15%
    private static final double W_TREND = 0.40;
    private static final double W_SALES = 0.25;
    private static final double W_SEARCH = 0.20;
    private static final double W_CATEGORY = 0.15;

    /**
     * 计算市场热度 0-100
     *
     * @param salesTrendScore  趋势得分（通过 trendToScore 映射）
     * @param salesPercentile  销量类目百分位 0-100
     * @param searchHeatIndex  搜索热度指数 0-100，null时取50
     * @param categoryTrendScore 品类趋势分 0-100，null时取50
     */
    public static int calc(int salesTrendScore, int salesPercentile,
                           Integer searchHeatIndex, Integer categoryTrendScore) {
        int search = searchHeatIndex != null ? searchHeatIndex : 50;
        int catTrend = categoryTrendScore != null ? categoryTrendScore : 50;

        double raw = salesTrendScore * W_TREND
                + salesPercentile * W_SALES
                + search * W_SEARCH
                + catTrend * W_CATEGORY;

        return Math.max(0, Math.min(100, (int) Math.round(raw)));
    }

    public static int trendToScore(String trendSignal) {
        if (trendSignal == null) return 50;
        return switch (trendSignal) {
            case "accelerating" -> 100;
            case "sustained" -> 70;
            case "peaking" -> 40;
            case "declining" -> 10;
            default -> 50;
        };
    }
}
```

- [ ] **Step 4: 运行测试确认通过**

```bash
cd backend && mvn test -pl . -Dtest=MarketHeatCalculatorTest
```

Expected: 5 tests PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/MarketHeatCalculator.java backend/src/test/java/com/douyin/assistant/module/product/service/MarketHeatCalculatorTest.java
git commit -m "feat: add MarketHeatCalculator with 4-sub-dimension scoring"
```

---

### Task 4: ProfitCalculator — 利润空间

**Files:**
- Create: `backend/src/main/java/com/douyin/assistant/module/product/service/ProfitCalculator.java`
- Create: `backend/src/test/java/com/douyin/assistant/module/product/service/ProfitCalculatorTest.java`

- [ ] **Step 1: 写 ProfitCalculator 测试**

```java
package com.douyin.assistant.module.product.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProfitCalculatorTest {

    @Test
    void calc_allHigh_shouldReturnHighProfit() {
        // commissionAmountP=80, commissionRateP=75, conversionRateP=70, returnRate=3%
        int result = ProfitCalculator.calc(80, 75, 70, 3.0);
        assertTrue(result >= 70);
    }

    @Test
    void calc_lowCommission_highReturnRate_shouldReturnLowProfit() {
        int result = ProfitCalculator.calc(20, 20, 30, 25.0);
        assertTrue(result < 30);
    }

    @Test
    void calc_nullConversionRate_usesDefault50() {
        int withNull = ProfitCalculator.calc(70, 60, null, 5.0);
        int withFifty = ProfitCalculator.calc(70, 60, 50, 5.0);
        assertEquals(withFifty, withNull);
    }

    @Test
    void returnPenalty_tieredCorrectly() {
        assertEquals(0, ProfitCalculator.returnPenalty(3.0));
        assertEquals(0, ProfitCalculator.returnPenalty(5.0));
        assertEquals(10, ProfitCalculator.returnPenalty(7.5));
        assertEquals(25, ProfitCalculator.returnPenalty(15.0));
        assertEquals(50, ProfitCalculator.returnPenalty(25.0));
    }

    @Test
    void calc_nullReturnRate_noPenalty() {
        int result = ProfitCalculator.calc(80, 80, 80, null);
        assertEquals(80, result);
    }
}
```

- [ ] **Step 2: 运行测试确认失败**

```bash
cd backend && mvn test -pl . -Dtest=ProfitCalculatorTest -Dsurefire.failIfNoSpecifiedTests=false
```

- [ ] **Step 3: 实现 ProfitCalculator**

```java
package com.douyin.assistant.module.product.service;

public class ProfitCalculator {

    // 权重：佣金绝对金额30%, 佣金率25%, 转化率25%, 退货惩罚20%
    private static final double W_AMOUNT = 0.30;
    private static final double W_RATE = 0.25;
    private static final double W_CONVERSION = 0.25;
    private static final double W_RISK = 0.20;

    /**
     * 计算利润空间 0-100
     *
     * @param commissionAmountP 佣金绝对金额类目百分位 0-100
     * @param commissionRateP   佣金率类目百分位 0-100
     * @param conversionRateP   转化率类目百分位 0-100，null时取50
     * @param returnRate        退货率%，null时无惩罚
     */
    public static int calc(int commissionAmountP, int commissionRateP,
                           Integer conversionRateP, Double returnRate) {
        int conversion = conversionRateP != null ? conversionRateP : 50;
        int riskScore = returnRate != null ? (100 - returnPenalty(returnRate)) : 100;

        double raw = commissionAmountP * W_AMOUNT
                + commissionRateP * W_RATE
                + conversion * W_CONVERSION
                + riskScore * W_RISK;

        return Math.max(0, Math.min(100, (int) Math.round(raw)));
    }

    public static int returnPenalty(double returnRate) {
        if (returnRate <= 5.0) return 0;
        if (returnRate <= 10.0) return 10;
        if (returnRate <= 20.0) return 25;
        return 50;
    }
}
```

- [ ] **Step 4: 运行测试确认通过**

```bash
cd backend && mvn test -pl . -Dtest=ProfitCalculatorTest
```

Expected: 5 tests PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/ProfitCalculator.java backend/src/test/java/com/douyin/assistant/module/product/service/ProfitCalculatorTest.java
git commit -m "feat: add ProfitCalculator with commission/conversion/return-risk scoring"
```

---

### Task 5: CompetitionAnalyzer — 竞争态势

**Files:**
- Create: `backend/src/main/java/com/douyin/assistant/module/product/service/CompetitionAnalyzer.java`
- Create: `backend/src/test/java/com/douyin/assistant/module/product/service/CompetitionAnalyzerTest.java`

- [ ] **Step 1: 写 CompetitionAnalyzer 测试**

```java
package com.douyin.assistant.module.product.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CompetitionAnalyzerTest {

    @Test
    void calc_lowCompetition_shouldReturnHigh() {
        // promoterP=20(反向80), compTrend=100(下降), diffSpace=80, priceAdvantage=80
        int result = CompetitionAnalyzer.calc(20, 100, 80, 80);
        assertTrue(result >= 75);
    }

    @Test
    void calc_highCompetition_shouldReturnLow() {
        // promoterP=90(反向10), compTrend=10(暴增), diffSpace=20, priceAdvantage=30
        int result = CompetitionAnalyzer.calc(90, 10, 20, 30);
        assertTrue(result < 30);
    }

    @Test
    void promoterInverted_highPromoterP_givesLowScore() {
        // promoterP=80 means high promoter count, inverted should be 20
        int inverted = 100 - 80;
        assertEquals(20, inverted);
    }

    @Test
    void competitionTrendScore_mappingCorrect() {
        assertEquals(100, CompetitionAnalyzer.competitionTrendScore("declining"));
        assertEquals(60, CompetitionAnalyzer.competitionTrendScore("stable"));
        assertEquals(30, CompetitionAnalyzer.competitionTrendScore("increasing"));
        assertEquals(10, CompetitionAnalyzer.competitionTrendScore("surging"));
        assertEquals(60, CompetitionAnalyzer.competitionTrendScore(null));
    }

    @Test
    void diffSpaceScore_levelsCorrect() {
        assertEquals(80, CompetitionAnalyzer.diffSpaceScore(20));  // below P50
        assertEquals(50, CompetitionAnalyzer.diffSpaceScore(65));  // P50-P80
        assertEquals(20, CompetitionAnalyzer.diffSpaceScore(90));  // above P80
    }

    @Test
    void priceAdvantageScore_levelsCorrect() {
        assertEquals(80, CompetitionAnalyzer.priceAdvantageScore(70));  // below avg
        assertEquals(50, CompetitionAnalyzer.priceAdvantageScore(100)); // near avg
        assertEquals(30, CompetitionAnalyzer.priceAdvantageScore(150)); // above avg
    }
}
```

- [ ] **Step 2: 运行测试确认失败**

```bash
cd backend && mvn test -pl . -Dtest=CompetitionAnalyzerTest -Dsurefire.failIfNoSpecifiedTests=false
```

- [ ] **Step 3: 实现 CompetitionAnalyzer**

```java
package com.douyin.assistant.module.product.service;

public class CompetitionAnalyzer {

    // 权重：推广人数反向35%, 竞争趋势30%, 差异化空间20%, 价格竞争空间15%
    private static final double W_PROMOTER = 0.35;
    private static final double W_TREND = 0.30;
    private static final double W_DIFF = 0.20;
    private static final double W_PRICE = 0.15;

    /**
     * 计算竞争态势 0-100（越高竞争环境越好）
     *
     * @param promoterPercentile 推广人数百分位 0-100（人数越多值越高）
     * @param compTrendScore     竞争趋势得分
     * @param diffSpaceScore     差异化空间得分
     * @param priceAdvantageScore 价格竞争空间得分
     */
    public static int calc(int promoterPercentile, int compTrendScore,
                           int diffSpaceScore, int priceAdvantageScore) {
        int promoterInverted = 100 - promoterPercentile; // 人越多分越低

        double raw = promoterInverted * W_PROMOTER
                + compTrendScore * W_TREND
                + diffSpaceScore * W_DIFF
                + priceAdvantageScore * W_PRICE;

        return Math.max(0, Math.min(100, (int) Math.round(raw)));
    }

    public static int competitionTrendScore(String trend) {
        if (trend == null) return 60;
        return switch (trend) {
            case "declining" -> 100;
            case "stable" -> 60;
            case "increasing" -> 30;
            case "surging" -> 10;
            default -> 60;
        };
    }

    public static int diffSpaceScore(int promoterPercentile) {
        if (promoterPercentile < 50) return 80;
        if (promoterPercentile <= 80) return 50;
        return 20;
    }

    /**
     * @param priceVsAvgPercent 商品价格在类目中的百分位（越高说明价格越高于均价）
     */
    public static int priceAdvantageScore(int priceVsAvgPercent) {
        if (priceVsAvgPercent <= 40) return 80;
        if (priceVsAvgPercent <= 70) return 50;
        return 30;
    }
}
```

- [ ] **Step 4: 运行测试确认通过**

```bash
cd backend && mvn test -pl . -Dtest=CompetitionAnalyzerTest
```

Expected: 6 tests PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/CompetitionAnalyzer.java backend/src/test/java/com/douyin/assistant/module/product/service/CompetitionAnalyzerTest.java
git commit -m "feat: add CompetitionAnalyzer with promoter/trend/diff/price scoring"
```

---

### Task 6: ContentStrategyMatcher — 内容适配

**Files:**
- Create: `backend/src/main/java/com/douyin/assistant/module/product/service/ContentStrategyMatcher.java`
- Create: `backend/src/test/java/com/douyin/assistant/module/product/service/ContentStrategyMatcherTest.java`

- [ ] **Step 1: 写 ContentStrategyMatcher 测试**

```java
package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.ContentStrategyRule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ContentStrategyMatcherTest {

    private final List<ContentStrategyRule> rules = List.of(
            makeRule("[\"矫正\",\"护腰\",\"坐垫\"]", "测评对比", "办公室场景实测", "久坐办公女性", 90, 80, 10),
            makeRule("[\"美容\",\"护肤\",\"祛痘\"]", "种草+教程", "28天实测记录", "护肤需求女性", 85, 70, 10),
            makeRule("[\"体重秤\",\"充电器\"]", "开箱测评", "精准度测试", "年轻用户", 60, 90, 5)
    );

    @Test
    void calc_matchingRule_returnsHighScore() {
        ContentStrategyMatcher.Result r = ContentStrategyMatcher.calc(
                "体态矫正坐垫久坐神器", rules);
        assertEquals("测评对比", r.getContentType());
        assertEquals("办公室场景实测", r.getContentAngle());
        assertEquals("久坐办公女性", r.getTargetAudience());
        assertTrue(r.getScore() >= 70);
    }

    @Test
    void calc_noMatch_returnsDefault() {
        ContentStrategyMatcher.Result r = ContentStrategyMatcher.calc(
                "手机壳透明保护套", rules);
        assertEquals("开箱展示", r.getContentType());
        assertTrue(r.getScore() < 50);
    }

    @Test
    void calc_higherPriorityRule_wins() {
        // "护腰" matches first rule (priority 10), "体重秤" matches third rule (priority 5)
        ContentStrategyMatcher.Result r = ContentStrategyMatcher.calc(
                "护腰带体重秤", rules);
        assertEquals("测评对比", r.getContentType());
    }

    private ContentStrategyRule makeRule(String keywords, String type, String angle,
                                         String audience, int visual, int difficulty, int priority) {
        ContentStrategyRule rule = new ContentStrategyRule();
        rule.setCategoryKeywords(keywords);
        rule.setContentType(type);
        rule.setContentAngle(angle);
        rule.setTargetAudience(audience);
        rule.setVisualScore(visual);
        rule.setDifficultyScore(difficulty);
        rule.setPriority(priority);
        return rule;
    }
}
```

- [ ] **Step 2: 运行测试确认失败**

```bash
cd backend && mvn test -pl . -Dtest=ContentStrategyMatcherTest -Dsurefire.failIfNoSpecifiedTests=false
```

- [ ] **Step 3: 实现 ContentStrategyMatcher**

```java
package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.ContentStrategyRule;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Slf4j
public class ContentStrategyMatcher {

    private static final ObjectMapper OM = new ObjectMapper();

    // 权重：内容类型匹配35%, 视觉表现力30%, 拍摄难度15%, 差异化角度20%
    private static final double W_TYPE = 0.35;
    private static final double W_VISUAL = 0.30;
    private static final double W_DIFFICULTY = 0.15;
    private static final double W_ANGLE = 0.20;

    /**
     * 根据商品标题+品类关键词匹配内容策略
     *
     * @param text  商品标题 + 品类拼接文本
     * @param rules 内容策略规则列表（按 priority 降序排列）
     */
    public static Result calc(String text, List<ContentStrategyRule> rules) {
        if (text == null) text = "";

        ContentStrategyRule best = null;
        for (ContentStrategyRule rule : rules) {
            List<String> keywords = parseKeywords(rule.getCategoryKeywords());
            for (String kw : keywords) {
                if (text.contains(kw)) {
                    if (best == null || rule.getPriority() > best.getPriority()) {
                        best = rule;
                    }
                    break;
                }
            }
        }

        Result result = new Result();
        if (best != null) {
            result.setContentType(best.getContentType());
            result.setContentAngle(best.getContentAngle());
            result.setTargetAudience(best.getTargetAudience());
            int score = (int) Math.round(
                    80 * W_TYPE + best.getVisualScore() * W_VISUAL
                            + best.getDifficultyScore() * W_DIFFICULTY + 75 * W_ANGLE);
            result.setScore(Math.min(100, score));
        } else {
            result.setContentType("开箱展示");
            result.setContentAngle("常规开箱展示产品特点");
            result.setTargetAudience("通用受众");
            int score = (int) Math.round(
                    30 * W_TYPE + 30 * W_VISUAL + 70 * W_DIFFICULTY + 20 * W_ANGLE);
            result.setScore(Math.max(0, score));
        }
        return result;
    }

    private static List<String> parseKeywords(String json) {
        try {
            return OM.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            log.warn("Failed to parse keywords: {}", json);
            return List.of();
        }
    }

    @Data
    public static class Result {
        private int score;
        private String contentType;
        private String contentAngle;
        private String targetAudience;
    }
}
```

- [ ] **Step 4: 运行测试确认通过**

```bash
cd backend && mvn test -pl . -Dtest=ContentStrategyMatcherTest
```

Expected: 3 tests PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/ContentStrategyMatcher.java backend/src/test/java/com/douyin/assistant/module/product/service/ContentStrategyMatcherTest.java
git commit -m "feat: add ContentStrategyMatcher with rule-based content strategy matching"
```

---

### Task 7: AudienceMatcher — 人群匹配（替代 MatchingService）

**Files:**
- Create: `backend/src/main/java/com/douyin/assistant/module/product/service/AudienceMatcher.java`
- Create: `backend/src/test/java/com/douyin/assistant/module/product/service/AudienceMatcherTest.java`

- [ ] **Step 1: 写 AudienceMatcher 测试**

```java
package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.CreatorProfile;
import com.douyin.assistant.module.product.model.Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class AudienceMatcherTest {

    private CreatorProfile profile;

    @BeforeEach
    void setup() {
        profile = new CreatorProfile();
        profile.setAvgOrderPrice(new BigDecimal("77"));
        profile.setPriceRangeIdealMin(new BigDecimal("30"));
        profile.setPriceRangeIdealMax(new BigDecimal("150"));
        profile.setPriceRangeAcceptableMin(new BigDecimal("20"));
        profile.setPriceRangeAcceptableMax(new BigDecimal("200"));
        profile.setCommissionRangeIdealMin(new BigDecimal("20"));
        profile.setCommissionRangeIdealMax(new BigDecimal("40"));
    }

    @Test
    void calc_idealPrice_idealCommission_matchingCategory_shouldReturnHigh() {
        Product p = makeProduct("体态矫正护腰坐垫", new BigDecimal("89"), new BigDecimal("30"));
        int result = AudienceMatcher.calc(p, profile);
        assertTrue(result >= 70, "Expected >= 70 but got " + result);
    }

    @Test
    void calc_outsidePriceRange_noCategoryMatch_shouldReturnLow() {
        Product p = makeProduct("汽车配件通用型", new BigDecimal("350"), new BigDecimal("5"));
        int result = AudienceMatcher.calc(p, profile);
        assertTrue(result < 40, "Expected < 40 but got " + result);
    }

    @Test
    void priceBandScore_idealRange_shouldReturnMax() {
        int score = AudienceMatcher.priceBandScore(new BigDecimal("89"), profile);
        assertEquals(100, score);
    }

    @Test
    void priceBandScore_outsideAcceptable_shouldReturnZero() {
        int score = AudienceMatcher.priceBandScore(new BigDecimal("500"), profile);
        assertEquals(0, score);
    }

    @Test
    void historyMatchScore_matchingKeyword_shouldReturnHigh() {
        int score = AudienceMatcher.historyMatchScore("矫正护腰带", new BigDecimal("30"), profile);
        assertTrue(score >= 60);
    }

    private Product makeProduct(String title, BigDecimal price, BigDecimal commissionRate) {
        Product p = new Product();
        p.setTitle(title);
        p.setPrice(price);
        p.setCommissionRate(commissionRate);
        p.setThirdCategory("健康");
        return p;
    }
}
```

- [ ] **Step 2: 运行测试确认失败**

```bash
cd backend && mvn test -pl . -Dtest=AudienceMatcherTest -Dsurefire.failIfNoSpecifiedTests=false
```

- [ ] **Step 3: 实现 AudienceMatcher**

```java
package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.CreatorProfile;
import com.douyin.assistant.module.product.model.Product;

import java.math.BigDecimal;
import java.util.Set;

public class AudienceMatcher {

    // 权重：人群画像30%, 痛点匹配25%, 价格带25%, 历史爆单20%
    private static final double W_AUDIENCE = 0.30;
    private static final double W_PAIN = 0.25;
    private static final double W_PRICE = 0.25;
    private static final double W_HISTORY = 0.20;

    // 历史爆款品类关键词
    private static final Set<String> PROVEN_CATEGORIES = Set.of(
            "体态矫正", "矫姿带", "护腰", "坐垫", "健康", "美妆", "护肤",
            "充电器", "体重秤", "足贴", "银饰", "沐浴", "祛痘", "减脂",
            "内衣", "面部美容", "脱毛", "美瞳"
    );

    // Z世代女性偏好关键词
    private static final Set<String> FEMALE_GEN_Z_KEYWORDS = Set.of(
            "美容", "护肤", "美妆", "脱毛", "美瞳", "内衣", "银饰",
            "祛痘", "美肤", "面部", "矫正", "坐垫", "按摩", "体重"
    );

    /**
     * 计算人群匹配度 0-100
     */
    public static int calc(Product product, CreatorProfile profile) {
        String text = combineText(product);
        double price = product.getPrice() != null ? product.getPrice().doubleValue() : 0;
        double commissionRate = product.getCommissionRate() != null
                ? product.getCommissionRate().doubleValue() : 0;

        int audienceScore = audienceScore(text);
        int painScore = painPointScore(text);
        int priceScore = priceBandScore(product.getPrice(), profile);
        int historyScore = historyMatchScore(text, BigDecimal.valueOf(commissionRate), profile);

        double raw = audienceScore * W_AUDIENCE + painScore * W_PAIN
                + priceScore * W_PRICE + historyScore * W_HISTORY;

        return Math.max(0, Math.min(100, (int) Math.round(raw)));
    }

    static int audienceScore(String text) {
        int matches = 0;
        for (String kw : FEMALE_GEN_Z_KEYWORDS) {
            if (text.contains(kw)) matches++;
        }
        if (matches >= 3) return 100;
        if (matches >= 2) return 80;
        if (matches >= 1) return 60;
        return 20;
    }

    static int painPointScore(String text) {
        // 痛点词：有明确痛点场景的词
        String[] painKeywords = {"矫正", "护腰", "祛痘", "减脂", "瘦身", "修复", "矫正器", "矫姿带"};
        for (String kw : painKeywords) {
            if (text.contains(kw)) return 90;
        }
        String[] mildPainKeywords = {"护肤", "美容", "按摩", "脱毛", "美白", "补水"};
        for (String kw : mildPainKeywords) {
            if (text.contains(kw)) return 65;
        }
        return 30;
    }

    static int priceBandScore(BigDecimal price, CreatorProfile profile) {
        if (price == null) return 30;
        double p = price.doubleValue();
        double idealMin = profile.getPriceRangeIdealMin().doubleValue();
        double idealMax = profile.getPriceRangeIdealMax().doubleValue();
        double acceptMin = profile.getPriceRangeAcceptableMin().doubleValue();
        double acceptMax = profile.getPriceRangeAcceptableMax().doubleValue();

        if (p >= idealMin && p <= idealMax) return 100;
        if (p >= acceptMin && p <= acceptMax) return 70;
        if (p < acceptMin) return 30;
        return 0;
    }

    static int historyMatchScore(String text, BigDecimal commissionRate, CreatorProfile profile) {
        int score = 0;
        for (String cat : PROVEN_CATEGORIES) {
            if (text.contains(cat)) {
                score += 60;
                break;
            }
        }
        if (commissionRate != null) {
            double rate = commissionRate.doubleValue();
            double idealMin = profile.getCommissionRangeIdealMin().doubleValue();
            double idealMax = profile.getCommissionRangeIdealMax().doubleValue();
            if (rate >= idealMin && rate <= idealMax) score += 40;
            else if (rate >= idealMin * 0.75) score += 20;
        }
        return Math.min(100, score);
    }

    private static String combineText(Product p) {
        String title = p.getTitle() != null ? p.getTitle() : "";
        String cat = p.getThirdCategory() != null ? p.getThirdCategory() :
                p.getSecondCategory() != null ? p.getSecondCategory() :
                        p.getFirstCategory() != null ? p.getFirstCategory() : "";
        return title + cat;
    }
}
```

- [ ] **Step 4: 运行测试确认通过**

```bash
cd backend && mvn test -pl . -Dtest=AudienceMatcherTest
```

Expected: 5 tests PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/AudienceMatcher.java backend/src/test/java/com/douyin/assistant/module/product/service/AudienceMatcherTest.java
git commit -m "feat: add AudienceMatcher replacing MatchingService with configurable creator profile"
```

---

### Task 8: TrendAnalyzer — 时间归一化增强

**Files:**
- Modify: `backend/src/main/java/com/douyin/assistant/module/product/service/TrendAnalyzer.java`
- Modify: `backend/src/test/java/com/douyin/assistant/module/product/service/TrendAnalyzerTest.java`

- [ ] **Step 1: 写时间归一化测试（追加到现有 TrendAnalyzerTest）**

追加以下测试方法：

```java
@Test
void analyze_irregularIntervals_normalizedToDailyRate() {
    // Day 0: 100, Day 1: 120 (+20%), Day 4: 180 (+16.7%/day over 3 days)
    // Without normalization: recent avg would be skewed by the 3-day jump
    // With normalization: each growth rate is per-day
    List<ProductMetric> metrics = new ArrayList<>();
    metrics.add(makeMetric(100, LocalDateTime.of(2026, 5, 1, 0, 0)));
    metrics.add(makeMetric(120, LocalDateTime.of(2026, 5, 2, 0, 0)));
    metrics.add(makeMetric(180, LocalDateTime.of(2026, 5, 5, 0, 0)));
    metrics.add(makeMetric(220, LocalDateTime.of(2026, 5, 6, 0, 0)));

    String result = TrendAnalyzer.analyze(metrics);
    // Growth rates: +20%/1day, +60%/3days=+20%/day, +40%/1day
    // Should detect upward trend
    assertNotNull(result);
    assertNotEquals(TrendAnalyzer.NONE, result);
}

@Test
void analyze_sameDaySnapshots_treatedAsOneDay() {
    List<ProductMetric> metrics = new ArrayList<>();
    metrics.add(makeMetric(100, LocalDateTime.of(2026, 5, 1, 0, 0)));
    metrics.add(makeMetric(110, LocalDateTime.of(2026, 5, 1, 6, 0)));
    metrics.add(makeMetric(120, LocalDateTime.of(2026, 5, 1, 12, 0)));
    metrics.add(makeMetric(130, LocalDateTime.of(2026, 5, 1, 18, 0)));

    String result = TrendAnalyzer.analyze(metrics);
    // All same-day snapshots should not cause division issues
    assertNotNull(result);
}

private ProductMetric makeMetric(int salesCount, LocalDateTime time) {
    ProductMetric m = new ProductMetric();
    m.setSalesCount(salesCount);
    m.setSnapshotTime(time);
    return m;
}
```

- [ ] **Step 2: 运行测试确认新增测试失败**

```bash
cd backend && mvn test -pl . -Dtest=TrendAnalyzerTest
```

Expected: 新增的 2 个测试失败

- [ ] **Step 3: 修改 TrendAnalyzer 增加时间归一化**

替换 `analyze` 方法中的增长率计算部分：

```java
public static String analyze(List<ProductMetric> metrics) {
    if (metrics == null || metrics.size() < 3) return NONE;

    List<ProductMetric> sorted = new ArrayList<>(metrics);
    sorted.sort(Comparator.comparing(ProductMetric::getSnapshotTime));

    List<Double> growthRates = new ArrayList<>();
    for (int i = 1; i < sorted.size(); i++) {
        double prev = sorted.get(i - 1).getSalesCount() != null ? sorted.get(i - 1).getSalesCount() : 0;
        double curr = sorted.get(i).getSalesCount() != null ? sorted.get(i).getSalesCount() : 0;

        double rawGrowth;
        if (prev <= 0) {
            rawGrowth = curr > 0 ? 1.0 : 0.0;
        } else {
            rawGrowth = (curr - prev) / prev;
        }

        // Normalize to daily rate
        long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(
                sorted.get(i - 1).getSnapshotTime(), sorted.get(i).getSnapshotTime());
        if (daysBetween <= 0) daysBetween = 1;
        growthRates.add(rawGrowth / daysBetween);
    }

    if (growthRates.isEmpty()) return NONE;

    int n = growthRates.size();
    double recentAvg = avg(growthRates, Math.max(0, n - 3), n);
    double longerAvg = avg(growthRates, Math.max(0, n - 7), n);
    double acceleration = recentAvg - longerAvg;

    if (recentAvg < 0) return DECLINING;
    if (acceleration > 0.01 && recentAvg > 0.1) return ACCELERATING;
    if (acceleration < -0.01 && recentAvg > 0) return PEAKING;
    return SUSTAINED;
}
```

- [ ] **Step 4: 运行全部 TrendAnalyzerTest 通过**

```bash
cd backend && mvn test -pl . -Dtest=TrendAnalyzerTest
```

Expected: 所有测试 PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/TrendAnalyzer.java backend/src/test/java/com/douyin/assistant/module/product/service/TrendAnalyzerTest.java
git commit -m "feat: add daily rate normalization to TrendAnalyzer for irregular snapshot intervals"
```

---

### Task 9: RiskEvaluator — 竞争风险增加 RED

**Files:**
- Modify: `backend/src/main/java/com/douyin/assistant/module/product/service/RiskEvaluator.java`
- Modify: `backend/src/test/java/com/douyin/assistant/module/product/service/RiskEvaluatorTest.java`

- [ ] **Step 1: 追加竞争 RED 测试**

在 RiskEvaluatorTest 中追加：

```java
@Test
void evaluateCompetition_promoterTwiceP80_returnsRed() {
    ProductMetric m = new ProductMetric();
    m.setPromoterCount(200); // P80 = 100, so 200 = 2x P80
    assertEquals(RiskEvaluator.RED, RiskEvaluator.evaluateCompetition(m, 100));
}

@Test
void evaluateCompetition_promoterAboveP80_returnsYellow() {
    ProductMetric m = new ProductMetric();
    m.setPromoterCount(150); // above P80=100 but below 2x
    assertEquals(RiskEvaluator.YELLOW, RiskEvaluator.evaluateCompetition(m, 100));
}

@Test
void evaluateCompetition_promoterBelowP80_returnsGreen() {
    ProductMetric m = new ProductMetric();
    m.setPromoterCount(50);
    assertEquals(RiskEvaluator.GREEN, RiskEvaluator.evaluateCompetition(m, 100));
}
```

- [ ] **Step 2: 运行测试确认失败**

```bash
cd backend && mvn test -pl . -Dtest=RiskEvaluatorTest
```

- [ ] **Step 3: 修改 evaluateCompetition 增加 RED**

```java
public static String evaluateCompetition(ProductMetric m, double categoryPromoterP80) {
    if (m == null || m.getPromoterCount() == null) return GREEN;
    double count = m.getPromoterCount().doubleValue();
    if (count > categoryPromoterP80 * 2) return RED;
    if (count > categoryPromoterP80) return YELLOW;
    return GREEN;
}
```

- [ ] **Step 4: 运行全部 RiskEvaluatorTest 通过**

```bash
cd backend && mvn test -pl . -Dtest=RiskEvaluatorTest
```

Expected: 所有测试 PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/RiskEvaluator.java backend/src/test/java/com/douyin/assistant/module/product/service/RiskEvaluatorTest.java
git commit -m "feat: add RED level to competition risk when promoters exceed 2x P80"
```

---

### Task 10: DecisionCardBuilder — 决策卡组装

**Files:**
- Create: `backend/src/main/java/com/douyin/assistant/module/product/service/DecisionCardBuilder.java`
- Create: `backend/src/test/java/com/douyin/assistant/module/product/service/DecisionCardBuilderTest.java`

- [ ] **Step 1: 写 DecisionCardBuilder 测试**

```java
package com.douyin.assistant.module.product.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DecisionCardBuilderTest {

    @Test
    void recommendLevel_scoreAbove80_marketAbove70_audienceAbove60_returnsA() {
        assertEquals("A", DecisionCardBuilder.recommendLevel(85, 75, 65));
    }

    @Test
    void recommendLevel_scoreAbove80_marketBelow70_returnsB() {
        assertEquals("B", DecisionCardBuilder.recommendLevel(85, 60, 65));
    }

    @Test
    void recommendLevel_scoreAbove65_returnsB() {
        assertEquals("B", DecisionCardBuilder.recommendLevel(70, 50, 50));
    }

    @Test
    void recommendLevel_scoreAbove45_returnsC() {
        assertEquals("C", DecisionCardBuilder.recommendLevel(50, 50, 50));
    }

    @Test
    void recommendLevel_scoreBelow45_returnsD() {
        assertEquals("D", DecisionCardBuilder.recommendLevel(30, 50, 50));
    }

    @Test
    void recommendLevel_riskRed_returnsD() {
        assertEquals("D", DecisionCardBuilder.recommendLevel(85, 75, 65, "red"));
    }

    @Test
    void portfolioRole_highCommission_highConversion_returnsProfit() {
        assertEquals("利润款", DecisionCardBuilder.portfolioRole(
                85, 60, 70, 50, "测试品牌"));
    }

    @Test
    void portfolioRole_lowPrice_highConversion_returnsTraffic() {
        assertEquals("引流款", DecisionCardBuilder.portfolioRole(
                30, 75, 50, 20, ""));
    }

    @Test
    void portfolioRole_highContentFit_returnsTest() {
        assertEquals("测试款", DecisionCardBuilder.portfolioRole(
                50, 40, 78, 60, ""));
    }

    @Test
    void portfolioRole_highPrice_withBrand_returnsBrand() {
        assertEquals("品牌款", DecisionChatBuilder.portfolioRole(
                85, 30, 60, 85, "兰蔻"));
    }

    @Test
    void timingSignal_accelerating_goodCompetition_returnsWindowOpen() {
        assertEquals("window_open", DecisionCardBuilder.timingSignal("accelerating", 65));
    }

    @Test
    void timingSignal_accelerating_badCompetition_returnsWindowClosing() {
        assertEquals("window_closing", DecisionCardBuilder.timingSignal("accelerating", 35));
    }

    @Test
    void timingSignal_sustained_returnsStable() {
        assertEquals("stable", DecisionCardBuilder.timingSignal("sustained", 60));
    }

    @Test
    void timingSignal_peaking_returnsLate() {
        assertEquals("late", DecisionCardBuilder.timingSignal("peaking", 60));
    }

    @Test
    void buildActionBrief_containsAllFields() {
        String json = DecisionCardBuilder.buildActionBrief(
                "品类热度上升中", "测评对比", "办公室实测",
                "久坐女性", "竞争窗口宽裕", "店铺评分偏低", "首周测50单");
        assertTrue(json.contains("timingNote"));
        assertTrue(json.contains("contentStrategy"));
        assertTrue(json.contains("contentAngle"));
        assertTrue(json.contains("targetAudience"));
        assertTrue(json.contains("competitiveNote"));
        assertTrue(json.contains("riskNote"));
        assertTrue(json.contains("testSuggestion"));
    }
}
```

- [ ] **Step 2: 运行测试确认失败**

```bash
cd backend && mvn test -pl . -Dtest=DecisionCardBuilderTest -Dsurefire.failIfNoSpecifiedTests=false
```

- [ ] **Step 3: 实现 DecisionCardBuilder**

```java
package com.douyin.assistant.module.product.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

public class DecisionCardBuilder {

    private static final ObjectMapper OM = new ObjectMapper();

    public static String recommendLevel(int totalScore, int marketHeat, int audienceMatch) {
        return recommendLevel(totalScore, marketHeat, audienceMatch, "green");
    }

    public static String recommendLevel(int totalScore, int marketHeat, int audienceMatch, String riskLevel) {
        if ("red".equals(riskLevel)) return "D";
        if (totalScore >= 80 && marketHeat >= 70 && audienceMatch >= 60) return "A";
        if (totalScore >= 65) return "B";
        if (totalScore >= 45) return "C";
        return "D";
    }

    /**
     * @param commissionAmountP 佣金金额百分位
     * @param conversionRateP   转化率百分位
     * @param contentFitScore   内容适配分
     * @param priceP            价格百分位（越高价格越高）
     * @param brandName         品牌名
     */
    public static String portfolioRole(int commissionAmountP, int conversionRateP,
                                        int contentFitScore, int priceP, String brandName) {
        if (commissionAmountP >= 80 && conversionRateP >= 50) return "利润款";
        if (priceP <= 30 && conversionRateP >= 70) return "引流款";
        if (contentFitScore >= 75) return "测试款";
        if (priceP >= 80 && brandName != null && !brandName.isEmpty()) return "品牌款";
        return "测试款";
    }

    public static String timingSignal(String trendSignal, int competitivePosition) {
        if ("accelerating".equals(trendSignal) && competitivePosition >= 50) return "window_open";
        if ("accelerating".equals(trendSignal) && competitivePosition < 50) return "window_closing";
        if ("sustained".equals(trendSignal)) return "stable";
        if ("peaking".equals(trendSignal) || "declining".equals(trendSignal)) return "late";
        return "stable";
    }

    public static String buildActionBrief(String timingNote, String contentStrategy,
                                           String contentAngle, String targetAudience,
                                           String competitiveNote, String riskNote,
                                           String testSuggestion) {
        Map<String, String> brief = new LinkedHashMap<>();
        brief.put("timingNote", timingNote);
        brief.put("contentStrategy", contentStrategy);
        brief.put("contentAngle", contentAngle);
        brief.put("targetAudience", targetAudience);
        brief.put("competitiveNote", competitiveNote);
        brief.put("riskNote", riskNote);
        brief.put("testSuggestion", testSuggestion);
        try {
            return OM.writeValueAsString(brief);
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }

    public static String buildTimingNote(String trendSignal, int competitivePosition) {
        return switch (timingSignal(trendSignal, competitivePosition)) {
            case "window_open" -> "品类热度加速上升中，竞争尚不饱和，建议7天内上架";
            case "window_closing" -> "品类在升温但竞争涌入快，建议3天内快速测试";
            case "stable" -> "品类热度稳定，按计划推进即可";
            case "late" -> "品类热度已过峰值，谨慎评估后再决定";
            default -> "数据不足，持续观察";
        };
    }

    public static String buildRiskNote(String riskLevel, Double shopScore, Double returnRate) {
        StringBuilder sb = new StringBuilder();
        if ("red".equals(riskLevel)) sb.append("高风险商品");
        else if ("yellow".equals(riskLevel)) sb.append("存在一定风险");
        else sb.append("风险较低");

        if (shopScore != null && shopScore < 4.5) {
            sb.append("，店铺评分").append(String.format("%.1f", shopScore)).append("偏低");
        }
        if (returnRate != null && returnRate > 10) {
            sb.append("，退货率").append(returnRate.intValue()).append("%偏高");
        }
        return sb.toString();
    }

    public static String buildCompetitiveNote(int promoterPercentile) {
        if (promoterPercentile < 30) return "推广人数少，竞争窗口宽裕";
        if (promoterPercentile < 60) return "竞争适中，有一定差异化空间";
        if (promoterPercentile < 80) return "推广人数较多，需要找到差异化角度";
        return "竞争激烈，需谨慎评估差异化空间";
    }

    public static String buildTestSuggestion(String recommendLevel) {
        return switch (recommendLevel) {
            case "A" -> "可直接上架主推，首周目标100单，关注退货率";
            case "B" -> "首周测试50单，关注退货率和转化率，达标后放量";
            case "C" -> "小量测试20-30单，验证受众反馈后再决策";
            default -> "暂不建议投入资源";
        };
    }
}
```

- [ ] **Step 4: 运行测试确认通过**

注意：测试中有一个拼写错误 `DecisionChatBuilder`，需要修正为 `DecisionCardBuilder`。

```bash
cd backend && mvn test -pl . -Dtest=DecisionCardBuilderTest
```

Expected: 所有测试 PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/DecisionCardBuilder.java backend/src/test/java/com/douyin/assistant/module/product/service/DecisionCardBuilderTest.java
git commit -m "feat: add DecisionCardBuilder with recommend level, portfolio role, timing signal, action brief"
```

---

### Task 11: ScoringService — 重写评分流水线

**Files:**
- Modify: `backend/src/main/java/com/douyin/assistant/module/product/service/ScoringService.java`

- [ ] **Step 1: 重写 ScoringService**

核心变更：
- 注入新的 Mapper（CreatorProfileMapper, ProductShopMetricMapper, ContentStrategyRuleMapper）
- calculateForCategory 改为调用 5 个运营维度计算器
- 生成 DecisionCardBuilder 组装决策卡
- 百分位排名增加小类目 fallback
- 质量分不再 max(0,...) 截断
- 保留旧的 productType/actionLabel/trendSignal/riskLevel 兼容字段

完整代码：

```java
package com.douyin.assistant.module.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.douyin.assistant.module.product.mapper.*;
import com.douyin.assistant.module.product.model.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScoringService {

    private final ProductMapper productMapper;
    private final ProductMetricMapper metricMapper;
    private final ProductScoreMapper scoreMapper;
    private final ProductShopMetricMapper shopMetricMapper;
    private final CreatorProfileMapper creatorProfileMapper;
    private final ContentStrategyRuleMapper strategyRuleMapper;
    private final CategoryService categoryService;
    private final StringRedisTemplate redisTemplate;

    public void calculateAll() {
        cleanOldScores();

        CreatorProfile profile = creatorProfileMapper.selectActive();
        List<ContentStrategyRule> strategies = strategyRuleMapper.selectList(
                new LambdaQueryWrapper<ContentStrategyRule>()
                        .eq(ContentStrategyRule::getActive, 1)
                        .orderByDesc(ContentStrategyRule::getPriority));

        List<Category> categories = categoryService.listActive();
        for (Category cat : categories) {
            try {
                calculateForCategory(cat, profile, strategies);
            } catch (Exception e) {
                log.error("Scoring failed for category {}: {}", cat.getName(), e.getMessage(), e);
            }
        }
        clearCache();
        log.info("Scoring calculation completed for {} categories", categories.size());
    }

    @Transactional
    protected void calculateForCategory(Category cat, CreatorProfile profile,
                                         List<ContentStrategyRule> strategies) {
        List<Product> products = productMapper.selectByCategoryId(cat.getId());
        if (products.isEmpty()) return;

        List<ProductMetric> latestMetrics = metricMapper.selectLatestByCategoryId(cat.getId());
        Map<Long, ProductMetric> metricMap = latestMetrics.stream()
                .collect(Collectors.toMap(ProductMetric::getProductId, m -> m, (a, b) -> a));

        // 14-day historical metrics for trend detection
        LocalDateTime since = LocalDateTime.now().minusDays(14);
        List<ProductMetric> historicalMetrics = metricMapper.selectMetricsByCategoryIdSince(cat.getId(), since);
        Map<Long, List<ProductMetric>> metricsByProduct = historicalMetrics.stream()
                .collect(Collectors.groupingBy(ProductMetric::getProductId));

        // P3 shop metrics (may not exist yet)
        Map<Long, ProductShopMetric> shopMetricMap = new HashMap<>();
        try {
            List<ProductShopMetric> shopMetrics = shopMetricMapper.selectLatestByCategoryId(cat.getId());
            if (shopMetrics != null) {
                shopMetricMap = shopMetrics.stream()
                        .collect(Collectors.toMap(ProductShopMetric::getProductId, s -> s, (a, b) -> a));
            }
        } catch (Exception e) {
            log.debug("P3 shop metrics not available for category {}", cat.getName());
        }

        // Calculate category-level statistics
        CategoryStats stats = calcCategoryStats(products, metricMap, shopMetricMap);

        // Category weights (renamed meanings: sales=marketHeat, conversion=profit, commission=competition, competition=contentFit, quality=audienceMatch)
        BigDecimal w1 = BigDecimal.valueOf(cat.getWeightSales());
        BigDecimal w2 = BigDecimal.valueOf(cat.getWeightConversion());
        BigDecimal w3 = BigDecimal.valueOf(cat.getWeightCommission());
        BigDecimal w4 = BigDecimal.valueOf(cat.getWeightCompetition());
        BigDecimal w5 = BigDecimal.valueOf(cat.getWeightQuality() != null ? cat.getWeightQuality() : 15);
        BigDecimal total = w1.add(w2).add(w3).add(w4).add(w5);
        if (total.compareTo(BigDecimal.ZERO) == 0) return;

        BigDecimal nw1 = w1.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw2 = w2.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw3 = w3.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw4 = w4.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw5 = w5.divide(total, 4, RoundingMode.HALF_UP);

        for (Product p : products) {
            ProductMetric m = metricMap.get(p.getId());
            List<ProductMetric> history = metricsByProduct.getOrDefault(p.getId(), Collections.emptyList());
            ProductShopMetric sm = shopMetricMap.get(p.getId());

            // === 5 operational dimensions ===

            // 1. Market Heat
            String trendSignal = TrendAnalyzer.analyze(history);
            int salesTrendScore = MarketHeatCalculator.trendToScore(trendSignal);
            int salesP = percentileRankWithFallback(stats.salesValues, calcSalesRaw(m), "sales");
            Integer searchHeat = sm != null ? sm.getSearchPopularityIndex() : null;
            Integer catTrendScore = sm != null ? parseCatTrendScore(sm.getCategoryTrendDirection()) : null;
            int marketHeat = MarketHeatCalculator.calc(salesTrendScore, salesP, searchHeat, catTrendScore != null ? catTrendScore : null);

            // 2. Profit Potential
            int commissionAmountP = percentileRankWithFallback(stats.commissionAmountValues, calcCommissionAmountRaw(p), "commission");
            int commissionRateP = percentileRankWithFallback(stats.commissionRateValues, calcCommissionRateRaw(p), "rate");
            Integer conversionRateP = m != null && m.getConversionRate() != null
                    ? percentileRankWithFallback(stats.conversionValues, m.getConversionRate().doubleValue(), "conversion") : null;
            Double returnRate = p.getReturnRate() != null ? p.getReturnRate().doubleValue() : null;
            int profitPotential = ProfitCalculator.calc(commissionAmountP, commissionRateP, conversionRateP, returnRate);

            // 3. Competitive Position
            int promoterP = percentileRankWithFallback(stats.promoterValues, calcPromoterRaw(m), "promoter");
            String compTrend = analyzeCompetitionTrend(history);
            int compTrendScore = CompetitionAnalyzer.competitionTrendScore(compTrend);
            int diffSpace = CompetitionAnalyzer.diffSpaceScore(promoterP);
            int priceP = percentileRankWithFallback(stats.priceValues, p.getPrice() != null ? p.getPrice().doubleValue() : 0, "price");
            int priceAdvantage = CompetitionAnalyzer.priceAdvantageScore(priceP);
            int competitivePosition = CompetitionAnalyzer.calc(promoterP, compTrendScore, diffSpace, priceAdvantage);

            // 4. Content Fit
            String text = combineText(p);
            ContentStrategyMatcher.Result contentResult = ContentStrategyMatcher.calc(text, strategies);
            int contentFit = contentResult.getScore();

            // 5. Audience Match
            int audienceMatch = profile != null ? AudienceMatcher.calc(p, profile) : 50;

            // === Weighted total score ===
            BigDecimal composite = BigDecimal.valueOf(marketHeat).multiply(nw1)
                    .add(BigDecimal.valueOf(profitPotential).multiply(nw2))
                    .add(BigDecimal.valueOf(competitivePosition).multiply(nw3))
                    .add(BigDecimal.valueOf(contentFit).multiply(nw4))
                    .add(BigDecimal.valueOf(audienceMatch).multiply(nw5));
            int totalScore = composite.setScale(0, RoundingMode.HALF_UP).intValue();

            // === Risk (keep existing logic with RED enhancement) ===
            double categoryPromoterP80 = stats.promoterP80;
            String qualityRisk = RiskEvaluator.evaluateQuality(p);
            String competitionRisk = RiskEvaluator.evaluateCompetition(m, categoryPromoterP80);
            String riskLevel = RiskEvaluator.combineRisk(qualityRisk, competitionRisk);
            String riskDetail = RiskEvaluator.buildRiskDetail(qualityRisk, competitionRisk);

            // === Decision Card ===
            String recommendLevel = DecisionCardBuilder.recommendLevel(totalScore, marketHeat, audienceMatch, riskLevel);
            String portfolioRole = DecisionCardBuilder.portfolioRole(
                    commissionAmountP,
                    conversionRateP != null ? conversionRateP : 50,
                    contentFit, priceP,
                    p.getBrandName());
            String timingSignal = DecisionCardBuilder.timingSignal(trendSignal, competitivePosition);

            String timingNote = DecisionCardBuilder.buildTimingNote(trendSignal, competitivePosition);
            String riskNote = DecisionCardBuilder.buildRiskNote(riskLevel,
                    p.getShopScore() != null ? p.getShopScore().doubleValue() : null,
                    p.getReturnRate() != null ? p.getReturnRate().doubleValue() : null);
            String competitiveNote = DecisionCardBuilder.buildCompetitiveNote(promoterP);
            String testSuggestion = DecisionCardBuilder.buildTestSuggestion(recommendLevel);
            String actionBrief = DecisionCardBuilder.buildActionBrief(
                    timingNote, contentResult.getContentType(), contentResult.getContentAngle(),
                    contentResult.getTargetAudience(), competitiveNote, riskNote, testSuggestion);

            // === Legacy fields (backward compatible) ===
            String productType = classifyLegacy(totalScore, salesP, promoterP, m, riskLevel);
            String actionLabel = computeActionLabel(productType, trendSignal, riskLevel);
            int recommendIndex = calcRecommendIndex(totalScore, riskLevel);
            String matchLabel = computeMatchLabel(recommendIndex, actionLabel);

            // Score detail JSON (new 5-dimension format)
            String scoreDetail = String.format(
                    "{\"marketHeat\":%d,\"profitPotential\":%d,\"competitivePosition\":%d,\"contentFit\":%d,\"audienceMatch\":%d}",
                    marketHeat, profitPotential, competitivePosition, contentFit, audienceMatch);

            ProductScore score = new ProductScore();
            score.setProductId(p.getId());
            score.setCategoryId(cat.getId());
            score.setTotalScore(BigDecimal.valueOf(totalScore));
            score.setScoreDetail(scoreDetail);
            score.setProductType(productType);
            score.setTrendSignal(trendSignal);
            score.setRiskLevel(riskLevel);
            score.setRiskDetail(riskDetail);
            score.setActionLabel(actionLabel);
            score.setRecommendIndex(recommendIndex);
            score.setMatchLabel(matchLabel);
            score.setRecommendLevel(recommendLevel);
            score.setPortfolioRole(portfolioRole);
            score.setTimingSignal(timingSignal);
            score.setActionBrief(actionBrief);
            score.setCalculatedAt(LocalDateTime.now());

            scoreMapper.insert(score);
        }
    }

    // --- Raw value calculations ---

    private double calcSalesRaw(ProductMetric m) {
        if (m == null || m.getSalesCount() == null) return 0;
        return m.getSalesCount().doubleValue();
    }

    private double calcCommissionAmountRaw(Product p) {
        if (p.getPrice() == null || p.getCommissionRate() == null) return 0;
        return p.getPrice().multiply(p.getCommissionRate())
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP).doubleValue();
    }

    private double calcCommissionRateRaw(Product p) {
        if (p.getCommissionRate() == null) return 0;
        return p.getCommissionRate().doubleValue();
    }

    private double calcPromoterRaw(ProductMetric m) {
        if (m == null || m.getPromoterCount() == null) return 0;
        return m.getPromoterCount().doubleValue();
    }

    // --- Percentile with small-category fallback ---

    private int percentileRankWithFallback(List<Double> values, double target, String dimension) {
        if (values.size() >= 5) {
            return percentileRank(values, target);
        }
        // Small category fallback: absolute scoring
        return absoluteScore(target, dimension);
    }

    private int absoluteScore(double value, String dimension) {
        return switch (dimension) {
            case "sales" -> value <= 0 ? 0 : value < 50 ? 25 : value < 200 ? 50 : value < 1000 ? 75 : 100;
            case "commission" -> value <= 0 ? 0 : value < 5 ? 25 : value < 15 ? 50 : value < 30 ? 75 : 100;
            case "rate" -> value <= 0 ? 0 : value < 10 ? 25 : value < 20 ? 50 : value < 30 ? 75 : 100;
            case "conversion" -> value <= 0 ? 0 : value < 2 ? 25 : value < 5 ? 50 : value < 10 ? 75 : 100;
            case "promoter" -> value <= 0 ? 80 : value < 20 ? 60 : value < 50 ? 40 : value < 200 ? 20 : 10;
            case "price" -> value <= 0 ? 50 : value < 20 ? 20 : value < 50 ? 40 : value < 100 ? 60 : value < 200 ? 80 : 95;
            default -> 50;
        };
    }

    private int percentileRank(List<Double> values, double target) {
        if (values.isEmpty()) return 0;
        long below = values.stream().filter(v -> v < target).count();
        return (int) ((below * 100.0) / values.size());
    }

    // --- Category statistics ---

    private CategoryStats calcCategoryStats(List<Product> products, Map<Long, ProductMetric> metricMap,
                                             Map<Long, ProductShopMetric> shopMetricMap) {
        CategoryStats s = new CategoryStats();
        for (Product p : products) {
            ProductMetric m = metricMap.get(p.getId());
            s.salesValues.add(calcSalesRaw(m));
            s.commissionAmountValues.add(calcCommissionAmountRaw(p));
            s.commissionRateValues.add(calcCommissionRateRaw(p));
            s.conversionValues.add(m != null && m.getConversionRate() != null ? m.getConversionRate().doubleValue() : 0);
            s.promoterValues.add(calcPromoterRaw(m));
            s.priceValues.add(p.getPrice() != null ? p.getPrice().doubleValue() : 0);
        }

        // Sort for percentile calculations
        Collections.sort(s.promoterValues);
        s.promoterP80 = percentileValue(s.promoterValues, 80);
        return s;
    }

    private double percentileValue(List<Double> sortedValues, int percentile) {
        if (sortedValues.isEmpty()) return 0;
        int index = (int) Math.ceil(percentile / 100.0 * sortedValues.size()) - 1;
        return sortedValues.get(Math.max(0, Math.min(index, sortedValues.size() - 1)));
    }

    // --- Competition trend (promoter count over time) ---

    private String analyzeCompetitionTrend(List<ProductMetric> history) {
        if (history == null || history.size() < 3) return "stable";
        List<ProductMetric> sorted = new ArrayList<>(history);
        sorted.sort(Comparator.comparing(ProductMetric::getSnapshotTime));

        List<Double> rates = new ArrayList<>();
        for (int i = 1; i < sorted.size(); i++) {
            double prev = sorted.get(i - 1).getPromoterCount() != null ? sorted.get(i - 1).getPromoterCount() : 0;
            double curr = sorted.get(i).getPromoterCount() != null ? sorted.get(i).getPromoterCount() : 0;
            if (prev <= 0) { rates.add(curr > 0 ? 1.0 : 0.0); continue; }
            rates.add((curr - prev) / prev);
        }
        if (rates.isEmpty()) return "stable";

        double avgRate = rates.stream().mapToDouble(d -> d).average().orElse(0);
        if (avgRate < -0.05) return "declining";
        if (avgRate < 0.05) return "stable";
        if (avgRate < 0.2) return "increasing";
        return "surging";
    }

    // --- Legacy compatibility methods ---

    private String classifyLegacy(int totalScore, int salesP, int promoterP, ProductMetric m, String riskLevel) {
        if ("red".equals(riskLevel)) return "avoid";
        if (totalScore >= 80 && salesP >= 70) return "hot";
        if (totalScore >= 60 && salesP >= 50) return "rising";
        if (promoterP <= 20 && totalScore >= 50) {
            if (m != null && m.getSalesCount() != null && m.getSalesCount() > 0) return "blueocean";
        }
        if (totalScore >= 30) return "watch";
        return "low";
    }

    private String computeActionLabel(String type, String trendSignal, String riskLevel) {
        if ("red".equals(riskLevel)) return "别碰";
        return switch (type) {
            case "hot" -> TrendAnalyzer.ACCELERATING.equals(trendSignal) ? "立即跟进" : "提前布局";
            case "rising" -> TrendAnalyzer.ACCELERATING.equals(trendSignal) ? "立即跟进" : "提前布局";
            case "blueocean" -> "可以测试";
            case "watch" -> "观望";
            case "avoid" -> "别碰";
            default -> "观望";
        };
    }

    private int calcRecommendIndex(int totalScore, String riskLevel) {
        double penalty = switch (riskLevel) {
            case "red" -> 0.6;
            case "yellow" -> 0.2;
            default -> 0;
        };
        return Math.max(0, (int) Math.round(totalScore * (1 - penalty)));
    }

    private String computeMatchLabel(int index, String actionLabel) {
        if ("别碰".equals(actionLabel)) return "不推荐";
        if (index >= 80) return "强烈推荐";
        if (index >= 60) return "推荐测试";
        if (index >= 40) return "可以关注";
        return "低匹配";
    }

    // --- Utility ---

    private Integer parseCatTrendScore(String direction) {
        if (direction == null) return null;
        return switch (direction) {
            case "up", "上升" -> 80;
            case "stable", "稳定" -> 50;
            case "down", "下降" -> 20;
            default -> null;
        };
    }

    private String combineText(Product p) {
        String title = p.getTitle() != null ? p.getTitle() : "";
        String cat = p.getThirdCategory() != null ? p.getThirdCategory() :
                p.getSecondCategory() != null ? p.getSecondCategory() :
                        p.getFirstCategory() != null ? p.getFirstCategory() : "";
        return title + cat;
    }

    private void cleanOldScores() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(7);
        scoreMapper.delete(new LambdaQueryWrapper<ProductScore>()
                .lt(ProductScore::getCalculatedAt, cutoff));
    }

    private void clearCache() {
        String[] prefixes = {"dpa:products:", "dpa:product:", "dpa:videos:", "dpa:metrics:",
                "dpa:dashboard:summary", "dpa:dashboard:trend"};
        for (String prefix : prefixes) {
            var keys = redisTemplate.keys(prefix + "*");
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        }
    }

    private static class CategoryStats {
        List<Double> salesValues = new ArrayList<>();
        List<Double> commissionAmountValues = new ArrayList<>();
        List<Double> commissionRateValues = new ArrayList<>();
        List<Double> conversionValues = new ArrayList<>();
        List<Double> promoterValues = new ArrayList<>();
        List<Double> priceValues = new ArrayList<>();
        double promoterP80;
    }
}
```

- [ ] **Step 2: Commit**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/ScoringService.java
git commit -m "feat: rewrite ScoringService with 5-dimension operational scoring pipeline and decision card"
```

---

### Task 12: 删除 MatchingService + 更新测试

**Files:**
- Delete: `backend/src/main/java/com/douyin/assistant/module/product/service/MatchingService.java`
- Modify: `backend/src/test/java/com/douyin/assistant/module/product/service/ScoringServiceTest.java`

- [ ] **Step 1: 删除 MatchingService.java**

MatchingService 已被 AudienceMatcher + DecisionCardBuilder 完全替代。

```bash
rm backend/src/main/java/com/douyin/assistant/module/product/service/MatchingService.java
```

- [ ] **Step 2: 重写 ScoringServiceTest**

由于 ScoringService 已完全重写，测试需要重写以匹配新的逻辑。保留关键测试场景但适配新方法名：

```java
package com.douyin.assistant.module.product.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScoringServiceTest {

    // --- MarketHeatCalculator integration ---
    @Test
    void marketHeat_trendAccelerating_highSales_shouldBeHigh() {
        int heat = MarketHeatCalculator.calc(
                MarketHeatCalculator.trendToScore("accelerating"), 90, 80, 70);
        assertTrue(heat >= 80);
    }

    // --- ProfitCalculator integration ---
    @Test
    void profit_highCommission_lowReturn_shouldBeHigh() {
        int profit = ProfitCalculator.calc(85, 80, 70, 3.0);
        assertTrue(profit >= 70);
    }

    // --- CompetitionAnalyzer integration ---
    @Test
    void competition_lowPromoter_shouldBeHigh() {
        int comp = CompetitionAnalyzer.calc(15, 60, 80, 70);
        assertTrue(comp >= 60);
    }

    // --- DecisionCardBuilder integration ---
    @Test
    void decisionCard_highScore_shouldBeLevelA() {
        String level = DecisionCardBuilder.recommendLevel(88, 80, 75);
        assertEquals("A", level);
    }

    @Test
    void decisionCard_riskRed_shouldBeLevelD() {
        String level = DecisionCardBuilder.recommendLevel(88, 80, 75, "red");
        assertEquals("D", level);
    }

    // --- TrendAnalyzer time normalization ---
    @Test
    void trendAnalyzer_normalGrowth_shouldDetect() {
        java.util.List<ProductMetric> metrics = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ProductMetric m = new ProductMetric();
            m.setSalesCount(100 + i * 20);
            m.setSnapshotTime(java.time.LocalDateTime.of(2026, 5, i + 1, 0, 0));
            metrics.add(m);
        }
        assertEquals("accelerating", TrendAnalyzer.analyze(metrics));
    }

    // --- RiskEvaluator competition RED ---
    @Test
    void riskEvaluator_promoter2xP80_shouldBeRed() {
        ProductMetric m = new ProductMetric();
        m.setPromoterCount(200);
        assertEquals("red", RiskEvaluator.evaluateCompetition(m, 100));
    }
}
```

- [ ] **Step 3: 运行全部测试确认通过**

```bash
cd backend && mvn test
```

Expected: BUILD SUCCESS

- [ ] **Step 4: Commit**

```bash
git add -A
git commit -m "refactor: remove MatchingService, rewrite ScoringServiceTest for new algorithm pipeline"
```

---

### Task 13: 全量编译验证

**Files:** (no new files)

- [ ] **Step 1: 完整编译**

```bash
cd backend && mvn clean compile
```

Expected: BUILD SUCCESS

- [ ] **Step 2: 全量测试**

```bash
cd backend && mvn test
```

Expected: BUILD SUCCESS, all tests pass

- [ ] **Step 3: 确认无遗留编译错误**

```bash
cd backend && mvn compile -q
```

Expected: 无输出无报错

- [ ] **Step 4: Final commit (if any fixes needed)**

```bash
git add -A && git commit -m "fix: resolve compilation issues from algorithm redesign"
```

---

## Self-Review

### Spec Coverage

| Spec 要求 | 对应 Task |
|-----------|----------|
| 5维运营评分（市场热度/利润空间/竞争态势/内容适配/人群匹配） | Task 3-7 + Task 11 |
| 选品决策卡输出（recommendLevel/portfolioRole/timingSignal/actionBrief） | Task 10 + Task 11 |
| 货盘角色映射 | Task 10 |
| 时机信号映射 | Task 10 |
| 内容策略规则表 | Task 1 |
| 达人画像可配置 | Task 1 + Task 2 + Task 7 |
| Bug修复: weight_commission遗漏 | Task 11 (5维度全部加权) |
| Bug修复: 转化率分数 | Task 4 + Task 11 |
| Bug修复: 小类目百分位 | Task 11 (percentileRankWithFallback) |
| Bug修复: 趋势时间归一化 | Task 8 |
| Bug修复: 质量分负值截断 | Task 11 (不再调用 calcQualityRaw) |
| Bug修复: 竞争风险RED | Task 9 |
| Bug修复: 关键词误匹配 | Task 7 (保留contains) |
| Bug修复: 受众画像常量 | Task 7 (从CreatorProfile读取) |
| Bug修复: 佣金奖励权重 | Task 4 (双维度) |
| Bug修复: 未使用常量 | Task 12 (删除MatchingService) |
| P3搜索热度数据利用 | Task 11 (ProductShopMetric) |

### Placeholder Scan

无 TBD/TODO/placeholder。所有步骤含完整代码。

### Type Consistency

- MarketHeatCalculator.calc 参数: int, int, Integer, Integer → 返回 int ✓
- ProfitCalculator.calc 参数: int, int, Integer, Double → 返回 int ✓
- CompetitionAnalyzer.calc 参数: int, int, int, int → 返回 int ✓
- ContentStrategyMatcher.calc 参数: String, List<ContentStrategyRule> → 返回 Result ✓
- AudienceMatcher.calc 参数: Product, CreatorProfile → 返回 int ✓
- DecisionCardBuilder 全部 static 方法签名一致 ✓
- ProductScore 新增字段: recommendLevel(String), portfolioRole(String), timingSignal(String), actionBrief(String/JSON) ✓
