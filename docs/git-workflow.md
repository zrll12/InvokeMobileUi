# Git 提交与合并规范

提交格式参考 InfAnimationManager 的实际历史。该项目使用 `main` 和独立开发分支，能看到的分支历史是线性的。这里采用快进优先的合并约定，便于保持同样的历史结构。

## 提交

- 使用 `type: English summary`。标题用英文动词原形开头，简洁写明改动，末尾省略句号。需要解释动机、兼容性或迁移时，在空一行之后补提交正文。
- 沿用参考项目使用的类型。新增功能用 `feat`，修复用 `fix`，重构用 `refactor`，构建与依赖用 `build`，文档用 `docs`，维护杂项用 `chore`。
- 每次提交围绕一个可独立审查的目的。检查 `git diff --staged`，按文件或改动块暂存，保留工作区里其他任务的改动。遵循项目的忽略规则，凭据和本机配置留在本地。

示例

```text
feat: add InvokeAI server connection
fix: restore queue state after reconnect
build: pin the shared HTTP client dependency
docs: document the mobile client roadmap
```

## 分支与合并

- 以 `main` 为集成分支，功能开发从最新的 `main` 创建独立分支。分支名描述实际任务，例如 `feat/server-connection`。
- 合并前检查完整差异，并运行受影响模块的构建或测试。修改共享界面或网络层时，按影响范围检查 Android、iOS 和桌面端。在合并说明中写清变更和验证结果。
- 优先用快进保留线性历史。维护者在准备好的集成分支上可用 `git merge --ff-only <分支>`。若分支已经分叉，先同步并检查冲突，仅在开发分支由自己独占时变基。团队共用分支的历史整理方式由参与者协商。
- 每次只合并已审查的任务。合并后核对目标分支包含预期提交，再按协作需要清理已合并分支。
