# 开发环境

[文档导航](../README.md) · [接口说明](../api/README.md) · [测试指南](testing.md)

## 首次准备

1. 用 `mvn -v` 确认 Maven 3.9+ 实际使用 JDK 21。前端使用 Node.js 22.18+ 或 24.12+。安装 MySQL 8 与 Redis 7。
2. 核对本地数据库实例。首次初始化只允许使用空的独立开发实例。[建库脚本](../../deploy/mysql/init/01-schema.sql)直接选择 `kairos_db`，会删除并重建五张表。旧库应阅读[迁移指南](deployment.md)。
3. 若根目录还没有 `.env`，从 `.env.example` 复制一份。已有文件保留。按本机开发环境填写下表变量，切勿把真实值写入文档或提交 Git。

| 服务 | 开发环境变量 |
| --- | --- |
| MySQL | `MYSQL_HOST`、`MYSQL_PORT`、`MYSQL_DATABASE`、`MYSQL_USERNAME`、`MYSQL_PASSWORD` |
| Redis | `REDIS_HOST`、`REDIS_PORT`、`REDIS_DATABASE`、`REDIS_PASSWORD` |
| RabbitMQ | `RABBITMQ_HOST`、`RABBITMQ_PORT`、`RABBITMQ_USERNAME`、`RABBITMQ_PASSWORD` |
| JWT | `JWT_SECRET`，使用独立随机值，至少 32 字节 |

后端默认使用 `dev`，可从启动目录或其父目录加载 `.env`。避免创建两份相互冲突的配置。根目录的 `docker-compose.yml` 仅提供 RabbitMQ，有需要时从根目录运行 `docker compose up -d rabbitmq`。MySQL 与 Redis 需另行启动。

## 日常运行

在 `kairos-server/` 运行 `mvn spring-boot:run`。先访问 `http://localhost:8080/api/health`，确认响应中 `code` 为 0 且 `data` 为 `ok`。开发接口说明可通过 `http://localhost:8080/swagger-ui.html` 查看。

在 `kairos-web/` 首次安装依赖时运行 `npm ci`，之后运行 `npm run dev` 并打开终端给出的地址。开发服务器将 `/api` 转发至后端 8080 端口。用开发实例的管理员账号检查登录、商品列表和退出。活动与订单菜单仍为占位页，活动接口可按[请求示例](../api/activity.md)单独联调。

## 如何定位代码

以商品为例，后端从 `module/product/controller` 找到入口，再查看 `service/impl` 和 `mapper`。前端从 `src/modules/product/views/ProductList.vue` 查看页面，由同模块 `api.ts` 调用接口，`types.ts` 维护字段类型。全局路由和请求工具分别留在 `src/router/` 与 `src/utils/`。

独立练习放在 `labs/`，临时草稿放在 `labs/playground/`。整理过的实验可以与说明一起纳入 Git。
