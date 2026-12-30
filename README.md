# Kairos（刻时）· 限时抢购平台

> 恰逢其时。

[English](README.en.md) · [文档导航](docs/README.md) · [开发指南](docs/guides/development.md) · [已接入接口](docs/api/README.md)

Kairos 是一个 Java 21 与 Vue 3 的限时抢购平台。现阶段可以创建商品、配置活动草稿、发布活动并手动下架。系统在发布时预占商品库存，在下架时归还未售余量。

> **项目状态：开发中。** 秒杀核心链路尚未完成，当前进度见「开发状态」。

## 技术栈

| 层 | 技术 |
|----|------|
| 后端 | Java 21 LTS、Spring Boot 3.5.16、MyBatis-Plus 3.5.19、MySQL 8、Redis 7、RabbitMQ、JJWT、spring-security-crypto |
| 前端 | Vue 3.5、TypeScript 6、Vite 8、Element-Plus、Pinia、Vue Router、Axios |
| 部署 | Docker Compose、Nginx、单台云服务器（规划中） |

## 核心设计

- **防超卖**：Redis Lua 脚本把"查库存 → 扣库存 → 标记已购"放在一次原子执行里，数据库再用 `stock > 0` 的条件更新兜底。
- **防重复下单**：Redis 已购集合做快速拦截，`(user_id, activity_id)` 唯一索引做最终兜底。
- **异步下单**：秒杀请求成功后发 RabbitMQ，由消费者落单，避免同步写库把数据库打满。
- **模拟支付**：通过 `PaymentGateway` 接口调用模拟支付实现，订单状态条件更新 + 支付流水号唯一保证幂等；将来接支付宝只需新增实现类和回调接口，表结构不变。
- **超时关单**：延迟队列到点关闭未支付订单，并回补 Redis 与数据库库存。

> 以上是设计目标；秒杀与支付链路仍在实现中。

## 开发状态

- [x] 前后端按业务模块组织，后端统一使用 Java 21，单元测试、集成测试和学习实验分开执行。参见[文件迁移对照](docs/guides/file-map.md)。

- [x] 数据库设计与五张核心表
- [x] 用户注册、BCrypt 密码加密、JWT 鉴权基础
- [x] 登录、登出、Redis 白名单与集成测试
- [x] `/api/auth/me`（获取当前登录用户信息）
- [x] 分页参数与分页响应（PageQuery / PageResult）
- [x] 商品模块 Service：分页关键字查询、新增、编辑、删除
- [x] 商品管理 Controller 与管理端商品列表页
- [x] 管理端后台布局（侧边栏 / 顶栏 / 退出登录）与路由守卫，活动、订单菜单为占位页
- [x] 管理端活动分页查询接口，支持按商品 ID 和活动状态筛选
- [x] 管理端创建活动草稿，校验商品、库存和活动时间
- [x] 管理端编辑活动草稿，按活动 ID 和草稿状态更新，同步初始库存与剩余库存
- [x] 全局处理路径和查询参数类型错误、请求体缺失或解析失败，统一返回业务码 `1001`
- [x] 商品可用库存字段、增量迁移、新增商品库存校验与分页展示字段
- [x] 活动预热写入发布批次，Lua 原子校验批次并启用缓存或清理本次发布的残留数据
- [x] 管理端发布活动，预占商品库存，预热失败回滚，提交后重试启用缓存
- [x] 管理端手动下架，按活动数据库余量归还库存，提交后清理缓存
- [ ] 事务结果不明时核对提交状态、接入已有的按批次清理重试方法、重试耗尽后的补偿、到期自动结算与管理端活动页面
- [ ] 用户端活动列表与详情页
- [ ] 秒杀核心链路（限流、Lua 扣库存、RabbitMQ 异步下单）
- [ ] 模拟支付与超时关单
- [ ] 用户端与管理端剩余页面、服务器部署

## 目录结构

| 目录 | 作用 |
| --- | --- |
| `kairos-server/` | Java 单体应用，按业务模块分包 |
| `kairos-web/` | Vue 管理端，页面、请求和类型放在 `src/modules/` |
| `deploy/mysql/` | 新库初始化与旧库增量迁移 |
| `labs/` | 独立练习工程，个人草稿仅存本地 |
| [docs/](docs/README.md) | 系统设计、开发计划、API、操作指南与决策记录 |

## 本地启动

使用 JDK 21、Maven 3.9+、Node.js 22.18+ 或 24.12+、MySQL 8 和 Redis 7。按[开发指南](docs/guides/development.md)准备开发环境与根目录 `.env`，使用独立终端从项目根目录运行以下命令。

**首次建库请先核对实例。** `deploy/mysql/init/01-schema.sql` 固定选择 `kairos_db` 并重建五张表。已有数据的实例请先读[迁移说明](docs/guides/deployment.md)。

```powershell
cd kairos-server
mvn spring-boot:run
```

```powershell
cd kairos-web
npm ci
npm run dev
```

访问 `http://localhost:8080/api/health` 检查应用是否启动。后端的 `mvn test` 执行单元测试，`mvn verify` 还会运行依赖隔离服务的集成测试。详见[测试指南](docs/guides/testing.md)。

## 接口进度

本次目录调整保留已有接口的路径、请求和响应格式。参数说明见[接口文档](docs/api/README.md)。

| 方法 | 路径 | 状态 |
|------|------|------|
| POST | `/api/auth/register` | 已完成 |
| POST | `/api/auth/login` | 已完成 |
| POST | `/api/auth/logout` | 已完成 |
| GET | `/api/health` | 已完成 |
| GET | `/api/auth/me` | 已完成 |
| GET/POST | `/api/admin/products` | 商品列表与创建已接入，新增必填 `availableStock` |
| PUT/DELETE | `/api/admin/products/{id}` | 编辑与删除已接入，编辑必填 `availableStock`，库存保护待完善 |
| GET | `/api/admin/activities` | 已完成 |
| POST | `/api/admin/activities` | 已完成 |
| PUT | `/api/admin/activities/{id}` | 已完成（仅草稿） |
| POST | `/api/admin/activities/{id}/publish` | 已接入，启用和异常清理均用 Lua 校验批次，提交后启用可重试 |
| POST | `/api/admin/activities/{id}/offline` | 已接入，仅已发布活动可手动下架 |
| GET | `/api/seckill/activities` | 规划中 |
| POST | `/api/seckill/{activityId}` | 规划中 |
| GET | `/api/seckill/result` | 规划中 |
| POST | `/api/payment/{orderNo}/pay` | 规划中 |

## 设计文档

- [系统设计](docs/design/2026-12-02-kairos-design.md)
- [开发计划总览](docs/plans/2026-12-02-kairos-plan-overview.md)
- [文档导航](docs/README.md)
- [AI 协作规则](AGENTS.md)

## 说明

- 项目用于学习高并发与分布式基础，同时作为求职作品展示。
- 所有真实密码和密钥只放在本地 `.env` 或服务器环境变量中，仓库只保留 `.env.example`。
- 计划使用模拟支付。秒杀与支付部分未完成前，README 中的"核心设计"是目标而不是现状。
