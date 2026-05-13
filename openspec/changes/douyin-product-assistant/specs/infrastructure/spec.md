## ADDED Requirements

### Requirement: 开发环境 Docker Compose
系统 SHALL 提供 docker-compose.dev.yml，仅启动 MySQL 和 Redis 容器，端口避让本机 Dify 服务。

#### Scenario: 启动开发数据库服务
- **WHEN** 执行 `docker-compose -f docker-compose.dev.yml up -d`
- **THEN** 系统 SHALL 启动 MySQL 8.0（端口 3307）和 Redis 7（端口 6380）容器，不影响本机 Dify 服务

### Requirement: 生产环境 Docker Compose
系统 SHALL 提供 docker-compose.yml，编排全部五个服务容器（mysql、redis、backend、collector、frontend）。

#### Scenario: 一键部署生产环境
- **WHEN** 执行 `docker-compose up -d`
- **THEN** 系统 SHALL 按依赖顺序启动所有服务，frontend Nginx 反向代理 /api 到 backend:8080

### Requirement: 数据库初始化
系统 SHALL 提供 SQL 初始化脚本，创建所有数据表和默认品类数据。

#### Scenario: 首次启动数据库初始化
- **WHEN** MySQL 容器首次启动
- **THEN** 系统 SHALL 自动执行初始化 SQL，创建 category、product、product_metric、product_video、product_score、collect_task 六张表，插入默认品类配置

### Requirement: 默认品类数据
系统 SHALL 预置美妆、家居、健康、服饰四个默认品类，各权重均分（各 25）。

#### Scenario: 查看默认品类
- **WHEN** 系统初始化完成
- **THEN** category 表 SHALL 包含 beauty、home、health、clothing 四条记录，每个权重字段值为 25

### Requirement: 环境配置管理
系统 SHALL 使用 .env 文件管理敏感配置，提供 .env.example 模板。

#### Scenario: 配置环境变量
- **WHEN** 用户复制 .env.example 为 .env 并填入实际配置
- **THEN** docker-compose 和各服务 SHALL 正确读取数据库连接、Redis 地址等环境变量

### Requirement: 前端 Nginx 反向代理
系统 SHALL 在生产环境中配置 Nginx 反向代理，将 /api 请求转发到 Spring Boot 后端。

#### Scenario: API 请求代理
- **WHEN** 浏览器访问 http://localhost/api/products/hot
- **THEN** Nginx SHALL 将请求代理到 backend:8080/api/products/hot，返回后端响应

### Requirement: 服务健康检查
系统 SHALL 在 docker-compose.yml 中为各服务配置健康检查。

#### Scenario: 服务异常检测
- **WHEN** MySQL 或 Redis 容器异常退出
- **THEN** Docker SHALL 自动重启该容器，依赖服务等待健康检查通过后再启动
