"""LangChain 工具集：直连 MySQL / Redis，下单类操作走 Java 原有秒杀链路。"""

import json
from typing import Any

import httpx
import redis
from langchain_core.runnables import RunnableConfig
from langchain_core.tools import tool

from .config import settings
from .db import query_all, query_one

_redis = redis.Redis(
    host=settings.redis_host,
    port=settings.redis_port,
    db=settings.redis_db,
    decode_responses=True,
)

_SHOP_FIELDS = "id, name, type_id, area, address, avg_price, sold, comments, score, open_hours"

# 口味 -> 关键词扩展（数据里没有口味字段，用商户名 + 探店笔记内容做语义兜底）
_TASTE_KEYWORDS: dict[str, list[str]] = {
    "辣": ["火锅", "川", "湘", "麻辣", "串串", "烤鱼", "辣", "香辣"],
    "清淡": ["粥", "汤", "蒸", "粤", "茶餐厅", "日料", "寿司", "面"],
    "甜": ["甜品", "蛋糕", "奶茶", "冰", "糖水", "面包"],
    "烧烤": ["烧烤", "烤串", "烤肉", "炭火", "涮"],
    "海鲜": ["海鲜", "生蚝", "蟹", "鱼", "虾", "贝"],
    "面食": ["面", "拉面", "饺子", "包", "粉", "馄饨"],
    "日料": ["日料", "寿司", "居酒屋", "刺身", "拉面", "烧鸟"],
    "火锅": ["火锅", "涮", "羊蝎子", "铜锅"],
    "西餐": ["西餐", "牛排", "意面", "披萨", "红酒"],
    "夜宵": ["夜宵", "宵夜", "KTV", "火锅", "烧烤", "24小时"],
}


def _ctx(config: RunnableConfig | None) -> dict[str, Any]:
    """从 config.configurable 取本次请求的上下文（token / location）。"""
    if not config:
        return {}
    return config.get("configurable") or {}


def _shop_brief(row: dict[str, Any]) -> dict[str, Any]:
    return {
        "id": row.get("id"),
        "name": row.get("name"),
        "area": row.get("area"),
        "address": row.get("address"),
        "avgPrice": row.get("avg_price"),
        "score": row.get("score"),
        "comments": row.get("comments"),
        "openHours": row.get("open_hours"),
    }


@tool
def list_shop_types() -> str:
    """列出平台所有商户分类（如美食、KTV、丽人美发等），返回分类 id 与名称。"""
    rows = query_all("SELECT id, name FROM tb_shop_type ORDER BY sort ASC")
    return json.dumps(rows, ensure_ascii=False)


@tool
def search_shops(keyword: str, limit: int = 5) -> str:
    """按商户名称或所在商圈关键词搜索商户，返回匹配的商户简要信息列表。

    Args:
        keyword: 搜索关键词，例如「火锅」「茶餐厅」「大关」
        limit: 返回条数，默认 5，最大 20
    """
    limit = max(1, min(int(limit), 20))
    like = f"%{keyword}%"
    rows = query_all(
        f"SELECT {_SHOP_FIELDS} FROM tb_shop "
        "WHERE name LIKE %s OR area LIKE %s OR address LIKE %s "
        "ORDER BY score DESC LIMIT %s",
        (like, like, like, limit),
    )
    if not rows:
        return json.dumps({"found": 0, "message": f"没有找到与「{keyword}」相关的商户"}, ensure_ascii=False)
    return json.dumps({"found": len(rows), "shops": [_shop_brief(r) for r in rows]}, ensure_ascii=False)


@tool
def list_shops_by_type(type_name: str, limit: int = 5) -> str:
    """按分类名称列出商户，例如「美食」「KTV」。

    Args:
        type_name: 分类名称，可用 list_shop_types 查询全部可选值
        limit: 返回条数，默认 5，最大 20
    """
    limit = max(1, min(int(limit), 20))
    t = query_one("SELECT id, name FROM tb_shop_type WHERE name LIKE %s LIMIT 1", (f"%{type_name}%",))
    if not t:
        types = query_all("SELECT name FROM tb_shop_type ORDER BY sort ASC")
        return json.dumps(
            {"error": f"没有分类「{type_name}」", "availableTypes": [x["name"] for x in types]},
            ensure_ascii=False,
        )
    rows = query_all(
        f"SELECT {_SHOP_FIELDS} FROM tb_shop WHERE type_id = %s ORDER BY score DESC LIMIT %s",
        (t["id"], limit),
    )
    return json.dumps(
        {"type": t["name"], "found": len(rows), "shops": [_shop_brief(r) for r in rows]},
        ensure_ascii=False,
    )


@tool
def get_shop_detail(shop_id: int) -> str:
    """查询单个商户的完整详情，包括图片、人均、评分、营业时间、地址。

    Args:
        shop_id: 商户 id
    """
    row = query_one(
        "SELECT id, name, type_id, images, area, address, x, y, avg_price, sold, comments, score, open_hours "
        "FROM tb_shop WHERE id = %s",
        (shop_id,),
    )
    if not row:
        return json.dumps({"error": f"商户 {shop_id} 不存在"}, ensure_ascii=False)
    return json.dumps(
        {
            "id": row["id"],
            "name": row["name"],
            "area": row["area"],
            "address": row["address"],
            "avgPrice": row["avg_price"],
            "score": row["score"],
            "comments": row["comments"],
            "sold": row["sold"],
            "openHours": row["open_hours"],
            "images": (row["images"] or "").split(",")[:3],
            "longitude": float(row["x"]) if row["x"] is not None else None,
            "latitude": float(row["y"]) if row["y"] is not None else None,
        },
        ensure_ascii=False,
    )


@tool
def nearby_shops(
    longitude: float = 0.0,
    latitude: float = 0.0,
    radius_km: float = 5,
    type_name: str = "",
    limit: int = 5,
    config: RunnableConfig = None,
) -> str:
    """按坐标查询附近的商户，返回距离（米）。不传坐标时自动使用用户当前定位。

    Args:
        longitude: 经度，例如 120.149192；不传则用用户定位
        latitude: 纬度，例如 30.316078；不传则用用户定位
        radius_km: 搜索半径（公里），默认 5
        type_name: 可选，分类名称，留空表示全部分类
        limit: 返回条数，默认 5
    """
    limit = max(1, min(int(limit), 20))
    if not longitude or not latitude:
        loc = _ctx(config).get("location") or {}
        longitude = loc.get("lng") or 0.0
        latitude = loc.get("lat") or 0.0
    if not longitude or not latitude:
        return json.dumps(
            {"need_location": True, "message": "我不知道你在哪，请允许浏览器定位，或告诉我你在哪个商圈"},
            ensure_ascii=False,
        )

    if type_name:
        t = query_one("SELECT id FROM tb_shop_type WHERE name LIKE %s LIMIT 1", (f"%{type_name}%",))
        if not t:
            return json.dumps({"error": f"没有分类「{type_name}」"}, ensure_ascii=False)
        type_ids = [t["id"]]
    else:
        type_ids = [r["id"] for r in query_all("SELECT id FROM tb_shop_type")]

    results: list[dict] = []
    for tid in type_ids:
        try:
            raw = _redis.geosearch(
                f"shop:geo:{tid}",
                longitude=longitude,
                latitude=latitude,
                radius=radius_km,
                unit="km",
                withdist=True,
                sort="ASC",
                count=limit,
            )
        except Exception:
            continue
        for item in raw:
            shop_id, dist = item[0], item[1]
            row = query_one(f"SELECT {_SHOP_FIELDS} FROM tb_shop WHERE id = %s", (int(shop_id),))
            if row:
                brief = _shop_brief(row)
                brief["distanceMeters"] = round(float(dist) * 1000)
                results.append(brief)

    results.sort(key=lambda x: x["distanceMeters"])
    results = results[:limit]
    if not results:
        return json.dumps({"found": 0, "message": "该位置附近没有找到商户"}, ensure_ascii=False)
    return json.dumps(
        {"found": len(results), "userLocation": {"lng": longitude, "lat": latitude}, "shops": results},
        ensure_ascii=False,
    )


@tool
def recommend_by_taste(taste: str, limit: int = 5) -> str:
    """按口味/偏好推荐商户，例如「想吃辣的」「清淡点」「日料」「适合夜宵」。

    会同时匹配商户名称与用户探店笔记内容，返回商户及命中理由。

    Args:
        taste: 口味或偏好描述，如「辣」「清淡」「甜」「烧烤」「海鲜」「日料」「西餐」「夜宵」
        limit: 返回条数，默认 5，最大 10
    """
    limit = max(1, min(int(limit), 10))
    keywords: list[str] = []
    for key, words in _TASTE_KEYWORDS.items():
        if key in taste:
            keywords.extend(words)
    if not keywords:
        keywords = [taste]

    seen: dict[int, dict] = {}
    for kw in keywords[:6]:
        like = f"%{kw}%"
        rows = query_all(
            f"SELECT {_SHOP_FIELDS} FROM tb_shop WHERE name LIKE %s OR address LIKE %s "
            "ORDER BY score DESC LIMIT 5",
            (like, like),
        )
        for r in rows:
            if r["id"] not in seen:
                brief = _shop_brief(r)
                brief["matchReason"] = f"名称/地址命中「{kw}」"
                seen[r["id"]] = brief
        # 商户名没命中时，用探店笔记兜底
        if len(seen) < limit:
            blogs = query_all(
                "SELECT b.shop_id, b.title FROM tb_blog b "
                "WHERE b.title LIKE %s OR b.content LIKE %s LIMIT 5",
                (like, like),
            )
            for b in blogs:
                sid = b["shop_id"]
                if sid in seen or sid is None:
                    continue
                row = query_one(f"SELECT {_SHOP_FIELDS} FROM tb_shop WHERE id = %s", (sid,))
                if row:
                    brief = _shop_brief(row)
                    brief["matchReason"] = f"探店笔记「{b['title'][:20]}」提到「{kw}」"
                    seen[sid] = brief

    shops = sorted(seen.values(), key=lambda x: (x.get("score") or 0), reverse=True)[:limit]
    if not shops:
        return json.dumps(
            {"found": 0, "message": f"没有找到符合「{taste}」的商户，换个说法试试"},
            ensure_ascii=False,
        )
    return json.dumps({"taste": taste, "found": len(shops), "shops": shops}, ensure_ascii=False)


@tool
def list_vouchers(shop_id: int) -> str:
    """查询指定商户在售的优惠券（含秒杀券库存）。

    Args:
        shop_id: 商户 id
    """
    rows = query_all(
        "SELECT v.id, v.title, v.sub_title, v.pay_value, v.actual_value, v.status, "
        "s.stock, s.begin_time, s.end_time "
        "FROM tb_voucher v LEFT JOIN tb_seckill_voucher s ON v.id = s.voucher_id "
        "WHERE v.shop_id = %s AND v.status = 1",
        (shop_id,),
    )
    if not rows:
        return json.dumps({"found": 0, "message": "该商户暂无在售优惠券"}, ensure_ascii=False)
    vouchers = [
        {
            "id": r["id"],
            "title": r["title"],
            "subTitle": r["sub_title"],
            "payValue": (r["pay_value"] or 0) / 100,
            "actualValue": (r["actual_value"] or 0) / 100,
            "stock": r["stock"],
            "beginTime": str(r["begin_time"]) if r["begin_time"] else None,
            "endTime": str(r["end_time"]) if r["end_time"] else None,
        }
        for r in rows
    ]
    return json.dumps({"found": len(vouchers), "vouchers": vouchers}, ensure_ascii=False)


@tool
def claim_voucher(voucher_id: int, config: RunnableConfig = None) -> str:
    """帮当前登录用户领取/秒杀指定优惠券，走平台原有下单链路（含库存校验与一人一单）。

    用户未登录时会返回需要登录的提示。调用前建议先用 list_vouchers 确认券 id 与库存。

    Args:
        voucher_id: 优惠券 id
    """
    token = _ctx(config).get("token") or ""
    if not token:
        return json.dumps(
            {"ok": False, "need_login": True, "error": "你还没登录，请先登录后再来领取"},
            ensure_ascii=False,
        )
    url = f"{settings.java_base_url}/voucher-order/seckill/{voucher_id}"
    try:
        resp = httpx.post(url, headers={"authorization": token}, timeout=15)
        data = resp.json()
    except Exception as e:
        return json.dumps({"ok": False, "error": f"下单接口调用失败：{e}"}, ensure_ascii=False)

    if data.get("success"):
        return json.dumps(
            {"ok": True, "orderId": data.get("data"), "message": "领取成功，订单已创建"},
            ensure_ascii=False,
        )
    return json.dumps({"ok": False, "error": data.get("errorMsg") or "领取失败"}, ensure_ascii=False)


@tool
def search_blogs(keyword: str, limit: int = 3) -> str:
    """搜索用户探店笔记（博客），返回标题与摘要。

    Args:
        keyword: 关键词，例如「火锅」「骑马」
        limit: 返回条数，默认 3，最大 10
    """
    limit = max(1, min(int(limit), 10))
    like = f"%{keyword}%"
    rows = query_all(
        "SELECT id, shop_id, title, LEFT(content, 120) AS summary, liked, comments "
        "FROM tb_blog WHERE title LIKE %s OR content LIKE %s ORDER BY liked DESC LIMIT %s",
        (like, like, limit),
    )
    if not rows:
        return json.dumps({"found": 0, "message": f"没有找到与「{keyword}」相关的笔记"}, ensure_ascii=False)
    return json.dumps({"found": len(rows), "blogs": rows}, ensure_ascii=False)


@tool
def get_my_orders(status: int = 0, config: RunnableConfig = None) -> str:
    """查询当前登录用户的券包/订单，返回券名、商户、状态、核销码。

    Args:
        status: 0 表示全部；2 待使用；3 已核销；4 已取消；6 已退款
    """
    token = _ctx(config).get("token") or ""
    if not token:
        return json.dumps({"ok": False, "need_login": True, "error": "你还没登录，登录后才能查看券包"}, ensure_ascii=False)
    params: dict[str, Any] = {"pageSize": 20}
    if status:
        params["status"] = status
    try:
        resp = httpx.get(
            f"{settings.java_base_url}/voucher-order/my",
            headers={"authorization": token},
            params=params,
            timeout=15,
        )
        data = resp.json()
    except Exception as e:
        return json.dumps({"ok": False, "error": f"查询订单失败：{e}"}, ensure_ascii=False)
    if not data.get("success"):
        return json.dumps({"ok": False, "error": data.get("errorMsg") or "查询失败"}, ensure_ascii=False)
    status_names = {1: "待支付", 2: "待使用", 3: "已核销", 4: "已取消", 5: "退款中", 6: "已退款"}
    orders = []
    for o in data.get("data") or []:
        orders.append({
            "orderId": o.get("id"),
            "title": o.get("title"),
            "shopName": o.get("shopName"),
            "status": status_names.get(o.get("status"), str(o.get("status"))),
            "redeemCode": o.get("redeemCode"),
            "payValue": (o.get("payValue") or 0) / 100,
            "reviewed": bool(o.get("reviewed")),
        })
    return json.dumps({"found": len(orders), "orders": orders}, ensure_ascii=False)


@tool
def get_shop_reviews(shop_id: int, limit: int = 5) -> str:
    """查询某商户的用户评价与平均分，用于判断口碑。

    Args:
        shop_id: 商户 id
        limit: 返回条数，默认 5，最大 10
    """
    limit = max(1, min(int(limit), 10))
    stats = query_one(
        "SELECT COUNT(*) AS cnt, COALESCE(ROUND(AVG(score), 2), 0) AS avg_score "
        "FROM tb_shop_review WHERE shop_id = %s AND status = 0",
        (shop_id,),
    )
    rows = query_all(
        "SELECT r.score, r.content, r.create_time, u.nick_name "
        "FROM tb_shop_review r LEFT JOIN tb_user u ON r.user_id = u.id "
        "WHERE r.shop_id = %s AND r.status = 0 "
        "ORDER BY r.create_time DESC, r.id DESC LIMIT %s",
        (shop_id, limit),
    )
    return json.dumps(
        {
            "shopId": shop_id,
            "count": (stats or {}).get("cnt", 0),
            "avgScore": (stats or {}).get("avg_score", 0),
            "reviews": [
                {
                    "nickname": r.get("nick_name") or "点评用户",
                    "score": r.get("score"),
                    "content": r.get("content"),
                    "time": str(r.get("create_time")) if r.get("create_time") else None,
                }
                for r in rows
            ],
        },
        ensure_ascii=False,
    )


ALL_TOOLS = [
    list_shop_types,
    search_shops,
    list_shops_by_type,
    get_shop_detail,
    nearby_shops,
    recommend_by_taste,
    list_vouchers,
    claim_voucher,
    get_my_orders,
    get_shop_reviews,
    search_blogs,
]
