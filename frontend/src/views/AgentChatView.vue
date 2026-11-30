<template>
  <div class="agent-chat-view">
    <!-- 轻量顶部信息条：返回 / Agent 信息 / 会话操作（品牌展示由全局顶栏承担） -->
    <div class="chat-topbar">
      <div class="topbar-left">
        <a-button type="text" @click="backToHome" class="back-btn">
          <template #icon><ArrowLeftOutlined /></template>
          返回
        </a-button>
        <a-divider type="vertical" class="topbar-divider" />
        <div class="agent-info" v-if="currentAgent">
          <span class="agent-avatar">{{ currentAgent.avatar }}</span>
          <div class="agent-details">
            <span class="agent-name">{{ currentAgent.name }}</span>
            <span class="agent-desc">{{ currentAgent.description }}</span>
          </div>
        </div>
      </div>
      <div class="topbar-right">
        <a-button @click="showHistoryDrawer = true">
          <template #icon><HistoryOutlined /></template>
          历史记录
        </a-button>
        <a-button type="primary" @click="newConversation">
          <template #icon><PlusOutlined /></template>
          新对话
        </a-button>
      </div>
    </div>

    <!-- 对话内容区：消息流居中限宽滚动列 + 底部固定 Sender（同一限宽） -->
    <div class="chat-content">
      <div class="messages-container" ref="messagesContainer">
        <div class="messages-column">
        <!-- 欢迎区：空态时用 Welcome 组件展示 Agent 头像、欢迎语与能力标签 -->
        <Welcome
          v-if="messages.length === 0"
          variant="borderless"
          class="chat-welcome"
          :title="currentAgent?.welcomeMessage || '你好！我是你的 AI 助手，有什么可以帮你的吗？'"
          :styles="welcomeStyles"
        >
          <template #icon>
            <div class="welcome-avatar">{{ currentAgent?.avatar || '🤖' }}</div>
          </template>
          <template #description>
            <div class="agent-capabilities" v-if="currentAgent">
              <a-tag v-if="currentAgent.enableMCP" color="green">
                <ThunderboltOutlined /> MCP 工具
              </a-tag>
              <a-tag v-if="currentAgent.enableImageUpload" color="orange">
                <PaperClipOutlined /> 附件对话
              </a-tag>
              <a-tag v-if="currentAgent.knowledgeBaseId" color="purple">
                <BookOutlined /> 知识库支持
              </a-tag>
            </div>
          </template>
        </Welcome>

        <!-- 空态建议卡片：官方 Prompts 组件，点击经 setSenderValue 链路回填输入框（纯 UI，不直接发送） -->
        <Prompts
          v-if="messages.length === 0"
          class="welcome-prompts"
          title="试试这样问"
          wrap
          :items="suggestionCards"
          @item-click="applySuggestion"
        />

        <!-- 消息列表 -->
        <div
          v-for="(msg, index) in messages"
          :key="index"
          :class="['message-item', msg.role === 'user' ? 'user' : 'assistant']"
        >
          <div class="message-bubble">
            <!-- 附件区块：保持在外侧上方，与原有布局一致 -->
            <div class="message-attachments" v-if="msg.attachments && msg.attachments.length">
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
            <!-- 思考过程：Think 替代 ThinkingBlock，thinking 为空不渲染 -->
            <Think
              v-if="msg.thinking"
              class="msg-think"
              :loading="!!msg.streaming"
              :default-expanded="false"
            >{{ msg.thinking }}</Think>
            <!-- 工具调用过程：ThoughtChain 替代 ToolSteps -->
            <ThoughtChain
              v-if="msg.tools && msg.tools.length"
              class="msg-tools"
              :items="toolChainItems(msg)"
            />
            <!-- 勿传 :loading/loading-render/content-render——Bubble 内部以解构常量判断 loading 分支
                 （挂载时冻结），会永久卡在 loading 态；等待态与内容统一改由 #content 插槽分支渲染 -->
            <Bubble
              :placement="msg.role === 'user' ? 'end' : 'start'"
              variant="filled"
              shape="corner"
              :content="msg.content"
              :avatar="msgAvatar(msg)"
              :styles="msg.role === 'user' ? userBubbleStyles : assistantBubbleStyles"
            >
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
      </div>

      <!-- 输入区：Sender 组件（Enter 发送 / Shift+Enter 换行，loading 时显示停止按钮）。
           发送可用性由组件内部守卫（内容非空且非生成中）驱动，勿传 send-disabled——
           该 prop 经上下文透传时存在渲染不同步问题，会导致按钮卡在禁用态无法发送 -->
      <Sender
        ref="senderRef"
        v-model:value="inputMessage"
        class="chat-sender"
        :loading="isLoading"
        :placeholder="inputPlaceholder"
        :auto-size="{ minRows: 3, maxRows: 6 }"
        @submit="onSubmit"
        @cancel="stopStream"
        @paste="handlePaste"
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
                type="text"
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

    <!-- 历史记录抽屉 -->
    <a-drawer
      v-model:open="showHistoryDrawer"
      title="历史对话记录"
      placement="right"
      width="400"
    >
      <a-timeline>
        <a-timeline-item
          v-for="(msg, index) in messages"
          :key="index"
          :color="msg.role === 'user' ? 'blue' : 'green'"
        >
          <template #dot>
            <span class="timeline-icon">{{ msg.role === 'user' ? '👤' : currentAgent?.avatar || '🤖' }}</span>
          </template>
          <div class="history-message">
            <div class="history-header">
              <span class="history-role">{{ msg.role === 'user' ? '我' : currentAgent?.name || 'AI' }}</span>
              <span class="history-time">{{ formatTime(msg.timestamp) }}</span>
            </div>
            <div class="history-images" v-if="msg.attachments && msg.attachments.length">
              <img
                v-for="att in imageAttachments(msg)"
                :key="att.fileId"
                :src="attachmentApi.attachmentUrl(att.fileId)"
                class="history-image"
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
            <div class="history-content" v-if="msg.content">{{ msg.content }}</div>
          </div>
        </a-timeline-item>
      </a-timeline>
      <a-empty v-if="messages.length === 0" description="暂无历史记录" />
    </a-drawer>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowLeftOutlined,
  PlusOutlined,
  ClockCircleOutlined,
  LoadingOutlined,
  HistoryOutlined,
  ThunderboltOutlined,
  PaperClipOutlined,
  FileTextOutlined,
  BookOutlined,
  BulbOutlined
} from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { chatApi, agentApi, attachmentApi } from '../api'
import { useAttachmentUpload, MAX_ATTACHMENT_COUNT, UPLOAD_ACCEPT, IMAGE_FALLBACK } from '../composables/useAttachmentUpload'
import { useChatStream } from '../composables/useChatStream'
import MarkdownMessage from '../components/MarkdownMessage.vue'
// ant-design-x 组件：Attachments 上传触发器 / Bubble 气泡 / Sender 输入框 / Think / ThoughtChain / Welcome / Prompts 建议卡片
// / FileCardList 附件卡片列表
import { Attachments, Bubble, FileCardList, Prompts, Sender, Think, ThoughtChain, Welcome } from 'ant-design-x-vue-next'

const route = useRoute()
const router = useRouter()

const currentAgent = ref(null)
const messages = ref([])
const inputMessage = ref('')
const isLoading = ref(false)
const sessionId = ref(null)
const messagesContainer = ref(null)
const showHistoryDrawer = ref(false)

const { start: startStream, stop: stopStream } = useChatStream()

// 附件上传能力：跟随 Agent 的功能配置
const attachmentEnabled = computed(() => !!currentAgent.value?.enableImageUpload)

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

// 气泡/历史抽屉中的附件渲染：图片走缩略图，文档走文件名链接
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

// 空态建议卡片（官方 Prompts 数据）：description 为点击后回填输入框的完整提示词
const suggestionCards = [
  { key: 'prompt-plan', icon: '💡', label: '梳理技术方案', description: '帮我梳理一份项目技术方案大纲，包含背景、架构选型与实施步骤。' },
  { key: 'prompt-debug', icon: '🔍', label: '解释报错信息', description: '解释这段报错信息的原因与解决思路，并给出可操作的处理步骤。' },
  { key: 'prompt-minutes', icon: '📝', label: '整理会议纪要', description: '把以下要点整理成一份结构清晰的会议纪要，包含议题、结论与待办。' },
  { key: 'prompt-perf', icon: '🚀', label: '性能优化建议', description: '给出这段代码的性能优化建议，说明优化点、理由与预期收益。' }
]
// 点击建议卡片：将完整提示词经既有 setSenderValue 链路回填输入框，聚焦后可直接编辑或发送
const applySuggestion = (info) => {
  const text = info?.data?.description
  if (text) setSenderValue(text)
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
    const response = await chatApi.optimizePrompt(draft, currentAgent.value?.id)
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

// ===== X 组件渲染辅助 =====

// 助手消息内容渲染：交给 MarkdownMessage 做流式 Markdown 渲染
// （流式标记经 Bubble 的 extraInfo 携带进 contentRender 的 info）
const assistantContentRender = (content, info) =>
  h(MarkdownMessage, { content, streaming: !!(info && info.extraInfo && info.extraInfo.streaming) })

// 助手气泡等待首个增量时的占位：正在思考...（内联样式，避免插槽作用域问题）
const renderThinking = () =>
  h('span', {
    style: { display: 'inline-flex', alignItems: 'center', gap: '8px', color: '#999', fontSize: '14px' }
  }, [
    h(LoadingOutlined, { spin: true }),
    '正在思考...'
  ])

// 头像渲染：用户固定 👤，助手用 Agent 配置的 emoji
const msgAvatar = (msg) => () =>
  msg.role === 'user' ? '👤' : (currentAgent.value?.avatar || '🤖')

// 用户气泡内容样式：antd 蓝渐变白字，与浅色 X 主题一致
const userBubbleStyles = {
  content: {
    background: 'linear-gradient(135deg, #1677ff 0%, #4096ff 100%)',
    color: '#ffffff',
    border: 'none',
    borderRadius: '20px 20px 4px 20px',
    boxShadow: '0 4px 16px rgba(22, 119, 255, 0.25)',
    padding: '16px 20px',
    fontSize: '15px',
    lineHeight: 1.7,
    whiteSpace: 'pre-wrap',
    wordBreak: 'break-word'
  }
}

// 助手气泡内容样式：白底卡片
const assistantBubbleStyles = {
  content: {
    background: '#ffffff',
    color: '#1a1a1a',
    border: '1px solid rgba(0, 0, 0, 0.05)',
    borderRadius: '20px 20px 20px 4px',
    boxShadow: '0 2px 12px rgba(0, 0, 0, 0.06)',
    padding: '16px 20px',
    fontSize: '15px',
    lineHeight: 1.7
  }
}

// Welcome 标题样式：贴近原欢迎语字号
const welcomeStyles = {
  title: {
    fontSize: '26px',
    fontWeight: 600,
    color: '#1a1a1a',
    letterSpacing: '-0.3px'
  }
}

// ThoughtChain 数据映射：running→loading，done→success 并附结果文本
const formatResult = (result) => {
  const text = typeof result === 'string' ? result : JSON.stringify(result)
  return text.length > 400 ? text.slice(0, 400) + '…' : text
}

const toolChainItems = (msg) =>
  (msg.tools || []).map((t, i) => ({
    key: String(i),
    title: t.status === 'running' ? `正在调用工具 ${t.tool}...` : t.tool,
    status: t.status === 'running' ? 'loading' : 'success',
    content: t.status === 'done' && t.result !== undefined ? formatResult(t.result) : undefined
  }))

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
  if (messagesContainer.value) {
    messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight
  }
}


// 发送消息（流式）：先建空助手消息，事件增量追加，打字机模式
// 由 Sender @submit 触发（默认 Enter 发送 / Shift+Enter 换行）。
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

  // 滚动到底部
  await nextTick()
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
        knowledgeBaseId: currentAgent.value?.knowledgeBaseId || null,
        enableMCP: currentAgent.value?.enableMCP || false,
        agentId: currentAgent.value?.id || 'default',
        fileIds
      },
      assistantMsg,
      { onUpdate: scrollToBottom }
    )

    // done 元数据同步会话
    if (meta?.sessionId) {
      sessionId.value = meta.sessionId
    }

    await nextTick()
    scrollToBottom()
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
    await nextTick()
    scrollToBottom()
  } finally {
    isLoading.value = false
    assistantMsg.streaming = false
  }
}

// 新建对话
const newConversation = () => {
  sessionId.value = generateSessionId()
  messages.value = []
  message.success('已开启新对话')
}

// 返回 Agent 列表
const backToHome = () => {
  router.push('/agents')
}

// 加载 Agent 信息
const loadAgent = async (agentId) => {
  try {
    const response = await agentApi.getAgentById(agentId)
    currentAgent.value = response.data
  } catch (error) {
    console.error('加载 Agent 失败:', error)
    message.error('加载 Agent 信息失败')
  }
}

onMounted(async () => {
  sessionId.value = generateSessionId()
  
  const agentId = route.query.agentId
  if (agentId) {
    await loadAgent(agentId)
  } else {
    message.warning('未指定 Agent')
    router.push('/agents')
  }
})
</script>

<style scoped>
.agent-chat-view {
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--bg-base);
}

/* 轻量顶部信息条：白底细底边，仅承担返回 / Agent 信息 / 会话操作 */
.chat-topbar {
  flex-shrink: 0;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding: 10px 24px;
  background: var(--panel);
  border-bottom: 1px solid var(--border);
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.back-btn {
  color: var(--text-2);
}

.back-btn:hover {
  color: var(--accent);
  background: var(--accent-soft);
}

.topbar-divider {
  height: 20px;
  border-color: var(--border-strong);
}

.agent-info {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.agent-avatar {
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  background: var(--accent-soft);
  border-radius: 50%;
}

.agent-details {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.agent-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-1);
  line-height: 1.3;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.agent-desc {
  margin: 0;
  font-size: 12px;
  color: var(--text-3);
  line-height: 1.4;
  max-width: 480px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.topbar-right {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 12px;
}

/* 全屏三段式：消息流居中限宽滚动列 + 底部固定 Sender（同一限宽） */
.chat-content {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  padding: 0 16px 20px;
}

.messages-container {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  margin-bottom: 16px;
  background: transparent;
}

.messages-column {
  max-width: 900px;
  margin: 0 auto;
  padding: 24px 8px 8px;
}

.messages-container::-webkit-scrollbar {
  width: 6px;
}

.messages-container::-webkit-scrollbar-track {
  background: transparent;
}

.messages-container::-webkit-scrollbar-thumb {
  background: rgba(0, 0, 0, 0.15);
  border-radius: 3px;
}

.messages-container::-webkit-scrollbar-thumb:hover {
  background: rgba(0, 0, 0, 0.25);
}

/* 空态欢迎区：Agent 欢迎卡片（Welcome）+ 建议卡片 */
.chat-welcome {
  margin-top: 16vh;
}

.welcome-avatar {
  font-size: 96px;
  line-height: 1;
  filter: drop-shadow(0 4px 16px var(--accent-glow));
}

.agent-capabilities {
  display: flex;
  gap: 8px;
  justify-content: center;
  flex-wrap: wrap;
}

/* 空态建议卡片（官方 Prompts）：横向排布，白底圆角、hover 浮起 */
.welcome-prompts {
  width: 100%;
  margin-top: 32px;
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

.message-item {
  display: flex;
  margin-bottom: 28px;
  animation: fadeIn 0.4s ease;
}

/* 用户消息整行右对齐（头像由 Bubble 内部按 placement 自动放到右侧） */
.message-item.user {
  justify-content: flex-end;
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

/* Bubble 内部渲染的头像：保持原 48px 圆形头像观感 */
.message-item :deep(.ant-bubble-avatar) {
  flex-shrink: 0;
  width: 48px;
  height: 48px;
  font-size: 26px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--panel);
  border: 2px solid var(--border);
  border-radius: 50%;
  box-shadow: var(--shadow-sm);
}

/* 用户头像：浅蓝底替换原紫渐变 */
.message-item.user :deep(.ant-bubble-avatar) {
  background: var(--accent-soft);
  border-color: rgba(22, 119, 255, 0.25);
}

/* 用户气泡内容：script 内联样式常量（既有逻辑，不可改动）经 !important 覆盖为 antd 蓝 */
.message-item.user :deep(.ant-bubble-content) {
  background: var(--accent) !important;
  box-shadow: var(--shadow-glow) !important;
}

.message-bubble {
  max-width: 75%;
  display: flex;
  flex-direction: column;
}

.message-item.user .message-bubble {
  align-items: flex-end;
}

/* 思考过程 / 工具调用与气泡的间距 */
.msg-think {
  margin-bottom: 8px;
}

.msg-tools {
  margin-bottom: 8px;
}

/* 流式等待提示（尚未收到首个增量时，#content 插槽内） */
.stream-waiting {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--text-3);
}

/* 气泡 footer 时间戳 */
.message-time {
  font-size: 13px;
  color: var(--text-3);
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

/* Sender 外观：底部固定、与消息流同限宽的白底输入卡片 */
.chat-sender {
  flex-shrink: 0;
  max-width: 900px;
  width: 100%;
  margin: 0 auto;
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-md);
  border: 1px solid var(--border-strong);
  background: var(--panel);
}

.upload-button {
  border-radius: 16px;
  font-size: 20px;
  height: 44px;
  width: 44px;
}

/* 优化提示词按钮（Sender prefix 槽位）：与上传按钮同尺寸保持布局协调 */
.optimize-button {
  border-radius: 16px;
  font-size: 20px;
  height: 44px;
  width: 44px;
}

/* 附件暂存卡片列表（Attachments，Sender header 槽位）：留出与输入区的间距 */
.chat-attachments {
  margin-bottom: 8px;
}

/* 历史抽屉图片缩略图 */
.history-images {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}

.history-image {
  width: 56px;
  height: 56px;
  object-fit: cover;
  border-radius: 6px;
  border: 1px solid var(--border-strong);
}

/* 消息气泡/历史抽屉中的文档附件 */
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

/* 历史记录样式 */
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

.history-message {
  padding: 12px 16px;
  background: var(--bg-base);
  border-radius: 8px;
}

.history-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}

.history-role {
  font-weight: 600;
  font-size: 14px;
  color: var(--text-1);
}

.history-time {
  font-size: 12px;
  color: var(--text-3);
}

.history-content {
  font-size: 13px;
  color: var(--text-2);
  line-height: 1.6;
  word-break: break-word;
}

@media (max-width: 768px) {
  .chat-topbar {
    padding: 8px 12px;
  }
  .agent-desc {
    display: none;
  }
  .chat-content {
    padding: 0 8px 12px;
  }
  .welcome-prompts :deep(.ant-prompts-item) {
    width: 100%;
  }
}
</style>
