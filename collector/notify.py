"""通知模块 — Server酱微信推送

cookie失效时通过Server酱推送微信消息。
支持冷却时间，同一spider不重复通知。
"""
import os
import json
import time
import logging
import requests
import yaml

logger = logging.getLogger(__name__)

_config = None
_last_notify = {}  # spider_name -> timestamp


def _get_config():
    global _config
    if _config is None:
        config_path = os.path.join(os.path.dirname(__file__), "config.yaml")
        with open(config_path, "r", encoding="utf-8") as f:
            _config = yaml.safe_load(f)
    return _config.get("notify", {})


def get_sendkey() -> str:
    cfg = _get_config()
    return os.getenv("SERVERCHAN_KEY", cfg.get("serverchan_key", ""))


def get_cooldown() -> int:
    cfg = _get_config()
    return int(os.getenv("NOTIFY_COOLDOWN", cfg.get("cooldown", 3600)))


def send_cookie_expired(spider_name: str, label: str = "巨量百应"):
    """cookie失效通知，带冷却去重"""
    now = time.time()
    cooldown = get_cooldown()

    if spider_name in _last_notify and (now - _last_notify[spider_name]) < cooldown:
        logger.info("通知冷却中，跳过 %s 的失效通知", spider_name)
        return

    sendkey = get_sendkey()
    if not sendkey:
        logger.warning("SERVERCHAN_KEY 未配置，无法发送通知")
        return

    title = f"选品助手提醒：{label} cookie已失效"
    body = (
        f"**Spider:** {spider_name}\n\n"
        f"**问题:** 登录态失效，采集已跳过\n\n"
        f"**操作:** 请尽快登录 {label} 更新cookie，否则将影响定时采集\n\n"
        f"**时间:** {time.strftime('%Y-%m-%d %H:%M:%S')}"
    )

    try:
        url = f"https://sctapi.ftqq.com/{sendkey}.send"
        resp = requests.post(url, data={"title": title, "desp": body}, timeout=10)
        result = resp.json()
        if result.get("code") == 0:
            logger.info("已通过Server酱发送失效通知: %s", spider_name)
            _last_notify[spider_name] = now
        else:
            logger.warning("Server酱推送失败: %s", result.get("message", ""))
    except Exception as e:
        logger.warning("Server酱推送异常: %s", e)


def send_collect_success(spider_name: str, item_count: int):
    """采集成功通知（可选，默认不发，只在失效时发）"""
    pass
