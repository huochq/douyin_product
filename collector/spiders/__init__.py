from abc import ABC, abstractmethod
from typing import Any


class BaseSpider(ABC):
    """所有数据源采集器的统一接口"""

    name: str = "base"

    @abstractmethod
    def fetch(self) -> Any:
        """从数据源抓取原始数据"""
        ...

    @abstractmethod
    def parse(self, raw_data: Any) -> list[dict]:
        """将原始数据解析为标准化字典列表"""
        ...

    @abstractmethod
    def save(self, items: list[dict]) -> int:
        """将解析后的数据持久化，返回实际保存条数"""
        ...

    def run(self) -> dict:
        """完整的采集-解析-保存流程，返回执行摘要"""
        raw = self.fetch()
        items = self.parse(raw)
        count = self.save(items)
        return {"spider": self.name, "item_count": count}
