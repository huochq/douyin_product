from .base_parser import BaseParser


class DouyinParser(BaseParser):
    """抖音公开页数据解析"""

    def parse_products(self, raw: list[dict]) -> list[dict]:
        items = []
        for row in raw:
            items.append(self.normalize_product(
                source_id=row.get("product_id", ""),
                title=row.get("title", ""),
                price=row.get("price", 0),
                commission_rate=row.get("commission_rate", 0),
                cover_url=row.get("cover_url", ""),
                sales_count=row.get("sales_count", 0),
                promoter_count=row.get("promoter_count", 0),
                category_code=row.get("category_code", "home"),
            ))
        return items

    def parse_videos(self, raw: list[dict]) -> list[dict]:
        items = []
        for row in raw:
            items.append(self.normalize_video(
                video_id=row.get("aweme_id", ""),
                video_url=row.get("share_url", ""),
                author_name=row.get("author", {}).get("nickname", ""),
                author_id=row.get("author", {}).get("uid", ""),
                likes=row.get("statistics", {}).get("digg_count", 0),
                comments=row.get("statistics", {}).get("comment_count", 0),
                shares=row.get("statistics", {}).get("share_count", 0),
                published_at=row.get("create_time"),
            ))
        return items
