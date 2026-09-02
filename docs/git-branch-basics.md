# Git 分支基础专题

## 1. 当前项目先做什么

当前后端仓库已经执行过 `git init`，但还没有首次 Commit。此时仓库的 `master` 是一个尚未落到提交上的分支名称，还没有可供其他分支继承的历史基线。

因此，当前项目的正确顺序是：

1. 确认代码和测试可以作为项目基线。
2. 把默认分支重命名为 `main`。
3. 创建首次 Commit。
4. 推送 `main` 到远程仓库。
5. 从 `main` 创建后续任务分支。

首次 Commit 完成前，不需要为现有每个功能倒推创建分支。先建立可信基线，再开始规范的分支开发。

## 2. 分支到底是什么

Git 分支不是复制出来的另一份项目文件夹。它本质上是一个指向某个 Commit 的可移动名称。

假设 `main` 目前指向 Commit `B`：

```text
A --- B  main
```

从这里创建 `feat/user-avatar` 后，两个分支暂时指向同一个 Commit：

```text
A --- B  main、feat/user-avatar
```

在功能分支上产生两个新 Commit 后：

```text
A --- B  main
       \
        C --- D  feat/user-avatar
```

这时：

- `main` 仍然停在稳定的 `B`。
- 新功能保存在 `C`、`D`。
- 合并就是把功能分支的改动纳入 `main`。

创建分支很快，是因为 Git 主要创建一个新的指针，而不是复制整个项目。

## 3. 分支与工作区的关系

需要区分三个概念：

| 概念 | 含义 |
| --- | --- |
| 工作区 | 当前目录中实际看到和编辑的文件 |
| 暂存区 | 下一次 Commit 准备保存的文件快照 |
| 分支 | 指向一系列 Commit 历史的名称 |

分支保存的是 Commit，不会自动保存未提交代码。修改文件后只创建分支、切换分支，并不等于已经备份代码。

开始任何分支操作前先执行：

```powershell
git status
```

如果存在未提交修改，Git 可能：

- 把这些修改一起带到另一个分支；
- 因为文件冲突而拒绝切换；
- 让你误以为修改属于另一个分支。

所以养成“切换前先看 `git status`”的习惯非常重要。

## 4. 查看当前分支

查看当前所在分支：

```powershell
git branch --show-current
```

查看所有本地分支：

```powershell
git branch
```

输出中的 `*` 表示当前分支：

```text
  feat/user-avatar
* main
```

查看本地和远程分支：

```powershell
git branch -a
```

查看每个分支最近的 Commit：

```powershell
git branch -vv
```

## 5. 创建分支

### 5.1 创建并立即切换

推荐使用 `git switch`：

```powershell
git switch -c feat/user-avatar
```

其中：

- `switch` 表示切换分支。
- `-c` 表示创建新分支。
- `feat/user-avatar` 是分支名称。

这条命令等价于旧写法：

```powershell
git checkout -b feat/user-avatar
```

新项目优先学习 `git switch`，它的用途比 `checkout` 更明确。

### 5.2 只创建但不切换

```powershell
git branch feat/user-avatar
```

创建后仍停留在原分支。需要再执行：

```powershell
git switch feat/user-avatar
```

日常开发通常直接使用 `git switch -c` 更方便。

### 5.3 从指定分支创建

新功能通常必须从最新 `main` 创建：

```powershell
git switch main
git pull --ff-only
git switch -c feat/user-avatar
```

也可以明确指定起点：

```powershell
git switch -c feat/user-avatar main
```

如果从过期功能分支创建，新分支可能意外携带尚未合并的代码。

## 6. 分支如何命名

当前项目采用 `<类型>/<简短任务>` 格式：

| 类型 | 使用场景 | 示例 |
| --- | --- | --- |
| `feat` | 新功能 | `feat/user-avatar` |
| `fix` | 缺陷修复 | `fix/login-session` |
| `refactor` | 不改变行为的重构 | `refactor/error-handler` |
| `test` | 测试建设 | `test/user-service` |
| `docs` | 文档 | `docs/local-startup` |
| `chore` | 工具和仓库维护 | `chore/maven-wrapper` |
| `ci` | 持续集成 | `ci/maven-test` |

命名要求：

- 使用小写英文。
- 单词之间使用短横线 `-`。
- 名称表达任务，不使用 `dev1`、`new`、`test123` 等模糊名称。
- 一个分支只处理一项任务。
- 不在分支名中加入空格、中文或特殊符号。

## 7. 一次完整的分支开发

下面以“增加用户头像”为例。

### 7.1 更新主分支

```powershell
git switch main
git pull --ff-only
git status
```

只有 `main` 已更新且工作区干净时，才创建任务分支。

### 7.2 创建任务分支

```powershell
git switch -c feat/user-avatar
git branch --show-current
```

第二条命令应该输出：

```text
feat/user-avatar
```

### 7.3 编写并检查代码

修改完成后查看：

```powershell
git status
git diff
```

`git diff` 默认查看尚未进入暂存区的修改。

### 7.4 暂存相关文件

```powershell
git add src/main/java/com/lcq/usercenterbackend/user
git add src/test/java/com/lcq/usercenterbackend/user
git diff --cached
```

不要不经检查就提交整个工作区。`git diff --cached` 用于确认下一次 Commit 到底包含什么。

### 7.5 创建 Commit

```powershell
git commit -m "feat(user): 增加用户头像能力"
```

分支不会替代 Commit。只有创建 Commit 后，这次修改才真正进入该分支的历史。

### 7.6 推送远程分支

第一次推送：

```powershell
git push -u origin feat/user-avatar
```

`-u` 会建立本地分支与远程分支的跟踪关系。以后在该分支可以简写：

```powershell
git push
```

推送不会自动合并到 `main`，它只是把当前分支备份到远程并供协作者查看。

### 7.7 创建 Pull Request

在远程平台创建：

```text
feat/user-avatar  →  main
```

Pull Request 应说明：

- 为什么要修改；
- 修改了什么；
- 如何验证；
- 是否影响数据库或接口；
- 是否存在兼容性风险。

### 7.8 合并后清理分支

远程合并完成后：

```powershell
git switch main
git pull --ff-only
git branch -d feat/user-avatar
```

`-d` 只删除已经合并的本地分支，相对安全。

如果远程平台没有自动删除任务分支，可以执行：

```powershell
git push origin --delete feat/user-avatar
```

不要随意使用 `git branch -D`。大写 `-D` 会强制删除尚未合并的分支，可能造成 Commit 难以找回。

## 8. 在分支之间切换

切换到已有分支：

```powershell
git switch main
git switch feat/user-avatar
```

切换后，工作区文件会变为目标分支对应的版本，这是正常现象，不代表文件被 Git 无故删除。

切换前推荐：

```powershell
git status
```

如果当前修改还不适合正式提交，可以临时保存：

```powershell
git stash push -m "wip: 用户头像开发中"
git switch main
```

返回原分支后恢复：

```powershell
git switch feat/user-avatar
git stash pop
```

`stash` 只适合短期周转，不应当作为长期备份。重要进度应该创建 Commit 并推送远程分支。

## 9. 功能分支如何同步最新 main

如果功能开发期间 `main` 有了新提交，可以把最新主分支合入功能分支：

```powershell
git status
git switch main
git pull --ff-only
git switch feat/user-avatar
git merge main
```

发生冲突时：

1. 打开冲突文件，选择正确内容。
2. 删除 `<<<<<<<`、`=======`、`>>>>>>>` 冲突标记。
3. 编译并测试。
4. 暂存已解决文件。
5. 完成合并 Commit。

```powershell
git add <已解决的文件>
git status
git commit
```

`rebase` 可以获得更线性的历史，但会改写 Commit。刚开始学习时先掌握 `merge`，不要在已经多人共享的分支上随意 rebase 和强制推送。

## 10. 远程已有分支如何拉到本地

先更新远程分支信息：

```powershell
git fetch origin
git branch -a
```

创建对应的本地跟踪分支：

```powershell
git switch --track origin/feat/user-avatar
```

如果同名本地分支已经存在，直接执行：

```powershell
git switch feat/user-avatar
```

## 11. 常见错误

### 11.1 在错误分支写了代码，但还没有 Commit

如果本来应该在功能分支开发，却直接在 `main` 修改了文件，可以在当前状态创建正确分支：

```powershell
git switch -c feat/correct-task
```

未提交修改会留在工作区，后续应检查、暂存并提交到新分支。

### 11.2 在 main 上误提交了代码

先不要推送，也不要马上执行 `reset --hard`。首先从当前 Commit 创建功能分支保存成果：

```powershell
git switch -c feat/correct-task
```

之后如何恢复 `main` 取决于错误提交是否已经推送以及团队是否已经基于它开发。此时应先检查日志并制定恢复方案，不要盲目改写共享历史。

### 11.3 提示分支已经存在

```text
fatal: a branch named 'feat/user-avatar' already exists
```

说明无需再次创建，直接切换：

```powershell
git switch feat/user-avatar
```

### 11.4 切换时提示本地修改会被覆盖

说明目标分支中的同一文件与当前未提交修改冲突。先选择一种处理方式：

- 修改已经完整：创建 Commit。
- 修改需要暂存：使用 `git stash`。
- 修改确实不要：先明确文件范围，再采用恢复操作。

不要看到错误就使用强制切换，否则可能丢失工作区修改。

### 11.5 本地分支没有上游分支

第一次推送时执行：

```powershell
git push -u origin <当前分支名>
```

之后才能直接使用 `git push` 和 `git pull`。

## 12. 当前项目推荐练习

首次基线提交并推送后，可以用一个低风险文档任务练习完整流程：

```powershell
git switch main
git pull --ff-only
git switch -c docs/local-development
```

编写本地启动说明后：

```powershell
git add docs
git diff --cached
git commit -m "docs: 增加本地开发说明"
git push -u origin docs/local-development
```

然后在远程平台创建 Pull Request，合并后执行：

```powershell
git switch main
git pull --ff-only
git branch -d docs/local-development
```

这个练习会完整覆盖：创建分支、修改文件、暂存、Commit、推送、Pull Request、合并和删除分支。

## 13. 常用命令速查

```powershell
# 查看状态和当前分支
git status
git branch --show-current

# 查看分支
git branch
git branch -a
git branch -vv

# 创建并切换分支
git switch -c feat/task-name

# 切换已有分支
git switch main

# 推送新分支并设置跟踪关系
git push -u origin feat/task-name

# 更新 main
git switch main
git pull --ff-only

# 把 main 的最新修改合入功能分支
git switch feat/task-name
git merge main

# 安全删除已合并的本地分支
git branch -d feat/task-name

# 删除远程分支
git push origin --delete feat/task-name
```

最需要记住的完整循环是：

```text
更新 main → 创建任务分支 → 修改 → 检查 → Commit
→ 推送 → Pull Request → 合并 → 更新 main → 删除任务分支
```
