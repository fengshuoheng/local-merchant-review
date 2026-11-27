# 黑马点评（hm-dianping）· 二次开发版

## 项目简介

本项目基于黑马程序员《黑马点评》课程项目（hm-dianping）二次开发，保留课程原有的商户缓存、GEO 附近商户、点赞关注、优惠券秒杀等业务，并在此基础上补齐了可实际运行、可解释的工程化能力：

- **AI 点评总结**：聚合商户下的探店笔记，调用 DeepSeek 生成点评；支持 Redis 缓存（30 分钟）、SSE 流式输出、并发限流、超时降级与 token 用量日志。
- **布隆过滤器**：基于 Redisson `RBloomFilter` 拦截不存在的商户 id，避免无效请求穿透到 MySQL。
- **Docker Compose 一键启动**：MySQL 8 + Redis 6 + 应用镜像，附带与实体类一致的初始化 SQL。
- **配置外置**：数据库、Redis、DeepSeek Key 全部通过环境变量注入，仓库内不保存任何密钥。

> 已补充实测数据与复现脚本，见下方「实测」章节。

## 实测

测试环境：Windows 11 · JDK 21（编译目标 1.8）· MySQL 8 与 Redis 同机 · 服务单实例、无额外调优。
复现脚本：`scripts/bench_seckill.py`（仅标准库，无第三方依赖）。

| 场景 | 条件 | 结果 |
| --- | --- | --- |
| 秒杀防超卖 | 200 并发、100 库存、200 个不同用户 | 成功 100 单、失败 100 单（均为「库存不足」）；Redis 库存归 0，MySQL 订单表 100 行、库存 0 → **0 超卖** |
| 秒杀吞吐 | 同上 | 200 请求 2.04s，约 98 req/s，P50 25ms、P95 1.4s（同步落库后受 DB 写入影响） |
| 一人一单 | 同一用户并发 50 次 | 成功 1 次，49 次返回「不能重复下单」，库存仅扣 1 |
| 商户详情（缓存命中） | 串行 200 次 | P50 6.4ms / P95 23.8ms |
| 商户分类列表 | 串行 200 次 | P50 3.6ms |
| 应用启动 | — | 6.6s，布隆过滤器加载 10 个商户 id |

## 技术栈

| 分类 | 技术 | 版本 / 说明 |
| --- | --- | --- |
| 语言 | Java | 8（编译目标 1.8） |
| 框架 | Spring Boot | 2.3.12.RELEASE |
| Web | Spring MVC | 同步接口 + `SseEmitter` 流式接口 |
| 持久层 | MyBatis-Plus | 3.4.3 |
| 数据库 | MySQL | 8.0，utf8mb4 |
| 缓存 | Redis / Lettuce | Redis 6，`StringRedisTemplate` |
| 分布式能力 | Redisson | 3.13.6（分布式锁、布隆过滤器） |
| 工具库 | Lombok / Hutool | Lombok 随 Boot；Hutool 5.7.17 |
| 大模型 | DeepSeek Chat Completions | OpenAI 兼容协议，`deepseek-chat` |
| 构建 | Maven | 多阶段 Docker 构建 |
| 部署 | Docker / Docker Compose | `eclipse-temurin:8-jre` 运行 |

## 架构与模块

```mermaid
flowchart LR
    FE[前端 / curl] -->|GET /ai/summary<br/>GET /ai/summary/stream| AIC[AiSummaryController]
    AIC --> AIS[AiSummaryServiceImpl]
    AIS -->|读缓存| R[(Redis)]
    AIS -->|未命中，提交任务| POOL[有界线程池<br/>Semaphore 4]
    POOL --> DS[DeepSeekClient]
    DS -->|SSE 增量| AIS
    AIS -->|message / done / error| FE
    AIS -->|流结束后写回 30min| R

    FE -->|GET /shop/id| SC[ShopController]
    SC --> SS[ShopServiceImpl]
    SS -->|contains id| BF[(Redisson 布隆过滤器)]
    SS -->|缓存命中| R
    SS -->|回源| DB[(MySQL)]
```

| 模块 | 位置 | 职责 |
| --- | --- | --- |
| 控制器 | `src/main/java/com/hmdp/controller` | 对外 REST 接口，AI 流式接口返回 `SseEmitter` |
| 业务层 | `src/main/java/com/hmdp/service` | 商户、笔记、用户、优惠券、AI 总结等业务 |
| 模型客户端 | `src/main/java/com/hmdp/client/DeepSeekClient` | 封装 DeepSeek 非流式 / 流式调用、usage 解析 |
| 配置 | `src/main/java/com/hmdp/config` | Redisson、RestTemplate 超时、AI 线程池与信号量、布隆过滤器初始化 |
| 工具 | `src/main/java/com/hmdp/utils` | Redis 常量、登录拦截、布隆过滤器守卫、ID 生成等 |
| 初始化 SQL | `sql/init.sql` | 建库建表 + 演示数据（与实体类字段一致） |

AI 请求链路：`Controller → 缓存检查 → 信号量 → 线程池 → DeepSeekClient → SSE 推送 → 写缓存`。同步接口复用同一套缓存、素材聚合与降级逻辑，不经过线程池。

## 快速开始

### 方式一：Docker Compose（推荐）

```powershell
Copy-Item .env.example .env      # 填入 DB_PASSWORD 和 DEEPSEEK_API_KEY
docker compose up -d --build
docker compose logs -f app
```

三条命令完成后访问：

- 商户详情：<http://localhost:8081/shop/1>
- AI 同步总结：<http://localhost:8081/ai/summary?shopId=1>
- AI 流式总结：`curl.exe -N "http://localhost:8081/ai/summary/stream?shopId=1"`

说明：

- MySQL 映射到宿主机 `13306`、Redis 映射到 `16379`，避免与本机已安装的服务冲突；应用容器内仍使用 `mysql:3306`、`redis:6379`。
- `sql/init.sql` 只在 MySQL 数据卷首次创建时执行。需要重新初始化时执行 `docker compose down -v` 后再启动。
- MySQL healthcheck 通过后应用才会启动，首次启动通常需要 20～60 秒。
- 不填 `DEEPSEEK_API_KEY` 也能启动，AI 接口会返回明确的未配置提示。

### 方式二：本地启动

前置条件：JDK 8 或 11、Maven、MySQL 8、Redis 6。

1. 初始化数据库：

   ```bash
   mysql -uroot -p < sql/init.sql
   ```

2. 设置环境变量（Spring Boot 不会自动读取 `.env`，本地运行时需手动导出）：

   ```powershell
   $env:DB_HOST="localhost"
   $env:DB_PORT="3306"
   $env:DB_NAME="hmdp"
   $env:DB_USERNAME="root"
   $env:DB_PASSWORD="你的数据库密码"
   $env:REDIS_HOST="localhost"
   $env:REDIS_PORT="6379"
   $env:DEEPSEEK_API_KEY="sk-你的key"
   ```

   > 默认激活 `local` profile，`src/main/resources/application-local.yaml` 里已填本机数据库密码（该文件已被 git / docker 忽略）。如果你的密码不同，改这个文件即可，不需要每次导出环境变量。

3. 启动：

   ```bash
   mvn spring-boot:run
   # 或
   mvn clean package -DskipTests
   java -jar target/hm-dianping-0.0.1-SNAPSHOT.jar
   ```

### 配置项

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | `8081` | 应用端口 |
| `DB_HOST` / `DB_PORT` | `localhost` / `3306` | MySQL 地址 |
| `DB_NAME` | `hmdp` | 数据库名 |
| `DB_USERNAME` / `DB_PASSWORD` | `root` / 空 | 数据库账号密码 |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis 地址 |
| `REDIS_PASSWORD` / `REDIS_DATABASE` | 空 / `0` | Redis 密码与库号 |
| `DEEPSEEK_API_KEY` | 空 | 为空时 AI 接口返回配置提示，不抛 500 |
| `DEEPSEEK_BASE_URL` | `https://api.deepseek.com` | 接口地址 |
| `DEEPSEEK_MODEL` | `deepseek-chat` | 模型名 |

更多 AI 参数在 `src/main/resources/application.yaml` 的 `ai.summary` 下：缓存时长、素材条数、SSE 超时、并发数与队列长度。

## 接口一览

### AI 点评总结（本次新增）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/ai/summary?shopId=1` | 同步返回 `Result`，`data` 为点评文本；命中缓存直接返回 |
| GET | `/ai/summary/stream?shopId=1` | SSE 流式返回，`Content-Type: text/event-stream` |

SSE 事件约定：

| 事件 | data 示例 | 说明 |
| --- | --- | --- |
| `message` | `{"content":"环境安静，"}` | 增量文本，可能出现多次 |
| `done` | `{"content":"完整点评","cached":false,"usage":{"promptTokens":812,"completionTokens":96,"totalTokens":908},"firstTokenMs":640,"elapsedMs":4210}` | 正常结束；命中缓存时 `cached=true` 且不调用模型 |
| `error` | `{"message":"AI 生成超时，请稍后再试。"}` | 超时、未配置 Key、并发过载或上游异常时的兜底 |

流式调用示例：

```bash
curl.exe -N "http://localhost:8081/ai/summary/stream?shopId=1"
```

```javascript
const es = new EventSource('/ai/summary/stream?shopId=1');
es.addEventListener('message', e => append(JSON.parse(e.data).content));
es.addEventListener('done', e => { render(JSON.parse(e.data)); es.close(); });
es.addEventListener('error', e => { showFallback(e.data ? JSON.parse(e.data).message : '连接中断'); es.close(); });
```

`/ai/**` 被排除在登录拦截器之外：`EventSource` 无法携带自定义请求头，且点评内容为公开只读数据；服务端通过信号量限制并发，避免被刷。

### 课程原有接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/shop/{id}` | 商户详情（布隆过滤 + Redis 缓存 + 互斥锁重建） |
| GET | `/shop/of/type` | 按类型分页；传 `x`、`y` 时按 GEO 距离查询附近商户 |
| GET | `/shop/of/name` | 按名称关键字搜索 |
| POST / PUT | `/shop` | 新增 / 更新商户（更新后删除商户缓存） |
| GET | `/shop-type/list` | 商户类型列表（Redis 缓存） |
| POST | `/user/code` | 发送手机验证码 |
| POST | `/user/login` | 验证码或密码登录 |
| GET | `/user/me` | 当前登录用户 |
| GET | `/user/info/{id}` | 用户详情 |
| POST | `/user/sign` | 签到 |
| GET | `/user/sign/count` | 连续签到天数 |
| GET | `/blog/hot` | 热门笔记 |
| GET | `/blog/{id}` | 笔记详情 |
| GET | `/blog/likes/{id}` | 笔记点赞用户 |
| GET | `/blog/of/me` | 我的笔记 |
| GET | `/blog/of/user` | 指定用户的笔记 |
| GET | `/blog/of/follow` | 关注流（滚动分页） |
| POST | `/blog` | 发布笔记 |
| PUT | `/blog/like/{id}` | 点赞 / 取消点赞 |
| PUT | `/follow/{id}/{isFollow}` | 关注 / 取关 |
| GET | `/follow/or/not/{id}` | 是否已关注 |
| GET | `/follow/common/{id}` | 共同关注 |
| GET | `/voucher/list/{shopId}` | 商户优惠券列表 |
| POST | `/voucher` | 新增普通券 |
| POST | `/voucher/seckill` | 新增秒杀券（同时把库存写入 Redis） |
| POST | `/voucher-order/seckill/{id}` | 秒杀下单 |
| POST | `/upload/blog` | 上传笔记图片 |
| GET | `/upload/blog/delete` | 删除笔记图片 |

## 设计说明

### 为什么缓存 30 分钟

AI 总结的素材是商户下的历史笔记，短时间内不会频繁变化；而一次模型调用通常需要数秒并产生 token 费用。以 `cache:aiSummary:{shopId}` 为 key 缓存 30 分钟，可以在「内容新鲜度」和「调用成本 / 响应延迟」之间取平衡。流式生成结束后才写入完整结果，避免把半截文本写进缓存；缓存读写失败只记日志，不影响本次返回。

### 为什么用流式

大模型首 token 通常比完整响应快得多。SSE 基于普通 HTTP，浏览器 `EventSource` 原生支持，比 WebSocket 更轻，适合这种「服务端单向持续推送」的场景。流式读取在独立线程池中执行，Tomcat 工作线程只负责建立连接并返回 `SseEmitter`，不会被长达数十秒的模型调用占住。

### 为什么限流

模型调用是外部付费资源，并发过高会触发上游限流、拖长排队时间，也会耗尽本地线程。服务端使用 `Semaphore(4)` 控制同时进行的 AI 调用；拿不到许可立即返回「当前 AI 请求过多，请稍后再试」，不阻塞 Tomcat 线程。流式任务使用固定大小线程池，并配置有界队列（默认 8）与 `AbortPolicy` 作为第二道保护，提交被拒绝时快速失败，避免任务无限堆积。

### 布隆过滤器解决什么

缓存穿透指请求大量不存在的 id：Redis 未命中后每次都会打到 MySQL，而空值缓存只能在该 id 第一次查库之后才生效。启动时通过 `ApplicationRunner` 把 `tb_shop` 的全部 id 灌入 Redisson `RBloomFilter`（`tryInit(10000, 0.01)`），`ShopServiceImpl.queryById` 在查缓存和数据库之前先做 `contains`，不存在直接返回，避免无效查库。

### 误判怎么处理

布隆过滤器只有「一定不存在」和「可能存在」两种结果：

- **误判（假阳性）**：过滤器认为可能存在、实际不存在。请求会继续走缓存和数据库，查不到后写入 2 分钟空值缓存，后续重复请求被空值缓存挡住。
- **漏判（假阴性）**：对已灌入的 id 不会发生；通过接口新增商户时会在保存后同步写入过滤器。
- 过滤器初始化失败或查询异常时，`ShopBloomFilterGuard` 直接放行，宁可多查一次库，也不误伤正常商户。
- 删除商户后过滤器仍会放行，由数据库查询 + 空值缓存兜底。

### 超时与降级

`RestTemplate` 使用 `SimpleClientHttpRequestFactory`，连接超时 3 秒、读取超时 60 秒。以下情况都会转为可读提示，不会把异常抛给前端：

| 场景 | 同步接口 | 流式接口 |
| --- | --- | --- |
| 未配置 API Key | `Result.fail` 明确提示 | `error` 事件 |
| 并发超过 4 | `Result.fail` 提示稍后再试 | `error` 事件 |
| 连接 / 读取超时 | `Result.fail` 超时提示 | `error` 事件 |
| 上游非 2xx、返回空内容 | `Result.fail` 兜底文案 | `error` 事件 |
| 客户端提前断开 | — | 捕获后终止读取，释放信号量 |

每次调用都会记录 `promptTokens`、`completionTokens`、`totalTokens`、首 token 耗时与总耗时；流式响应的 usage 来自最后一个 SSE 分片。

## 项目结构

```text
hm-dianping
├── sql/init.sql                     # 建库建表 + 演示数据
├── src/main/java/com/hmdp
│   ├── client/DeepSeekClient.java   # DeepSeek 非流式 / 流式客户端
│   ├── config/                      # Redisson、RestTemplate、线程池、布隆过滤器
│   ├── controller/                  # REST 接口
│   ├── dto / entity / mapper        # 数据模型与持久层
│   ├── service/                     # 业务接口与实现
│   └── utils/                       # 常量、拦截器、布隆过滤器守卫等
├── src/main/resources
│   ├── application.yaml             # 配置全部走环境变量
│   ├── db/hmdp.sql                  # 课程原始 SQL（保留）
│   ├── mapper/VoucherMapper.xml
│   ├── seckill.lua / unlock.lua
├── Dockerfile                       # Maven 构建 + JRE 8 运行
├── docker-compose.yml               # MySQL + Redis + App
├── .env.example
└── README.md
```

## 诚实声明

**课程原有实现**（来自黑马点评课程，本项目保留或做了少量修复）：

- 手机验证码登录、Redis Token 登录态与拦截器；
- 商户详情缓存、空值缓存防穿透、互斥锁防击穿、更新后删缓存；
- Redis GEO 附近商户、商户类型缓存；
- 笔记发布 / 点赞排行、关注与共同关注、关注流滚动分页；
- 优惠券与秒杀券；Redisson 分布式锁示例（秒杀主链路使用 Lua 原子脚本）；
- 秒杀链路的 Redis + Lua 原子预扣库存与一人一单校验；
- 用户签到与连续签到统计。

**本人新增 / 改造**：

- `DeepSeekClient`：DeepSeek Chat Completions 封装，含流式 SSE 解析、usage 统计、错误处理；
- `AiSummaryServiceImpl` 与 `/ai/summary`、`/ai/summary/stream`：素材聚合、30 分钟 Redis 缓存、SSE 流式、`Semaphore(4)` 限流、有界线程池、超时降级、token 与耗时日志；
- Redisson 布隆过滤器：启动灌入商户 id，`queryById` 前置拦截；
- 配置外置：数据库 / Redis / DeepSeek 全部环境变量化，新增 `.env.example`、`.gitignore`；
- `sql/init.sql`、`Dockerfile`、`docker-compose.yml`；
- README 与代码注释清理；
- 修复互斥锁释放问题：原实现获取锁失败时会进入 `finally` 删除其他线程持有的锁，现改为只有成功加锁的线程才释放。

**已知限制**：

- 秒杀下单在 Lua 原子预扣成功后同步写入订单表（`self.createVoucherOrder`）；若写库失败，Redis 预扣不会回滚，属已知取舍；
- 秒杀券库存只在通过 `POST /voucher/seckill` 创建秒杀券时写入 Redis，直接导入 SQL 的秒杀券不会自动加载库存；
- 布隆过滤器在启动时全量加载；若绕过接口直接向数据库插入商户，需要重启应用才能生效；
- 商户更新不会主动清除该商户的 AI 总结缓存，最多等待 30 分钟自然过期；
- 图片上传目录仍沿用课程原配置（`D:\lesson\nginx-1.18.0\html\hmdp\imgs\`），非 Windows 环境需要自行调整 `SystemConstants`；
- 未实现支付、退款等订单后续流程。
