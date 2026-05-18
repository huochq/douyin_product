import os
import yaml
import pymysql
from pymysql.cursors import DictCursor
from datetime import datetime


_config = None


def get_config() -> dict:
    global _config
    if _config is None:
        config_path = os.path.join(os.path.dirname(__file__), "config.yaml")
        with open(config_path, "r", encoding="utf-8") as f:
            _config = yaml.safe_load(f)
    return _config


def get_connection():
    cfg = get_config()["database"]
    return pymysql.connect(
        host=os.getenv("COLLECTOR_DB_HOST", cfg["host"]),
        port=int(os.getenv("COLLECTOR_DB_PORT", cfg["port"])),
        user=os.getenv("COLLECTOR_DB_USER", cfg["user"]),
        password=os.getenv("COLLECTOR_DB_PASSWORD", cfg["password"]),
        database=os.getenv("COLLECTOR_DB_NAME", cfg["database"]),
        charset="utf8mb4",
        cursorclass=DictCursor,
        autocommit=False,
    )


def upsert_product(conn, category_id: int, source_id: str, title: str,
                   price: float, commission_rate: float, cover_url: str,
                   source: str, shop_score=None, product_rating=None,
                   return_rate=None, shop_name=None, shop_id=None,
                   brand_name=None, first_category=None,
                   second_category=None, third_category=None) -> int:
    """插入或更新商品，返回 product id（不自动 commit，由调用方统一提交）"""
    with conn.cursor() as cur:
        cur.execute(
            "SELECT id FROM product WHERE source_id=%s AND source=%s",
            (source_id, source),
        )
        row = cur.fetchone()
        if row:
            cur.execute(
                """UPDATE product SET title=%s, price=%s, commission_rate=%s,
                   cover_url=%s, category_id=%s, shop_score=%s, product_rating=%s,
                   return_rate=%s, shop_name=%s, shop_id=%s, brand_name=%s,
                   first_category=%s, second_category=%s, third_category=%s,
                   updated_at=%s
                   WHERE id=%s""",
                (title, price, commission_rate, cover_url, category_id,
                 shop_score, product_rating, return_rate, shop_name, shop_id,
                 brand_name, first_category, second_category, third_category,
                 datetime.now(), row["id"]),
            )
            return row["id"]
        cur.execute(
            """INSERT INTO product (category_id, source_id, title, price,
               commission_rate, cover_url, source, shop_score, product_rating,
               return_rate, shop_name, shop_id, brand_name,
               first_category, second_category, third_category)
               VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s,
                       %s, %s, %s, %s, %s, %s)""",
            (category_id, source_id, title, price, commission_rate, cover_url, source,
             shop_score, product_rating, return_rate, shop_name, shop_id,
             brand_name, first_category, second_category, third_category),
        )
        return cur.lastrowid


def insert_metric(conn, product_id: int, sales_count: int,
                  sales_growth_rate: float, conversion_rate: float,
                  competition_score: int, promoter_count: int,
                  snapshot_time: datetime):
    with conn.cursor() as cur:
        cur.execute(
            """INSERT IGNORE INTO product_metric (product_id, sales_count,
               sales_growth_rate, conversion_rate, competition_score,
               promoter_count, snapshot_time)
               VALUES (%s, %s, %s, %s, %s, %s, %s)""",
            (product_id, sales_count, sales_growth_rate, conversion_rate,
             competition_score, promoter_count, snapshot_time),
        )


def insert_video(conn, product_id: int, video_id: str, video_url: str,
                 author_name: str, author_id: str, likes: int,
                 comments: int, shares: int, published_at,
                 author_douyin_id: str = "", author_douyin_name: str = ""):
    with conn.cursor() as cur:
        cur.execute(
            """INSERT IGNORE INTO product_video (product_id, video_id, video_url,
               author_name, author_id, author_douyin_id, author_douyin_name,
               likes, comments, shares, published_at)
               VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)""",
            (product_id, video_id, video_url, author_name, author_id,
             author_douyin_id, author_douyin_name,
             likes, comments, shares, published_at),
        )


def insert_collect_task(conn, spider_name: str, status: str,
                        item_count: int, error_msg: str,
                        started_at: datetime, finished_at: datetime) -> int:
    with conn.cursor() as cur:
        cur.execute(
            """INSERT INTO collect_task (spider_name, status, item_count,
               error_msg, started_at, finished_at)
               VALUES (%s, %s, %s, %s, %s, %s)""",
            (spider_name, status, item_count, error_msg, started_at, finished_at),
        )
        return cur.lastrowid


def get_category_map(conn) -> dict[str, int]:
    """返回 code -> id 的品类映射"""
    with conn.cursor() as cur:
        cur.execute("SELECT id, code FROM category WHERE is_active=1")
        return {row["code"]: row["id"] for row in cur.fetchall()}


def get_category_name_map(conn) -> dict[str, int]:
    """返回 name -> id 的品类映射（用于 category_name 匹配）"""
    with conn.cursor() as cur:
        cur.execute("SELECT id, name FROM category WHERE is_active=1")
        return {row["name"]: row["id"] for row in cur.fetchall()}


def get_or_create_category(conn, category_name: str) -> int:
    """按名称查找品类，不存在则创建（status=pending）"""
    with conn.cursor() as cur:
        cur.execute("SELECT id FROM category WHERE name=%s", (category_name,))
        row = cur.fetchone()
        if row:
            return row["id"]
        code = category_name.lower().replace(" ", "_")[:20]
        cur.execute(
            """INSERT INTO category (name, code, weight_sales, weight_conversion,
               weight_commission, weight_competition, weight_quality)
               VALUES (%s, %s, 40, 25, 20, 15, 15)""",
            (category_name, code),
        )
        return cur.lastrowid


def get_last_snapshot(conn, product_id: int):
    """获取商品最近一条快照"""
    with conn.cursor() as cur:
        cur.execute(
            "SELECT sales_count FROM product_metric WHERE product_id=%s "
            "ORDER BY snapshot_time DESC LIMIT 1",
            (product_id,),
        )
        return cur.fetchone()


def insert_shop_metric(conn, product_id: int, search_popularity: int,
                       search_popularity_index: int, click_index: int,
                       conversion_index: int, category_trend_score: float,
                       category_trend_direction: str,
                       avg_commission_rate: float, total_creators: int,
                       total_videos: int, total_lives: int,
                       top_creators_json: str, category_trend_json: str,
                       snapshot_time: datetime):
    """插入抖店版搜索热度 & 品类趋势快照"""
    with conn.cursor() as cur:
        cur.execute(
            """INSERT IGNORE INTO product_shop_metric
               (product_id, search_popularity, search_popularity_index,
                click_index, conversion_index, category_trend_score,
                category_trend_direction, avg_commission_rate,
                total_creators, total_videos, total_lives,
                top_creators_json, category_trend_json, snapshot_time)
               VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)""",
            (product_id, search_popularity, search_popularity_index,
             click_index, conversion_index, category_trend_score,
             category_trend_direction, avg_commission_rate,
             total_creators, total_videos, total_lives,
             top_creators_json, category_trend_json, snapshot_time),
        )


def upsert_product_creator(conn, product_id: int, creator_id: str,
                           creator_name: str, creator_avatar: str,
                           follower_count: int, sales_count: int,
                           gmv: float, video_count: int,
                           live_count: int):
    """插入或更新商品关联达人"""
    with conn.cursor() as cur:
        cur.execute(
            "SELECT id FROM product_creator "
            "WHERE product_id=%s AND creator_id=%s",
            (product_id, creator_id),
        )
        row = cur.fetchone()
        if row:
            cur.execute(
                """UPDATE product_creator SET creator_name=%s,
                   creator_avatar=%s, follower_count=%s, sales_count=%s,
                   gmv=%s, video_count=%s, live_count=%s, updated_at=%s
                   WHERE id=%s""",
                (creator_name, creator_avatar, follower_count, sales_count,
                 gmv, video_count, live_count, datetime.now(), row["id"]),
            )
        else:
            cur.execute(
                """INSERT INTO product_creator
                   (product_id, creator_id, creator_name, creator_avatar,
                    follower_count, sales_count, gmv, video_count, live_count)
                   VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s)""",
                (product_id, creator_id, creator_name, creator_avatar,
                 follower_count, sales_count, gmv, video_count, live_count),
            )
