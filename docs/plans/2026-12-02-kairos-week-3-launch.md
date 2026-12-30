# Kairos 第 3 周开发计划：完善与上线

> 2026-12-17 调整：聚焦 MVP 上线，移除支付宝回调/备案等与模拟支付无关的内容；接口规范、创建文件清单与集成测试 JSON 数据合并进每周任务。

**Goal:** 补齐页面，部署到一台服务器，公网可访问，全流程验收通过。

**Spec:** [2026-12-02-kairos-design.md](../design/2026-12-02-kairos-design.md)（重点 §12–§15）

## Global Constraints

- 统一响应 `{ "code": 0, "message": "ok", "data": ... }`；分页 `{ "list", "total", "page", "size" }`。
- 管理端接口需 `role=1`；用户端订单/支付接口只能操作自己的数据。
- 所有密码、密钥通过环境变量/服务器本地配置注入，不进 Git；上线前修改默认管理员密码。

## Review Focus（本周）

1. 普通用户访问管理端接口 → 1003。
2. 用户查询/支付他人订单 → 4001。
3. 线上环境关闭 Swagger、默认管理员密码已修改。
4. 前端刷新任意路由不 404（Nginx SPA fallback）。

## 本周完成标志

公网访问首页、登录、抢购、模拟支付、订单页、管理端均正常；全流程验收通过。

---

## Task 3.1 管理端活动与订单页面（约 4–5 小时）

**Files:**
- Create: `module/order/controller/AdminOrderController.java`
- Create: `module/order/vo/OrderVO.java`（如 Task 2 未建）
- Create: `module/order/service/OrderService` 增加 `pageForAdmin(...)`
- Create: 前端 `src/modules/order/api.ts`、`src/modules/order/views/OrderList.vue`
- Create: 前端 `src/modules/activity/api.ts`（如 Task 1.5 已建则复用）、`src/modules/activity/views/ActivityList.vue`（如 Task 1.5 已建则完善）
- Modify: 前端管理端路由与菜单
- Test: `AdminOrderControllerTest.java`

**Interfaces:**
- `GET /api/admin/orders?userId=&activityId=&status=&page=&size=` → `PageResult<OrderVO>`
- `OrderVO` 字段：`orderNo`、`userId`、`username`、`activityId`、`productName`、`amount`、`status`、`createTime`、`payTime`
- 管理端路由守卫校验 `role=1`

**接口规范：**

| 方法 | 路径 | 参数 | 成功 data |
|------|------|------|-----------|
| GET | `/api/admin/orders` | `userId`、`activityId`、`status`（均可选）、`page`、`size` | `PageResult<OrderVO>` |
| GET | `/api/admin/activities` | 同 Task 1.5 | `PageResult<ActivityVO>` |

**接口 JSON 示例：**

```json
// GET /api/admin/orders?status=0&page=1&size=10 响应
{
  "code": 0, "message": "ok",
  "data": {
    "list": [{
      "orderNo": "20261220100000123456789", "userId": 2, "username": "alice",
      "activityId": 10, "productName": "机械键盘", "amount": 99.00,
      "status": 0, "createTime": "2026-12-20 10:00:01", "payTime": null
    }],
    "total": 1, "page": 1, "size": 10
  }
}
```

**集成测试数据：**
- 准备 3 条订单：用户 A 待支付、用户 A 已支付、用户 B 已关闭。
- 按 `status=0` 查询只返回第 1 条；按 `userId=2` 返回 2 条；无条件返回 3 条。
- 普通用户 token 调用 → 1003；未登录 → 1002。
- `page=0&size=1000` → 按 `page=1&size=100` 处理。

- [ ] **Step 1: 写失败测试**
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现后端查询接口；运行测试至通过**
- [ ] **Step 4: 前端页面**（活动列表/创建/编辑/发布/下架；订单多条件查询分页；菜单与路由守卫）
- [ ] **Step 5: 手动验收**
- [ ] **Step 6: 提交** `feat: add admin order list and activity pages`

**验收：** 管理员能管理活动、按条件查看订单；普通用户无法访问管理端页面和接口。

---

## Task 3.2 用户订单页与支付（约 4–5 小时）

**Files:**
- Create: `module/order/controller/OrderController.java`（列表、详情）
- Modify: `module/order/service/OrderService` 增加 `pageByUser(Long userId, Integer status, PageQuery query)`、`detail(Long userId, String orderNo)`
- Create: 前端 `src/modules/order/views/Orders.vue`、`src/modules/order/views/OrderDetail.vue`、`src/modules/order/api.ts`
- Modify: 前端路由
- Test: `UserOrderTest.java`

**Interfaces:**
- `GET /api/orders?status=&page=&size=` → `PageResult<OrderVO>`（只返回当前用户）
- `GET /api/orders/{orderNo}` → `OrderVO`；他人订单返回 4001
- 支付调用 Task 2.5 的 `POST /api/payment/{orderNo}/pay`
- （可选）`POST /api/orders/{orderNo}/cancel`：待支付才可取消，取消后回补库存，保留已购集合

**接口规范（需登录）：**

| 方法 | 路径 | 参数 | 成功 data |
|------|------|------|-----------|
| GET | `/api/orders` | `status`（可选）、`page`、`size` | `PageResult<OrderVO>` |
| GET | `/api/orders/{orderNo}` | — | `OrderVO` |
| POST | `/api/payment/{orderNo}/pay` | — | `null` |

**接口 JSON 示例：**

```json
// GET /api/orders?status=0&page=1&size=10 响应
{
  "code": 0, "message": "ok",
  "data": {
    "list": [{
      "orderNo": "20261220100000123456789", "userId": 2, "username": "alice",
      "activityId": 10, "productName": "机械键盘", "amount": 99.00,
      "status": 0, "createTime": "2026-12-20 10:00:01", "payTime": null
    }],
    "total": 1, "page": 1, "size": 10
  }
}

// GET /api/orders/20261220100000123456789 响应（已支付）
{
  "code": 0, "message": "ok",
  "data": {
    "orderNo": "20261220100000123456789", "userId": 2, "username": "alice",
    "activityId": 10, "productName": "机械键盘", "amount": 99.00,
    "status": 1, "createTime": "2026-12-20 10:00:01", "payTime": "2026-12-20 10:01:30"
  }
}

// 他人订单
{ "code": 4001, "message": "订单不存在", "data": null }
```

**集成测试数据：**
- 用户 A 有 2 条订单（待支付、已支付），用户 B 有 1 条订单。
- 用户 A 查列表只看到自己的 2 条；`status=1` 只看到 1 条。
- 用户 A 查用户 B 的订单 → 4001。
- 用户 A 对用户 B 的订单调用支付 → 4001。

- [ ] **Step 1: 写失败测试**
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现订单查询接口；运行测试至通过**
- [ ] **Step 4: 前端页面**（我的订单分页、状态筛选、去支付按钮；订单详情、模拟支付按钮、支付后刷新状态、提示清晰）
- [ ] **Step 5: 提交** `feat: add user order pages`

**验收：** 用户能查看自己的订单并完成模拟支付；不能看到或操作他人订单。

---

## Task 3.3 全链路回归（含方案二库存对账）

- [ ] 商品列表区分 availableStock 与活动 stock。草稿只显示计划数量，发布前提示将预占的件数，后端结果为准。2007 时保留草稿并刷新可用量，2006 提示先上架商品。
- [ ] 旧表单修改商品名称不会覆盖预占结果；同一调库存请求双击只生效一次。发布、下架和到期后分别刷新商品和活动列表。
- [ ] 用同商品 100 件并发发布 80 和 60，验证只有一场成功。另测预热断连、恢复后重试和旧批次清理，确认既不多扣也不覆盖真实剩余库存。
- [ ] 按设计 §7.1 的 100 件示例演示结算与关单两种顺序。重复关单、迟到消息和清理重试后，可用 50、活动余量 0、已支付 50，无重新出现的库存键。
- [ ] 保存对账记录：商品 ID、活动 ID、订单号、请求号、期初及净调入、可用量、已发布余量、待支付与已支付件数、差额。Redis 单列核对在途预扣和待补偿，不能再计入总量。


**Files:**
- Modify: 回归中发现问题的相关文件（先说明问题与方案再改）
- Test: 补齐缺失测试

**回归清单：**
- [ ] 按设计文档 §15 验收标准逐项手动验证
- [ ] 新注册用户 → 浏览活动 → 抢购 → 轮询 → 订单页 → 模拟支付 → 已支付
- [ ] 抢购后不支付 → 等超时（联调时可临时把 `seckill.order.timeout-seconds` 调小）→ 订单已关闭 → 库存回补 → 再抢提示 3004
- [ ] 售罄、未开始、已结束、重复点击提示正确
- [ ] `mvn verify`、`npm run type-check`、`npm run build` 全部通过
- [ ] 提交并勾选进度

---

## Task 3.4 部署到服务器（约 6–8 小时）

- [ ] 上线前在旧库副本演练 Task 1.4a 增量迁移和恢复。暂停写入、核对在途消息、备份、迁移并盘点。差额为 0 后再启动新版与结算任务。失败时保持停写，恢复匹配的应用与数据快照，核对成功再放流。

**Files:**
- Create: `deploy/docker-compose.prod.yml`（MySQL、Redis、RabbitMQ）
- Create: `deploy/nginx/kairos.conf`
- Create: `deploy/systemd/kairos.service`
- Create: `deploy/README.md`（部署步骤与回滚）
- Create: `deploy/.env.example`（占位值，不含真实密钥）

**部署配置规范：**
- 服务器：1 台云服务器（2 核 4G 即可），安全组只开放 22、80（可选 443）。
- 中间件：Docker Compose 启动 MySQL 8、Redis 7、RabbitMQ 3-management，数据卷持久化，端口不对公网开放。
- 后端：`mvn package` 得到 `kairos-server.jar`，systemd 托管，`java -jar kairos-server.jar --spring.profiles.active=prod`，监听 127.0.0.1:8080。
- 前端：`npm run build` 产物上传到 Nginx 静态目录。
- Nginx：静态资源 + `/api` 反代到 `127.0.0.1:8080` + SPA fallback 到 `index.html`；透传 `X-Forwarded-For`。

**Nginx 关键配置示例：**

```nginx
server {
    listen 80;
    server_name _;

    root /var/www/kairos;
    index index.html;

    location / {
        try_files $uri $uri/ /index.html;
    }

    location /api/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    }
}
```

**systemd 服务示例：**

```ini
[Unit]
Description=Kairos Server
After=network.target

[Service]
WorkingDirectory=/opt/kairos
EnvironmentFile=/opt/kairos/.env
ExecStart=/usr/bin/java -jar /opt/kairos/kairos-server.jar --spring.profiles.active=prod
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

**上线前检查数据：**
- 服务器 `.env` 中 `MYSQL_PASSWORD`、`REDIS_PASSWORD`、`RABBITMQ_PASSWORD`、`JWT_SECRET` 均为新生成的值。
- 默认管理员 `admin/123456` 已用 BCrypt 新哈希替换。
- prod 配置关闭 Swagger。
- 本地 `.env` 与 `deploy/.env.example` 均未提交真实密钥。

- [ ] **Step 1: 服务器初始化**（安装 Docker、JDK 21 LTS、Nginx；拉取代码或上传产物）
- [ ] **Step 2: 启动中间件，依[部署指南](../guides/deployment.md)建立无重置语句、无开发种子的生产库**
- [ ] **Step 3: 部署后端 jar + systemd，`systemctl enable --now kairos`**
- [ ] **Step 4: 部署前端产物 + Nginx 配置，`nginx -t && systemctl reload nginx`**
- [ ] **Step 5: 公网访问 `http://<服务器IP>/api/health` 返回 code=0**
- [ ] **Step 6: 提交** `chore: add production deployment config`（只提交模板与占位值）

**验收：** 公网能打开前端页面并完成登录；后端重启后自动拉起。

---

## Task 3.5 上线验收

- [ ] 公网访问首页、登录、抢购、支付、订单页均正常
- [ ] 管理端发布活动、查看订单正常，跨活动不透支，结算与关单对账差额为 0
- [ ] 重复支付、已关闭订单支付、售罄等异常提示正确
- [ ] 刷新 `/orders` 等前端路由不 404
- [ ] 服务器重启后服务自动恢复（systemd enabled）

---

## Task 3.6 README 与复盘

- [ ] 更新 README：开发状态、接口进度、启动步骤、部署说明
- [ ] 写 3 行复盘：学会了什么、卡在哪里、下一步想扩展什么
- [ ] 提交 `docs: complete README and deployment notes`

---

## 卡住时

- 秒杀返回异常：先看活动及库存键与 TTL，首次抢购前允许已购集合不存在，再查应用日志中的 `requestId`。
- 订单没生成：确认 MQ 队列有没有积压、消费者有没有报错、`request_id` 是否重复。
- 支付失败：确认订单状态（待支付/已关闭）、是否本人订单。
- 库存不一致：先按 §7.1 核对 MySQL，再查在途 MQ 与 Redis 补偿记录，禁止直接重置活动库存。
- 公网打不开：检查安全组 80 端口、Nginx 配置 `nginx -t`、后端是否监听 127.0.0.1:8080。
- 超过 30 分钟无进展，带上现象和已尝试动作来找 AI。
