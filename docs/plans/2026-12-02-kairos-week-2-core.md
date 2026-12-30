# Kairos 第 2 周开发计划：秒杀核心链路

> 2026-12-17 调整：支付改为模拟支付（`PaymentGateway` 接口 + `MockPaymentGateway`）；接口规范、创建文件清单与集成测试 JSON 数据合并进每周任务。

**Goal:** 完成限流、Lua 扣库存、RabbitMQ 异步下单、结果轮询、模拟支付、超时关单，跑通全链路。

**Spec:** [2026-12-02-kairos-design.md](../design/2026-12-02-kairos-design.md)（重点 §4、§5、§8–§10）

## Global Constraints

- 统一响应 `{ "code": 0, "message": "ok", "data": ... }`；分页 `{ "list", "total", "page", "size" }`。
- 业务域标识 `seckill`：Redis 前缀 `seckill:`、MQ `seckill.*`、接口 `/api/seckill/*`。
- 错误码：3001 未开始、3002 已结束、3003 已售罄、3004 重复购买、3005 限流；4001 订单不存在、4002 订单状态不允许；5001 支付创建失败、9001 系统繁忙。
- 订单 15 分钟未支付自动关闭并回补库存；同一用户同一活动只允许一单。
- 所有时间窗口、阈值、超时时间走配置，不写死。

## 方案二 · 订单与库存的边界（设计 §7.1）

- [ ] Task 2.2：活动必须已启用且在时间窗口内。Lua 只预扣 Redis 库存，首次 SADD 创建已购集合并设过期时刻为结束后 1 小时。区分明确未投递和确认超时，结果不明先核对，不重复回补。
- [ ] Task 2.3：消息先按 requestId 查单，重复投递返回原结果。新请求锁定活动并校验仍已发布、未结束且 stock > 0，扣活动库存和插单同一事务。遇唯一冲突先回滚扣减，再查已有订单。商品发布时已预占，下单和支付都不再扣商品。
- [ ] 结算与消费者并发时共用活动行锁。若先落单，结算余量已排除该单。若先结算，迟到的新请求写失败结果，不插单、不加商品、不重建 Redis。先查原订单，避免误判重复消息。
- [ ] Task 2.6：关单与结算按活动行串行。订单号保证只关一次。事务提交后按订单号幂等补 Redis，仅在仍可售且库存键存在时执行。失败记录待重试，不能重跑 DB 加库存。已结束或下架不得重新创建键。

## Review Focus（本周）

1. 同一用户并发或重复提交 → 只生成一单（Task 2.2、2.3）。
2. 库存为 1 时多人并发 → 只有一人成功，库存不为负（Task 2.2）。
3. MQ 重复投递 / 消费中途失败 → 不重复下单，消息可 ACK（Task 2.3）。
4. 重复支付、已关闭订单支付 → 不重复入账、不误改状态（Task 2.5）。
5. Redis 或 MQ 不可用 → 停止新请求，已预扣的按投递结果核对后补偿（Task 2.2、2.7）。

## 本周完成标志

抢购 → 排队 → 拿到订单号 → 模拟支付成功；不支付则超时关单并回补库存。

---

## Task 2.1 用户 / IP 双重限流（约 3–4 小时）

**Files:**
- Create: `config/RateLimitProperties.java`
- Create: `module/seckill/service/RateLimitService.java`、`module/seckill/service/impl/RateLimitServiceImpl.java`
- Create: `src/main/resources/lua/rate_limit.lua`
- Modify: `application.yml` 增加限流参数
- Test: `RateLimitServiceTest.java`

**Interfaces:**
- `RateLimitService.tryAcquire(Long userId, String ip) : boolean`
- 配置项：`seckill.rate-limit.user.permits-per-second=1`、`user.burst=3`、`ip.permits-per-second=10`、`ip.burst=20`
- 客户端 IP：优先取 `X-Forwarded-For` 第一段，取不到再用 `getRemoteAddr()`；Nginx 侧在 Task 3.4 设置该头
- Redis 键：`rate:seckill:user:{userId}`、`rate:seckill:ip:{ip}`，Hash 字段 `tokens`、`lastRefill`（毫秒）
- Lua 输入：当前时间、容量、每秒补充数、本次消耗 1；输出 1 通过 / 0 拒绝

**测试数据：**
- 用户容量 3、每秒补 1：连续 4 次调用，前 3 次 `true`，第 4 次 `false`。
- 等待 1.1 秒后再次调用为 `true`。
- 不同 userId、不同 IP 互不影响。
- 超限时秒杀接口返回：`{ "code": 3005, "message": "操作太频繁，请稍后再试", "data": null }`。

- [ ] **Step 1: 写失败测试**
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现 Lua 令牌桶**（`tokens = min(capacity, tokens + elapsed * rate / 1000)`；键 TTL 60 秒；用户与 IP 两维都通过才放行）
- [ ] **Step 4: 提交** `feat: add token bucket rate limiting`

**验收：** 连续超限被拒；时间窗口过后恢复；参数来自配置。

---

## Task 2.2 Lua 原子扣库存与秒杀接口（约 6–8 小时）

**Files:**
- Create: `src/main/resources/lua/seckill.lua`
- Create: `module/seckill/service/StockService.java`、`module/seckill/service/impl/StockServiceImpl.java`
- Create: `module/seckill/service/SeckillService.java`、`module/seckill/service/impl/SeckillServiceImpl.java`
- Create: `module/seckill/dto/SeckillRequest.java`、`module/seckill/vo/SeckillResultVO.java`
- Modify: `module/seckill/controller/SeckillController.java`（新增 `POST /api/seckill/{activityId}`）
- Test: `StockServiceIT.java`、`SeckillServiceTest.java`

**Interfaces:**
- `StockService.deduct(Long activityId, Long userId, long nowMillis) : DeductResult`
- `DeductResult` 枚举：`SUCCESS`、`NOT_STARTED`、`ENDED`、`DUPLICATE`、`SOLD_OUT`（对应 Lua 返回码 0/1/2/3/4）
- `StockService.rollbackDeduct(Long activityId, Long userId, String requestId) : void`（库存 +1 并移出已购集合，仅用于确认未投递且仍属该请求的预扣）
- `StockService.restoreStock(Long activityId, String orderNo) : void`（仍可售时按订单号仅补一次 Redis，保留已购集合）
- `SeckillService.seckill(Long userId, Long activityId, String requestId) : SeckillResultVO`
- `SeckillResultVO` 字段：`requestId`、`status`（`QUEUED` / `SUCCESS` / `FAIL`）、`orderNo`、`message`
- Redis 键：`seckill:stock:{id}`、`seckill:bought:{id}`、`seckill:result:{requestId}`（TTL 10 分钟）

**接口规范（需登录）：**

| 方法 | 路径 | 请求体 | 成功 data |
|------|------|--------|-----------|
| POST | `/api/seckill/{activityId}` | `{ "requestId": "UUID v4" }` | `SeckillResultVO`（status 初始为 `QUEUED`） |

`requestId` 必填、长度 ≤ 64，前端每次点击生成一个新的 UUID v4。

**接口 JSON 示例：**

```json
// POST /api/seckill/10 请求
{ "requestId": "550e8400-e29b-41d4-a716-446655440000" }

// 成功进入排队
{
  "code": 0, "message": "ok",
  "data": { "requestId": "550e8400-e29b-41d4-a716-446655440000",
            "status": "QUEUED", "orderNo": null, "message": "排队中" }
}

// 失败响应
{ "code": 3001, "message": "活动未开始", "data": null }
{ "code": 3002, "message": "活动已结束", "data": null }
{ "code": 3003, "message": "已售罄", "data": null }
{ "code": 3004, "message": "请勿重复购买", "data": null }
{ "code": 3005, "message": "操作太频繁，请稍后再试", "data": null }
{ "code": 2002, "message": "活动不存在", "data": null }
```

**集成测试数据：**

```java
// StockServiceIT（独立测试 Redis 36379，DB 15）：预热库存 1，活动时间 [now-60s, now+3600s]
// 用户 A 扣减 → SUCCESS，库存变 "0"
// 用户 B 再扣 → SOLD_OUT；用户 A 再扣 → DUPLICATE
// 活动开始前 → NOT_STARTED；活动结束后 → ENDED
// 并发：库存 1，20 个不同用户线程池同时扣减 → 恰好 1 个 SUCCESS、19 个 SOLD_OUT，
//       库存 "0"，已购集合 size == 1

// SeckillServiceTest（Mock MQ）：
// 1) 活动缓存不存在 → 2002，不扣库存
// 2) 限流拒绝 → 3005，不调用扣减
// 3) 扣减成功 + MQ 成功 → data.status == "QUEUED"，seckill:result:{requestId} == "QUEUED"
// 4) 扣减成功 + MQ 明确未投递 → 库存回到扣减前、已购集合不含该用户、结果键 "FAIL:系统繁忙"，返回 9001
// 5) requestId 为空或长度 65 → 1001
```

- [ ] **Step 1: 写 Lua 层失败测试**（独立测试 Redis 36379，DB 15）
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现 Lua 与 `StockService`；运行测试至通过**
- [ ] **Step 4: 并发测试**（库存 1、20 人并发只成功 1 人）
- [ ] **Step 5: 写 `SeckillService` 失败测试**
- [ ] **Step 6: 实现 `SeckillService`**（先限流，再读活动缓存，再执行 Lua；成功后写结果键再发 MQ；失败按回滚）
- [ ] **Step 7: 提交** `feat: add Lua stock deduction and seckill endpoint`

**验收：** 售罄、重复、未开始、已结束都有明确错误码；并发不超卖；MQ 发送失败能回补。

---

## Task 2.3 RabbitMQ 异步下单与幂等（约 6–8 小时）

**Files:**
- Create: `config/RabbitMQConfig.java`
- Create: `module/seckill/mq/SeckillOrderMessage.java`、`module/seckill/mq/SeckillOrderProducer.java`、`module/seckill/mq/SeckillOrderConsumer.java`
- Create: `module/order/service/OrderService.java`、`module/order/service/impl/OrderServiceImpl.java`
- Create: `module/order/util/OrderNoGenerator.java`
- Modify: `application.yml` 增加 RabbitMQ 与 publisher confirm 配置
- Test: `OrderServiceTest.java`、`SeckillOrderConsumerTest.java`

**Interfaces:**
- `SeckillOrderProducer.send(SeckillOrderMessage message) : boolean`
- `OrderService.createSeckillOrder(SeckillOrderMessage message) : SeckillOrder`
- `OrderService.findByRequestId(String requestId) : SeckillOrder`
- `SeckillOrderMessage` 字段：`requestId`、`userId`、`activityId`、`productId`、`productName`、`amount`、`timestamp`
- `OrderNoGenerator.next() : String`：`yyyyMMddHHmmssSSS` + 6 位随机数
- 交换机 / 队列：`seckill.order.exchange` → `seckill.order.queue`（routing key `order.create`）；失败 `seckill.order.dlx` → `seckill.order.fail.queue`
- 下单成功提交后，把 `seckill:result:{requestId}` 更新为 `SUCCESS:{orderNo}`

**MQ 消息 JSON 示例：**

```json
{
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "userId": 2,
  "activityId": 10,
  "productId": 1,
  "productName": "机械键盘",
  "amount": 99.00,
  "timestamp": 1797732000000
}
```

**实现偏差说明：** 用 Spring Retry 拦截器 + 自动 ACK：成功自动 ACK；异常重试 3 次（1s/2s/4s）；仍失败由 `RepublishMessageRecoverer` 转入失败队列。代码更少、不会无限 requeue。

**集成测试数据：**
- 同一 `requestId` 调用 `createSeckillOrder` 两次 → 只有一条订单，DB 库存只减 1，第二次返回已有订单。
- DB 库存为 0 时调用 → 抛业务异常，不产生订单。
- 直接调用消费者方法两次（同一消息 JSON）→ 只产生一单，第二次正常返回（ACK）；`seckill:result:{requestId}` 为 `SUCCESS:{orderNo}`。
- 订单号格式断言：`^\d{17}\d{6}$`（17 位时间 + 6 位随机数）。

- [ ] **Step 1: 写 `OrderService` 失败测试**
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现下单**（按 `requestId` 查重 → 锁活动、校验状态与时间 → 条件扣活动 DB 库存 `stock > 0` → 插订单 → 唯一冲突回滚后查已有订单 → 事务提交后更新结果键）
- [ ] **Step 4: 消费者测试**
- [ ] **Step 5: 配置 MQ**（交换机/队列/绑定/DLX 持久化；JSON 序列化；生产者 `invoke` + `waitForConfirms(5000)`）
- [ ] **Step 6: 提交** `feat: add async order creation via RabbitMQ`

**验收：** 秒杀成功后能落单；重复消息不重复下单；发送失败能感知并回补。

---

## Task 2.4 结果轮询与前端秒杀流程（约 4–5 小时）

**Files:**
- Modify: `module/seckill/controller/SeckillController.java`（新增 `GET /api/seckill/result`）
- Modify: `module/seckill/service/SeckillService.java` 增加 `result(Long userId, String requestId)`
- Modify: 前端 `src/modules/seckill/views/SeckillDetail.vue`、`src/modules/seckill/api.ts`
- Test: `SeckillResultTest.java`

**Interfaces:**
- `SeckillService.result(Long userId, String requestId) : SeckillResultVO`
- 结果键 `SUCCESS:{orderNo}` → 返回 `SUCCESS` + `orderNo`
- 结果键为 `QUEUED` 或不存在 → 返回 `QUEUED`
- 结果键 `FAIL:{reason}` → 返回 `FAIL` + 原因

**接口规范（需登录）：**

| 方法 | 路径 | 参数 | 成功 data |
|------|------|------|-----------|
| GET | `/api/seckill/result` | `requestId`（必填） | `SeckillResultVO` |

**接口 JSON 示例：**

```json
// 排队中
{ "code": 0, "message": "ok",
  "data": { "requestId": "550e8400-...", "status": "QUEUED", "orderNo": null, "message": "排队中" } }
// 下单成功
{ "code": 0, "message": "ok",
  "data": { "requestId": "550e8400-...", "status": "SUCCESS", "orderNo": "20261220100000123", "message": "下单成功" } }
// 下单失败
{ "code": 0, "message": "ok",
  "data": { "requestId": "550e8400-...", "status": "FAIL", "orderNo": null, "message": "已售罄" } }
```

**测试数据：**
- Redis 中 `seckill:result:r1 = "QUEUED"` → 返回 `QUEUED`。
- `seckill:result:r2 = "SUCCESS:20261220100000123456789"` → 返回 `SUCCESS` + 对应 `orderNo`。
- `seckill:result:r3 = "FAIL:已售罄"` → 返回 `FAIL`，message 含"已售罄"。
- 不存在的 requestId → 返回 `QUEUED`（不是报错）。

- [ ] **Step 1: 写失败测试**
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现结果查询；运行测试至通过**
- [ ] **Step 4: 前端轮询**（点击后禁用按钮，每 500ms–1s 轮询，最多 10 秒；成功跳订单页，失败/超时提示并提供"查看我的订单"入口）
- [ ] **Step 5: 手动联调**（排队、成功、失败、超时四种状态）
- [ ] **Step 6: 提交** `feat: add seckill result polling`

**验收：** 前端能正确展示排队、成功、失败、超时四种状态。

---

## Task 2.5 模拟支付与支付网关接口（约 3–4 小时）

**Files:**
- Create: `module/payment/PaymentGateway.java`、`module/payment/PaymentResult.java`
- Create: `module/payment/MockPaymentGateway.java`
- Create: `module/payment/service/PaymentService.java`、`module/payment/service/impl/PaymentServiceImpl.java`
- Create: `module/payment/controller/PaymentController.java`
- Test: `PaymentServiceTest.java`、`PaymentControllerTest.java`

**Interfaces:**
- `PaymentGateway.pay(SeckillOrder order) : PaymentResult`（`PaymentResult`：`success`、`tradeNo`、`message`）
- `MockPaymentGateway`：直接返回成功，`tradeNo = "MOCK" + yyyyMMddHHmmssSSS + 4 位随机数`
- `PaymentService.pay(Long userId, String orderNo) : void`
- `PaymentService` 只依赖 `PaymentGateway` 接口，不直接 new 实现类（Spring 注入）

**接口规范（需登录）：**

| 方法 | 路径 | 说明 | 成功 data |
|------|------|------|-----------|
| POST | `/api/payment/{orderNo}/pay` | 模拟支付当前用户的订单 | `null` |

校验与错误码：
- 订单不存在或不属于当前用户 → 4001 订单不存在
- 订单已关闭（status=2）→ 4002 订单状态不允许该操作
- 订单已支付（status=1）→ 幂等返回成功（code=0）
- 支付实现返回失败 → 5001 支付创建失败

**接口 JSON 示例：**

```json
// POST /api/payment/20261220100000123456789/pay 响应（首次 / 重复支付均相同）
{ "code": 0, "message": "ok", "data": null }

// 订单已关闭
{ "code": 4002, "message": "订单状态不允许该操作", "data": null }
// 他人订单
{ "code": 4001, "message": "订单不存在", "data": null }
```

**集成测试数据：**
- 待支付订单支付一次 → 订单 `status=1`、`pay_time` 非空；`t_payment_record` 新增 1 条 `status=1` 记录，`trade_no` 以 `MOCK` 开头。
- 同一订单再支付一次 → 返回 code=0；订单与流水仍只有 1 条成功记录（幂等）。
- 已关闭订单支付 → 4002，不写流水。
- 用户 B 支付用户 A 的订单 → 4001。
- 模拟 `PaymentGateway.pay` 返回失败 → 5001，订单仍为待支付。

- [ ] **Step 1: 写失败测试**
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现 `PaymentGateway`、`MockPaymentGateway`、`PaymentService`**
  - 条件更新 `UPDATE t_seckill_order SET status=1, pay_time=now WHERE order_no=? AND status=0`，影响 0 行时再查订单区分"已支付"与"已关闭"。
  - 流水插入失败（`trade_no` 唯一冲突）按幂等处理。
  - 运行测试至通过。
- [ ] **Step 4: 提交** `feat: add mock payment with payment gateway abstraction`

**验收：** 支付后订单变已支付；重复支付不重复入账；已关闭订单不能支付；支付渠道可替换。

---

## Task 2.6 超时关单与库存回补（含结算后归还商品）

**Files:**
- Modify: `config/RabbitMQConfig.java` 增加延迟队列与关单队列
- Create: `module/order/mq/OrderCloseMessage.java`、`module/order/mq/OrderCloseProducer.java`、`module/order/mq/OrderCloseConsumer.java`
- Modify: `OrderService` 增加 `closeTimeoutOrder(String orderNo) : boolean`
- Test: `OrderCloseServiceTest.java`

**Interfaces:**
- `OrderCloseProducer.send(String orderNo) : void`（下单成功后调用）
- `OrderService.closeTimeoutOrder(String orderNo) : boolean`
- 延迟队列：`seckill.delay.queue`，TTL 由配置 `seckill.order.timeout-seconds` 决定（默认 900），死信到 `seckill.close.exchange` → `seckill.close.queue`
- 关单逻辑：条件更新 `SET status=2, close_time=now WHERE order_no=? AND status=0`；仅影响 1 行才归还。未结算加活动 DB，仍可售时再补 Redis；已结算只加商品可用量。

**MQ 消息 JSON 示例：**

```json
// 延迟关单消息（发送到 seckill.delay.exchange，routing key close.delay）
{ "orderNo": "20261220100000123456789" }
```

**集成测试数据：**
- 可售期内待支付订单 `closeTimeoutOrder` 一次 → 返回 true；订单 `status=2`、`close_time` 非空；DB 库存 +1；Redis `seckill:stock:{activityId}` +1；`seckill:bought:{activityId}` 仍包含该用户。
- 再次调用 `closeTimeoutOrder` → 返回 false，库存不再增加（只回补一次）。
- 已支付订单调用 `closeTimeoutOrder` → 返回 false，订单保持已支付，库存不变。
- 关单后再支付 → 4002。
- [ ] 100 件预占 80，成交 50、待付 5、余 25。先下架后关 5 单，商品从 20 到 45 再到 50。反序先关单，活动余量变 30，结算后商品也为 50。并发跑两种操作并重复投递，断言总量相同，终态活动 stock 为 0。
- [ ] 到期但扫描尚未执行时关单，先回活动 DB，随后结算，不增加 Redis。支付与关单并发只能一个成功。

- [ ] **Step 1: 写失败测试**
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现关单服务；运行测试至通过**
- [ ] **Step 4: 接入延迟队列**（下单成功后发延迟消息；联调时可用配置临时改小 TTL 验证）
- [ ] **Step 5: 提交** `feat: add timeout order closing and stock restore`

**验收：** 15 分钟自动关单；库存只回补一次；已支付不被误关。

---

## Task 2.7 第 2 周联调与异常路径

- [ ] **Step 1: 跑全部后端测试，确认全绿**
- [ ] **Step 2: 手动全链路**：发布活动 → 抢购 → 轮询拿到订单 → 模拟支付 → 已支付；不支付 → 到点关单 → 库存回补
- [ ] **Step 3: 异常清单**
  - 重复点击同一活动 → 3004
  - 库存抢完后继续抢 → 3003
  - 停掉 Redis 或 RabbitMQ → 停止新抢购，核对在途请求后补偿（临时停服务模拟）
  - 重复调用支付接口 → 不重复入账
- [ ] **Step 4: 提交并勾选 README 进度与本文档 checkbox**
- [ ] **Step 5: 写 3 行复盘**

**本周验收清单：**
- [ ] 并发抢购不超卖，库存不为负
- [ ] 同一用户重复请求只生成一单
- [ ] MQ 重复消息不重复下单；MQ 故障能感知并回补
- [ ] 模拟支付幂等、状态校验生效
- [ ] 超时订单自动关闭，按结算状态只归还一次，Redis 不复活
- [ ] 后端测试全绿
