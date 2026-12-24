# 点评小助手（Python Agent）

FastAPI + LangChain 1.x + DeepSeek，给黑马点评加 AI 小助手。

## 架构

```
浏览器 ──/api/ai/chat/stream──▶ Nginx(8080) ──▶ Java(8081) ──▶ Python(8000) ──▶ DeepSeek
         (SSE 流式)              proxy_buffering off   StreamingResponseBody   FastAPI+LangChain
                                                                                    │
                                                                        MySQL(hmdp) / Redis(会话+GEO)
                                                                                    │
                                                                    领券时回调 Java 秒杀接口
```

Java 侧 `AiChatController` 只做透传（含 `authorization` → `X-User-Token`），鉴权/跨域统一在 Java 收口。

## 三个核心能力

| 能力 | 实现 |
|---|---|
| **流式输出** | Python `astream_events` 逐 token 发 SSE；Java `StreamingResponseBody` 原样转发；前端 `fetch` + `ReadableStream` 逐字渲染 |
| **会话持久化** | 历史存 Redis `ai:sess:{id}`（JSON，最近 20 条，TTL 7 天），重启服务不丢 |
| **工具扩展** | 领券走 Java 原有秒杀链路；口味推荐做关键词扩展；定位由浏览器 Geolocation 随请求带上 |

## 工具（LangChain @tool，直连 MySQL/Redis）

| 工具 | 作用 |
|---|---|
| `list_shop_types` | 列出商户分类 |
| `search_shops` | 按名称/商圈/地址模糊搜索 |
| `list_shops_by_type` | 按分类列商户 |
| `get_shop_detail` | 商户完整详情 |
| `nearby_shops` | 坐标附近商户（Redis GEO，返回距离米）；**不传坐标时自动用用户定位** |
| `recommend_by_taste` | 按口味推荐（辣/清淡/甜/烧烤/海鲜/日料/西餐/夜宵），商户名 + 探店笔记双路匹配 |
| `list_vouchers` | 商户优惠券/秒杀库存（金额已转元） |
| `claim_voucher` | **真实领券**：回调 Java `/voucher-order/seckill/{id}`，走 Redis Lua 扣库存 + Stream 异步落库 |
| `get_my_orders` | **我的券包**：带 token 回调 Java `/voucher-order/my`，返回券名/商户/状态/核销码 |
| `get_shop_reviews` | **商户评价**：查 `tb_shop_review` 平均分与最新评价，用于口碑判断 |
| `search_blogs` | 探店笔记搜索 |

请求上下文（`token` / `location`）通过 `RunnableConfig.configurable` 注入工具，不暴露给模型：

```python
@tool
def claim_voucher(voucher_id: int, config: RunnableConfig = None) -> str:
    token = config.get("configurable", {}).get("token")
```

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/ai/health` | 健康检查 |
| POST | `/ai/chat` | 非流式（兼容） |
| POST | `/ai/chat/stream` | SSE 流式，事件：`{"session_id"}` / `{"delta"}` / `{"tool"}` / `{"done"}` / `[DONE]` |
| GET | `/ai/session/{id}` | 查会话历史（需 `X-User-Token` 头） |
| POST | `/ai/session/clear` | 清空会话（需 `X-User-Token` 头） |

请求体：

```json
{
  "message": "附近有什么火锅",
  "session_id": "web_xxx",
  "location": {"lng": 120.149, "lat": 30.316}
}
```

登录态由 Java 用 `authorization` 头转成 `X-User-Token` 传给 Python。

## 启动

```bash
cd ai-agent
pip install -r requirements.txt
export DEEPSEEK_API_KEY=sk-xxx        # Windows: set DEEPSEEK_API_KEY=sk-xxx
python -m uvicorn app.main:app --host 127.0.0.1 --port 8000
```

## 配置（环境变量）

| 变量 | 默认 | 说明 |
|---|---|---|
| `DEEPSEEK_API_KEY` | 无（必填） | DeepSeek key |
| `DEEPSEEK_BASE_URL` | `https://api.deepseek.com/v1` | 兼容 OpenAI 协议 |
| `AI_MODEL` | `deepseek-chat` | |
| `MYSQL_HOST/PORT/USER/PASSWORD/DATABASE` | `127.0.0.1/3306/root/(空，需环境变量)/hmdp` | |
| `REDIS_HOST/PORT/DB` | `127.0.0.1/6379/0` | 会话与 GEO |
| `JAVA_BASE_URL` | `http://127.0.0.1:8081` | 领券回调地址 |

## 踩过的坑

1. **Java RestClient 发 h2c 升级请求**，uvicorn 不认 → body 丢失报 422。必须 `HttpClient.newBuilder().version(HTTP_1_1)`。
2. **SSE 被 Nginx 缓冲**：`/api` 必须加 `proxy_buffering off`，否则前端一次性收到全部内容。
3. **客户端中途断开导致会话不落库**：`append_turn` 必须放在 `finally` 里。
4. **`RunnableConfig` 注入**：参数不能暴露给模型（LangChain 会自动从 schema 排除），但要确认没写成普通参数。
5. **秒杀 Lua 脚本**：原课程镜像里 `Argv` 大小写错误 + key 少冒号，Redis 8 会直接报 `nonexistent global variable`。
