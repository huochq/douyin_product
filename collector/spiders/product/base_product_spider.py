import os
from datetime import datetime
from spiders.product.base_spider import BaseSpider
from db import (
    get_connection, upsert_product, insert_metric, insert_collect_task,
    get_category_map, get_last_snapshot,
)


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
        try:
            cat_map = get_category_map(conn)
            snapshot_time = datetime.now().replace(minute=0, second=0, microsecond=0)

            for item in items:
                category_id = cat_map.get(item.get("category_code", "home"), 1)
                product_id = upsert_product(
                    conn, category_id, item["source_id"], item["title"],
                    item["price"], item["commission_rate"], item["cover_url"],
                    self.source,
                )

                last = get_last_snapshot(conn, product_id)
                last_sales = last["sales_count"] if last else 0
                sales = item.get("sales_count", 0)
                growth = ((sales - last_sales) / last_sales * 100) if last_sales > 0 else 0.0

                insert_metric(
                    conn, product_id, sales, round(growth, 2),
                    0.0, 0, item.get("promoter_count", 0), snapshot_time,
                )
                count += 1

            insert_collect_task(conn, self.name, "success", count, None, started, datetime.now())
            return count
        except Exception as e:
            insert_collect_task(conn, self.name, "failed", count, str(e), started, datetime.now())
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
                             v["comments"], v["shares"], v["published_at"])
        finally:
            conn.close()
