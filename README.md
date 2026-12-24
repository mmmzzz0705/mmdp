# 麦麦点评（hmdp）— Spring Boot 4 + Vue 3 重构版

基于 B 站「黑马程序员 Redis 入门到实战」课程实战项目 **黑马点评** 重构，产品名改为 **麦麦点评**。
原项目 Spring Boot 2.3 + JDK 8 + javax，本项目已迁移至 **Spring Boot 4.2.0 + JDK 21 + jakarta**，
前端由静态页面整体重写为 **Vue 3 + Vite + Element Plus**，登录方式由「手机号 + 验证码」改为「邮箱 + 验证码 / 密码」。

## 项目结构

```
comment/
├── hm-dianping/            # 后端 Spring Boot 4 应用（端口 8081）
│   ├── src/main/java/com/hmdp/
│   │   ├── config/         # MyBatis-Plus / Redisson / 拦截器 / 缓存预热
│   │   ├── controller/     # 商户、优惠券、博客、关注、用户、AI 反代
│   │   ├── service/impl/   # 缓存穿透/击穿、秒杀、签到、GEO、Feed 流
│   │   └── utils/          # CacheClient、RedisIdWorker、拦截器
│   └── src/main/resources/
│       ├── db/hmdp.sql     # 建表 + 初始数据
│       ├── seckill.lua     # 秒杀原子脚本
│       └── unlock.lua
├── ai-agent/               # AI 小助手（Python FastAPI + LangChain + DeepSeek，端口 8000）
│   ├── app/
│   │   ├── agent.py        # create_agent + system prompt
│   │   ├── tools.py        # 11 个 LangChain 工具（MySQL/Redis/Java 接口）
│   │   ├── db.py           # pymysql 访问
│   │   └── main.py         # FastAPI 入口
│   └── requirements.txt
└── nginx-1.18.0/           # 反向代理（端口 8080）
    ├── html/hmdp/          # 前端构建产物（由 frontend/ npm run build 生成）
    └── html/hmdp-legacy/   # 旧版静态页面备份，仅作参考
```

前端源码在仓库根目录 `frontend/`：

```
frontend/
├── src/api/          # axios 封装 + 接口定义
├── src/views/        # 首页 / 商户列表 / 商户详情 / 笔记详情 / 发布笔记 / 个人中心 / 登录注册
├── src/components/   # 顶部导航、商户卡片、笔记卡片、AI 小助手
└── vite.config.js    # dev 代理 /api -> 8081，build 输出到 nginx html/hmdp
```

## 架构

```mermaid
flowchart LR
    B[浏览器 Vue3 SPA] -->|HTTP /api| N[Nginx 8080]
    N -->|反向代理| J[Spring Boot 4 :8081]
    J -->|MyBatis-Plus| M[(MySQL 8)]
    J -->|StringRedisTemplate / Redisson| R[(Redis 7)]
    J -->|SSE 透传| A[FastAPI + LangChain :8000]
    A -->|OpenAI 兼容协议| D[DeepSeek]
    A -->|pymysql / redis| M
    A -->|领券回调| J
    A -.->|XADD| R
    R -.->|Stream 消费者| J
```

秒杀链路（Lua 原子校验 + Stream 异步落库）：

```mermaid
sequenceDiagram
    participant U as 用户
    participant J as Java
    participant R as Redis(Lua)
    participant S as Stream
    participant DB as MySQL
    U->>J: POST /voucher-order/seckill/{id}
    J->>R: EVAL seckill.lua（库存/一人一单/XADD）
    R-->>J: 0 成功 / 1 库存不足 / 2 重复下单
    J-->>U: 立即返回订单 id
    S->>J: 异步消费 stream.orders
    J->>DB: Redisson 锁 + @Transactional 落单并扣库存
```

### 并发验证

`SeckillLuaTest.hundredConcurrentRequestsNeverOversell` 用 100 线程并发执行同一 Lua 脚本，实测结果：

| 指标 | 结果 |
|---|---|
| 并发请求 | 100 |
| 初始库存 | 20 |
| 成功下单 | 20 |
| 库存不足 | 80 |
| 最终库存 | 0（无超卖） |
| 耗时 | 约 28 ms（本机 Redis，Lua 脚本层） |

> 该数据为 Redis Lua 脚本层压测，不含 HTTP 与数据库落单耗时。复现：`MYSQL_PASSWORD=xxx mvn -f hm-dianping/pom.xml test`。

## 环境要求

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | 21+ | Spring Boot 4 基线 17，本项目用 21 |
| Maven | 3.6.3+ | |
| MySQL | 8.x | 库名 `hmdp` |
| Redis | 6+ | 默认 127.0.0.1:6379 无密码 |

## 启动步骤

### 方式 C：Windows 双击脚本（最快，本地已装依赖时用）

仓库根目录四个 bat，**双击即用**：

| 脚本 | 作用 |
|---|---|
| `start-hmdp.bat` | 启动后端 / AI / Nginx（端口已占用自动跳过），轮询等待就绪后打印状态 |
| `stop-hmdp.bat` | 按端口查 PID 强停三个应用服务；**MySQL/Redis 保留不停** |
| `restart-hmdp.bat` | 先停后起 |
| `status-hmdp.bat` | 查看 8080/8081/8000/3306/6379 监听状态 |

脚本默认 `MYSQL_PASSWORD=123456`（可先在环境里设同名变量覆盖）；`DEEPSEEK_API_KEY` 从用户环境变量读取。
AI 用 WorkBuddy 内置 Python（`%USERPROFILE%\.workbuddy-ai\binaries\python\versions\3.13.12\python.exe`，唯一装了 langchain/uvicorn 的环境）。
冷启动约 10~15 秒，脚本会轮询等待，无需手动判断。

### 方式 A：Docker Compose（推荐，一条命令起全栈）

```bash
cp .env.example .env
# 编辑 .env，填写 MYSQL_PASSWORD 与 DEEPSEEK_API_KEY
docker compose up -d --build
docker compose logs -f backend
```

访问 http://127.0.0.1:8080 。停止：`docker compose down`（加 `-v` 会一并删除数据库卷）。
MySQL / Redis / 后端 / AI / Nginx 全部由 Compose 编排，容器间通过服务名互通，无需本地安装 JDK/MySQL/Redis。
MySQL 初始化会依次执行 `hmdp.sql` 与 `migration_v5~v7`（含全商户券与新表），后端启动时自动把秒杀库存写入 Redis。
若本机 3306/6379/8080 等端口已被占用，可在 `.env` 里改宿主机端口：`MYSQL_HOST_PORT=13306`、`REDIS_HOST_PORT=16379`、`BACKEND_HOST_PORT=18081`、`AI_HOST_PORT=18000`、`NGINX_HOST_PORT=18080`，然后访问 `http://127.0.0.1:18080`。

### 方式 B：本地手动启动

> 仓库不含 `nginx.exe`（二进制不入库），本地方式需自行将 nginx 解压到 `nginx-1.18.0/`，或直接用方式 A。

```bash
# 0. 配置本地环境变量（密码只放环境变量，不写进仓库）
export MYSQL_PASSWORD=你的数据库密码

# 1. 建库并导入数据（MySQL 8 严格模式需先关，因 SQL 含零日期默认值）
mysql -uroot -p"$MYSQL_PASSWORD" -e "DROP DATABASE IF EXISTS hmdp; CREATE DATABASE hmdp DEFAULT CHARSET utf8mb4;"
(echo "SET SESSION sql_mode='';"; cat hm-dianping/src/main/resources/db/hmdp.sql) \
  | mysql -uroot -p"$MYSQL_PASSWORD" --default-character-set=utf8mb4 hmdp

# 2. 打包并启动后端（8081）
cd hm-dianping && mvn -DskipTests package
MYSQL_PASSWORD=123456 java -jar target/hm-dianping-0.0.1-SNAPSHOT.jar
# 开发期也可直接：MYSQL_PASSWORD=123456 mvn spring-boot:run

# 3. 启动 AI 小助手（8000，需 DEEPSEEK_API_KEY；MYSQL_PASSWORD 已在上面导出）
cd ai-agent && export DEEPSEEK_API_KEY=sk-你的Key && python -m uvicorn app.main:app --host 127.0.0.1 --port 8000

# 4. 启动前端（8080）
#    首次：cd frontend && npm install && npm run build
cd nginx-1.18.0 && ./nginx.exe
```

开发前端时可用 `cd frontend && npm run dev`（5173 端口，已配置 /api 代理到 8081）。

> 三个服务建议各开一个终端窗口常驻。用 `java -jar` 比 `mvn spring-boot:run` 更稳（后者多一层 Maven 进程，容易被回收）。

访问 http://127.0.0.1:8080 ，右下角橙色气泡就是 AI 小助手。

## 数据库/Redis 配置

`hm-dianping/src/main/resources/application.yaml`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://127.0.0.1:3306/hmdp
    username: root
    password: ${MYSQL_PASSWORD:}
  data:
    redis:            # Spring Boot 3+ 前缀为 spring.data.redis
      host: 127.0.0.1
      port: 6379
```

数据库密码由 `MYSQL_PASSWORD` 环境变量注入，启动后端前设置（例：`MYSQL_PASSWORD=123456`）。

## 商家素材与地图找店

### 商家素材

- `tb_shop` 现有 **134 家**：原 14 家杭州商户 + 新增 120 家，覆盖北京、上海、广州、深圳、成都、杭州、武汉、南京、西安、重庆、长沙、厦门 12 个城市，每城 10 个分类各 1 家。
- 新商户坐标均为 GCJ-02；封面使用本地 SVG：`frontend/public/imgs/shops/type-{1..10}.svg`，构建后自动复制到 `nginx-1.18.0/html/hmdp/imgs/shops/`，无外链防盗链问题。
- 已有库只需执行幂等脚本（可重复执行）：
  ```bash
  mysql -uroot -p123456 --default-character-set=utf8mb4 hmdp \
    < hm-dianping/src/main/resources/db/migration_v3_more_shops.sql
  ```
- 新商户写入后需重启后端：`ShopCachePreheater` 会把全部 134 家坐标写入 Redis 全局 GEO key `shop:geo:all`（同时保留原有按分类分组的 GEO key）。

### 地图找店

- 入口：顶部导航「地图找店」→ `/map`；商户列表页「地图找店」按钮会带上当前城市与坐标。
- 能力：城市切换、地标/商圈关键词搜索（`TMap.service.Suggestion`）、逆地址解析（`TMap.service.Geocoder.getAddress`）、拖拽地图后按中心点检索、商户标记与列表联动、半径/分类筛选。
- 接口：`GET /api/shop/nearby?x=<经度>&y=<纬度>&radius=<米>&typeId=<可选>&current=1&pageSize=30`，返回带距离的有序商户列表。radius 范围 100~50000 米，默认 10000 米。
- 合规：使用腾讯地图官方 GL JS，key 由 WorkBuddy 本地代理托管（前端 `__WB_HTTP_PORT__` / `__WB_TMAP_SECRET__` 占位符由预览运行时替换，不暴露明文 key）。直接通过 nginx 访问且未注入代理时，地图页会自动降级为「城市/坐标 + 商户列表」模式，地点检索不可用。
- 独立验证：用 WorkBuddy 打开仓库根目录的 `map-preview.html`，可直接看到地图、地点搜索与逆地址解析效果。
- 自带 key（非默认场景）：到[腾讯位置服务控制台](https://lbs.qq.com/dev/console/application/mine)创建应用与 Key，勾选 JavaScript GL / WebServiceAPI 并配置 Referer 域名白名单；删除 `frontend/index.html` 中的 `_TMapSecurityConfig` 脚本，把 SDK URL 改成 `https://map.qq.com/api/gljs?v=1.exp&libraries=service&key=Please apply for your own key at the Tencent Location Service Open Platform and replace this placeholder`。生产环境建议由后端代理 key 鉴权，避免前端明文暴露。

## 功能闭环（评价 / 券包 / 通知 / 收藏 / 榜单）

在原有"笔记 + 秒杀领券"基础上补齐本地生活核心闭环：

| 模块 | 能力 | 关键接口 |
|---|---|---|
| 评价体系 | 已核销订单才能评价（防刷）；总体/口味/环境/服务四维评分；评价后回写商户评分与评价数；详情页展示评分分布与评价列表 | `POST /review`、`GET /review/list`、`GET /review/stats/{shopId}` |
| 券包/订单 | 普通券购买、秒杀券、我的券包、核销码、核销、取消/退款（已支付秒杀券退款回补 DB+Redis 库存） | `POST /voucher-order/buy/{id}`、`GET /voucher-order/my`、`POST /voucher-order/{id}/use`、`POST /voucher-order/{id}/cancel` |
| 站内通知 | 点赞/评论/关注触发通知，Header 铃铛未读数轮询，点击跳转并已读 | `GET /notification/list`、`/unread-count`、`POST /notification/read/{id}`、`/read-all` |
| 收藏 | 商户/笔记收藏切换与列表，个人中心「我的收藏」 | `POST /favorite/{type}/{id}`、`GET /favorite/is/{type}/{id}`、`GET /favorite/list` |
| 榜单 | 评分 60% + 销量 25% + 评价数 15% 的商户热榜，支持分类筛选 | `GET /shop/rank` |
| 关注/粉丝 | 关注/粉丝列表、`tb_user_info.fans/followee` 计数维护 | `GET /follow/following/{id}`、`GET /follow/fans/{id}` |
| 签到积分 | 每日签到 +5 积分（重复签到拦截），返回连续天数与积分 | `POST /user/sign`、`GET /user/sign/status` |
| 搜索增强 | 商户按名称/商圈/地址搜索 + 分类 + 排序（综合/评分/人气/价格）+ 分页；笔记按标题/正文搜索；搜索页展示相关笔记；首页最近搜索 | `GET /shop/search`、`GET /blog/search`、`GET /blog/of/shop` |

安全与质量补强：

- **角色权限**：`tb_user.role`（0 用户 / 1 商家 / 2 管理员）。`POST/PUT /shop`、`POST /voucher`、`POST /voucher/seckill` 需 `role >= 1`，普通用户返回 403；`ADMIN_EMAILS` 白名单账号登录后自动成为管理员（`ADMIN_EMAILS=a@x.com,b@y.com`）。
- **XSS**：笔记详情用 DOMPurify 白名单渲染；后端 `saveBlog` 同步清洗脚本/事件属性并校验标题正文长度。
- **上传安全**：后缀 + 文件头魔数双校验；`tb_upload` 记录归属，仅上传者本人或管理员可删除。
- **游客访问修复**：`/user/public/{id}`、`/user/info/{id}`、`/blog/of/shop`、`/blog/search`、`/review/list`、`/review/stats/*`、`/follow/following/*`、`/follow/fans/*`、`/shop/rank`、`/shop/search` 开放只读；游客不再被踢去登录。
- **订单号精度**：订单号为长整型，接口返回字符串（`VoucherOrderVO.id` 序列化为 String），避免 JS 精度丢失导致核销/评价失败。
- **工程化**：Swagger UI `http://127.0.0.1:8081/swagger-ui.html`（`/v3/api-docs`）、健康检查 `GET /actuator/health`、GitHub Actions CI（`.github/workflows/ci.yml`，后端测试 + 前端构建）。

> 演示边界：无真实支付，下单/秒杀成功即视为已支付（`status=2`）；核销为本人模拟；关注 Feed 只推给发布时已有粉丝，新粉丝不回填历史。

## 从 Spring Boot 2.3 → 4.2 的改造点

| # | 问题 | 处理 |
|---|---|---|
| 1 | `javax.*` 命名空间 | 全量替换为 `jakarta.*`（22 处） |
| 2 | `spring-boot-starter-aop` 不存在 | 改名 `spring-boot-starter-aspectj` |
| 3 | MyBatis-Plus 不兼容 | 换 `mybatis-plus-spring-boot4-starter` 3.5.19 |
| 4 | 3.5.9+ `IService`/`ServiceImpl` 移包 | `extension.service` → `mybatisplus.spring.service` |
| 5 | 3.5.9+ 分页插件拆分 | 补 `mybatis-plus-jsqlparser` 依赖 |
| 6 | `count()` 返回类型 Integer→Long | 2 处变量类型调整 |
| 7 | `spring.redis` 前缀失效 | 改 `spring.data.redis` |
| 8 | MySQL 驱动旧坐标 | `mysql:mysql-connector-java` → `com.mysql:mysql-connector-j` |
| 9 | PathPatternParser 严格匹配 | 拦截器排除路径、`@*Mapping` 全部补前导 `/` |
| 10 | Redis Stream 消费组不存在导致消费线程死循环 | 启动时自动 `XGROUP CREATE stream.orders g1 0 MKSTREAM` |
| 11 | 逻辑过期缓存无预热则详情页 404 | 新增 `ShopCachePreheater` 启动预热缓存 + GEO |
| 12 | Redisson 硬编码远程地址 | 改为读 `spring.data.redis.*` 配置 |

## 邮箱验证码说明

- 配置 `MAIL_USERNAME` / `MAIL_FROM` / `MAIL_PASSWORD` 后通过 SMTP 发信（默认 `smtp.qq.com:465`，SSL），
  发件人地址由环境变量提供，不写入仓库；邮件正文含 **6 位随机数字验证码**，5 分钟内有效。
- QQ 邮箱密码必须使用 **SMTP 授权码**（QQ 邮箱 → 设置 → 账号 → 开启 IMAP/SMTP → 生成授权码），
  通过环境变量注入，不要写进代码或仓库：

  ```bash
  MAIL_USERNAME=你的邮箱@qq.com MAIL_FROM=你的邮箱@qq.com MAIL_PASSWORD=你的16位授权码 mvn spring-boot:run
  ```

  仅本地演示时可设 `MAIL_DEV_ECHO=true` 让接口回显验证码（`devCode`），生产必须保持默认 `false`：
  SMTP 故障时回显验证码等于允许任意邮箱登录。
- 未配置授权码时不发真实邮件，只打印日志（`[邮箱验证码] ... 验证码：xxx`），
  本地需手动设 `MAIL_DEV_ECHO=true` 才会回显并自动填入。
- 存量用户没有邮箱，升级脚本会用 `手机号@hmdp.local` 占位，可直接用邮箱验证码登录。

## 数据库升级（已有库）

```bash
mysql -uroot -p"$MYSQL_PASSWORD" --default-character-set=utf8mb4 hmdp \
  < hm-dianping/src/main/resources/db/migration_v2_email.sql
mysql -uroot -p"$MYSQL_PASSWORD" --default-character-set=utf8mb4 hmdp \
  < hm-dianping/src/main/resources/db/migration_v4_constraints.sql
mysql -uroot -p"$MYSQL_PASSWORD" --default-character-set=utf8mb4 hmdp \
  < hm-dianping/src/main/resources/db/migration_v5_voucher_endtime.sql
mysql -uroot -p"$MYSQL_PASSWORD" --default-character-set=utf8mb4 hmdp \
  < hm-dianping/src/main/resources/db/migration_v6_all_shops_vouchers.sql
mysql -uroot -p"$MYSQL_PASSWORD" --default-character-set=utf8mb4 hmdp \
  < hm-dianping/src/main/resources/db/migration_v7_features.sql
```

> `migration_v4_constraints.sql` 给 `tb_follow`、`tb_voucher_order` 补业务唯一索引
> （一人一单 / 不可重复关注），会先清理历史重复数据，可重复执行。
>
> `migration_v5_voucher_endtime.sql` 把演示秒杀券（id=10）有效期延至 2026-12-30，可重复执行。
> 执行后必须手动 `redis-cli EXPIRE seckill:stock:10 2592000`，否则库存 key 比券提前过期，Lua 会判定售罄（原因见脚本注释）。
>
> `migration_v6_all_shops_vouchers.sql` 给全部 134 家商户各补 1 张普通券 + 1 张秒杀券（有效期至 2026-12-30），
> 幂等，已有券的商户跳过。执行后必须按脚本注释批量补 Redis 库存 key；
> 在 Git Bash 中遍历 mysql 输出务必 `tr -d '\r'`，否则 key 名会带尾部回车。
>
> `migration_v7_features.sql` 新增：`tb_user.role`（角色）、`tb_voucher_order.redeem_code`（核销码）、
> `tb_shop_review`（评价）、`tb_notification`（通知）、`tb_favorite`（收藏）、`tb_upload`（上传归属）
> 以及 blog/comment/voucher 查询索引，幂等可重复执行。全新导入 `hmdp.sql` 已包含以上结构。

## 图片上传目录

- 后端由 `hmdp.upload.dir`（环境变量 `UPLOAD_DIR`）决定落盘目录，默认 `upload/`；
  Windows 一键脚本已默认指向 `nginx-1.18.0/html/hmdp/imgs`。
- Docker Compose 使用共享卷 `upload-data`：后端写 `/data/uploads`，nginx 通过
  `location /imgs/blogs/` 别名读取，因此容器化部署上传同样可用。
- 上传限制：仅 jpg/jpeg/png/gif/webp，单文件 ≤ 10MB；删除接口为
  `DELETE /upload/blog?name=...`，文件名做白名单与规范化路径校验，防止目录穿越。
- AI 小助手为独立 Python 服务，Java 只做透传；未启动时前端会提示「AI 助手暂时不可用」，不影响点评主流程。

## AI 小助手

详见 [`ai-agent/README.md`](ai-agent/README.md)。

| 项 | 值 |
|---|---|
| 技术栈 | FastAPI + LangChain 1.x + DeepSeek（OpenAI 兼容协议） |
| 端口 | 8000（Java 反代 `/ai/**`） |
| 流式 | SSE 逐 token 推送（`/ai/chat/stream`），前端逐字渲染 |
| 会话 | Redis `ai:sess:{id}`，最近 20 条，TTL 7 天，**重启不丢** |
| 工具 | 分类、搜索、详情、GEO 附近（自动定位）、口味推荐、优惠券、**真实领券**、**我的券包**、**商户评价**、探店笔记 |

调用链：

```
浏览器 ──SSE──▶ Nginx(/api, proxy_buffering off) ──▶ Java(StreamingResponseBody)
       ──▶ Python(FastAPI + astream_events) ──▶ DeepSeek
                                              └──▶ MySQL/Redis；领券时回调 Java 秒杀接口
```

三个关键坑：

1. Java `RestClient` 默认发 h2c 升级请求，uvicorn 不认 → body 丢失（422）。必须强制 HTTP/1.1。
2. Nginx 的 `/api` 必须 `proxy_buffering off`，否则 SSE 被攒成一次性返回。
3. 流式响应客户端断开时，会话落库必须放在 `finally`，否则丢历史。
