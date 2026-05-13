-- 抖音带货选品助手 数据库初始化脚本

CREATE DATABASE IF NOT EXISTS douyin_assistant
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE douyin_assistant;

-- 品类配置表
CREATE TABLE IF NOT EXISTS category (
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
) ENGINE=InnoDB COMMENT='品类配置表';

-- 商品表
CREATE TABLE IF NOT EXISTS product (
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
) ENGINE=InnoDB COMMENT='商品表';

-- 商品指标快照表（每小时一条，记录趋势）
CREATE TABLE IF NOT EXISTS product_metric (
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
) ENGINE=InnoDB COMMENT='商品指标快照表';

-- 商品关联视频表
CREATE TABLE IF NOT EXISTS product_video (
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
) ENGINE=InnoDB COMMENT='商品关联视频表';

-- 选品评分表
CREATE TABLE IF NOT EXISTS product_score (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    total_score DECIMAL(5,2) NOT NULL COMMENT '综合评分(0-100)',
    score_detail JSON COMMENT '各维度得分明细',
    product_type ENUM('hot','rising','blueocean') NOT NULL,
    calculated_at DATETIME NOT NULL,
    INDEX idx_type_score (product_type, total_score DESC),
    INDEX idx_calculated (calculated_at)
) ENGINE=InnoDB COMMENT='选品评分表';

-- 采集任务日志表
CREATE TABLE IF NOT EXISTS collect_task (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    spider_name VARCHAR(100) NOT NULL,
    status ENUM('running','success','failed') NOT NULL,
    item_count INT DEFAULT 0,
    error_msg TEXT,
    started_at DATETIME,
    finished_at DATETIME,
    INDEX idx_status (status),
    INDEX idx_started (started_at DESC)
) ENGINE=InnoDB COMMENT='采集任务日志表';

-- 默认品类数据
INSERT INTO category (name, code, weight_sales, weight_conversion, weight_commission, weight_competition) VALUES
('美妆', 'beauty', 25, 25, 25, 25),
('家居', 'home', 25, 25, 25, 25),
('健康', 'health', 25, 25, 25, 25),
('服饰', 'clothing', 25, 25, 25, 25);
