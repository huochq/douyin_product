import os
import logging
from datetime import datetime
from playwright.sync_api import sync_playwright
from db import (
    get_connection, insert_video, insert_collect_task,
)
from parsers.juliang_parser import JuliangParser

logger = logging.getLogger(__name__)

DETAIL_API_PATTERNS = [
    "buyin.jinritemai.com/api/product/detail",
    "buyin.jinritemai.com/gateway/product/detail",
    "buyin.jinritemai.com/api/product/video",
    "buyin.jinritemai.com/api/daren/video",
]


class JuliangDetailSpider:
    """巨量百应商品详情页采集器 — 采集关联视频和创作者信息"""

    name = "juliang_detail"
    source = "juliang"
    DETAIL_URL = "https://buyin.jinritemai.com/dashboard/product/detail/{product_id}"
    COOKIE_DOMAIN = ".jinritemai.com"

    def __init__(self):
        self.parser = JuliangParser()

    def run(self) -> dict:
        logger.info("Spider '%s' starting", self.name)
        raw_data = self.fetch()
        logger.info("Spider '%s' fetched %d raw items", self.name, len(raw_data))
        count = self.save(raw_data)
        logger.info("Spider '%s' saved %d items", self.name, count)
        return {"spider": self.name, "item_count": count}

    def fetch(self) -> list[dict]:
        cookie_str = os.getenv("JULIANG_COOKIE", "")
        if not cookie_str:
            raise RuntimeError("JULIANG_COOKIE 环境变量未设置")

        cookies = self._parse_cookies(cookie_str)
        product_ids = self._get_recent_product_ids()
        if not product_ids:
            logger.info("No recent products to fetch details for")
            return []

        all_data = []

        with sync_playwright() as p:
            browser = p.chromium.launch(headless=True)
            context = browser.new_context(
                viewport={"width": 1920, "height": 1080},
                user_agent=(
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    "(KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
                ),
            )
            context.add_cookies(cookies)
            page = context.new_page()

            def handle_response(response):
                url = response.url
                if response.status == 200 and any(pat in url for pat in DETAIL_API_PATTERNS):
                    try:
                        data = response.json()
                        api_responses.append(data)
                    except Exception:
                        pass

            page.on("response", handle_response)

            try:
                for pid in product_ids:
                    api_responses = []
                    detail_url = self.DETAIL_URL.format(product_id=pid)
                    try:
                        page.goto(detail_url, wait_until="networkidle", timeout=15000)
                        page.wait_for_timeout(2000)

                        try:
                            video_tab = page.query_selector("text=关联视频")
                            if video_tab:
                                video_tab.click()
                                page.wait_for_timeout(2000)
                        except Exception:
                            pass

                        videos = self._extract_videos(api_responses, pid)
                        all_data.extend(videos)
                    except Exception:
                        logger.warning("Failed to fetch detail for product %s", pid)
                        continue

            finally:
                browser.close()

        logger.info("Juliang detail spider fetched %d video records", len(all_data))
        return all_data

    def save(self, items: list[dict]) -> int:
        if not items:
            return 0

        conn = get_connection()
        started = datetime.now()
        count = 0
        try:
            for item in items:
                product_source_id = item.get("_product_source_id", "")
                if not product_source_id:
                    continue

                with conn.cursor() as cur:
                    cur.execute(
                        "SELECT id FROM product WHERE source_id=%s AND source=%s",
                        (product_source_id, self.source),
                    )
                    row = cur.fetchone()
                if not row:
                    continue

                insert_video(
                    conn, row["id"], item["video_id"], item["video_url"],
                    item["author_name"], item["author_id"], item["likes"],
                    item["comments"], item["shares"], item["published_at"],
                    author_douyin_id=item.get("author_douyin_id", ""),
                    author_douyin_name=item.get("author_douyin_name", ""),
                )
                count += 1

            conn.commit()
            insert_collect_task(conn, self.name, "success", count, None, started, datetime.now())
            conn.commit()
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

    def _get_recent_product_ids(self) -> list[str]:
        conn = get_connection()
        try:
            with conn.cursor() as cur:
                cur.execute(
                    "SELECT source_id FROM product WHERE source='juliang' "
                    "AND updated_at >= DATE_SUB(NOW(), INTERVAL 24 HOUR) "
                    "ORDER BY updated_at DESC LIMIT 100"
                )
                return [row["source_id"] for row in cur.fetchall()]
        finally:
            conn.close()

    def _extract_videos(self, api_responses: list[dict], product_source_id: str) -> list[dict]:
        videos = []
        for resp in api_responses:
            items = (
                resp.get("data", {}).get("video_list", [])
                or resp.get("data", {}).get("videos", [])
                or resp.get("data", {}).get("list", [])
            )
            for item in items:
                author = item.get("author", {})
                videos.append({
                    "_product_source_id": product_source_id,
                    "video_id": item.get("video_id", item.get("aweme_id", "")),
                    "video_url": item.get("video_url", item.get("share_url", "")),
                    "author_name": author.get("nickname", item.get("author_name", "")),
                    "author_id": author.get("uid", item.get("author_id", "")),
                    "author_douyin_id": author.get("douyin_id", author.get("unique_id", "")),
                    "author_douyin_name": author.get("nickname", ""),
                    "likes": item.get("likes", item.get("digg_count", 0)),
                    "comments": item.get("comments", item.get("comment_count", 0)),
                    "shares": item.get("shares", item.get("share_count", 0)),
                    "published_at": item.get("published_at", item.get("create_time")),
                })
        return videos

    def _parse_cookies(self, cookie_str: str) -> list[dict]:
        cookies = []
        for pair in cookie_str.split(";"):
            pair = pair.strip()
            if "=" in pair:
                k, v = pair.split("=", 1)
                cookies.append({
                    "name": k.strip(),
                    "value": v.strip(),
                    "domain": self.COOKIE_DOMAIN,
                    "path": "/",
                })
        return cookies
