# 选品算法全链路重新设计 — 顶级运营视角

日期: 2026-05-20

## 核心理念

**从"给商品打分"升级为"给运营决策"。**

顶级运营选品不问"这个品多少分"，而是问：
1. **什么时候推？** — 时机窗口
2. **用什么内容推？** — 内容策略
3. **给谁看？** — 人群精准度
4. **竞争对手在干什么？** — 竞争博弈
5. **能赚多少？值不值？** — 风险收益比

当前算法输出一个 0-100 的分数和"立即跟进/提前布局/可以测试/观望/别碰"的标签。
重新设计后输出一张**选品决策卡**，每个商品都带有完整的行动方案。

---

## 一、评分体系重新设计：5维运营决策模型

### 旧模型（技术维度）

```
综合分 = 销量百分位*w1 + 佣金百分位*w2 + 竞争百分位*w4 + 质量百分位*w5
```

问题：维度是技术指标（sales/commission/competition/quality），不是运营关心的维度。
运营关心的是：这品热不热、能不能赚钱、竞争厉不厉害、能不能做出好内容、我的粉丝会不会买。

### 新模型（运营维度）

```
综合推荐等级 = 市场热度*0.25 + 利润空间*0.25 + 竞争态势*0.20 + 内容适配*0.15 + 人群匹配*0.15
```

每个维度 0-100 分，权重可在 category 表配置。

#### 1. 市场热度（Market Heat）— 这品现在火不火

评估这个商品/品类当前的市场需求强度和趋势方向。

```
市场热度 = 销量趋势得分*0.40 + 销量百分位*0.25 + 搜索热度*0.20 + 品类趋势*0.15
```

| 子维度 | 数据来源 | 计算方式 |
|--------|----------|----------|
| 销量趋势得分 | product_metric 14天历史 | TrendAnalyzer 输出映射：accelerating=100, sustained=70, peaking=40, declining=10 |
| 销量百分位 | product_metric.sales_count | 类目内百分位排名 |
| 搜索热度 | product_shop_metric.search_popularity_index | P3 数据，类目内百分位，无数据时取中间值50 |
| 品类趋势 | product_shop_metric.category_trend_score | P3 数据，方向映射分：上升=80, 稳定=50, 下降=20 |

#### 2. 利润空间（Profit Potential）— 能赚多少钱

不只看佣金率，还要看绝对收益和退货风险。

```
利润空间 = 佣金绝对金额得分*0.30 + 佣金率得分*0.25 + 转化率得分*0.25 + 退货风险惩罚*0.20
```

| 子维度 | 数据来源 | 计算方式 |
|--------|----------|----------|
| 佣金绝对金额得分 | price * commissionRate / 100 | 类目内百分位排名 |
| 佣金率得分 | product.commission_rate | 类目内百分位排名 |
| 转化率得分 | product_metric.conversion_rate | 类目内百分位排名，无数据取中间值50 |
| 退货风险惩罚 | product.return_rate | 分级扣分：0-5%→不扣, 5-10%→扣10, 10-20%→扣25, 20%+→扣50 |

#### 3. 竞争态势（Competitive Position）— 竞争环境如何

不只看"有多少人在推"，还要看竞争饱和度变化和差异化空间。

```
竞争态势 = (100 - 推广人数百分位)*0.35 + 竞争趋势得分*0.30 + 差异化空间*0.20 + 价格竞争空间*0.15
```

| 子维度 | 数据来源 | 计算方式 |
|--------|----------|----------|
| 推广人数百分位 | product_metric.promoter_count | 类目内百分位，反向（人越少分越高） |
| 竞争趋势得分 | product_metric 14天历史 promoter_count 变化 | 推广人数增速：下降=100, 稳定=60, 缓增=30, 暴增=10 |
| 差异化空间 | 推广人数 vs 类目 P50 | 低于P50=高空间80, P50-P80=中等50, 高于P80=低空间20 |
| 价格竞争空间 | 商品价格 vs 类目均价 | 价格低于类目均价=有价格优势80, 接近=50, 高于=劣势30 |

#### 4. 内容适配（Content Fit）— 能不能做出好内容

评估这个商品是否适合做带货内容，以及适合什么类型的内容。

```
内容适配 = 内容类型匹配*0.35 + 视觉表现力*0.30 + 拍摄难度适配*0.15 + 差异化角度*0.20
```

| 子维度 | 数据来源 | 计算方式 |
|--------|----------|----------|
| 内容类型匹配 | 商品品类+标题关键词 | 基于规则映射：适合测评对比=80, 适合种草=70, 适合教程=60, 不太适合=30 |
| 视觉表现力 | 商品品类关键词 | 有前后对比效果=90, 有效果展示=70, 需要场景=50, 纯展示=30 |
| 拍摄难度适配 | 商品品类 | 手机可拍=90, 需要简单布景=70, 需要专业场景=40 |
| 差异化角度 | 竞品内容分析 | 基于关键词规则评估：有独特角度=80, 常规内容=50, 内容同质=20 |

**内容类型规则映射表（存储在 content_strategy_rule 表）：**

| 品类/关键词 | 推荐内容类型 | 推荐角度 |
|------------|-------------|---------|
| 矫正/护腰/坐垫 | 测评对比 | 办公室场景实测，久坐8小时腰不酸 |
| 美容/护肤/祛痘 | 种草+教程 | 28天实测记录，素颜对比 |
| 脱毛/美瞳 | 开箱+对比 | 左右对比/使用前后 |
| 体重秤/充电器 | 开箱测评 | 精准度测试/快充实测 |
| 内衣/银饰 | 种草 | 穿搭展示/上身效果 |

#### 5. 人群匹配（Audience Match）— 我的粉丝会不会买

从达人账号画像出发，评估商品与粉丝的匹配程度。

```
人群匹配 = 人群画像重合度*0.30 + 痛点匹配*0.25 + 价格带匹配*0.25 + 历史爆单相似度*0.20
```

| 子维度 | 数据来源 | 计算方式 |
|--------|----------|----------|
| 人群画像重合度 | creator_profile + 商品品类 | Z世代女性偏好品类=高分，非匹配品类=低分 |
| 痛点匹配 | 商品标题关键词 + 达人历史爆款 | 关键词与历史爆款痛点词重合度 |
| 价格带匹配 | creator_profile.avg_order_price + 商品价格 | 在达人客单价的 0.5x-2x 范围内=满分 |
| 历史爆单相似度 | 商品属性 vs 达人历史Top商品属性 | 品类、价格、佣金率范围的重合度 |

---

## 二、选品决策卡输出

每个商品输出一张决策卡，不只是分数，而是完整的行动方案。

### 决策卡字段

```
{
  // === 综合评估 ===
  "recommendLevel": "A",           // A=强烈推荐 B=推荐 C=观察 D=不推荐
  "portfolioRole": "利润款",        // 利润款/引流款/测试款/品牌款
  "totalScore": 78.5,              // 综合评分（保持兼容）

  // === 五维评分（0-100）===
  "scoreDetail": {
    "marketHeat": 82,
    "profitPotential": 75,
    "competitivePosition": 68,
    "contentFit": 90,
    "audienceMatch": 85
  },

  // === 时机信号 ===
  "timingSignal": "window_open",   // window_open / window_closing / stable / late
  "timingNote": "品类热度加速上升中，竞争尚不饱和，建议7天内上架",

  // === 内容策略 ===
  "contentStrategy": "测评对比",
  "contentAngle": "办公室场景实测，坐8小时腰不酸",
  "targetAudience": "25-35岁久坐办公女性",

  // === 竞争态势 ===
  "competitiveNote": "当前推广人数低于类目P50，竞争窗口宽裕",

  // === 风险提示 ===
  "riskLevel": "yellow",
  "riskNote": "店铺评分4.2，略低于优质线，建议到货先质检再推",

  // === 测试建议 ===
  "testSuggestion": "首周测试50单，关注退货率，<5%可放量",

  // === 行动标签（保持兼容）===
  "actionLabel": "提前布局",
  "trendSignal": "accelerating",
  "recommendIndex": 85,
  "matchLabel": "强烈推荐"
}
```

### 推荐等级映射

| 条件 | recommendLevel | 含义 |
|------|---------------|------|
| 总分 >= 80 且市场热度 >= 70 且人群匹配 >= 60 | A | 强烈推荐，马上行动 |
| 总分 >= 65 | B | 推荐，值得测试 |
| 总分 >= 45 | C | 观察，等信号再加码 |
| 总分 < 45 或风险红色 | D | 不推荐 |

### 货盘角色映射

| 条件 | portfolioRole | 含义 |
|------|-------------|------|
| 佣金金额 >= 类目P80 且转化率 >= 类目中位数 | 利润款 | 高佣金+稳定出单 |
| 价格 <= 类目P30 且转化率 >= 类目P70 | 引流款 | 低价高转化，拉粉丝 |
| 内容适配 >= 75 且竞争态势 >= 60 | 测试款 | 内容友好+有空间，先小量测 |
| 价格 >= 类目P80 且品牌名不为空 | 品牌款 | 提升账号调性 |

### 时机信号映射

| 条件 | timingSignal | 含义 |
|------|-------------|------|
| 趋势=accelerating 且竞争态势 >= 60 | window_open | 窗口打开，赶紧行动 |
| 趋势=accelerating 且竞争态势 < 40 | window_closing | 窗口正在关闭，要快 |
| 趋势=sustained | stable | 稳定，按计划推 |
| 趋势=peaking 或 declining | late | 错过最佳窗口 |

---

## 三、Bug 修复（合并到重设计中）

### 1. weight_commission 遗漏

旧综合公式跳过了 w3。重设计后所有5个运营维度都参与加权计算，不再遗漏。

### 2. 转化率分数

在"利润空间"维度中纳入 conversionRate 百分位排名。

### 3. 小类目百分位失效

当类目商品 < 5 个时，改用绝对评分：
- salesCount: 0单=0, 1-50=25, 50-200=50, 200-1000=75, 1000+=100
- 其他维度类似行业基准映射

### 4. 趋势分析时间归一化

TrendAnalyzer 增长率计算除以天数间隔，不同间隔的快照增长率可比较。

### 5. 质量分负值

质量分不再 max(0,...) 截断，允许负值体现极差质量。退货率惩罚增强。

### 6. 竞争风险 RED

推广人数 > 类目P80*2 时触发 RED 级别。

### 7. 关键词误匹配

关键词匹配加排除列表，防止"内衣"匹配"内外"。

### 8. 受众画像可配置

新建 creator_profile 表，达人画像参数从数据库读取。

### 9. 佣金奖励改双维度

佣金评估同时看绝对金额和佣金率，不再只看佣金率。

### 10. 清理未使用常量

硬编码画像常量替换为数据库配置值后删除。

---

## 四、数据库变更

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

### 新增表：content_strategy_rule

```sql
CREATE TABLE content_strategy_rule (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_keywords JSON NOT NULL COMMENT '匹配关键词列表 ["矫正","护腰"]',
    content_type VARCHAR(50) NOT NULL COMMENT '推荐内容类型: 测评对比/种草教程/开箱展示/穿搭展示',
    content_angle VARCHAR(200) NOT NULL COMMENT '推荐内容角度/文案方向',
    target_audience VARCHAR(200) NOT NULL COMMENT '目标人群描述',
    visual_score INT DEFAULT 50 COMMENT '视觉表现力基准分(0-100)',
    difficulty_score INT DEFAULT 50 COMMENT '拍摄难度评分(越高越容易, 0-100)',
    priority INT DEFAULT 0 COMMENT '优先级，数值越高优先匹配',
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

### product_score 表新增字段

```sql
ALTER TABLE product_score
    ADD COLUMN recommend_level CHAR(1) DEFAULT 'C' COMMENT '推荐等级: A/B/C/D' AFTER match_label,
    ADD COLUMN portfolio_role VARCHAR(20) DEFAULT '' COMMENT '货盘角色: 利润款/引流款/测试款/品牌款' AFTER recommend_level,
    ADD COLUMN timing_signal VARCHAR(20) DEFAULT 'stable' COMMENT '时机信号: window_open/window_closing/stable/late' AFTER portfolio_role,
    ADD COLUMN action_brief JSON COMMENT '选品决策卡详情' AFTER timing_signal;
```

action_brief JSON 格式：
```json
{
  "timingNote": "...",
  "contentStrategy": "...",
  "contentAngle": "...",
  "targetAudience": "...",
  "competitiveNote": "...",
  "riskNote": "...",
  "testSuggestion": "..."
}
```

### category 表权重字段重命名（含义变更）

不改变列名（避免 mapper 大改），但在代码中重新映射：

| 数据库列名 | 旧含义 | 新含义 |
|-----------|--------|--------|
| weight_sales | 销量权重 | 市场热度权重 |
| weight_conversion | 转化率权重 | 利润空间权重 |
| weight_commission | 佣金权重 | 竞争态势权重 |
| weight_competition | 竞争权重 | 内容适配权重 |
| weight_quality | 质量权重 | 人群匹配权重 |

默认值调整为：
```sql
UPDATE category SET
    weight_sales = 25,        -- 市场热度
    weight_conversion = 25,   -- 利润空间
    weight_commission = 20,   -- 竞争态势
    weight_competition = 15,  -- 内容适配
    weight_quality = 15       -- 人群匹配
WHERE 1=1;
```

---

## 五、代码架构变更

### 重命名/重构的类

| 旧类 | 新类 | 职责 |
|------|------|------|
| ScoringService | ScoringService（保留） | 编排评分流水线 |
| TrendAnalyzer | TrendAnalyzer（保留） | 增强：时间归一化 + 竞争趋势 |
| RiskEvaluator | RiskEvaluator（保留） | 增强：竞争 RED |
| MatchingService | AudienceMatcher（重命名） | 只负责人群匹配，读 creator_profile |
| (新增) | MarketHeatCalculator | 市场热度计算 |
| (新增) | ProfitCalculator | 利润空间计算 |
| (新增) | CompetitionAnalyzer | 竞争态势分析 |
| (新增) | ContentStrategyMatcher | 内容适配+策略推荐 |
| (新增) | DecisionCardBuilder | 组装选品决策卡 |
| (新增) | CreatorProfile | 达人画像实体 |
| (新增) | CreatorProfileMapper | 达人画像数据访问 |

### 评分流水线

```
ScoringService.calculateForCategory(cat):
  1. 加载达人画像（creator_profile）
  2. 加载类目商品 + 最新指标 + 14天历史 + P3搜索热度
  3. 计算类目级统计（P80/P50/均价等）
  4. 对每个商品：
     a. MarketHeatCalculator.calc(product, metrics, shopMetric) → 市场热度 0-100
     b. ProfitCalculator.calc(product, metric, categoryStats) → 利润空间 0-100
     c. CompetitionAnalyzer.calc(product, metric, history, categoryStats) → 竞争态势 0-100
     d. ContentStrategyMatcher.calc(product, creatorProfile) → 内容适配 0-100 + 内容策略
     e. AudienceMatcher.calc(product, creatorProfile) → 人群匹配 0-100
     f. 5维加权 → totalScore + recommendLevel
     g. TrendAnalyzer.analyze(history) → timingSignal
     h. RiskEvaluator.evaluate(product, metric, categoryStats) → riskLevel + riskNote
     i. DecisionCardBuilder.build(...) → 完整决策卡
     j. 写入 product_score
```

---

## 六、不做的事

- 不改动前端代码（前端适配作为单独任务）
- 不改动采集 Spider
- 不增加新的 REST API 接口（复用现有接口，返回更多字段）
- 不改动定时任务调度逻辑
- 不做季节性日历（数据不足以支撑，留到后续迭代）
