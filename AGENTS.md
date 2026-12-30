# Kairos 项目协作规则

## 修改范围

- 只在明确授权的范围内修改。发现额外问题时说明现象和位置，先确认是否符合预期。
- 保留已有未提交改动，说明改动、原因、未动的部分及验收结果。不要擅自提交或推送。
- 不读取、打印、提交或删除本机 .env 凭据。只使用隔离的服务执行集成测试，不在现有业务库执行初始化脚本。
- 如存在本机偏好文件，遵守 .codex/AGENTS.local.md 中的「核心规则」。项目结构和命令以本文件为准。

## 工程约定

- kairos-server 使用 Java 21、Spring Boot、MyBatis-Plus、MySQL 和 Redis。按 com.kairos.module 下的业务分包，在模块内按职责分层。
- kairos-web 使用 Vue 3、TypeScript 和 Vite。业务代码位于 src/modules，路由、布局和请求工具由各模块共用。
- labs 独立构建。临时练习放在 labs/playground，精选实验再纳入版本管理。
- 数据库脚本在 deploy/mysql/init 和 deploy/mysql/migrations。设计与任务见 docs/design 和 docs/plans。

## 验收与进度

- 在 kairos-server 执行 mvn test。按测试指南准备独立环境后执行 mvn clean verify，核对单元及集成测试报告。数据生成单独授权执行。
- 在 kairos-web 依次执行 npm run type-check 和 npm run build。
- 用户要求提交或结束任务时，同步 README 的开发状态、接口进度和 docs/plans 中已完成的任务。提交时与对应代码放在同一次提交。
