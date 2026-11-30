# Checklist

## 主题层
- [x] `a-config-provider` 浅色 token 生效：colorPrimary #1677ff、colorBgLayout #f5f7fa、borderRadius 8
- [x] `style.css` 无紫渐变残留、无 Vite 模板残留、无深色残留（Agent 能力标签与工作流节点类型色为语义纯色，非渐变，保留）
- [x] 设计 token 以 CSS 变量集中定义，六页引用同一套变量
- [x] Chakra Petch 已移除（import + package.json），回退 antd 默认字体栈

## 壳层（独立 WebApp 模式）
- [x] 无侧边栏；顶栏白底细底边（品牌左、横向导航右）
- [x] `/` 重定向 `/chat`；`/agents` 为 Agent 管理
- [x] 导航高亮映射：`/`、`/chat`、`/agent-chat` → 对话；`/agents` → 我的 Agents；其余对应（playwright 逐页核验）
- [x] 四页根节点高度为 `100%`（非 `100vh`），在顶栏内容区内不裁切
- [x] AgentChatView / WorkflowEditorView 返回与发布后跳转指向 `/agents`，语义与路由改版前一致

## 聊天页全屏化
- [x] ChatView：三段式全屏布局（消息流居中列 + 底部 Sender），空态 Welcome + Prompts 建议卡片
- [x] AgentChatView：同构全屏化，Agent 信息区适配；空态建议卡片已统一为官方 Prompts
- [x] 发送、流式渲染、优化按钮、竞态防护回填、附件逻辑行为不变（优化按钮失败场景已验证原文保留）

## 其余四页浅色统一
- [x] HomeView：hero/卡片/模态框深色残留清除，浅色 X 风格，功能不变
- [x] RAGView：表格/卡片/上传面板浅色适配，功能不变
- [x] MCPView：工具卡片/面板浅色适配，功能不变
- [x] WorkflowEditorView：画布/节点/配置面板浅色适配，功能不变

## 硬约束
- [x] 优先组件库组件不重复造轮子：主题走 ConfigProvider token，自定义 CSS 仅布局/氛围
- [x] 未改动业务逻辑：API 调用仍收敛 `api/index.js`
- [x] ant-design-x-vue-next 坑位未违反：Bubble 不传 `:loading`/`:loading-render`/`:content-render`，Sender 不传 `:send-disabled`，回填走 `setSenderValue`
- [x] UI 文案保持中文
- [x] `npm run build` 通过（清理 dist 后重跑）
- [x] playwright 验收：重定向/高亮/双聊天页 Prompts 回填/截图留档（`docs/specs/redesign-dark-ui/screenshots/`，共 6 张）
