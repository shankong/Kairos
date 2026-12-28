# Kairos（刻时）· 限时抢购平台

> 恰逢其时。

Kairos 是一个前后端分离的限时抢购（秒杀）系统。目标不是"再写一个商城"，而是跑通高并发场景下几个绕不开的问题：库存超卖、重复下单、峰值流量、支付幂等，以及 Redis 与数据库之间的一致性。这一版定位是"小麻雀五脏俱全"：先跑通、能上线，同时把支付渠道等扩展点用接口留好。

> **项目状态：开发中。** 秒杀核心链路尚未完成，当前进度见「开发状态」。

## 技术栈

| 层 | 技术 |
|----|------|
| 后端 | Spring Boot 3.5.16、MyBatis-Plus 3.5.19、MySQL 8、Redis 7、RabbitMQ、JJWT、spring-security-crypto |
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
- [ ] 事务结果不明时核对提交状态、清理失败重试、重试耗尽后的补偿、到期自动结算与管理端活动页面
- [ ] 用户端活动列表与详情页
- [ ] 秒杀核心链路（限流、Lua 扣库存、RabbitMQ 异步下单）
- [ ] 模拟支付与超时关单
- [ ] 用户端与管理端剩余页面、服务器部署

## 目录结构

```text
kairos/
├── kairos-server/          # Spring Boot 后端
│   └── src/main/java/com/kairos/
│       ├── common/         # 统一响应、错误码、全局异常
│       ├── config/         # MyBatis-Plus、密码、Web、自动填充
│       ├── context/        # UserContext（ThreadLocal）
│       ├── controller/     # 接口
│       ├── dto/            # 请求 / 响应对象
│       ├── entity/         # 五张表的实体
│       ├── interceptor/    # JWT / 管理员拦截器
│       ├── mapper/         # MyBatis-Plus Mapper
│       └── service/        # 业务逻辑
├── kairos-web/             # Vue 3 + TypeScript 前端
├── mysql/init/             # 数据库初始化脚本
├── requirements/           # 开发需求（specs 设计文档 / plans 开发计划）
├── docker-compose.yml      # 本地 RabbitMQ
├── .env.example            # 环境变量模板
├── CLAUDE.md               # AI 协作规则
└── README.md               # 项目说明
```

## 本地启动

### 1. 环境要求

- JDK 17+（本地使用 21，编译目标 17）
- Maven 3.9+
- Node.js 22.18+ 或 24.12+
- MySQL 8
- Redis 7
- Docker（用于启动 RabbitMQ）

### 2. 初始化数据库

创建 `kairos_db`，然后执行 `mysql/init/01-schema.sql`：

```sql
CREATE DATABASE IF NOT EXISTS kairos_db
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;
```

脚本会创建五张表、索引、种子管理员和一条示例商品。

### 3. 配置环境变量

复制 `.env.example` 为 `.env`，按本机情况填写：

```properties
MYSQL_USERNAME=root
MYSQL_PASSWORD=你的 MySQL 密码
MYSQL_DATABASE=kairos_db

REDIS_PASSWORD=
RABBITMQ_USERNAME=kairos
RABBITMQ_PASSWORD=你的 RabbitMQ 密码

JWT_SECRET=至少 32 位的随机字符串
```

`.env` 已被 `.gitignore` 忽略，不会进入仓库。

### 4. 启动 RabbitMQ

```powershell
docker compose up -d
```

管理台：`http://localhost:15672`，账号密码来自 `.env`。

### 5. 启动后端

```powershell
cd kairos-server
mvn spring-boot:run
```

- 健康检查：`http://localhost:8080/api/health`
- Swagger UI：`http://localhost:8080/swagger-ui.html`

### 6. 启动前端

```powershell
cd kairos-web
npm install
npm run dev
```

当前只有登录与商品管理页面；Vite 已把 `/api` 代理到 `http://localhost:8080`。

### 开发默认管理员

- 用户名：`admin`
- 密码：`123456`（仅本地开发使用，部署前必须修改）

生产环境请用 BCrypt 重新生成密码哈希，替换 `mysql/init/01-schema.sql` 中的值。

## 接口进度

| 方法 | 路径 | 状态 |
|------|------|------|
| POST | `/api/auth/register` | 已完成 |
| POST | `/api/auth/login` | 已完成 |
| POST | `/api/auth/logout` | 已完成 |
| GET | `/api/health` | 已完成 |
| GET | `/api/auth/me` | 已完成 |
| GET/POST/PUT/DELETE | `/api/admin/products` | 基础功能已完成，新增和编辑目前必填 `availableStock`，编辑库存保护待完善 |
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

- [系统设计](requirements/specs/2026-12-02-kairos-design.md)
- [开发计划总览](requirements/plans/2026-12-02-kairos-plan-overview.md)
- [开发需求目录说明](requirements/README.md)
- [AI 协作规则](CLAUDE.md)

## 说明

- 项目用于学习高并发与分布式基础，同时作为求职作品展示。
- 所有真实密码和密钥只放在本地 `.env` 或服务器环境变量中，仓库只保留 `.env.example`。
- 支付为模拟实现；秒杀与支付部分未完成前，README 中的"核心设计"是目标而不是现状。
