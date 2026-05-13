## ADDED Requirements

### Requirement: 数据看板首页
系统 SHALL 提供数据看板首页（路由 `/`），展示概览卡片、近 24 小时趋势折线图和采集状态。

#### Scenario: 加载看板首页
- **WHEN** 用户访问首页路由 `/`
- **THEN** 页面 SHALL 展示爆品总数、预爆品总数、蓝海商品总数三个概览卡片，以及近 24 小时趋势折线图和最近采集状态

#### Scenario: 自动刷新看板数据
- **WHEN** 看板首页加载完成
- **THEN** 页面 SHALL 每 60 秒自动轮询 /api/dashboard/summary 接口刷新数据

### Requirement: 爆品排行页面
系统 SHALL 提供爆品排行页面（路由 `/hot`），展示爆品商品表格。

#### Scenario: 查看爆品排行
- **WHEN** 用户访问 `/hot` 路由
- **THEN** 页面 SHALL 展示爆品商品表格，包含商品名、价格、佣金比例、综合评分、评分明细，按综合评分降序排列

#### Scenario: 展开商品关联视频
- **WHEN** 用户点击爆品列表中的商品名称
- **THEN** 表格 SHALL 展开该商品的关联视频列表，视频链接可直接跳转抖音

### Requirement: 预爆品列表页面
系统 SHALL 提供预爆品列表页面（路由 `/rising`），展示预爆品商品列表。

#### Scenario: 查看预爆品列表
- **WHEN** 用户访问 `/rising` 路由
- **THEN** 页面 SHALL 展示预爆品商品列表，按销量增速排序，显示增速趋势指示

### Requirement: 蓝海监控页面
系统 SHALL 提供蓝海监控页面（路由 `/blueocean`），按品类聚合展示低竞争高潜力商品。

#### Scenario: 查看蓝海商品
- **WHEN** 用户访问 `/blueocean` 路由
- **THEN** 页面 SHALL 按品类分组展示蓝海商品，每个品类内按竞争热度分降序排列

#### Scenario: 品类筛选
- **WHEN** 用户在蓝海页面选择特定品类标签
- **THEN** 页面 SHALL 仅展示该品类下的蓝海商品

### Requirement: 品类权重配置页面
系统 SHALL 提供品类权重配置页面（路由 `/settings`），使用 Slider 组件配置四维权重。

#### Scenario: 调整品类权重
- **WHEN** 用户在品类配置页面拖动某个品类的权重滑块
- **THEN** 页面 SHALL 实时联动显示四个权重的百分比占比，总和显示为 100%

#### Scenario: 保存权重配置
- **WHEN** 用户点击保存按钮
- **THEN** 系统 SHALL 调用 PUT /api/categories/{id}/weights 接口保存配置，显示保存成功提示

### Requirement: 采集日志页面
系统 SHALL 提供采集日志页面（路由 `/tasks`），展示采集任务执行记录。

#### Scenario: 查看采集日志
- **WHEN** 用户访问 `/tasks` 路由
- **THEN** 页面 SHALL 展示采集任务列表，包含 spider 名称、状态、抓取条数、耗时、错误信息

#### Scenario: 手动触发采集
- **WHEN** 用户点击"立即采集"按钮
- **THEN** 系统 SHALL 调用 POST /api/collect/trigger 接口，显示任务已触发的提示信息

### Requirement: 趋势图表展示
系统 SHALL 使用 ECharts 在商品详情中展示历史指标趋势曲线。

#### Scenario: 查看商品指标趋势
- **WHEN** 用户在商品详情中查看指标趋势
- **THEN** 页面 SHALL 使用 ECharts 绘制销量、转化率等指标随时间变化的趋势曲线

### Requirement: 品类筛选联动
系统 SHALL 在爆品排行、预爆品列表、蓝海监控页面提供品类筛选功能。

#### Scenario: 按品类筛选商品
- **WHEN** 用户在列表页选择特定品类筛选条件
- **THEN** 系统 SHALL 调用对应 API 并传入品类参数，刷新展示筛选结果
