# 测试与数据隔离

[文档导航](../README.md) · [本地开发](development.md)

## 运行入口

| 工作目录 | 命令 | 覆盖范围 |
| --- | --- | --- |
| `kairos-server/` | `mvn test` | Surefire 执行 `*Test`，无需数据库和 Redis |
| `kairos-server/` | `mvn clean verify` | 清理旧构建，再运行单元测试与 Failsafe 的 `*IT` |
| `kairos-web/` | `npm run type-check` | Vue 与 TypeScript 类型 |
| `kairos-web/` | `npm run build` | 类型检查及生产构建 |

完整验证也可用 `mvn verify`。批量移动测试类后先运行一次带 `clean` 的验证，防止旧字节码影响结果。

## 集成测试前置条件

连接参数见[测试专用配置](../../kairos-server/src/test/resources/kairos-it.properties)。增加依赖外部服务的用例时，按现有 `@KairosIntegration` 用法加载隔离配置，类名以 `IT` 结尾。

1. 准备绑定 `127.0.0.1:33316` 的独立空 MySQL 8 实例，数据目录与开发库分离。确认目标实例没有需要保留的数据。
2. 复制[开发建库脚本](../../deploy/mysql/init/01-schema.sql)到本地临时位置，将副本中所有 `kairos_db` 替换为 `kairos_test`。核对 `CREATE DATABASE` 与 `USE` 均已更改，按 UTF-8 导入专用空实例。原脚本会切换库且含 `DROP TABLE`，不可直接用于测试库或旧库。
3. 仅在测试实例为 `kairos_it` 配置 `kairos_test` 的读写权限。在当前终端通过本地安全方式注入 `KAIROS_IT_DB_PASSWORD`，不向代码或命令历史写入密码。
4. 启动仅监听 `127.0.0.1:36379` 的独立无密码 Redis 实例，使用 DB 15。确认 Spring Data Redis 和 Redisson 均指向该实例。不要把开发实例切到 DB 15 来代替隔离。
5. 确认服务可用后运行完整验证。检查 `target/surefire-reports/` 和 `target/failsafe-reports/` 的类名、方法及跳过项。重点检查登录、商品编辑、活动发布失败回滚与手动下架。连接失败时先核对测试端口和身份，不要切回开发凭据。

## 手动生成开发数据

`ActivityPageSeed` 会向本地开发数据库写入并提交活动分页样本。只在确需数据、已核对目标且备份后，在后端目录显式运行 `mvn -Dtest=ActivityPageSeed -DseedActivities=true test`。常规测试、集成测试和学习工程均不应调用这个入口。
