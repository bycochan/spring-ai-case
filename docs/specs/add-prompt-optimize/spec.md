# 对话框用户提示词优化功能 Spec

## Why
用户在聊天对话框输入的提示词往往口语化、缺乏结构，直接影响模型回复质量。现有"智能体提示词生成"链路（`AgentController.generatePrompt`，ChatModel 同步调用 GLM）已验证可行，本功能将该模式复用到对话输入区：用户写完草稿后一键优化为更清晰的提示词并直接回填，提升提问质量。

## What Changes
- 后端新增 `POST /api/chat/optimize-prompt` 接口（ChatController），业务逻辑放新建的 `PromptOptimizeService`（遵守"Controller 保持薄"约定）
- 优化调用参考 generate-prompt 模式：SystemMessage + UserMessage 经 `ChatModel.call` 调 GLM；结果要求模型返回优化后的提示词**纯文本**（非 JSON，规避既有正则解析 JSON 的脆弱性），后端仅做轻量清洗（去除 markdown 代码围栏）
- 请求体支持可选 `agentId`：聊天场景下若选定了 Agent，注入其名称/描述/系统提示词作为优化上下文，使优化结果贴合智能体角色；未传则做通用优化
- 失败不做静默降级（区别于 generate-prompt 的模板降级——此前分析确认"降级无感知"是风险点），异常返回明确错误信息，让前端可提示用户
- 前端 `frontend/src/api/index.js` 的 `chatApi` 新增 `optimizePrompt(prompt, agentId)` 方法（所有接口调用集中于此，组件内不直接用 axios）
- ChatView.vue 与 AgentChatView.vue 的 Sender 输入区新增"优化提示词"按钮（prefix 槽位，图标 + tooltip）：点击后将输入框当前内容**直接回填替换**为优化结果（用户已确认该交互方式，接受覆盖草稿的风险）
- 按钮状态：输入框为空或流式生成中（isLoading）时禁用；优化请求期间 loading 防重复点击

## Impact
- Affected specs: 无既有 spec 冲突（`adopt-ant-design-x-vue-next` 为已完成的组件迁移）
- Affected code:
  - 后端：`controller/ChatController.java`（新增接口）、`service/PromptOptimizeService.java`（新建）、复用 `AgentService.getAgentById`
  - 前端：`frontend/src/api/index.js`、`frontend/src/views/ChatView.vue`、`frontend/src/views/AgentChatView.vue`
  - 测试：`PromptOptimizeServiceTest`（新建，沿用 `@MockBean` 替换 ChatModel 的既有测试模式）

## ADDED Requirements

### Requirement: 提示词优化接口
系统 SHALL 提供 `POST /api/chat/optimize-prompt` 接口，接收 `{ prompt: string, agentId?: string }`，调用大模型将用户草稿优化为更清晰、结构化的提示词，返回 `{ optimizedPrompt: string }`。

#### Scenario: 优化成功
- **WHEN** 用户传入非空 prompt 且大模型调用成功
- **THEN** 返回 200 与优化后的提示词文本

#### Scenario: 智能体上下文优化
- **WHEN** 请求携带 agentId 且该 Agent 存在
- **THEN** 优化提示词 SHALL 注入该 Agent 的名称/描述/系统提示词作为角色上下文；agentId 不存在或不存在 Agent 时按通用优化处理

#### Scenario: 输入校验失败
- **WHEN** prompt 为空、全空白或超过长度上限（20000 字符）
- **THEN** 抛出 IllegalArgumentException 经全局异常处理器返回 400 与中文错误信息（错误体 `{error, message}` 双键），不调用大模型

#### Scenario: 大模型调用失败
- **WHEN** ChatModel 调用抛出异常或返回空结果
- **THEN** Service 抛出 IllegalStateException 经全局异常处理器返回 503 与中文错误文案（不做模板降级），异常堆栈仅入日志不透传前端

### Requirement: 对话输入区优化按钮
ChatView 与 AgentChatView 的 Sender 输入区 SHALL 新增"优化提示词"按钮，点击后调用优化接口并将返回结果直接回填替换输入框内容。

#### Scenario: 点击优化回填
- **WHEN** 输入框有草稿且用户点击优化按钮
- **THEN** 按钮进入 loading 态，请求完成后输入框内容被替换为优化结果（经既有 `setSenderValue` 可靠链路回填）并提示成功

#### Scenario: 按钮禁用态
- **WHEN** 输入框为空或处于流式生成中（isLoading）
- **THEN** 优化按钮 SHALL 禁用，避免无效请求与打断生成

#### Scenario: 优化失败提示
- **WHEN** 优化接口返回错误（网络失败/服务端 500）
- **THEN** 输入框内容保持不变，前端 SHALL 展示失败提示信息

#### Scenario: 优化响应竞态防护
- **WHEN** 优化请求返回前输入框草稿内容发生实质变化（trim 后不等）或被清空，或流式生成已开始
- **THEN** 优化结果 SHALL 静默放弃回填，保持输入框当前内容不变

#### Scenario: 发送会话携带 Agent 上下文
- **WHEN** 当前页面选定了智能体（ChatView 的 `currentAgentId` / AgentChatView 的 `currentAgent.id`）
- **THEN** 优化请求 SHALL 携带该 agentId；ChatView 未选定智能体时按仓库既有约定回退到内置 `default` 通用助手（等价于通用优化），AgentChatView 未绑定智能体时不传
