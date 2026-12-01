---
name: dev-pipeline
description: spring-ai-case 项目标准开发流水线，按五阶段从需求走到提交——Spec 生成、执行实施、defect-review 缺陷审查、code-review 规范审查、mvn test 与 playwright-acceptance 自动化测试、Git 提交。当用户要求走 dev-pipeline、按标准流程开发、或要求从需求到提交完整交付一个功能时使用。不用于单行小修、纯问答或只审查不开发的请求。
---

# dev-pipeline 开发流水线

按序执行五个阶段。每个阶段有明确的退出条件，全部满足才进入下一阶段；不满足则走失败回路，同一问题最多回炉 2 轮，第 3 轮仍不通过时停下向用户报告根因，不再继续循环。

## 阶段 0：需求澄清
- 探索代码库，理解需求涉及的现有实现
- 关键设计决策（交互方式、覆盖范围、接口形态等）用 AskUserQuestion 以 2-4 个选项澄清
- 范围过大时建议拆分为多个 change-id 分批交付

## 阶段 1：Spec 生成
- 在 `docs/specs/<change-id>/`（动词开头 kebab-case，与 docs/specs 下既有平铺功能文档共存）写三件套，全部中文：
  - `spec.md`：Why / What Changes（含 BREAKING 标记）/ Impact / ADDED·MODIFIED·REMOVED Requirements（每个 Requirement 带 WHEN-THEN Scenario）
  - `tasks.md`：有序、小步、可验证的任务清单 + 依赖关系
  - `checklist.md`：验收检查点
- 用 NotifyUser 请求批准；未批准则按反馈修订重提；批准后进入阶段 2

## 阶段 2：执行实施
- 用 TodoWrite 对齐 tasks.md，状态与文件勾选保持同步
- 委派子代理实施（如 general-purpose），无依赖任务在同一消息中并行派发
- 每完成一项立即勾选 tasks.md 对应复选框
- 全部任务勾选后退出；实施时遵守 AGENTS.md 约定（Controller 薄、业务在 Service、前端接口调用集中在 api/index.js、注释文案中文）

## 阶段 3：代码审查（两道串行，子代理隔离执行）
1. **defect-review**：审查 Git 变更的逻辑 bug 与安全漏洞，只报高信号缺陷（并发、数据丢失、资源/权限泄漏、注入类）。发现缺陷 → 修复 → 重审
2. **code-review**：双轴审查——Standards 轴对照 AGENTS.md 编码约定，Spec 轴对照 spec.md 场景是否漏做、做偏。发现偏离 → 修复 → 重审
- 两道均通过（无高信号缺陷、无规范与规格偏离）才进入阶段 4

## 阶段 4：自动化测试
- 后端测试（PowerShell 必须显式注入 JAVA_HOME，TRAE 终端不继承用户级变量）：

```powershell
$env:JAVA_HOME='D:\tools\Java\jdk-17.0.15'; $env:Path="$env:JAVA_HOME\bin;$env:Path"; mvn test "-Dzhipuai-api-key=dummy"
```

- 前端构建验证：`cd frontend; npm run build`
- 浏览器验收：调用 playwright-acceptance 技能，覆盖多入口冒烟 + 本需求关键场景，截图留档并判别缺陷
- 对照 checklist.md 逐项核验勾选；失败 → 修复 → 重跑失败项

## 变更同步与决策沉淀（修复后硬约束）
- 回炉修复（阶段 3/4 发现问题）或实施中任何偏离 spec 的改动完成后，必须做两件事，禁止只改代码不回写 spec：
  1. **同步更新 spec 三件套**：实现与 spec.md 不一致时回写对应 Requirement/Scenario；tasks.md 补记修复任务并勾选；checklist.md 为新行为补充检查点并核验
  2. **沉淀关键决策文档**：沿用既有 ADR 约定写入 `docs/adr/`（编号递增，如 `0002-prompt-optimize.md`），每条记录背景、被否选项、最终结论与理由（如交互方式选型、降级策略取舍、接口形态决定）；该文档随本次开发内容提交进 git
- spec 与实现不一致视为流水线未通过，不得进入阶段 5

## 阶段 5：Git 提交
- 前置硬条件：阶段 3、4 全绿、checklist.md 全部勾选、spec 三件套与实现一致且 ADR 决策已沉淀，否则禁止提交
- `git status` 与 `git diff` 审查后，add 本次交付代码与 docs/specs、docs/adr 归档文档一并提交（仍排除 `.trae/` 等非交付目录）
- 提交信息用中文 conventional commits（如 `feat: xxx——yyy`），推送到 origin main
- 推送失败（github.com:443 超时）：git 无代理配置，重试一次；仍失败则向用户报告网络原因，不盲目反复重试

## 环境备忘
- Windows PowerShell 5：命令分隔用 `;`，不支持 `&&`
- 项目端口：后端 8089，前端 dev 5173；后端运行需启动参数注入 API key，密钥不写入仓库文件
- 所有状态内存存储，重启即失
