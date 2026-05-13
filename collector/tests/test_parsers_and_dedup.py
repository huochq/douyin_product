import pytest
from parsers.juliang_parser import JuliangParser
from parsers.juliang_shop_parser import JuliangShopParser
from parsers.douyin_parser import DouyinParser


class TestJuliangParser:
    def setup_method(self):
        self.parser = JuliangParser()

    def test_parse_products_normal(self):
        raw = [
            {"product_id": "p001", "title": "测试商品A", "price": 99.9,
             "commission_rate": 20.0, "cover_url": "http://img/a.jpg",
             "sales_count": 500, "promoter_count": 10, "category_code": "beauty"},
        ]
        result = self.parser.parse_products(raw)
        assert len(result) == 1
        assert result[0]["source_id"] == "p001"
        assert result[0]["title"] == "测试商品A"
        assert result[0]["price"] == 99.9

    def test_parse_products_empty(self):
        assert self.parser.parse_products([]) == []

    def test_parse_products_missing_fields(self):
        raw = [{"product_id": "p002"}]
        result = self.parser.parse_products(raw)
        assert result[0]["price"] == 0.0
        assert result[0]["title"] == ""

    def test_parse_videos(self):
        raw = [{"video_id": "v001", "video_url": "https://douyin.com/v001",
                "author_name": "达人A", "likes": 100}]
        result = self.parser.parse_videos(raw)
        assert result[0]["video_id"] == "v001"
        assert result[0]["likes"] == 100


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

    def test_parse_products_with_missing_author(self):
        raw = [{"product_id": "p003", "title": "商品C"}]
        result = self.parser.parse_products(raw)
        assert result[0]["source_id"] == "p003"


class TestDeduplication:
    def test_same_source_id_produces_same_key(self):
        """验证 (source_id, source) 去重键的一致性"""
        parser = JuliangParser()
        items = parser.parse_products([
            {"product_id": "dup001", "title": "商品1"},
            {"product_id": "dup001", "title": "商品1-更新"},
        ])
        assert items[0]["source_id"] == items[1]["source_id"]
        assert len({(i["source_id"]) for i in items}) == 1
