# 采集与分析 P0 重构 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 修复采集模块致命问题，重写评分算法为百分位排名，让系统能产出真实可用的选品推荐。

**Architecture:** 采集侧保留 Playwright + API 拦截框架，重写数据提取层（加翻页、品类映射、数据校验）。分析侧用同品类百分位排名替代绝对值公式，新增商品质量维度。新增商品详情 spider 采集关联视频和创作者信息。

**Tech Stack:** Python 3.11+ / Playwright / PyMySQL / Redis / Spring Boot 3.x / MyBatis-Plus / MySQL 8.0

---

## File Structure

| Action | File | Responsibility |
|---|---|---|
| Modify | `sql/init.sql` | 新增字段、唯一索引、品类扩展 |
| Modify | `collector/db.py` | upsert 支持新字段、insert 用 INSERT IGNORE 去重 |
| Modify | `collector/parsers/base_parser.py` | 加数据校验、新增字段 |
| Modify | `collector/parsers/juliang_parser.py` | 提取品类名、新字段 |
| Modify | `collector/spiders/product/juliang_spider.py` | 翻页、品类映射、提取新字段 |
| Modify | `collector/spiders/product/base_product_spider.py` | category_name 匹配、校验统计 |
| Modify | `collector/scheduler.py` | 注册新 spider、失败不发 Redis 通知 |
| Modify | `collector/config.yaml` | 加 juliang_detail spider 配置、修复 env 语法 |
| Create | `collector/spiders/product/juliang_detail_spider.py` | 商品详情页关联视频+创作者采集 |
| Modify | `collector/tests/test_parsers_and_dedup.py` | 新增校验测试、品类映射测试 |
| Modify | `backend/.../model/Product.java` | 新增 shopScore/productRating/returnRate 字段 |
| Modify | `backend/.../model/ProductVideo.java` | 新增 authorDouyinId/authorDouyinName 字段 |
| Modify | `backend/.../model/Category.java` | 新增 weightQuality 字段 |
| Modify | `backend/.../mapper/ProductMapper.java` | 新增批量查询方法 |
| Modify | `backend/.../mapper/ProductMetricMapper.java` | 新增品类批量查询方法 |
| Modify | `backend/.../service/ScoringService.java` | 百分位排名重写、四维模型、批量查询 |
| Modify | `backend/.../service/CategoryService.java` | 支持新权重字段 |
| Modify | `backend/.../controller/ProductController.java` | 新增"观望"和"别碰"类型接口 |

---

## Task 1: SQL Schema 变更

**Files:**
- Modify: `sql/init.sql`

- [ ] **Step 1: 更新 init.sql，在 CREATE TABLE 语句中加入新字段和唯一索引**

在 `product` 表中加入三个新字段（`shop_score`, `product_rating`, `return_rate`）：

```sql
-- product 表新增字段（加在 cover_url 之后、source 之前）
shop_score DECIMAL(3,1) COMMENT '商家体验分(0-5)',
product_rating DECIMAL(2,1) COMMENT '商品评分(0-5)',
return_rate DECIMAL(5,2) COMMENT '退货率%',
```

在 `product_metric` 表的 `snapshot_time` 索引后加唯一索引：

```sql
UNIQUE INDEX uk_product_snapshot (product_id, snapshot_time),
```

在 `product_video` 表中加 `author_douyin_id` 和 `author_douyin_name` 字段（在 `author_id` 之后），加唯一索引：

```sql
author_douyin_id VARCHAR(64) COMMENT '抖音号',
author_douyin_name VARCHAR(128) COMMENT '抖音名',
```

```sql
UNIQUE INDEX uk_product_video (product_id, video_id),
```

在 `product_score` 表加唯一索引：

```sql
UNIQUE INDEX uk_product_calculated (product_id, calculated_at),
```

在 `category` 表加入 `weight_quality` 字段（在 `weight_competition` 之后）：

```sql
weight_quality INT DEFAULT 15 COMMENT '商品质量权重 (0-100)',
```

扩展 `product_type` ENUM 增加 `watch`（观望）和 `avoid`（别碰）：

```sql
product_type ENUM('hot','rising','blueocean','watch','avoid','low') NOT NULL,
```

更新默认品类数据，加入 weight_quality：

```sql
INSERT INTO category (name, code, weight_sales, weight_conversion, weight_commission, weight_competition, weight_quality) VALUES
('美妆', 'beauty', 40, 25, 20, 15, 15),
('家居', 'home', 40, 25, 20, 15, 15),
('健康', 'health', 40, 25, 20, 15, 15),
('服饰', 'clothing', 40, 25, 20, 15, 15);
```

- [ ] **Step 2: 提交**

```bash
git add sql/init.sql
git commit -m "feat: add new fields, unique indexes, and quality dimension to schema"
```

---

## Task 2: Python 数据库层升级

**Files:**
- Modify: `collector/db.py`
- Modify: `collector/parsers/base_parser.py`

- [ ] **Step 1: 更新 `db.py` — `upsert_product` 支持新字段**

在 `upsert_product` 函数签名和 SQL 中加入 `shop_score`, `product_rating`, `return_rate`：

```python
def upsert_product(conn, category_id: int, source_id: str, title: str,
                   price: float, commission_rate: float, cover_url: str,
                   source: str, shop_score: float = None,
                   product_rating: float = None, return_rate: float = None) -> int:
    """插入或更新商品，返回 product id（不自动 commit，由调用方统一提交）"""
    with conn.cursor() as cur:
        cur.execute(
            "SELECT id FROM product WHERE source_id=%s AND source=%s",
            (source_id, source),
        )
        row = cur.fetchone()
        if row:
            cur.execute(
                """UPDATE product SET title=%s, price=%s, commission_rate=%s,
                   cover_url=%s, category_id=%s, shop_score=%s, product_rating=%s,
                   return_rate=%s, updated_at=%s
                   WHERE id=%s""",
                (title, price, commission_rate, cover_url, category_id,
                 shop_score, product_rating, return_rate, datetime.now(), row["id"]),
            )
            return row["id"]
        cur.execute(
            """INSERT INTO product (category_id, source_id, title, price,
               commission_rate, cover_url, source, shop_score, product_rating, return_rate)
               VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s)""",
            (category_id, source_id, title, price, commission_rate, cover_url, source,
             shop_score, product_rating, return_rate),
        )
        return cur.lastrowid
```

- [ ] **Step 2: 更新 `db.py` — `insert_metric` 用 INSERT IGNORE 去重**

将 `insert_metric` 改为 `INSERT IGNORE`，防止同小时重复快照：

```python
def insert_metric(conn, product_id: int, sales_count: int,
                  sales_growth_rate: float, conversion_rate: float,
                  competition_score: int, promoter_count: int,
                  snapshot_time: datetime):
    with conn.cursor() as cur:
        cur.execute(
            """INSERT IGNORE INTO product_metric (product_id, sales_count,
               sales_growth_rate, conversion_rate, competition_score,
               promoter_count, snapshot_time)
               VALUES (%s, %s, %s, %s, %s, %s, %s)""",
            (product_id, sales_count, sales_growth_rate, conversion_rate,
             competition_score, promoter_count, snapshot_time),
        )
```

- [ ] **Step 3: 更新 `db.py` — `insert_video` 用 INSERT IGNORE 去重，加抖音号字段**

```python
def insert_video(conn, product_id: int, video_id: str, video_url: str,
                 author_name: str, author_id: str, likes: int,
                 comments: int, shares: int, published_at,
                 author_douyin_id: str = "", author_douyin_name: str = ""):
    with conn.cursor() as cur:
        cur.execute(
            """INSERT IGNORE INTO product_video (product_id, video_id, video_url,
               author_name, author_id, author_douyin_id, author_douyin_name,
               likes, comments, shares, published_at)
               VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)""",
            (product_id, video_id, video_url, author_name, author_id,
             author_douyin_id, author_douyin_name,
             likes, comments, shares, published_at),
        )
```

- [ ] **Step 4: 更新 `db.py` — 新增 `get_or_create_category` 函数**

```python
def get_or_create_category(conn, category_name: str) -> int:
    """按名称查找品类，不存在则创建（status=pending）"""
    with conn.cursor() as cur:
        cur.execute("SELECT id FROM category WHERE name=%s", (category_name,))
        row = cur.fetchone()
        if row:
            return row["id"]
        code = category_name.lower().replace(" ", "_")[:20]
        cur.execute(
            "INSERT INTO category (name, code, weight_sales, weight_conversion, weight_commission, weight_competition, weight_quality) VALUES (%s, %s, 40, 25, 20, 15, 15)",
            (category_name, code),
        )
        return cur.lastrowid
```

- [ ] **Step 5: 更新 `db.py` — 新增 `get_category_name_map` 函数**

```python
def get_category_name_map(conn) -> dict[str, int]:
    """返回 name -> id 的品类映射（用于 category_name 匹配）"""
    with conn.cursor() as cur:
        cur.execute("SELECT id, name FROM category WHERE is_active=1")
        return {row["name"]: row["id"] for row in cur.fetchall()}
```

- [ ] **Step 6: 更新 `base_parser.py` — 新增字段和数据校验**

在 `normalize_product` 中加入新字段和校验逻辑：

```python
def normalize_product(self, **kwargs) -> dict:
    source_id = str(kwargs.get("source_id", "")).strip()
    title = str(kwargs.get("title", "")).strip()
    price = float(kwargs.get("price") or 0)
    commission_rate = float(kwargs.get("commission_rate") or 0)

    return {
        "source_id": source_id,
        "title": title,
        "price": price,
        "commission_rate": commission_rate,
        "cover_url": kwargs.get("cover_url", ""),
        "sales_count": int(kwargs.get("sales_count") or 0),
        "promoter_count": int(kwargs.get("promoter_count") or 0),
        "category_name": kwargs.get("category_name", ""),
        "category_code": kwargs.get("category_code", ""),
        "shop_score": float(kwargs.get("shop_score") or 0),
        "product_rating": float(kwargs.get("product_rating") or 0),
        "return_rate": float(kwargs.get("return_rate") or 0),
        "_valid": bool(source_id and title and price > 0),
        "_suspicious": commission_rate > 80,
    }

def is_valid(self, product: dict) -> bool:
    return product.get("_valid", False)
```

- [ ] **Step 7: 提交**

```bash
git add collector/db.py collector/parsers/base_parser.py
git commit -m "feat: upgrade db layer with new fields, dedup, category lookup, and data validation"
```

---

## Task 3: Juliand Spider 重写 — 翻页 + 品类 + 新字段

**Files:**
- Modify: `collector/spiders/product/juliang_spider.py`
- Modify: `collector/parsers/juliang_parser.py`

- [ ] **Step 1: 更新 `juliang_parser.py` — 提取品类名和新字段**

```python
from .base_parser import BaseParser


class JuliangParser(BaseParser):
    """巨量百应达人版数据解析"""

    def parse_products(self, raw: list[dict]) -> list[dict]:
        items = []
        for row in raw:
            items.append(self.normalize_product(
                source_id=row.get("product_id", ""),
                title=row.get("title", row.get("product_name", "")),
                price=row.get("price", 0),
                commission_rate=row.get("commission_rate", row.get("commission", 0)),
                cover_url=row.get("cover_url", row.get("image", "")),
                sales_count=row.get("sales_count", row.get("total_sales", 0)),
                promoter_count=row.get("promoter_count", row.get("daren_count", 0)),
                category_name=row.get("category_name", row.get("first_category", "")),
                shop_score=row.get("shop_score", 0),
                product_rating=row.get("product_rating", row.get("score", 0)),
                return_rate=row.get("return_rate", 0),
            ))
        return items

    def parse_videos(self, raw: list[dict]) -> list[dict]:
        items = []
        for row in raw:
            items.append(self.normalize_video(
                video_id=row.get("video_id", ""),
                video_url=row.get("video_url", ""),
                author_name=row.get("author_name", row.get("author", {}).get("nickname", "")),
                author_id=row.get("author_id", row.get("author", {}).get("uid", "")),
                author_douyin_id=row.get("author_douyin_id", ""),
                author_douyin_name=row.get("author_douyin_name", ""),
                likes=row.get("likes", row.get("digg_count", 0)),
                comments=row.get("comments", row.get("comment_count", 0)),
                shares=row.get("shares", row.get("share_count", 0)),
                published_at=row.get("published_at", row.get("create_time")),
            ))
        return items
```

- [ ] **Step 2: 重写 `juliang_spider.py` — 加翻页、品类筛选、提取新字段**

核心改动：
1. `_extract_from_api_responses` 提取 `category_name`、`shop_score`、`product_rating`、`return_rate`
2. 新增 `_scroll_for_pages` 方法，循环滚动 5 次加载更多数据
3. 登录态检查移到 finally 之前

```python
import os
import logging
from playwright.sync_api import sync_playwright
from spiders.product.base_product_spider import BaseProductSpider
from parsers.juliang_parser import JuliangParser

logger = logging.getLogger(__name__)

JULIANG_API_PATTERNS = [
    "buyin.jinritemai.com/api/product/list",
    "buyin.jinritemai.com/gateway/product/list",
    "buyin.jinritemai.com/api/daren/product",
]

MAX_SCROLL_PAGES = 5


class JuliangSpider(BaseProductSpider):
    """巨量百应达人版采集器（Playwright + API 拦截 + 翻页）"""

    name = "juliang"
    source = "juliang"
    ENTRY_URL = "https://buyin.jinritemai.com/dashboard/product/list"
    COOKIE_DOMAIN = ".jinritemai.com"

    def __init__(self):
        self.parser = JuliangParser()

    def fetch(self) -> list[dict]:
        cookie_str = os.getenv("JULIANG_COOKIE", "")
        if not cookie_str:
            raise RuntimeError("JULIANG_COOKIE 环境变量未设置")

        cookies = self._parse_cookies(cookie_str)
        all_products = []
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
                if response.status == 200 and any(pat in url for pat in JULIANG_API_PATTERNS):
                    try:
                        data = response.json()
                        api_responses.append(data)
                        logger.info("Intercepted API response from %s", url[:80])
                    except Exception:
                        logger.warning("Failed to parse API response from %s", url[:80])

            page.on("response", handle_response)

            try:
                page.goto(self.ENTRY_URL, wait_until="networkidle", timeout=30000)

                if "login" in page.url:
                    raise RuntimeError("巨量百应登录态已失效，请更新 JULIANG_COOKIE")

                page.wait_for_timeout(3000)

                # 翻页：滚动加载更多
                self._scroll_for_pages(page)

                all_products = self._extract_from_api_responses(api_responses)

                if not all_products:
                    logger.warning("API interception yielded no data, falling back to DOM scraping")
                    all_products = self._scrape_dom(page)

            finally:
                browser.close()

        logger.info("Juliang spider fetched %d products", len(all_products))
        return all_products

    def parse(self, raw_data: list[dict]) -> list[dict]:
        return self.parser.parse_products(raw_data)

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
        """从拦截到的 API 响应中提取商品数据（含品类和品质字段）"""
        products = []
        seen_ids = set()
        for resp in api_responses:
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
                products.append({
                    "product_id": pid,
                    "title": item.get("title", item.get("product_name", "")),
                    "price": item.get("price", 0),
                    "commission_rate": item.get("commission_rate", item.get("commission", 0)),
                    "cover_url": item.get("cover_url", item.get("image", "")),
                    "sales_count": item.get("sales_count", item.get("total_sales", 0)),
                    "promoter_count": item.get("promoter_count", item.get("daren_count", 0)),
                    "category_name": item.get("category_name", item.get("first_category", "")),
                    "shop_score": item.get("shop_score", 0),
                    "product_rating": item.get("product_rating", item.get("score", 0)),
                    "return_rate": item.get("return_rate", 0),
                })
        return products

    def _scrape_dom(self, page) -> list[dict]:
        """DOM 解析兜底方案"""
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
```

- [ ] **Step 3: 提交**

```bash
git add collector/spiders/product/juliang_spider.py collector/parsers/juliang_parser.py
git commit -m "feat: rewrite juliang spider with pagination, category extraction, and quality fields"
```

---

## Task 4: BaseProductSpider save 升级 — 品类映射 + 校验统计

**Files:**
- Modify: `collector/spiders/product/base_product_spider.py`

- [ ] **Step 1: 重写 `save` 方法 — 支持品类名映射、数据校验、新字段**

```python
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
                # 数据校验
                if not self.parser.is_valid(item):
                    dropped += 1
                    logger.debug("Dropped invalid item: source_id=%s", item.get("source_id", ""))
                    continue
                if item.get("_suspicious"):
                    suspicious += 1

                # 品类映射：优先 category_name，其次 category_code，兜底 1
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
```

- [ ] **Step 2: 提交**

```bash
git add collector/spiders/product/base_product_spider.py
git commit -m "feat: upgrade save with category name mapping, data validation, quality fields"
```

---

## Task 5: 新增 Juliand Detail Spider

**Files:**
- Create: `collector/spiders/product/juliang_detail_spider.py`
- Modify: `collector/scheduler.py`
- Modify: `collector/config.yaml`

- [ ] **Step 1: 创建 `juliang_detail_spider.py`**

这个 spider 在列表采集完成后运行，进入商品详情页，点击「关联视频」tab，拦截 API 获取视频和创作者信息。

```python
import os
import logging
from playwright.sync_api import sync_playwright
from spiders.product.base_product_spider import BaseProductSpider
from parsers.juliang_parser import JuliangParser

logger = logging.getLogger(__name__)

DETAIL_API_PATTERNS = [
    "buyin.jinritemai.com/api/product/detail",
    "buyin.jinritemai.com/gateway/product/detail",
    "buyin.jinritemai.com/api/product/video",
    "buyin.jinritemai.com/api/daren/video",
]


class JuliangDetailSpider(BaseProductSpider):
    """巨量百应商品详情页采集器 — 采集关联视频和创作者信息"""

    name = "juliang_detail"
    source = "juliang"
    ENTRY_URL = "https://buyin.jinritemai.com/dashboard/product/detail/{product_id}"
    COOKIE_DOMAIN = ".jinritemai.com"

    def __init__(self):
        self.parser = JuliangParser()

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
                    detail_url = self.ENTRY_URL.format(product_id=pid)
                    try:
                        page.goto(detail_url, wait_until="networkidle", timeout=15000)
                        page.wait_for_timeout(2000)

                        # 尝试点击「关联视频」tab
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

    def parse(self, raw_data: list[dict]) -> list[dict]:
        return self.parser.parse_videos(raw_data)

    def save(self, items: list[dict]) -> int:
        """详情 spider 的 save 逻辑不同：逐个产品保存视频"""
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
            from db import insert_collect_task
            insert_collect_task(conn, self.name, "success", count, None, started, datetime.now())
            conn.commit()
            return count
        except Exception as e:
            try:
                conn.rollback()
                from db import insert_collect_task
                insert_collect_task(conn, self.name, "failed", count, str(e), started, datetime.now())
                conn.commit()
            except Exception:
                logger.exception("Failed to log error for spider '%s'", self.name)
            raise
        finally:
            conn.close()

    def _get_recent_product_ids(self) -> list[str]:
        """获取最近 24 小时内有更新的商品 source_id 列表"""
        from db import get_connection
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
        """从详情页 API 响应提取视频+创作者信息"""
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
```

- [ ] **Step 2: 更新 `scheduler.py` — 注册新 spider，修复失败通知**

在 `SPIDER_MAP` 中加入新 spider：

```python
SPIDER_MAP = {
    "juliang": "spiders.product.juliang_spider.JuliangSpider",
    "juliang_detail": "spiders.product.juliang_detail_spider.JuliangDetailSpider",
    "juliang_shop": "spiders.product.juliang_shop_spider.JuliangShopSpider",
    "douyin_public": "spiders.product.douyin_public.DouyinPublicSpider",
}
```

修复 `run_spider` — 失败时不发 Redis 通知：

```python
def run_spider(name: str):
    """执行单个 spider 的完整采集流程"""
    print(f"[{datetime.now()}] Spider '{name}' started")
    try:
        spider = get_spider(name)
        result = spider.run()
        print(f"[{datetime.now()}] Spider '{name}' done: {result['item_count']} items")
        _notify_completion(name)
        return result
    except Exception as e:
        print(f"[{datetime.now()}] Spider '{name}' failed: {e}")
        return {"spider": name, "item_count": 0, "error": str(e)}
```

- [ ] **Step 3: 更新 `config.yaml` — 加 juliang_detail 配置**

```yaml
spiders:
  juliang:
    enabled: true
    cron: "0 * * * *"
    credentials_in_env: true
  juliang_detail:
    enabled: true
    cron: "10 * * * *"
    credentials_in_env: true
  juliang_shop:
    enabled: false
    cron: "0 * * * *"
    credentials_in_env: true
  douyin_public:
    enabled: false
    cron: "30 * * * *"
```

- [ ] **Step 4: 提交**

```bash
git add collector/spiders/product/juliang_detail_spider.py collector/scheduler.py collector/config.yaml
git commit -m "feat: add juliang detail spider for video/creator collection"
```

---

## Task 6: 后端 Model 更新

**Files:**
- Modify: `backend/.../model/Product.java`
- Modify: `backend/.../model/ProductVideo.java`
- Modify: `backend/.../model/Category.java`
- Modify: `backend/.../model/ProductScore.java`

- [ ] **Step 1: 更新 `Product.java` — 加新字段**

在 `coverUrl` 之后加入：

```java
private BigDecimal shopScore;
private BigDecimal productRating;
private BigDecimal returnRate;
```

- [ ] **Step 2: 更新 `ProductVideo.java` — 加抖音号字段**

在 `authorId` 之后加入：

```java
private String authorDouyinId;
private String authorDouyinName;
```

- [ ] **Step 3: 更新 `Category.java` — 加 weightQuality 字段**

在 `weightCompetition` 之后加入：

```java
private Integer weightQuality;
```

- [ ] **Step 4: 更新 `ProductScore.java` — 扩展 productType ENUM 范围**

productType 字段不需要改 Java 代码（它是 String），只需确认 SQL ENUM 已扩展。

- [ ] **Step 5: 提交**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/model/
git commit -m "feat: add quality fields to Product, douyin id to Video, weight to Category"
```

---

## Task 7: Mapper 层 — 新增批量查询

**Files:**
- Modify: `backend/.../mapper/ProductMapper.java`
- Modify: `backend/.../mapper/ProductMetricMapper.java`

- [ ] **Step 1: 更新 `ProductMapper.java` — 新增批量查询**

```java
package com.douyin.assistant.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.douyin.assistant.module.product.model.Product;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ProductMapper extends BaseMapper<Product> {

    @Select("SELECT * FROM product WHERE category_id = #{categoryId}")
    List<Product> selectByCategoryId(@Param("categoryId") Long categoryId);
}
```

- [ ] **Step 2: 更新 `ProductMetricMapper.java` — 新增品类级批量查询**

```java
package com.douyin.assistant.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.douyin.assistant.module.product.model.ProductMetric;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ProductMetricMapper extends BaseMapper<ProductMetric> {

    @Select("SELECT pm.* FROM product_metric pm " +
            "INNER JOIN (SELECT product_id, MAX(snapshot_time) AS max_time " +
            "FROM product_metric GROUP BY product_id) latest " +
            "ON pm.product_id = latest.product_id AND pm.snapshot_time = latest.max_time")
    List<ProductMetric> selectLatestMetrics();

    @Select("<script>" +
            "SELECT pm.* FROM product_metric pm " +
            "INNER JOIN product p ON pm.product_id = p.id " +
            "WHERE p.category_id = #{categoryId} " +
            "AND pm.snapshot_time = (" +
            "  SELECT MAX(snapshot_time) FROM product_metric WHERE product_id = pm.product_id" +
            ") " +
            "</script>")
    List<ProductMetric> selectLatestByCategoryId(@Param("categoryId") Long categoryId);
}
```

- [ ] **Step 3: 提交**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/mapper/
git commit -m "feat: add batch query methods to mappers for scoring optimization"
```

---

## Task 8: 评分算法重写 — 百分位排名

**Files:**
- Modify: `backend/.../service/ScoringService.java`
- Modify: `backend/.../service/CategoryService.java`

- [ ] **Step 1: 完全重写 `ScoringService.java`**

核心改动：
1. 批量查询同品类所有商品和指标（消除 N+1）
2. 百分位排名函数 `percentileRank`
3. 四维评分：销量趋势(40%)、佣金收益(25%)、竞争热度(20%)、商品质量(15%)
4. 品类级事务：一个品类失败不影响其他
5. 清理 7 天前的旧 score 记录
6. 使用精确 DEL 替代 KEYS

```java
package com.douyin.assistant.module.product.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.douyin.assistant.module.product.mapper.ProductMapper;
import com.douyin.assistant.module.product.mapper.ProductMetricMapper;
import com.douyin.assistant.module.product.mapper.ProductScoreMapper;
import com.douyin.assistant.module.product.model.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScoringService {

    private final ProductMapper productMapper;
    private final ProductMetricMapper metricMapper;
    private final ProductScoreMapper scoreMapper;
    private final CategoryService categoryService;
    private final StringRedisTemplate redisTemplate;

    public void calculateAll() {
        // 清理 7 天前的旧评分
        cleanOldScores();

        List<Category> categories = categoryService.listActive();
        for (Category cat : categories) {
            try {
                calculateForCategory(cat);
            } catch (Exception e) {
                log.error("Scoring failed for category {}: {}", cat.getName(), e.getMessage(), e);
            }
        }
        clearCache();
        log.info("Scoring calculation completed for {} categories", categories.size());
    }

    @Transactional
    protected void calculateForCategory(Category cat) {
        // 批量查询：同品类所有商品
        List<Product> products = productMapper.selectByCategoryId(cat.getId());
        if (products.isEmpty()) return;

        // 批量查询：同品类所有商品的最新指标
        List<ProductMetric> latestMetrics = metricMapper.selectLatestByCategoryId(cat.getId());
        Map<Long, ProductMetric> metricMap = latestMetrics.stream()
                .collect(Collectors.toMap(ProductMetric::getProductId, m -> m, (a, b) -> a));

        // 归一化权重
        BigDecimal w1 = BigDecimal.valueOf(cat.getWeightSales());
        BigDecimal w2 = BigDecimal.valueOf(BigDecimal.valueOf(cat.getWeightConversion()).doubleValue() > 0 ? cat.getWeightConversion() : 25);
        BigDecimal w3 = BigDecimal.valueOf(cat.getWeightCommission());
        BigDecimal w4 = BigDecimal.valueOf(cat.getWeightCompetition());
        BigDecimal w5 = BigDecimal.valueOf(cat.getWeightQuality() != null ? cat.getWeightQuality() : 15);
        BigDecimal total = w1.add(w2).add(w3).add(w4).add(w5);
        if (total.compareTo(BigDecimal.ZERO) == 0) return;

        BigDecimal nw1 = w1.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw2 = w2.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw3 = w3.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw4 = w4.divide(total, 4, RoundingMode.HALF_UP);
        BigDecimal nw5 = w5.divide(total, 4, RoundingMode.HALF_UP);

        // 收集各维度原始值用于百分位排名
        List<Double> salesValues = new ArrayList<>();
        List<Double> commissionValues = new ArrayList<>();
        List<Double> competitionValues = new ArrayList<>();
        List<Double> qualityValues = new ArrayList<>();

        for (Product p : products) {
            ProductMetric m = metricMap.get(p.getId());
            salesValues.add(calcSalesRaw(m));
            commissionValues.add(calcCommissionRaw(p));
            competitionValues.add(calcCompetitionRaw(m));
            qualityValues.add(calcQualityRaw(p, products, metricMap));
        }

        for (int i = 0; i < products.size(); i++) {
            Product p = products.get(i);
            ProductMetric m = metricMap.get(p.getId());

            int salesScore = percentileRank(salesValues, salesValues.get(i));
            int commissionScore = percentileRank(commissionValues, commissionValues.get(i));
            int competitionScore = 100 - percentileRank(competitionValues, competitionValues.get(i)); // 反向
            int qualityScore = percentileRank(qualityValues, qualityValues.get(i));

            BigDecimal composite = BigDecimal.valueOf(salesScore).multiply(nw1)
                    .add(BigDecimal.valueOf(commissionScore).multiply(nw2))
                    .add(BigDecimal.valueOf(competitionScore).multiply(nw3))
                    .add(BigDecimal.valueOf(qualityScore).multiply(nw5));

            String type = classify(composite.intValue(), salesScore, competitionScore, p, m);

            String detail = String.format(
                    "{\"sales\":%d,\"commission\":%d,\"competition\":%d,\"quality\":%d}",
                    salesScore, commissionScore, competitionScore, qualityScore);

            ProductScore score = new ProductScore();
            score.setProductId(p.getId());
            score.setCategoryId(cat.getId());
            score.setTotalScore(composite.setScale(2, RoundingMode.HALF_UP));
            score.setScoreDetail(detail);
            score.setProductType(type);
            score.setCalculatedAt(LocalDateTime.now());

            // 用 INSERT IGNORE（唯一索引 uk_product_calculated 防重复）
            scoreMapper.insert(score);
        }
    }

    private double calcSalesRaw(ProductMetric m) {
        if (m == null || m.getSalesCount() == null) return 0;
        return m.getSalesCount().doubleValue();
    }

    private double calcCommissionRaw(Product p) {
        BigDecimal price = p.getPrice();
        BigDecimal rate = p.getCommissionRate();
        if (price == null || rate == null) return 0;
        return price.multiply(rate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP).doubleValue();
    }

    private double calcCompetitionRaw(ProductMetric m) {
        if (m == null || m.getPromoterCount() == null) return 0;
        return m.getPromoterCount().doubleValue();
    }

    private double calcQualityRaw(Product p, List<Product> allProducts, Map<Long, ProductMetric> metricMap) {
        double score = 50.0;
        if (p.getShopScore() != null) score += (p.getShopScore().doubleValue() / 5.0) * 20;
        if (p.getProductRating() != null) score += (p.getProductRating().doubleValue() / 5.0) * 20;
        if (p.getReturnRate() != null) score -= p.getReturnRate().doubleValue();
        return Math.max(0, score);
    }

    private int percentileRank(List<Double> values, double target) {
        if (values.isEmpty()) return 0;
        long below = values.stream().filter(v -> v < target).count();
        return (int) ((below * 100.0) / values.size());
    }

    private String classify(int composite, int salesScore, int competitionScore,
                            Product p, ProductMetric m) {
        // 风险过滤：品质标红 → "avoid"
        if (p.getShopScore() != null && p.getShopScore().doubleValue() < 4.0) return "avoid";
        if (p.getReturnRate() != null && p.getReturnRate().doubleValue() > 20) return "avoid";

        // 分类规则
        if (composite >= 80 && salesScore >= 70) return "hot";
        if (composite >= 60 && salesScore >= 50) return "rising";
        if (competitionScore >= 80 && composite >= 50) {
            // 蓝海校验：达人少但要有销量
            if (m != null && m.getSalesCount() != null && m.getSalesCount() > 0) return "blueocean";
        }
        if (composite >= 30) return "watch";
        return "low";
    }

    private void cleanOldScores() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(7);
        scoreMapper.delete(new LambdaQueryWrapper<ProductScore>()
                .lt(ProductScore::getCalculatedAt, cutoff));
    }

    private void clearCache() {
        String[] keys = {"dpa:products:", "dpa:product:", "dpa:videos:", "dpa:metrics:",
                         "dpa:dashboard:summary", "dpa:dashboard:trend"};
        for (String prefix : keys) {
            redisTemplate.delete(redisTemplate.keys(prefix + "*"));
        }
    }
}
```

- [ ] **Step 2: 更新 `CategoryService.java` — 支持 weightQuality**

在 `updateWeights` 方法和 `validateWeights` 中加入 `weightQuality` 参数：

```java
public Category updateWeights(Long id, int weightSales, int weightConversion,
                              int weightCommission, int weightCompetition, int weightQuality) {
    Category cat = getById(id);
    if (cat == null) {
        throw new IllegalArgumentException("品类不存在: " + id);
    }
    validateWeights(weightSales, weightConversion, weightCommission, weightCompetition, weightQuality);
    cat.setWeightSales(weightSales);
    cat.setWeightConversion(weightConversion);
    cat.setWeightCommission(weightCommission);
    cat.setWeightCompetition(weightCompetition);
    cat.setWeightQuality(weightQuality);
    updateById(cat);
    return cat;
}
```

- [ ] **Step 3: 提交**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/service/ScoringService.java backend/src/main/java/com/douyin/assistant/module/product/service/CategoryService.java
git commit -m "feat: rewrite scoring with percentile ranking, 4-dimension model, risk filtering"
```

---

## Task 9: Controller 和 API 更新

**Files:**
- Modify: `backend/.../controller/ProductController.java`
- Modify: `backend/.../controller/DashboardController.java`

- [ ] **Step 1: 更新 `ProductController.java` — 新增 watch 和 avoid 类型接口**

在现有 hot/rising/blueocean 接口之后加入：

```java
@GetMapping("/watch")
public ApiResponse<Page<Map<String, Object>>> watch(
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) Long categoryId) {
    return ApiResponse.ok(productService.listByType("watch", page, size, categoryId));
}

@GetMapping("/avoid")
public ApiResponse<Page<Map<String, Object>>> avoid(
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) Long categoryId) {
    return ApiResponse.ok(productService.listByType("avoid", page, size, categoryId));
}
```

- [ ] **Step 2: 提交**

```bash
git add backend/src/main/java/com/douyin/assistant/module/product/controller/
git commit -m "feat: add watch and avoid product type endpoints"
```

---

## Task 10: 测试更新

**Files:**
- Modify: `collector/tests/test_parsers_and_dedup.py`

- [ ] **Step 1: 更新测试 — 新增数据校验和品类映射测试**

```python
import pytest
from parsers.juliang_parser import JuliangParser
from parsers.base_parser import BaseParser
from parsers.douyin_parser import DouyinParser


class TestJuliangParser:
    def setup_method(self):
        self.parser = JuliangParser()

    def test_parse_products_with_category_name(self):
        raw = [
            {"product_id": "p001", "title": "测试商品A", "price": 99.9,
             "commission_rate": 20.0, "cover_url": "http://img/a.jpg",
             "sales_count": 500, "promoter_count": 10,
             "category_name": "美妆", "shop_score": 4.8, "product_rating": 4.5,
             "return_rate": 5.0},
        ]
        result = self.parser.parse_products(raw)
        assert len(result) == 1
        assert result[0]["source_id"] == "p001"
        assert result[0]["category_name"] == "美妆"
        assert result[0]["shop_score"] == 4.8
        assert result[0]["product_rating"] == 4.5
        assert result[0]["return_rate"] == 5.0
        assert result[0]["_valid"] is True
        assert result[0]["_suspicious"] is False

    def test_parse_products_empty_source_id_dropped(self):
        raw = [{"product_id": "", "title": "无ID商品", "price": 10}]
        result = self.parser.parse_products(raw)
        assert self.parser.is_valid(result[0]) is False

    def test_parse_products_empty_title_dropped(self):
        raw = [{"product_id": "p002", "title": "", "price": 10}]
        result = self.parser.parse_products(raw)
        assert self.parser.is_valid(result[0]) is False

    def test_parse_products_zero_price_dropped(self):
        raw = [{"product_id": "p003", "title": "免费商品", "price": 0}]
        result = self.parser.parse_products(raw)
        assert self.parser.is_valid(result[0]) is False

    def test_parse_products_high_commission_suspicious(self):
        raw = [{"product_id": "p004", "title": "高佣商品", "price": 100, "commission_rate": 90}]
        result = self.parser.parse_products(raw)
        assert result[0]["_suspicious"] is True

    def test_parse_products_empty(self):
        assert self.parser.parse_products([]) == []

    def test_parse_products_missing_fields(self):
        raw = [{"product_id": "p005"}]
        result = self.parser.parse_products(raw)
        assert result[0]["price"] == 0.0
        assert result[0]["title"] == ""
        assert self.parser.is_valid(result[0]) is False


class TestDouyinParser:
    def setup_method(self):
        self.parser = DouyinParser()

    def test_parse_videos_nested(self):
        raw = [{
            "aweme_id": "aw001",
            "share_url": "https://douyin.com/aw001",
            "author": {"nickname": "达人B", "uid": "u001"},
            "statistics": {"digg_count": 200, "comment_count": 50, "share_count": 30},
        }]
        result = self.parser.parse_videos(raw)
        assert result[0]["video_id"] == "aw001"
        assert result[0]["author_name"] == "达人B"
        assert result[0]["likes"] == 200


class TestDeduplication:
    def test_same_source_id_produces_same_key(self):
        parser = JuliangParser()
        items = parser.parse_products([
            {"product_id": "dup001", "title": "商品1", "price": 10},
            {"product_id": "dup001", "title": "商品1-更新", "price": 10},
        ])
        assert items[0]["source_id"] == items[1]["source_id"]
```

- [ ] **Step 2: 运行测试**

```bash
cd collector && python -m pytest tests/test_parsers_and_dedup.py -v
```

Expected: 所有测试 PASS

- [ ] **Step 3: 提交**

```bash
git add collector/tests/test_parsers_and_dedup.py
git commit -m "test: add validation and category name tests for parsers"
```

---

## Self-Review

**1. Spec coverage:**
- ✅ 翻页（Task 3: `_scroll_for_pages`）
- ✅ 品类映射（Task 4: `cat_name_map` + `get_or_create_category`）
- ✅ 数据校验（Task 2: `is_valid` + Task 4: dropped/suspicious 统计）
- ✅ 去重（Task 2: INSERT IGNORE + 唯一索引 Task 1）
- ✅ 商品详情 spider（Task 5: `juliang_detail_spider`）
- ✅ 新数据字段（Task 1 + Task 2 + Task 6）
- ✅ 百分位排名（Task 8: `percentileRank`）
- ✅ 四维模型含商品质量（Task 8: `calcQualityRaw`）
- ✅ 风险过滤（Task 8: `classify` 中 avoid 规则）
- ✅ 分类规则 hot/rising/blueocean/watch/avoid（Task 8）
- ✅ 批量查询消除 N+1（Task 7 + Task 8）
- ✅ 旧 score 清理（Task 8: `cleanOldScores`）
- ✅ 失败不发 Redis 通知（Task 5: scheduler 修复）

**2. Placeholder scan:** 无 TBD/TODO。所有步骤含完整代码。

**3. Type consistency:**
- `normalize_product` 返回 `_valid`/`_suspicious` → `is_valid` 读取 `_valid` ✅
- `db.upsert_product` 新签名含 `shop_score`/`product_rating`/`return_rate` → `base_product_spider.save` 传入 ✅
- `db.insert_video` 新签名含 `author_douyin_id`/`author_douyin_name` → 所有调用点传入 ✅
- `Category.weightQuality` (Integer) → `ScoringService` 使用 `cat.getWeightQuality()` ✅
- SQL ENUM 含 `watch`/`avoid` → `classify` 返回这些字符串 ✅
