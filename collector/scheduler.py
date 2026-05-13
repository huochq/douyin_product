import os
import sys
import importlib
import yaml
import redis
from datetime import datetime
from apscheduler.schedulers.blocking import BlockingScheduler
from apscheduler.triggers.cron import CronTrigger


def load_config() -> dict:
    config_path = os.path.join(os.path.dirname(__file__), "config.yaml")
    with open(config_path, "r", encoding="utf-8") as f:
        return yaml.safe_load(f)


def get_redis_client():
    cfg = load_config()["redis"]
    return redis.Redis(
        host=os.getenv("COLLECTOR_REDIS_HOST", cfg["host"]),
        port=int(os.getenv("COLLECTOR_REDIS_PORT", cfg["port"])),
        decode_responses=True,
    )


SPIDER_MAP = {
    "juliang": "spiders.product.juliang_spider.JuliangSpider",
    "juliang_shop": "spiders.product.juliang_shop_spider.JuliangShopSpider",
    "douyin_public": "spiders.product.douyin_public.DouyinPublicSpider",
}


def get_spider(name: str):
    """动态加载 spider 实例"""
    class_path = SPIDER_MAP.get(name)
    if not class_path:
        raise ValueError(f"Unknown spider: {name}")
    module_path, class_name = class_path.rsplit(".", 1)
    module = importlib.import_module(module_path)
    return getattr(module, class_name)()


def run_spider(name: str):
    """执行单个 spider 的完整采集流程"""
    print(f"[{datetime.now()}] Spider '{name}' started")
    try:
        spider = get_spider(name)
        result = spider.run()
        print(f"[{datetime.now()}] Spider '{name}' done: {result['item_count']} items")
        return result
    except Exception as e:
        print(f"[{datetime.now()}] Spider '{name}' failed: {e}")
        return {"spider": name, "item_count": 0, "error": str(e)}


def run_all_spiders():
    """执行所有已启用的 spider 并通知 Spring Boot"""
    config = load_config()
    results = []
    for name, cfg in config["spiders"].items():
        if cfg.get("enabled", False):
            result = run_spider(name)
            results.append(result)

    # 通过 Redis Pub/Sub 通知采集完成
    try:
        r = get_redis_client()
        channel = config["redis"]["channel"]
        r.publish(channel, f'{{"timestamp":"{datetime.now().isoformat()}","spiders":{len(results)}}}')
        print(f"[{datetime.now()}] Published completion to {channel}")
    except Exception as e:
        print(f"[{datetime.now()}] Redis publish failed: {e}")


def start_scheduler():
    """启动定时调度器"""
    config = load_config()
    scheduler = BlockingScheduler(timezone=config["scheduler"]["timezone"])

    spider_crons = {}
    for name, cfg in config["spiders"].items():
        if cfg.get("enabled", False) and "cron" in cfg:
            spider_crons[name] = cfg["cron"]

    if not spider_crons:
        print("No enabled spiders with cron config found.")
        return

    # 使用最早的 cron 作为统一调度触发器
    first_cron = next(iter(spider_crons.values()))
    scheduler.add_job(run_all_spiders, CronTrigger.from_crontab(first_cron), id="collect_all")

    # 启动 Redis 订阅监听手动触发
    r = get_redis_client()
    pubsub = r.pubsub()
    pubsub.subscribe("dpa:trigger")

    print(f"Scheduler started with {len(spider_crons)} spiders. Press Ctrl+C to stop.")

    # 在独立线程中监听手动触发
    import threading

    def listen_trigger():
        for msg in pubsub.listen():
            if msg["type"] == "message":
                print(f"[{datetime.now()}] Manual trigger received")
                run_all_spiders()

    t = threading.Thread(target=listen_trigger, daemon=True)
    t.start()

    try:
        scheduler.start()
    except (KeyboardInterrupt, SystemExit):
        print("Scheduler stopped.")


if __name__ == "__main__":
    start_scheduler()
