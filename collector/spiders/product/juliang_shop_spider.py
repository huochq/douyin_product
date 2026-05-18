import os
import json
import logging
from datetime import datetime
from playwright.sync_api import sync_playwright
from spiders.product.base_product_spider import BaseProductSpider
from parsers.juliang_shop_parser import JuliangShopParser
from db import (
    get_connection, insert_shop_metric, upsert_product_creator,
)

logger = logging.getLogger(__name__)

# 抖店版 API 端点模式 — 覆盖商品列表、搜索热度、达人排行、品类趋势
SHOP_API_PATTERNS = [
    # 商品列表
    "fxg.jinritemai.com/api/product/list",
    "fxg.jinritemai.com/gateway/product",
    "fxg.jinritemai.com/api/distributor/product",
    # 搜索热度 / 指数
    "fxg.jinritemai.com/api/product/search",
    "fxg.jinritemai.com/api/data/search",
    "fxg.jinritemai.com/api/product/heat",
    "fxg.jinritemai.com/api/product/trend",
    # 达人排行
    "fxg.jinritemai.com/api/daren/rank",
    "fxg.jinritemai.com/api/creator/rank",
    "fxg.jinritemai.com/api/distributor/daren",
    # 品类趋势
    "fxg.jinritemai.com/api/category/trend",
    "fxg.jinritemai.com/api/data/category",
    # 商品详情（含关联达人）
    "fxg.jinritemai.com/api/product/detail",
    "fxg.jinritemai.com/gateway/product/detail",
]

# Chrome 配置路径
CHROME_EXECUTABLE = os.getenv(
    "CHROME_EXECUTABLE",
    r"D:\Program Files\Chrome\Chrome\Application\chrome.exe",
)
CHROME_USER_DATA = os.getenv(
    "CHROME_USER_DATA",
    r"C:\Users\49486\ucd_chrome_profile",
)

MAX_SCROLL_PAGES = 5


class JuliangShopSpider(BaseProductSpider):
    """巨量百应抖店版采集器（Playwright 浏览器自动化 + API 拦截）

    增强功能:
    - 使用本地 Chrome profile 保持登录态
    - 拦截搜索热度指数、达人排行、品类趋势等店铺专属 API
    - 翻页滚动加载更多商品
    - 保存店铺专属指标到 product_shop_metric 表
    - 保存关联达人到 product_creator 表
    """

    name = "juliang_shop"
    source = "juliang_shop"

    ENTRY_URL = "https://fxg.jinritemai.com/merchant/product/list"
    COOKIE_DOMAIN = ".jinritemai.com"

    def __init__(self):
        self.parser = JuliangShopParser()

    def fetch(self) -> list[dict]:
        cookie_str = os.getenv("JULIANG_SHOP_COOKIE", "")

        api_responses = []
        all_products = []

        with sync_playwright() as p:
            launch_args = {
                "headless": True,
            }
            # 优先使用本地 Chrome 可执行文件
            if os.path.exists(CHROME_EXECUTABLE):
                launch_args["executable_path"] = CHROME_EXECUTABLE
                logger.info("Using Chrome at %s", CHROME_EXECUTABLE)

            # 判断是否使用本地 Chrome profile
            use_profile = os.path.isdir(CHROME_USER_DATA)
            if use_profile:
                logger.info("Using Chrome profile at %s", CHROME_USER_DATA)
                context = p.chromium.launch_persistent_context(
                    user_data_dir=CHROME_USER_DATA,
                    **launch_args,
                    viewport={"width": 1920, "height": 1080},
                    user_agent=(
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                        "(KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
                    ),
                    ignore_default_args=["--enable-automation"],
                    args=["--disable-blink-features=AutomationControlled"],
                )
                page = context.new_page()
            else:
                # 降级: 用 cookie 注入
                if not cookie_str:
                    raise RuntimeError(
                        "JULIANG_SHOP_COOKIE 环境变量未设置，"
                        "且 Chrome profile 不可用"
                    )
                browser = p.chromium.launch(**launch_args)
                context = browser.new_context(
                    viewport={"width": 1920, "height": 1080},
                    user_agent=(
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                        "(KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
                    ),
                )
                cookies = self._parse_cookies(cookie_str)
                context.add_cookies(cookies)
                page = context.new_page()

            def handle_response(response):
                url = response.url
                if response.status == 200 and any(pat in url for pat in SHOP_API_PATTERNS):
                    try:
                        data = response.json()
                        data["_intercepted_url"] = url
                        api_responses.append(data)
                        logger.info("Intercepted shop API response from %s", url[:100])
                    except Exception:
                        logger.warning("Failed to parse shop API response from %s", url[:100])

            page.on("response", handle_response)

            try:
                page.goto(self.ENTRY_URL, wait_until="networkidle", timeout=30000)

                if "login" in page.url:
                    raise RuntimeError(
                        "巨量百应抖店版登录态已失效，请更新 JULIANG_SHOP_COOKIE "
                        "或检查 Chrome profile"
                    )

                page.wait_for_timeout(3000)

                # 翻页滚动加载更多
                self._scroll_for_pages(page)

                # 从拦截的 API 响应中提取数据
                all_products = self._extract_from_api_responses(api_responses)

                if not all_products:
                    logger.warning(
                        "API interception yielded no data, "
                        "falling back to DOM scraping"
                    )
                    all_products = self._scrape_dom(page)

            finally:
                context.close()

        logger.info("Juliang shop spider fetched %d products", len(all_products))
        return all_products

    def parse(self, raw_data: list[dict]) -> list[dict]:
        return self.parser.parse_products(raw_data)

    def save(self, items: list[dict]) -> int:
        """扩展 save 逻辑: 除基础商品外，还保存店铺专属指标和达人排行"""
        if not items:
            return 0

        from db import (
            get_connection, upsert_product, insert_metric, insert_video,
            insert_collect_task, get_category_map, get_category_name_map,
            get_or_create_category, get_last_snapshot,
            insert_shop_metric, upsert_product_creator,
        )

        conn = get_connection()
        started = datetime.now()
        count = 0
        dropped = 0
        suspicious = 0
        try:
            cat_code_map = get_category_map(conn)
            cat_name_map = get_category_name_map(conn)
            snapshot_time = datetime.now().replace(
                minute=0, second=0, microsecond=0
            )

            for item in items:
                if not self.parser.is_valid(item):
                    dropped += 1
                    logger.debug(
                        "Dropped invalid item: source_id=%s",
                        item.get("source_id", ""),
                    )
                    continue
                if item.get("_suspicious"):
                    suspicious += 1

                # 品类匹配
                category_id = 1
                cat_name = item.get("category_name", "")
                cat_code = item.get("category_code", "")
                if cat_name and cat_name in cat_name_map:
                    category_id = cat_name_map[cat_name]
                elif cat_name:
                    category_id = get_or_create_category(conn, cat_name)
                elif cat_code and cat_code in cat_code_map:
                    category_id = cat_code_map[cat_code]

                # 品类层级匹配（尝试用二级品类匹配）
                second_cat = item.get("second_category", "")
                if second_cat and category_id == 1 and second_cat in cat_name_map:
                    category_id = cat_name_map[second_cat]

                # 写入/更新商品
                product_id = upsert_product(
                    conn, category_id, item["source_id"], item["title"],
                    item["price"], item["commission_rate"], item["cover_url"],
                    self.source,
                    shop_score=item.get("shop_score"),
                    product_rating=item.get("product_rating"),
                    return_rate=item.get("return_rate"),
                    shop_name=item.get("shop_name"),
                    shop_id=item.get("shop_id"),
                    brand_name=item.get("brand_name"),
                    first_category=item.get("first_category"),
                    second_category=item.get("second_category"),
                    third_category=item.get("third_category"),
                )

                # 写入基础指标快照
                last = get_last_snapshot(conn, product_id)
                last_sales = last["sales_count"] if last else 0
                sales = item.get("sales_count", 0)
                growth = (
                    (sales - last_sales) / last_sales * 100
                    if last_sales > 0
                    else 0.0
                )

                insert_metric(
                    conn, product_id, sales, round(growth, 2),
                    item.get("conversion_rate", 0.0),
                    item.get("competition_score", 0),
                    item.get("promoter_count", 0),
                    snapshot_time,
                )

                # 写入店铺专属指标快照
                top_creators = item.get("_top_creators", [])
                category_trend = item.get("_category_trend", [])

                insert_shop_metric(
                    conn,
                    product_id=product_id,
                    search_popularity=item.get("search_popularity", 0),
                    search_popularity_index=item.get(
                        "search_popularity_index", 0
                    ),
                    click_index=item.get("click_index", 0),
                    conversion_index=item.get("conversion_index", 0),
                    category_trend_score=item.get("category_trend_score", 0),
                    category_trend_direction=item.get(
                        "category_trend_direction", ""
                    ),
                    avg_commission_rate=item.get("avg_commission_rate", 0),
                    total_creators=item.get("total_creators", 0),
                    total_videos=item.get("total_videos", 0),
                    total_lives=item.get("total_lives", 0),
                    top_creators_json=json.dumps(
                        top_creators, ensure_ascii=False
                    ),
                    category_trend_json=json.dumps(
                        category_trend, ensure_ascii=False
                    ),
                    snapshot_time=snapshot_time,
                )

                # 写入关联达人排行
                for creator in top_creators:
                    upsert_product_creator(
                        conn,
                        product_id=product_id,
                        creator_id=creator.get("creator_id", ""),
                        creator_name=creator.get("creator_name", ""),
                        creator_avatar=creator.get("creator_avatar", ""),
                        follower_count=creator.get("follower_count", 0),
                        sales_count=creator.get("sales_count", 0),
                        gmv=creator.get("gmv", 0),
                        video_count=creator.get("video_count", 0),
                        live_count=creator.get("live_count", 0),
                    )

                # 写入关联视频
                for v in item.get("_videos", []):
                    insert_video(
                        conn,
                        product_id,
                        v["video_id"],
                        v["video_url"],
                        v["author_name"],
                        v["author_id"],
                        v["likes"],
                        v["comments"],
                        v["shares"],
                        v["published_at"],
                        author_douyin_id=v.get("author_douyin_id", ""),
                        author_douyin_name=v.get("author_douyin_name", ""),
                    )

                count += 1

            conn.commit()
            error_msg = None
            if dropped or suspicious:
                error_msg = f"dropped={dropped}, suspicious={suspicious}"
            insert_collect_task(
                conn, self.name, "success", count, error_msg,
                started, datetime.now(),
            )
            conn.commit()
            logger.info(
                "Spider '%s' saved %d items (dropped=%d, suspicious=%d)",
                self.name, count, dropped, suspicious,
            )
            return count
        except Exception as e:
            try:
                conn.rollback()
                insert_collect_task(
                    conn, self.name, "failed", count, str(e),
                    started, datetime.now(),
                )
                conn.commit()
            except Exception:
                logger.exception(
                    "Failed to log error for spider '%s'", self.name
                )
            raise
        finally:
            conn.close()

    def _scroll_for_pages(self, page):
        """滚动加载更多商品数据"""
        for i in range(MAX_SCROLL_PAGES):
            page.evaluate("window.scrollTo(0, document.body.scrollHeight)")
            page.wait_for_timeout(2000)
            logger.info("Scrolled page %d/%d", i + 1, MAX_SCROLL_PAGES)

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
        """从拦截到的 API 响应中提取抖店版商品数据（含搜索热度、达人排行等）"""
        products = []
        seen_ids = set()

        for resp in api_responses:
            # 提取商品列表
            items = (
                resp.get("data", {}).get("list", [])
                or resp.get("data", {}).get("products", [])
                or resp.get("data", {}).get("items", [])
            )
            for item in items:
                pid = str(item.get("product_id", item.get("id", "")))
                if pid in seen_ids:
                    continue
                seen_ids.add(pid)

                # 提取搜索热度数据
                search_info = item.get("search_info", {})
                search_heat = item.get("search_heat", {})

                # 提取品类层级
                category_info = item.get("category_info", {})

                # 提取店铺信息
                shop_info = item.get("shop_info", {})

                # 提取达人排行
                daren_list = (
                    item.get("daren_list", [])
                    or item.get("top_promoters", [])
                    or item.get("creator_ranking", [])
                )

                # 提取品类趋势
                category_trend = (
                    item.get("category_trend", [])
                    or item.get("trend_data", [])
                )

                products.append({
                    "product_id": pid,
                    "title": item.get("title", item.get("product_name", "")),
                    "price": item.get("price", 0),
                    "commission_rate": item.get(
                        "commission_rate", item.get("commission", 0)
                    ),
                    "cover_url": item.get("cover_url", item.get("image", "")),
                    "sales_count": item.get(
                        "sales_count", item.get("total_sales", 0)
                    ),
                    "promoter_count": item.get(
                        "promoter_count", item.get("daren_count", 0)
                    ),
                    "category_name": item.get(
                        "category_name", item.get("first_category", "")
                    ),
                    "category_code": item.get("category_code", ""),
                    "shop_score": item.get("shop_score", 0),
                    "product_rating": item.get(
                        "product_rating", item.get("score", 0)
                    ),
                    "return_rate": item.get("return_rate", 0),

                    # 搜索热度指数
                    "search_popularity": item.get(
                        "search_popularity",
                        search_info.get("popularity", 0),
                    ),
                    "search_popularity_index": item.get(
                        "search_popularity_index",
                        search_info.get("index", search_heat.get("heat_index", 0)),
                    ),
                    "click_index": item.get(
                        "click_index",
                        search_info.get("click_index", 0),
                    ),
                    "conversion_index": item.get(
                        "conversion_index",
                        search_info.get("conversion_index", 0),
                    ),

                    # 店铺信息
                    "shop_name": item.get(
                        "shop_name",
                        shop_info.get("shop_name", ""),
                    ),
                    "shop_id": item.get(
                        "shop_id",
                        shop_info.get("shop_id", ""),
                    ),
                    "brand_name": item.get("brand_name", ""),

                    # 品类层级
                    "first_category": item.get(
                        "first_category",
                        category_info.get("first_name", ""),
                    ),
                    "second_category": item.get(
                        "second_category",
                        category_info.get("second_name", ""),
                    ),
                    "third_category": item.get(
                        "third_category",
                        category_info.get("third_name", ""),
                    ),

                    # 品类趋势
                    "category_trend_score": item.get(
                        "category_trend_score", 0
                    ),
                    "category_trend_direction": item.get(
                        "category_trend_direction", ""
                    ),
                    "avg_commission_rate": item.get(
                        "avg_commission_rate",
                        category_info.get("avg_commission_rate", 0),
                    ),

                    # 统计
                    "total_creators": item.get(
                        "total_creators",
                        item.get("creator_count", 0),
                    ),
                    "total_videos": item.get(
                        "total_videos",
                        item.get("video_count", 0),
                    ),
                    "total_lives": item.get(
                        "total_lives",
                        item.get("live_count", 0),
                    ),

                    # 嵌套数据
                    "top_creators": daren_list,
                    "category_trend_list": category_trend,
                })

        return products

    def _scrape_dom(self, page) -> list[dict]:
        """DOM 解析兜底方案"""
        rows = []
        try:
            page.wait_for_selector(
                "[class*='product'], [class*='goods'], [class*='item']",
                timeout=10000,
            )
            items = page.query_selector_all(
                "[class*='product'], [class*='goods'], [class*='item']"
            )
            for item in items[:50]:
                title_el = item.query_selector("[class*='title'], [class*='name']")
                price_el = item.query_selector("[class*='price']")
                img_el = item.query_selector("img")
                rows.append({
                    "product_id": (
                        item.get_attribute("data-product-id")
                        or item.get_attribute("data-id")
                        or ""
                    ),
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
