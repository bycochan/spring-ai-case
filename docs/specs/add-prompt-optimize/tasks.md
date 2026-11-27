# Tasks
- [ ] Task 1: 后端提示词优化服务与接口
  - [ ] SubTask 1.1: 新建 `service/PromptOptimizeService.java`：`optimize(prompt, agentId)` 方法——agentId 存在时经 AgentService 取 Agent 注入名称/描述/系统提示词上下文；构建 SystemMessage（提示词优化专家）+ UserMessage（用户草稿 + 优化要求，要求只返回纯文本）；`ChatModel.call` 同步调用；轻量清洗返回文本（去 markdown 围栏、trim）
  - [ ] SubTask 1.2: `ChatController` 新增 `POST /api/chat/optimize-prompt`：入参校验（prompt 空白返回 400 中文错误）、调用 Service、成功返回 `{ optimizedPrompt }`、异常捕获返回 500 中文错误（不静默降级）
  - [ ] SubTask 1.3: 新建 `src/test/.../PromptOptimizeServiceTest.java`（@MockBean ChatModel 模式），覆盖：成功优化、agentId 注入上下文、prompt 空白校验、模型异常
- [ ] Task 2: 前端 API 与 ChatView 优化按钮
  - [ ] SubTask 2.1: `frontend/src/api/index.js` 的 `chatApi` 新增 `optimizePrompt(prompt, agentId)` 方法（POST /api/chat/optimize-prompt）
  - [ ] SubTask 2.2: `ChatView.vue` Sender prefix 槽位新增"优化提示词"按钮（图标 + tooltip）：disabled 逻辑（`!inputMessage.trim() || isLoading`）、loading 态防重复点击、成功后经 `setSenderValue` 回填并 `message.success`、失败 `message.error` 展示后端错误信息、请求携带 `currentAgentId.value`
- [ ] Task 3: AgentChatView 优化按钮（依赖 Task 2.1 的 API 方法）
  - [ ] SubTask 3.1: `AgentChatView.vue` 同样在 Sender prefix 槽位接入优化按钮，逻辑与 Task 2.2 一致，agentId 取 `currentAgent.value?.id`（无 Agent 时不传）
- [ ] Task 4: 验证
  - [ ] SubTask 4.1: `mvn test -Dzhipuai-api-key=dummy` 通过（JAVA_HOME 需显式注入 `D:\tools\Java\jdk-17.0.15`）
  - [ ] SubTask 4.2: 前端 dev 模式手动验证：空输入按钮禁用、有草稿点击优化成功回填、失败时提示且原文保留、流式生成中按钮禁用

# Task Dependencies
- Task 2.2 依赖 Task 1.2（接口可用）
- Task 3.1 依赖 Task 2.1（API 方法）
- Task 2.1 与 Task 1.1/1.2 可并行；Task 2.2 与 Task 3.1 在 API 方法就绪后可并行
