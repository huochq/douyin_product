import logging
from abc import ABC, abstractmethod

logger = logging.getLogger(__name__)


class BaseSpider(ABC):
    """爬虫抽象基类，定义 fetch -> parse -> save 的采集模板"""

    name: str = "base"

    @abstractmethod
    def fetch(self) -> list[dict]:
        """抓取原始数据，返回原始数据列表"""

    @abstractmethod
    def parse(self, raw_data: list[dict]) -> list[dict]:
        """解析原始数据，返回标准化数据列表"""

    @abstractmethod
    def save(self, items: list[dict]) -> int:
        """持久化数据，返回入库条数"""

    def run(self) -> dict:
        """执行完整采集流程: fetch -> parse -> save"""
        logger.info("Spider '%s' starting fetch", self.name)
        raw_data = self.fetch()
        logger.info("Spider '%s' fetched %d raw items", self.name, len(raw_data))

        items = self.parse(raw_data)
        logger.info("Spider '%s' parsed %d items", self.name, len(items))

        count = self.save(items)
        logger.info("Spider '%s' saved %d items", self.name, count)

        return {"spider": self.name, "item_count": count}
