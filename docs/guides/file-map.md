# 文件迁移对照

[文档导航](../README.md) · [开发指南](development.md) · [测试指南](testing.md)

前后端的启动目录保持不变。查找功能时，先定位业务名称，再找页面、接口或具体的业务实现。

## 后端

下表以 `kairos-server/src/main/java/com/kairos/` 为起点。

| 原位置或类 | 现在的位置 |
| --- | --- |
| `common/BusinessException`、`GlobalExceptionHandler` | `common/exception/` |
| `common/Result`、`ResultCode`、`PageResult`、`dto/PageQuery` | `common/result/` |
| `context/UserContext`、`util/JwtUtil` | `common/context/`、`common/util/` |
| `controller/HealthController` | `common/controller/` |
| 登录、注册、鉴权 | `module/auth/` |
| User、UserMapper、UserVO | `module/user/` |
| 商品管理 | `module/product/` |
| 活动管理、预热和缓存 | `module/activity/` |
| 订单、支付实体和 Mapper | `module/order/`、`module/payment/` |

原 `controller/`、`service/`、`service/impl/`、`mapper/`、`entity/` 移到对应业务包内。只建立已有代码需要的目录。请求和登录响应放在 `dto/`，以 VO 结尾的视图对象放在 `vo/`。

例如，发布活动从 [AdminActivityController](../../kairos-server/src/main/java/com/kairos/module/activity/controller/AdminActivityController.java) 进入 [ActivityServiceImpl](../../kairos-server/src/main/java/com/kairos/module/activity/service/impl/ActivityServiceImpl.java)。Redis 脚本由 [ActivityCacheServiceImpl](../../kairos-server/src/main/java/com/kairos/module/activity/service/impl/ActivityCacheServiceImpl.java) 调用。

## 测试和练习

后端测试以 `kairos-server/src/test/java/com/kairos/` 为起点。原有单元测试保留 `Test` 后缀，跨模块日志测试移到 `support/ServiceLoggingTest`。

| 旧名称 | 新位置或入口 |
| --- | --- |
| Auth、AuthMe、Login、Logout 的 IntegrationTest | `module/auth/controller/` 下对应的 `*IT` |
| UserMapperTest | `module/user/mapper/UserMapperIT` |
| ProductServiceTest | `module/product/service/ProductServiceIT` |
| ActivityPublishTest、ActivityUpdateTest | `module/activity/service/ActivityPublishIT`、`ActivityUpdateIT` |
| ActivityPageSeedTest | `seed/ActivityPageSeed`，仅手动生成数据 |
| RediesTest | 原稿仅保存在本机 `labs/playground/RediesTest/`，可复用示例见 [labs](../../labs/README.md) |

## 前端

以 `kairos-web/src/` 为起点。浏览器中的页面地址保持不变。

| 旧路径 | 新路径 |
| --- | --- |
| `views/admin/login.vue` | `modules/auth/views/Login.vue` |
| `views/admin/ProductList.vue` | `modules/product/views/ProductList.vue` |
| `views/admin/Placeholder.vue` | `components/Placeholder.vue` |
| `api/auth.ts`、`api/product.ts` | 对应模块的 `api.ts` 和 `types.ts` |

## 部署与文档

| 原路径 | 新路径 |
| --- | --- |
| `mysql/init/`、`mysql/migrations/` | `deploy/mysql/init/`、`deploy/mysql/migrations/` |
| `requirements/README.md` | [docs/README.md](../README.md) |
| `requirements/specs/`、`requirements/plans/` | `docs/design/`、`docs/plans/`，保留原文件名 |
| 重复的协作说明 | [AGENTS.md](../../AGENTS.md)，个人偏好仅在本机保留 |
