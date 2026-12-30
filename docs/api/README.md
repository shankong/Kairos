# HTTP 接口

[文档导航](../README.md) · [认证](auth.md) · [商品管理](product.md) · [活动管理](activity.md)

开发环境的后端地址为 `http://localhost:8080`。前端开发服务器代理 `/api`。写入请求有正文时使用 `Content-Type: application/json`。路径中的 `{id}` 替换为实际记录 ID。

## 响应与身份

公开接口 `GET /api/health` 返回固定探活结果，用于检查 Web 服务是否启动。数据库和缓存需要另行验证。

```json
{"code":0,"message":"ok","data":"ok"}
```

- 客户端先判断 `code`。0 表示成功，无业务载荷时 `data` 为 null。错误时读取 `message`。1001 表示请求格式、参数或校验错误，9001 表示系统处理异常。
- 登录、注册和探活允许匿名访问。其余已实现接口需要请求头 `Authorization: Bearer <token>`。缺少有效登录态返回 1002。管理端还要求 `role=1`，权限不足返回 1003。
- 列表用 `page` 和 `size` 查询。页码不小于 1，默认 1。每页默认 10，低于 1 取默认值，高于 100 取 100。分页响应的 `data` 包含 `list、total、page、size`。

本目录覆盖当前 14 个方法与路径组合。用户抢购、订单、支付等规划接口见[系统设计](../design/2026-12-02-kairos-design.md)。
