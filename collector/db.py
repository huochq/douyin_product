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
                   source: str) -> int:
    """插入或更新商品，返回 product id"""
    with conn.cursor() as cur:
        cur.execute(
            "SELECT id FROM product WHERE source_id=%s AND source=%s",
            (source_id, source),
        )
        row = cur.fetchone()
        if row:
            cur.execute(
                """UPDATE product SET title=%s, price=%s, commission_rate=%s,
                   cover_url=%s, category_id=%s, updated_at=%s
                   WHERE id=%s""",
                (title, price, commission_rate, cover_url, category_id, datetime.now(), row["id"]),
            )
            conn.commit()
            return row["id"]
        cur.execute(
            """INSERT INTO product (category_id, source_id, title, price,
               commission_rate, cover_url, source)
               VALUES (%s, %s, %s, %s, %s, %s, %s)""",
            (category_id, source_id, title, price, commission_rate, cover_url, source),
        )
        conn.commit()
        return cur.lastrowid


def insert_metric(conn, product_id: int, sales_count: int,
                  sales_growth_rate: float, conversion_rate: float,
                  competition_score: int, promoter_count: int,
                  snapshot_time: datetime):
    with conn.cursor() as cur:
        cur.execute(
            """INSERT INTO product_metric (product_id, sales_count,
               sales_growth_rate, conversion_rate, competition_score,
               promoter_count, snapshot_time)
               VALUES (%s, %s, %s, %s, %s, %s, %s)""",
            (product_id, sales_count, sales_growth_rate, conversion_rate,
             competition_score, promoter_count, snapshot_time),
        )
        conn.commit()


def insert_video(conn, product_id: int, video_id: str, video_url: str,
                 author_name: str, author_id: str, likes: int,
                 comments: int, shares: int, published_at):
    with conn.cursor() as cur:
        cur.execute(
            """INSERT INTO product_video (product_id, video_id, video_url,
               author_name, author_id, likes, comments, shares, published_at)
               VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s)""",
            (product_id, video_id, video_url, author_name, author_id,
             likes, comments, shares, published_at),
        )
        conn.commit()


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
        conn.commit()
        return cur.lastrowid


def get_category_map(conn) -> dict[str, int]:
    """返回 code -> id 的品类映射"""
    with conn.cursor() as cur:
        cur.execute("SELECT id, code FROM category WHERE is_active=1")
        return {row["code"]: row["id"] for row in cur.fetchall()}


def get_last_snapshot(conn, product_id: int):
    """获取商品最近一条快照"""
    with conn.cursor() as cur:
        cur.execute(
            "SELECT sales_count FROM product_metric WHERE product_id=%s "
            "ORDER BY snapshot_time DESC LIMIT 1",
            (product_id,),
        )
        return cur.fetchone()
