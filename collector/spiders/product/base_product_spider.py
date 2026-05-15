import logging
from datetime import datetime
from spiders.product.base_spider import BaseSpider
from db import (
    get_connection, upsert_product, insert_metric, insert_video,
    insert_collect_task, get_category_map, get_category_name_map,
    get_or_create_category, get_last_snapshot,
)

logger = logging.getLogger(__name__)


class BaseProductSpider(BaseSpider):
    """商品采集器基类，封装通用的 save 逻辑和任务日志"""

    source: str = "base"
    parser = None

    def save(self, items: list[dict]) -> int:
        if not items:
            return 0

        conn = get_connection()
        started = datetime.now()
        count = 0
        dropped = 0
        suspicious = 0
        try:
            cat_code_map = get_category_map(conn)
            cat_name_map = get_category_name_map(conn)
            snapshot_time = datetime.now().replace(minute=0, second=0, microsecond=0)

            for item in items:
                if not self.parser.is_valid(item):
                    dropped += 1
                    logger.debug("Dropped invalid item: source_id=%s", item.get("source_id", ""))
                    continue
                if item.get("_suspicious"):
                    suspicious += 1

                category_id = 1
                cat_name = item.get("category_name", "")
                cat_code = item.get("category_code", "")
                if cat_name and cat_name in cat_name_map:
                    category_id = cat_name_map[cat_name]
                elif cat_name:
                    category_id = get_or_create_category(conn, cat_name)
                elif cat_code and cat_code in cat_code_map:
                    category_id = cat_code_map[cat_code]

                product_id = upsert_product(
                    conn, category_id, item["source_id"], item["title"],
                    item["price"], item["commission_rate"], item["cover_url"],
                    self.source,
                    shop_score=item.get("shop_score"),
                    product_rating=item.get("product_rating"),
                    return_rate=item.get("return_rate"),
                )

                last = get_last_snapshot(conn, product_id)
                last_sales = last["sales_count"] if last else 0
                sales = item.get("sales_count", 0)
                growth = ((sales - last_sales) / last_sales * 100) if last_sales > 0 else 0.0

                insert_metric(
                    conn, product_id, sales, round(growth, 2),
                    item.get("conversion_rate", 0.0),
                    item.get("competition_score", 0),
                    item.get("promoter_count", 0),
                    snapshot_time,
                )

                for v in item.get("_videos", []):
                    insert_video(
                        conn, product_id, v["video_id"], v["video_url"],
                        v["author_name"], v["author_id"], v["likes"],
                        v["comments"], v["shares"], v["published_at"],
                        author_douyin_id=v.get("author_douyin_id", ""),
                        author_douyin_name=v.get("author_douyin_name", ""),
                    )

                count += 1

            conn.commit()
            error_msg = None
            if dropped or suspicious:
                error_msg = f"dropped={dropped}, suspicious={suspicious}"
            insert_collect_task(conn, self.name, "success", count, error_msg, started, datetime.now())
            conn.commit()
            logger.info("Spider '%s' saved %d items (dropped=%d, suspicious=%d)",
                        self.name, count, dropped, suspicious)
            return count
        except Exception as e:
            try:
                conn.rollback()
                insert_collect_task(conn, self.name, "failed", count, str(e), started, datetime.now())
                conn.commit()
            except Exception:
                logger.exception("Failed to log error for spider '%s'", self.name)
            raise
        finally:
            conn.close()

    def save_videos(self, product_source_id: str, videos: list[dict]):
        if not videos:
            return
        conn = get_connection()
        try:
            with conn.cursor() as cur:
                cur.execute(
                    "SELECT id FROM product WHERE source_id=%s AND source=%s",
                    (product_source_id, self.source),
                )
                row = cur.fetchone()
            if not row:
                return
            for v in videos:
                insert_video(conn, row["id"], v["video_id"], v["video_url"],
                             v["author_name"], v["author_id"], v["likes"],
                             v["comments"], v["shares"], v["published_at"],
                             author_douyin_id=v.get("author_douyin_id", ""),
                             author_douyin_name=v.get("author_douyin_name", ""))
            conn.commit()
        except Exception:
            conn.rollback()
            logger.exception("Failed to save videos for product %s", product_source_id)
            raise
        finally:
            conn.close()
