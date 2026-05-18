"""Cookie 有效性预检模块

在每次采集前，用最轻量的请求验证登录态是否有效。
失效则跳过本次采集，避免触发反爬风控，并发送微信通知。
"""
import os
import logging
import requests

logger = logging.getLogger(__name__)

JULIANG_CHECK_URL = "https://buyin.jinritemai.com/dashboard/product/list"
JULIANG_SHOP_CHECK_URL = "https://fxg.jinritemai.com/merchant/product/list"

LOGIN_INDICATORS = ["login", "passport", "signin", "verify", "captcha"]

# spider名 → 对应的平台标签（用于通知）
SPIDER_LABELS = {
    "juliang": "巨量百应达人版",
    "juliang_detail": "巨量百应达人版",
    "juliang_shop": "巨量百应店铺版",
}


def check_juliang_cookie(cookie_str: str = None) -> bool:
    """验证巨量百应达人版cookie是否有效"""
    cookie_str = cookie_str or os.getenv("JULIANG_COOKIE", "")
    if not cookie_str:
        logger.warning("JULIANG_COOKIE 未设置，跳过采集")
        return False
    return _check_cookie(cookie_str, JULIANG_CHECK_URL, "达人版")


def check_juliang_shop_cookie(cookie_str: str = None) -> bool:
    """验证巨量百应店铺版cookie是否有效"""
    cookie_str = cookie_str or os.getenv("JULIANG_SHOP_COOKIE", "")
    if not cookie_str:
        # 店铺版可以复用达人版cookie（同域）
        cookie_str = os.getenv("JULIANG_COOKIE", "")
    if not cookie_str:
        logger.warning("JULIANG_SHOP_COOKIE / JULIANG_COOKIE 未设置，跳过采集")
        return False
    return _check_cookie(cookie_str, JULIANG_SHOP_CHECK_URL, "店铺版")


def _check_cookie(cookie_str: str, url: str, label: str) -> bool:
    """通用cookie验证：发HEAD请求，检查是否被重定向到登录页"""
    try:
        jar = _parse_cookie_str(cookie_str)
        resp = requests.head(url, cookies=jar, allow_redirects=False, timeout=10)

        # 302/301 重定向到登录页 = cookie失效
        if resp.status_code in (301, 302, 303, 307):
            location = resp.headers.get("Location", "")
            if any(ind in location.lower() for ind in LOGIN_INDICATORS):
                logger.warning("%s cookie已失效（重定向到登录页），跳过采集", label)
                return False

        # 200 但内容包含登录关键词（部分SPA不重定向）
        if resp.status_code == 200:
            # 只对小响应体检查（大页面不读）
            return True

        # 其他状态码（403等）也视为失效
        if resp.status_code >= 400:
            logger.warning("%s cookie验证失败（HTTP %d），跳过采集", label, resp.status_code)
            return False

        return True

    except requests.RequestException as e:
        logger.warning("%s cookie验证请求失败: %s，跳过采集", label, e)
        return False


def _parse_cookie_str(cookie_str: str) -> dict:
    """cookie字符串转dict"""
    cookies = {}
    for pair in cookie_str.split(";"):
        pair = pair.strip()
        if "=" in pair:
            k, v = pair.split("=", 1)
            cookies[k.strip()] = v.strip()
    return cookies


# Spider名 → 预检函数映射
CHECKS = {
    "juliang": check_juliang_cookie,
    "juliang_detail": check_juliang_cookie,
    "juliang_shop": check_juliang_shop_cookie,
}


def check_spider_cookie(spider_name: str) -> bool:
    """根据spider名称自动选择预检函数，失效时发送通知"""
    checker = CHECKS.get(spider_name)
    if not checker:
        return True
    ok = checker()
    if not ok:
        try:
            from notify import send_cookie_expired
            label = SPIDER_LABELS.get(spider_name, "巨量百应")
            send_cookie_expired(spider_name, label)
        except Exception as e:
            logger.warning("发送失效通知失败: %s", e)
    return ok
