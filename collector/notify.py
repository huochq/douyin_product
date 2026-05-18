"""通知模块 — 钉钉群机器人推送

cookie失效时通过钉钉群机器人推送消息，免费无限制。
每个spider只通知一次，不重复推送。
"""
import os
import time
import hmac
import hashlib
import base64
import urllib.parse
import logging
import requests
import yaml

logger = logging.getLogger(__name__)

_config = None
_notified = set()  # 已通知的spider，只推一次


def _get_config():
    global _config
    if _config is None:
        config_path = os.path.join(os.path.dirname(__file__), "config.yaml")
        with open(config_path, "r", encoding="utf-8") as f:
            _config = yaml.safe_load(f)
    return _config.get("notify", {})


def get_webhook() -> str:
    cfg = _get_config()
    return os.getenv("DINGTALK_WEBHOOK", cfg.get("dingtalk_webhook", ""))


def get_secret() -> str:
    cfg = _get_config()
    return os.getenv("DINGTALK_SECRET", cfg.get("dingtalk_secret", ""))


def _sign_url(webhook: str, secret: str) -> str:
    """加签模式生成签名URL"""
    timestamp = str(round(time.time() * 1000))
    string_to_sign = f"{timestamp}\n{secret}"
    hmac_code = hmac.new(
        secret.encode("utf-8"),
        string_to_sign.encode("utf-8"),
        digestmod=hashlib.sha256,
    ).digest()
    sign = urllib.parse.quote_plus(base64.b64encode(hmac_code))
    return f"{webhook}&timestamp={timestamp}&sign={sign}"


def send_cookie_expired(spider_name: str, label: str = "巨量百应"):
    """cookie失效通知，每个spider只推一次"""
    if spider_name in _notified:
        logger.info("已通知过 %s 失效，不再重复推送", spider_name)
        return

    webhook = get_webhook()
    if not webhook:
        logger.warning("DINGTALK_WEBHOOK 未配置，无法发送通知")
        return

    title = f"选品助手：{label} cookie已失效"
    text = (
        f"### {title}\n\n"
        f"- **Spider:** {spider_name}\n\n"
        f"- **问题:** 登录态失效，采集已跳过\n\n"
        f"- **操作:** 请尽快登录 {label} 更新cookie\n\n"
        f"- **时间:** {time.strftime('%Y-%m-%d %H:%M:%S')}"
    )

    payload = {
        "msgtype": "markdown",
        "markdown": {"title": title, "text": text},
    }

    try:
        secret = get_secret()
        url = _sign_url(webhook, secret) if secret else webhook
        resp = requests.post(url, json=payload, timeout=10)
        result = resp.json()
        if result.get("errcode") == 0:
            logger.info("已通过钉钉发送失效通知: %s", spider_name)
            _notified.add(spider_name)
        else:
            logger.warning("钉钉推送失败: %s", result.get("errmsg", ""))
    except Exception as e:
        logger.warning("钉钉推送异常: %s", e)
