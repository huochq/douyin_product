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
    weight_sales INT DEFAULT 40 COMMENT '销量增速权重 (0-100)',
    weight_conversion INT DEFAULT 25 COMMENT '转化率权重 (0-100)',
    weight_commission INT DEFAULT 20 COMMENT '佣金比例权重 (0-100)',
    weight_competition INT DEFAULT 15 COMMENT '竞争热度权重 (0-100)',
    weight_quality INT DEFAULT 15 COMMENT '商品质量权重 (0-100)',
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
    shop_score DECIMAL(3,1) COMMENT '商家体验分(0-5)',
    product_rating DECIMAL(2,1) COMMENT '商品评分(0-5)',
    return_rate DECIMAL(5,2) COMMENT '退货率%',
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
    UNIQUE INDEX uk_product_snapshot (product_id, snapshot_time),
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
    author_douyin_id VARCHAR(64) COMMENT '抖音号',
    author_douyin_name VARCHAR(128) COMMENT '抖音名',
    likes INT DEFAULT 0,
    comments INT DEFAULT 0,
    shares INT DEFAULT 0,
    published_at DATETIME COMMENT '视频发布时间',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE INDEX uk_product_video (product_id, video_id),
    INDEX idx_product (product_id)
) ENGINE=InnoDB COMMENT='商品关联视频表';

-- 选品评分表
CREATE TABLE IF NOT EXISTS product_score (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    total_score DECIMAL(5,2) NOT NULL COMMENT '综合评分(0-100)',
    score_detail JSON COMMENT '各维度得分明细',
    product_type ENUM('hot','rising','blueocean','watch','avoid','low') NOT NULL,
    trend_signal VARCHAR(15) DEFAULT 'none' COMMENT '趋势信号: accelerating/sustained/peaking/declining/none',
    risk_level VARCHAR(10) DEFAULT 'green' COMMENT '风险等级: red/yellow/green',
    risk_detail JSON COMMENT '品质和竞争风险详情',
    action_label VARCHAR(20) COMMENT '行动建议: 立即跟进/提前布局/可以测试/观望/别碰',
    recommend_index INT DEFAULT 0 COMMENT 'P2推荐指数(0-100)',
    match_label VARCHAR(20) DEFAULT '' COMMENT '匹配标签: 强烈推荐/推荐测试/可以关注/低匹配/不推荐',
    calculated_at DATETIME NOT NULL,
    UNIQUE INDEX uk_product_calculated (product_id, calculated_at),
    INDEX idx_type_score (product_type, total_score DESC),
    INDEX idx_calculated (calculated_at),
    INDEX idx_action_label (action_label),
    INDEX idx_recommend (recommend_index DESC)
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
INSERT INTO category (name, code, weight_sales, weight_conversion, weight_commission, weight_competition, weight_quality) VALUES
('美妆', 'beauty', 40, 25, 20, 15, 15),
('家居', 'home', 40, 25, 20, 15, 15),
('健康', 'health', 40, 25, 20, 15, 15),
('服饰', 'clothing', 40, 25, 20, 15, 15);
