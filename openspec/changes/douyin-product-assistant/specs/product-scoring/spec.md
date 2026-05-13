## ADDED Requirements

### Requirement: 四维加权评分公式
系统 SHALL 按公式 `综合评分 = 销量增速分 * W1 + 转化率分 * W2 + 佣金比例分 * W3 + 竞争热度分 * W4` 计算商品综合评分，W1-W4 来自品类权重配置并归一化至总和 1.0。

#### Scenario: 计算商品综合评分
- **WHEN** Spring Boot 收到采集完成通知，触发选品算法计算
- **THEN** 系统读取最新 product_metric 数据，按品类权重配置计算每个商品的四维加权综合评分，写入 product_score 表

### Requirement: 销量增速评分
系统 SHALL 通过对比商品最近两个快照的 sales_count 差值计算销量增速分，归一化到 0-100。

#### Scenario: 销量高速增长
- **WHEN** 商品最近两个快照的 sales_count 差值处于同品类前 20%
- **THEN** 销量增速分 SHALL 大于等于 80

#### Scenario: 无历史快照
- **WHEN** 商品仅有 1 条或 0 条快照记录
- **THEN** 销量增速分 SHALL 为 0

### Requirement: 转化率评分
系统 SHALL 将商品 conversion_rate 映射到 0-100 的转化率分，高于品类均值加分。

#### Scenario: 转化率高于品类均值
- **WHEN** 商品 conversion_rate 高于同品类平均转化率
- **THEN** 转化率分 SHALL 大于 60

### Requirement: 佣金比例评分
系统 SHALL 将商品 commission_rate 映射到 0-100 的佣金比例分，佣金越高分数越高。

#### Scenario: 高佣金商品
- **WHEN** 商品 commission_rate >= 30%
- **THEN** 佣金比例分 SHALL 大于等于 70

### Requirement: 竞争热度评分
系统 SHALL 将竞争热度作为反向指标评分，promoter_count 越少分数越高。

#### Scenario: 低竞争商品
- **WHEN** 商品 promoter_count 处于同品类后 20%
- **THEN** 竞争热度分 SHALL 大于等于 75

### Requirement: 爆品分类标签
系统 SHALL 将综合评分 >= 80 且销量增速分 >= 70 的商品标记为爆品 (hot)。

#### Scenario: 识别爆品
- **WHEN** 商品综合评分 85 且销量增速分 75
- **THEN** 系统 SHALL 将该商品标记为 hot 类型写入 product_score 表

### Requirement: 预爆品分类标签
系统 SHALL 将综合评分 60-79 且销量增速分 >= 60 的商品标记为预爆品 (rising)。

#### Scenario: 识别预爆品
- **WHEN** 商品综合评分 68 且销量增速分 65
- **THEN** 系统 SHALL 将该商品标记为 rising 类型写入 product_score 表

### Requirement: 蓝海分类标签
系统 SHALL 将竞争热度分 >= 75 且综合评分 >= 50 的商品标记为蓝海 (blueocean)。

#### Scenario: 识别蓝海商品
- **WHEN** 商品竞争热度分 80 且综合评分 55
- **THEN** 系统 SHALL 将该商品标记为 blueocean 类型写入 product_score 表

### Requirement: 品类权重配置
系统 SHALL 支持按品类独立配置四个维度的权重值（0-100），权重变更后下一轮评分计算生效。

#### Scenario: 修改品类权重
- **WHEN** 用户通过 API 修改某品类的 weight_sales 从 25 改为 40
- **THEN** 系统 SHALL 更新 category 表权重配置，下一轮选品算法计算使用新权重

### Requirement: 评分明细记录
系统 SHALL 在 product_score 表的 score_detail JSON 字段记录各维度得分明细。

#### Scenario: 查看评分明细
- **WHEN** 前端请求商品详情接口
- **THEN** 返回数据 SHALL 包含 score_detail 字段，展示销量增速分、转化率分、佣金比例分、竞争热度分各自数值

### Requirement: 评分异常容错
系统 SHALL 在评分计算过程中捕获异常，失败时保留上一轮评分数据。

#### Scenario: 算法计算异常
- **WHEN** 评分算法计算过程中抛出异常
- **THEN** 系统 SHALL 记录错误日志，保留 product_score 表中上一轮的评分数据不变
