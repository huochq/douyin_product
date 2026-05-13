import httpx
from spiders.product.base_product_spider import BaseProductSpider
from parsers.douyin_parser import DouyinParser


class DouyinPublicSpider(BaseProductSpider):
    """抖音公开页采集器（httpx 接口抓包）"""

    name = "douyin_public"
    source = "douyin"

    API_URL = "https://www.douyin.com/aweme/v1/web/aweme/detail/"

    def __init__(self):
        self.parser = DouyinParser()
        self.headers = {
            "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                          "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
            "Referer": "https://www.douyin.com/",
        }

    def fetch(self) -> list[dict]:
        """示例：搜索带货商品列表"""
        params = {
            "search_channel": "aweme_general",
            "keyword": "带货好物推荐",
            "count": 20,
            "offset": 0,
        }
        with httpx.Client(headers=self.headers, timeout=30) as client:
            resp = client.get(self.API_URL, params=params)
            if resp.status_code != 200:
                raise RuntimeError(f"抖音接口返回状态码 {resp.status_code}")
            data = resp.json()
            return data.get("data", [])

    def parse(self, raw_data: list[dict]) -> list[dict]:
        return self.parser.parse_products(raw_data)
