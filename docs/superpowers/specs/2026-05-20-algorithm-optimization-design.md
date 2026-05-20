# 算法逻辑全面优化设计

日期: 2026-05-20

## 目标

系统性修复评分/趋势/风险/匹配算法中的 Bug，提升评分精度，优化匹配推荐质量。

## 变更概览

| # | 模块 | 变更 | 层级 |
|---|------|------|------|
| 1 | ScoringService | 修复 weight_commission 遗漏 | Bug |
| 2 | ScoringService | 新增转化率分数维度 | Bug |
| 3 | ScoringService | 小类目百分位 fallback | 评分精度 |
| 4 | TrendAnalyzer | 时间间隔归一化 | 评分精度 |
| 5 | ScoringService | 质量分负值改为惩罚系数 | 评分精度 |
| 6 | RiskEvaluator | 竞争风险增加 RED 级别 | 评分精度 |
| 7 | MatchingService | 关键词精确匹配 | 匹配优化 |
| 8 | MatchingService | 受众画像参数可配置化 | 匹配优化 |
| 9 | MatchingService | 佣金奖励改相对权重 | 匹配优化 |
| 10 | MatchingService | 清理未使用常量 | Bug |

---

## 1. ScoringService — 修复 weight_commission 遗漏

**现状：** 代码读入 w1(sales), w2(conversion), w3(commission), w4(competition), w5(quality)，但计算归一化权重时只用了 nw1, nw2, nw4, nw5，跳过了 w3。

**修复：** 补上 `nw3 = w3 / total`，并在综合评分公式中加入 `commissionScore * nw3`。

**冲突处理：** 当前 w2(weight_conversion) 实际用于佣金绝对金额分数。修复后 w2 保留给新增的转化率分数（见 #2），w3 用于佣金金额分数。这需要同步调整数据库 category 表默认值的含义说明（不改值）。

## 2. ScoringService — 新增转化率分数维度

**现状：** ProductMetric 有 conversionRate 字段，数据库有 weight_conversion 列，但代码从未计算转化率分数。

**变更：**
- 新增 `calcConversionRateRaw(ProductMetric m)` 方法，直接取 conversionRate 作为原始值
- 转化率参加百分位排名，生成 conversionScore
- 综合公式改为 5 维度加权：`sales*nw1 + conversion*nw2 + commission*nw3 + competition*nw4 + quality*nw5`

**注：** 当 conversionRate 为 null 时原始值取 0，不会影响有数据的商品排名。

## 3. ScoringService — 小类目百分位 fallback

**现状：** `percentileRank` 在类目商品少于 3 个时，所有商品百分位都是 0（因为没有比它小的值）。

**变更：** 当类目商品数 < 5 时，改用绝对评分替代相对排名：
- salesScore: 按 salesCount 绝对值分级（0/25/50/75/100）
- 其他维度类似，基于行业基准值给分
- 当类目 >= 5 个商品时保持现有百分位逻辑

**新增方法：** `percentileRankWithFallback(List<Double> values, double target, String dimension)`

## 4. TrendAnalyzer — 时间间隔归一化

**现状：** 逐期增长率 `(curr - prev) / prev` 不考虑快照间的时间间隔。1天内涨 10% 和 3天内涨 10% 被同等对待。

**变更：**
- 计算增长率时除以天数间隔：`(curr - prev) / prev / daysBetween`
- 当 `daysBetween <= 0` 时视为 1 天
- 其余逻辑（移动平均、加速检测）不变

**新增依赖：** `java.time.temporal.ChronoUnit.DAYS.between`

## 5. ScoringService — 质量分负值改为惩罚系数

**现状：** `calcQualityRaw` 公式 `50 + shopScore贡献 + rating贡献 - 退货率`，当退货率极高时可能为负，被 `Math.max(0, ...)` 截断为 0，丢失了"极差"和"差"的区分度。

**变更：**
- 基础分从 50 改为 0
- shopScore 贡献：`(shopScore / 5) * 40`，满分 40
- productRating 贡献：`(rating / 5) * 30`，满分 30
- returnRate 惩罚：`returnRate * 1.5`，退货率 20% 时扣 30 分
- 允许负值，不再 max(0,...) 截断
- 质量分范围大约在 [-30, 70]，百分位排名自然处理负值

## 6. RiskEvaluator — 竞争风险增加 RED 级别

**现状：** `evaluateCompetition` 只返回 YELLOW 或 GREEN。即使推广人数极高也不会触发 RED。

**变更：** 新增 RED 阈值：
- `promoterCount > categoryPromoterP80 * 2` → RED（推广人数是 P80 的 2 倍以上）
- `promoterCount > categoryPromoterP80` → YELLOW（保持现有逻辑）
- 否则 → GREEN

## 7. MatchingService — 关键词精确匹配

**现状：** 所有关键词匹配用 `String.contains()`，"内衣"会误匹配"内外"等。

**变更：** 改为按词边界匹配。实现方式：
- 商品标题和品类用空格/标点分词为 token 列表
- 关键词与 token 做精确 equals 匹配（忽略大小写）
- 新增私有方法 `matchesKeyword(String text, String keyword)`

**注：** 对于中文，由于没有空格分隔，改用 `contains` + 长度校验（关键词长度 >= 2 且匹配到的子串前后不是中文字符）作为近似方案。实际上中文标题分词很复杂，保留 contains 但增加误匹配黑名单过滤更实用。

**最终方案：** 保留 contains，但新增排除列表防止误匹配。例如 `excludePatterns: Map<"内衣", List<"内外">>`。

## 8. MatchingService — 受众画像参数可配置化

**现状：** `AUDIENCE_Z_GEN_FEMALE_RATIO`, `AVG_ORDER_PRICE`, `CLOTHING_PREFERENCE` 硬编码在代码中但未使用。

**变更：**
- 新建 `creator_profile` 数据库表，存储达人画像参数
- 字段：id, name, audience_female_ratio, avg_order_price, clothing_preference, price_range_ideal_min, price_range_ideal_max, price_range_acceptable_min, price_range_acceptable_max, commission_range_ideal_min, commission_range_ideal_max
- MatchingService 从数据库读取画像，不再硬编码
- 如果表为空，使用默认值（当前的硬编码值作为 fallback）
- 初始数据：小猴哈哈账号的画像数据

## 9. MatchingService — 佣金奖励改相对权重

**现状：** `calcCommissionBonus` 纯按佣金率绝对值分级（>=30% → 1.0），不考虑商品单价。¥10 的商品 30% 佣金只有 ¥3，而 ¥100 的商品 15% 佣金有 ¥15。

**变更：** 改为按绝对佣金金额 + 佣金率双维度：
- 如果绝对佣金金额可用：`(绝对佣金 / 类目P80佣金) * 0.6 + (佣金率分级) * 0.4`
- 如果绝对佣金金额不可用：保持纯佣金率分级（降权到 0.4 的贡献）
- 类目 P80 佣金从 ScoringService 传入

## 10. MatchingService — 清理未使用常量

**现状：** `AUDIENCE_Z_GEN_FEMALE_RATIO`, `AVG_ORDER_PRICE`, `CLOTHING_PREFERENCE` 定义了但在计算中没引用。

**变更：** 在 #8 完成后删除这三个常量，改用数据库配置值。

---

## 数据库变更

### 新增表：creator_profile

```sql
CREATE TABLE creator_profile (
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

### ProductScore score_detail JSON 格式变更

从 4 维改为 5 维：
```json
{"sales":75,"conversion":60,"commission":45,"competition":80,"quality":55}
```

---

## API 兼容性

- 前端现有的 scoreDetail JSON 解析需要适配新增的 conversion 字段
- 前端其他接口不受影响（totalScore、trendSignal、riskLevel、actionLabel、recommendIndex、matchLabel 字段不变）
- 新增的竞品风险 RED 不影响前端（前端已有红/黄/绿颜色逻辑）

## 不做的事

- 不改动前端代码（前端适配作为单独任务）
- 不改动采集 Spider
- 不增加新的 API 接口
- 不改动定时任务调度逻辑
