# 独立 WebApp 模式改造：官方 Prompts 统一建议卡片、Bubble 等待态插槽化、配色去紫

本次全站浅色 X 风格改造进入验证阶段时发现三处 spec 偏离，均在同一轮修复：

1. **聊天等待态由 `#content` 插槽渲染，Bubble 不传 `:loading` / `:loading-render`。** ChatView 模板残留 `:loading-render="loadingRender"`，而 `loadingRender` 全文件未定义；AgentChatView 已注明 Bubble 内部以解构常量判断 loading 分支（挂载时冻结），传该 prop 会永久卡在 loading 态。被否选项：补一个 `loadingRender` 定义保留 props。结论：删除两个 loading props，等待态与用户/助手内容统一走 `#content` 三分支。理由：既规避未定义变量，也与组件库坑位保持一致。

2. **AgentChatView 空态建议卡片改用官方 `Prompts`。** 原为自写 `div.suggestion-card` 两列网格，功能等价但偏离 spec 中"Welcome + Prompts 建议卡片"的组件形态要求，且与 ChatView 实现不同构。被否选项：保留自写卡片并在 spec 中放宽措辞。结论：与 ChatView 一样使用 `Prompts`，数据改为 `key/label/description`，点击仍经 `setSenderValue` 回填。

3. **强调渐变与用户气泡由紫改 antd 蓝，语义纯色保留。** `style.css` 的 `--accent-gradient` 末端 `#722ed1`、双聊天页用户气泡 `#667eea → #764ba2` 均为紫渐变，与"浅色 X 风格 / antd 蓝点缀 / 无紫渐变残留"冲突。被否选项：保留紫色作为品牌元素。结论：统一改为 `#1677ff → #4096ff` 蓝渐变；Agent 能力标签的 `color="purple"` 与工作流 HTTP 节点的 `#722ed1` 属语义分类纯色，非渐变，保留。

4. **四页高度适配与跳转语义保持。** App 顶栏内容区为 `flex:1; min-height:0; overflow:hidden`，HomeView / RAGView / MCPView / WorkflowEditorView 根节点仍为 `height:100vh`，底部会被裁切；同时 AgentChatView 与 WorkflowEditorView 仍 `router.push('/')`，而 `/` 已重定向到 `/chat`，"返回"跳到了聊天页而非 Agent 管理。被否选项：在 spec 中接受这些变化。结论：根节点改 `height:100%`，跳转目标改 `/agents`。理由：保证"功能不变"约束与视觉完整。

## 后果

- 两个聊天页空态与建议卡片形态一致，后续调整只需在一处同步。
- Bubble 等待态不依赖组件内部 loading 分支，流式渲染的响应式更新更可控。
- 全站无紫渐变，视觉与 antd 蓝主色统一；语义标签色仍保留，需与"无紫"要求区分。
- 四页高度改为 `100%` 后依赖 App 内容区的确定高度，后续若调整 App 壳层需同步检查。
- 构建验证曾因 CodeBuddy safe-delete shim 清空 dist 超时失败，删除 dist 后重跑通过；属环境性问题，不需改代码。
