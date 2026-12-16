# Kairos 第 2 周开发计划：秒杀核心链路

> 执行方式：本人按清单实现，AI 只做设计与评审。完成一项勾一项。

**Goal:** 完成限流、Lua 原子扣库存、RabbitMQ 异步下单、结果轮询、支付宝沙箱支付、支付回调幂等与超时关单，让秒杀全链路可以演示。

**Architecture:** 用户请求先过用户/IP 双重限流，再由 Redis Lua 原子完成“校验时间 → 判重 → 扣库存 → 标记已购”；成功后发 MQ 异步落单，前端轮询结果；支付走支付宝沙箱，异步回调验签后幂等改单；延迟队列负责 15 分钟关单与库存回补。

**Tech Stack:** Java 17（本机 JDK 21）、Spring Boot 3.5.16、MyBatis-Plus 3.5.19、MySQL 8、Redis 7、RabbitMQ 3.x、Redisson、Spring AMQP、支付宝沙箱 SDK；Vue 3.5、Vite 8、Element-Plus、Pinia 4、Vue Router 5、Axios、TypeScript 6、Awaitility。

**Spec:** [2026-12-02-kairos-design.md](../specs/2026-12-02-kairos-design.md)（重点 §6、§9.1、§9.3、§10、§11、§13.2、§14.1）

## Global Constraints

- 限流：用户 1 次/秒、突发 3；IP 10 次/秒、突发 20；参数走配置。
- 秒杀结果 key `seckill:result:{requestId}` TTL 10 分钟。
- 订单 15 分钟未支付自动关闭，回补 Redis 与 DB 库存；同一用户同一活动只允许一单。
- MQ 消费者 3 次重试（约 1s / 2s / 4s），失败进入失败队列。
- 支付回调必须验签、校验金额、幂等；回调接口不走 JWT。
- 所有密钥只放环境变量或本地配置，禁止提交 Git。

## Review Focus（本周）

1. 同一用户并发或重复提交 → 只生成一单（Task 2.2、2.3）。
2. 库存为 1 时 20 人并发 → 只有一人成功，库存不为负（Task 2.2）。
3. MQ 重复投递 / 消费中途失败 → 不重复下单，消息最终可 ACK（Task 2.3、2.8）。
4. 支付回调重放、金额不符、订单已关闭 → 不重复入账、不误改状态（Task 2.6）。
5. Redis 或 MQ 不可用 → 请求明确失败并回补库存，不出现“有订单无库存”（Task 2.2、2.8）。

## 本周目标与完成标志

**周五可演示：**

1. 管理员发布活动，用户点击“立即秒杀”，前端轮询后拿到订单号。
2. 同一用户重复点击只生成一单；库存为 1 时多人抢只有一人成功。
3. 跳到支付宝沙箱完成支付，订单变为已支付；重复回调不重复处理。
4. 未支付订单到点自动关闭，Redis 与 DB 库存都回补。

**解锁成就：** 你亲手跑通了“高并发扣减 → 异步削峰 → 支付回调 → 最终一致”的完整链路，这是简历上最值钱的一段。

---

## Task 2.1 用户 / IP 双重限流（约 3–4 小时）

**Files:**

- Create: `config/RateLimitProperties.java`
- Create: `service/RateLimitService.java`、`service/impl/RateLimitServiceImpl.java`
- Create: `src/main/resources/lua/rate_limit.lua`
- Modify: `application.yml` 增加限流参数
- Test: `RateLimitServiceTest.java`

**Interfaces:**

- `RateLimitService.tryAcquire(Long userId, String ip) : boolean`
- 配置项：`seckill.rate-limit.user.permits-per-second=1`、`user.burst=3`、`ip.permits-per-second=10`、`ip.burst=20`
- 客户端 IP：优先取 `X-Forwarded-For` 第一段，取不到再用 `getRemoteAddr()`；Nginx 侧在 Task 3.4 设置该头
- Redis 键：`rate:seckill:user:{userId}`、`rate:seckill:ip:{ip}`，Hash 字段 `tokens`、`lastRefill`（毫秒）
- Lua 输入：当前时间、容量、每秒补充数、本次消耗 1；输出 1 通过 / 0 拒绝

- [ ] **Step 1: 写失败测试**
  - 用户容量 3、每秒补 1：连续 4 次调用，前 3 次 true，第 4 次 false。
  - 等待 1.1 秒后再次调用为 true。
  - 不同 userId、不同 IP 互不影响。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现 Lua 令牌桶**
  - 按 `tokens = min(capacity, tokens + elapsed * rate / 1000)` 补充，够 1 个才放行。
  - 键设置 60 秒 TTL，避免长期占用。
  - IP 解析兼容反向代理，避免生产环境所有请求都变成 127.0.0.1。
  - `RateLimitServiceImpl` 从配置读取参数，用户与 IP 两维都通过才放行。
  - 运行测试至通过。
- [ ] **Step 4: 提交**
  - `feat: add token bucket rate limiting`

**验收：** 参数与设计一致；连续超限被拒；时间窗口过后恢复。

**面试素材：** 令牌桶 vs 固定窗口；为什么用户和 IP 都要限；Lua 如何保证“读-改-写”原子。

---

## Task 2.2 Lua 原子扣库存与秒杀接口（约 6–8 小时）

**Files:**

- Create: `src/main/resources/lua/seckill_deduct.lua`
- Create: `service/StockService.java`、`service/impl/StockServiceImpl.java`
- Create: `service/SeckillService.java`、`service/impl/SeckillServiceImpl.java`
- Create: `dto/SeckillResultVO.java`
- Modify: `controller/SeckillController.java`（新增 `POST /api/seckill/{activityId}`）
- Test: `StockServiceIT.java`、`SeckillServiceTest.java`

**Interfaces:**

- `StockService.deduct(Long activityId, Long userId, long nowMillis) : DeductResult`
- `DeductResult` 枚举：`SUCCESS`、`NOT_STARTED`、`ENDED`、`DUPLICATE`、`SOLD_OUT`
- `StockService.rollbackDeduct(Long activityId, Long userId) : void`（库存 +1，并从已购集合移除用户）
- `StockService.restoreStock(Long activityId) : void`（只库存 +1，保留已购集合）
- `SeckillService.seckill(Long userId, Long activityId, String requestId) : SeckillResultVO`
- `SeckillResultVO` 字段：`requestId`、`status`（`QUEUED` / `SUCCESS` / `FAIL`）、`orderNo`、`message`
- Redis 键：`seckill:stock:{id}`、`seckill:bought:{id}`、`seckill:result:{requestId}`（TTL 10 分钟）
- 错误码：未开始 3001、已结束 3002、已售罄 3003、重复购买 3004、限流 3005

- [ ] **Step 1: 写 Lua 层失败测试（真实本地 Redis，DB 15）**
  - 预热库存 1：用户 A 扣减成功，库存变 0。
  - 用户 B 再扣 → `SOLD_OUT`；用户 A 再扣 → `DUPLICATE`。
  - 活动开始前 → `NOT_STARTED`；结束后 → `ENDED`。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现 Lua 与 `StockService`；运行测试至通过。**
- [ ] **Step 4: 并发测试**
  - 库存 1，20 个不同用户用线程池同时扣减。
  - 断言：恰好 1 个 `SUCCESS`、19 个 `SOLD_OUT`，Redis 库存为 0，已购集合大小为 1。
- [ ] **Step 5: 写 `SeckillService` 失败测试**
  - 活动缓存不存在 → 2002，不扣库存。
  - 限流拒绝 → 3005，不调用扣减。
  - 扣减成功、MQ 发送成功 → 返回 `QUEUED`，结果键为 `QUEUED`，消息已发送。
  - 扣减成功、MQ 发送失败 → 库存回到扣减前、已购集合移除该用户、结果键为 `FAIL`，接口返回失败。
- [ ] **Step 6: 实现 `SeckillService`**
  - 参数校验：requestId 非空且长度 ≤ 64。
  - 先限流，再读活动缓存拿起止时间，再执行 Lua。
  - 成功后写结果键，再发 MQ；发送失败按 Step 5 回滚。
  - 运行测试至通过。
- [ ] **Step 7: 提交**
  - `feat: add Lua stock deduction and seckill endpoint`

**验收：** 售罄、重复、未开始、已结束都有明确错误码；并发不超卖；MQ 发送失败能回补。

**面试素材：** 为什么“查库存再扣”会超卖；Lua 脚本在 Redis 中如何原子执行；已购集合与唯一索引的双保险。

---

## Task 2.3 RabbitMQ 异步下单与幂等（约 6–8 小时）

**Files:**

- Create: `config/RabbitMQConfig.java`
- Create: `mq/SeckillOrderMessage.java`、`mq/SeckillOrderProducer.java`、`mq/SeckillOrderConsumer.java`
- Create: `service/OrderService.java`、`service/impl/OrderServiceImpl.java`
- Create: `util/OrderNoGenerator.java`
- Modify: `application.yml` 增加 RabbitMQ 与 publisher confirm 配置
- Test: `OrderServiceTest.java`、`SeckillOrderConsumerTest.java`

**Interfaces:**

- `SeckillOrderProducer.send(SeckillOrderMessage message) : boolean`
- `OrderService.createSeckillOrder(SeckillOrderMessage message) : SeckillOrder`
- `OrderService.findByRequestId(String requestId) : SeckillOrder`
- `SeckillOrderMessage` 字段：`requestId`、`userId`、`activityId`、`productId`、`productName`、`amount`、`timestamp`
- `OrderNoGenerator.next() : String`：`yyyyMMddHHmmssSSS` + 6 位随机数
- 交换机 / 队列：`seckill.order.exchange` → `seckill.order.queue`；失败 `seckill.order.dlx` → `seckill.order.fail.queue`
- 下单成功提交后，把 `seckill:result:{requestId}` 更新为 `SUCCESS:{orderNo}`

**实现偏差说明：** 设计文档写的是“手动 ACK”。这里用 Spring Retry 拦截器 + 自动 ACK 达到同样效果：成功自动 ACK；异常重试 3 次（1s/2s/4s）；仍失败由 `RepublishMessageRecoverer` 转入失败队列。代码更少、不会出现无限 requeue；若坚持手动 ACK，需要用 Redis 计数实现重试。

- [ ] **Step 1: 写 `OrderService` 失败测试**
  - 同一 `requestId` 调用两次：只产生一条订单，DB 库存只减 1，第二次返回已有订单。
  - DB 库存为 0 时调用：抛业务异常，不产生订单。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现下单**
  - 先按 `requestId` 查已有订单，有则直接返回。
  - 条件更新 DB 库存：`stock = stock - 1 WHERE id = ? AND stock > 0`；影响行数为 0 则抛异常。
  - 插入订单；订单号用 `OrderNoGenerator.next()`；捕获唯一索引冲突，返回已有订单。
  - 事务提交后再更新 Redis 结果键（用 `TransactionSynchronization.afterCommit`）。
  - 运行测试至通过。
- [ ] **Step 4: 消费者测试**
  - 直接调用消费者方法（不依赖 broker）：同一消息投递两次，只产生一单，第二次正常 ACK。
  - 业务异常时进入重试逻辑，最终进入失败队列（可在手动联调中验证）。
- [ ] **Step 5: 配置 MQ**
  - 声明交换机、队列、绑定、DLX；交换机 / 队列 / 消息均持久化；消息 JSON 序列化。
  - 生产者用 `RabbitTemplate.invoke` + `waitForConfirms(5000)` 返回是否确认。
  - 消费者监听 `seckill.order.queue`，业务幂等后正常返回。
- [ ] **Step 6: 提交**
  - `feat: add async order creation via RabbitMQ`

**验收：** 秒杀成功后能落单；重复消息不重复下单；发送失败能感知并回补。

**面试素材：** 为什么用 MQ 而不是同步落单；publisher confirm 解决什么；唯一索引如何做最后一道幂等。

---

## Task 2.4 结果轮询与前端秒杀流程（约 4–5 小时）

**Files:**

- Modify: `controller/SeckillController.java`（新增 `GET /api/seckill/result`）
- Modify: `service/SeckillService.java` 增加 `result(Long userId, String requestId)`
- Modify: 前端 `src/views/SeckillDetail.vue`、`src/api/seckill.ts`
- Test: `SeckillResultTest.java`

**Interfaces:**

- `SeckillService.result(Long userId, String requestId) : SeckillResultVO`
- 结果键存在且为 `SUCCESS:{orderNo}` → 返回 `SUCCESS` + `orderNo`
- 结果键为 `QUEUED` 或不存在 → 返回 `QUEUED`（前端统一显示“排队中”）
- 结果键为 `FAIL` → 返回 `FAIL` + 原因

- [ ] **Step 1: 写失败测试**
  - 结果键为 `SUCCESS:202612020001` → 返回 `SUCCESS` 和订单号。
  - 结果键不存在 → 返回 `QUEUED`。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现结果查询；运行测试至通过。**
- [ ] **Step 4: 前端轮询**
  - 点击秒杀后按钮禁用，显示“排队中”。
  - 每 500ms 轮询，最多 10 秒；成功跳订单详情，失败提示原因；超时提示去订单页确认。
  - 生成 `requestId` 用浏览器 `crypto.randomUUID()`。
- [ ] **Step 5: 手动联调**
  - 发一次秒杀，确认前端从排队态切到成功态，订单页能看到待支付订单。
- [ ] **Step 6: 提交**
  - `feat: add seckill result polling`

**验收：** 前端能正确展示排队、成功、失败、超时四种状态。

**面试素材：** 为什么用轮询而不是 WebSocket；轮询频率与超时怎么定；结果键为什么设 10 分钟 TTL。

---

## Task 2.5 支付宝沙箱支付创建（约 5–6 小时）

**Files:**

- Create: `config/AlipayProperties.java`、`config/AlipayConfig.java`
- Create: `service/PaymentService.java`、`service/impl/PaymentServiceImpl.java`
- Create: `controller/PaymentController.java`（创建支付）
- Modify: `application-dev.yml` 增加支付宝配置（值从环境变量读取）
- Test: `PaymentServiceTest.java`

**Interfaces:**

- `PaymentService.createPayment(Long userId, String orderNo) : String`，返回支付宝表单 HTML
- `POST /api/payment/{orderNo}/create` → `Result<String>`
- 校验：订单存在、属于当前用户、状态为待支付、未超时
- 错误码：订单不存在 4001、订单状态不允许 4002、支付创建失败 5001

- [ ] **Step 1: 写失败测试（Mockito mock 支付宝客户端）**
  - 他人订单 → 4001。
  - 已支付/已关闭订单 → 4002。
  - 待支付订单 → 返回非空表单。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现支付创建**
  - 配置沙箱网关、appId、应用私钥、支付宝公钥、notifyUrl、returnUrl。
  - 使用 `alipay.trade.page.pay`，`out_trade_no` 用订单号，金额用订单金额，`product_code=FAST_INSTANT_TRADE_PAY`。
  - 运行测试至通过。
- [ ] **Step 4: 前端接入**
  - 订单详情页“去支付”调用创建接口，把返回的表单 HTML 注入隐藏容器，取到 form 元素后手动调用 `submit()`（不要依赖返回 HTML 里的自动提交脚本，SPA 中不会执行）。
- [ ] **Step 5: 手动验证**
  - 用沙箱买家账号完成一次支付，确认能跳转收银台。
  - 此时回调还没做，支付后订单状态不会变，属于预期。
- [ ] **Step 6: 提交**
  - `feat: add Alipay sandbox payment creation`

**验收：** 能跳转沙箱收银台；越权与状态校验正确；密钥没有进 Git。

**面试素材：** 支付表单如何生成；为什么金额以服务端订单为准；returnUrl 为什么不能作为支付成功依据。

---

## Task 2.6 支付回调验签与幂等（约 5–6 小时）

**Files:**

- Create: `service/PaymentSignVerifier.java`、`service/impl/AlipaySignVerifier.java`
- Modify: `PaymentService` 增加 `handleNotify(Map<String, String> params) : boolean`
- Modify: `PaymentController` 增加 `POST /api/payment/notify`、`GET /api/payment/return`
- Test: `PaymentNotifyTest.java`

**Interfaces:**

- `PaymentSignVerifier.verify(Map<String, String> params) : boolean`
- `PaymentService.handleNotify(Map<String, String> params) : boolean`
- 回调接口返回纯文本 `success` / `failure`，不包统一响应
- 校验顺序：验签 → appId → trade_status → 订单存在 → 金额一致 → 条件更新 → 写流水
- 幂等：`UPDATE t_seckill_order SET status=1, pay_time=now WHERE order_no=? AND status=0`
- 支付流水 `trade_no` 唯一；重复回调不重复插入
- 支付流水保存原始回调报文（截断到合理长度，避免泄露敏感信息）

- [ ] **Step 1: 写失败测试（mock 验签器）**
  - 验签失败 → false。
  - 金额不一致 → false，订单仍待支付。
  - 正常成功 → 订单变已支付，流水一条。
  - 重复回调 → 仍返回 true，流水仍只有一条。
  - 订单已关闭 → 返回 true（避免支付宝重试），订单状态不变。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现回调**
  - 用支付宝 SDK 验签；校验 appId 与金额。
  - 条件更新订单；写支付流水（含截断后的原始回调报文），捕获唯一冲突。
  - 回调接口加入 JWT 放行清单。
  - 运行测试至通过。
- [ ] **Step 4: 手动联调**
  - 本地用 natapp / cpolar 映射 8080，把公网地址填入沙箱 notifyUrl。
  - 完成一次支付，确认回调到达、订单变已支付。
  - 在支付宝后台重发通知，确认不重复入账。
- [ ] **Step 5: 提交**
  - `feat: add Alipay notify verification and idempotency`

**验收：** 验签、金额、状态三重校验生效；重复回调安全；支付后订单正确变已支付。

**面试素材：** 为什么回调要验签；金额校验防什么；条件更新如何实现幂等；重复通知怎么处理。

---

## Task 2.7 超时关单与库存回补（约 4–5 小时）

**Files:**

- Modify: `config/RabbitMQConfig.java` 增加延迟队列与关单队列
- Create: `mq/OrderCloseMessage.java`、`mq/OrderCloseProducer.java`、`mq/OrderCloseConsumer.java`
- Modify: `OrderService` 增加 `closeTimeoutOrder(String orderNo) : boolean`
- Test: `OrderCloseServiceTest.java`

**Interfaces:**

- `OrderCloseProducer.send(String orderNo) : void`
- `OrderService.closeTimeoutOrder(String orderNo) : boolean`
- 延迟队列：`seckill.delay.queue`，TTL 由配置 `seckill.order.timeout-seconds` 决定（默认 900），死信到 `seckill.close.exchange` → `seckill.close.queue`
- 关单逻辑：条件更新 `status=2 WHERE order_no=? AND status=0`；影响行数为 1 才回补 DB 库存 +1 与 Redis 库存 +1；保留已购集合

- [ ] **Step 1: 写失败测试**
  - 待支付订单：关单后状态 2，DB 库存 +1，Redis 库存 +1，已购集合仍有该用户。
  - 重复关单：库存只回补一次。
  - 已支付订单：关单返回 false，库存不变。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现关单服务；运行测试至通过。**
- [ ] **Step 4: 接入延迟队列**
  - 下单事务提交后发送延迟消息。
  - 配置队列 TTL 与死信；消费者调用关单服务。
  - 队列参数（TTL）变更后需删除旧队列再重建，RabbitMQ 不会更新已存在队列的参数。
  - 测试环境把超时改成 2 秒，手动验证“下单 → 等待 → 关单 → 库存回补”。
- [ ] **Step 5: 提交**
  - `feat: add delayed order closing and stock restore`

**验收：** 15 分钟自动关单；库存只回补一次；已支付不被误关。

**面试素材：** TTL + 死信 vs 定时扫描 vs 延迟插件；关单与支付并发时如何保证只成功一方；为什么保留已购集合。

---

## Task 2.8 第 2 周联调与异常路径（约 3–4 小时）

- [ ] **Step 1: 跑全部后端测试，确认全绿。**
- [ ] **Step 2: 手动异常清单**
  - 重复点击、开两个标签页同时抢 → 只有一单。
  - 库存 1、多人抢 → 只有一人成功，库存不为负。
  - 未开始 / 已结束 / 售罄 → 提示正确。
  - 停掉 RabbitMQ 再抢 → 接口明确失败，Redis 库存回补（重启 MQ 后验证）。
  - 停掉 Redis 再抢 → 请求失败，不产生订单。
  - 支付成功、重复回调、关单后回调 → 状态正确。
  - 未支付到点 → 自动关单并回补。
- [ ] **Step 3: （可选）JMeter 压测**
  - 库存 100，100 线程并发，断言成功数 = 100、订单数 = 100、库存不为负。
- [ ] **Step 4: 更新 README 进度，打 tag `week-2`。**
- [ ] **Step 5: 写 3 行复盘。**

---

## 本周验收清单

- [ ] 限流参数与设计一致，超限有明确提示。
- [ ] 并发抢购不超卖，库存不为负。
- [ ] 同一用户重复请求只生成一单。
- [ ] MQ 重复消息不重复下单；MQ 故障时能感知并回补。
- [ ] 支付宝沙箱可完成支付，回调验签、金额校验、幂等全部生效。
- [ ] 超时订单自动关闭，Redis 与 DB 库存各回补一次。
- [ ] 后端测试全绿，代码已提交，tag `week-2` 已打。

## 卡住时

- 秒杀返回异常：先看 Redis 三个键的值与 TTL，再查应用日志中的 requestId。
- 订单没生成：确认 MQ 队列有没有积压、消费者有没有报错、`request_id` 是否重复。
- 支付回调没到：先确认公网地址可达（浏览器直接访问 notify 路径应返回 failure 而不是超时）。
- 库存不一致：用 DB 的 `stock`、订单数、Redis 库存三方对照，先定位是哪个环节漏了。
- 超过 30 分钟无进展，带上现象和已尝试动作来找我。

## 成就标记

- [ ] 录一段 30 秒屏幕：抢购 → 排队 → 订单 → 支付成功，后面 README 和面试都能用。
- [ ] 把“库存 1、20 人并发只成功 1 人”的测试截图保存下来。
