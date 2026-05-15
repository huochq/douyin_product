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
