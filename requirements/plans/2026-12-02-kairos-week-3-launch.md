# Kairos 第 3 周开发计划：完善与上线

> 执行方式：本人按清单实现，AI 只做设计与评审。完成一项勾一项。

**Goal:** 补齐管理端订单与统计、用户订单页，完成全链路回归，部署到阿里云 ECS（域名 + HTTPS），并通过验收清单，产出 README 与简历素材。

**Architecture:** 单台 ECS 上 Docker 运行 MySQL / Redis / RabbitMQ；后端 jar 由 systemd 托管并只监听 127.0.0.1:8080；Nginx 提供前端静态资源、SPA 回退与 `/api` 反向代理，certbot 负责 HTTPS。

**Tech Stack:** 同前两周；新增 Nginx、certbot、systemd、JMeter（可选）。

**Spec:** [2026-12-02-kairos-design.md](../specs/2026-12-02-kairos-design.md)（重点 §13.3、§14、§15、§17、§19）

## Global Constraints

- 单机部署；中间件端口（3306/6379/5672/15672）不对公网开放。
- 域名 + HTTPS；支付宝回调地址 `https://<域名>/api/payment/notify`。
- 所有密码与密钥放服务器 `/etc/kairos/kairos.env`，权限 600，禁止进 Git。
- 生产配置使用 `prod` profile；前端构建产物由 Nginx 托管。
- 验收以设计文档 §17 为准；未完成项要在 README 的“已知限制”里写明。

## Review Focus（本周）

1. 刷新 SPA 深层路由（如 `/orders`）→ Nginx 回退到 `index.html`，不能 404。
2. HTTPS 下前端请求与支付宝回调地址一致 → 不出现混合内容、回调地址不匹配。
3. 密钥与密码 → 不出现在 Git、前端产物、日志中。
4. 中间件端口 → 公网不可访问，安全组只开 22/80/443。
5. 生产环境 Redis 与 DB 库存 → 发布活动后一致，关单后同步回补。

## 本周目标与完成标志

**周日可演示：**

1. 在公网通过 `https://<域名>` 访问，注册登录、管理端发布活动、用户抢购、沙箱支付全流程可用。
2. 刷新任意前端路由不 404；HTTP 自动跳 HTTPS。
3. 支付宝异步回调在公网域名下正常工作。
4. README 完整，简历项目描述可定稿。

**解锁成就：** 你有了一个真正在线、可发给面试官链接的项目，而不只是本地跑通的代码。

---

## Task 3.1 管理端订单与数据概览（约 4–5 小时）

**Files:**

- Create: `controller/AdminOrderController.java`
- Create: `service/AdminStatsService.java`、`service/impl/AdminStatsServiceImpl.java`
- Create: `controller/AdminDashboardController.java`
- Create: `dto/DashboardStatsVO.java`
- Create: 前端 `src/api/adminOrder.ts`、`src/views/admin/OrderList.vue`、`src/views/admin/Dashboard.vue`
- Test: `AdminStatsServiceTest.java`

**Interfaces:**

- `GET /api/admin/orders?userId=&activityId=&status=&page=&size=` → `PageResult<OrderVO>`
- `OrderVO` 字段：`orderNo`、`userId`、`username`、`activityId`、`productName`、`amount`、`status`、`createTime`、`payTime`
- `GET /api/admin/dashboard/stats` → `DashboardStatsVO`
- `DashboardStatsVO` 字段：`activityCount`、`orderCount`、`paidCount`、`gmv`、`payRate`
- `payRate` = 已支付订单数 / 订单总数，保留两位小数；无订单时为 0

- [ ] **Step 1: 写失败测试**
  - 构造 3 单（2 已支付、1 待支付），断言订单数 3、支付数 2、GMV 为两笔金额之和、支付率 0.67。
  - 按状态、活动、用户筛选结果正确。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现查询与统计；运行测试至通过。**
- [ ] **Step 4: 管理端页面**
  - 订单表格、筛选条件、分页。
  - 概览页四张指标卡；ECharts 图表为可选，时间不足先不做。
- [ ] **Step 5: 提交**
  - `feat: add admin order list and dashboard stats`

**验收：** 管理员可查询订单；统计数字与数据库一致。

**面试素材：** 统计 SQL 怎么写；GMV 为什么只算已支付；分页查询如何避免全表扫描。

---

## Task 3.2 用户订单页与支付结果页（约 4–5 小时）

**Files:**

- Modify: `controller/OrderController.java`（列表、详情、取消）
- Modify: `service/OrderService` 增加 `pageByUser`、`detail`、`cancel`
- Create: 前端 `src/views/Orders.vue`、`src/views/OrderDetail.vue`、`src/views/PayResult.vue`
- Test: `UserOrderTest.java`

**Interfaces:**

- `GET /api/orders?status=&page=&size=` → `PageResult<OrderVO>`（只返回当前用户）
- `GET /api/orders/{orderNo}` → `OrderVO`；他人订单返回 4001
- `OrderService.cancel(Long userId, String orderNo) : void`；待支付才可取消，取消后回补库存，保留已购集合（与超时关单一致）
- `POST /api/orders/{orderNo}/cancel`
- 支付结果页轮询订单状态，展示成功/处理中

- [ ] **Step 1: 写失败测试**
  - 用户只能看到自己的订单。
  - 查询他人订单 → 4001。
  - 已支付订单取消 → 4002。
- [ ] **Step 2: 运行测试确认失败**
- [ ] **Step 3: 实现查询与取消；运行测试至通过。**
- [ ] **Step 4: 前端页面**
  - 订单列表（状态筛选、分页）、详情（订单信息、去支付）、支付结果页。
  - 空状态、加载态、错误提示齐全。
- [ ] **Step 5: 提交**
  - `feat: add user order pages`

**验收：** 用户订单链路完整；越权与状态校验正确；支付结果页能反映最终状态。

**面试素材：** 水平越权怎么防；取消订单与超时关单如何复用同一套库存回补逻辑。

---

## Task 3.3 全链路回归与可选压测（约 3–4 小时）

- [ ] **Step 1: 跑全部后端测试，确认全绿。**
- [ ] **Step 2: 按设计文档 §17 验收标准逐条自测，记录结果。**
- [ ] **Step 3: （可选）JMeter 压测**
  - 库存 100、100 线程、循环 1 次。
  - 断言：成功订单数 = 100，DB 库存 = 0，Redis 库存 = 0，无负数。
  - 保存聚合报告截图。
- [ ] **Step 4: 修复回归中发现的问题，提交 `fix: ...`。**
- [ ] **Step 5: 写 3 行复盘。**

**验收：** 核心链路无阻断问题；压测（如做）结果可解释。

**面试素材：** 压测场景怎么设计；瓶颈可能在哪里；为什么不能只看 QPS。

---

## Task 3.4 阿里云部署（约 6–8 小时）

**Files:**

- Create: `deploy/docker-compose.prod.yml`
- Create: `deploy/nginx/kairos.conf`
- Create: `deploy/systemd/kairos.service`
- Create: `deploy/README.md`（部署步骤与回滚）
- Create: `deploy/.env.example`（占位值，不含真实密钥）

**Interfaces:**

- 后端监听 `127.0.0.1:8080`
- 前端静态目录 `/var/www/kairos`
- Nginx：443 提供站点；80 跳 443；`/api` 反代到 `127.0.0.1:8080`；SPA 回退到 `index.html`
- 环境变量文件 `/etc/kairos/kairos.env`，权限 600

**部署顺序：**

- [ ] **Step 1: 准备服务器与域名**
  - ECS 建议 2 核 4G、Ubuntu 22.04；大陆地域需 ICP 备案，赶时间优先香港地域。
  - 域名 A 记录指向公网 IP；安全组只放行 22、80、443。
- [ ] **Step 2: 装 Docker 与 compose 插件**
  - 用官方脚本安装；`docker compose version` 确认可用。
- [ ] **Step 3: 起生产中间件**
  - 用 `deploy/docker-compose.prod.yml` 起 MySQL / Redis / RabbitMQ，全部强密码。
  - 首次启动前让 MySQL 执行 `mysql/init/01-schema.sql`（挂载 initdb 目录或手动导入），确认表结构存在。
  - 端口只绑定 `127.0.0.1`；用 `ss -lntp` 确认 3306/6379/5672 没有监听在 `0.0.0.0`。
- [ ] **Step 4: 部署后端**
  - 本地 `mvn clean package`，上传 `kairos-server.jar` 到 `/opt/kairos/`。
  - 配置 `/etc/kairos/kairos.env`（数据库、Redis、JWT、支付宝密钥）。
  - 安装 systemd 服务，`systemctl enable --now kairos`；`curl 127.0.0.1:8080/api/health` 返回 ok。
- [ ] **Step 5: 部署前端与 Nginx**
  - 本地 `npm run build`，上传 `dist/` 到 `/var/www/kairos`。
  - 配置 Nginx：443 + SPA 回退 + `/api` 反代，反代时设置 `X-Forwarded-For` 以保证限流拿到真实 IP；certbot 签发证书；80 跳 443。
  - 验证：`curl -I https://<域名>` 为 200；刷新 `/orders` 不 404。
- [ ] **Step 6: 配置支付宝回调**
  - 沙箱应用的 notifyUrl 改为 `https://<域名>/api/payment/notify`，returnUrl 改为 `https://<域名>/pay/result`。
  - 完成一次真实沙箱支付，确认回调到达。
- [ ] **Step 7: 提交部署配置**
  - `chore: add production deployment config`（只提交模板与占位值）。

**验收：** 公网 HTTPS 可访问；SPA 路由正常；回调可达；中间件端口不暴露；密钥不在 Git。

**面试素材：** 单机部署拓扑；systemd 与 Nginx 各自负责什么；HTTPS 证书怎么续期；安全组最小开放原则。

---

## Task 3.5 生产环境验收（约 2–3 小时）

- [ ] **Step 1: 按设计文档 §17 在生产环境逐条验收：**
  - 发布活动后 Redis 预热正确。
  - 售罄后不再生成订单，DB 库存与订单数一致。
  - 同一用户重复点击只生成一单。
  - MQ 重复消息不产生重复订单。
  - 超时订单自动关闭并回补库存（可临时把超时改成 2 分钟验证；改队列 TTL 需删除旧队列重建，验完改回 15 分钟并重建）。
  - 支付宝沙箱支付成功，重复回调幂等。
  - 公网用户端与管理端主要页面可用。
- [ ] **Step 2: 检查日志**
  - requestId 能串起“接口 → MQ → 订单 → 支付”全链路。
  - 日志中无密码、密钥、完整敏感回调报文。
- [ ] **Step 3: 记录已知限制**
  - 单机、无本地消息表、无退款、未做压测等，写入 README。
- [ ] **Step 4: 打 tag `v1.0`。**

---

## Task 3.6 README 与简历素材（约 3–4 小时）

**Files:**

- Modify: `README.md`
- Create: `requirements/README.md` 中登记 `demo-script.md`（演示脚本，可选）

**README 结构：**

- [ ] **Step 1: 项目介绍**
  - 一句话：Kairos（刻时）· 限时抢购平台。
  - 宣传语：恰逢其时。
  - 功能列表：用户端、管理端、秒杀链路、支付。
- [ ] **Step 2: 架构与技术栈**
  - 放一张架构图（可用 Mermaid）：浏览器 → Nginx → Spring Boot → MySQL/Redis/RabbitMQ → 支付宝。
  - 列出技术栈与关键设计：Lua 扣库存、MQ 异步下单、支付幂等、超时关单。
- [ ] **Step 3: 本地启动**
  - 前置依赖、`docker compose up -d`、后端启动、前端启动。
  - 默认管理员账号（仅开发环境）与重置密码提示。
- [ ] **Step 4: 部署说明**
  - 指向 `deploy/README.md`；写清 HTTPS 与回调配置。
- [ ] **Step 5: 面试要点**
  - 从设计文档 §19 挑 6–8 条，写成问答式短段落。
- [ ] **Step 6: 简历项目描述（可直接改）**
  - “基于 Spring Boot 3 + Vue 3 独立设计并实现限时抢购平台 Kairos；使用 Redis Lua 原子扣减与 RabbitMQ 异步下单解决超卖与峰值流量，支付回调通过验签、金额校验、条件更新保证幂等；部署于阿里云 ECS，配置 Nginx + HTTPS。”
  - 再补一条量化结果（压测或并发测试数字，没有就写“并发测试验证库存 1 时仅 1 人成功”）。
- [ ] **Step 7: 截图与演示**
  - 首页、详情、订单、管理端、支付成功各一张；可选 30 秒录屏。
- [ ] **Step 8: 提交**
  - `docs: complete README and interview notes`

---

## 本周验收清单

- [ ] 管理端订单查询与统计可用。
- [ ] 用户订单页、支付结果页完整。
- [ ] 设计文档 §17 验收项全部通过或已在 README 标注限制。
- [ ] 公网 HTTPS 可访问，SPA 路由刷新不 404。
- [ ] 支付宝回调在域名下正常，重复回调安全。
- [ ] 中间件端口不对公网开放，密钥不在 Git。
- [ ] README、架构图、简历描述、截图完成。
- [ ] tag `v1.0` 已打。

## 上线检查表（发布前逐项确认）

- [ ] 服务器时间与时区正确（`date`、`timedatectl`）。
- [ ] 数据库已导入表结构，admin 密码已改。
- [ ] Redis 设置了密码，且只监听本机。
- [ ] RabbitMQ 默认账号已改，管理台不对公网开放。
- [ ] 后端 `prod` profile 生效，日志级别为 info。
- [ ] Nginx 配置 `nginx -t` 通过，证书自动续期已启用。
- [ ] 支付宝 notifyUrl / returnUrl 与线上域名完全一致。
- [ ] 备份策略：至少手动 `mysqldump` 一次并保存。

## 卡住时

- 页面 502：先看 `systemctl status kairos` 与后端日志，再看 Nginx error log。
- 回调不到：用 `curl -X POST https://<域名>/api/payment/notify` 看是否到达应用（返回 failure 说明通了，只是参数不对）。
- 混合内容：浏览器控制台看请求是否仍是 http；确认前端 `baseURL` 为相对路径 `/api`。
- 端口暴露：`ss -lntp` + 阿里云安全组双向确认。
- 超过 30 分钟无进展，带上现象和已尝试动作来找我。

## 成就标记

- [ ] 把线上链接发给一个朋友，让他在手机上打开一次首页。
- [ ] 在 README 顶部放一张项目截图，这就是你简历项目的门面。
