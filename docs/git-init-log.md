# Git 初始化日志与管理方案

## 1. 项目信息

- 项目名称：`usercenter-backend`
- 仓库目录：`usercenter-backend`
- 初始化记录日期：2026-08-31
- 技术栈：Java 17、Spring Boot 2.6.13、Maven、MyBatis-Plus、MySQL、Druid
- 当前业务基线：账号注册、账号登录、查询当前用户、退出登录、用户搜索、账号注销

## 2. 初始化状态

截至本记录创建时，仓库状态如下：

- 已执行过 `git init`，后端目录是一个独立 Git 仓库。
- 当前分支为 `master`，尚未产生首次提交。
- 尚未配置远程仓库。
- 工作区已经有完整业务代码和测试代码，不是空项目。
- 暂存区与工作区存在 `A`、`M`、`D` 混合状态，首次提交前需要用 `git add -A` 按当前文件系统重新同步暂存区。
- `.gitignore` 已覆盖 Maven 构建产物、IDE 配置、本地环境配置、日志、JVM 诊断文件、临时文件和本地数据库。
- 数据库密码通过 `DB_PASSWORD` 环境变量注入，不应写入 Git。
- 当前环境没有全局 Maven 命令，项目也没有 Maven Wrapper，因此暂时不能从命令行执行标准 Maven 验证。

## 3. Git 管理目标

### 3.1 安全目标

- Git 中不保存密码、Token、私钥、生产配置和个人 IDE 配置。
- `main` 分支始终保持可编译、测试通过和可回退。
- 合并前必须检查差异，避免误提交生成文件或无关文件。
- 已经进入 Git 历史的凭据不能只靠 `.gitignore` 处理，必须立即轮换凭据并清理历史。

### 3.2 历史质量目标

- 一个提交只表达一个逻辑变化，能够独立理解和回退。
- 提交说明采用 `<type>(<scope>): <description>` 格式。
- 功能分支保持短生命周期，建议在 1～3 天内完成并合并。
- 不把代码格式化、功能开发、重构和问题修复混在同一个提交中。
- 不在共享分支上使用强制推送。

### 3.3 交付质量目标

- 新功能包含正常流程、边界条件和错误流程测试。
- 合并前完成编译、自动测试、配置检查和敏感信息检查。
- 每个可发布里程碑使用语义化版本标签记录。

## 4. 首次提交方案

首次提交的目标不是“把所有文件赶快存进去”，而是建立一个可运行、可复现的项目基线。

### 4.1 首次提交前检查

1. 为项目添加 Maven Wrapper，确保开发机和 CI 使用统一入口。
2. 设置本地数据库环境变量，不把真实密码写进配置文件。
3. 执行测试并解决失败项。
4. 重新同步暂存区，确认旧文件删除状态已经正确反映。
5. 查看待提交文件和实际差异。

PowerShell 本地环境示例：

```powershell
$env:DB_URL = "jdbc:mysql://localhost:3306/usercenter"
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = "<本地数据库密码>"
```

项目具备 Maven Wrapper 后执行：

```powershell
.\mvnw.cmd test
```

### 4.2 建立基线

确认测试通过后执行：

```powershell
git branch -m main
git add -A
git status
git diff --cached --stat
git diff --cached --check
git commit -m "chore: 初始化用户中心后端基线"
```

推荐的首次 Commit 日志正文：

```text
chore: 初始化用户中心后端基线

- 建立 Spring Boot、MyBatis-Plus、MySQL 和 Druid 工程配置
- 实现账号注册、登录、退出、当前用户、用户搜索和账号注销
- 建立统一响应、业务异常和错误码结构
- 使用 BCrypt 处理账号密码
- 补充 Controller、Service 和异常处理测试
- 完善 Git 忽略规则并使用环境变量注入数据库凭据
- 增加 Git 初始化日志与后续管理方案
```

需要保留正文时，可以执行 `git commit` 打开提交信息编辑器粘贴上述内容，也可以使用两段 `-m`：

```powershell
git commit -m "chore: 初始化用户中心后端基线" -m "建立用户账号核心能力、统一异常处理、基础测试、配置脱敏和 Git 管理基线。"
```

这里必须先查看 `git status` 和 `git diff --cached`，确认没有 `.idea/`、`target/`、日志、数据库文件或敏感配置。

### 4.3 连接远程仓库

在 GitHub、Gitee 或团队 Git 平台创建空仓库后执行：

```powershell
git remote add origin <远程仓库地址>
git remote -v
git push -u origin main
```

远程仓库不要再次生成 README、`.gitignore` 或 License，避免首次推送产生无意义冲突；如果远程已经有提交，应先确认如何合并，不能直接强制覆盖。

## 5. 分支管理方案

当前项目适合使用轻量级的短分支工作流：

分支的概念、创建、切换、推送、同步、合并、删除和常见问题，详见 [Git 分支基础专题](git-branch-basics.md)。

| 分支 | 用途 | 示例 |
| --- | --- | --- |
| `main` | 稳定、可交付代码 | `main` |
| `feat/*` | 新功能 | `feat/user-avatar` |
| `fix/*` | 缺陷修复 | `fix/login-session` |
| `refactor/*` | 不改变行为的重构 | `refactor/error-handler` |
| `test/*` | 独立测试建设 | `test/user-service` |
| `docs/*` | 文档修改 | `docs/api-guide` |
| `chore/*` | 工具和仓库维护 | `chore/maven-wrapper` |

不建议当前项目引入长期 `develop` 分支。项目规模较小时，`main + 短期任务分支 + Pull Request` 更容易维护；以后出现多版本并行发布，再增加 `release/*` 和 `hotfix/*`。

### 5.1 开始任务

```powershell
git switch main
git pull --ff-only
git switch -c feat/user-avatar
```

### 5.2 开发过程中

每完成一个可描述、可验证、可回退的逻辑单元就提交：

```powershell
git add <本次相关文件>
git diff --cached
git commit -m "feat(user): 增加用户头像字段"
```

不要习惯性执行 `git add .` 后立刻提交。先限定文件范围，再检查暂存差异。

每天结束或需要协作时推送：

```powershell
git push -u origin feat/user-avatar
```

### 5.3 合并任务

合并前依次确认：

- 分支只处理一个主题。
- 工作区没有遗漏文件。
- 测试全部通过。
- 没有敏感信息和生成文件。
- Pull Request 清楚说明改动目的、验证方式和风险。

个人或小团队推荐在远程平台使用 **Squash and merge**，让一个任务在 `main` 上形成一个整洁提交。合并后删除远程和本地任务分支：

```powershell
git switch main
git pull --ff-only
git branch -d feat/user-avatar
```

## 6. Commit 说明规范

| 类型 | 含义 | 当前项目示例 |
| --- | --- | --- |
| `feat` | 新功能 | `feat(user): 实现账号注销` |
| `fix` | 修复问题 | `fix(auth): 修复退出后会话未清理` |
| `refactor` | 重构但不改变行为 | `refactor(common): 统一错误码结构` |
| `test` | 测试变更 | `test(user): 补充重复账号注册测试` |
| `docs` | 文档变更 | `docs: 增加本地启动说明` |
| `chore` | 仓库或辅助工具 | `chore: 添加 Maven Wrapper` |
| `build` | 构建和依赖 | `build: 升级 MyBatis-Plus` |
| `ci` | 持续集成 | `ci: 增加 Maven 测试工作流` |
| `perf` | 性能优化 | `perf(user): 优化用户分页查询` |

建议使用的 scope：`user`、`auth`、`common`、`config`、`db`。

不合格的提交说明：

```text
修改代码
update
终于好了
修复 bug 并增加功能
```

## 7. 提交与合并节奏

- 不按代码行数决定是否提交，按逻辑单元决定。
- 通常每 30 分钟到 2 小时形成一个有效提交，但完整性比时间更重要。
- 一个任务分支建议包含 1～8 个开发提交；合并时可以压缩为一个任务提交。
- 功能完成并通过验证后立即发起合并，不等待多个无关功能一起完成。
- 分支超过 3 天仍无法合并时，应拆小任务或尽早创建 Draft Pull Request。
- 每天下班前推送个人分支，避免本地故障造成代码丢失。

## 8. 版本里程碑

建议按以下目标建立版本标签：

- `v0.1.0`：注册、登录、退出、当前用户、统一异常处理形成稳定基线。
- `v0.2.0`：用户搜索、分页、账号注销和权限校验稳定。
- `v0.3.0`：数据库迁移、接口文档、CI 和部署配置完善。
- `v1.0.0`：核心测试通过、部署流程可复现、满足首次正式发布条件。

创建带说明的标签：

```powershell
git switch main
git pull --ff-only
git tag -a v0.1.0 -m "用户中心后端首个可用版本"
git push origin v0.1.0
```

## 9. 日常检查清单

开始开发前：

```powershell
git switch main
git pull --ff-only
git status
```

提交前：

```powershell
git status
git diff
git diff --cached
.\mvnw.cmd test
```

合并后：

```powershell
git switch main
git pull --ff-only
git status
```

## 10. 初始化后的近期任务

按优先级建议依次完成：

1. `chore/maven-wrapper`：添加 Maven Wrapper，统一构建入口。
2. `test/baseline`：修正并跑通现有测试，建立可信基线。
3. `chore/remote-repository`：配置远程仓库和 `main` 分支保护。
4. `ci/maven-test`：在 Pull Request 上自动执行 Maven 测试。
5. `docs/local-development`：说明数据库、环境变量和启动步骤。
6. `chore/line-endings`：增加 `.gitattributes`，统一跨平台换行符。

每完成一项，在本日志末尾追加日期、分支、提交号、验证结果和重要决定，形成项目可追踪的 Git 管理记录。

## 11. 变更记录

| 日期 | 事项 | 结果 |
| --- | --- | --- |
| 2026-08-31 | 建立 Git 初始化日志 | 完成仓库现状、首次提交方案、分支规范、Commit 规范和版本目标记录 |
| 2026-08-31 | 完善 `.gitignore` | Maven、IDE、本地配置、日志、诊断和临时文件已纳入忽略规则 |
| 2026-08-31 | 配置凭据脱敏 | 数据库密码改为通过 `DB_PASSWORD` 环境变量注入 |
