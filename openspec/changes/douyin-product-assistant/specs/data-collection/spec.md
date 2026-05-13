## ADDED Requirements

### Requirement: Spider 统一接口
系统 SHALL 提供统一的 BaseSpider 抽象类，定义 fetch() / parse() / save() 三个标准方法，所有数据源采集器 MUST 继承此接口。

#### Scenario: 新增数据源采集器
- **WHEN** 开发者创建新的 spider 文件并继承 BaseSpider
- **THEN** 新 spider 自动被 scheduler 扫描注册，按 config.yaml 配置的频率执行采集

### Requirement: 巨量百应达人版采集
系统 SHALL 通过 Playwright 浏览器自动化采集巨量百应达人版的商品数据，包括商品标题、价格、佣金比例、销量、带货达人数。

#### Scenario: 成功采集巨量百应数据
- **WHEN** APScheduler 按配置的 cron 表达式触发 juliang spider
- **THEN** 系统使用 Playwright 登录巨量百应，抓取商品列表数据，解析后入库到 product 表和 product_metric 表

#### Scenario: 巨量百应登录态失效
- **WHEN** Playwright 检测到登录态过期（页面跳转登录页或返回未授权）
- **THEN** 系统暂停该 spider 执行，记录 collect_task 日志状态为 failed，错误信息标明登录态失效

### Requirement: 巨量百应抖店版采集
系统 SHALL 通过 Playwright 浏览器自动化采集巨量百应抖店版的商品数据。

#### Scenario: 成功采集抖店版数据
- **WHEN** APScheduler 触发 juliang_shop spider
- **THEN** 系统采集抖店版商品数据，解析后入库到 product 表和 product_metric 表

### Requirement: 抖音公开页采集
系统 SHALL 通过 httpx 调用抖音公开页接口采集商品和视频数据。

#### Scenario: 成功采集抖音公开页数据
- **WHEN** APScheduler 触发 douyin_public spider
- **THEN** 系统通过 httpx 请求抖音接口，解析返回数据，入库到 product 表、product_metric 表和 product_video 表

#### Scenario: 抖音接口返回错误
- **WHEN** httpx 请求抖音接口返回非 200 状态码或响应格式异常
- **THEN** 系统记录错误日志到 collect_task 表，不中断其他 spider 执行

### Requirement: 采集调度
系统 SHALL 使用 APScheduler 按 config.yaml 配置定时触发各 spider 执行。

#### Scenario: 整点自动采集
- **WHEN** 到达配置的 cron 时间点
- **THEN** scheduler 按配置依次或并行触发已启用的 spider 执行采集任务

#### Scenario: 手动触发采集
- **WHEN** 收到 Spring Boot 通过 Redis Pub/Sub 发送的手动触发指令
- **THEN** scheduler 立即执行一次全量采集任务

### Requirement: 采集任务日志
系统 SHALL 在 collect_task 表记录每次采集任务的执行状态、抓取条数和错误信息。

#### Scenario: 采集成功记录
- **WHEN** spider 采集任务完成
- **THEN** collect_task 记录 status=success、item_count 为实际抓取条数、started_at 和 finished_at 时间戳

#### Scenario: 采集失败记录
- **WHEN** spider 采集过程中抛出异常
- **THEN** collect_task 记录 status=failed、error_msg 为异常堆栈信息，不影响其他 spider 执行

### Requirement: 数据去重
系统 SHALL 按 (source_id, source) 唯一索引对商品数据进行去重，相同商品仅更新不重复插入。

#### Scenario: 商品已存在
- **WHEN** 采集到 source_id 和 source 组合已存在于 product 表
- **THEN** 系统更新该商品的 title、price、commission_rate 等字段，不产生重复记录

#### Scenario: 新商品入库
- **WHEN** 采集到 source_id 和 source 组合不存在
- **THEN** 系统插入新的 product 记录，并关联到对应品类

### Requirement: 采集完成通知
系统 SHALL 在一轮采集完成后通过 Redis Pub/Sub 通知 Spring Boot。

#### Scenario: 通知 Spring Boot 算分
- **WHEN** 所有已启用的 spider 完成当前轮次的采集
- **THEN** 系统通过 Redis Pub/Sub 发送采集完成消息，包含采集轮次时间戳
