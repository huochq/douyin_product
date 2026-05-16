import os
import json
import logging
from playwright.sync_api import sync_playwright
from spiders.product.base_product_spider import BaseProductSpider
from parsers.douyin_parser import DouyinParser

logger = logging.getLogger(__name__)

# 抖音搜索 API 端点模式
DOUYIN_API_PATTERNS = [
    "www.douyin.com/aweme/v1/web/search/item/",
    "www.douyin.com/aweme/v1/web/search/product/",
    "www.douyin.com/aweme/v1/general/search/",
    "www.douyin.com/api/v2/web/search/",
]


class DouyinPublicSpider(BaseProductSpider):
    """抖音公开页采集器（Playwright + API 拦截）"""

    name = "douyin_public"
    source = "douyin"

    SEARCH_URL = "https://www.douyin.com/search/{keyword}"

    def __init__(self):
        self.parser = DouyinParser()
        self.keyword = os.getenv("DOUYIN_KEYWORD", "带货好物推荐")

    def fetch(self) -> list[dict]:
        api_responses = []

        with sync_playwright() as p:
            browser = p.chromium.launch(headless=True)
            context = browser.new_context(
                viewport={"width": 1920, "height": 1080},
                user_agent=(
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    "(KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
                ),
            )
            page = context.new_page()

            def handle_response(response):
                url = response.url
                if response.status == 200 and any(pat in url for pat in DOUYIN_API_PATTERNS):
                    try:
                        data = response.json()
                        api_responses.append(data)
                        logger.info("Intercepted Douyin API response from %s", url[:80])
                    except Exception:
                        logger.warning("Failed to parse Douyin API response from %s", url[:80])

            page.on("response", handle_response)

            try:
                search_url = self.SEARCH_URL.format(keyword=self.keyword)
                page.goto(search_url, wait_until="networkidle", timeout=30000)
                page.wait_for_timeout(3000)

                # 滚动加载更多内容
                for _ in range(3):
                    page.evaluate("window.scrollBy(0, 1000)")
                    page.wait_for_timeout(1500)

                all_items = self._extract_from_api_responses(api_responses)

                if not all_items:
                    logger.warning("API interception yielded no data, falling back to DOM scraping")
                    all_items = self._scrape_dom(page)

            finally:
                browser.close()

        logger.info("Douyin public spider fetched %d items", len(all_items))
        return all_items

    def parse(self, raw_data: list[dict]) -> list[dict]:
        products = self.parser.parse_products(raw_data)
        videos = self.parser.parse_videos(raw_data)
        for i, p in enumerate(products):
            if i < len(videos):
                p["_videos"] = [videos[i]]
        return products

    def _extract_from_api_responses(self, api_responses: list[dict]) -> list[dict]:
        items = []
        for resp in api_responses:
            # 适配多种抖音搜索响应结构
            raw_list = (
                resp.get("data", {}).get("list", [])
                or resp.get("data", {}).get("data", [])
                or resp.get("data", {}).get("items", [])
            )
            for item in raw_list:
                aweme = item.get("aweme_info", item)
                if not aweme:
                    continue
                items.append(aweme)
        return items

    def _scrape_dom(self, page) -> list[dict]:
        """DOM 兜底：从搜索结果页面提取视频/商品信息"""
        items = []
        try:
            cards = page.query_selector_all("[class*='video'], [class*='card'], [class*='result']")
            for card in cards[:30]:
                title_el = card.query_selector("[class*='title'], [class*='desc']")
                author_el = card.query_selector("[class*='author'], [class*='nickname']")
                link_el = card.query_selector("a[href*='video']")

                video_url = link_el.get_attribute("href") if link_el else ""
                video_id = ""
                if "video/" in video_url:
                    video_id = video_url.split("video/")[-1].split("?")[0].split("/")[0]

                items.append({
                    "aweme_id": video_id,
                    "desc": title_el.inner_text() if title_el else "",
                    "author": {"nickname": author_el.inner_text() if author_el else ""},
                    "statistics": {"digg_count": 0, "comment_count": 0, "share_count": 0},
                    "video_url": video_url,
                })
        except Exception:
            logger.exception("DOM scraping failed")
        return items
