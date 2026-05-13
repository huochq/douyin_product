import os
from playwright.sync_api import sync_playwright
from spiders.product.base_product_spider import BaseProductSpider
from parsers.juliang_shop_parser import JuliangShopParser


class JuliangShopSpider(BaseProductSpider):
    """巨量百应抖店版采集器（Playwright 浏览器自动化）"""

    name = "juliang_shop"
    source = "juliang_shop"

    def __init__(self):
        self.parser = JuliangShopParser()

    def fetch(self) -> list[dict]:
        cookie_str = os.getenv("JULIANG_SHOP_COOKIE", "")
        if not cookie_str:
            raise RuntimeError("JULIANG_SHOP_COOKIE 环境变量未设置")

        cookies = []
        for pair in cookie_str.split(";"):
            pair = pair.strip()
            if "=" in pair:
                k, v = pair.split("=", 1)
                cookies.append({"name": k.strip(), "value": v.strip(), "domain": ".jinritemai.com"})

        with sync_playwright() as p:
            browser = p.chromium.launch(headless=True)
            context = browser.new_context()
            context.add_cookies(cookies)
            page = context.new_page()

            page.goto("https://fxg.jinritemai.com/merchant/product/list")
            page.wait_for_load_state("networkidle", timeout=30000)

            if "login" in page.url:
                browser.close()
                raise RuntimeError("巨量百应抖店版登录态已失效，请更新 JULIANG_SHOP_COOKIE")

            rows = []
            try:
                page.wait_for_selector(".product-table", timeout=10000)
                items = page.query_selector_all(".product-row")
                for item in items:
                    row = {
                        "product_id": item.get_attribute("data-product-id") or "",
                        "title": (item.query_selector(".title") or type('', (), {'inner_text': ''})()).inner_text(),
                        "price": (item.query_selector(".price") or type('', (), {'inner_text': '0'})()).inner_text(),
                        "commission_rate": (item.query_selector(".commission") or type('', (), {'inner_text': '0'})()).inner_text(),
                        "cover_url": item.query_selector("img").get_attribute("src") if item.query_selector("img") else "",
                        "sales_count": 0,
                        "promoter_count": 0,
                    }
                    rows.append(row)
            except Exception:
                pass
            finally:
                browser.close()
            return rows

    def parse(self, raw_data: list[dict]) -> list[dict]:
        return self.parser.parse_products(raw_data)
