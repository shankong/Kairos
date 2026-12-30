# 管理端活动

[通用约定](README.md) · [缓存批次](../decisions/002-redis-lua.md)

| 请求 | 输入 | 成功时的 data |
| --- | --- | --- |
| `GET /api/admin/activities` | 可选 `page、size、productId、status` | 活动分页 |
| `POST /api/admin/activities` | 活动正文 | 草稿 ID |
| `PUT /api/admin/activities/{id}` | 活动正文，仅草稿可改 | null |
| `POST /api/admin/activities/{id}/publish` | 无正文，发布草稿 | null |
| `POST /api/admin/activities/{id}/offline` | 无正文，手动下架已发布活动 | null |

## 活动正文

以下五项必填。联调时请替换为实际商品 ID 与有效的未来时间。

```json
{"productId":1,"seckillPrice":39.90,"stock":20,"startTime":"2030-08-01 10:00:00","endTime":"2030-08-01 11:00:00"}
```

商品 ID、秒杀价和活动库存均应为正数，库存为整数。价格最多 8 位整数、2 位小数。时间格式为 `yyyy-MM-dd HH:mm:ss`，结束时间须晚于开始时间，发布时还须晚于当前时间。

分页记录另有 `id、productName、imageUrl、initialStock、status、createTime`。草稿状态为 0，发布后为 1，手动下架后为 3。状态 2 预留给到期结算，自动任务尚未接入。

## 失败处理

商品不存在为 2001，活动不存在为 2002，状态不符或抢锁失败为 2003，时间或库存非法分别为 2004、2005，商品下架或可用库存不足分别为 2006、2007。

收到 9001 时先核对数据库状态与缓存批次。发布事务可能已提交，缓存仍未启用。此时重新扣减库存、无条件清缓存都可能扩大故障。
