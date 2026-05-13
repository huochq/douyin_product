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
        return {
            "source_id": str(kwargs.get("source_id", "")),
            "title": kwargs.get("title", ""),
            "price": float(kwargs.get("price") or 0),
            "commission_rate": float(kwargs.get("commission_rate") or 0),
            "cover_url": kwargs.get("cover_url", ""),
            "sales_count": int(kwargs.get("sales_count") or 0),
            "promoter_count": int(kwargs.get("promoter_count") or 0),
            "category_code": kwargs.get("category_code", "home"),
        }

    def normalize_video(self, **kwargs) -> dict:
        """统一视频字段格式"""
        return {
            "video_id": str(kwargs.get("video_id", "")),
            "video_url": kwargs.get("video_url", ""),
            "author_name": kwargs.get("author_name", ""),
            "author_id": str(kwargs.get("author_id", "")),
            "likes": int(kwargs.get("likes") or 0),
            "comments": int(kwargs.get("comments") or 0),
            "shares": int(kwargs.get("shares") or 0),
            "published_at": kwargs.get("published_at"),
        }
