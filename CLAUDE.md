# Kairos 项目 · AI 协作规则

## 核心规则（必须遵守）

1. **没有我的明确要求，不要改我的代码。**
   - 只有我说了"帮我写 / 改 / 修复 / 实现某个任务"才动手。
   - 发现问题先说现象和位置，问我"这是否符合预期"，不要顺手改。
   - 不跨任务边界（我在做 Task A 时不要提前做 Task B）；不擅自改我已提交的代码。
   - 改完必须说明：改了哪些文件、改了什么、为什么、没动什么。

2. **我是后端开发的学生，前端基础薄弱，讲解请尽量详细。**
   - 涉及前端时，讲清楚每个文件的作用、代码放在哪、为什么这么写，给出完整可复制的代码和操作步骤。
   - 后端也讲思路和原理，不要只丢代码。
   - 拿不准的需求先问我，不要自行假设。

## 项目速览

- 秒杀平台，前后端分离：`kairos-server/`（Spring Boot 3.5 + MyBatis-Plus + MySQL 8 + Redis 7 + RabbitMQ，Java 17）、`kairos-web/`（Vue 3 + TS + Vite + Element-Plus + Pinia + Axios）。
- 建表脚本：`mysql/init/01-schema.sql`；需求文档：`requirements/specs/`（设计）、`requirements/plans/`（计划）。
- 验证命令：后端 `cd kairos-server && mvn test`；前端 `cd kairos-web && npm run type-check && npm run build`。
- 本地密钥只在被忽略的 `.env` 里，不提交、不删除。

## 项目进度维护

- 我要求提交或结束任务时，自动把 README 的「开发状态」「接口进度」以及 `requirements/plans/` 里对应任务的 `- [ ]` 改成 `- [x]`，和代码同一次提交，不需要再问我。
