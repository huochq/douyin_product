-- 抖店版增强数据表 — 巨量百应抖店版采集专属数据
-- 执行条件: 已完成 init.sql 初始化

USE douyin_assistant;

-- 商品搜索热度 & 品类趋势快照（每小时一条）
CREATE TABLE IF NOT EXISTS product_shop_metric (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL COMMENT '关联 product.id',
    search_popularity INT DEFAULT 0 COMMENT '搜索热度',
    search_popularity_index INT DEFAULT 0 COMMENT '搜索热度指数(0-100)',
    click_index INT DEFAULT 0 COMMENT '点击指数',
    conversion_index INT DEFAULT 0 COMMENT '转化指数',
    category_trend_score DECIMAL(5,2) DEFAULT 0 COMMENT '品类趋势分数',
    category_trend_direction VARCHAR(20) DEFAULT '' COMMENT '品类趋势方向: up/down/stable',
    avg_commission_rate DECIMAL(5,2) DEFAULT 0 COMMENT '品类平均佣金率',
    total_creators INT DEFAULT 0 COMMENT '关联达人总数',
    total_videos INT DEFAULT 0 COMMENT '关联视频总数',
    total_lives INT DEFAULT 0 COMMENT '关联直播总数',
    top_creators_json JSON COMMENT 'Top 推广达人排行(JSON)',
    category_trend_json JSON COMMENT '品类趋势数据(JSON)',
    snapshot_time DATETIME NOT NULL COMMENT '快照时间(整点)',
    UNIQUE INDEX uk_product_snapshot (product_id, snapshot_time),
    INDEX idx_snapshot_time (snapshot_time),
    INDEX idx_search_popularity (search_popularity_index DESC)
) ENGINE=InnoDB COMMENT='抖店版商品搜索热度与品类趋势快照';

-- 商品关联达人排行表
CREATE TABLE IF NOT EXISTS product_creator (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    product_id BIGINT NOT NULL COMMENT '关联 product.id',
    creator_id VARCHAR(64) NOT NULL COMMENT '达人ID',
    creator_name VARCHAR(100) COMMENT '达人昵称',
    creator_avatar VARCHAR(500) COMMENT '达人头像',
    follower_count INT DEFAULT 0 COMMENT '粉丝数',
    sales_count INT DEFAULT 0 COMMENT '带货销量',
    gmv DECIMAL(12,2) DEFAULT 0 COMMENT '带货GMV',
    video_count INT DEFAULT 0 COMMENT '视频数',
    live_count INT DEFAULT 0 COMMENT '直播数',
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE INDEX uk_product_creator (product_id, creator_id),
    INDEX idx_product (product_id),
    INDEX idx_gmv (gmv DESC)
) ENGINE=InnoDB COMMENT='商品关联达人排行表';

-- 商品表增加抖店版字段
ALTER TABLE product
    ADD COLUMN IF NOT EXISTS shop_name VARCHAR(100) DEFAULT '' COMMENT '店铺名称',
    ADD COLUMN IF NOT EXISTS shop_id VARCHAR(64) DEFAULT '' COMMENT '店铺ID',
    ADD COLUMN IF NOT EXISTS brand_name VARCHAR(100) DEFAULT '' COMMENT '品牌名称',
    ADD COLUMN IF NOT EXISTS first_category VARCHAR(50) DEFAULT '' COMMENT '一级品类',
    ADD COLUMN IF NOT EXISTS second_category VARCHAR(50) DEFAULT '' COMMENT '二级品类',
    ADD COLUMN IF NOT EXISTS third_category VARCHAR(50) DEFAULT '' COMMENT '三级品类';
