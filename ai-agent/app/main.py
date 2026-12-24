import json
import logging
import time
import uuid
from contextlib import asynccontextmanager
from typing import Any

from fastapi import FastAPI, HTTPException, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field

from . import session as sess
from .agent import build_agent
from .config import settings

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
log = logging.getLogger("ai-agent")

_agent = None


@asynccontextmanager
async def lifespan(app: FastAPI):
    global _agent
    _agent = build_agent()
    log.info("Agent 初始化完成，模型=%s", settings.model_name)
    yield


app = FastAPI(title="黑马点评 AI 助手", version="2.0.0", lifespan=lifespan)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)


class Location(BaseModel):
    lng: float
    lat: float


class ChatRequest(BaseModel):
    message: str = Field(..., min_length=1, max_length=2000)
    session_id: str = Field(default="", max_length=64)
    token: str = Field(default="", max_length=512)
    location: Location | None = None


class ChatResponse(BaseModel):
    session_id: str
    reply: str
    elapsed_ms: int


def _build_messages(session_id: str, message: str) -> list[dict[str, Any]]:
    history = sess.load_history(session_id)
    return history + [{"role": "user", "content": message}]


def _build_config(req: ChatRequest) -> dict[str, Any]:
    return {
        "configurable": {
            "token": req.token or "",
            "location": req.location.model_dump() if req.location else None,
        }
    }


def _chunk_text(chunk: Any) -> str:
    """兼容 str 与 content-blocks 两种 chunk.content 形态。"""
    content = getattr(chunk, "content", "")
    if isinstance(content, str):
        return content
    if isinstance(content, list):
        parts = []
        for block in content:
            if isinstance(block, dict) and block.get("type") == "text":
                parts.append(block.get("text", ""))
        return "".join(parts)
    return ""


def _sse(payload: dict[str, Any]) -> str:
    return f"data: {json.dumps(payload, ensure_ascii=False)}\n\n"


@app.get("/ai/health")
def health():
    return {"status": "ok", "model": settings.model_name, "agentReady": _agent is not None}


@app.post("/ai/chat", response_model=ChatResponse)
def chat(req: ChatRequest, request: Request):
    """非流式接口（保留兼容）。"""
    session_id = req.session_id or uuid.uuid4().hex
    started = time.time()
    config = _build_config(req)
    header_token = request.headers.get("x-user-token", "")
    if header_token:
        config["configurable"]["token"] = header_token
    log.info(
        "chat: body_token=%s header_token=%s location=%s",
        (req.token or "")[:8],
        (header_token or "")[:8],
        config["configurable"].get("location"),
    )
    result = _agent.invoke({"messages": _build_messages(session_id, req.message)}, config=config)
    reply = result["messages"][-1].content
    sess.append_turn(session_id, req.message, reply)
    elapsed = int((time.time() - started) * 1000)
    log.info("session=%s elapsed=%dms q=%s", session_id, elapsed, req.message[:40])
    return ChatResponse(session_id=session_id, reply=reply, elapsed_ms=elapsed)


@app.post("/ai/chat/stream")
async def chat_stream(req: ChatRequest, request: Request):
    """SSE 流式接口：逐 token 推送，最后写入会话历史。"""
    session_id = req.session_id or uuid.uuid4().hex
    messages = _build_messages(session_id, req.message)
    config = _build_config(req)
    # Java 反代会把登录 token 放在 header，优先于 body
    header_token = request.headers.get("x-user-token", "")
    if header_token:
        config["configurable"]["token"] = header_token

    async def event_gen():
        chunks: list[str] = []
        try:
            yield _sse({"session_id": session_id})
            async for ev in _agent.astream_events({"messages": messages}, version="v2", config=config):
                kind = ev.get("event")
                if kind == "on_chat_model_stream":
                    text = _chunk_text(ev["data"].get("chunk"))
                    if text:
                        chunks.append(text)
                        yield _sse({"delta": text})
                elif kind == "on_tool_start":
                    yield _sse({"tool": ev.get("name", "")})
            yield _sse({"done": True})
            yield "data: [DONE]\n\n"
        except Exception as e:  # 流中断也要给前端明确信号
            log.exception("流式对话失败")
            yield _sse({"error": f"AI 服务异常：{e}"})
        finally:
            # 即使客户端提前断开也把已生成内容落库，避免丢历史
            reply = "".join(chunks).strip()
            if reply:
                sess.append_turn(session_id, req.message, reply)

    return StreamingResponse(
        event_gen(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "Connection": "keep-alive",
            "X-Accel-Buffering": "no",
        },
    )


@app.post("/ai/session/clear")
def clear_session(payload: dict, request: Request):
    # 会话接口不经 Java 反代，要求携带登录 token 头，避免匿名清空他人会话
    if not request.headers.get("x-user-token"):
        raise HTTPException(status_code=401, detail="缺少 X-User-Token")
    sid = (payload or {}).get("session_id", "")
    return {"cleared": sess.clear(sid) if sid else False}


@app.get("/ai/session/{session_id}")
def get_session(session_id: str, request: Request):
    if not request.headers.get("x-user-token"):
        raise HTTPException(status_code=401, detail="缺少 X-User-Token")
    return {"session_id": session_id, "messages": sess.load_history(session_id)}


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("app.main:app", host=settings.host, port=settings.port, reload=False)
