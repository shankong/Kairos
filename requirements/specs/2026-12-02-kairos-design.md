# Kairos（刻时）· 限时抢购平台 设计文档

- 日期：2026-12-02
- 用途：全栈开发岗位简历项目
- 技术栈：Spring Boot 3 + MyBatis-Plus + MySQL 8 + Redis 7 + RabbitMQ + 支付宝沙箱 + Vue 3 + Element-Plus
- 部署：阿里云 ECS（单机 Docker 中间件 + Nginx）

---

## 1. 项目意图与背景

**Kairos（刻时）** 是一个限时抢购平台。名字取自希腊语"恰当时机"（Kairos，与按部就班的 Chronos 相对）——限时抢购的本质，就是在对的时间出手。

本项目的目标是：为**没有完整项目经验**的求职者，提供一个可以在 2–3 周内完成主体、能部署上线、并在面试中讲得清楚的**分布式秒杀系统**。

**命名约定（已定）**：

- 品牌名：Kairos（刻时）；主仓库 `kairos`，后端 `kairos-server`，前端 `kairos-web`。
- Java 包名 `com.kairos`，启动类 `KairosApplication`。
- 数据库 `kairos_db`，后端产物 `kairos-server.jar`。
- 业务域标识保留 `seckill`：表名 `t_seckill_*`、Redis 前缀 `seckill:`、MQ 交换机/队列 `seckill.*`、接口路径 `/api/seckill/*`，表示"秒杀业务"，与品牌名区分。

项目的目的不是堆功能，而是完整走一遍：需求 → 设计 → 开发 → 联调 → 部署 → 演示。面试时能讲清楚"为什么这么设计、遇到了什么问题、怎么解决的"。

目标公司类型：中小型互联网公司。

## 2. 目标

- 实现秒杀核心链路：活动发布 → 缓存预热 → 用户抢购 → 异步下单 → 支付 → 订单完成/超时关闭。
- 用真实中间件体现分布式能力：Redis 原子操作、RabbitMQ 异步解耦、分布式锁、限流、幂等、最终一致性。
- 前后端分离，用户端 + 管理后台都能演示。
- 部署到阿里云 ECS，公网可访问。
- 产出可写进简历、可在面试中展开讲的技术点。

## 3. 非目标（本项目不做）

- 不做 Spring Cloud 微服务拆分（取舍见第 5 节）。
- 不做真实资金支付，只接支付宝沙箱。
- 不做退款、优惠券、多件商品购物车、物流。
- 不做推荐算法、社交功能。
- 不做 CI/CD 流水线，部署采用手动脚本。
- 压测不是必做项，有时间再做（JMeter 可选）。

## 4. 约束

- 开发者本人写代码，AI 只提供设计、计划、答疑和代码审查。
- 工期约 3 周，每天可投入时间有限。
- 本地已有 Java、Node、MySQL、Redis 开发环境；RabbitMQ 通过 Docker 安装。
- 只使用单台阿里云 ECS（建议 2 核 4G，Ubuntu 22.04）。
- 域名 + HTTPS 部署（用户已有/愿意购买域名）；需注意大陆地域 ICP 备案要求（见 15.2）。
- 支付宝使用沙箱环境，不涉及真实商户资质。

## 5. 方案选择回顾

| 方案 | 内容 | 结论 |
|------|------|------|
| A. 单体分模块 | 一个 Spring Boot 工程，Redis/MQ/锁体现分布式 | **采用**：工期可控，面试问题集中在秒杀链路 |
| B. Spring Cloud 微服务 | 拆商品/订单/用户服务 + Nacos/Gateway | 放弃：多 1–2 周，中小公司更看重落地能力 |
| C. 先单体后拆服务 | A 完成后拆订单服务演示演进 | 作为可选加分项，不阻塞主线 |

**为什么 A 也配叫"分布式项目"**：分布式能力来自多实例共享的 Redis、独立部署的 RabbitMQ、分布式锁、限流、幂等与最终一致性，而不是必须拆服务。面试时把"为什么不拆微服务"讲清楚，反而是加分项。

## 6. 角色与核心业务流程

### 6.1 角色

- **普通用户**：注册/登录、浏览秒杀活动、抢购、查看订单、支付。
- **管理员**：管理商品、创建/发布/下架秒杀活动、查看订单与统计。

### 6.2 秒杀主流程

```
管理员创建商品 → 创建秒杀活动（价格/库存/起止时间）→ 发布活动
        │
        ▼
Redis 预热：活动信息缓存 + 库存写入 Redis
        │
        ▼
用户进入详情页 ← 倒计时（以服务器时间为准）
        │
        ▼
开抢：点击「立即秒杀」
  ① 限流（用户维度 + IP 维度）
  ② 活动时间/状态校验（读 Redis 缓存）
  ③ Redis Lua 原子执行：判库存 → 扣库存 → 标记用户已购 → 返回结果
  ④ 成功：发送 RabbitMQ 异步下单消息；返回 requestId
        │
        ▼
前端轮询秒杀结果接口（每 500ms–1s，最多 10 秒）
        │
        ▼
MQ 消费者：幂等创建订单（DB 唯一索引兜底）→ DB 库存扣减 → 落待支付订单
        │
        ▼
轮询返回 orderNo → 跳转订单页 → 发起支付宝支付
        │
        ▼
支付宝异步回调 → 验签 → 幂等更新订单为已支付
        │
        └── 15 分钟未支付 → 延迟消息 → 关闭订单 → 回补 Redis/DB 库存
```

### 6.3 关键异常路径

| 场景 | 处理 |
|------|------|
| 重复点击 / 重复请求 | Redis 已购集合快速拦截；DB `(user_id, activity_id)` 唯一索引最终兜底 |
| MQ 消息重复投递 | 消费者按 `request_id` 幂等，重复消息直接 ACK |
| MQ 消费失败 | 有限次重试，超过后进入失败队列，人工排查 |
| Redis 扣减成功但 MQ 发送失败 | 接口返回失败并回补 Redis 库存；或本地消息表/发送确认后重试（见 6.4） |
| 支付回调重复 | 订单状态条件更新（`WHERE status=0`）+ 支付流水 `trade_no` 唯一 |
| 支付金额被篡改 | 回调时校验 `total_amount` 与订单金额一致 |
| 超时关单与支付并发 | 双方都用条件更新（关单 `WHERE status=0`，支付 `WHERE status=0`），以数据库行锁结果为准 |

### 6.4 消息可靠性的取舍

- 采用 RabbitMQ **publisher confirm**，发送失败时接口返回失败并回补 Redis 库存。
- 不引入本地消息表（会增加复杂度）；面试时可说明"当前为 confirm + 失败回补，若要求不丢单可升级为本地消息表/事务消息"。
- 消费端**手动 ACK**，业务幂等后再 ACK。

## 7. 技术架构

```
┌────────────────────────────────────────────────────────┐
│ 浏览器                                                   │
│  Vue3 + Vite + Element-Plus + Pinia + Axios             │
└───────────────────────┬────────────────────────────────┘
                        │ HTTPS / HTTP
┌───────────────────────▼────────────────────────────────┐
│ Nginx（静态资源 + /api 反向代理）                         │
└───────────────────────┬────────────────────────────────┘
┌───────────────────────▼────────────────────────────────┐
│ Spring Boot 单体应用（8080）                              │
│  Controller → Service → Mapper(MyBatis-Plus)            │
│  ├─ JWT 拦截器 + Redis 令牌校验                           │
│  ├─ 全局异常处理 / 统一响应                                │
│  ├─ Redis：缓存、库存、已购集合、限流、分布式锁              │
│  └─ RabbitMQ：下单消息、延迟关单消息                       │
└───────┬──────────────────┬──────────────────┬──────────┘
        │                  │                  │
   ┌────▼────┐        ┌────▼────┐        ┌────▼─────┐
   │ MySQL 8 │        │ Redis 7 │        │ RabbitMQ │
   └─────────┘        └─────────┘        └──────────┘
                        │
                 支付宝沙箱（异步回调）
```

### 7.1 后端技术选型

| 组件 | 选型 | 说明 |
|------|------|------|
| JDK | 17+（本地 21，编译目标 17） | Spring Boot 3.5 支持 17–24 |
| Spring Boot | 3.5.16 | Web、Validation |
| ORM | MyBatis-Plus 3.5.19（boot3 starter） | 分页插件、自动填充 |
| 认证 | JWT（jjwt）+ 自定义拦截器 + Redis 令牌白名单 | 比 Spring Security 轻，够用且好讲 |
| 缓存/锁 | Spring Data Redis + Redisson | Lua 脚本、分布式锁、限流 |
| 消息队列 | spring-boot-starter-amqp | 下单、延迟关单 |
| 支付 | alipay-sdk-java 4.x | 沙箱 |
| 参数校验 | Jakarta Validation | |
| 数据库 | MySQL 8 | |
| 构建 | Maven | |

### 7.2 前端技术选型

| 组件 | 选型 |
|------|------|
| 框架 | Vue 3.5（Composition API + `<script setup>`） |
| 构建 | Vite 8 |
| 语言 | TypeScript 6 |
| UI | Element-Plus |
| 状态 | Pinia 4（用户信息、token） |
| 路由 | Vue Router 5（路由守卫 + 管理端角色校验） |
| 请求 | Axios（统一实例：注入 JWT、统一错误提示、401 跳登录） |
| 类型 | TypeScript（严格模式） |
| 图表（可选） | ECharts（管理端统计） |

### 7.3 后端代码结构

```
kairos-server/
├── src/main/java/com/kairos/
│   ├── common/          # 统一响应、错误码、异常、常量
│   ├── config/          # Redis、RabbitMQ、MyBatis-Plus、Web 配置
│   ├── controller/      # 用户端 + 管理端
│   ├── service/         # 接口
│   │   └── impl/
│   ├── mapper/          # MyBatis-Plus Mapper
│   ├── entity/
│   ├── dto/             # 请求/响应对象
│   ├── mq/              # 生产者、消费者、消息体
│   ├── interceptor/     # JWT 拦截器
│   ├── util/            # JWT、订单号生成、Redis 脚本封装
│   └── KairosApplication.java
└── src/main/resources/
    ├── application.yml
    ├── application-dev.yml
    ├── application-prod.yml
    ├── lua/             # 秒杀库存 Lua 脚本
    └── mapper/          # 自定义 XML（如有）
```

## 8. 数据库设计

数据库名：`kairos_db`，字符集 `utf8mb4`。所有表含 `create_time`、`update_time`（MyBatis-Plus 自动填充）。

### 8.1 用户表 `t_user`

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT PK AUTO | |
| username | VARCHAR(50) | 唯一 |
| password | VARCHAR(100) | BCrypt 加密 |
| nickname | VARCHAR(50) | |
| phone | VARCHAR(20) | 可空 |
| role | TINYINT | 0 普通用户，1 管理员 |
| status | TINYINT | 0 禁用，1 正常 |
| create_time / update_time | DATETIME | |

索引：`uk_username(username)`

### 8.2 商品表 `t_product`

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT PK AUTO | |
| name | VARCHAR(100) | |
| subtitle | VARCHAR(200) | |
| image_url | VARCHAR(500) | 一期直接用外链 URL；文件上传接口列为可选加分项 |
| description | TEXT | |
| original_price | DECIMAL(10,2) | 原价 |
| status | TINYINT | 0 下架，1 上架 |
| create_time / update_time | DATETIME | |

### 8.3 秒杀活动表 `t_seckill_activity`

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT PK AUTO | |
| product_id | BIGINT | 关联商品 |
| seckill_price | DECIMAL(10,2) | 秒杀价 |
| stock | INT | 剩余库存（DB 侧） |
| initial_stock | INT | 初始库存，用于核对 |
| start_time | DATETIME | 开始时间 |
| end_time | DATETIME | 结束时间 |
| status | TINYINT | 0 草稿，1 已发布，2 已结束，3 已下架 |
| create_time / update_time | DATETIME | |

索引：`idx_status_start(status, start_time)`、`idx_product(product_id)`

状态流转（已定）：草稿 → 发布 → 结束/下架。**是否可抢购以接口层按 `start_time`/`end_time` 实时判断为准**；另用每分钟一次的定时任务把已过 `end_time` 的活动状态置为 2，仅用于列表展示，避免定时任务延迟影响业务判断。

### 8.4 秒杀订单表 `t_seckill_order`

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT PK AUTO | |
| order_no | VARCHAR(32) | 唯一，对外订单号；格式 `yyyyMMddHHmmssSSS` + 6 位随机数 |
| request_id | VARCHAR(64) | 唯一，幂等键；前端每次秒杀请求生成 UUID v4 |
| user_id | BIGINT | |
| activity_id | BIGINT | |
| product_id | BIGINT | |
| product_name | VARCHAR(100) | 下单快照 |
| amount | DECIMAL(10,2) | 实付金额 |
| status | TINYINT | 0 待支付，1 已支付，2 已关闭 |
| create_time | DATETIME | 下单时间 |
| pay_time | DATETIME | 支付时间 |
| close_time | DATETIME | 关闭时间 |

索引：
- `uk_order_no(order_no)`
- `uk_request_id(request_id)` —— 消息幂等
- `uk_user_activity(user_id, activity_id)` —— 防重复下单最终兜底
- `idx_user(user_id, create_time)`
- `idx_activity(activity_id)`

**设计说明**：同一用户同一活动只允许一单。活动超时关单后，该用户不能再次抢购（Redis 已购集合同时保留）。这是有意取舍，简化项目复杂度；面试时说明"如需允许重新抢购，可去掉唯一索引并引入购买批次号"。

### 8.5 支付流水表 `t_payment_record`

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT PK AUTO | |
| order_no | VARCHAR(32) | 关联订单 |
| trade_no | VARCHAR(64) | 支付宝交易号，唯一 |
| user_id | BIGINT | |
| amount | DECIMAL(10,2) | |
| status | TINYINT | 0 创建，1 成功 |
| pay_time | DATETIME | |
| raw_notify | TEXT | 原始回调报文（便于排查） |
| create_time | DATETIME | |

索引：`uk_trade_no(trade_no)`、`idx_order_no(order_no)`

### 8.6 可选表 `t_seckill_log`

记录秒杀请求日志（用户、活动、结果、耗时），用于管理端统计和问题排查。**非必做**，时间不足可省略。

## 9. Redis 设计

| Key | 类型 | 内容 | TTL |
|-----|------|------|-----|
| `seckill:activity:{activityId}` | Hash | 活动信息（商品名、价格、起止时间、状态） | 到活动结束后 1 小时 |
| `seckill:stock:{activityId}` | String | 剩余库存 | 同上 |
| `seckill:bought:{activityId}` | Set | 已抢购用户 ID | 同上 |
| `seckill:result:{requestId}` | String | 请求结果：`QUEUED` / `SUCCESS:{orderNo}` / `FAIL:{reason}` | 10 分钟 |
| `auth:token:{userId}` | String | 当前有效 JWT 的 jti 或 token 摘要（支持登出/踢下线） | 与 JWT 一致，如 2 小时 |
| `rate:seckill:user:{userId}` | String/Hash | 用户维度令牌桶 | 短 TTL |
| `rate:seckill:ip:{ip}` | String/Hash | IP 维度令牌桶 | 短 TTL |
| `lock:activity:{activityId}` | String | Redisson 分布式锁（发布/重置库存/手动关闭时使用） | 按锁释放 |

### 9.1 秒杀 Lua 脚本逻辑（设计描述，脚本由实现者编写）

输入：库存 key、已购集合 key、用户 ID、活动时间窗口。

原子执行：
1. 若当前时间不在活动窗口内 → 返回"未开始/已结束"。
2. 若用户已在已购集合中 → 返回"重复购买"。
3. 若库存 ≤ 0 → 返回"已售罄"。
4. 库存减 1，用户 ID 加入已购集合 → 返回成功。

整个脚本在 Redis 单线程内原子完成，避免"查库存—扣库存"之间的并发超卖。

返回码约定（已定）：`0` 成功、`1` 未开始、`2` 已结束、`3` 重复购买、`4` 已售罄；Java 侧再映射为统一错误码与提示文案。

### 9.2 缓存与数据库一致性

- 活动信息采用 Cache Aside：发布活动时写 Redis；管理端修改活动后删除缓存再重建。
- 库存以 Redis 为准做高并发扣减，数据库在 MQ 消费时同步扣减作为持久化与兜底。
- 提供管理端"库存核对"接口或定时任务（可选）：比较 Redis 库存 + 已售数量与 DB 库存/订单数是否一致。

### 9.3 限流参数（已定为实现基准，可调）

- 用户维度：每秒 1 次，突发容量 3（令牌桶）。
- IP 维度：每秒 10 次，突发容量 20。
- 实现：Redis + Lua 令牌桶，或 Redisson `RRateLimiter`；超限返回"操作太频繁，请稍后再试"。
- 说明：参数通过配置文件读取，压测阶段再调整，不写死在代码里。

## 10. RabbitMQ 设计

### 10.1 交换机与队列

| 名称 | 类型 | 用途 |
|------|------|------|
| `seckill.order.exchange` | direct | 下单消息 |
| `seckill.order.queue` | queue | 消费者创建订单，routing key `order.create` |
| `seckill.order.dlx` | direct | 下单失败/重试耗尽 |
| `seckill.order.fail.queue` | queue | 失败消息留档，人工处理 |
| `seckill.delay.exchange` | direct | 延迟关单入口 |
| `seckill.delay.queue` | queue | TTL 15 分钟，到期死信到关闭交换机 |
| `seckill.close.exchange` | direct | 关单消息 |
| `seckill.close.queue` | queue | 消费者关闭超时未支付订单 |

### 10.2 消息体（下单）

```json
{
  "requestId": "uuid",
  "userId": 1001,
  "activityId": 2001,
  "productId": 3001,
  "amount": 99.00,
  "timestamp": 1764670000000
}
```

### 10.3 可靠性策略

- 生产者：开启 publisher confirm；发送失败 → 回补 Redis 库存（Lua 原子回补）并返回失败。
- 消费者：手动 ACK；业务幂等命中唯一索引时视为成功 ACK；异常重试 **3 次**（间隔约 1s / 2s / 4s），仍失败则进入失败队列（`seckill.order.fail.queue`），不无限重试。
- 队列持久化 + 消息持久化。
- 延迟关单采用 TTL + 死信（不安装延迟插件，降低部署复杂度）。

## 11. 支付链路（支付宝沙箱）

### 11.1 流程

1. 用户在订单页点击"去支付" → 后端 `POST /api/payment/{orderNo}/create`：
   - 校验订单归属、状态为待支付、未超时。
   - 调用支付宝 SDK 创建网页支付（PC 场景用 `alipay.trade.page.pay`），金额取订单金额。
   - 返回支付表单/跳转 URL。
2. 浏览器跳转支付宝沙箱收银台，用沙箱买家账号完成支付。
3. 支付宝**异步回调** `POST /api/payment/notify`：
   - 验签（支付宝公钥）。
   - 校验 `app_id`、`out_trade_no`、`total_amount`、`trade_status`（`TRADE_SUCCESS` / `TRADE_FINISHED`）。
   - 幂等更新：`UPDATE ... SET status=1, pay_time=now WHERE order_no=? AND status=0`。
   - 插入/更新支付流水（`trade_no` 唯一）。
   - 向支付宝返回纯文本 `success`。
4. **同步跳转** `GET /api/payment/return`：仅用于把用户带回前端结果页，**不作为支付成功依据**。
5. 前端结果页轮询订单状态，展示最终结果。

### 11.2 关键注意点

- 异步回调必须公网可达。本地开发用内网穿透（natapp/cpolar），或提前部署 ECS 后在服务器上联调。
- 沙箱网关、appId、应用私钥、支付宝公钥全部放环境变量/本地配置，不进 Git。
- 回调接口不走 JWT 拦截器，但必须验签。
- 金额校验、订单状态校验、幂等缺一不可。

## 12. 认证与权限

- 注册：用户名唯一，密码 BCrypt。
- 登录：校验密码 → 生成 JWT（含 userId、role、jti，**有效期 2 小时**）→ 写入 Redis 白名单（TTL 同为 2 小时）→ 返回 token。
- 不做 refresh token；token 过期后前端收到 401 跳转登录页。演示足够，面试可说明升级方向。
- 请求：前端在 `Authorization: Bearer <token>` 携带；后端拦截器验签 + 校验 Redis 中存在 → 放行并写入用户上下文。
- 登出：删除 Redis 白名单键。
- 管理端接口：拦截器额外校验 `role=1`。
- 统一 401/403 响应，前端 Axios 拦截器处理跳转。

## 13. 接口清单

统一响应：`{ "code": 0, "message": "ok", "data": ... }`；错误码集中定义。

分页约定（已定）：入参 `page`（默认 1）、`size`（默认 10，最大 100）；出参 `{ list, total, page, size }`；页码超出范围返回空列表。

### 13.1 认证

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/auth/register` | 注册 |
| POST | `/api/auth/login` | 登录，返回 token + 用户信息 |
| POST | `/api/auth/logout` | 登出 |
| GET | `/api/auth/me` | 当前用户信息 |

### 13.2 用户端

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/seckill/activities` | 进行中/即将开始的活动列表 |
| GET | `/api/seckill/activities/{id}` | 活动详情（含 Redis 实时库存、服务器时间、倒计时） |
| POST | `/api/seckill/{activityId}` | 执行秒杀，返回 `requestId` |
| GET | `/api/seckill/result` | 轮询结果，参数 `requestId` |
| GET | `/api/orders` | 我的订单（分页、按状态筛选） |
| GET | `/api/orders/{orderNo}` | 订单详情 |
| POST | `/api/orders/{orderNo}/cancel` | 取消待支付订单（可选） |
| POST | `/api/payment/{orderNo}/create` | 创建支付宝支付 |
| POST | `/api/payment/notify` | 支付宝异步回调（无鉴权、验签） |
| GET | `/api/payment/return` | 支付宝同步返回跳转 |

### 13.3 管理端

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/admin/products` | 商品分页列表 |
| POST | `/api/admin/products` | 新增商品 |
| PUT | `/api/admin/products/{id}` | 修改商品 |
| DELETE | `/api/admin/products/{id}` | 删除/下架商品 |
| GET | `/api/admin/activities` | 活动分页列表 |
| POST | `/api/admin/activities` | 创建活动 |
| PUT | `/api/admin/activities/{id}` | 修改活动（未发布时） |
| POST | `/api/admin/activities/{id}/publish` | 发布活动（Redis 预热） |
| POST | `/api/admin/activities/{id}/offline` | 下架活动 |
| GET | `/api/admin/orders` | 订单查询（用户、活动、状态、时间） |
| GET | `/api/admin/dashboard/stats` | 统计：活动数、订单数、成交额、支付率 |

## 14. 前端页面

### 14.1 用户端

| 路由 | 页面 | 要点 |
|------|------|------|
| `/login`、`/register` | 登录/注册 | 表单校验 |
| `/` | 首页/活动列表 | 活动卡片、状态标签、倒计时 |
| `/seckill/:id` | 秒杀详情 | 大图、价格、倒计时（服务器时间校准）、抢购按钮、结果轮询 |
| `/orders` | 我的订单 | 分页、状态筛选、去支付 |
| `/orders/:orderNo` | 订单详情 | 订单信息、支付按钮、支付状态轮询 |
| `/pay/result` | 支付结果 | 展示最终状态，引导返回订单 |

### 14.2 管理端

| 路由 | 页面 | 要点 |
|------|------|------|
| `/admin/login` | 管理员登录 | 复用登录接口，校验角色 |
| `/admin/dashboard` | 数据概览 | 关键指标卡片 + 图表（可选） |
| `/admin/products` | 商品管理 | 表格 + 新增/编辑弹窗 + 图片 URL |
| `/admin/activities` | 活动管理 | 创建、发布、下架、库存展示 |
| `/admin/orders` | 订单管理 | 多条件查询、分页 |

### 14.3 交互细节

- 倒计时以服务端时间 `serverTime` 校准，避免本机时间不准。
- 抢购按钮防重复点击：点击后禁用，轮询结束再恢复。
- 轮询失败/超时给出明确提示，并提供"查看我的订单"入口。
- 管理端路由守卫校验 `role=1`。

## 15. 部署方案

### 15.1 本地开发

`docker-compose.yml` 提供：
- MySQL 8（3306，数据卷持久化；`mysql/init/schema.sql` 挂载到 `/docker-entrypoint-initdb.d/`，首次启动自动执行；重建库需删除数据卷）
- Redis 7（6379，设置密码）
- RabbitMQ 3-management（5672 + 15672 管理台）

后端 `mvn spring-boot:run`（dev profile），前端 `npm run dev`（Vite 代理 `/api` 到 8080）。

### 15.2 阿里云 ECS

- 规格：2 核 4G，Ubuntu 22.04 LTS。
- 安全组：仅开放 22、80、443；3306/6379/5672/15672 不对公网开放。
- 进程布局：
  - `docker compose`：MySQL、Redis、RabbitMQ。
  - 后端：`java -jar kairos-server.jar --spring.profiles.active=prod`，用 systemd 托管，监听 127.0.0.1:8080。
  - 前端：`npm run build` 产物上传至 Nginx 静态目录。
  - Nginx：静态资源 + `/api` 反代到 127.0.0.1:8080；SPA history 模式 fallback 到 `index.html`。
- 密钥/配置：数据库密码、Redis 密码、JWT secret、支付宝 appId/私钥/公钥全部通过环境变量或服务器本地配置文件注入，**不进 Git**。
- 备份：MySQL 每日 `mysqldump`（可写一个 cron 脚本，可选）。
- HTTPS：域名 A 记录指向 ECS 公网 IP；Nginx 监听 443（certbot 自动签发/续期证书），80 端口 301 跳转到 443。
- 支付宝回调地址（已定）：`notify_url = https://<域名>/api/payment/notify`，`return_url = https://<域名>/pay/result`，填入支付宝沙箱应用配置。
- **ICP 备案**：阿里云中国大陆地域对域名 80/443 访问要求 ICP 备案（通常 1–2 周）。若 ECS 尚未购买，优先选**香港地域**免备案；若已购买大陆 ECS，尽早提交备案，备案期间用 `http://IP:8080` 临时联调。

### 15.3 支付宝回调联调

沙箱异步回调要求公网可达。已定方案：**域名 + HTTPS**。

1. 本地开发：用 natapp/cpolar 把 8080 映射到公网，回调地址填映射域名，先跑通支付。
2. 上线后：回调地址使用 `https://<域名>/api/payment/notify`，与沙箱应用配置保持一致。
3. 服务器安全组只放行 80/443（以及 22），8080 不对公网开放。

## 16. 开发里程碑（3 周）

### 第 1 周：地基与基础功能

- D1：项目骨架、Maven 依赖、docker-compose、数据库建表、统一响应/异常、MyBatis-Plus 配置。
- D2：注册/登录/JWT 拦截器/Redis 白名单；前后端登录联调。
- D3–D4：商品管理 CRUD、活动创建/发布/下架、Redis 预热；管理端页面。
- D5–D6：用户端活动列表、详情页、倒计时。
- D7：缓冲/补进度，确保"发布活动 → Redis 有库存"跑通。

### 第 2 周：秒杀核心链路

- D8：Lua 原子扣库存、已购集合、限流；接口返回 requestId。
- D9：RabbitMQ 接入、下单消费者、订单落库、幂等；结果轮询接口。
- D10：前端轮询与下单结果页；重复点击/售罄/未开始等异常态。
- D11–D12：支付宝沙箱支付（创建支付、异步回调、验签、幂等、结果页）。
- D13：延迟关单 + 库存回补；并发/重复请求自测。
- D14：链路复盘，修复问题。

### 第 3 周：完善与上线

- D15–D16：管理端订单/统计、用户订单页完善、UI 打磨。
- D17–D18：阿里云部署（中间件、后端 systemd、Nginx、回调联调）。
- D19：端到端验收 + 可选 JMeter 压测。
- D20–D21：README（架构图、启动说明、接口文档、面试讲点）、简历项目描述。

## 17. 验收标准

- [ ] 管理员发布活动后，Redis 活动信息与库存正确预热。
- [ ] 秒杀接口在库存售罄后不再生成订单，DB 库存与订单数一致。
- [ ] 同一用户重复点击/并发请求只生成一单。
- [ ] MQ 重复消息不产生重复订单。
- [ ] 15 分钟未支付订单自动关闭，Redis 与 DB 库存正确回补。
- [ ] 支付宝沙箱可完整支付，订单状态变为已支付，重复回调不重复处理。
- [ ] 阿里云公网可访问，用户端与管理端主要页面可用。
- [ ] README 包含架构图、启动步骤、接口说明、面试可讲的技术点。
- [ ] （可选）JMeter 100 并发下无超卖。

## 18. 留给实现者的部分（不阻塞计划）

- 包名、项目名、模块内目录的最终命名。
- UI 视觉风格与具体布局（Element-Plus 默认风格即可）。
- 错误码编号规则、分页参数命名。
- 日志规范、是否引入 Swagger/Knife4f 接口文档（建议引入，成本低）。
- 单元测试范围（建议至少覆盖 Lua 扣减逻辑、订单幂等、支付回调验签分支）。
- 是否使用 ECharts、是否做秒杀日志表。
- 可选加分项：缓存穿透空值缓存、逻辑过期、JMeter 压测报告。

## 19. 面试可讲的技术点（写作素材）

1. 为什么不用数据库直接扣库存：行锁竞争、吞吐低；Redis 单线程 + Lua 原子性。
2. 如何防超卖：Lua 原子扣减 + DB 条件更新 `stock > 0` 双保险。
3. 如何防重复下单：Redis Set 快速拦截 + `(user_id, activity_id)` 唯一索引兜底。
4. 为什么用 MQ：削峰、异步、解耦；同步下单会把数据库打满。
5. 消息可靠性：publisher confirm + 手动 ACK + 幂等 + 失败队列。
6. 支付回调幂等：条件更新 + 流水号唯一 + 金额校验。
7. 超时关单：TTL + 死信队列 vs 定时扫描 vs 延迟插件，各自取舍。
8. Redis 与 DB 一致性：Cache Aside、以 Redis 为扣减入口、DB 异步落账、对账兜底。
9. 限流：令牌桶原理，用户 + IP 双维度。
10. 为什么是单体而不是微服务：团队规模、工期、运维成本；分布式能力不依赖服务拆分。

## 20. 风险与应对

| 风险 | 应对 |
|------|------|
| 支付宝沙箱回调不通 | 提前用内网穿透验证；必要时先部署 ECS |
| 工期超期 | 砍掉可选功能（秒杀日志、图表、压测），保核心链路 |
| 消息重复/丢失调试困难 | 加日志（requestId 贯穿全链路），保留失败队列 |
| Redis 与 DB 库存不一致 | 提供核对接口/定时对账；演示时主动说明 |
| 部署环境问题（防火墙/端口） | 提前检查安全组与 Nginx 配置，先跑通 HTTP |
| 大陆地域 ICP 备案耗时 | 优先选香港地域免备案；或提前提交备案，备案期用 IP + 端口联调 |
