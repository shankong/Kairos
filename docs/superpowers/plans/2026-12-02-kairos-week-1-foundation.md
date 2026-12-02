# Kairos 第 1 周开发计划：地基与基础功能

> 执行方式：本人按清单实现，AI 只做设计与评审。完成一项勾一项。

**Goal:** 搭好前后端工程与本地中间件，完成建表、注册登录、商品与活动管理、活动发布预热、用户端活动列表与详情倒计时。

**Architecture:** Spring Boot 单体分层（controller / service / mapper），JWT + Redis 白名单，MyBatis-Plus 操作 MySQL；活动发布时把活动信息与库存写入 Redis；Vue 3 管理端与用户端共用一套工程。

**Tech Stack:** Java 17（本机 JDK 21）、Spring Boot 3.5.16、MyBatis-Plus 3.5.19、MySQL 8、Redis 7、RabbitMQ 3.x、Vue 3.5、Vite 8、Element-Plus、Pinia 4、Vue Router 5、Axios、TypeScript 6。

**Spec:** [2026-12-02-kairos-design.md](../specs/2026-12-02-kairos-design.md)（重点 §7、§8、§9、§12、§13.1、§13.3、§14）

## Global Constraints

- 包名 `com.kairos`；数据库 `kairos_db`；Spring Boot 3.5.16（IDE 的 Initializr 只列 4.x，工程手动创建）；前端 TypeScript + Vite。
- JWT 2 小时；分页 page 1 / size 10 / 最大 100；限流参数走配置。
- 业务域标识保留 `seckill`：表 `t_seckill_*`、Redis 前缀 `seckill:`、接口 `/api/seckill/*`。
- 密钥、数据库密码、Redis 密码只放环境变量或本地配置，禁止提交 Git。
- 提交用 Conventional Commits；每周五 tag `week-1`。
- 后端核心逻辑测试先行；前端手动验收。

## Review Focus（本周）

1. 未登录或普通用户访问管理端 → 返回 1002 / 1003，不能越权。
2. 并发注册同一用户名 → 唯一索引兜底，只有一个成功。
3. 发布活动时库存 ≤ 0 或结束时间早于开始时间 → 拒绝，且不写 Redis。
4. 分页参数越界（page=0、size=1000）→ 按约定归一化，不报错。
5. 发布活动时 Redis 不可用 → 接口失败且 DB 状态保持草稿，不出现“已发布但无库存”。

## 本周目标与完成标志

**周五可演示：**

1. 管理员登录后台，新建商品、新建活动、发布活动。
2. 普通用户注册登录，在首页看到活动卡片，进入详情页看到实时库存与倒计时。
3. `redis-cli` 中能看到 `seckill:activity:{id}`、`seckill:stock:{id}`、`seckill:bought:{id}`，且 TTL 正确。

**解锁成就：** 你拥有了一套能登录、能管理商品和活动、能把活动预热进 Redis 的全栈应用。

---

## Task 1.1 工程骨架与本地中间件（约 3–4 小时）

**Files:**

- Create: `kairos-server/pom.xml`、`kairos-server/src/main/java/com/kairos/KairosApplication.java`
- Create: `common/Result.java`、`common/ResultCode.java`、`common/BusinessException.java`、`common/GlobalExceptionHandler.java`
- Create: `controller/HealthController.java`
- Create: `src/main/resources/application.yml`、`application-dev.yml`、`application-prod.yml`
- Create: `docker-compose.yml`、`.env.example`、`.gitignore`
- Create: `kairos-web/`（Vite 脚手架）
- Test: `src/test/java/com/kairos/HealthControllerTest.java`

**Interfaces:**

- Consumes: 无
- Produces:
  - `Result.ok(T data)`、`Result.fail(ResultCode code)`、`Result.fail(ResultCode code, String message)`
  - `ResultCode.SUCCESS = 0`；认证 1xxx、商品/活动 2xxx、秒杀 3xxx、订单 4xxx、支付 5xxx、系统 9xxx
  - `GET /api/health` → `Result<String>`，data 为 `"ok"`
  - 前端 Vite 代理 `/api` → `http://localhost:8080`

- [ ] **Step 1: 初始化仓库与两个工程**
  - `git init`，建立 `kairos-server`、`kairos-web` 两个目录。
  - 前端用 Vite 的 Vue 模板初始化，包管理用 npm；先删掉模板里的示例组件。
  - 后端手动创建 Maven 工程（IDE 的 Initializr 只列 4.x，不用它），使用 Spring Boot 3.5.16。
- [ ] **Step 2: 起本地中间件**
  - 写 `docker-compose.yml`：MySQL 8、Redis 7（带密码）、RabbitMQ 3-management。
  - `docker compose up -d`，用 `docker compose ps` 确认三个服务正常运行。
  - `redis-cli -a <密码> ping` 返回 `PONG`；RabbitMQ 管理台 15672 能登录。
- [ ] **Step 3: 写失败测试**
  - `GET /api/health` 期望 HTTP 200、`code=0`、`data="ok"`。
- [ ] **Step 4: 运行测试确认失败**
  - `mvn -Dtest=HealthControllerTest test`，预期 404 或编译失败。
- [ ] **Step 5: 实现骨架**
  - 统一响应、错误码、全局异常处理、health 接口。
  - 引入 springdoc OpenAPI（Swagger UI），开发环境可访问接口文档；生产环境关闭。
  - 再次运行测试至通过。
- [ ] **Step 6: 前后端联调**
  - 后端 `mvn spring-boot:run`，前端 `npm run dev`。
  - 浏览器通过 Vite 代理访问 `/api/health`，确认返回 ok。
- [ ] **Step 7: 提交**
  - `chore: bootstrap kairos-server and kairos-web`

**验收：** 三个中间件正常；前后端都能启动；health 接口与代理正常。

**面试素材：** 为什么用 docker-compose 管本地依赖；统一响应与全局异常的价值。

---

## Task 1.2 数据库表与实体映射（约 2–3 小时）

**Files:**

- Create: `mysql/init/01-schema.sql`
- Create: `entity/User.java`、`Product.java`、`SeckillActivity.java`、`SeckillOrder.java`、`PaymentRecord.java`
- Create: `mapper/UserMapper.java` 等 5 个 Mapper
- Create: `config/MetaObjectHandlerConfig.java`
- Modify: `application-dev.yml` 数据源
- Test: `mapper/UserMapperTest.java`

**Interfaces:**

- Produces:
  - 实体字段与设计文档 §8 一致；Mapper 继承 `BaseMapper<T>`。
  - `create_time` / `update_time` 自动填充。
  - 开发环境预置管理员：用户名 `admin`，密码 `admin123`（BCrypt 哈希写入 SQL；生产必须修改）。

- [ ] **Step 1: 写建表脚本**
  - 把设计文档 §8 的五张表、索引、唯一约束写进 `01-schema.sql`。
  - 加一条 admin 种子数据（先写占位哈希，Step 5 再生成）和一条示例商品。
- [ ] **Step 2: 重建数据库并检查**
  - `docker compose down -v && docker compose up -d`。
  - 进 MySQL 执行 `show tables`，确认五张表；`show index from t_seckill_order` 确认三个唯一索引。
- [ ] **Step 3: 写失败测试**
  - 用 `UserMapper` 插入用户，按用户名查询，断言昵称与角色一致；测试类加 `@SpringBootTest` 与 `@Transactional`。
- [ ] **Step 4: 运行测试确认失败**
  - `mvn -Dtest=UserMapperTest test`，预期实体或 Mapper 缺失。
- [ ] **Step 5: 实现映射并生成管理员密码**
  - 实体注解、`MetaObjectHandler`、五个 Mapper。
  - 用 `BCryptPasswordEncoder` 生成 `admin123` 的哈希，替换 SQL 中的占位值。
  - 运行测试至通过。
- [ ] **Step 6: 提交**
  - `feat: add schema and MyBatis-Plus entities`

**验收：** 五张表与索引存在；Mapper 增查可用；时间字段自动填充；admin 可登录（Task 1.3 验证）。

**面试素材：** 唯一索引如何兜底幂等；订单表为什么冗余商品名快照。

---

## Task 1.3 注册、登录与 JWT 鉴权（约 4–5 小时）

**Files:**

- Create: `util/JwtUtil.java`、`context/UserContext.java`
- Create: `interceptor/JwtInterceptor.java`、`interceptor/AdminInterceptor.java`、`config/WebConfig.java`、`config/PasswordConfig.java`
- Create: `dto/RegisterRequest.java`、`LoginRequest.java`、`LoginResponse.java`、`UserVO.java`
- Create: `service/AuthService.java`、`service/impl/AuthServiceImpl.java`、`controller/AuthController.java`
- Test: `AuthIntegrationTest.java`

**Interfaces:**

- `AuthService.register(RegisterRequest) : Long`
- `AuthService.login(LoginRequest) : LoginResponse`（token、userId、username、nickname、role）
- `AuthService.logout(Long userId) : void`
- `AuthService.me(Long userId) : UserVO`
- `JwtUtil.generate(Long userId, Integer role) : String`；`JwtUtil.parse(String token) : Claims`
- Redis：`auth:token:{userId}` = jti，TTL 2 小时
- 放行路径：`/api/auth/**`、`/api/payment/notify`、`/api/payment/return`、`GET /api/seckill/activities/**`；其余需登录；`/api/admin/**` 需 role=1
- 错误码：用户名已存在 1004、用户名或密码错误 1005、未登录 1002、无权限 1003

- [ ] **Step 1: 写失败测试（MockMvc）**
  - 注册成功 code=0。
  - 重复用户名 code=1004。
  - 并发注册：2 个线程同时注册同一用户名，恰好一个成功、另一个 1004。
  - 密码错误 code=1005。
  - 登录成功 token 非空。
  - 带 token 访问 `/api/auth/me` 返回用户名。
  - 登出后 `/api/auth/me` 返回 1002。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现认证**
  - BCrypt 编码、JWT 生成/解析、Redis 白名单、拦截器、四个接口。
  - DTO 使用 Jakarta Validation 做非空、长度、格式校验。
  - `UserContext` 用 ThreadLocal 保存 userId 与 role，请求结束清理。
  - 运行测试至通过。
- [ ] **Step 4: 手动验证**
  - 重启后端后旧 token 仍有效（Redis 未清）；登出后立即失效。
  - 用 admin 账号登录，确认 role=1。
- [ ] **Step 5: 提交**
  - `feat: add JWT authentication`

**验收：** 注册/登录/登出/me 全通；token 2 小时过期；未登录访问受保护接口返回 1002。

**面试素材：** JWT 为什么还要 Redis 白名单；为什么不直接用 Spring Security；无感登出如何实现。

---

## Task 1.4 商品管理（后端 + 管理端页面）（约 4–5 小时）

**Files:**

- Create: `dto/PageQuery.java`、`PageResult.java`、`ProductSaveRequest.java`、`ProductVO.java`
- Create: `service/ProductService.java`、`service/impl/ProductServiceImpl.java`、`controller/AdminProductController.java`
- Create: 前端 `src/api/product.ts`、`src/layouts/AdminLayout.vue`、`src/views/admin/Login.vue`、`src/views/admin/ProductList.vue`
- Modify: 前端路由、Axios 实例
- Test: `AdminProductIntegrationTest.java`

**Interfaces:**

- `ProductService.page(PageQuery query, String keyword) : PageResult<ProductVO>`
- `ProductService.create(ProductSaveRequest req) : Long`
- `ProductService.update(Long id, ProductSaveRequest req) : void`
- `ProductService.delete(Long id) : void`
- 管理端接口：`GET/POST/PUT/DELETE /api/admin/products...`
- `PageResult<T>` 字段：`list`、`total`、`page`、`size`

- [ ] **Step 1: 写失败测试**
  - 新增商品后在分页中出现。
  - 修改后字段更新；删除后列表不含。
  - 普通用户 token 访问管理端返回 1003。
  - `size=1000` 时实际 size 为 100；`page=0` 时按 1 处理。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现后端**
  - 分页参数归一化、Service、Controller、管理员拦截器。
  - 运行测试至通过。
- [ ] **Step 4: 实现管理端页面**
  - 管理员登录、布局菜单、商品表格、新增/编辑弹窗、删除确认。
  - 手动完成一次增删改查。
- [ ] **Step 5: 提交**
  - `feat: add product management`

**验收：** 管理员可增删改查商品；普通用户访问管理端被拒绝；分页边界行为符合约定。

**面试素材：** MyBatis-Plus 分页插件；前后端分页约定；路由守卫与后端鉴权双保险。

---

## Task 1.5 活动管理与 Redis 预热（约 5–6 小时）

**Files:**

- Create: `dto/ActivitySaveRequest.java`、`ActivityVO.java`
- Create: `service/ActivityService.java`、`service/impl/ActivityServiceImpl.java`
- Create: `service/ActivityCacheService.java`、`service/impl/ActivityCacheServiceImpl.java`
- Create: `config/RedissonConfig.java`
- Create: `controller/AdminActivityController.java`
- Create: 前端 `src/api/activity.ts`、`src/views/admin/ActivityList.vue`
- Test: `AdminActivityIntegrationTest.java`、`ActivityCacheServiceTest.java`

**Interfaces:**

- `ActivityService.create(ActivitySaveRequest) : Long`
- `ActivityService.update(Long id, ActivitySaveRequest) : void`
- `ActivityService.publish(Long activityId) : void`
- `ActivityService.offline(Long activityId) : void`
- `ActivityService.page(PageQuery query, Long productId, Integer status) : PageResult<ActivityVO>`
- `ActivityCacheService.preheat(SeckillActivity activity) : void`
- `ActivityCacheService.clear(Long activityId) : void`
- Redis 键：`seckill:activity:{id}` Hash、`seckill:stock:{id}` String、`seckill:bought:{id}` Set；TTL 到活动结束后 1 小时
- 活动 Hash 字段：`productId`、`productName`、`imageUrl`、`seckillPrice`、`startTime`、`endTime`（epoch 毫秒）、`status`
- 分布式锁：`lock:activity:{activityId}`，发布/下架时 `tryLock(0, 5, TimeUnit.SECONDS)`；获取失败返回 2003
- 错误码：活动时间非法 2004、库存非法 2005、活动状态不允许 2003

- [ ] **Step 1: 写失败测试**
  - 结束时间早于开始时间 → 2004。
  - 库存 ≤ 0 → 2005。
  - 发布后三个 Redis 键存在，库存等于活动库存，Set 为空。
  - 下架后三个键删除。
  - 发布时 `ActivityCacheService` 抛异常 → 接口失败，DB 状态仍为草稿。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现活动 CRUD 与预热**
  - 创建/编辑仅限草稿；发布校验商品存在且上架。
  - 发布与预热放在同一事务语义里：先改状态，预热失败则抛异常回滚。
  - 发布/下架用 Redisson 锁 `lock:activity:{activityId}` 包住，防止重复发布。
  - 运行测试至通过。
- [ ] **Step 4: 并发发布测试**
  - 两个线程同时发布同一活动：只有一个成功，另一个返回 2003；活动状态只变一次。
- [ ] **Step 5: 管理端页面**
  - 活动列表、创建/编辑、发布、下架。
  - 用 `redis-cli` 确认键值与 TTL。
- [ ] **Step 6: 提交**
  - `feat: add activity management and Redis preheat`

**验收：** 发布即预热、下架即清理；非法库存/时间被拒绝；Redis 故障时不会出现“DB 已发布但无库存”。

**面试素材：** 为什么预热；事务与缓存操作的顺序；TTL 为什么设到结束后 1 小时；Redisson 锁如何防止重复发布。

---

## Task 1.6 用户端活动列表与详情（约 4–5 小时）

**Files:**

- Create: `controller/SeckillController.java`（列表与详情）
- Create: `dto/ActivityDetailVO.java`
- Modify: `ActivityService` 增加 `listOnline()`、`detail(Long)`
- Create: 前端 `src/views/Home.vue`、`src/views/SeckillDetail.vue`、`src/components/Countdown.vue`、`src/api/seckill.ts`
- Test: `SeckillActivityQueryTest.java`

**Interfaces:**

- `GET /api/seckill/activities` → `List<ActivityVO>`，只返回已发布且未结束
- `GET /api/seckill/activities/{id}` → `ActivityDetailVO`
- `ActivityDetailVO` 字段：活动信息、`serverTime`、`redisStock`、`derivedStatus`
- `derivedStatus`：0 未开始、1 进行中、2 已结束（按服务器时间实时计算）

- [ ] **Step 1: 写失败测试**
  - 列表不含草稿/已结束。
  - 详情草稿 → 2002。
  - 详情返回 `serverTime` 非空。
  - `redisStock` 与 Redis 一致。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现查询与实时状态计算；运行测试至通过。**
- [ ] **Step 4: 前端页面**
  - 首页活动卡片、详情页、倒计时组件。
  - 倒计时用 `serverTime` 校准本机时间；开始时刻按钮从“未开始”切换为“立即秒杀”。
- [ ] **Step 5: 提交**
  - `feat: add user-facing activity pages`

**验收：** 用户可浏览活动、看到实时库存与倒计时；状态随时间正确变化。

**面试素材：** 为什么用服务器时间校准；详情页如何读缓存库存而不打 DB。

---

## Task 1.7 第 1 周验收与复盘（约 1–2 小时）

- [ ] **Step 1: 完整演示**
  - 管理员登录 → 新建商品 → 新建活动 → 发布 → 用户注册/登录 → 活动列表 → 详情倒计时。
- [ ] **Step 2: 检查 Redis**
  - 活动 Hash、库存 String、已购 Set 与 TTL 全部正确。
- [ ] **Step 3: 跑全部后端测试**
  - `mvn test`，确认全绿。
- [ ] **Step 4: 更新进度**
  - README 写“当前进度：第 1 周完成”；打 tag `week-1`。
- [ ] **Step 5: 写 3 行复盘**
  - 学会了什么 / 卡在哪里 / 下周注意什么。

---

## 本周验收清单

- [ ] 三个中间件可通过 `docker compose up -d` 一键启动。
- [ ] 注册、登录、登出、me 全通；管理员可登录。
- [ ] 管理端商品增删改查可用；普通用户访问管理端被拒。
- [ ] 活动发布后 Redis 三个键存在，下架后清理。
- [ ] 用户端列表、详情、倒计时可用，状态随时间变化。
- [ ] 后端测试全绿，代码已提交，tag `week-1` 已打。

## 卡住时

- 先看 `docker compose ps`、后端日志、浏览器 Network 三处。
- Redis 键不符：用 `redis-cli --scan --pattern 'seckill:*'` 和 `ttl` 对照设计文档 §9。
- 越权问题：确认拦截器路径匹配顺序，管理端拦截是否真的注册到了 `/api/admin/**`。
- 超过 30 分钟无进展，带上现象和已尝试动作来找我。

## 成就标记

- [ ] 周五演示通过，给自己留一张截图（首页 + 管理端活动页），后面 README 和简历都能用。
