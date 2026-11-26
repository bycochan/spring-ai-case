# Checklist

- [x] package.json 含 ant-design-x-vue-next（^1.152.0），且无 x-markdown-vue；`npm ls element-plus` 无结果（连带清理 mermaid/shiki/shiki-stream/dompurify）
- [x] main.js 已引入 ant-design-x-vue-next 样式
- [x] MarkdownMessage 基于 XMarkdown：GFM/代码高亮（CodeHighlighter 含复制按钮）/LaTeX（config.extensions: Latex() + katex css）/Mermaid（包内组件）/流式动画均接入，escapeRawHtml 开启（不解析原始 HTML）
- [x] GFM 表格渲染为 a-table（边框/斑马纹/横向滚动），异常结构回退原生表格
- [x] echarts 代码块：流式骨架屏（streamStatus==='loading'）→ 图表渲染，非法 JSON 回退源码；防竞态/ResizeObserver/dispose 保留
- [x] 三个对话视图消息列表为 Bubble（用户右紫渐变、助手左白底、头像、附件、时间戳 footer）
- [x] 流式等待（content 为空且 streaming）显示"正在思考..."提示（loading + loadingRender）
- [x] 三个对话视图输入区为 Sender：Enter 发送（submitType 默认 enter）、Shift+Enter 换行、生成中自动切换停止（loading/@cancel）、占位文案不变
- [x] 附件上传/粘贴/暂存展示/失败恢复行为不变（ChatView/AgentChatView：#prefix 上传按钮 + #header 暂存区 + @paste 链路）
- [x] 思考过程以 Think 展示（流式中 loading 进行态、结束后默认收起可展开）
- [x] 工具调用以 ThoughtChain 展示（running→loading / done→success，结果 400 字截断）
- [x] AgentChatView 空态为 Welcome（欢迎语 + 能力标签）——浏览器渲染验证通过
- [x] RAGView 未选知识库时 Sender 发送禁用——浏览器验证 ant-input-disabled + textarea disabled
- [x] ThinkingBlock.vue / ToolSteps.vue 已删除，代码库无 x-markdown-vue 残留引用
- [x] useChatStream 数据流与失败恢复逻辑未被改变
- [x] `npm run build` 成功（1m11s）
- [ ] 浏览器冒烟：三个视图渲染正常（已验证）；**完整一轮流式对话未完成**——后端流式接口 500（当前 `mvn spring-boot:run` 实例 LLM 调用失败，需注入 `-Dzhipuai-api-key` 重启后端），且无头浏览器输入事件保真度不足（组件实例探查已证明 v-model/sendDisabled/onSubmit/onCancel 链路完好）；请重启后端后人工发送一条消息完成最终确认
