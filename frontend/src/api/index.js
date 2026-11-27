import axios from 'axios'

// 根据环境自动切换 API 地址
const API_BASE_URL = import.meta.env.PROD ? '' : 'http://localhost:8089'

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json'
  }
})

// 聊天 API
export const chatApi = {
  // 发送消息
  sendMessage(sessionId, message, knowledgeBaseId = null, enableMCP = false, agentId = null, fileIds = []) {
    return api.post('/api/chat/message', {
      sessionId,
      message,
      knowledgeBaseId,
      enableMCP,
      agentId,
      fileIds
    })
  },

  // 流式发送消息（SSE）：fetch + ReadableStream 解析事件流，支持 AbortController 中断。
  // axios 无法消费流式响应，此处单独使用 fetch；事件 data 为 JSON，type 字段区分
  // delta/thinking/tool_call/tool_result/done/error。onEvent 逐条回调，resolve 于流结束。
  // 校验类错误（响应提交前）仍为 HTTP 错误码，读取 JSON 错误体后 reject。
  async sendMessageStream(params, { onEvent, signal } = {}) {
    const response = await fetch(`${API_BASE_URL}/api/chat/message/stream`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        sessionId: params.sessionId ?? null,
        message: params.message,
        knowledgeBaseId: params.knowledgeBaseId ?? null,
        enableMCP: params.enableMCP ?? false,
        agentId: params.agentId ?? null,
        fileIds: params.fileIds ?? []
      }),
      signal
    })

    if (!response.ok) {
      let errorMessage = `请求失败（${response.status}）`
      try {
        const data = await response.json()
        errorMessage = data.error || data.message || errorMessage
      } catch {
        // 错误体非 JSON 时使用默认提示
      }
      throw new Error(errorMessage)
    }

    const reader = response.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''

    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })

      // SSE 事件以空行分隔；最后一段可能是未接收完整的事件，留待下次拼接
      const parts = buffer.split('\n\n')
      buffer = parts.pop() ?? ''
      for (const part of parts) {
        const event = parseSseEvent(part)
        if (event && onEvent) onEvent(event)
      }
    }
  },

  // 优化用户提示词（LLM 支持）：将对话输入框草稿优化为更清晰、结构化的提示词
  // 请求体: { prompt: string, agentId?: string }，返回: { optimizedPrompt: string }
  // agentId 可选（选定智能体时注入角色上下文），为空时不传该字段
  optimizePrompt(prompt, agentId = null) {
    return api.post('/api/chat/optimize-prompt', {
      prompt,
      ...(agentId ? { agentId } : {})
    })
  },

  // 获取会话历史
  getHistory(sessionId) {
    return api.get(`/api/chat/history/${sessionId}`)
  },

  // 清除会话
  clearSession(sessionId) {
    return api.delete(`/api/chat/session/${sessionId}`)
  }
}

// 解析单条 SSE 事件文本（data: 行）为 JSON 载荷
function parseSseEvent(part) {
  const dataLines = part
    .split('\n')
    .filter(line => line.startsWith('data:'))
    .map(line => line.slice(5).trim())
  if (!dataLines.length) return null
  const payload = dataLines.join('\n')
  if (!payload) return null
  try {
    return JSON.parse(payload)
  } catch {
    // 非 JSON 载荷，跳过
    return null
  }
}

// 附件 API
export const attachmentApi = {
  // 上传附件（图片或 PDF/Word/TXT 文档）
  uploadAttachment(file) {
    const formData = new FormData()
    formData.append('file', file)

    return api.post('/api/attachment/upload', formData, {
      headers: {
        'Content-Type': 'multipart/form-data'
      }
    })
  },

  // 删除附件（发送前移除时调用，释放服务端内存）
  deleteAttachment(fileId) {
    return api.delete(`/api/attachment/${fileId}`)
  },

  // 附件访问地址（供 <img> 直接展示、文档在线查看与历史回显）
  attachmentUrl(fileId) {
    return `${API_BASE_URL}/api/attachment/${fileId}`
  }
}

// RAG API
export const ragApi = {
  // 上传文档
  uploadDocument(file, knowledgeBaseId = null) {
    const formData = new FormData()
    formData.append('file', file)
    if (knowledgeBaseId) {
      formData.append('knowledgeBaseId', knowledgeBaseId)
    }
    
    return api.post('/api/rag/upload', formData, {
      headers: {
        'Content-Type': 'multipart/form-data'
      }
    })
  },

  // RAG 查询
  query(question, topK = 3) {
    return api.post('/api/rag/query', { question, topK })
  },

  // 获取所有知识库
  getAllKnowledgeBases() {
    return api.get('/api/rag/knowledge-bases')
  },

  // 创建知识库
  createKnowledgeBase(name, description) {
    return api.post('/api/rag/knowledge-base', { name, description })
  },

  // 删除知识库
  deleteKnowledgeBase(id) {
    return api.delete(`/api/rag/knowledge-base/${id}`)
  }
}

// MCP API
export const mcpApi = {
  // 注册 MCP 服务器
  registerServer(name, description, url, transportType = 'HTTP') {
    return api.post('/api/mcp/servers', {
      name,
      description,
      url,
      transportType
    })
  },

  // 获取所有服务器
  getAllServers() {
    return api.get('/api/mcp/servers')
  },

  // 删除服务器
  removeServer(serverId) {
    return api.delete(`/api/mcp/servers/${serverId}`)
  },

  // 启用/禁用服务器
  toggleServer(serverId, enabled) {
    return api.put(`/api/mcp/servers/${serverId}/toggle`, { enabled })
  },

  // 获取所有工具
  getAllTools() {
    return api.get('/api/mcp/tools')
  },

  // 获取服务器工具
  getServerTools(serverId) {
    return api.get(`/api/mcp/servers/${serverId}/tools`)
  },

  // 调用工具
  callTool(serverId, toolName, args) {
    return api.post('/api/mcp/tools/call', {
      serverId,
      toolName,
      arguments: args
    })
  }
}

// Agent API
export const agentApi = {
  // 获取所有 Agent
  getAllAgents() {
    return api.get('/api/agents')
  },

  // 根据 ID 获取 Agent
  getAgentById(id) {
    return api.get(`/api/agents/${id}`)
  },

  // 创建 Agent
  createAgent(agent) {
    return api.post('/api/agents', agent)
  },

  // 更新 Agent
  updateAgent(id, agent) {
    return api.put(`/api/agents/${id}`, agent)
  },

  // 删除 Agent
  deleteAgent(id) {
    return api.delete(`/api/agents/${id}`)
  },

  // 生成系统提示词与开场白（后端/LLM 支持）
  // 请求体: { name: string, description: string }
  // 返回示例: { systemPrompt: '...', welcomeMessage: '...' }
  generatePrompts(name, description) {
    return api.post('/api/agents/generate-prompt', { name, description })
  },

  // 从Workflow发布为Agent
  publishFromWorkflow(workflowId, agentData) {
    return api.post('/api/agents/publish-from-workflow', {
      workflowId,
      ...agentData
    })
  }
}

// Workflow API
export const workflowApi = {
  // 获取所有工作流
  getAllWorkflows() {
    return api.get('/api/workflows')
  },

  // 根据ID获取工作流
  getWorkflow(id) {
    return api.get(`/api/workflows/${id}`)
  },

  // 创建工作流
  createWorkflow(workflow) {
    return api.post('/api/workflows', workflow)
  },

  // 更新工作流
  updateWorkflow(id, workflow) {
    return api.put(`/api/workflows/${id}`, workflow)
  },

  // 删除工作流
  deleteWorkflow(id) {
    return api.delete(`/api/workflows/${id}`)
  },

  // 执行工作流
  executeWorkflow(id, input) {
    return api.post(`/api/workflows/${id}/execute`, input)
  },

  // 测试工作流
  testWorkflow(workflow, input) {
    return api.post('/api/workflows/test', { workflow, input })
  }
}

export default api
