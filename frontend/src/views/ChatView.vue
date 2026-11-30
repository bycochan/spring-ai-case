<template>
  <div class="chat-view">
    <!-- 顶部操作栏 -->
    <div class="toolbar">
      <div class="toolbar-left">
        <h2 class="page-title">💬 多轮对话</h2>
      </div>
      <div class="toolbar-right">
        <a-space :size="12">
          <a-tooltip title="启用 MCP 工具后，Agent 可以调用已注册的 MCP 工具">
            <div class="mcp-toggle">
              <a-switch v-model:checked="enableMCP" />
              <span class="mcp-label">启用 MCP</span>
            </div>
          </a-tooltip>
          <a-button @click="showAgentModal = true" type="default" size="large">
            <template #icon><UserOutlined /></template>
            新建对话
          </a-button>
          <a-button @click="showContextDrawer = !showContextDrawer" type="default" size="large">
            <template #icon><HistoryOutlined /></template>
            {{ showContextDrawer ? '隐藏上下文' : '查看上下文' }}
          </a-button>
          <a-popconfirm
            title="确定要清空当前会话历史吗？"
            ok-text="确定"
            cancel-text="取消"
            @confirm="clearHistory"
          >
            <a-button danger type="primary" size="large">
              <template #icon><DeleteOutlined /></template>
              清空历史
            </a-button>
          </a-popconfirm>
        </a-space>
      </div>
    </div>

    <!-- 主内容区域 -->
    <div class="content-wrapper">
      <!-- 对话卡片 -->
      <a-card class="chat-card" :bordered="false" :class="{ 'with-context': showContextDrawer }">
        <div class="messages-container" ref="messagesContainer">
          <div class="messages-inner">
            <!-- 空态欢迎区：Welcome 渐变大标题 + Prompts 建议卡片（点击经 setSenderValue 回填输入框） -->
            <div v-if="messages.length === 0" class="chat-welcome">
              <Welcome variant="borderless" class="welcome-hero">
                <template #icon>
                  <div class="welcome-logo">◉</div>
                </template>
                <template #title>
                  <span class="welcome-title gradient-text">你好，我是 Spring AI Agent</span>
                </template>
                <template #description>
                  <span class="welcome-desc">
                    基于智谱 GLM 的企业级 AI 助手，支持多轮对话、知识库检索与 MCP 工具调用。
                    从下方建议开始，或直接输入你的问题。
                  </span>
                </template>
              </Welcome>
              <Prompts
                class="welcome-prompts"
                title="试试这样问"
                wrap
                :items="welcomePrompts"
                @item-click="onPromptClick"
              />
            </div>

            <!-- 消息列表：每条消息一个 Bubble，左右布局由 placement 控制（仍使用外层容器滚动） -->
          <div v-for="(msg, index) in messages" :key="index" class="message-item">
            <Bubble
              :placement="msg.role === 'user' ? 'end' : 'start'"
              variant="filled"
              shape="corner"
              :content="msg.content"
              :styles="bubbleStyles(msg)"
            >
              <!-- 头像槽位：保持原有头像素材与配色 -->
              <template #avatar>
                <a-avatar
                  :size="48"
                  :class="['chat-avatar', msg.role === 'user' ? 'chat-avatar-user' : 'chat-avatar-assistant']"
                >
                  {{ msg.role === 'user' ? '👤' : '🤖' }}
                </a-avatar>
              </template>

              <!-- 头部槽位：用户消息附件区 / 助手消息深度思考与工具调用过程 -->
              <template #header>
                <div v-if="msg.attachments && msg.attachments.length" class="bubble-attachments">
                  <a-image-preview-group>
                    <a-image
                      v-for="att in imageAttachments(msg)"
                      :key="att.fileId"
                      :src="attachmentApi.attachmentUrl(att.fileId)"
                      :fallback="IMAGE_FALLBACK"
                      :width="120"
                      :height="90"
                      class="message-image"
                    />
                  </a-image-preview-group>
                  <a
                    v-for="att in documentAttachments(msg)"
                    :key="att.fileId"
                    class="message-doc-chip"
                    :href="attachmentApi.attachmentUrl(att.fileId)"
                    target="_blank"
                    rel="noopener"
                  >
                    <FileTextOutlined />
                    <span class="doc-chip-name">{{ att.fileName }}</span>
                  </a>
                </div>
                <!-- 深度思考折叠块：流式中呈进行态，结束后默认收起、可展开 -->
                <Think
                  v-if="msg.role !== 'user' && msg.thinking"
                  class="bubble-think"
                  :loading="!!msg.streaming"
                  :default-expanded="false"
                  :title="msg.streaming ? '正在深度思考...' : '已深度思考（点击展开）'"
                >
                  {{ msg.thinking }}
                </Think>
                <!-- 工具调用链：运行中 loading、完成 success，结果文本过长时截断 -->
                <ThoughtChain
                  v-if="msg.role !== 'user' && msg.tools && msg.tools.length"
                  class="bubble-tools"
                  :items="toolChainItems(msg)"
                />
              </template>

              <!-- 内容槽位：等待态/用户纯文本/助手 Markdown 三分支（分支条件读取 msg 响应式状态） -->
              <template #content>
                <span
                  v-if="msg.role !== 'user' && !msg.content && msg.streaming"
                  class="stream-waiting"
                >
                  <LoadingOutlined spin /> 正在思考...
                </span>
                <span v-else-if="msg.role === 'user'">{{ msg.content }}</span>
                <MarkdownMessage v-else :content="msg.content" :streaming="!!msg.streaming" />
              </template>

              <!-- 底部槽位：时间戳 -->
              <template #footer>
                <span class="message-time">
                  <ClockCircleOutlined />
                  {{ formatTime(msg.timestamp) }}
                </span>
              </template>
            </Bubble>
          </div>
          </div>
        </div>
        <div class="input-area">
          <div class="input-inner">
          <!-- Sender：header 放附件暂存区，prefix 放上传按钮；loading 时自动切换为停止按钮。
               发送可用性由组件内部守卫（内容非空且非生成中）驱动，勿传 send-disabled——
               该 prop 经上下文透传时存在渲染不同步问题，会导致按钮卡在禁用态无法发送 -->
          <Sender
            ref="senderRef"
            v-model:value="inputMessage"
            :loading="isLoading"
            :placeholder="inputPlaceholder"
            :auto-size="{ minRows: 3, maxRows: 6 }"
            @submit="onSubmit"
            @cancel="stopStream"
            @paste="handlePaste"
            class="chat-sender"
          >
            <!-- 附件暂存区：FileCardList 官方卡片列表（响应式 items），空时隐藏。
                 注：Attachments 内部 FileList 存在 items 解构冻结缺陷（卡片永不渲染），故卡片改由
                 导出的 FileCardList 展示 -->
            <template #header>
              <div v-if="attachmentEnabled && pendingAttachments.length > 0" class="chat-attachments">
                <FileCardList
                  :items="attachmentItems"
                  :removable="isRemovable"
                  overflow="scrollX"
                  @remove="onAttachmentRemove"
                />
              </div>
            </template>

            <!-- 上传按钮：Attachments children 模式作为上传触发器（antd Upload 原生接管点击与拖拽，
                 不走 ref.select 链路），跟随当前 Agent 的附件能力开关 -->
            <template #prefix>
              <Attachments
                v-if="attachmentEnabled"
                :accept="UPLOAD_ACCEPT"
                :before-upload="handleUploadSelect"
              >
                <a-tooltip title="上传附件（图片/PDF/Word/TXT，单个 ≤10MB，最多 5 个）">
                  <a-button
                    size="large"
                    class="upload-button"
                    :disabled="isLoading || pendingAttachments.length >= MAX_ATTACHMENT_COUNT"
                  >
                    <template #icon><PaperClipOutlined /></template>
                  </a-button>
                </a-tooltip>
              </Attachments>

              <!-- 优化提示词按钮：调用后端 LLM 将输入框草稿优化后直接回填替换 -->
              <a-tooltip title="优化提示词">
                <a-button
                  type="text"
                  class="optimize-button"
                  :disabled="promptOptimizeDisabled"
                  :loading="optimizingPrompt"
                  @click="onOptimizePrompt"
                >
                  <template #icon><BulbOutlined /></template>
                </a-button>
              </a-tooltip>
            </template>
          </Sender>
          </div>
        </div>
      </a-card>
      <!-- 右侧上下文面板 -->
      <transition name="slide-fade">
        <div v-if="showContextDrawer" class="context-panel">
          <div class="context-header">
            <h3>📋 消息上下文</h3>
            <a-tag color="blue">{{ messages.length }} 条消息</a-tag>
          </div>
          <div class="context-content">
            <a-timeline>
              <a-timeline-item
                v-for="(msg, index) in messages"
                :key="index"
                :color="msg.role === 'user' ? 'blue' : 'green'"
              >
                <template #dot>
                  <span class="timeline-icon">{{ msg.role === 'user' ? '👤' : '🤖' }}</span>
                </template>
                <div class="context-message">
                  <div class="context-message-header">
                    <span class="context-role">{{ msg.role === 'user' ? '用户' : 'AI助手' }}</span>
                    <span class="context-time">{{ formatTime(msg.timestamp) }}</span>
                  </div>
                  <div class="context-images" v-if="msg.attachments && msg.attachments.length">
                    <img
                      v-for="att in imageAttachments(msg)"
                      :key="att.fileId"
                      :src="attachmentApi.attachmentUrl(att.fileId)"
                      class="context-image"
                    />
                    <a
                      v-for="att in documentAttachments(msg)"
                      :key="att.fileId"
                      class="message-doc-chip context-doc-chip"
                      :href="attachmentApi.attachmentUrl(att.fileId)"
                      target="_blank"
                      rel="noopener"
                    >
                      <FileTextOutlined />
                      <span class="doc-chip-name">{{ att.fileName }}</span>
                    </a>
                  </div>
                  <div class="context-message-content" v-if="msg.content">{{ msg.content }}</div>
                </div>
              </a-timeline-item>
            </a-timeline>
            <a-empty v-if="messages.length === 0" description="暂无消息" />
          </div>
        </div>
      </transition>
    </div>
    <!-- Agent 选择模态框 -->
    <a-modal
      v-model:open="showAgentModal"
      title="配置 Agent 开始新对话"
      @ok="handleSelectAgent"
      @cancel="showAgentModal = false"
      width="800px"
      okText="开始对话"
      cancelText="取消"
    >
      <div class="config-section">
        <h4>1. 选择 Agent</h4>
        <div class="agent-list">
          <a-row :gutter="[16, 16]">
            <a-col
              v-for="agent in agents"
              :key="agent.id"
              :span="12"
            >
              <div
                :class="['agent-card', { 'selected': selectedAgentId === agent.id }]"
                @click="selectedAgentId = agent.id"
              >
                <div class="agent-header">
                  <span class="agent-avatar">{{ agent.avatar }}</span>
                  <div class="agent-info">
                    <div class="agent-name">{{ agent.name }}</div>
                    <a-tag v-if="agent.isDefault" color="blue" size="small">默认</a-tag>
                    <a-tag v-if="agent.enableMCP" color="green" size="small">MCP</a-tag>
                  </div>
                </div>
                <div class="agent-description">{{ agent.description }}</div>
              </div>
            </a-col>
          </a-row>
        </div>

        <a-divider />

        <h4>2. 选择知识库（可选）</h4>
        <a-select
          v-model:value="selectedKnowledgeBaseId"
          placeholder="不选择知识库则使用纯对话模式"
          allow-clear
          style="width: 100%"
        >
          <a-select-option value="">不使用知识库</a-select-option>
          <a-select-option v-for="kb in knowledgeBases" :key="kb.id" :value="kb.id">
            📚 {{ kb.name }} ({{ kb.documentCount }} 个文档)
          </a-select-option>
        </a-select>
        <div v-if="selectedKnowledgeBaseId" style="margin-top: 8px">
          <a-alert
            message="启用知识库后，AI 将基于知识库内容回答问题"
            type="info"
            show-icon
          />
        </div>
      </div>
    </a-modal>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import {
  UserOutlined,
  DeleteOutlined,
  ClockCircleOutlined,
  LoadingOutlined,
  HistoryOutlined,
  PaperClipOutlined,
  FileTextOutlined,
  BulbOutlined
} from '@ant-design/icons-vue'
// 发送/停止图标已移除：Sender 组件自带发送与停止按钮
import { chatApi, agentApi, ragApi, attachmentApi } from '../api'
import { message } from 'ant-design-vue'
import { useAttachmentUpload, MAX_ATTACHMENT_COUNT, UPLOAD_ACCEPT, IMAGE_FALLBACK } from '../composables/useAttachmentUpload'
import { useChatStream } from '../composables/useChatStream'
import MarkdownMessage from '../components/MarkdownMessage.vue'
// ant-design-x 组件：Bubble 消息气泡 / Sender 输入框 / Think 深度思考 / ThoughtChain 工具调用链
// / Attachments 上传触发器 / FileCardList 附件卡片列表
import { Attachments, Bubble, FileCardList, Sender, Think, ThoughtChain } from 'ant-design-x-vue-next'
// 空态欢迎区组件（新增，独立导入避免触碰既有导入行）：Welcome 欢迎主体 / Prompts 建议卡片
import { Prompts, Welcome } from 'ant-design-x-vue-next'

const route = useRoute()
const { start: startStream, stop: stopStream } = useChatStream()
const messages = ref([])
const inputMessage = ref('')
const isLoading = ref(false)
const sessionId = ref(null)
const messagesContainer = ref(null)
const enableMCP = ref(false)
const agents = ref([])
const selectedAgentId = ref(null)
const currentAgentId = ref(null)
const showAgentModal = ref(false)
const showContextDrawer = ref(false)
const knowledgeBases = ref([])
const selectedKnowledgeBaseId = ref(null)
const currentKnowledgeBaseId = ref(null)

// 附件上传能力：跟随当前 Agent 的功能配置（未指定时为 default Agent）
const attachmentEnabled = computed(() => {
  const agentId = currentAgentId.value || 'default'
  const agent = agents.value.find(a => a.id === agentId)
  return !!agent?.enableImageUpload
})

const {
  pendingAttachments,
  uploadingCount,
  removeAttachment,
  handlePaste,
  handleUploadSelect,
  getFileIds,
  restoreAttachments,
  clear: clearAttachments
} = useAttachmentUpload(attachmentEnabled)

// 气泡/上下文面板中的附件渲染：图片走缩略图，文档走文件名链接
const imageAttachments = (msg) => (msg.attachments || []).filter(att => att.isImage)
const documentAttachments = (msg) => (msg.attachments || []).filter(att => !att.isImage)

// 暂存条目 → FileCardList 受控 items（平铺 FileCard 字段）：上传中显示加载态，图片携带预览地址
const attachmentItems = computed(() => pendingAttachments.value.map(att => ({
  key: att.key,
  name: att.fileName,
  type: att.isImage ? 'image' : 'file',
  src: att.isImage ? att.url || undefined : undefined,
  loading: !!att.uploading
})))

// 卡片移除按钮可见性：上传中的条目不可移除
const isRemovable = (item) => {
  const target = pendingAttachments.value.find(att => att.key === item.key)
  return !!target && !target.uploading
}

// FileCardList 卡片移除：按 key 映射回暂存条目，复用统一移除逻辑（同步删除服务端附件）
const onAttachmentRemove = (item) => {
  const target = pendingAttachments.value.find(att => att.key === item.key)
  if (target) removeAttachment(target)
}

// 工具结果统一以 JSON 文本展示，过长时截断（沿用原工具步骤组件的逻辑）
const formatResult = (result) => {
  const text = typeof result === 'string' ? result : JSON.stringify(result)
  return text.length > 400 ? text.slice(0, 400) + '…' : text
}

// 工具调用过程映射为 ThoughtChain 节点：运行中 loading、完成 success
const toolChainItems = (msg) =>
  (msg.tools || []).map((t, i) => ({
    key: String(i),
    title: t.status === 'running' ? `正在调用工具 ${t.tool}...` : t.tool,
    status: t.status === 'running' ? 'loading' : 'success',
    content: t.status === 'done' && t.result !== undefined ? formatResult(t.result) : undefined
  }))
// 气泡语义样式：用户蓝渐变白字、助手白底阴影、18px 圆角 + 顶部收角
const bubbleStyles = (msg) => {
  const base = {
    root: { columnGap: '18px' },
    body: { maxWidth: '75%' }
  }
  if (msg.role === 'user') {
    return {
      ...base,
      content: {
        background: 'linear-gradient(135deg, #1677ff 0%, #4096ff 100%)',
        color: '#fff',
        padding: '18px 24px',
        borderRadius: '18px',
        borderTopRightRadius: '6px',
        boxShadow: '0 2px 10px rgba(22, 119, 255, 0.25)',
        fontSize: '17px',
        lineHeight: 1.8,
        whiteSpace: 'pre-wrap'
      }
    }
  }
  return {
    ...base,
    content: {
      background: '#fff',
      padding: '18px 24px',
      borderRadius: '18px',
      borderTopLeftRadius: '6px',
      boxShadow: '0 2px 10px rgba(0, 0, 0, 0.08)',
      fontSize: '17px',
      lineHeight: 1.8,
      whiteSpace: 'pre-wrap'
    }
  }
}

// 输入框占位文案
const inputPlaceholder = computed(() =>
  attachmentEnabled.value
    ? '输入消息... (Enter 发送, Shift+Enter 换行，可直接粘贴图片)'
    : '输入消息... (Enter 发送, Shift+Enter 换行)'
)

// Sender 实例引用：用于程序化清空/回填输入框
const senderRef = ref(null)

// 定位 Sender 内部的原生 textarea（组件内部值经真实 input 事件同步，链路可靠）
const getSenderTextarea = () => senderRef.value?.nativeElement?.querySelector('textarea') || null

// 程序化清空输入框：focus + 全选 + execCommand('delete')，经真实 input 事件驱动组件内部值同步。
// 直接写 v-model（inputMessage.value = ''）在子组件侧存在渲染不同步问题，仅在 execCommand 失效时兜底
const clearSender = () => {
  const textarea = getSenderTextarea()
  if (!textarea || !textarea.value) return
  textarea.focus()
  textarea.select()
  if (!document.execCommand('delete')) inputMessage.value = ''
}

// 程序化回填输入框（发送失败恢复）：全选后以 insertText 整体替换
const setSenderValue = (text) => {
  inputMessage.value = text
  const textarea = getSenderTextarea()
  if (!textarea) return
  textarea.focus()
  textarea.select()
  if (!document.execCommand('insertText', false, text)) inputMessage.value = text
}

// 提示词优化请求进行中标记：按钮 loading 防重复点击
const optimizingPrompt = ref(false)

// 优化按钮禁用态：草稿为空或流式生成中禁用；优化请求期间不套用禁用判断（按钮已呈 loading 态防重复点击）
const promptOptimizeDisabled = computed(() => {
  if (optimizingPrompt.value) return false
  return !inputMessage.value.trim() || isLoading.value
})

// 点击优化提示词：成功后经 setSenderValue 可靠链路直接回填替换输入框草稿；
// 失败提示后端中文错误信息，输入框原文保持不变。当前选定 Agent 时请求携带 agentId
const onOptimizePrompt = async () => {
  const draft = inputMessage.value.trim()
  if (!draft || isLoading.value || optimizingPrompt.value) return
  optimizingPrompt.value = true
  try {
    const response = await chatApi.optimizePrompt(draft, currentAgentId.value)
    // 竞态防护：优化期间草稿已被编辑/清空或流式生成已开始时，放弃回填避免覆盖最新内容
    if (isLoading.value || inputMessage.value.trim() !== draft) return
    setSenderValue(response.data.optimizedPrompt)
    message.success('提示词已优化')
  } catch (error) {
    console.error('提示词优化失败:', error)
    message.error(error.response?.data?.message || '提示词优化失败，请稍后重试')
  } finally {
    optimizingPrompt.value = false
  }
}

// 切换 Agent 后若新 Agent 未开启附件上传，清空暂存区并释放服务端附件
watch(attachmentEnabled, (enabled) => {
  if (!enabled && pendingAttachments.value.length > 0) {
    pendingAttachments.value.forEach(att => {
      if (att.fileId) attachmentApi.deleteAttachment(att.fileId).catch(() => {})
    })
    clearAttachments()
  }
})

// 加载所有 Agent
const loadAgents = async () => {
  try {
    const response = await agentApi.getAllAgents()
    agents.value = response.data
    // 默认选中第一个 Agent
    if (agents.value.length > 0) {
      selectedAgentId.value = agents.value[0].id
    }
  } catch (error) {
    console.error('加载 Agent 列表失败:', error)
    message.error('加载 Agent 列表失败')
  }
}

// 加载知识库列表
const loadKnowledgeBases = async () => {
  try {
    const response = await ragApi.getAllKnowledgeBases()
    knowledgeBases.value = response.data
  } catch (error) {
    console.error('加载知识库列表失败:', error)
  }
}
// 处理选择 Agent
const handleSelectAgent = () => {
  if (!selectedAgentId.value) {
    message.warning('请选择一个 Agent')
    return
  }

  // 创建新对话
  sessionId.value = generateSessionId()
  currentAgentId.value = selectedAgentId.value
  currentKnowledgeBaseId.value = selectedKnowledgeBaseId.value || null
  messages.value = []
  showAgentModal.value = false

  // 显示开场白
  const selectedAgent = agents.value.find(a => a.id === selectedAgentId.value)
  if (selectedAgent && selectedAgent.welcomeMessage) {
    messages.value.push({
      role: 'assistant',
      content: selectedAgent.welcomeMessage,
      timestamp: Date.now()
    })
    scrollToBottom()
  }

  // 如果 Agent 启用了 MCP，自动开启 MCP 开关
  if (selectedAgent && selectedAgent.enableMCP) {
    enableMCP.value = true
  }

  let successMessage = `已切换到 ${selectedAgent.name}`
  if (currentKnowledgeBaseId.value) {
    const selectedKB = knowledgeBases.value.find(kb => kb.id === currentKnowledgeBaseId.value)
    if (selectedKB) {
      successMessage += ` + 知识库: ${selectedKB.name}`
    }
  }
  message.success(successMessage)
}

// 生成会话ID
const generateSessionId = () => {
  return 'session_' + Date.now() + '_' + Math.random().toString(36).substr(2, 9)
}

// 格式化时间
const formatTime = (timestamp) => {
  const date = new Date(timestamp)
  return date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
}

// 滚动到底部
const scrollToBottom = () => {
  nextTick(() => {
    if (messagesContainer.value) {
      messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight
    }
  })
}

// Sender 提交回调：Enter 发送 / Shift+Enter 换行由默认 submitType 处理。
// 消息文本以回调参数（组件内部值，始终同步）为准，不读取 inputMessage；
// 发送可用性由组件内部守卫（内容非空且非生成中）保证，勿依赖 send-disabled
const onSubmit = (rawMessage) => {
  const userMessage = String(rawMessage ?? '').trim()
  if (!userMessage) return
  if (uploadingCount.value > 0) {
    message.warning('附件上传中，请稍候')
    return
  }
  sendMessage(userMessage)
  clearSender()
}
// 发送消息（流式）：先建空助手消息，事件增量追加，打字机模式
const sendMessage = async (userMessage) => {
  if (isLoading.value || !userMessage) return

  const fileIds = getFileIds()
  const userMsgIndex = messages.value.length

  // 发送前保存暂存条目快照：用于气泡展示与发送失败后的恢复
  const savedAttachments = pendingAttachments.value.map(item => ({ ...item }))

  // 添加用户消息（含附件）
  messages.value.push({
    role: 'user',
    content: userMessage,
    attachments: savedAttachments.filter(item => item.fileId),
    timestamp: Date.now()
  })

  // 清空附件暂存区（输入框已由 onSubmit 经内部值同步清空）
  clearAttachments()

  scrollToBottom()
  isLoading.value = true

  // 先建空助手消息，流式增量直接写入该对象
  const assistantMsg = {
    role: 'assistant',
    content: '',
    thinking: '',
    tools: [],
    streaming: true,
    timestamp: Date.now()
  }
  messages.value.push(assistantMsg)
  scrollToBottom()

  try {
    const meta = await startStream(
      {
        sessionId: sessionId.value,
        message: userMessage,
        knowledgeBaseId: currentKnowledgeBaseId.value,
        enableMCP: enableMCP.value,
        agentId: currentAgentId.value,
        fileIds
      },
      assistantMsg,
      { onUpdate: scrollToBottom }
    )

    // done 元数据同步会话与 Agent
    if (meta?.sessionId) {
      sessionId.value = meta.sessionId
    }
    if (meta?.agentId) {
      currentAgentId.value = meta.agentId
    }
    // 新会话开场白已在选择 Agent 时本地展示，无需重复推送
  } catch (error) {
    console.error('发送消息失败:', error)
    // 服务端已回滚本轮用户消息：撤回用户气泡并恢复输入与附件，便于重试
    messages.value.splice(userMsgIndex, 1)
    const errorText = '抱歉，' + (error.message || '发送消息时出现错误，请稍后重试')
    if (assistantMsg.content) {
      // 已有部分内容：保留并标注可能不完整
      assistantMsg.content += '\n\n*（回复生成中断，以上内容可能不完整）*'
    } else {
      assistantMsg.content = errorText
    }
    setSenderValue(userMessage)
    restoreAttachments(savedAttachments)
  } finally {
    isLoading.value = false
    assistantMsg.streaming = false
  }
}
// 新建对话
const newConversation = () => {
  sessionId.value = generateSessionId()
  messages.value = []
}

// 清空历史
const clearHistory = async () => {
  if (!sessionId.value || messages.value.length === 0) return

  try {
    await chatApi.clearSession(sessionId.value)
    messages.value = []
  } catch (error) {
    console.error('清空历史失败:', error)
  }
}

onMounted(async () => {
  await loadAgents()
  await loadKnowledgeBases()
  sessionId.value = generateSessionId()

  // 从 URL 参数初始化配置
  const { agentId, knowledgeBaseId, enableMCP: mcpParam } = route.query

  if (agentId) {
    // 使用指定的 Agent
    currentAgentId.value = agentId
    const agent = agents.value.find(a => a.id === agentId)

    if (agent) {
      // 显示开场白
      if (agent.welcomeMessage) {
        messages.value.push({
          role: 'assistant',
          content: agent.welcomeMessage,
          timestamp: Date.now()
        })
      }

      // 设置 MCP
      if (mcpParam === '1' || agent.enableMCP) {
        enableMCP.value = true
      }

      // 设置知识库
      if (knowledgeBaseId) {
        currentKnowledgeBaseId.value = knowledgeBaseId
      }

      message.success(`欢迎使用 ${agent.name}`)
    }
  } else {
    // 使用默认 Agent
    currentAgentId.value = 'default'
  }
})

// ===== 空态欢迎区（纯 UI 新增，不改动任何既有逻辑）=====
// 建议卡片数据：label 为短标题，description 为点击后回填输入框的完整提示词
const welcomePrompts = [
  { key: 'prompt-explain', icon: '💡', label: '解释一个概念', description: '请用通俗的语言解释什么是大语言模型（LLM），并举例说明它的典型应用场景。' },
  { key: 'prompt-write', icon: '✍️', label: '帮我写一段文案', description: '请为智能客服助手产品写一段发布会开场文案，要求简洁、有吸引力。' },
  { key: 'prompt-code', icon: '🧩', label: '分析一段代码', description: '请帮我分析一段代码的功能与潜在问题，并给出优化建议，代码我稍后贴给你。' },
  { key: 'prompt-plan', icon: '🚀', label: '制定学习计划', description: '我想系统学习 Spring AI 与 AI Agent 开发，请帮我制定一份为期四周的学习计划。' }
]

// 点击建议卡片：将完整提示词经既有 setSenderValue 链路回填输入框，聚焦后可直接编辑或发送
const onPromptClick = (info) => {
  const text = info?.data?.description
  if (text) setSenderValue(text)
}
</script>

<style scoped>
.chat-view {
  height: 100%;
  width: 100%;
  display: flex;
  flex-direction: column;
  padding: 0;
  gap: 0;
  overflow: hidden;
}

/* 顶部操作栏：白底工具条（品牌与导航由全局顶栏承载，此处仅保留会话操作） */
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 24px;
  background: var(--bg-deep);
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
}

.toolbar-left {
  display: flex;
  align-items: center;
}

.page-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-1);
}

.toolbar-right {
  display: flex;
  align-items: center;
}

.mcp-toggle {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 16px;
  background: var(--accent-soft);
  border-radius: 8px;
}

.mcp-label {
  font-size: 14px;
  color: var(--text-1);
  font-weight: 500;
}

.content-wrapper {
  flex: 1;
  display: flex;
  gap: 0;
  min-height: 0;
  background: var(--bg-base);
}

.chat-card {
  flex: 1;
  display: flex;
  flex-direction: column;
  box-shadow: none;
  border-radius: 0;
  overflow: hidden;
  min-height: 0;
  transition: all 0.3s ease;
}

.chat-card.with-context {
  flex: 0 0 65%;
}

.chat-card :deep(.ant-card-body) {
  flex: 1;
  display: flex;
  flex-direction: column;
  padding: 0;
  overflow: hidden;
  height: 100%;
}

/* 消息流：浅色底滚动容器，内容居中限宽 900px（与底部输入区同宽） */
.messages-container {
  flex: 1;
  overflow-y: auto;
  padding: 32px 24px;
  background: var(--bg-base);
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.messages-inner {
  width: 100%;
  max-width: 900px;
  margin: 0 auto;
  flex: 1;
  display: flex;
  flex-direction: column;
}

.messages-container::-webkit-scrollbar {
  width: 8px;
}

.messages-container::-webkit-scrollbar-track {
  background: transparent;
}

.messages-container::-webkit-scrollbar-thumb {
  background: rgba(0, 0, 0, 0.16);
  border-radius: 4px;
}

.messages-container::-webkit-scrollbar-thumb:hover {
  background: rgba(0, 0, 0, 0.28);
}

/* 空态欢迎区：Welcome 渐变大标题 + Prompts 建议卡片，垂直居中 */
.chat-welcome {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 40px;
  padding: 24px 0 48px;
}

.welcome-hero {
  flex-direction: column;
  gap: 12px;
  text-align: center;
}

.welcome-logo {
  width: 72px;
  height: 72px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 34px;
  color: var(--accent);
  background: var(--accent-soft);
  border: 1px solid var(--accent-glow);
  border-radius: 20px;
  margin-bottom: 4px;
}

.welcome-hero :deep(.ant-welcome-title) {
  margin: 0;
}

.welcome-title {
  font-size: 34px;
  font-weight: 700;
  line-height: 1.35;
}

.welcome-hero :deep(.ant-welcome-description) {
  max-width: 560px;
}

.welcome-desc {
  font-size: 15px;
  color: var(--text-2);
  line-height: 1.7;
}

/* 建议卡片（Prompts）：横向排布，白底圆角、hover 浮起 */
.welcome-prompts {
  width: 100%;
}

.welcome-prompts :deep(.ant-prompts-title) {
  text-align: center;
  color: var(--text-2);
  font-weight: 500;
}

.welcome-prompts :deep(.ant-prompts-list-wrap) {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 12px;
}

.welcome-prompts :deep(.ant-prompts-item) {
  width: 216px;
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-sm);
  transition: box-shadow 0.25s ease, transform 0.25s ease, border-color 0.25s ease;
}

.welcome-prompts :deep(.ant-prompts-item:hover) {
  transform: translateY(-3px);
  border-color: var(--accent-glow);
  box-shadow: var(--shadow-md);
}

.welcome-prompts :deep(.ant-prompts-icon) {
  font-size: 20px;
}

.welcome-prompts :deep(.ant-prompts-label) {
  color: var(--text-1);
  font-weight: 600;
}

.welcome-prompts :deep(.ant-prompts-desc) {
  color: var(--text-2);
  font-size: 13px;
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* 消息行：仅保留间距与入场动画，左右布局交由 Bubble 的 placement 控制 */
.message-item {
  margin-bottom: 32px;
  animation: fadeIn 0.4s ease;
}

@keyframes fadeIn {
  from {
    opacity: 0;
    transform: translateY(15px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

/* Bubble 头像槽位样式 */
.chat-avatar {
  box-shadow: var(--shadow-sm);
  font-size: 26px;
}

.chat-avatar-assistant {
  background: var(--panel);
  border: 2px solid var(--border);
}

.chat-avatar-user {
  background: linear-gradient(135deg, var(--accent) 0%, var(--accent-2) 100%);
  border-color: transparent;
}

/* Bubble 头部槽位：附件区与思考/工具链的间距 */
.bubble-attachments {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}

.bubble-think {
  margin-bottom: 8px;
}

.bubble-tools {
  margin-bottom: 8px;
}

/* 流式等待提示（首个增量尚未到达时的加载态） */
.stream-waiting {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--text-3);
}

/* 消息时间戳（Bubble footer 槽位，间距由 Bubble 自带的 footer margin 提供） */
.message-time {
  font-size: 14px;
  color: var(--text-3);
  padding: 0 12px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
/* 底部输入区：与消息流同一 900px 居中限宽，构成完整聊天应用 */
.input-area {
  flex-shrink: 0;
  padding: 12px 24px 20px;
  background: var(--bg-base);
}

.input-inner {
  width: 100%;
  max-width: 900px;
  margin: 0 auto;
}

/* Sender 输入卡片：保持原有输入观感 */
.chat-sender {
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.08);
  border-radius: 16px;
}

.chat-sender :deep(.ant-sender-content) {
  padding: 10px 12px 10px 16px;
}

.chat-sender :deep(.ant-sender-input) {
  font-size: 17px;
  line-height: 1.6;
}

.upload-button {
  height: 56px;
  width: 56px;
  border-radius: 10px;
  font-size: 20px;
}

/* 优化提示词按钮（Sender prefix 槽位）：与上传按钮同尺寸保持布局协调 */
.optimize-button {
  height: 56px;
  width: 56px;
  border-radius: 10px;
  font-size: 20px;
}

/* 附件暂存卡片列表（Attachments，Sender header 槽位）：留出与输入区的间距 */
.chat-attachments {
  margin-bottom: 8px;
}

/* 消息气泡/上下文中的文档附件 */
.message-doc-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 220px;
  padding: 8px 12px;
  border-radius: 8px;
  border: 1px solid var(--border-strong);
  background: var(--panel);
  color: var(--text-1);
  font-size: 13px;
  text-decoration: none;
}

.message-doc-chip:hover {
  border-color: var(--accent);
  color: var(--accent);
}

.doc-chip-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.context-doc-chip {
  padding: 4px 8px;
  font-size: 12px;
}

/* 上下文面板图片缩略图 */
.context-images {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}

.context-image {
  width: 64px;
  height: 64px;
  object-fit: cover;
  border-radius: 6px;
  border: 1px solid var(--border-strong);
}
.agent-list {
  max-height: 500px;
  overflow-y: auto;
  padding: 10px;
}

.agent-card {
  padding: 16px;
  border: 2px solid var(--border-strong);
  border-radius: 12px;
  cursor: pointer;
  transition: all 0.3s;
  background: var(--bg-base);
  height: 100%;
}

.agent-card:hover {
  border-color: var(--accent);
  background: var(--accent-soft);
  transform: translateY(-2px);
  box-shadow: var(--shadow-md);
}

.agent-card.selected {
  border-color: var(--accent);
  background: var(--accent-soft);
  box-shadow: var(--shadow-glow);
}

.agent-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.agent-avatar {
  font-size: 36px;
  line-height: 1;
}

.agent-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.agent-name {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-1);
}

.agent-description {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.5;
}

.config-section h4 {
  margin: 0 0 16px 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-1);
}

.config-section .ant-divider {
  margin: 24px 0;
}

/* 上下文面板样式（右侧侧板：白底浅色，保留原抽屉布局） */
.context-panel {
  flex: 0 0 35%;
  background: var(--panel);
  border-left: 1px solid var(--border);
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.context-header {
  padding: 16px 24px;
  border-bottom: 1px solid var(--border);
  background: var(--panel);
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.context-header h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-1);
}

.context-content {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
}

.context-content::-webkit-scrollbar {
  width: 6px;
}

.context-content::-webkit-scrollbar-track {
  background: transparent;
}

.context-content::-webkit-scrollbar-thumb {
  background: rgba(0, 0, 0, 0.16);
  border-radius: 3px;
}

.context-content::-webkit-scrollbar-thumb:hover {
  background: rgba(0, 0, 0, 0.28);
}

.timeline-icon {
  font-size: 20px;
  display: inline-block;
  width: 32px;
  height: 32px;
  line-height: 32px;
  text-align: center;
  background: var(--panel);
  border-radius: 50%;
  box-shadow: var(--shadow-sm);
}

.context-message {
  padding: 12px 16px;
  background: var(--bg-base);
  border-radius: 8px;
  margin-top: -8px;
}

.context-message-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}

.context-role {
  font-weight: 600;
  font-size: 14px;
  color: var(--text-1);
}

.context-time {
  font-size: 12px;
  color: var(--text-3);
}

.context-message-content {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.6;
  word-break: break-word;
  max-height: 150px;
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 6;
  -webkit-box-orient: vertical;
}

/* 动画效果 */
.slide-fade-enter-active {
  transition: all 0.3s ease;
}

.slide-fade-leave-active {
  transition: all 0.3s ease;
}

.slide-fade-enter-from {
  transform: translateX(20px);
  opacity: 0;
}

.slide-fade-leave-to {
  transform: translateX(20px);
  opacity: 0;
}
</style>