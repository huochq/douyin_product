import os
import json
from playwright.sync_api import sync_playwright
from spiders.product.base_product_spider import BaseProductSpider
from parsers.juliang_parser import JuliangParser


class JuliangSpider(BaseProductSpider):
    """巨量百应达人版采集器（Playwright 浏览器自动化）"""

    name = "juliang"
    source = "juliang"

    def __init__(self):
        self.parser = JuliangParser()

    def fetch(self) -> list[dict]:
        cookie_str = os.getenv("JULIANG_COOKIE", "")
        if not cookie_str:
            raise RuntimeError("JULIANG_COOKIE 环境变量未设置")

        cookies = []
        for pair in cookie_str.split(";"):
            pair = pair.strip()
            if "=" in pair:
                k, v = pair.split("=", 1)
                cookies.append({"name": k.strip(), "value": v.strip(), "domain": ".oceanengine.com"})

        with sync_playwright() as p:
            browser = p.chromium.launch(headless=True)
            context = browser.new_context()
            context.add_cookies(cookies)
            page = context.new_page()

            page.goto("https://buyin.jinritemai.com/dashboard/product/list")
            page.wait_for_load_state("networkidle", timeout=30000)

            # 检查是否跳转到登录页
            if "login" in page.url:
                browser.close()
                raise RuntimeError("巨量百应登录态已失效，请更新 JULIANG_COOKIE")

            rows = []
            try:
                page.wait_for_selector(".product-list-table", timeout=10000)
                items = page.query_selector_all(".product-item")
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
                # 页面结构可能变化，返回空列表
                pass
            finally:
                browser.close()
            return rows

    def parse(self, raw_data: list[dict]) -> list[dict]:
        return self.parser.parse_products(raw_data)
