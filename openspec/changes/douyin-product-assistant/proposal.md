## Why

抖音带货选品依赖经验判断，缺乏数据驱动的实时分析工具。需要一套自动化系统，采集巨量百应/抖音公开页数据，通过多维度加权算法实时识别爆品、预爆品和蓝海品类，以看板形式辅助选品决策。

## What Changes

- 新增 Python 数据采集服务，支持巨量百应（达人版/抖店版）、抖音公开页三个数据源，浏览器自动化 + 接口抓包混合采集
- 新增 Spring Boot 后端服务，包含选品评分算法（销量增速/转化率/佣金比例/竞争热度四维加权）、商品管理、品类权重配置、看板 API
- 新增 Vue 3 + Element Plus 前端看板，包含数据概览、爆品排行、预爆品列表、蓝海监控、品类配置、采集日志六个页面
- 新增 MySQL 数据模型：品类配置表、商品表、商品指标快照表、商品关联视频表、选品评分表、采集任务日志表
- 新增 Redis 缓存层（看板数据缓存 + 采集完成消息通知）
- 新增 Docker Compose 编排（开发环境仅 MySQL/Redis 容器，生产环境全容器化）

## Capabilities

### New Capabilities

- `data-collection`: Python 数据采集服务 — APScheduler 定时调度、多数据源 spider/parser 架构、Playwright 浏览器自动化、httpx 接口抓包、采集任务日志
- `product-scoring`: 选品评分算法引擎 — 四维加权评分公式、品类权重配置、爆品/预爆品/蓝海分类标签规则、快照趋势计算
- `dashboard-api`: Spring Boot 业务 API — 商品列表/详情、品类配置 CRUD、看板概览/趋势、采集任务查询/触发、Redis 缓存策略
- `dashboard-ui`: Vue 3 前端看板 — 数据概览页、爆品排行、预爆品列表、蓝海监控、品类权重配置、采集日志、ECharts 图表
- `infrastructure`: 基础设施与部署 — Docker Compose 编排、MySQL 数据库初始化、Redis 配置、开发/生产环境分离

### Modified Capabilities

（无已有能力需要修改）

## Impact

- 新项目，无现有代码影响
- 依赖外部数据源：巨量百应（需登录态）、抖音公开页（需 Cookie）
- 技术栈：Python 3.11+、Spring Boot 3.x、Vue 3、MySQL 8.0、Redis 7、Docker
- 本机开发环境需避让已部署的 Dify 服务端口（MySQL:3307、Redis:6380）
