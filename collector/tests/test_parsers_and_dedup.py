import pytest
from parsers.juliang_parser import JuliangParser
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
        parser = JuliangParser()
        items = parser.parse_products([
            {"product_id": "dup001", "title": "商品1", "price": 10},
            {"product_id": "dup001", "title": "商品1-更新", "price": 10},
        ])
        assert items[0]["source_id"] == items[1]["source_id"]
        assert len({(i["source_id"]) for i in items}) == 1
