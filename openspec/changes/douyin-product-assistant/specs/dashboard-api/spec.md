## ADDED Requirements

### Requirement: 爆品列表接口
系统 SHALL 提供 GET /api/products/hot 接口，返回爆品商品分页列表，支持品类筛选。

#### Scenario: 获取爆品列表
- **WHEN** 前端请求 GET /api/products/hot?page=1&size=20&category=beauty
- **THEN** 系统 SHALL 返回 product_type=hot 的商品列表，按 total_score 降序排列，包含商品基本信息和评分

### Requirement: 预爆品列表接口
系统 SHALL 提供 GET /api/products/rising 接口，返回预爆品商品分页列表。

#### Scenario: 获取预爆品列表
- **WHEN** 前端请求 GET /api/products/rising?page=1&size=20
- **THEN** 系统 SHALL 返回 product_type=rising 的商品列表，按销量增速分降序排列

### Requirement: 蓝海商品列表接口
系统 SHALL 提供 GET /api/products/blueocean 接口，返回蓝海商品分页列表，支持品类筛选。

#### Scenario: 获取蓝海商品列表
- **WHEN** 前端请求 GET /api/products/blueocean?category=home
- **THEN** 系统 SHALL 返回 product_type=blueocean 的商品列表，按竞争热度分降序排列

### Requirement: 商品详情接口
系统 SHALL 提供 GET /api/products/{id} 接口，返回商品完整信息，含最新指标快照和评分明细。

#### Scenario: 获取商品详情
- **WHEN** 前端请求 GET /api/products/123
- **THEN** 系统 SHALL 返回商品基本信息、最新指标数据、评分明细（score_detail JSON）

### Requirement: 商品关联视频接口
系统 SHALL 提供 GET /api/products/{id}/videos 接口，返回商品关联的视频列表。

#### Scenario: 获取商品关联视频
- **WHEN** 前端请求 GET /api/products/123/videos
- **THEN** 系统 SHALL 返回 product_video 表中该商品的关联视频列表，包含视频链接、达人昵称、互动数据

### Requirement: 商品历史指标接口
系统 SHALL 提供 GET /api/products/{id}/metrics 接口，返回商品历史指标快照数据用于趋势图。

#### Scenario: 获取趋势图数据
- **WHEN** 前端请求 GET /api/products/123/metrics
- **THEN** 系统 SHALL 返回该商品所有 product_metric 快照，按 snapshot_time 升序排列，用于前端绘制趋势曲线

### Requirement: 品类列表接口
系统 SHALL 提供 GET /api/categories 接口，返回所有品类及其权重配置。

#### Scenario: 获取品类列表
- **WHEN** 前端请求 GET /api/categories
- **THEN** 系统 SHALL 返回所有品类信息，包含 name、code、四个权重值和启用状态

### Requirement: 品类权重修改接口
系统 SHALL 提供 PUT /api/categories/{id}/weights 接口，修改品类四维权重配置。

#### Scenario: 修改品类权重
- **WHEN** 前端发送 PUT /api/categories/1/weights，body 包含 { "weight_sales": 40, "weight_conversion": 20, "weight_commission": 20, "weight_competition": 20 }
- **THEN** 系统 SHALL 更新 category 表对应品类权重，返回更新后的品类信息

#### Scenario: 权重值校验
- **WHEN** 前端发送权重值超出 0-100 范围
- **THEN** 系统 SHALL 返回 400 错误，提示权重值必须在 0-100 之间

### Requirement: 采集任务日志接口
系统 SHALL 提供 GET /api/collect/tasks 接口，返回采集任务执行日志列表。

#### Scenario: 查询采集日志
- **WHEN** 前端请求 GET /api/collect/tasks?page=1&size=20
- **THEN** 系统 SHALL 返回 collect_task 表记录，按 started_at 降序排列

### Requirement: 手动触发采集接口
系统 SHALL 提供 POST /api/collect/trigger 接口，通过 Redis Pub/Sub 通知 Python 采集器立即执行采集。

#### Scenario: 手动触发采集
- **WHEN** 前端发送 POST /api/collect/trigger
- **THEN** 系统 SHALL 通过 Redis Pub/Sub 发送触发指令，返回任务已触发的确认信息

### Requirement: 看板概览接口
系统 SHALL 提供 GET /api/dashboard/summary 接口，返回首页概览数据。

#### Scenario: 获取看板概览
- **WHEN** 前端请求 GET /api/dashboard/summary
- **THEN** 系统 SHALL 返回爆品总数、预爆品总数、蓝海商品总数、最近采集时间、采集状态等概览数据

### Requirement: 整体趋势接口
系统 SHALL 提供 GET /api/dashboard/trend 接口，返回近 24 小时爆品/预爆品数量变化趋势。

#### Scenario: 获取趋势数据
- **WHEN** 前端请求 GET /api/dashboard/trend
- **THEN** 系统 SHALL 返回近 24 小时每小时的爆品数量和预爆品数量，用于绘制趋势折线图

### Requirement: Redis 缓存策略
系统 SHALL 对看板 API 的响应数据使用 Redis 缓存，优先读缓存，缓存 miss 时查 MySQL 并回填缓存。

#### Scenario: 缓存命中
- **WHEN** 前端请求看板接口且 Redis 中存在有效缓存
- **THEN** 系统 SHALL 直接返回缓存数据，不查询 MySQL

#### Scenario: 缓存失效
- **WHEN** 每轮评分计算完成后
- **THEN** 系统 SHALL 清除相关 Redis 缓存键，确保下次请求获取最新数据

### Requirement: 采集完成消息监听
系统 SHALL 监听 Redis Pub/Sub 的采集完成消息，收到后自动触发选品算法计算。

#### Scenario: 收到采集完成通知
- **WHEN** Spring Boot 收到 Python 采集器发送的采集完成消息
- **THEN** 系统 SHALL 自动触发选品算法计算，更新评分数据并刷新 Redis 缓存
