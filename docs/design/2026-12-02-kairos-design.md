# Kairos（刻时）· 限时抢购平台 设计文档

- 方案二变更（待实现）：增加商品可用库存、发布预占和结束结算。原版只限制单场销量，同一商品的多场活动可能合计超卖。
- 上次更新：2026-12-17（重构为 MVP 版本：模拟支付、聚焦跑通与上线、补充可拓展性设计）
- 用途：学习高并发 + 求职作品
- 技术栈：Spring Boot 3.5 + MyBatis-Plus + MySQL 8 + Redis 7 + RabbitMQ + Vue 3 + Element-Plus
- 部署：单机（Docker Compose 中间件 + Nginx + jar）

---

## 1. 项目定位

Kairos 是一个限时抢购（秒杀）平台。名字取自希腊语"恰当时机"。

**这一版的目标**：小麻雀五脏俱全——先跑通、能上线、能演示完整的"发布活动 → 抢购 → 异步下单 → 支付 → 超时关单"链路，同时代码结构留好扩展点，后续可以平滑替换支付渠道、加功能，不用推倒重来。

命名约定：Java 包名 `com.kairos`；数据库 `kairos_db`；业务域标识 `seckill`（表 `t_seckill_*`、Redis 前缀 `seckill:`、MQ `seckill.*`、接口 `/api/seckill/*`）。

## 2. 目标（MVP 必须做到）

- 管理员管理商品、创建/发布/下架秒杀活动，草稿不占货，发布时从商品可用库存预占活动额度并预热 Redis，下架或到期归还未用额度。
- 用户浏览活动、查看倒计时、点击抢购，Redis Lua 原子扣库存，防超卖、防重复下单。
- 抢购成功发 RabbitMQ 异步下单，前端轮询结果拿到订单号。
- 订单支持"模拟支付"（不接真实支付渠道），支付状态流转幂等。
- 15 分钟未支付自动关单，按活动结算状态归还一次，详见 §7.1。
- 用户端 + 管理端主要页面可用，部署到一台服务器后公网能访问。
- 代码分层清晰，核心扩展点用接口隔离（见第 4 节）。

## 3. 非目标（这一版不做）

- 不接支付宝/微信等真实支付，只做模拟支付（预留支付网关接口）。
- 不做微服务拆分、退款、优惠券、购物车、物流、推荐。
- 不做 CI/CD，不做压测（有精力再补 JMeter）。
- 不做组件测试；前端以手动验收为主。

## 4. 可拓展性设计（重点）

不追求提前造轮子，只把**将来一定会变的地方**隔离出来：

| 扩展点 | 做法 | 将来怎么扩 |
|--------|------|-----------|
| 支付渠道 | 定义 `PaymentGateway` 接口（`pay(order)`），MVP 提供 `MockPaymentGateway` 实现；Controller 只依赖接口 | 新增 `AlipayPaymentGateway` 实现，按配置切换，订单/支付流水表不用改 |
| 业务分层 | Controller（参数校验、调用）→ Service 接口 → ServiceImpl（业务）→ Mapper（数据） | 新功能按同一套路加，逻辑不写进 Controller |
| 统一响应/错误码 | `Result<T>` + `ResultCode` 分段（1000 认证、2000 商品/活动、3000 秒杀、4000 订单、5000 支付、9000 系统） | 新模块在对应段加错误码 |
| 限流参数 | 用户/IP 阈值放 `application.yml`，不写死 | 压测后调配置，或换成网关限流 |
| 缓存 Key | 统一 `seckill:` 前缀、集中在一处常量/工具类维护 | 加缓存、改结构只动一处 |
| 消息 | 交换机/队列名、消息体用独立类定义 | 新增业务消息按同样命名加队列 |
| 配置 | 环境相关（数据库、密钥、支付开关）全部走配置/环境变量，分 dev / prod | 换环境只改配置 |
| 前端 | 统一的 `request.ts` 实例、按业务拆分的 `modules/*/api.ts`、按角色分路由 | 新页面照抄现有页面结构 |

原则：**不过度抽象**——只有一个实现时也保留接口（支付、Service），但不引入额外的设计模式或框架。

## 5. 角色与核心流程

- **普通用户**：注册/登录、浏览活动、抢购、查看订单、模拟支付。
- **管理员**：管理商品、创建/发布/下架活动、查看订单。

```
管理员创建商品 → 创建活动（价格/库存/起止时间）→ 发布活动
        │
        ▼
MySQL 条件预占商品库存并切换活动状态 → Redis 预热 → 提交后启用抢购
        │
        ▼
用户进入详情页 ← 倒计时（以服务器时间为准）
        │
        ▼
开抢「立即秒杀」
  ① 限流（用户 + IP）
  ② 活动时间/状态校验（读 Redis 缓存）
  ③ Redis Lua 原子执行：判库存 → 扣库存 → 标记已购 → 返回结果
  ④ 成功：发 RabbitMQ 下单消息，返回 requestId
        │
        ▼
前端轮询结果接口 → MQ 消费者幂等创建订单（DB 唯一索引兜底）
        │
        ▼
拿到 orderNo → 订单页 → 模拟支付 → 订单变为已支付
        │
        └── 15 分钟未支付 → 延迟消息 → 关闭订单 → 按结算状态回补活动或商品
```

### 关键异常路径

| 场景 | 处理 |
|------|------|
| 重复点击 / 并发请求 | Redis 已购集合拦截；DB `(user_id, activity_id)` 唯一索引兜底 |
| MQ 消息重复投递 | 消费者按 `request_id` 幂等，重复消息直接 ACK |
| MQ 消费失败 | 重试 3 次，仍失败进失败队列人工排查 |
| Redis 扣成功但 MQ 发送失败 | 确认未投递才补偿本次预扣，确认超时先查单和核对投递结果 |
| 重复支付 / 支付与关单并发 | 条件更新 `WHERE status=0`，以数据库行锁结果为准 |
| Redis 或 MQ 不可用 | 停止接受新抢购，按请求号核对在途请求，禁止无条件加库存 |

## 6. 技术架构

```
浏览器（Vue3 + Vite + Element-Plus + Pinia + Axios）
        │ /api
Nginx（静态资源 + 反向代理）
        │
Spring Boot 单体（8080）：Controller → Service → Mapper
  ├─ JWT 拦截器 + Redis 白名单
  ├─ 全局异常 / 统一响应
  ├─ Redis：缓存、库存、已购集合、限流、结果轮询
  └─ RabbitMQ：下单消息、延迟关单消息
        │
  MySQL 8 / Redis 7 / RabbitMQ
```

技术选型：

- 后端：JDK 21 LTS、Spring Boot 3.5.16、MyBatis-Plus 3.5.19、spring-data-redis、Redisson（分布式锁/限流）、spring-boot-starter-amqp、JJWT、Jakarta Validation、springdoc OpenAPI（开发环境）。
- 前端：Vue 3.5（`<script setup>`）、Vite 8、TypeScript 6、Element-Plus、Pinia、Vue Router、Axios。

当前源码结构（2026-12-30）。本设计含后续秒杀与支付目标，已接入的接口见[接口目录](../api/README.md)。

```text
kairos-server/src/main/
├── java/com/kairos/
│   ├── common/       # result、exception、controller、context、util
│   ├── config/       # MyBatis-Plus、密码、Web、Redisson
│   ├── interceptor/  # JWT 与管理员权限
│   └── module/       # auth、user、product、activity、order、payment
└── resources/lua/    # 按批次启用与清理活动缓存
```

同一 Spring Boot 应用内按业务分包，模块按需设置 controller、service、mapper、entity、dto、vo。订单与支付目前只有实体和 Mapper。前端的 `kairos-web/src/modules/` 按业务归集页面、请求和类型。

## 7. 数据库设计

`kairos_db`，`utf8mb4`，表含 `create_time`、`update_time`。下列为目标结构。新建库脚本已包含商品可用库存，旧库升级见[部署指南](../guides/deployment.md)与 Task 1.4a。

- `t_user`：username（唯一）、password（BCrypt）、nickname、phone、role（0 用户/1 管理员）、status。
- 建议新增库存调整流水，按 request_id 唯一，记录 product_id、delta、reason、operator_id、变更前后数量。活动记录建议增加发布批次标识，供失败恢复时校验缓存归属。
- `t_product`：name、subtitle、image_url、description、original_price、available_stock（INT NOT NULL DEFAULT 0，非负）、status（0 下架/1 上架）。
- `t_seckill_activity`：product_id、seckill_price、stock、initial_stock、start_time、end_time、status（0 草稿/1 已发布/2 已结束/3 已下架）。是否可抢以接口按时间实时判断；每分钟扫描到期的已发布活动，执行与手动下架相同的结算，目标状态为 2。
- `t_seckill_order`：order_no（唯一）、request_id（唯一，幂等键）、user_id、activity_id、product_id、product_name（快照）、amount、status（0 待支付/1 已支付/2 已关闭）、create_time、pay_time、close_time。
  - 唯一索引 `uk_user_activity(user_id, activity_id)`：同一用户同一活动只允许一单（关单后也不能再抢，有意取舍）。
- `t_payment_record`：order_no、trade_no（唯一）、user_id、amount、status（0 创建/1 成功）、pay_time、raw_notify、create_time。模拟支付也写这张表，将来换真实支付不用改表。
- `t_seckill_log`：可选，暂不建。

### 7.1 商品可用库存与活动预占（方案二）

**先看一个例子。** 商品有 100 件，草稿 A 填 80、B 填 60 都可以。A 先发布后只剩 20 件可分配，B 发布失败，仍是草稿。若 A 成交 50 件、待支付 5 件、剩余 25 件，下架时归还 25 件，商品可用量变为 45。后来 5 单超时，商品再增加 5 件，最终可用 50、已售 50。

| 时点 | 商品 available_stock | 活动 stock（MySQL） | Redis |
|---|---|---|---|
| 新建、编辑草稿 | 不变 | 与 initial_stock 相同，仅为计划数 | 不写 |
| 发布 N 件 | 减 N 一次 | 保持 N，冻结 initial_stock | 初始化 N，启用后允许按时间抢购 |
| 抢购排队 | 不变 | 不变 | Lua 预扣 1 |
| 消费成功创建待支付订单 | 不变 | 减 1，与插单同事务 | 不再扣 |
| 支付成功 | 不变 | 不变 | 不变 |
| 结算前关单 | 不变 | 加 1 | 仍可售时按订单号补 1，保留已购标记 |
| 下架或到期结算 | 加回活动 DB 余量 | 清零，保留 initial_stock | 停售并清理 |
| 结算后关单 | 加 1 | 保持 0 | 不重建键 |

**对账公式**（一单一件，同一商品，按同一 MySQL 快照计算）：期初可分配量 + 净调入量 = 商品可用量 + 所有状态 1 的活动剩余量 + 待支付件数 + 已支付件数。草稿、已关订单和 Redis 副本不重复计入。Redis 预扣但还没落单的数量仍包含在活动 DB 余量中。迁移时统一期初口径，已有订单一并纳入。

#### 发布与失败恢复

1. 按活动 ID 获取分布式锁。在同一 MySQL 事务内锁定活动行，重读草稿，检查结束时间晚于开始和当前时间、库存为正且等于初始库存。再确认商品存在且上架。
2. 用一条条件更新争抢同一商品的额度。不同活动的锁不能互相排斥。参数 N 取自锁定的草稿，禁止从发布请求另传。只允许影响一行。

```sql
UPDATE t_product SET available_stock = available_stock - :n
WHERE id = :productId AND status = 1 AND available_stock >= :n;
```

3. 商品不存在返回 2001，活动不存在 2002，非草稿或锁竞争失败 2003，时间非法 2004，活动数量非法 2005，商品下架 2006，商品可用量不足 2007（新增）。失败时不留下预占或可用的抢购缓存。活动状态按 id 和 status=0 条件更新，行数异常必须终止。
4. 建议使用发布批次标记。事务内预热带批次的未启用缓存，写入或 TTL 失败抛异常回滚商品和活动，返回 9001。MySQL 不会回滚 Redis，确认回滚后仅清理本批次残留。提交成功再按批次启用。锁覆盖提交，锁失效时仍由行锁、状态和批次校验保护。
5. 提交结果未知先查库。已提交但启用失败时暂停抢购，记录异常并重试启用同一批次，禁止再次预占或用初始值覆盖已售库存。缓存丢失须核对在途请求再恢复。Redis 清理和启用失败需可追踪、可重试。

#### 结束、下架与在途订单

- 活动行是下单、关单、结算的共同串行点。下单在事务内核对状态、时间及余量。已生成的订单仍可按原时限支付。建议 MVP 拒绝结算后才到达且尚未落单的新请求，轮询给出失败，重复消息先查原订单。
- 结算锁定活动，仅状态 1 可转为 2 或 3。读取剩余量 R，同事务将商品可用量加 R、活动余量置 0、写终态。失败全部回滚，重复触发不再归还。提交后清缓存，清理失败由重试任务处理，消费端始终复核数据库。
- 关单先锁活动再条件关闭待支付订单。仅成功转为已关闭的那一次按表中规则归还。如果已过结束时间但尚未结算，先回活动 DB，随后统一结算，不再开放抢购。支付与关单只能有一个成功。

## 8. Redis 设计

| Key | 类型 | 内容 | TTL |
|-----|------|------|-----|
| `seckill:activity:{activityId}` | Hash | 活动信息 | 活动结束后 1 小时 |
| `seckill:stock:{activityId}` | String | 剩余库存 | 同上 |
| `seckill:bought:{activityId}` | Set | 首次抢购时创建，记录已抢购用户 ID | 首次写入时设相同过期时刻 |
| `seckill:result:{requestId}` | String | `QUEUED` / `SUCCESS:{orderNo}` / `FAIL:{reason}` | 10 分钟 |
| `auth:token:{userId}` | String | 有效 JWT 白名单 | 2 小时 |
| `rate:seckill:user:{userId}` / `rate:seckill:ip:{ip}` | String/Hash | 令牌桶 | 短 TTL |
| `lockKey:activity:{activityId}` | Redisson RLock | 发布与下架的分布式锁 | 按锁释放 |

Lua 脚本（`resources/lua/seckill.lua`）：一次原子执行——确认已启用、校验活动时间窗口 → 校验用户是否已购 → 校验库存 → 库存减 1、用户加入已购集合。返回码：`0` 成功、`1` 未开始、`2` 已结束、`3` 重复购买、`4` 已售罄；Java 侧映射为统一错误码。

限流（配置化）：用户 1 次/秒、突发 3；IP 10 次/秒、突发 20；超限提示"操作太频繁，请稍后再试"。

草稿编辑不写 Redis。预热时写入活动 Hash 和库存 String，空 Set 不占键。三个键的过期时刻均为结束后 1 小时，过期不能替代 MySQL 结算。

## 9. RabbitMQ 设计

| 名称 | 类型 | 用途 |
|------|------|------|
| `seckill.order.exchange` / `seckill.order.queue` | direct / queue | 下单消息，routing key `order.create` |
| `seckill.order.dlx` / `seckill.order.fail.queue` | direct / queue | 重试耗尽的失败消息留档 |
| `seckill.delay.exchange` / `seckill.delay.queue` | direct / queue | TTL 15 分钟，死信转到关单交换机 |
| `seckill.close.exchange` / `seckill.close.queue` | direct / queue | 关闭超时未支付订单 |

下单消息体：`{ requestId, userId, activityId, productId, amount, timestamp }`。

可靠性：队列与消息持久化；生产者 publisher confirm，确认未投递才按请求号补偿，结果不明时核对后处理；消费者手动 ACK，幂等命中唯一索引视为成功，异常重试 3 次（1s/2s/4s）后进失败队列。延迟关单用 TTL + 死信，不装延迟插件。

## 10. 支付链路（模拟支付）

流程：

1. 用户在订单页点击"去支付" → `POST /api/payment/{orderNo}/pay`。
2. 后端校验订单归属、状态为待支付、未超时。
3. 调用 `PaymentGateway.pay(order)`，MVP 实现为 `MockPaymentGateway`：直接返回成功，生成模拟交易号（如 `MOCK` + 时间戳 + 随机数）。
4. 同一事务内：条件更新订单 `SET status=1, pay_time=now WHERE order_no=? AND status=0`，写入 `t_payment_record`（`trade_no` 唯一）。
5. 若订单已被关闭（条件更新影响 0 行）→ 返回"订单已关闭"，不写流水。

关键点：即使模拟支付也要保留**幂等**（重复点击不重复入账、不报错）、**状态校验**（已关闭订单不能支付）。将来接支付宝：新增 `AlipayPaymentGateway`，增加回调接口，复用同一套"条件更新 + 流水唯一"逻辑。

## 11. 认证与权限

- 注册：用户名唯一，密码 BCrypt 加密。
- 登录：生成 JWT（userId、role、jti，有效期 2 小时）→ 写 Redis 白名单 `auth:token:{userId}`（TTL 2 小时）→ 返回 token + 用户信息。
- 请求：`Authorization: Bearer <token>`，拦截器验签 + 校验 Redis 白名单 → 写入 `UserContext`。
- 登出：删除白名单键。不做 refresh token，过期 401 由前端跳登录页。
- 管理端接口：额外校验 `role=1`。

## 12. 接口清单

> 本节同时列出已实现和目标接口。联调请以[已接入接口](../api/README.md)为准，验收用例见[各周任务](../plans/2026-12-02-kairos-plan-overview.md)。

统一响应 `{ code, message, data }`；分页入参 `page`（默认 1）、`size`（默认 10，最大 100），出参 `{ list, total, page, size }`。

### 认证（已完成）

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/auth/register` | 注册 |
| POST | `/api/auth/login` | 登录 |
| POST | `/api/auth/logout` | 登出 |
| GET | `/api/auth/me` | 当前用户信息 |
| GET | `/api/health` | 健康检查 |

### 管理端

| 方法 | 路径 | 说明 |
|------|------|------|
| GET/POST | `/api/admin/products` | 商品分页返回 availableStock，新增传非负整数 |
| PUT/DELETE | `/api/admin/products/{id}` | 编辑或删除。禁止覆盖库存、阻止删除被活动引用的商品仍待实现 |
| POST | `/api/admin/products/{id}/stock-adjustments` | 建议增减库存接口，传 requestId、delta、reason，按请求号幂等且不得扣成负数 |
| GET | `/api/admin/activities` | 活动分页列表 |
| POST | `/api/admin/activities` | 创建活动 |
| PUT | `/api/admin/activities/{id}` | 修改活动（未发布时） |
| POST | `/api/admin/activities/{id}/publish` | 按活动数量预占商品库存并预热，额度不足返回 2007 |
| POST | `/api/admin/activities/{id}/offline` | 下架并归还未用库存 |
| GET | `/api/admin/orders` | 规划中，订单查询（用户、活动、状态、时间） |

### 用户端（规划中）

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/seckill/activities` | 进行中/即将开始的活动列表 |
| GET | `/api/seckill/activities/{id}` | 活动详情（实时库存、服务器时间、倒计时） |
| POST | `/api/seckill/{activityId}` | 执行秒杀，返回 `requestId` |
| GET | `/api/seckill/result?requestId=` | 轮询结果 |
| GET | `/api/orders` | 我的订单（分页、状态筛选） |
| GET | `/api/orders/{orderNo}` | 订单详情 |
| POST | `/api/payment/{orderNo}/pay` | 模拟支付 |

## 13. 前端页面

用户端：`/login`、`/register`、`/`（活动列表）、`/seckill/:id`（详情 + 倒计时 + 抢购轮询）、`/orders`（我的订单）、`/orders/:orderNo`（订单详情 + 去支付）。
管理端：`/admin/login`、`/admin/products`、`/admin/activities`、`/admin/orders`。

交互细节：倒计时以 `serverTime` 校准；抢购按钮点击后禁用直到轮询结束；轮询超时提示并提供"查看我的订单"入口；管理端路由守卫校验 `role=1`。

## 14. 部署（单机即可上线）

- 本地：`docker-compose.yml` 起 RabbitMQ，MySQL/Redis 用本机服务（见 README）。
- 服务器（1 台 ECS，2 核 4G 即可）：
  - 中间件用 Docker Compose（MySQL、Redis、RabbitMQ），安全组只开放 22、80（可选 443）。
  - 后端 `mvn package` 得到 `kairos-server.jar`，`--spring.profiles.active=prod`，systemd 托管，监听 127.0.0.1:8080。
  - 前端 `npm run build`，产物放到 Nginx 静态目录；Nginx 把 `/api` 反代到 8080，SPA 路由 fallback 到 `index.html`。
  - 所有密码、密钥通过环境变量/服务器本地配置注入，不进 Git；上线前改掉默认管理员密码。
- 域名与 HTTPS 可选，先用 `http://IP` 跑通即可。

## 15. 验收标准

- [ ] 同商品 100 件并发发布 80 和 60，仅一场成功，剩余为 20 或 40。预热失败回滚两张表，重试不重复扣减。
- [ ] 管理员发布活动后，Redis 活动信息与库存正确预热。
- [ ] 库存售罄后不再生成订单，DB 库存与订单数一致。
- [ ] 同一用户重复点击/并发请求只生成一单。
- [ ] MQ 重复消息不产生重复订单。
- [ ] 模拟支付后订单变为已支付，重复支付不重复入账；已关闭订单不能支付。
- [ ] 15 分钟未支付订单自动关闭，按 §7.1 只归还一次。下架、定时结算和重复关单交错时对账差额为 0。
- [ ] 服务器公网可访问，用户端与管理端主要页面可用。
- [ ] README 包含启动步骤与接口进度。

## 16. 面试可讲的技术点

1. 为什么不用数据库直接扣库存：行锁竞争、吞吐低；Redis 单线程 + Lua 原子性。
2. 防超卖：发布时跨活动条件预占，场内用 Lua 原子扣减 + DB 条件更新 `stock > 0` 双保险。
3. 防重复下单：Redis Set 快速拦截 + `(user_id, activity_id)` 唯一索引兜底。
4. 为什么用 MQ：削峰、异步、解耦；消息可靠性：confirm + 手动 ACK + 幂等 + 失败队列。
5. 支付幂等：条件更新 + 流水号唯一 + 状态校验；支付网关接口如何支持替换渠道。
6. 超时关单：TTL + 死信 vs 定时扫描 vs 延迟插件。
7. Redis 与 DB 一致性：Cache Aside、Redis 扣减入口、DB 异步落账。
8. 限流：令牌桶，用户 + IP 双维度。
9. 为什么是单体而不是微服务：工期、运维成本；分布式能力不依赖服务拆分。
