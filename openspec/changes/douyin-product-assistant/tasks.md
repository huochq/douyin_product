## 1. 基础设施搭建

- [x] 1.1 创建项目根目录结构（frontend/、backend/、collector/、docs/）
- [x] 1.2 编写 docker-compose.dev.yml（MySQL 8.0:3307、Redis 7:6380）
- [x] 1.3 编写数据库初始化 SQL 脚本（六张表 + 四个默认品类）
- [x] 1.4 编写 .env.example 环境变量模板
- [x] 1.5 编写 docker-compose.yml 生产环境全容器编排（含 Nginx 反向代理配置）

## 2. Python 数据采集服务

- [x] 2.1 初始化 collector 项目（requirements.txt、config.yaml、目录结构）
- [x] 2.2 实现 BaseSpider 抽象基类（fetch/parse/save 统一接口）
- [x] 2.3 实现数据模型和数据库操作层（product、product_metric、product_video、collect_task CRUD）
- [x] 2.4 实现 BaseParser 解析基类
- [x] 2.5 实现 juliang_parser（巨量百应达人版数据解析）
- [x] 2.6 实现 juliang_shop_parser（巨量百应抖店版数据解析）
- [x] 2.7 实现 douyin_parser（抖音公开页数据解析）
- [x] 2.8 实现 juliang_spider（巨量百应达人版 Playwright 采集）
- [x] 2.9 实现 juliang_shop_spider（巨量百应抖店版 Playwright 采集）
- [x] 2.10 实现 douyin_public spider（抖音公开页 httpx 采集）
- [x] 2.11 实现 APScheduler 定时调度器（读取 config.yaml 配置）
- [x] 2.12 实现 Redis Pub/Sub 采集完成通知和手动触发监听
- [x] 2.13 编写 collector Dockerfile
- [x] 2.14 单元测试：Parser 数据解析、数据去重逻辑

## 3. Spring Boot 后端服务

- [x] 3.1 初始化 Spring Boot 3.x 项目（pom.xml、application.yml、包结构）
- [x] 3.2 配置 MyBatis-Plus、MySQL 连接、Redis 连接
- [x] 3.3 创建实体类和 Mapper（Category、Product、ProductMetric、ProductVideo、ProductScore、CollectTask）
- [x] 3.4 实现品类配置模块（CategoryController、CategoryService、权重修改校验）
- [x] 3.5 实现选品评分算法引擎（四维加权评分、归一化、分类标签规则）
- [x] 3.6 实现 Redis Pub/Sub 监听采集完成消息并触发评分计算
- [x] 3.7 实现商品查询模块（ProductController：hot/rising/blueocean 列表 + 详情 + 视频 + 指标趋势）
- [x] 3.8 实现看板接口（DashboardController：summary 概览 + trend 趋势）
- [x] 3.9 实现采集任务接口（CollectController：任务日志 + 手动触发）
- [x] 3.10 实现 Redis 缓存策略（缓存读写 + 评分完成后刷新）
- [x] 3.11 统一响应格式和异常处理
- [x] 3.12 编写 backend Dockerfile
- [x] 3.13 集成测试：评分算法、API 接口

## 4. Vue 3 前端看板

- [x] 4.1 初始化 Vue 3 + Vite 项目（Element Plus、ECharts、Pinia、Vue Router）
- [x] 4.2 实现全局布局和导航菜单
- [x] 4.3 封装后端 API 调用层（api/目录）
- [x] 4.4 实现 Pinia 状态管理（商品列表、品类配置、看板数据）
- [x] 4.5 实现数据看板首页（概览卡片 + 趋势折线图 + 采集状态 + 60 秒自动刷新）
- [x] 4.6 实现爆品排行页（商品表格 + 点击展开关联视频）
- [x] 4.7 实现预爆品列表页（按增速排序）
- [x] 4.8 实现蓝海监控页（按品类分组 + 品类筛选）
- [x] 4.9 实现品类权重配置页（Slider 组件 + 权重联动 + 保存）
- [x] 4.10 实现采集日志页（任务列表 + 手动触发按钮）
- [x] 4.11 实现商品指标趋势 ECharts 图表组件
- [x] 4.12 实现品类筛选联动（列表页统一筛选组件）
- [x] 4.13 编写 frontend Dockerfile（含 Nginx 配置）

## 5. 联调与验收

- [x] 5.1 启动完整开发环境（docker-compose.dev.yml + 本地服务），验证数据流通
- [x] 5.2 模拟采集数据入库，验证评分算法计算结果
- [x] 5.3 验证前端看板六个页面功能完整性
- [x] 5.4 验证 Redis 缓存和 Pub/Sub 通信正常
- [x] 5.5 验证 Docker Compose 生产环境一键部署
