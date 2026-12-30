# 管理端商品

[通用约定](README.md) · [库存预占](../decisions/001-stock.md)

| 请求 | 输入 | 成功时的 data |
| --- | --- | --- |
| `GET /api/admin/products` | 可选 `page、size、keyword` | 商品分页 |
| `POST /api/admin/products` | 商品正文 | 新商品 ID |
| `PUT /api/admin/products/{id}` | 商品正文 | null |
| `DELETE /api/admin/products/{id}` | 无正文 | null |

## 商品正文

```json
{"name":"测试咖啡杯","originalPrice":59.90,"availableStock":100,"status":1}
```

- 必填 `name`，非空且最长 100 位。必填 `originalPrice`，非负，最多 8 位整数和 2 位小数。
- 必填 `availableStock`，表示可继续分配的非负整数。`status` 取 0（下架）或 1（上架），默认 1。
- 可选 `subtitle` 最长 200 位，`imageUrl` 最长 500 位，可带 `description`。
- 分页记录在上述字段外还有 `id、createTime、updateTime`。商品不存在返回 2001。查询参数 `keyword` 对名称与副标题进行模糊匹配。

**编辑限制**　当前编辑接口会写回 `availableStock`。提交旧表单可能覆盖活动发布时扣减的库存。独立调库存和并发保护见[第一阶段](../plans/2026-12-02-kairos-week-1-foundation.md)的 Task 1.4a。
