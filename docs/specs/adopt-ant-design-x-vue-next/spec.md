# 采用 ant-design-x-vue-next 统一 AI 交互组件 Spec

## Why

官方 `@ant-design/x` 与 `@ant-design/x-markdown` 均为 React 实现（官方 FAQ 明确无 Vue 版计划），本项目为 Vue 3 + ant-design-vue，无法直接引入。当前 Markdown 渲染所用的 `x-markdown-vue` 属 element-plus-x 生态、传递依赖 element-plus，与项目组件栈不统一（表格需手工转 a-table 的根因）。采用社区续作 `ant-design-x-vue-next`（对齐官方 @ant-design/x 2.9.x API，peer 兼容 ant-design-vue ≥4 / vue ≥3.5，内置对齐 @ant-design/x-markdown 的 XMarkdown），以官方同源设计语言替换手写聊天 UI，实现组件统一并移除 element-plus 传递依赖。

## What Changes

- 依赖：新增 `ant-design-x-vue-next`（^1.152.0）；移除 `x-markdown-vue`（**BREAKING**：对 x-markdown-vue 全部 API 的依赖移除）
- 全局样式：`main.js` 引入 `ant-design-x-vue-next/dist/style.css`
- `MarkdownMessage.vue`：`x-markdown-vue` 的 `MarkdownRenderer` → 主包内置 `XMarkdown`（流式 streaming、LaTeX、Mermaid 走内置；GFM 表格与 echarts 代码块走自定义组件覆盖）；对外 props（content/streaming）保持不变
- `MarkdownTable.vue`：数据源从 "#table 插槽 VNode 子树" 改为 XMarkdown table 自定义组件入参；仍渲染 a-table（边框/斑马纹/横向滚动）
- `EchartsBlock.vue`：适配 XMarkdown code 自定义组件入参形态；流式骨架屏、失败回退源码、防竞态行为保持
- `ChatView.vue` / `AgentChatView.vue` / `RAGView.vue`：手写消息列表 → `Bubble` / `Bubble.List`；手写输入区（textarea + 发送/停止按钮）→ `Sender`；`ThinkingBlock` → `Think`；`ToolSteps` → `ThoughtChain`；`AgentChatView` 空态 → `Welcome`
- 删除 `ThinkingBlock.vue`、`ToolSteps.vue`（被 Think/ThoughtChain 取代）
- 保留 `useChatStream` 现有 SSE 数据流（不引入 useXChat/useXAgent/XRequest：后端为自定义 SSE 协议而非 OpenAI 兼容接口）
- 视觉保持现有紫色渐变主题：Bubble 以 placement/variant + 语义化样式实现，非强行套默认皮肤
- `docs/specs/chat-streaming-output.md` 为历史 spec，不修改（其 x-markdown-vue 选型结论被本 spec 取代）

## Impact

- Affected specs: docs/specs/chat-streaming-output.md（历史选型被本 spec 取代）
- Affected code:
  - `frontend/package.json`、`frontend/package-lock.json`
  - `frontend/src/main.js`（样式引入）
  - `frontend/src/components/MarkdownMessage.vue`、`MarkdownTable.vue`、`EchartsBlock.vue`
  - 删除 `frontend/src/components/ThinkingBlock.vue`、`ToolSteps.vue`
  - `frontend/src/views/ChatView.vue`、`AgentChatView.vue`、`RAGView.vue`

## ADDED Requirements

### Requirement: 依赖统一（ant-design-x-vue-next）

系统 SHALL 以 `ant-design-x-vue-next` 作为 AI 交互组件唯一来源，并 SHALL NOT 再依赖 `x-markdown-vue` 与 element-plus。

#### Scenario: 安装与清理
- **WHEN** 在 frontend 目录执行 `npm install` 与 `npm ls x-markdown-vue element-plus`
- **THEN** `package.json` 含 `ant-design-x-vue-next`；`x-markdown-vue` 与 element-plus 均无结果

#### Scenario: 全局样式
- **WHEN** 应用启动
- **THEN** Bubble/Sender/XMarkdown 等组件样式正常（引入 `ant-design-x-vue-next/dist/style.css`）

### Requirement: Markdown 渲染（XMarkdown）

`MarkdownMessage` SHALL 使用 ant-design-x-vue-next 内置的 `XMarkdown`（对齐 @ant-design/x-markdown）渲染助手回复，并保持既有能力：GFM、代码高亮、代码块复制、LaTeX 公式、Mermaid 图表、流式动画、不解析原始 HTML。

#### Scenario: 基础渲染
- **WHEN** 助手消息含标题/列表/代码块/公式/Mermaid
- **THEN** 全部正确渲染，代码块可复制、有高度上限，公式与图表正常

#### Scenario: 流式渲染
- **WHEN** `streaming=true` 且 content 逐帧增长
- **THEN** 内容以流式动画增量呈现，不整块闪烁重绘

#### Scenario: GFM 表格增强
- **WHEN** Markdown 中出现 GFM 表格
- **THEN** 渲染为 a-table（边框、斑马纹、横向滚动），异常结构回退原生表格

#### Scenario: ECharts 代码块
- **WHEN** 出 ```echarts 语言块（流式拼接中/完成/非法 JSON）
- **THEN** 分别呈现骨架屏占位 / 图表渲染（JSON.parse 直出）/ 源码回退

### Requirement: 消息气泡（Bubble / Bubble.List）

三个对话视图 SHALL 使用 `Bubble` / `Bubble.List` 展示消息：用户消息右侧、紫渐变底、含头像；助手消息左侧、白底、含 Agent 头像；附件（图片缩略图/文档 chip）与时间戳通过气泡 footer/自定义内容保留；流式等待（尚无内容）保留"正在思考..."提示。

#### Scenario: 消息展示
- **WHEN** 会话中存在用户/助手消息
- **THEN** 气泡方向、配色、头像、附件、时间与替换前一致或更优

#### Scenario: 流式等待
- **WHEN** 助手消息已创建但 content 为空且 streaming
- **THEN** 显示"正在思考..."加载提示

### Requirement: 输入区（Sender）

三个对话视图 SHALL 使用 `Sender` 替换 textarea+按钮输入区：Enter 发送、Shift+Enter 换行、placeholder 文案不变、生成中切换为停止（loading/onCancel）；附件上传按钮与暂存区（图片缩略图/文档 chip、粘贴图片上传）行为保持；RAGView 未选知识库时禁用发送。

#### Scenario: 发送与停止
- **WHEN** 输入文本后按 Enter / 生成中点击停止
- **THEN** 触发发送 / 中断保留已生成内容（等同原按钮行为）

#### Scenario: 附件
- **WHEN** 上传或粘贴图片/文档（Agent 开启附件时）
- **THEN** 暂存区展示、发送携带 fileIds、失败恢复逻辑不变

### Requirement: 思考过程（Think）

助手消息的深度思考内容 SHALL 以 `Think` 组件展示：流式思考中显示进行中状态，完成后默认收起、可展开查看。

#### Scenario: 思考折叠
- **WHEN** 助手消息含 thinking 且流结束
- **THEN** 呈现可折叠思考区块，展开显示全文

### Requirement: 工具调用过程（ThoughtChain）

MCP 工具调用过程 SHALL 以 `ThoughtChain` 展示：进行中步骤显示加载态，完成步骤显示工具名与结果摘要。

#### Scenario: 工具步骤
- **WHEN** 消息含 tools（running/done 状态）
- **THEN** ThoughtChain 按 status 渲染，结果过长截断

### Requirement: 欢迎态（Welcome）

`AgentChatView` 空会话 SHALL 使用 `Welcome` 组件展示 Agent 欢迎语与能力标签（MCP/附件/知识库）。

#### Scenario: 欢迎页
- **WHEN** 进入 AgentChatView 且无消息
- **THEN** 展示 Welcome（头像 emoji、欢迎语、能力标签）

## MODIFIED Requirements

### Requirement: 流式对话行为保持

组件替换 SHALL NOT 改变既有行为：先建空助手消息增量追加（useChatStream）、done 元数据同步 sessionId/agentId、失败撤回用户气泡并恢复输入与附件、"停止生成"保留部分内容、消息上下文/历史抽屉保持 a-timeline 实现。

#### Scenario: 发送失败恢复
- **WHEN** 请求失败
- **THEN** 用户气泡撤回、输入与附件恢复、助手气泡显示错误提示（行为同替换前）

## REMOVED Requirements

### Requirement: x-markdown-vue 渲染链路

**Reason**: 官方 @ant-design/x-markdown 为 React 实现，其生态位由 ant-design-x-vue-next 内置 XMarkdown 承接；x-markdown-vue 属 element-plus-x 生态且传递依赖 element-plus，与项目 ant-design-vue 栈冲突。
**Migration**: MarkdownMessage 改用 XMarkdown；表格/echarts 自定义渲染迁移到 XMarkdown 组件覆盖机制；`x-markdown-vue` 从依赖中移除。
