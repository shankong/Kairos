# Kairos 工程文档

从[项目主页](../README.md)查看已交付功能。下面的指南按实际操作组织，设计和周计划还包含未完成的目标。

| 目的 | 入口 |
| --- | --- |
| 按旧目录或类名查找新位置 | [文件迁移对照](guides/file-map.md) |
| 配置开发机、启动前后端 | [本地开发](guides/development.md) |
| 快速回归或完整验收 | [测试与数据隔离](guides/testing.md) |
| 选择建库脚本或升级旧库 | [部署与迁移](guides/deployment.md) |
| 联调已接入的接口 | [通用约定](api/README.md) · [登录与用户](api/auth.md) · [商品](api/product.md) · [活动](api/activity.md) |
| 理解库存和缓存边界 | [ADR 001 库存预占](decisions/001-stock.md) · [ADR 002 Redis Lua](decisions/002-redis-lua.md) |

## 设计与开发计划

- `design/`：设计规格文档
  - [2026-12-02-kairos-design.md](design/2026-12-02-kairos-design.md)：系统设计文档（MVP：模拟支付 + 可拓展性设计）
- `plans/`：开发计划
  - [2026-12-02-kairos-plan-overview.md](plans/2026-12-02-kairos-plan-overview.md)：开发计划总览
  - [2026-12-02-kairos-week-1-foundation.md](plans/2026-12-02-kairos-week-1-foundation.md)：第 1 周 · 地基与基础功能
  - [2026-12-02-kairos-week-2-core.md](plans/2026-12-02-kairos-week-2-core.md)：第 2 周 · 秒杀核心链路
  - [2026-12-02-kairos-week-3-launch.md](plans/2026-12-02-kairos-week-3-launch.md)：第 3 周 · 完善与上线

## 约定

- 需求和设计变更放在 `design/`。重要决策在 `decisions/` 记录背景、取舍和影响。新增接口先核对 Controller 与测试，再更新 `api/`。
- 任务进度用 `- [ ]` / `- [x]` 勾选跟踪。周计划维护详细清单，总览汇总阶段，根 README 同步开发状态和接口进度摘要。
- 调整设计或计划前先说明修改点，经用户确认后再改；改动处注明日期。
- 协作规则见根目录 [AGENTS.md](../AGENTS.md)。
