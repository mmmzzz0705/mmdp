"""会话持久化：用 Redis 存最近 N 轮对话，重启服务不丢历史。"""

import json

import redis

from .config import settings

_r = redis.Redis(
    host=settings.redis_host,
    port=settings.redis_port,
    db=settings.redis_db,
    decode_responses=True,
)

KEY_PREFIX = "ai:sess:"
TTL_SECONDS = 7 * 24 * 3600
MAX_MESSAGES = 20  # 只保留最近 10 轮，控制 token 消耗


def _key(session_id: str) -> str:
    return f"{KEY_PREFIX}{session_id}"


def load_history(session_id: str) -> list[dict]:
    if not session_id:
        return []
    raw = _r.get(_key(session_id))
    if not raw:
        return []
    try:
        data = json.loads(raw)
        return data if isinstance(data, list) else []
    except (ValueError, TypeError):
        return []


def append_turn(session_id: str, user_text: str, assistant_text: str) -> None:
    if not session_id:
        return
    history = load_history(session_id)
    history.append({"role": "user", "content": user_text})
    history.append({"role": "assistant", "content": assistant_text})
    history = history[-MAX_MESSAGES:]
    _r.setex(_key(session_id), TTL_SECONDS, json.dumps(history, ensure_ascii=False))


def clear(session_id: str) -> bool:
    return bool(_r.delete(_key(session_id)))
