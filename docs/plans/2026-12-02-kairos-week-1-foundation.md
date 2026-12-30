# Kairos 第 1 周开发计划：地基与基础功能

> 2026-12-17 调整：聚焦 MVP；接口规范、创建文件清单与集成测试 JSON 数据合并进每周任务；Task 1.1–1.4 已完成。

**Goal:** 搭好前后端工程与本地中间件，完成建表、注册登录、商品与活动管理、活动发布预热、用户端活动列表与详情倒计时。

**Spec:** [2026-12-02-kairos-design.md](../design/2026-12-02-kairos-design.md)（重点 §4、§7–§9、§11–§13）

## Global Constraints

- 包名 `com.kairos`；数据库 `kairos_db`；Spring Boot 3.5.16；前端 TypeScript + Vite。
- JWT 2 小时；分页 page 1 / size 10 / 最大 100；限流参数走配置。
- 业务域标识保留 `seckill`：表 `t_seckill_*`、Redis 前缀 `seckill:`、接口 `/api/seckill/*`。
- 密钥、数据库密码、Redis 密码只放环境变量或本地配置，禁止提交 Git。
- 提交用 Conventional Commits；后端核心逻辑测试先行；前端手动验收。
- 统一响应：`{ "code": 0, "message": "ok", "data": ... }`；分页数据：`{ "list": [], "total": 0, "page": 1, "size": 10 }`。

## Review Focus（本周）

1. 未登录或普通用户访问管理端 → 返回 1002 / 1003，不能越权。
2. 发布活动时库存 ≤ 0 或结束时间不晚于开始时间或当前时间 → 拒绝，且不写 Redis。
3. 分页参数越界（page=0、size=1000）→ 按约定归一化，不报错。
4. 提交前 Redis 预热失败 → 草稿和商品可用量均不变。提交后启用失败 → 暂停抢购，重试启用，禁止再扣商品。

## 本周完成标志

管理员登录后台新建商品、新建活动、发布活动；普通用户注册登录后在首页看到活动卡片，进入详情页看到实时库存与倒计时；`redis-cli` 中能看到 `seckill:activity:{id}`、`seckill:stock:{id}` 且 TTL 正确。已购集合在首次抢购时创建。

---

## Task 1.1 工程骨架与本地中间件（已完成）

**Files:**
- Create: `pom.xml`、`application.yml` / `application-dev.yml` / `application-prod.yml`、`KairosApplication.java`
- Create: `common/result/Result.java`、`ResultCode.java`、`BusinessException.java`、`GlobalExceptionHandler.java`
- Create: `docker-compose.yml`、`.env.example`、`deploy/mysql/init/01-schema.sql`
- Create: 前端 `package.json`、`vite.config.ts`、`src/main.ts`、`src/utils/request.ts`

**验收：** `GET /api/health` 返回 `{"code":0,"message":"ok","data":"UP"}`。

---

## Task 1.2 数据库表与实体映射（已完成）

**Files:**
- Create: `module/user/entity/User.java`、`Product.java`、`SeckillActivity.java`、`SeckillOrder.java`、`PaymentRecord.java`
- Create: `module/*/mapper/*Mapper.java`、`config/MybatisPlusConfig.java`、`config/MetaObjectHandlerConfig.java`

**Interfaces:**
- 五张表字段与索引以 `deploy/mysql/init/01-schema.sql` 为准（见设计文档 §7）。
- `PageQuery`：`page`（默认 1，<1 按 1）、`size`（默认 10，>100 按 100）。
- `PageResult<T>`：`list`、`total`、`page`、`size`。

---

## Task 1.3 注册、登录与 JWT 鉴权（已完成）

**Files:**
- Create: `module/auth/controller/AuthController.java`、`module/auth/service/AuthService.java`、`module/auth/service/impl/AuthServiceImpl.java`
- Create: `module/auth/dto/RegisterRequest.java`、`LoginRequest.java`、`LoginResponse.java`、`UserVO.java`
- Create: `interceptor/JwtInterceptor.java`、`AdminInterceptor.java`、`common/context/UserContext.java`、`common/util/JwtUtil.java`
- Create: `config/WebConfig.java`、`config/PasswordConfig.java`
- Test: `AuthIT.java`、`LoginIT.java`、`LogoutIT.java`、`AuthMeIT.java`、`AdminInterceptorTest.java`

**Interfaces:**

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/auth/register` | 注册（用户名唯一，BCrypt） |
| POST | `/api/auth/login` | 登录，返回 token + 用户信息，写 Redis 白名单 |
| POST | `/api/auth/logout` | 登出，删除白名单 |
| GET | `/api/auth/me` | 当前用户信息 |

- Redis：`auth:token:{userId}`，TTL 2 小时；请求头 `Authorization: Bearer <token>`。
- 错误码：1001 参数错误、1002 未登录、1003 无权限、1004 用户名已存在、1005 用户名或密码错误。

**接口 JSON 示例：**

```json
// POST /api/auth/login 请求
{ "username": "alice", "password": "123456" }

// 响应
{
  "code": 0,
  "message": "ok",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9....",
    "user": { "id": 2, "username": "alice", "nickname": "Alice", "role": 0 }
  }
}
```

**验收：** 注册/登录/登出/me 全通；token 2 小时过期；未登录访问受保护接口返回 1002。

---

## Task 1.4 商品管理（已完成）

> 2026-12-17：管理端商品管理页（列表/搜索/新增/编辑/删除）、后台布局与占位菜单已完成。

**Files:**
- Create: `module/product/dto/ProductSaveRequest.java`、`ProductVO.java`
- Create: `module/product/service/ProductService.java`、`module/product/service/impl/ProductServiceImpl.java`
- Create: `module/product/controller/AdminProductController.java`
- Create: 前端 `src/modules/product/api.ts`、`src/layouts/AdminLayout.vue`、`src/modules/auth/views/Login.vue`、`src/modules/product/views/ProductList.vue`
- Modify: 前端路由、Axios 实例
- Test: `ProductServiceIT.java`、`AdminProductControllerTest.java`

**Interfaces:**

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/admin/products?page=&size=&keyword=` | 分页查询 |
| POST | `/api/admin/products` | 新增，返回商品 ID |
| PUT | `/api/admin/products/{id}` | 修改 |
| DELETE | `/api/admin/products/{id}` | 删除 |

**接口 JSON 示例：**

```json
// POST /api/admin/products 请求
{
  "name": "机械键盘",
  "subtitle": "87 键热插拔",
  "imageUrl": "https://example.com/keyboard.jpg",
  "description": "示例商品",
  "originalPrice": 399.00,
  "availableStock": 100,
  "status": 1
}

// GET /api/admin/products?page=1&size=10 响应
{
  "code": 0, "message": "ok",
  "data": {
    "list": [
      { "id": 1, "name": "机械键盘", "subtitle": "87 键热插拔",
        "imageUrl": "https://example.com/keyboard.jpg", "originalPrice": 399.00, "availableStock": 100, "status": 1 }
    ],
    "total": 1, "page": 1, "size": 10
  }
}
```

**验收：** 管理员可增删改查商品；普通用户访问管理端返回 1003；`size=1000` 实际按 100，`page=0` 按 1。

---

## Task 1.4a 商品可用库存（新增，先于发布）

Task 1.4 已完成基础 CRUD。商品可用库存扩展进行中。

- [ ] 先写测试。新增商品 0 件合法，负数或小数返回 1001。商品为 0 时允许保存正库存草稿，发布返回 2007。普通编辑不得覆盖其他请求刚扣除的库存。
- [x] 数据层已更新建表脚本和旧库增量迁移，增加 t_product.available_stock（INT、非空、默认 0、非负约束）。先备份，禁止用含 DROP 的初始化脚本升级旧库。
- [ ] 迁移前暂停库存写入，盘点每个商品的可分配量，核对已发布活动余量和待支付订单，历史终态核对是否已归还。未核清的商品保持不可发布。不要把草稿算作已预占，也不要对已扣过的活动再扣一次。记录迁移批次及前后对账，失败恢复备份。
- [x] 后端已接入商品可用库存，新增请求必填 availableStock，分页返回当前值。
- [ ] 编辑拆分请求或白名单更新。关联活动的商品禁止物理删除，已发布期间禁止直接下架商品，先下架相关活动。
- [ ] 建议单独调库存：POST /api/admin/products/{id}/stock-adjustments，传 requestId、整数 delta 和 reason。记录操作人与变更前后数量，唯一请求号和增减在同一事务，重复请求不得重复入账。扣减后不足 0 返回 2007。Service 返回 void，Controller 返回 `Result<Void>`。
- [ ] 前端：扩展商品模块的 api.ts、types.ts 与 ProductList.vue，新增时输入可用量，列表展示，普通编辑只读，调整时显示原因和变化量。测试预占后提交旧编辑表单不会重置库存。

## Task 1.5 活动管理与 Redis 预热（含方案二预占与结算）

**Files:**
- Create: `module/activity/dto/ActivitySaveRequest.java`、`ActivityVO.java`
- Create: `module/activity/service/ActivityService.java`、`module/activity/service/impl/ActivityServiceImpl.java`
- Create: `module/activity/service/ActivityCacheService.java`、`module/activity/service/impl/ActivityCacheServiceImpl.java`
- Create: `config/RedissonConfig.java`，增加 Redisson 依赖、到期扫描任务和下架共用的库存结算服务。
- Create: `module/activity/controller/AdminActivityController.java`
- Create: 前端 `src/modules/activity/api.ts`、`src/modules/activity/views/ActivityList.vue`
- Modify: `ResultCode.java`（如缺 2002–2005 错误码）
- Test: `AdminActivityControllerTest.java`、`ActivityUpdateIT.java`、`ActivityPublishIT.java`

**Service 方法签名**

- `ActivityService.page(PageQuery query, Long productId, Integer status) : PageResult<ActivityVO>`
- `ActivityService.create(ActivitySaveRequest req) : Long`
- `ActivityService.update(Long id, ActivitySaveRequest req) : void`
- `ActivityService.publish(Long activityId) : void`
- `ActivityService.offline(Long activityId) : void`
- `ActivityCacheService.preheat(SeckillActivity activity, Product product, String publishBatch) : void`
- `ActivityCacheService.getPublishBatch(Long activityId) : String`
- `ActivityCacheService.setEnabled(Long activityId, String publishBatch) : boolean`
- `ActivityCacheService.clear(Long activityId) : void`
- Redis 键：`seckill:activity:{id}` Hash、`seckill:stock:{id}` String、`seckill:bought:{id}` Set；TTL 到活动结束后 1 小时
- 活动 Hash 字段：`productId`、`productName`、`imageUrl`、`seckillPrice`、`startTime`、`endTime`（epoch 毫秒）、`status`，增加发布批次与是否启用标记，提交前不可抢
- 分布式锁：`lockKey:activity:{activityId}`，发布/下架时 `tryLock(0, TimeUnit.SECONDS)`；获取失败返回 2003
- 错误码：2001 商品不存在、2002 活动不存在、2003 活动状态不允许、2004 活动时间非法、2005 活动库存非法、2006 商品已下架、2007 商品可用库存不足（新增）。

**接口规范（管理端，需 `role=1`）：**

> 2026-12-19 补充：Service 返回业务数据，Controller 用 `Result.ok(data)` 封装成功响应。Service 返回 `void` 时，Controller 调用 `Result.ok()`，响应中的 `data` 为 `null`。下表列出接口约定，最后一列仅表示响应体中的 `data`。

| 方法 | 路径 | 请求体 / 参数 | Service 返回类型 | Controller 返回类型 | 成功响应的 `data` |
|------|------|---------------|------------------|---------------------|-------------------|
| GET | `/api/admin/activities` | `page`、`size`、`productId`（可选）、`status`（可选） | `PageResult<ActivityVO>` | `Result<PageResult<ActivityVO>>` | `PageResult<ActivityVO>` |
| POST | `/api/admin/activities` | `ActivitySaveRequest` | `Long` | `Result<Long>` | `Long` 活动 ID |
| PUT | `/api/admin/activities/{id}` | `ActivitySaveRequest` | `void` | `Result<Void>` | `null` |
| POST | `/api/admin/activities/{id}/publish` | 无 | `void` | `Result<Void>` | `null` |
| POST | `/api/admin/activities/{id}/offline` | 无 | `void` | `Result<Void>` | `null` |

`ActivitySaveRequest`：`productId`（必填）、`seckillPrice`（>0）、`stock`（≥1）、`startTime`、`endTime`（格式 `yyyy-MM-dd HH:mm:ss`，结束必须晚于开始）。
`ActivityVO`：`id`、`productId`、`productName`、`imageUrl`、`seckillPrice`、`stock`、`initialStock`、`startTime`、`endTime`、`status`、`createTime`。

**接口 JSON 示例：**

```json
// POST /api/admin/activities 请求
{
  "productId": 1,
  "seckillPrice": 99.00,
  "stock": 100,
  "startTime": "2026-12-20 10:00:00",
  "endTime": "2026-12-20 12:00:00"
}
// 响应
{ "code": 0, "message": "ok", "data": 10 }

// 商品可用量不足时，活动保持草稿，无预热数据
{ "code": 2007, "message": "商品可用库存不足", "data": null }

// POST /api/admin/activities/10/publish 响应
{ "code": 0, "message": "ok", "data": null }

// 非法时间（结束早于开始）响应
{ "code": 2004, "message": "活动时间非法", "data": null }
// 库存为 0 响应
{ "code": 2005, "message": "活动库存非法", "data": null }
// 重复发布 / 非草稿编辑响应
{ "code": 2003, "message": "活动状态不允许该操作", "data": null }

// GET /api/admin/activities?page=1&size=10&status=1 响应
{
  "code": 0, "message": "ok",
  "data": {
    "list": [{
      "id": 10, "productId": 1, "productName": "机械键盘",
      "imageUrl": "https://example.com/keyboard.jpg",
      "seckillPrice": 99.00, "stock": 100, "initialStock": 100,
      "startTime": "2026-12-20 10:00:00", "endTime": "2026-12-20 12:00:00", "status": 1
    }],
    "total": 1, "page": 1, "size": 10
  }
}
```

**集成测试数据（`ActivityPublishIT` 等用例的验收示例，部分待补充）：**

```java
// 管理员 token：先调 /api/auth/login（admin/123456）拿 token，放进 Authorization 头
// 测试先创建上架商品，可用量 100。示例 ID 换成实际返回值，时间用测试时钟或相对未来时间。
// 1) 创建活动 → 断言 code=0 且 data 非空
mockMvc.perform(post("/api/admin/activities")
        .header("Authorization", "Bearer " + adminToken)
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {"productId":1,"seckillPrice":99.00,"stock":100,
             "startTime":"2026-12-20 10:00:00","endTime":"2026-12-20 12:00:00"}
            """))
    .andExpect(jsonPath("$.code").value(0))
    .andExpect(jsonPath("$.data").isNumber());

// 2) 结束时间早于开始时间 → 2004
"{\"productId\":1,\"seckillPrice\":99.00,\"stock\":100,\"startTime\":\"2026-12-20 12:00:00\",\"endTime\":\"2026-12-20 10:00:00\"}"

// 3) 库存为 0 → 2005
"{\"productId\":1,\"seckillPrice\":99.00,\"stock\":0,\"startTime\":\"2026-12-20 10:00:00\",\"endTime\":\"2026-12-20 12:00:00\"}"

// 4) 普通用户 token 调用 → 1003
// 5) 发布后断言：GET seckill:stock:10 == "100"；EXISTS seckill:bought:10 == 0（尚无人抢购）；TTL > 0
// 6) 下架后断言：三个 Redis 键均不存在
// 7) 发布时 ActivityCacheService 抛 RuntimeException → code=9001，DB status 仍为 0（草稿），商品可用量不变，无可抢缓存
```

- [ ] **Step 1: 写失败测试**（上述 1–7）
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现活动 CRUD 与预热**
  - [x] 发布时生成批次号，预热写入同一批次，事务提交后核对批次并尝试启用缓存。
  - [x] Lua 原子校验发布批次并启用或清理缓存，提交后启用失败可重试。
  - [x] 编写 `clearIfBatchMatchesWithRetry()`，尚未接入发布流程。
  - [ ] 事务结果不明时先核对提交状态，仅在确认回滚后清理。清理遇到暂时性 Redis 异常时重试。
  - [x] 管理端活动分页查询，支持商品 ID 和状态筛选，批量查询关联商品，接口测试通过。
  - [x] 创建活动草稿，校验商品存在、时间与库存，写入初始库存并返回活动 ID。
  - [x] 实现 `PUT /api/admin/activities/{id}`，仅允许编辑草稿，更新时校验活动 ID 与草稿状态，同步初始库存和剩余库存。
  - [x] 全局捕获路径、查询参数类型转换异常和请求体解析异常，返回 1001。非草稿编辑仍返回 2003。
  - [x] 发布时校验商品存在且上架。
  - [x] 持活动锁进入事务，锁定草稿行，复查状态、时间和库存。按设计 §7.1 条件扣商品 available_stock，再将草稿改为已发布，两次更新均须恰好一行。
  - [ ] 补充并发编辑与预热旧值的回归验证。
  - [x] 预热未启用的活动 Hash 和库存 String，标记发布批次，TTL 到结束后 1 小时。预热失败抛异常回滚两表，按批次清残留。提交后启用，启用失败可重试。锁覆盖提交，数据库行锁和条件更新保护并发写入。
  - [x] 接入发布和下架 Controller，覆盖预热异常回滚、提交后启用重试与库存不足。
  - [x] 手动下架在事务内锁定状态 1 的活动，按 DB 余量归还商品、清零活动 stock、保留 initial_stock，改为 3，提交后清缓存。重复调用不再归还。
  - [ ] 每分钟扫描到期活动，与手动下架共用结算事务，到期改为 2。补充重试耗尽后的恢复任务。
  - [ ] 测试同商品 100 件并发发布 80 和 60，仅一场成功，另一场 2007。验证商品下架 2006、额度恰好用尽、预热中断、重复下架和定时任务竞争。
  - 发布/下架用 Redisson 锁 `lockKey:activity:{activityId}` 包住，防止重复发布。
  - 运行测试至通过。
- [ ] **Step 4: 并发发布测试**（两线程同时发布：只有一个成功，另一个返回 2003）
- [ ] **Step 5: 管理端页面**（活动列表、创建/编辑、发布、下架；用 `redis-cli` 确认键值与 TTL）
- [ ] **Step 6: 提交** `feat: add activity management and Redis preheat`

**验收：** 预占成功才可发布，预热失败不占货，未启用不能抢购，下架或到期仅归还一次。

---

## Task 1.6 用户端活动列表与详情（约 4–5 小时）

**Files:**
- Create: `module/seckill/controller/SeckillController.java`（列表与详情）
- Create: `module/activity/vo/ActivityDetailVO.java`
- Modify: `ActivityService` 增加 `listOnline()`、`detail(Long)`
- Create: 前端 `src/modules/seckill/views/Home.vue`、`src/modules/seckill/views/SeckillDetail.vue`、`src/components/Countdown.vue`、`src/modules/seckill/api.ts`
- Modify: 前端路由
- Test: `SeckillActivityQueryIT.java`

**Interfaces:**
- `ActivityService.listOnline() : List<ActivityVO>`：只返回已发布且未结束的活动
- `ActivityService.detail(Long id) : ActivityDetailVO`
- `ActivityDetailVO` 字段：活动信息 + `serverTime`（epoch 毫秒）+ `redisStock` + `derivedStatus`
- `derivedStatus`：0 未开始、1 进行中、2 已结束（按服务器时间实时计算，不依赖定时任务）

**接口规范（无需登录即可浏览）：**

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/seckill/activities` | 已发布且未结束的活动列表 |
| GET | `/api/seckill/activities/{id}` | 活动详情（含实时库存、服务器时间、派生状态） |

**接口 JSON 示例：**

```json
// GET /api/seckill/activities 响应
{
  "code": 0, "message": "ok",
  "data": [
    { "id": 10, "productId": 1, "productName": "机械键盘",
      "imageUrl": "https://example.com/keyboard.jpg",
      "seckillPrice": 99.00, "stock": 100,
      "startTime": "2026-12-20 10:00:00", "endTime": "2026-12-20 12:00:00", "status": 1 }
  ]
}

// GET /api/seckill/activities/10 响应
{
  "code": 0, "message": "ok",
  "data": {
    "id": 10, "productId": 1, "productName": "机械键盘",
    "subtitle": "87 键热插拔", "imageUrl": "https://example.com/keyboard.jpg",
    "description": "示例商品", "originalPrice": 399.00,
    "seckillPrice": 99.00, "redisStock": 100,
    "startTime": "2026-12-20 10:00:00", "endTime": "2026-12-20 12:00:00",
    "status": 1, "derivedStatus": 0, "serverTime": 1797732000000
  }
}

// 详情为草稿 / 不存在
{ "code": 2002, "message": "活动不存在", "data": null }
```

**集成测试数据（`SeckillActivityQueryIT`）：**
- 数据准备：草稿活动 1 个、已发布未开始 1 个、已发布进行中 1 个、已发布已结束 1 个。
- 断言：列表只含"未开始 + 进行中"（不含草稿和已结束）；详情草稿/不存在 → 2002；`serverTime` 非空且接近当前时间；`redisStock` 等于 Redis 中 `seckill:stock:{id}`；`derivedStatus` 与时间窗口一致（未开始 0 / 进行中 1 / 已结束 2）。

- [ ] **Step 1: 写失败测试**
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现查询与实时状态计算；运行测试至通过**
- [ ] **Step 4: 前端页面**（首页活动卡片、详情页、倒计时组件；倒计时用 `serverTime` 校准本机时间，开始时刻按钮从"未开始"切换为"立即秒杀"）
- [ ] **Step 5: 提交** `feat: add user-facing activity pages`

**验收：** 用户可浏览活动、看到实时库存与倒计时；状态随时间正确变化。

---

## Task 1.7 第 1 周验收与复盘

- [ ] **Step 1: 完整演示**：管理员登录 → 新建商品 → 新建活动 → 发布 → 用户注册/登录 → 活动列表 → 详情倒计时
- [ ] **Step 2: `mvn verify` 全绿**
- [ ] **Step 3: 提交并勾选 README 进度与本文档 checkbox**
- [ ] **Step 4: 写 3 行复盘**（学会了什么、卡在哪里、下周注意什么）

**本周验收清单：**
- [ ] 管理端接口未登录 1002、普通用户 1003
- [ ] 预占数量正确，发布后活动与库存键 TTL 正确，首次抢购前无已购集合
- [ ] 非法时间/库存返回 2004 / 2005，不写 Redis
- [ ] 用户端列表、详情、倒计时可用
