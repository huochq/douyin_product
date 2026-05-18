from .base_parser import BaseParser


class JuliangShopParser(BaseParser):
    """巨量百应抖店版数据解析 — 增强版，捕获店铺专属数据字段"""

    def parse_products(self, raw: list[dict]) -> list[dict]:
        items = []
        for row in raw:
            # 提取达人带货排行数据（Top 推广达人）
            top_creators = self._extract_top_creators(row)

            # 提取品类趋势数据
            category_trend = self._extract_category_trend(row)

            item = self.normalize_shop_product(
                # 基础字段
                source_id=row.get("product_id", row.get("id", "")),
                title=row.get("title", row.get("product_name", "")),
                price=row.get("price", 0),
                commission_rate=row.get("commission_rate", row.get("commission", 0)),
                cover_url=row.get("cover_url", row.get("image", "")),
                sales_count=row.get("sales_count", row.get("total_sales", 0)),
                promoter_count=row.get("promoter_count", row.get("daren_count", 0)),
                category_name=row.get("category_name", row.get("first_category", "")),
                category_code=row.get("category_code", ""),
                shop_score=row.get("shop_score", 0),
                product_rating=row.get("product_rating", row.get("score", 0)),
                return_rate=row.get("return_rate", 0),

                # 抖店版搜索热度指数
                search_popularity=row.get("search_popularity", 0),
                search_popularity_index=row.get("search_popularity_index",
                                                row.get("search_heat", 0)),
                click_index=row.get("click_index", 0),
                conversion_index=row.get("conversion_index", 0),

                # 店铺信息
                shop_name=row.get("shop_name", ""),
                shop_id=row.get("shop_id", row.get("shop_id_str", "")),
                brand_name=row.get("brand_name", ""),

                # 品类层级
                first_category=row.get("first_category",
                                       row.get("category_first_name", "")),
                second_category=row.get("second_category",
                                        row.get("category_second_name", "")),
                third_category=row.get("third_category",
                                       row.get("category_third_name", "")),

                # 品类趋势数据
                category_trend_score=row.get("category_trend_score", 0),
                category_trend_direction=row.get("category_trend_direction", ""),
                avg_commission_rate=row.get("avg_commission_rate", 0),

                # 达人/视频/直播统计
                total_creators=row.get("total_creators",
                                       row.get("creator_count", 0)),
                total_videos=row.get("total_videos",
                                     row.get("video_count", 0)),
                total_lives=row.get("total_lives",
                                    row.get("live_count", 0)),

                # 嵌套数据
                _top_creators=top_creators,
                _category_trend=category_trend,
            )
            items.append(item)
        return items

    def parse_videos(self, raw: list[dict]) -> list[dict]:
        items = []
        for row in raw:
            author = row.get("author", {})
            items.append(self.normalize_video(
                video_id=row.get("video_id", row.get("aweme_id", "")),
                video_url=row.get("video_url", row.get("share_url", "")),
                author_name=row.get("author_name", author.get("nickname", "")),
                author_id=row.get("author_id", author.get("uid", "")),
                author_douyin_id=row.get("author_douyin_id",
                                         author.get("unique_id", "")),
                author_douyin_name=row.get("author_douyin_name",
                                           author.get("nickname", "")),
                likes=row.get("likes", row.get("digg_count", 0)),
                comments=row.get("comments", row.get("comment_count", 0)),
                shares=row.get("shares", row.get("share_count", 0)),
                published_at=row.get("published_at", row.get("create_time")),
            ))
        return items

    def parse_creator_rankings(self, raw: list[dict]) -> list[dict]:
        """解析商品关联达人排行数据"""
        items = []
        for row in raw:
            items.append(self.normalize_creator_ranking(
                creator_id=row.get("creator_id", row.get("uid", "")),
                creator_name=row.get("creator_name", row.get("nickname", "")),
                creator_avatar=row.get("avatar_url",
                                       row.get("avatar", "")),
                follower_count=row.get("follower_count",
                                       row.get("fans_count", 0)),
                sales_count=row.get("sales_count",
                                    row.get("order_count", 0)),
                gmv=row.get("gmv", row.get("total_gmv", 0)),
                video_count=row.get("video_count", 0),
                live_count=row.get("live_count", 0),
            ))
        return items

    def _extract_top_creators(self, row: dict) -> list[dict]:
        """从原始数据中提取达人带货排行"""
        creators_raw = (
            row.get("top_creators", [])
            or row.get("top_promoters", [])
            or row.get("daren_list", [])
            or row.get("creator_ranking", [])
        )
        if not creators_raw:
            return []
        return self.parse_creator_rankings(creators_raw)

    def _extract_category_trend(self, row: dict) -> list[dict]:
        """从原始数据中提取品类趋势数据"""
        trend_raw = (
            row.get("category_trend", [])
            or row.get("trend_data", [])
            or row.get("category_trend_list", [])
        )
        if not trend_raw:
            return []
        return [
            {
                "date": t.get("date", t.get("stat_date", "")),
                "sales": int(t.get("sales", t.get("sales_count", 0))),
                "gmv": float(t.get("gmv", 0)),
                "search_index": int(t.get("search_index",
                                          t.get("search_heat", 0))),
            }
            for t in trend_raw
        ]
