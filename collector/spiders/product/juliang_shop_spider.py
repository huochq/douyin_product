import os
import json
import logging
from playwright.sync_api import sync_playwright
from spiders.product.base_product_spider import BaseProductSpider
from parsers.juliang_shop_parser import JuliangShopParser

logger = logging.getLogger(__name__)

# 抖店版 API 端点模式
SHOP_API_PATTERNS = [
    "fxg.jinritemai.com/api/product/list",
    "fxg.jinritemai.com/gateway/product",
    "fxg.jinritemai.com/api/distributor/product",
]


class JuliangShopSpider(BaseProductSpider):
    """巨量百应抖店版采集器（Playwright 浏览器自动化 + API 拦截）"""

    name = "juliang_shop"
    source = "juliang_shop"

    ENTRY_URL = "https://fxg.jinritemai.com/merchant/product/list"
    COOKIE_DOMAIN = ".jinritemai.com"

    def __init__(self):
        self.parser = JuliangShopParser()

    def fetch(self) -> list[dict]:
        cookie_str = os.getenv("JULIANG_SHOP_COOKIE", "")
        if not cookie_str:
            raise RuntimeError("JULIANG_SHOP_COOKIE 环境变量未设置")

        cookies = self._parse_cookies(cookie_str)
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
            context.add_cookies(cookies)
            page = context.new_page()

            def handle_response(response):
                url = response.url
                if response.status == 200 and any(pat in url for pat in SHOP_API_PATTERNS):
                    try:
                        data = response.json()
                        api_responses.append(data)
                        logger.info("Intercepted shop API response from %s", url[:80])
                    except Exception:
                        logger.warning("Failed to parse shop API response from %s", url[:80])

            page.on("response", handle_response)

            try:
                page.goto(self.ENTRY_URL, wait_until="networkidle", timeout=30000)

                if "login" in page.url:
                    raise RuntimeError("巨量百应抖店版登录态已失效，请更新 JULIANG_SHOP_COOKIE")

                page.wait_for_timeout(3000)

                all_products = self._extract_from_api_responses(api_responses)

                if not all_products:
                    logger.warning("API interception yielded no data, falling back to DOM scraping")
                    all_products = self._scrape_dom(page)

            finally:
                browser.close()

        logger.info("Juliang shop spider fetched %d products", len(all_products))
        return all_products

    def parse(self, raw_data: list[dict]) -> list[dict]:
        return self.parser.parse_products(raw_data)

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

    def _extract_from_api_responses(self, api_responses: list[dict]) -> list[dict]:
        products = []
        for resp in api_responses:
            items = (
                resp.get("data", {}).get("list", [])
                or resp.get("data", {}).get("products", [])
                or resp.get("data", {}).get("items", [])
            )
            for item in items:
                products.append({
                    "product_id": str(item.get("product_id", item.get("id", ""))),
                    "title": item.get("title", item.get("product_name", "")),
                    "price": item.get("price", 0),
                    "commission_rate": item.get("commission_rate", item.get("commission", 0)),
                    "cover_url": item.get("cover_url", item.get("image", "")),
                    "sales_count": item.get("sales_count", item.get("total_sales", 0)),
                    "promoter_count": item.get("promoter_count", item.get("daren_count", 0)),
                })
        return products

    def _scrape_dom(self, page) -> list[dict]:
        rows = []
        try:
            page.wait_for_selector("[class*='product'], [class*='goods'], [class*='item']", timeout=10000)
            items = page.query_selector_all("[class*='product'], [class*='goods'], [class*='item']")
            for item in items[:50]:
                title_el = item.query_selector("[class*='title'], [class*='name']")
                price_el = item.query_selector("[class*='price']")
                img_el = item.query_selector("img")
                rows.append({
                    "product_id": item.get_attribute("data-product-id") or item.get_attribute("data-id") or "",
                    "title": title_el.inner_text() if title_el else "",
                    "price": price_el.inner_text() if price_el else "0",
                    "commission_rate": 0,
                    "cover_url": img_el.get_attribute("src") if img_el else "",
                    "sales_count": 0,
                    "promoter_count": 0,
                })
        except Exception:
            logger.exception("DOM scraping failed")
        return rows
