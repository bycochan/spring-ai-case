# Tasks
- [x] Task 1: 设计系统与主题层
  - [x] SubTask 1.1: 重写 `style.css`：浅色 token（antd 蓝 #1677ff / 白底 / 灰阶文字 / 圆角阴影）、清理 Vite 模板残留
  - [x] SubTask 1.2: `App.vue` 配置 `a-config-provider` 浅色 token（colorPrimary #1677ff、colorBgLayout #f5f7fa、borderRadius 8）+ Menu 组件级 token
  - [x] SubTask 1.3: 移除 @fontsource/chakra-petch（main.js import 清理 + npm uninstall）
- [x] Task 2: 壳层重构为独立 WebApp 模式
  - [x] SubTask 2.1: App.vue 由侧边栏改为顶栏导航（品牌左 + 横向菜单右 + 全屏内容区）
  - [x] SubTask 2.2: 路由调整：`/` redirect `/chat`；HomeView 挂 `/agents`；高亮映射更新
- [x] Task 3: ChatView 重排为 X independent 三段式全屏布局（消息流居中列 + 底部 Sender），空态 Welcome + Prompts 建议，逻辑与 ant-design-x 用法不动
- [x] Task 4: AgentChatView 同 Task 3 全屏化（Agent 信息区适配顶栏形态）
- [x] Task 5: HomeView 浅色打磨（hero 区、Agent 卡片、模态框）
- [x] Task 6: RAGView + MCPView + WorkflowEditorView 浅色打磨
- [x] Task 7: 验证
  - [x] SubTask 7.1: `npm run build` 通过（首次因 CodeBuddy safe-delete shim 清空 dist 超时失败，删除 dist 后重跑通过）
  - [x] SubTask 7.2: playwright 验收：`/` 重定向 `/chat`、六页导航高亮、双聊天页 Welcome + Prompts 点击回填、优化按钮失败时原文保留、五页截图留档；无意外 console 错误
- [x] Task 8: 验证阶段回炉修复（spec 一致性）
  - [x] SubTask 8.1: ChatView Bubble 移除未定义的 `:loading-render="loadingRender"` 与 `:loading`，等待态统一由 `#content` 插槽分支渲染
  - [x] SubTask 8.2: AgentChatView 空态建议卡片由自写 div 改为官方 Prompts（key/label/description 数据，点击经 setSenderValue 回填，响应式样式同步）
  - [x] SubTask 8.3: 清除紫渐变残留：`--accent-gradient` 改 antd 蓝渐变、双聊天页用户气泡改蓝渐变；语义标签/节点类型纯色保留
  - [x] SubTask 8.4: 四页根节点 `height:100vh` 改为 `100%` 适配顶栏内容区；AgentChatView / WorkflowEditorView 的返回与发布后跳转由 `/` 改为 `/agents`，保持路由变更前的语义
  - [x] SubTask 8.5: 同步 spec 三件套勾选并沉淀 ADR 0003

# Task Dependencies
- Task 3-6 依赖 Task 1-2（已完成）
- Task 7 依赖全部任务完成
- Task 8 源于 Task 7 验证中发现的 spec 偏离，修复后重新验证通过
