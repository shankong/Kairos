# ADR 002 · 用 Lua 按发布批次启用或清理缓存

记录日期为 2026-12-30。批次脚本已接入，事务结果核对与失败补偿仍待完善。

## 背景

若 Java 先读批次号再独立删除缓存，另一个请求可能在两次 Redis 调用之间覆盖数据。旧请求就可能删除新请求的库存。

## 决策

预热时把 `publishBatch` 与 `enabled=0` 写入活动 Hash，库存单独写入 String。两个键按活动 ID 定位。Redis 在一段 Lua 脚本中核验批次并执行对应操作。

| 操作 | 匹配 | 不匹配或批次缺失 |
| --- | --- | --- |
| [启用](../../kairos-server/src/main/resources/lua/enable_activity.lua) | 设置 `enabled=1`，返回 1 | 保持原状，返回 3 |
| [清理](../../kairos-server/src/main/resources/lua/clear_activity.lua) | 删除活动与库存两键，返回 1 | 保持原状，返回 0 |

首次删除已生效但响应丢失时，重试可能返回 0。此时停止清理。若只剩库存键，缺少归属证据也应保留。

## 边界

Lua 不能判断 MySQL 事务是否提交。当前发布异常分支仍依赖本地 `committed` 标志，只尝试一次按批次清理。已有 `clearIfBatchMatchesWithRetry()`，尚未接入。后续需要区分确认回滚与提交结果不明，结果不明时先核对数据库。数据库已提交时只重试启用，避免重复预占。

手动下架走独立的结算和清理流程。完整处理顺序见[库存预占](001-stock.md)。
