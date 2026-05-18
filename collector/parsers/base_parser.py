from abc import ABC, abstractmethod
from typing import Any


class BaseParser(ABC):
    """数据解析基类，按数据源独立实现"""

    @abstractmethod
    def parse_products(self, raw: Any) -> list[dict]:
        """解析商品列表，返回标准化字典"""
        ...

    @abstractmethod
    def parse_videos(self, raw: Any) -> list[dict]:
        """解析关联视频列表"""
        ...

    def normalize_product(self, **kwargs) -> dict:
        """统一商品字段格式"""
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

    def normalize_video(self, **kwargs) -> dict:
        """统一视频字段格式"""
        return {
            "video_id": str(kwargs.get("video_id", "")),
            "video_url": kwargs.get("video_url", ""),
            "author_name": kwargs.get("author_name", ""),
            "author_id": str(kwargs.get("author_id", "")),
            "author_douyin_id": kwargs.get("author_douyin_id", ""),
            "author_douyin_name": kwargs.get("author_douyin_name", ""),
            "likes": int(kwargs.get("likes") or 0),
            "comments": int(kwargs.get("comments") or 0),
            "shares": int(kwargs.get("shares") or 0),
            "published_at": kwargs.get("published_at"),
        }

    def normalize_shop_product(self, **kwargs) -> dict:
        """抖店版商品字段格式 — 包含店铺专属数据"""
        base = self.normalize_product(**kwargs)
        base.update({
            "search_popularity": int(kwargs.get("search_popularity") or 0),
            "search_popularity_index": int(kwargs.get("search_popularity_index") or 0),
            "click_index": int(kwargs.get("click_index") or 0),
            "conversion_index": int(kwargs.get("conversion_index") or 0),
            "shop_name": kwargs.get("shop_name", ""),
            "shop_id": str(kwargs.get("shop_id", "")),
            "brand_name": kwargs.get("brand_name", ""),
            "first_category": kwargs.get("first_category", ""),
            "second_category": kwargs.get("second_category", ""),
            "third_category": kwargs.get("third_category", ""),
            "category_trend_score": float(kwargs.get("category_trend_score") or 0),
            "category_trend_direction": kwargs.get("category_trend_direction", ""),
            "avg_commission_rate": float(kwargs.get("avg_commission_rate") or 0),
            "total_creators": int(kwargs.get("total_creators") or 0),
            "total_videos": int(kwargs.get("total_videos") or 0),
            "total_lives": int(kwargs.get("total_lives") or 0),
            "_top_creators": kwargs.get("_top_creators", []),
            "_category_trend": kwargs.get("_category_trend", []),
        })
        return base

    def normalize_creator_ranking(self, **kwargs) -> dict:
        """达人带货排行数据"""
        return {
            "creator_id": str(kwargs.get("creator_id", "")),
            "creator_name": kwargs.get("creator_name", ""),
            "creator_avatar": kwargs.get("creator_avatar", ""),
            "follower_count": int(kwargs.get("follower_count") or 0),
            "sales_count": int(kwargs.get("sales_count") or 0),
            "gmv": float(kwargs.get("gmv") or 0),
            "video_count": int(kwargs.get("video_count") or 0),
            "live_count": int(kwargs.get("live_count") or 0),
        }
