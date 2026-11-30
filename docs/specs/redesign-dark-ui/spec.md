# Spec: redesign-dark-ui（前端 Ant Design X 独立 WebApp 模式改造）

> 注：change-id 保留 redesign-dark-ui，实际方向已经两次演进：深色科技风 → Ant Design X 浅色 → 独立 WebApp 模式（全站），以本文档为准。

## Why

1. 原紫渐变视觉为典型 AI 生成感配色，且与 antd 组件默认蓝割裂；
2. 未配置 antd `ConfigProvider` 主题 token；
3. 用户最终确认：对齐 Ant Design X 官方 playground **独立 WebApp 模式**（https://ant-design-x.antgroup.com/docs/playground/independent-cn ）——全屏聊天为主体、顶栏导航、白色精致浅色风。

## What Changes

- ADDED: 浅色设计 token 系统（白底浅灰分区、antd 蓝 #1677ff、精致圆角卡片），`ConfigProvider` 浅色 token
- MODIFIED: App 壳层由"左侧边栏"重构为"顶栏导航"（BREAKING：布局形态变更）
- MODIFIED: 路由——`/` 重定向 `/chat`（聊天成为默认主页）；HomeView（Agent 管理）挂 `/agents`（BREAKING：路由变更）
- MODIFIED: ChatView / AgentChatView 重排为 X independent 三段式全屏布局（消息流 + 底部 Sender），空态用 Welcome + Prompts 建议卡片形态
- MODIFIED: HomeView / RAGView / MCPView / WorkflowEditorView 浅色 token 打磨
- REMOVED: @fontsource/chakra-petch 字体依赖（回退 antd 默认字体栈）

## Impact

- 影响文件：`style.css`、`App.vue`、`main.js`、`router/index.js`、六个 views、`package.json`
- 不改动：业务逻辑、API 调用（仍收敛 api/index.js）、组件交互行为、ant-design-x-vue-next 组件用法
- 硬约束：优先组件库组件不重复造轮子；自定义 CSS 仅做布局、氛围与品牌元素

## Requirements

### Requirement 1: 独立 WebApp 壳层（ADDED/MODIFIED）

- WHEN 应用加载 THEN 呈顶栏（白底细底边：品牌左、横向导航右）+ 全屏内容区，无侧边栏
- WHEN 访问 `/` THEN 重定向 `/chat` 进入全屏聊天；`/agents` 为 Agent 管理列表；导航高亮随路由正确映射（`/`、`/chat`、`/agent-chat` → 对话；`/agents` → 我的 Agents）
- WHEN 全局主题 THEN antd 组件统一浅色（colorPrimary #1677ff、colorBgLayout #f5f7fa、borderRadius 8），无深色残留

### Requirement 2: 聊天页 X independent 布局（MODIFIED）

- WHEN 进入 /chat 或 /agent-chat THEN 页面为全屏三段式：消息流区域（居中限宽列）+ 底部输入区；配合全局顶栏构成完整聊天应用形态
- WHEN 会话无消息 THEN 空态呈 Welcome 欢迎语 + Prompts 建议卡片（可点击填充输入框）
- WHEN 发送消息、流式渲染、优化提示词（含竞态防护回填）、附件上传 THEN 交互行为与逻辑完全不变

### Requirement 3: 其余四页浅色统一（MODIFIED）

- WHEN 访问 /agents、/rag、/mcp、/workflow THEN 卡片/表格/面板/画布均浅色 X 风格（白卡片、#f0f0f0 细边框、antd 蓝点缀），无紫渐变与深色残留
- WHEN 操作各页功能（Agent CRUD/智能生成、RAG 上传检索、MCP 注册、工作流编辑）THEN 功能全部不变
