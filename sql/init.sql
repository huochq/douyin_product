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
    shop_name VARCHAR(100) DEFAULT '' COMMENT '店铺名称',
    shop_id VARCHAR(64) DEFAULT '' COMMENT '店铺ID',
    brand_name VARCHAR(100) DEFAULT '' COMMENT '品牌名称',
    first_category VARCHAR(50) DEFAULT '' COMMENT '一级品类',
    second_category VARCHAR(50) DEFAULT '' COMMENT '二级品类',
    third_category VARCHAR(50) DEFAULT '' COMMENT '三级品类',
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

-- P3: 抖店版商品搜索热度与品类趋势快照
CREATE TABLE IF NOT EXISTS product_shop_metric (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    search_popularity INT DEFAULT 0 COMMENT '搜索热度',
    search_popularity_index INT DEFAULT 0 COMMENT '搜索热度指数(0-100)',
    click_index INT DEFAULT 0 COMMENT '点击指数',
    conversion_index INT DEFAULT 0 COMMENT '转化指数',
    category_trend_score DECIMAL(5,2) DEFAULT 0 COMMENT '品类趋势分数',
    category_trend_direction VARCHAR(20) DEFAULT '' COMMENT '品类趋势方向',
    avg_commission_rate DECIMAL(5,2) DEFAULT 0 COMMENT '品类平均佣金率',
    total_creators INT DEFAULT 0 COMMENT '关联达人总数',
    total_videos INT DEFAULT 0 COMMENT '关联视频总数',
    total_lives INT DEFAULT 0 COMMENT '关联直播总数',
    top_creators_json JSON COMMENT 'Top推广达人排行',
    category_trend_json JSON COMMENT '品类趋势数据',
    snapshot_time DATETIME NOT NULL COMMENT '快照时间',
    UNIQUE INDEX uk_product_snapshot (product_id, snapshot_time),
    INDEX idx_snapshot_time (snapshot_time),
    INDEX idx_search_popularity (search_popularity_index DESC)
) ENGINE=InnoDB COMMENT='抖店版商品搜索热度与品类趋势快照';

-- P3: 商品关联达人排行表
CREATE TABLE IF NOT EXISTS product_creator (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL,
    creator_id VARCHAR(64) NOT NULL,
    creator_name VARCHAR(100),
    creator_avatar VARCHAR(500),
    follower_count INT DEFAULT 0,
    sales_count INT DEFAULT 0,
    gmv DECIMAL(12,2) DEFAULT 0,
    video_count INT DEFAULT 0,
    live_count INT DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE INDEX uk_product_creator (product_id, creator_id),
    INDEX idx_product (product_id),
    INDEX idx_gmv (gmv DESC)
) ENGINE=InnoDB COMMENT='商品关联达人排行表';

-- P4: 竞品达人表
CREATE TABLE IF NOT EXISTS competitor (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    douyin_id VARCHAR(64) NOT NULL UNIQUE COMMENT '竞品抖音号',
    nickname VARCHAR(100),
    avatar VARCHAR(500),
    follower_count INT DEFAULT 0,
    note VARCHAR(500) DEFAULT '',
    is_active TINYINT DEFAULT 1,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='竞品达人表';

-- P4: 竞品橱窗商品表
CREATE TABLE IF NOT EXISTS competitor_product (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    competitor_id BIGINT NOT NULL,
    source_id VARCHAR(64) NOT NULL,
    title VARCHAR(500) NOT NULL,
    price DECIMAL(10,2),
    commission_rate DECIMAL(5,2),
    cover_url VARCHAR(1000),
    first_seen_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    last_seen_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE INDEX uk_competitor_product (competitor_id, source_id),
    INDEX idx_competitor (competitor_id)
) ENGINE=InnoDB COMMENT='竞品橱窗商品表';

-- P4: 竞品视频表
CREATE TABLE IF NOT EXISTS competitor_video (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    competitor_id BIGINT NOT NULL,
    video_id VARCHAR(64) NOT NULL,
    title VARCHAR(500),
    likes INT DEFAULT 0,
    comments INT DEFAULT 0,
    shares INT DEFAULT 0,
    published_at DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE INDEX uk_competitor_video (competitor_id, video_id),
    INDEX idx_competitor (competitor_id)
) ENGINE=InnoDB COMMENT='竞品视频表';

-- 默认品类数据
INSERT INTO category (name, code, weight_sales, weight_conversion, weight_commission, weight_competition, weight_quality) VALUES
('美妆', 'beauty', 40, 25, 20, 15, 15),
('家居', 'home', 40, 25, 20, 15, 15),
('健康', 'health', 40, 25, 20, 15, 15),
('服饰', 'clothing', 40, 25, 20, 15, 15);

-- 达人画像配置表
CREATE TABLE IF NOT EXISTS creator_profile (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL COMMENT '达人名称',
    audience_female_ratio DECIMAL(5,4) DEFAULT 0.87 COMMENT '女性粉丝占比',
    avg_order_price DECIMAL(10,2) DEFAULT 77.00 COMMENT '平均客单价',
    clothing_preference DECIMAL(5,4) DEFAULT 0.39 COMMENT '服装品类偏好占比',
    price_range_ideal_min DECIMAL(10,2) DEFAULT 30.00 COMMENT '理想价格带下限',
    price_range_ideal_max DECIMAL(10,2) DEFAULT 150.00 COMMENT '理想价格带上限',
    price_range_acceptable_min DECIMAL(10,2) DEFAULT 20.00 COMMENT '可接受价格带下限',
    price_range_acceptable_max DECIMAL(10,2) DEFAULT 200.00 COMMENT '可接受价格带上限',
    commission_range_ideal_min DECIMAL(5,2) DEFAULT 20.00 COMMENT '理想佣金率下限',
    commission_range_ideal_max DECIMAL(5,2) DEFAULT 40.00 COMMENT '理想佣金率上限',
    active TINYINT DEFAULT 1 COMMENT '是否启用',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='达人画像配置';

INSERT INTO creator_profile (name, audience_female_ratio, avg_order_price, clothing_preference) VALUES
('小猴哈哈', 0.87, 77.00, 0.39);

-- 内容策略规则配置表
CREATE TABLE IF NOT EXISTS content_strategy_rule (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_keywords JSON NOT NULL COMMENT '匹配关键词列表',
    content_type VARCHAR(50) NOT NULL COMMENT '推荐内容类型',
    content_angle VARCHAR(200) NOT NULL COMMENT '推荐内容角度',
    target_audience VARCHAR(200) NOT NULL COMMENT '目标人群描述',
    visual_score INT DEFAULT 50 COMMENT '视觉表现力基准分(0-100)',
    difficulty_score INT DEFAULT 50 COMMENT '拍摄难度评分(越高越容易, 0-100)',
    priority INT DEFAULT 0 COMMENT '优先级',
    active TINYINT DEFAULT 1,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='内容策略规则配置';

INSERT INTO content_strategy_rule (category_keywords, content_type, content_angle, target_audience, visual_score, difficulty_score, priority) VALUES
('["矫正","护腰","坐垫","矫姿带"]', '测评对比', '办公室场景实测，坐8小时腰不酸', '25-35岁久坐办公女性', 90, 80, 10),
('["美容","护肤","祛痘","美肤","面膜"]', '种草+教程', '28天实测记录，素颜前后对比', '20-35岁护肤需求女性', 85, 70, 10),
('["脱毛","美瞳","染发"]', '开箱+对比', '左右对比/使用前后效果展示', '18-30岁爱美女性', 90, 85, 10),
('["体重秤","充电器","数据线","耳机"]', '开箱测评', '精准度测试/实测对比', '18-35岁年轻用户', 60, 90, 5),
('["内衣","银饰","项链","手链"]', '种草展示', '穿搭展示/上身效果', '20-35岁时尚女性', 70, 75, 5),
('["减脂","足贴","健康","按摩"]', '教程+测评', '使用方法演示+效果记录', '25-40岁健康关注者', 70, 70, 5),
('["美妆","口红","眼影","粉底"]', '教程+种草', '妆前妆后对比/上脸实测', '18-30岁美妆爱好者', 85, 60, 8);

-- product_score 新增决策卡字段
ALTER TABLE product_score
    ADD COLUMN IF NOT EXISTS recommend_level CHAR(1) DEFAULT 'C' COMMENT '推荐等级: A/B/C/D' AFTER match_label,
    ADD COLUMN IF NOT EXISTS portfolio_role VARCHAR(20) DEFAULT '' COMMENT '货盘角色' AFTER recommend_level,
    ADD COLUMN IF NOT EXISTS timing_signal VARCHAR(20) DEFAULT 'stable' COMMENT '时机信号' AFTER portfolio_role,
    ADD COLUMN IF NOT EXISTS action_brief JSON COMMENT '选品决策卡详情' AFTER timing_signal;

-- 更新品类权重（含义变更为运营维度）
UPDATE category SET
    weight_sales = 25,
    weight_conversion = 25,
    weight_commission = 20,
    weight_competition = 15,
    weight_quality = 15
WHERE 1=1;
