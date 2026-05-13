---
name: 抖音带货选品助手
description: 基于巨量百应/抖音数据的带货选品分析系统，三层微服务架构，支持多品类算法权重配置
---

# 抖音带货选品助手 - 设计规格书

## 1. 概述

### 1.1 产品定位

抖音带货选品助手，通过采集巨量百应、抖音公开页等数据源的商品和视频信息，基于可配置的多维度加权算法，实时识别爆品、预爆品和蓝海品类，以网页看板形式呈现分析结果。

### 1.2 目标用户

个人使用，单用户，无需权限管理体系。

### 1.3 核心指标

选品算法依赖四个数据维度：

- 销量增速：商品近期销量增长趋势
- 转化率：直播间/短视频的点击到购买转化比率
- 佣金比例：达人带货佣金比例
- 竞争热度：同品类带货达人数/商品数（反向指标）

## 2. 架构设计

### 2.1 方案选型：三层微服务

```
┌─────────────┐     ┌──────────────────┐     ┌─────────────────┐
│  Vue3 + EP   │────>│  Spring Boot API  │────>│  Python 采集服务  │
│  前端看板     │     │  (业务+选品算法)    │     │  (混合采集)       │
└─────────────┘     └───────┬──────────┘     └────────┬────────┘
                            │                         │
                    ┌───────┴────────┐        ┌───────┴────────┐
                    │  MySQL + Redis  │        │  消息队列(Redis) │
                    └────────────────┘        └────────────────┘
```

选择理由：

- Python 做采集是公认最佳实践，库多、调试快
- 核心业务逻辑放在 Spring Boot，符合开发者 Java 技术背景
- 后期切换付费数据源只需改 Python 层，不动 Java
- Docker Compose 一键编排，个人使用规模无性能压力

### 2.2 项目结构

```
douyin-product-assistant/
├── frontend/                  # Vue 3 + Element Plus 看板
│   ├── src/
│   │   ├── views/
│   │   │   ├── product/          # 选品模块（一期）
│   │   │   │   ├── HotRank.vue
│   │   │   │   ├── RisingList.vue
│   │   │   │   ├── BlueOcean.vue
│   │   │   │   └── CategoryConfig.vue
│   │   │   ├── video/            # 视频分析模块（二期预留）
│   │   │   └── script/           # 脚本分析模块（三期预留）
│   │   ├── components/       # 图表卡片、商品列表、趋势曲线
│   │   ├── api/              # 后端 API 调用封装
│   │   └── stores/           # Pinia 状态管理
│   └── Dockerfile
│
├── backend/                   # Spring Boot 业务服务
│   ├── src/main/java/.../
│   │   ├── module/
│   │   │   ├── product/      # 选品模块（一期）
│   │   │   │   ├── controller/
│   │   │   │   ├── service/
│   │   │   │   ├── model/
│   │   │   │   └── mapper/
│   │   │   ├── video/        # 视频分析模块（二期预留）
│   │   │   └── script/       # 脚本分析模块（三期预留）
│   │   └── common/           # 公共模块
│   │       ├── config/       # 全局配置
│   │       ├── util/         # 工具类
│   │       └── model/        # 公共实体
│   └── Dockerfile
│
├── collector/                 # Python 数据采集服务
│   ├── spiders/
│   │   ├── product/          # 商品数据采集器（一期）
│   │   │   ├── base_spider.py
│   │   │   ├── juliang_spider.py       # 巨量百应（达人版）
│   │   │   ├── juliang_shop_spider.py  # 巨量百应抖店版
│   │   │   └── douyin_public.py        # 抖音公开页
│   │   └── video/            # 视频数据采集器（二期预留）
│   ├── parsers/              # 按数据源独立解析
│   │   ├── base_parser.py
│   │   ├── juliang_parser.py
│   │   ├── juliang_shop_parser.py
│   │   └── douyin_parser.py
│   ├── scheduler.py          # APScheduler 定时调度
│   ├── config.yaml           # 采集配置
│   └── Dockerfile
│
├── docker-compose.yml
├── .env.example
└── docs/
```

## 3. 数据模型

### 3.1 品类配置表

```sql
CREATE TABLE category (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL COMMENT '品类名称',
    code VARCHAR(20) NOT NULL UNIQUE COMMENT '品类编码: home/beauty/health/clothing',
    weight_sales INT DEFAULT 25 COMMENT '销量增速权重 (0-100)',
    weight_conversion INT DEFAULT 25 COMMENT '转化率权重 (0-100)',
    weight_commission INT DEFAULT 25 COMMENT '佣金比例权重 (0-100)',
    weight_competition INT DEFAULT 25 COMMENT '竞争热度权重 (0-100)',
    is_active TINYINT DEFAULT 1,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);
```

### 3.2 商品表

```sql
CREATE TABLE product (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    category_id BIGINT NOT NULL,
    source_id VARCHAR(64) NOT NULL COMMENT '抖音/巨量百应商品原ID',
    title VARCHAR(500) NOT NULL,
    price DECIMAL(10,2),
    commission_rate DECIMAL(5,2) COMMENT '佣金比例%',
    cover_url VARCHAR(1000),
    source ENUM('juliang','juliang_shop','douyin','yuantuitui','chanmama','api') NOT NULL,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_category (category_id),
    INDEX idx_source_id (source_id),
    UNIQUE INDEX uk_source (source_id, source)
);
```

### 3.3 商品指标快照表

每小时一条，记录趋势。

```sql
CREATE TABLE product_metric (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    sales_count INT COMMENT '累计销量',
    sales_growth_rate DECIMAL(8,2) COMMENT '销量增速%',
    conversion_rate DECIMAL(5,2) COMMENT '转化率%',
    competition_score INT COMMENT '竞争热度分(0-100)',
    promoter_count INT COMMENT '带货达人数',
    snapshot_time DATETIME NOT NULL COMMENT '快照时间(整点)',
    INDEX idx_product_time (product_id, snapshot_time),
    INDEX idx_snapshot_time (snapshot_time)
);
```

### 3.4 商品关联视频表

```sql
CREATE TABLE product_video (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    video_id VARCHAR(64) NOT NULL COMMENT '抖音视频ID',
    video_url VARCHAR(1000) NOT NULL COMMENT '视频链接',
    author_name VARCHAR(100) COMMENT '达人昵称',
    author_id VARCHAR(64) COMMENT '达人ID',
    likes INT DEFAULT 0,
    comments INT DEFAULT 0,
    shares INT DEFAULT 0,
    published_at DATETIME COMMENT '视频发布时间',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_product (product_id)
);
```

### 3.5 选品评分表

```sql
CREATE TABLE product_score (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    total_score DECIMAL(5,2) NOT NULL COMMENT '综合评分(0-100)',
    score_detail JSON COMMENT '各维度得分明细',
    product_type ENUM('hot','rising','blueocean') NOT NULL,
    calculated_at DATETIME NOT NULL,
    INDEX idx_type_score (product_type, total_score DESC),
    INDEX idx_calculated (calculated_at)
);
```

### 3.6 采集任务日志表

```sql
CREATE TABLE collect_task (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    spider_name VARCHAR(100) NOT NULL,
    status ENUM('running','success','failed') NOT NULL,
    item_count INT DEFAULT 0,
    error_msg TEXT,
    started_at DATETIME,
    finished_at DATETIME,
    INDEX idx_status (status),
    INDEX idx_started (started_at DESC)
);
```

## 4. 选品算法

### 4.1 综合评分公式

```
综合评分 = 销量增速分 * W1 + 转化率分 * W2 + 佣金比例分 * W3 + 竞争热度分 * W4
```

W1~W4 来自 category 表的权重配置，归一化后总和为 1.0。

### 4.2 各维度评分逻辑

- **销量增速分**：对比最近 2 个快照的 sales_count 差值，归一化到 0-100
- **转化率分**：conversion_rate 映射到 0-100，高于行业均值加分
- **佣金比例分**：commission_rate 越高分数越高
- **竞争热度分**：反向指标，promoter_count 越少分数越高

### 4.3 分类标签规则

- **爆品 (hot)**：综合评分 >= 80 且 销量增速分 >= 70
- **预爆品 (rising)**：综合评分 60-79 且 销量增速分 >= 60
- **蓝海 (blueocean)**：竞争热度分 >= 75 且 综合评分 >= 50

## 5. 数据流

每小时一轮完整流程：

```
(1) Python APScheduler 触发整点采集
        |
(2) spiders 抓取数据 -> parsers 清洗入库
    -> product 表（新增/更新商品）
    -> product_metric 表（插入快照）
    -> product_video 表（关联视频）
    -> collect_task 表（记录日志）
        |
(3) Redis Pub 通知 Spring Boot "采集完成"
        |
(4) Spring Boot 触发选品算法计算
    -> 读取最新 product_metric，按品类权重算分
    -> 写入 product_score 表
    -> 更新 Redis 缓存
        |
(5) 前端看板轮询 Spring Boot API，展示结果
```

容错设计：

- Python 采集失败只记录 collect_task 日志，不影响已有数据展示
- Spring Boot 算法计算做异常捕获，失败保留上一轮评分
- 前端优先读 Redis 缓存，缓存 miss 再查 MySQL

## 6. 数据源与采集

### 6.1 数据源

| 数据源 | 采集方式 | 状态 |
|--------|---------|------|
| 巨量百应（达人版） | 浏览器自动化 (Playwright) | 一期实现 |
| 巨量百应抖店版 | 浏览器自动化 (Playwright) | 一期实现 |
| 抖音公开页 | 接口抓包 (httpx) | 一期实现 |
| 猿推推 | 待定 | 后期接入 |
| 禅妈妈 | 待定 | 后期接入 |
| 付费 API | HTTP 接口调用 | 后期接入 |

### 6.2 采集器设计

每个数据源实现统一的 `BaseSpider` 接口（`fetch()` / `parse()` / `save()`），新增数据源只需加一个 spider 文件 + parser 文件。

config.yaml 控制启用哪些采集源、各自采集频率、登录凭证：

```yaml
spiders:
  juliang:
    enabled: true
    cron: "0 * * * *"
    credentials_in_env: true
  juliang_shop:
    enabled: true
    cron: "0 * * * *"
  douyin_public:
    enabled: true
    cron: "30 * * * *"
  yuantuitui:
    enabled: false
  chanmama:
    enabled: false
```

## 7. API 设计

### 7.1 商品/爆品接口

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | /api/products/hot | 爆品列表（分页，支持品类筛选） |
| GET | /api/products/rising | 预爆品列表 |
| GET | /api/products/blueocean | 蓝海商品列表 |
| GET | /api/products/{id} | 商品详情（含指标趋势、关联视频） |
| GET | /api/products/{id}/videos | 商品关联视频列表 |
| GET | /api/products/{id}/metrics | 商品历史指标（趋势图数据） |

### 7.2 品类与配置接口

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | /api/categories | 品类列表（含权重配置） |
| PUT | /api/categories/{id}/weights | 修改品类权重 |

### 7.3 采集任务接口

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | /api/collect/tasks | 采集任务日志列表 |
| POST | /api/collect/trigger | 手动触发采集 |

### 7.4 看板概览接口

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | /api/dashboard/summary | 首页概览数据 |
| GET | /api/dashboard/trend | 整体趋势（近24h爆品数量变化） |

## 8. 前端页面

| 页面 | 路由 | 内容 |
|------|------|------|
| 数据看板 | `/` | 概览卡片 + 近24h趋势折线图 + 采集状态 |
| 爆品排行 | `/hot` | 商品表格，点击展开关联视频链接 |
| 预爆品 | `/rising` | 按增速排序的商品列表 |
| 蓝海监控 | `/blueocean` | 按品类聚合，低竞争高潜力商品 |
| 品类配置 | `/settings` | 四个品类权重滑块配置 |
| 采集日志 | `/tasks` | 采集任务执行记录 |

交互要点：

- 看板首页每 60 秒轮询 summary API
- 爆品/预爆品列表点击商品名展开关联视频，视频链接直接跳转抖音
- 品类配置用 Slider 组件，四个权重实时联动（总和显示为 100%）

## 9. 技术选型

| 层 | 技术 | 版本 |
|----|------|------|
| 前端框架 | Vue 3 + Vite | 3.x |
| UI 组件库 | Element Plus | 2.x |
| 图表 | ECharts | 5.x |
| 状态管理 | Pinia | 2.x |
| 后端框架 | Spring Boot | 3.x |
| ORM | MyBatis-Plus | 3.5.x |
| 缓存 | Spring Data Redis | - |
| Python | Python | 3.11+ |
| 采集调度 | APScheduler | 3.x |
| 浏览器自动化 | Playwright | 1.x |
| HTTP 请求 | httpx | 0.x |
| 数据库 | MySQL | 8.0 |
| 缓存/消息 | Redis | 7.x |
| 容器编排 | Docker Compose | - |

## 10. 部署方案

### 10.1 本地开发环境（推荐）

本机已部署 Dify（Docker Desktop），为避免影响工作环境，开发阶段仅数据库使用 Docker：

| 服务 | 运行方式 | 端口 |
|------|---------|------|
| MySQL 8.0 | Docker 独立实例 | 3307（避开 Dify 的 3306） |
| Redis 7 | Docker 独立实例 | 6380（避开 Dify 的 6379） |
| Spring Boot | 本地 IDE 运行 | 8080 |
| Python 采集器 | 本地 Python 运行 | - |
| Vue3 前端 | 本地 Vite dev server | 5173 |

使用 `docker-compose.dev.yml` 仅启动 MySQL 和 Redis：

```bash
docker-compose -f docker-compose.dev.yml up -d
```

启动流程：

```bash
# 1. 启动数据库服务
docker-compose -f docker-compose.dev.yml up -d

# 2. 启动后端（IDE 中运行 Spring Boot，或命令行）
cd backend && mvn spring-boot:run

# 3. 启动前端
cd frontend && npm run dev

# 4. 启动采集器
cd collector && python scheduler.py

# 访问 http://localhost:5173
```

### 10.2 生产/完整部署（Docker Compose 编排）

后期需要完整部署时，使用 `docker-compose.yml` 全容器编排：

五个服务容器：mysql、redis、backend、collector、frontend。

- frontend 容器内 Nginx 反向代理 `/api` 到 backend:8080
- collector 依赖 mysql 和 redis
- backend 依赖 mysql 和 redis
- 敏感配置通过 .env 文件管理

```bash
cp .env.example .env    # 填入实际配置
docker-compose up -d    # 一键启动
# 访问 http://localhost
```

## 11. 扩展路线图

| 阶段 | 模块 | 核心能力 |
|------|------|---------|
| 一期（本期） | 选品助手 | 爆品/预爆品/蓝海识别、品类权重配置、商品视频关联 |
| 二期 | 爆款视频分析 | 视频完播率/互动率分析、爆款因子拆解、视频素材库 |
| 三期 | 脚本拆解 | 爆款视频脚本结构化、开头/钩子/卖点/CTA拆分、脚本模板生成 |
| 四期 | 综合决策 | 选品+视频+脚本三维关联推荐 |
