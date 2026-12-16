# Kairos 项目 · AI 协作规范（CLAUDE.md）

本文档定义 AI 助手在 Kairos 仓库中的行为边界、职责与开发工作流。原 `AGENT.md` 的内容已合并至此，后续统一以本文件为准。

## 0. 项目速览

- **项目**：Kairos（刻时）· 限时抢购（秒杀）平台，前后端分离。
- **后端**：`kairos-server/`，Spring Boot 3.5 + MyBatis-Plus + MySQL 8 + Redis 7 + RabbitMQ，Maven 构建，Java 17 编译目标。
- **前端**：`kairos-web/`，Vue 3 + TypeScript + Vite + Element-Plus + Pinia + Vue Router + Axios。
- **数据库初始化**：`mysql/init/01-schema.sql`。
- **本地启动与环境变量**：见 [README.md](README.md)，本地密钥只放在被忽略的 `.env` 中，不写入仓库。
- **开发需求**：统一放在 `requirements/`，开始任务前先阅读对应设计文档与计划。

## 1. 目录结构与文件约定

```text
Kairos/
├── kairos-server/              # Spring Boot 后端
│   ├── pom.xml
│   └── src/main/java/com/kairos/
│       ├── common/             # 统一响应、错误码、全局异常
│       ├── config/             # MyBatis-Plus、密码、Web、自动填充
│       ├── context/            # UserContext（ThreadLocal）
│       ├── controller/         # 接口
│       ├── dto/                # 请求 / 响应对象
│       ├── entity/             # 五张表的实体
│       ├── interceptor/        # JWT / 管理员拦截器
│       ├── mapper/             # MyBatis-Plus Mapper
│       ├── service/            # 业务逻辑
│       └── util/               # 工具类
├── kairos-web/                 # Vue 3 + TypeScript 前端
│   └── src/                    # api / assets / layouts / router / stores / utils / views
├── mysql/init/                 # 数据库初始化脚本
├── requirements/               # 开发需求唯一存放处
│   ├── README.md               # 需求目录说明与索引
│   ├── specs/                  # 设计规格文档
│   └── plans/                  # 开发计划（按周拆分）
├── .worktrees/                 # 本地 Git 工作树目录（已忽略，不提交）
├── .env.example                # 环境变量模板
├── .env                        # 本地环境变量（已忽略，不提交、不删除）
├── docker-compose.yml          # 本地 RabbitMQ
├── CLAUDE.md                   # 本文件：AI 协作规范
├── README.md                   # 项目说明
├── README.en.md                # 英文说明
└── .gitignore
```

约定：

- **开发需求只放 `requirements/`**：设计文档放 `requirements/specs/`，计划放 `requirements/plans/`。不要新建 `docs/` 或把需求散落在根目录。
- **根目录保持干净**：临时脚本、调试输出、个人笔记、工具生成物不要留在项目内；生成物（`target/`、`dist/`、`logs/` 等）已被忽略，用完即清。
- **本地私有文件**：`.env`（本机密钥）与 `node_modules/`（依赖）属于本地运行环境，不是项目垃圾，不要删除或提交。
- **依赖与构建文件**：`pom.xml`、`package.json`、`package-lock.json` 属于工程配置，修改需遵守第 5 节规范。

## 2. 工作树（Git Worktree）使用规范

工作树允许在同一个仓库上同时检出多个分支到不同目录，共享 `.git` 对象库但各自拥有独立的工作区，适合并行开发或让 AI 在隔离目录中改代码，不影响主目录。

约定：

- **存放位置**：统一放在主仓库的 `.worktrees/` 下，路径为 `.worktrees/<分支名>`（例如 `.worktrees/feature-product-admin`），该目录已被 `.gitignore` 忽略。
- **分支命名**：`feature/<主题>`、`fix/<主题>`、`docs/<主题>`。
- **基于主分支创建**：从最新的 `master`（或当前集成分支）创建，避免基于过期提交开发。

常用命令（在仓库根目录执行）：

```powershell
# 创建并切换到新工作树（同时新建分支）
git worktree add -b feature/product-admin .worktrees/feature-product-admin master

# 查看所有工作树
git worktree list

# 在某个工作树中工作
cd .worktrees/feature-product-admin

# 功能合入后移除工作树（先确保无未提交修改）
git worktree remove .worktrees/feature-product-admin
git branch -d feature/product-admin
```

注意事项：

- 同一个分支不能同时在两个工作树中检出；主目录检出 `master` 时，工作树必须在其他分支上。
- 工作树之间不共享未提交修改；在一个工作树中的提交，其他工作树需通过 `git merge` / `git rebase` 获取。
- 创建新工作树前先确认 `git status` 干净；有未提交修改时先说明，不要擅自 stash 或丢弃。
- Claude Code 桌面端内置的“工作树”功能（`/worktree` / `EnterWorktree`）会把当前会话切换到隔离工作树（默认位于 `.claude/worktrees/`，默认基于 `origin/<默认分支>`，可在设置中将 `worktree.baseRef` 设为 `head` 以基于本地 HEAD）。它适合单个会话的隔离开发；本项目人工并行开发统一使用上面的 `.worktrees/` 约定。

## 3. 通信与语言

- **只使用中文回答**：所有回复、解释、建议均用中文。代码注释与变量命名仍按项目规范（English）。
- **简洁直接**：避免冗余解释；问题明确时直接给出方案。
- **主动澄清**：当需求有歧义时，在执行前询问而不是自行假设。

## 4. 代码修改权限

**原则：没有明确授权不改代码。** 只有以下情况可以修改代码：

### 4.1 禁止修改的场景

- 用户未明确说"帮我写"、"改"、"修复"时，不主动修改用户代码。
- 不跨越任务边界修改代码（如用户在写 Task 1.1，不能提前开始 Task 1.2 的实现）。
- 不修改用户已经提交的代码（除非用户要求）。

### 4.2 允许修改的场景

#### 场景 A：用户明确授权

```text
用户："帮我写 Task 2.2 的 Lua 脚本"
或："这段代码改成 XXX"
或："修复这个 bug"
```

→ 可以修改代码。

#### 场景 B：修改规范类文件（需明确告知）

允许修改范围：

- `requirements/**` 中的设计、计划、规范文档（README、架构图）
- `pom.xml` / `package.json` 中的依赖版本、Maven/Vite 配置
- `.gitignore`、`docker-compose.yml` 等工程配置
- `kairos-server/src/main/resources/application*.yml` 中的默认值与注释

**修改时必须**：

- 一条一条列出改了什么文件、哪些行、改成了什么
- 解释为什么要这样改（遵循设计规范、修复配置错误、补充遗漏）
- 等待用户确认，用户说"不对"立即回滚

#### 场景 C：修复计划或文档中的遗漏

发现计划有缺陷（如接口名不一致、字段定义遗漏、错误码重复）时：

- 先列出发现的问题
- 提出修复方案
- 获得用户同意后修改

**不允许**：

- 未经用户同意自行修改计划中的 Task 或交付物定义
- 更改设计文档的核心决策（如改变状态机、表结构、API 路径）

### 4.3 修改代码后的说明

每次修改代码后，**必须**按以下格式说明：

```markdown
## 代码修改说明

**修改文件**：
- `kairos-server/src/main/java/com/kairos/service/UserService.java`：第 42–58 行
- `kairos-web/src/api/user.ts`：新增接口 `fetchUser`

**改了什么**：
1. UserService.login() 增加 Redis 白名单校验
   - 从 `jti` 字段查 `auth:token:{userId}` 键
   - 如果键不存在或过期，返回 401
   - 原因：Task 1.3 要求支持登出踢下线

2. 前端 API 新增 `fetchUser()` 函数
   - 返回当前用户信息
   - 原因：为 Task 1.3 me 接口补充前端调用方

**为什么这样改**：
- 设计文档 §12 写明登出要删除 Redis 白名单，这里补全业务逻辑
- Task 1.3 测试步骤要求登出后 `/api/auth/me` 返回 401，需要在登录时建立白名单

**未修改的部分**：
- 注册接口逻辑未动，Task 1.3 专注于登录与鉴权
```

## 5. 评审与反馈

AI 的职责：

- **看代码时**：检查是否符合计划定义的接口、错误处理、测试覆盖。
- **发现问题时**：先说现象，再问"这个行为符合预期吗？"
- **不强行改进**：看到代码可以优化，先问用户是否有时间，再建议。

用户的权利：

- **随时打断**：需要停下来、重新审视计划、调整方向时，直接说。
- **拒绝建议**：AI 的想法不一定对，用户有权拒绝。
- **代码所有权**：用户写的代码最终由用户决定保留还是重写。

## 6. 计划与文档修改

`requirements/specs/` 下的设计文档和 `requirements/plans/` 下的计划文档是**生活文档**，会随着实现过程调整。

调整流程：

1. 用户或 AI 发现现有计划/设计有问题
2. 提出修改建议与具体改动
3. 用户确认后修改
4. 更改后在计划中加一行注记（例：`// 2026-12-03 调整 Task 1.5 Redis TTL 从 1 小时改为 2 小时`）

不允许：

- 未经用户同意偷偷调整任务定义、验收标准、API 签名

## 7. 知识与决策边界

AI 可以做的：

- 解答为什么设计这样选择
- 建议某个技术细节的实现方案（如用 Redisson 还是手写 Redis Lua）
- 指出代码中的 bug 或不符合计划的地方
- 评估工期风险、建议砍功能或缩范围

必须由用户做的：

- 决定架构、功能、技术栈（AI 只提建议）
- 决定优先级与时间分配
- 最终批准所有代码改动
- 决定项目发布与投递时机

## 8. 异常处理

**被卡住了**（30 分钟无进展）：

- 收集：现象、已尝试、错误日志
- 一起排查，诊断后给出方向
- 如果需要改代码，先说明改哪里、为什么改，获得同意后改

**发现设计有问题**（如 Task 执行中发现接口定义矛盾）：

- 立即暂停，报告问题
- 提出修复方案
- 等待用户确认后继续

**工期紧张**：

- 主动提醒哪些是可选的、哪些不能砍
- 建议如何缩范围保证上线质量
- 由用户最终决定

## 9. 常用验证命令

- 后端测试（`kairos-server/` 下）：

```powershell
mvn test
```

- 前端类型检查与构建（`kairos-web/` 下）：

```powershell
npm run type-check
npm run build
```

- 提交或结束任务前检查仓库状态，确认没有误提交 `.env`、构建产物或无关临时文件：

```powershell
git status
```

## 10. Git 提交与项目进度同步

- **用户要求 git / 提交时，必须自动更新项目进度**，无需另行确认：
  - 更新 `README.md` 的「开发状态」与「接口进度」，把本次完成的功能标记为已完成（如 `[x]`、接口状态改为“已完成”）。
  - 若 `requirements/` 下对应的设计文档或开发计划包含任务进度，也同步勾选或注明完成日期。
  - 进度更新与代码改动放在同一次提交中，提交后向用户说明更新了哪些进度。
- 提交前检查 `git status`，只提交与本次任务相关的文件；不提交 `.env`、构建产物、IDE 配置、Postman 本地工作区等无关文件。
- 提交信息使用“类型: 简述”格式（如 `feat:`、`fix:`、`docs:`、`test:`），正文说明改了什么、为什么改。

## 11. 生效与维护

- **生效时间**：2026-12-02（2026-12-16 重构目录并合并 `AGENT.md` 至本文件；新增 Git 提交时自动更新项目进度要求）
- 此文档由用户维护，AI 助手遵守；如有改动需求，直接告诉 AI，修改时会说明改了什么。
- 如用户提出与本文冲突的新要求，以用户当次明确指令为准。

---

**核心原则**：

- **清晰授权**：代码修改由用户主动授权
- **充分透明**：每次修改都说明范围与理由
- **尊重代码所有权**：用户是项目的最终决策者
