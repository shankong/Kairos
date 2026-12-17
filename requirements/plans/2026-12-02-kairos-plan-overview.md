# Kairos（刻时）开发计划总览

> 执行方式：开发者本人写代码，AI 提供设计、答疑和评审。任务用 `- [ ]` 跟踪，完成一项勾一项。
> 2026-12-17 调整：聚焦 MVP（跑通 + 可上线 + 可拓展），支付改为模拟支付，删除支付宝沙箱相关内容；每个任务的创建文件清单、接口规范（请求/响应 JSON、错误码）与集成测试数据已合并进周计划。

**Goal:** 跑通"发布活动 → 抢购 → 异步下单 → 模拟支付 → 超时关单"全链路，部署到一台服务器可公网访问。

**Architecture:** Spring Boot 单体 + MySQL / Redis / RabbitMQ；Redis Lua 原子扣库存，RabbitMQ 异步下单与延迟关单；支付走 `PaymentGateway` 接口，MVP 用模拟实现；Vue 3 + Element-Plus；Nginx 反向代理。

**Tech Stack:** Java 17（本机 JDK 21，编译目标 17）、Spring Boot 3.5.16、MyBatis-Plus 3.5.19、MySQL 8、Redis 7、RabbitMQ 3.x、Redisson、JJWT；Vue 3.5、Vite 8、Element-Plus、Pinia、Vue Router、Axios、TypeScript 6。

**Spec:** [2026-12-02-kairos-design.md](../specs/2026-12-02-kairos-design.md)

## 全局约束

- 包名 `com.kairos`；数据库 `kairos_db`；业务域标识 `seckill`（表 `t_seckill_*`、Redis `seckill:`、MQ `seckill.*`、接口 `/api/seckill/*`）。
- JWT 2 小时，Redis 白名单 `auth:token:{userId}`，不做 refresh token。
- 分页 page 默认 1、size 默认 10、最大 100。
- 限流参数走配置：用户 1 次/秒突发 3；IP 10 次/秒突发 20。
- 订单 15 分钟未支付自动关闭并回补 Redis/DB 库存；同一用户同一活动只允许一单。
- 单机部署，不拆微服务；不接真实支付。
- 密钥只放 `.env` 或服务器环境变量，不进 Git。
- 后端核心逻辑测试先行；前端手动验收。
- 可拓展性：新代码遵守设计文档第 4 节的扩展点约定，不过度抽象。

## 每周索引

| 周 | 文档 | 主题 | 完成标志 |
|----|------|------|----------|
| 第 1 周 | [week-1-foundation.md](2026-12-02-kairos-week-1-foundation.md) | 地基与基础功能 | 管理员发布活动后，用户能看到活动列表与详情 |
| 第 2 周 | [week-2-core.md](2026-12-02-kairos-week-2-core.md) | 秒杀核心链路 | 抢购 → 异步下单 → 模拟支付 → 超时关单全链路可演示 |
| 第 3 周 | [week-3-launch.md](2026-12-02-kairos-week-3-launch.md) | 完善与上线 | 公网可访问，全流程验收通过 |

## 进度看板

- [ ] 第 1 周：地基与基础功能
- [ ] 第 2 周：秒杀核心链路
- [ ] 第 3 周：完善与上线

## 使用方式

- 每个任务按"写失败测试 → 运行失败 → 实现 → 运行通过 → 手动验证 → 提交"执行。
- 卡住超过 30 分钟：记下现象、报错、已尝试的动作，找 AI 一起排查，不要硬耗。
- 时间不够时优先保主线，砍可选功能（压测、图表、美化）。

## 工程约定

- 分支：个人项目在 `master` 开发；试错可开 `feature/xxx` 分支。
- 提交：`feat:` / `fix:` / `docs:` / `test:` / `chore:`，一条提交只做一件事；提交时同步勾选进度。
- 错误码分段：1000 认证、2000 商品/活动、3000 秒杀、4000 订单、5000 支付、9000 系统。
- 统一响应 `{ code, message, data }`；分页 `{ list, total, page, size }`。
- 日志：关键链路带 `requestId`、`userId`、`orderNo`；不打印密码、密钥。
- 测试：JUnit 5 + Mockito；Redis Lua 用本地 Redis（DB 15）跑集成测试；MQ 幂等直接调用消费者方法测。
- Definition of Done：测试通过 + 手动验收通过 + 已提交 + 对应 checkbox 已勾选。
