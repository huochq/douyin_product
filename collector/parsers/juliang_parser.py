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
                cover_url=row.get("cover_url", ""),
                sales_count=row.get("sales_count", 0),
                promoter_count=row.get("promoter_count", 0),
                category_name=row.get("category_name", ""),
                category_code=row.get("category_code", ""),
                shop_score=row.get("shop_score", 0),
                product_rating=row.get("product_rating", row.get("score", 0)),
                return_rate=row.get("return_rate", 0),
            ))
        return items

    def parse_videos(self, raw: list[dict]) -> list[dict]:
        items = []
        for row in raw:
            author = row.get("author", {})
            items.append(self.normalize_video(
                video_id=row.get("video_id", ""),
                video_url=row.get("video_url", ""),
                author_name=row.get("author_name", author.get("nickname", "")),
                author_id=row.get("author_id", author.get("uid", "")),
                author_douyin_id=row.get("author_douyin_id", author.get("unique_id", "")),
                author_douyin_name=row.get("author_douyin_name", author.get("nickname", "")),
                likes=row.get("likes", row.get("digg_count", 0)),
                comments=row.get("comments", row.get("comment_count", 0)),
                shares=row.get("shares", row.get("share_count", 0)),
                published_at=row.get("published_at", row.get("create_time")),
            ))
        return items
