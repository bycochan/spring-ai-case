# Tasks

- [x] Task 1: 依赖切换与全局样式
  - [x] SubTask 1.1: frontend 目录安装 `ant-design-x-vue-next`（实际安装 ^1.152.0），卸载 `x-markdown-vue`（连带移除 element-plus 传递依赖链 106 packages）；`npm ls x-markdown-vue element-plus` 均无结果
  - [x] SubTask 1.2: `main.js` 引入 `ant-design-x-vue-next/dist/style.css`（置于 ant-design-vue reset.css 之后）
- [x] Task 2: MarkdownMessage 迁移到内置 XMarkdown
  - [x] SubTask 2.1: typings + es 源码侦察完成：自定义组件经 htmlToVNodes 注入 lang/block/content/streamStatus；code 覆盖后内置分发被替换需自行分发；LaTeX 经 `config.extensions: Latex()` 接入；table 内容经默认插槽 VNode 子树传入
  - [x] SubTask 2.2: `MarkdownMessage.vue` 重写为 XMarkdown：escapeRawHtml 开启、streaming 时 hasNextChunk+enableAnimation、components={code: CodeBlock 分发器（echarts→EchartsBlock / mermaid→包内 Mermaid / 其余→CodeHighlighter 限高 420px）、table: MarkdownTable}；对外 props 不变
  - [x] SubTask 2.3: `MarkdownTable.vue` 入参改为默认插槽 VNode 子树（useSlots），提取/a-table/回退逻辑保留
  - [x] SubTask 2.4: `EchartsBlock.vue` 入参改为 lang/content/streamStatus，流式判定 streamStatus==='loading'，渲染管线（防竞态/ResizeObserver/dispose/暗色主题/动态 import）全部保留
- [x] Task 3: ChatView 组件替换
  - [x] SubTask 3.1: 消息列表 → Bubble（v-for + 外层滚动容器；#avatar/#header（附件+Think+ThoughtChain）/#content（用户纯文本/助手 MarkdownMessage）/#footer（时间戳）槽位；styles 语义样式还原紫渐变/白底观感；loading+loadingRender 映射"正在思考..."）
  - [x] SubTask 3.2: 输入区 → Sender（v-model:value、loading/@cancel、submitType 默认 enter、send-disabled、@paste、#header 暂存区、#prefix 上传按钮、autoSize 3-6；maxlength 舍弃——SenderProps 无此 prop）
  - [x] SubTask 3.3: Think/ThoughtChain 替换；MCP 开关/上下文面板/Agent 模态框/失败恢复逻辑原样保留
- [x] Task 4: AgentChatView 组件替换
  - [x] SubTask 4.1: Bubble/Sender/Think/ThoughtChain 替换（contentRender + extraInfo 透传 streaming）
  - [x] SubTask 4.2: 空态 → Welcome（borderless + #icon 大号 emoji + #description 能力标签）；历史抽屉 a-timeline 保留
- [x] Task 5: RAGView 组件替换
  - [x] SubTask 5.1: Bubble/Sender/Think 替换；未选知识库时 disabled+send-disabled；Think 于 contentRender 内包裹渲染
- [x] Task 6: 清理与文档核对
  - [x] SubTask 6.1: 删除 `components/ThinkingBlock.vue`、`components/ToolSteps.vue`；grep 确认 src 无 x-markdown-vue/ThinkingBlock/ToolSteps 残留引用（useChatStream 注释同步为 Think）；顺带移除不再使用的依赖 mermaid/shiki/shiki-stream/dompurify（Mermaid 由 ant-design-x-vue-next 自带依赖提供）
  - [x] SubTask 6.2: README.md/AGENTS.md 无 x-markdown 相关描述需更新；docs/specs/chat-streaming-output.md 为历史 spec 按计划不修改
- [x] Task 7: 构建与冒烟验证
  - [x] SubTask 7.1: `npm run build` 通过（1m11s，仅既有 chunk 体积警告）；dev server 重启（清 vite 缓存）后三个视图渲染冒烟通过（Welcome/Sender/Bubble/禁用态均正常，无模块缺失报错）
  - [ ] SubTask 7.2: 完整流式对话浏览器冒烟：**受环境阻塞未完成**——(a) 无头浏览器输入事件保真度不足（browser_type 不触发 Vue onChange、合成 KeyboardEvent 无 keyCode，antd 以 keyCode===13 判 Enter），组件实例探查已证明 v-model/sendDisabled/onSubmit/onCancel 链路完好；(b) 当前运行的后端 `mvn spring-boot:run` 实例流式接口返回 500（LLM 调用失败，疑似未注入 API key），需以 `-Dzhipuai-api-key=<key>` 重启后端后由人工完成一轮真实对话验证

# Task Dependencies

- Task 2 ~ Task 5 依赖 Task 1（依赖安装与样式入口）
- Task 3 / Task 4 / Task 5 依赖 Task 2（MarkdownMessage 可用且接口不变），三者相互独立可并行
- Task 6 依赖 Task 3 ~ Task 5
- Task 7 依赖 Task 1 ~ Task 6
