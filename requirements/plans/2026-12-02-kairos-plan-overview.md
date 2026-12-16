# Kairos（刻时）开发计划总览

> 执行方式：由开发者本人按任务清单实现，AI 只提供设计、答疑和评审。所有步骤用 `- [ ]` 跟踪，完成一项勾一项。

**Goal:** 用 3 周完成 Kairos 秒杀系统主体，跑通“发布活动 → 抢购 → 异步下单 → 支付宝支付 → 超时关单”全链路，并部署到阿里云 ECS。

**Architecture:** Spring Boot 3 单体应用 + MySQL / Redis / RabbitMQ；Redis Lua 原子扣库存，RabbitMQ 异步下单与延迟关单；Vue 3 + Element-Plus 前后端分离；Nginx 反向代理 + HTTPS。

**Tech Stack:** Java 17（本机 JDK 21，编译目标 17）、Spring Boot 3.5.16、MyBatis-Plus 3.5.19（boot3 starter）、MySQL 8、Redis 7、RabbitMQ 3.x、Redisson、JJWT、支付宝沙箱 SDK；Vue 3.5、Vite 8、Element-Plus、Pinia 4、Vue Router 5、Axios、TypeScript 6。

**Spec:** [2026-12-02-kairos-design.md](../specs/2026-12-02-kairos-design.md)

## Global Constraints

- JDK 17+（本机 JDK 21，pom 的编译目标为 17）；Spring Boot 3.5.16；MyBatis-Plus 3.5.19（boot3 starter）。
- Java 包名 `com.kairos`；数据库 `kairos_db`；后端产物 `kairos-server.jar`；仓库 `kairos-server` / `kairos-web`。
- 前端使用 TypeScript，不引入 Tailwind / UI 库自定义（Element-Plus 足够）。
- JWT 有效期 2 小时，Redis 白名单 `auth:token:{userId}`；不做 refresh token。
- 分页：page 默认 1，size 默认 10，最大 100（超出按 100 处理）。
- 限流：用户 1 次/秒、突发 3；IP 10 次/秒、突发 20；参数走配置。
- 订单 15 分钟未支付自动关闭，回补 Redis 与 DB 库存；同一用户同一活动只允许一单。
- 业务域标识保留 `seckill`：表 `t_seckill_*`、Redis 前缀 `seckill:`、MQ `seckill.*`、接口 `/api/seckill/*`。
- 单机部署，不拆微服务，不接真实资金支付。
- 所有密钥、密码、支付宝私钥只放环境变量或服务器本地配置，禁止提交到 Git。
- 提交信息用 Conventional Commits；每周五打 tag `week-1` / `week-2` / `week-3`。
- 后端核心逻辑测试先行；前端以手动验收为主，不引入组件测试（时间取舍）。

## Review Focus

1. 同一用户并发或重复提交 → 只生成一单（Task 2.2、2.3）。
2. 库存为 1 时多人并发 → 只有一人成功，库存不为负（Task 2.2）。
3. MQ 重复投递 / 消费中途失败 → 不重复下单，消息可 ACK（Task 2.3）。
4. 支付回调重放、金额不符、订单已关闭 → 不重复入账、不误改状态（Task 2.6）。
5. Redis 或 MQ 不可用 → 请求明确失败并回补库存，不出现“有订单无库存”（Task 2.2、2.8）。

## 1. 这份计划怎么用

- 每周一份文档，按天推进；每天开始先打开当周文档，挑一个未完成任务。
- 每个任务按“写失败测试 → 运行失败 → 实现 → 运行通过 → 手动验证 → 提交”执行。
- 卡住超过 30 分钟：把现象、报错、已尝试的动作记下来，来找我，不要硬耗。
- 周五必须能跑通当周“完成标志”里的演示，再进入下一周。
- 每周结束写 3 行复盘：学会了什么、卡在哪里、下周注意什么。这三行就是面试素材。

## 2. 文档索引

| 周 | 文档 | 主题 | 周五完成标志 |
|----|------|------|--------------|
| 第 1 周 | [week-1-foundation.md](2026-12-02-kairos-week-1-foundation.md) | 地基与基础功能 | 管理员发布活动后，用户能看到活动详情与倒计时 |
| 第 2 周 | [week-2-core.md](2026-12-02-kairos-week-2-core.md) | 秒杀核心链路 | 抢购 → 异步下单 → 沙箱支付 → 超时关单全链路可演示 |
| 第 3 周 | [week-3-launch.md](2026-12-02-kairos-week-3-launch.md) | 完善与上线 | 阿里云公网 HTTPS 可访问，全流程验收通过 |

## 3. 总体路线图

```text
Week 1 地基 ──► Week 2 核心 ──► Week 3 上线
骨架/建表/认证    Lua/MQ/支付     管理端/部署/文档
商品/活动/预热    关单/幂等/联调   验收/README/简历
```

依赖关系：

- 第 2 周的秒杀接口依赖第 1 周的活动预热与用户认证。
- 第 2 周的支付依赖第 1 周的订单表与用户体系。
- 第 3 周部署依赖前两周全部功能可本地跑通。

## 4. 时间预算

- 每周约 20–25 小时，按 6 个工作日、每天 3–4 小时安排；留 1 天缓冲。
- 每个任务标注预计耗时；超过预计 1.5 倍仍无进展，先跳过并使用临时方案，记入复盘。
- 可选任务（压测、图表、秒杀日志、文件上传）只在主线完成后做。
- 可选加分项：ECharts 图表、缓存空值 / 逻辑过期、文件上传、JMeter 报告；不影响主线验收。
- 接口文档：开发环境使用 springdoc OpenAPI（Swagger UI），生产环境关闭。

## 5. 工程约定

- 分支：个人项目直接在 `main` 开发；每周五打 tag。需要试错时开 `feat/xxx` 分支。
- 提交：`feat:` / `fix:` / `chore:` / `test:` / `docs:`，一条提交只做一件事。
- 错误码分段：1000 认证、2000 商品/活动、3000 秒杀、4000 订单、5000 支付、9000 系统。
- 统一响应：`{ code, message, data }`；分页 `{ list, total, page, size }`。
- 日志：关键链路打印 `requestId`、`userId`、`orderNo`；不要打印密码、密钥、完整回调报文中的敏感字段。
- 测试：
  - 单元测试用 JUnit 5 + Mockito；Redis Lua 用真实本地 Redis（DB 15）跑集成测试。
  - MQ 幂等测试直接调用消费者方法，不依赖 broker；broker 投递用第 2 周手动联调验证。
  - 前端不写组件测试，按每周“手动验收清单”检查。
- Definition of Done：测试通过 + 手动验收通过 + 代码已提交 + 本周文档对应 checkbox 已勾选。

## 6. 进度看板

- [ ] 第 1 周：地基与基础功能（tag `week-1`）
- [ ] 第 2 周：秒杀核心链路（tag `week-2`）
- [ ] 第 3 周：完善与上线（tag `v1.0`）

## 7. 风险与调整

| 风险 | 触发信号 | 调整 |
|------|----------|------|
| 第 1 周拖期 | 周四还没跑通活动预热 | 砍掉管理端 UI 美化，先保证接口 |
| 支付宝回调不通 | 沙箱一直收不到 notify | 先用 natapp 映射；仍不通则改用 ECS 联调 |
| 秒杀链路 bug 多 | 周三还没跑通下单 | 先保证同步链路，再补 MQ 异步 |
| 部署耗时 | 备案/证书卡住 | 先用 IP + HTTP 演示，域名后补 |
| 时间不足 | 第 3 周周三仍有主线未完成 | 放弃压测、图表、可选表，保验收清单 |

## 8. 面试素材清单（边做边记）

- 第 1 周：为什么单体不拆微服务；JWT + Redis 白名单；活动预热思路。
- 第 2 周：Lua 为什么能防超卖；MQ 削峰与幂等；支付回调三重校验；超时关单方案对比。
- 第 3 周：部署拓扑与安全组；HTTPS / 回调地址；Redis 与 DB 对账；项目取舍与不足。
