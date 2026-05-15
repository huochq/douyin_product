# 采集与分析模块重设计

> 背景：用户是抖音短视频带货达人，核心诉求是及时发现爆品/预爆品/蓝海商品，
> 快速拍视频跟进，赚取佣金。一期实现存在数据采集不准、评分算法不可用等致命问题。

## 设计原则

1. **时机 > 一切**：选品的核心是在正确的时间进入，不是选"最好的品"
2. **数据驱动直觉**：用趋势信号辅助判断，不是替代判断
3. **行动导向**：每个推荐品直接给出"做不做"的建议，不是让用户自己解读分数

## 用户画像

- 抖音短视频带货达人
- 有巨量百应（达人版）账号
- 日均采集规模 1-5K 商品
- 同时关注选品和竞品监控
- 选品看重：销量趋势、佣金收益、竞争热度、商品质量

---

## 一、采集模块

### 1.1 Spider 职责

| Spider | 优先级 | 职责 | 产出 |
|---|---|---|---|
| `juliang_spider` | P0 | 达人版精选联盟，按品类翻页采商品列表 | 商品基础数据 + 真实品类 |
| `juliang_detail_spider` | P0 | 商品详情页，采关联视频和创作者 | 视频 + 创作者抖音号/抖音名 |
| `juliang_shop_spider` | P2 | 抖店版商品列表（补充商家视角） | 暂不动 |
| `douyin_public` | P2 | 抖音搜索爆款视频（补充发现渠道） | 暂降优先级 |

### 1.2 采集数据字段

**商品列表页（juliang_spider）：**

| 字段 | 说明 | 来源 |
|---|---|---|
| source_id | 商品 ID | API 字段 product_id |
| title | 商品标题 | API 字段 title / product_name |
| price | 商品价格 | API 字段 price |
| commission_rate | 佣金比例(%) | API 字段 commission_rate |
| cover_url | 封面图 | API 字段 cover_url |
| sales_count | 30天销量 | API 字段 sales_count / total_sales |
| promoter_count | 带货达人数 | API 字段 promoter_count / daren_count |
| category_name | 品类名称 | API 字段 category_name / first_category |
| shop_score | 商家体验分 | API 字段 shop_score |
| product_rating | 商品评分 | API 字段 product_rating / score |
| return_rate | 退货率(%) | API 字段 return_rate |

**商品详情页（juliang_detail_spider）：**

| 字段 | 说明 |
|---|---|
| video_id | 视频 ID |
| video_url | 视频链接 |
| author_name | 创作者抖音名 |
| author_id | 创作者抖音号 |
| likes / comments / shares | 互动数据 |
| plays | 播放量 |

### 1.3 关键改进

**翻页机制：**
- 巨量百应列表页为滚动加载，Playwright 滚动到底部触发下一页 API
- 每品类采 5 页，每页约 20-50 个商品
- 通过 URL 参数或 API 参数控制品类筛选

**品类映射：**
- 从 API 响应提取 category_name
- 匹配本地 category 表的 name 字段
- 匹配不到的自动创建新 category 记录（status=pending，待人工确认）

**数据校验（normalize 阶段）：**
- source_id 为空 → 丢弃
- title 为空 → 丢弃
- price <= 0 → 丢弃
- commission_rate > 80% → 可疑，标记但不丢弃（可能是高佣活动）
- 采集完统计：有效数 / 丢弃数 / 可疑数，写入 collect_task 日志

**去重策略：**
- product 表：(source_id, source) 唯一，ON DUPLICATE KEY UPDATE
- product_metric 表：(product_id, snapshot_time) 唯一
- product_video 表：(product_id, video_id) 唯一
- 重复时静默跳过，不报错

**采集流程优化：**
- juliang_spider 完成后，通过 Redis 消息触发 juliang_detail_spider
- juliang_detail_spider 只处理最近 24 小时内新增或有更新的商品（非全量）
- 成功时才发 Redis 完成通知，失败不发

### 1.4 数据模型变更

```sql
-- product 表新增字段
ALTER TABLE product ADD COLUMN shop_score DECIMAL(3,1) COMMENT '商家体验分(0-5)';
ALTER TABLE product ADD COLUMN product_rating DECIMAL(2,1) COMMENT '商品评分(0-5)';
ALTER TABLE product ADD COLUMN return_rate DECIMAL(5,2) COMMENT '退货率%';

-- product_metric 加唯一索引
ALTER TABLE product_metric
  ADD UNIQUE INDEX uk_product_snapshot (product_id, snapshot_time);

-- product_video 加唯一索引 + 创作者字段
ALTER TABLE product_video
  ADD UNIQUE INDEX uk_product_video (product_id, video_id);
ALTER TABLE product_video ADD COLUMN author_douyin_id VARCHAR(64) COMMENT '抖音号';
ALTER TABLE product_video ADD COLUMN author_douyin_name VARCHAR(128) COMMENT '抖音名';

-- product_score 加唯一索引
ALTER TABLE product_score
  ADD UNIQUE INDEX uk_product_calculated (product_id, calculated_at);
```

---

## 二、分析模块

### 2.1 四维百分位评分

**核心思路**：不做绝对值打分，做同品类内百分位排名。
某个品日销 1000 在美妆类可能中游，在家居类可能是爆品。

**评分流程：**
1. 查出同品类所有商品的某维度原始值
2. 按值排序，计算百分位（percentile_rank）
3. 映射到 0-100 分：前 10% → 90-100，前 20% → 80-89，以此类推

**维度 1：销量趋势（默认 40%）**
- 指标：近 7 天日均销量增速 = (近7天日均 - 前7天日均) / 前7天日均 × 100
- 需要至少 2 个 metric 快照才能计算
- 不足 2 个快照的新商品，使用绝对销量做初始排名

**维度 2：佣金收益（默认 25%）**
- 指标：预估单件收益 = price × commission_rate / 100
- 直接用绝对值在同品类内排名

**维度 3：竞争热度（默认 20%）**
- 指标：竞争分 = promoter_count（带货达人数）
- 反向排名：达人越少分越高（蓝海信号）
- 但加入销量校验：达人少且销量为 0 的是死品，不是蓝海

**维度 4：商品质量（默认 15%）**
- 指标：综合 = shop_score × 0.4 + product_rating × 0.4 + (100 - return_rate) × 0.2
- 任一项缺失时用同品类均值填充
- shop_score < 4.0 或 return_rate > 20% 直接标红

### 2.2 趋势加速度检测（P1）

不只是"现在好不好"，而是"趋势往哪个方向走"。

**计算方法：**
- 取近 14 天每日销量快照
- 计算每日增速：day_growth[t] = (sales[t] - sales[t-1]) / sales[t-1]
- 计算加速度：acceleration = avg(day_growth[近3天]) - avg(day_growth[近7天])
- acceleration > 0 且加速度在增大 → 起量信号
- acceleration < 0 → 增速放缓

**信号分类：**
| 信号 | 条件 | 含义 |
|---|---|---|
| 起量 | 加速度 > 0 且近 3 天增速 > 10% | 正在起飞，是跟进窗口 |
| 持续 | 加速度 ≈ 0 且增速 > 0 | 稳定增长，可以跟进 |
| 见顶 | 加速度 < 0 且增速 > 0 | 还在涨但放缓，窗口在关闭 |
| 衰退 | 增速 < 0 | 退出期 |

### 2.3 风险评估（P1）

每个推荐品标注风险等级：

**品质风险：**
- shop_score < 4.0 → 红色（别碰）
- return_rate > 20% → 红色
- product_rating < 3.5 → 黄色（谨慎）

**竞争风险：**
- 近 7 天新增达人数 / 总达人数 > 50% → 红色（大量涌入，即将红海）
- 总达人数 > 品类 top 20% → 黄色（竞争激烈）

**时效风险：**
- 品类旺季剩余时间 < 2 周 → 黄色（抓紧）

### 2.4 分类规则

```
爆品：综合分 ≥ 80 且 销量趋势分 ≥ 70
  → 行动建议："立即跟进" 或 "提前布局"

预爆品：综合分 ≥ 50 且 趋势信号 = 起量
  → 行动建议："立即跟进，窗口 3-5 天"

蓝海：竞争热度分 ≥ 80 且 综合分 ≥ 50 且 销量 > 0
  → 行动建议："低竞争机会，可以测试"

观望：其他
  → 行动建议：无（不展示在看板前列）

别碰：任何风险标红
  → 即使分数高也不推荐，标红展示
```

### 2.5 评分性能优化

- **批量查询替代 N+1**：一次 SQL 查出同品类所有商品的指标，内存中计算百分位
- **product_score 定期清理**：每次评分前删除 7 天前的旧记录
- **Redis 缓存 key 优化**：用 DEL 精确删除，不用 KEYS 命令
- **评分事务**：品类级别事务——一个品类失败不影响其他品类

---

## 三、实施优先级

### P0：基础修复（先做）

1. 修复 juliang_spider 采集：翻页、品类提取、数据校验
2. 新增 juliang_detail_spider：商品详情页关联视频 + 创作者
3. 数据模型变更：新增字段、唯一索引
4. 评分算法重写：百分位排名 + 新的四维模型

### P1：核心增强

5. 趋势加速度检测 + 起量信号
6. 风险评估：品质 + 竞争
7. 行动建议标签：立即跟进 / 提前布局 / 可以测试 / 观望 / 别碰
8. 看板展示升级：行动建议 + 风险标签 + 趋势图

### P2：未来迭代

9. 人货匹配：分析达人历史视频数据，推荐匹配度高的品
10. 品类日历：基于历史数据的季节性预警
11. 抖音公开页 spider 升级：作为爆款视频补充发现渠道
12. 抖店版 spider 升级：补充商家视角数据

---

## 四、技术约束

- 采集：Python 3.11+，Playwright，APScheduler，PyMySQL，Redis
- 分析：Spring Boot 3.x，MyBatis-Plus，Redis
- 数据库：MySQL 8.0（端口 3307，避让 Dify）
- Redis：7.x（端口 6380）
- 巨量百应需要登录态（Cookie），需定期更新
- 本机开发环境，非分布式部署
