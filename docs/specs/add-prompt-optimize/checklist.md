# Checklist

## 后端接口
- [x] `POST /api/chat/optimize-prompt` 接口存在且入参校验（空或超长 prompt 返回 400 中文错误，不调模型）
- [x] 业务逻辑位于 `PromptOptimizeService`，ChatController 保持薄（仅校验/调用/错误转换）
- [x] agentId 存在且 Agent 有效时，优化提示词注入 Agent 名称/描述/系统提示词上下文
- [x] 模型调用失败抛 IllegalStateException 经全局异常处理器返回 503 中文文案（错误体 {error, message} 双键），无静默模板降级
- [x] 返回结果为纯文本（已清洗 markdown 围栏），响应体为 `{ optimizedPrompt }`

## 前端
- [x] `chatApi.optimizePrompt(prompt, agentId)` 位于 `api/index.js`，组件内未直接使用 axios
- [x] ChatView.vue 与 AgentChatView.vue 均有"优化提示词"按钮（Sender prefix 槽位，图标 + tooltip）
- [x] 空输入或 isLoading 时按钮禁用
- [x] 点击优化后按钮 loading 防重复点击，成功后经 `setSenderValue` 回填替换输入框内容并提示成功
- [x] 优化失败时输入框原文保留并展示错误提示
- [x] 优化响应返回前草稿被编辑/清空或流式生成已开始时放弃回填（竞态防护）
- [x] ChatView 携带 `currentAgentId.value`，AgentChatView 携带 `currentAgent.value?.id`（无则不传）

## 测试与验证
- [x] `PromptOptimizeServiceTest` 新建且通过（成功/上下文注入/空输入/模型异常），未破坏既有测试（chat 等方法签名未改动）
- [x] `mvn test -Dzhipuai-api-key=dummy` 全量通过
- [x] 前端 dev 手动验证四类场景：空输入禁用 / 优化成功回填 / 失败提示且原文保留 / 生成中禁用
