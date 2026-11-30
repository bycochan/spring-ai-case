<template>
  <div class="rag-view">
    <!-- 顶部工具栏 -->
    <div class="rag-toolbar">
      <div class="toolbar-left">
        <h2 class="page-title">📚 <span class="gradient-text">RAG 知识库管理</span></h2>
      </div>
      <div class="toolbar-right">
        <a-button type="primary" @click="showCreateModal = true">
          <template #icon><PlusOutlined /></template>
          新建知识库
        </a-button>
      </div>
    </div>

    <!-- 内容区域 -->
    <a-row :gutter="16" class="rag-content">
      <!-- 左侧：知识库管理 -->
      <a-col :span="8">
        <a-card class="sidebar-card" :bordered="false">
          <template #title>
            <div class="card-header">
              <span>知识库列表</span>
            </div>
          </template>

          <a-list
            :data-source="knowledgeBases"
            :locale="{ emptyText: '暂无知识库' }"
            class="kb-list"
          >
            <template #renderItem="{ item }">
              <a-list-item
                :class="['kb-item', { active: currentKB?.id === item.id }]"
                @click="selectKB(item)"
              >
                <a-list-item-meta>
                  <template #title>
                    <div class="kb-name">{{ item.name }}</div>
                  </template>
                  <template #description>
                    <div>{{ item.description || '暂无描述' }}</div>
                    <div style="margin-top: 4px">
                      <FileTextOutlined /> {{ item.documentCount }} 个文档
                    </div>
                  </template>
                </a-list-item-meta>
                <template #actions>
                  <a-popconfirm
                    title="确定要删除这个知识库吗？"
                    ok-text="确定"
                    cancel-text="取消"
                    @confirm="deleteKB(item.id)"
                  >
                    <a-button type="text" danger size="small">
                      <template #icon><DeleteOutlined /></template>
                    </a-button>
                  </a-popconfirm>
                </template>
              </a-list-item>
            </template>
          </a-list>

          <!-- 文档上传区 -->
          <a-divider v-if="currentKB" />
          <div v-if="currentKB" class="upload-section">
            <h4>📄 上传文档到 {{ currentKB.name }}</h4>
            <a-upload-dragger
              :before-upload="beforeFileUpload"
              :show-upload-list="false"
              accept=".pdf,.doc,.docx"
              :custom-request="customUpload"
            >
              <p class="ant-upload-drag-icon">
                <InboxOutlined style="font-size: 40px; color: var(--accent)" />
              </p>
              <p class="ant-upload-text">点击或拖拽文件到此处上传</p>
              <p class="ant-upload-hint">支持 PDF、Word 文档</p>
            </a-upload-dragger>

            <a-progress
              v-if="uploadProgress > 0 && uploadProgress < 100"
              :percent="uploadProgress"
              :show-info="true"
              style="margin-top: 12px"
            />
          </div>
        </a-card>
      </a-col>

      <!-- 右侧：简单问答测试 -->
      <a-col :span="16">
        <a-card class="chat-card" :bordered="false">
          <template #title>
            <div class="card-header">
              <span>🔍 问答测试</span>
              <a-tag v-if="currentKB" color="purple">
                <FolderOutlined /> {{ currentKB.name }}
              </a-tag>
            </div>
          </template>

          <div class="messages-container" ref="messagesContainer">
            <a-empty
              v-if="chatMessages.length === 0"
              description="选择知识库后，可以进行简单问答测试"
            >
              <template #image>
                <div class="empty-icon">🔍</div>
              </template>
            </a-empty>

            <!-- 每条消息一个 Bubble（沿用外层滚动容器）：用户靠右、助手靠左。
                 勿传 :loading/loading-render/content-render——Bubble 内部以解构常量判断 loading 分支
                 （挂载时冻结），会永久卡在 loading 态；等待态与内容统一改由 #content 插槽分支渲染 -->
            <Bubble
              v-for="(msg, index) in chatMessages"
              :key="index"
              :placement="msg.role === 'user' ? 'end' : 'start'"
              variant="filled"
              shape="corner"
              :class="['chat-bubble', msg.role === 'user' ? 'chat-bubble--user' : 'chat-bubble--assistant']"
              :content="msg.content"
            >
              <template #content>
                <div v-if="msg.role !== 'user'" class="assistant-content">
                  <Think
                    v-if="msg.thinking"
                    :loading="!!msg.streaming"
                    :default-expanded="false"
                  >{{ msg.thinking }}</Think>
                  <span
                    v-if="!msg.content && msg.streaming"
                    class="stream-waiting"
                  >
                    <LoadingOutlined spin /> 正在思考...
                  </span>
                  <MarkdownMessage v-else :content="msg.content" :streaming="!!msg.streaming" />
                </div>
                <span v-else>{{ msg.content }}</span>
              </template>
              <template #avatar>
                <a-avatar
                  :size="40"
                  class="chat-avatar"
                  :class="{ 'chat-avatar--user': msg.role === 'user' }"
                >
                  {{ msg.role === 'user' ? '👤' : '🤖' }}
                </a-avatar>
              </template>
              <template #footer>
                <div class="bubble-time">
                  <ClockCircleOutlined />
                  {{ formatTime(msg.timestamp) }}
                </div>
              </template>
            </Bubble>
          </div>

          <div class="input-area">
            <!-- Sender 替代原 textarea + 发送/停止按钮：默认 Enter 发送，loading 时按钮变停止 -->
            <!-- 未选知识库时经 disabled 同时禁用输入与发送按钮（?? 优先级链路确定，不受 send-disabled 渲染同步问题影响） -->
            <Sender
              ref="senderRef"
              v-model:value="inputMessage"
              :loading="isLoading"
              :placeholder="isLoading ? '回答生成中，可点击右侧按钮停止...' : '输入问题测试知识库索引... (Enter 发送)'"
              :disabled="!currentKB"
              :auto-size="{ minRows: 2, maxRows: 5 }"
              class="message-sender"
              @cancel="stopStream"
              @submit="onSubmit"
            />
          </div>
        </a-card>
      </a-col>
    </a-row>

    <!-- 创建知识库弹窗 -->
    <a-modal
      v-model:open="showCreateModal"
      title="创建知识库"
      ok-text="创建"
      cancel-text="取消"
      @ok="createKB"
      :ok-button-props="{ disabled: !newKB.name.trim() }"
    >
      <a-form :label-col="{ span: 4 }" :wrapper-col="{ span: 20 }">
        <a-form-item label="名称" required>
          <a-input v-model:value="newKB.name" placeholder="输入知识库名称" />
        </a-form-item>
        <a-form-item label="描述">
          <a-textarea
            v-model:value="newKB.description"
            :rows="3"
            placeholder="输入知识库描述"
          />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup>
import { ref, h, onMounted, nextTick } from 'vue'
import {
  PlusOutlined,
  DeleteOutlined,
  ClockCircleOutlined,
  LoadingOutlined,
  InboxOutlined,
  FileTextOutlined,
  FolderOutlined
} from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
// ant-design-x-vue-next 对话组件（样式已在 main.js 全局引入）
import { Bubble, Sender, Think } from 'ant-design-x-vue-next'
import { chatApi, ragApi } from '../api'
import { useChatStream } from '../composables/useChatStream'
import MarkdownMessage from '../components/MarkdownMessage.vue'

const knowledgeBases = ref([])
const currentKB = ref(null)
const chatMessages = ref([])
const inputMessage = ref('')
const isLoading = ref(false)
const sessionId = ref(null)
const messagesContainer = ref(null)

const showCreateModal = ref(false)
const newKB = ref({ name: '', description: '' })

const uploadProgress = ref(0)

const { start: startStream, stop: stopStream } = useChatStream()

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

// 加载知识库列表
const loadKnowledgeBases = async () => {
  try {
    const response = await ragApi.getAllKnowledgeBases()
    knowledgeBases.value = response.data
  } catch (error) {
    console.error('加载知识库失败:', error)
  }
}

// 选择知识库
const selectKB = (kb) => {
  currentKB.value = kb
  chatMessages.value = []
  sessionId.value = generateSessionId()
}

// 创建知识库
const createKB = async () => {
  if (!newKB.value.name.trim()) return

  try {
    await ragApi.createKnowledgeBase(newKB.value.name, newKB.value.description)
    showCreateModal.value = false
    newKB.value = { name: '', description: '' }
    await loadKnowledgeBases()
    message.success('知识库创建成功')
  } catch (error) {
    console.error('创建知识库失败:', error)
    message.error('创建知识库失败')
  }
}

// 删除知识库
const deleteKB = async (id) => {
  try {
    await ragApi.deleteKnowledgeBase(id)
    if (currentKB.value?.id === id) {
      currentKB.value = null
      chatMessages.value = []
    }
    await loadKnowledgeBases()
    message.success('知识库已删除')
  } catch (error) {
    console.error('删除知识库失败:', error)
    message.error('删除知识库失败')
  }
}

// 处理文件上传前的检查
const beforeFileUpload = (file) => {
  if (!currentKB.value) {
    message.warning('请先选择知识库')
    return false
  }
  
  const isValidType = file.type === 'application/pdf' || 
                      file.type === 'application/msword' || 
                      file.type === 'application/vnd.openxmlformats-officedocument.wordprocessingml.document'
  
  if (!isValidType) {
    message.error('只支持 PDF、Word 文档！')
    return false
  }
  
  const isLt50M = file.size / 1024 / 1024 < 50
  if (!isLt50M) {
    message.error('文件大小不能超过 50MB！')
    return false
  }
  
  return true
}

// 自定义上传
const customUpload = async ({ file, onProgress, onSuccess, onError }) => {
  if (!currentKB.value) {
    message.warning('请先选择知识库')
    onError(new Error('未选择知识库'))
    return
  }

  uploadProgress.value = 10
  onProgress({ percent: 10 })

  try {
    console.log('开始上传文件:', file.name, '到知识库:', currentKB.value.id)
    const response = await ragApi.uploadDocument(file, currentKB.value.id)
    console.log('上传响应:', response.data)
    
    uploadProgress.value = 100
    onProgress({ percent: 100 })
    onSuccess(response.data)

    setTimeout(() => {
      uploadProgress.value = 0
      loadKnowledgeBases()
    }, 1000)

    message.success('文档上传成功！')
  } catch (error) {
    console.error('上传失败:', error)
    const errorMsg = error.response?.data?.message || error.message || '未知错误'
    message.error('文档上传失败: ' + errorMsg)
    uploadProgress.value = 0
    onError(error)
  }
}

// Sender 实例引用：用于程序化清空输入框
const senderRef = ref(null)

// 定位 Sender 内部的原生 textarea（组件内部值经真实 input 事件同步，链路可靠）
const getSenderTextarea = () => senderRef.value?.nativeElement?.querySelector('textarea') || null

// 程序化清空输入框：focus + 全选 + execCommand('delete')，经真实 input 事件驱动组件内部值同步
const clearSender = () => {
  const textarea = getSenderTextarea()
  if (!textarea || !textarea.value) return
  textarea.focus()
  textarea.select()
  if (!document.execCommand('delete')) inputMessage.value = ''
}

// Sender 提交回调：消息文本以回调参数（组件内部值，始终同步）为准
const onSubmit = (rawMessage) => {
  sendMessage(String(rawMessage ?? '').trim())
}

// 发送消息（流式）：先建空助手消息，事件增量追加，打字机模式
const sendMessage = async (userMessage) => {
  if (!userMessage || isLoading.value || !currentKB.value) return

  chatMessages.value.push({
    role: 'user',
    content: userMessage,
    timestamp: Date.now()
  })

  clearSender()
  scrollToBottom()
  isLoading.value = true

  // 先建空助手消息，流式增量直接写入该对象
  const assistantMsg = {
    role: 'assistant',
    content: '',
    thinking: '',
    streaming: true,
    timestamp: Date.now()
  }
  chatMessages.value.push(assistantMsg)
  scrollToBottom()

  try {
    const meta = await startStream(
      {
        sessionId: sessionId.value,
        message: userMessage,
        knowledgeBaseId: currentKB.value.id,
        enableMCP: false,
        agentId: null,
        fileIds: []
      },
      assistantMsg,
      { onUpdate: scrollToBottom }
    )

    if (meta?.sessionId) {
      sessionId.value = meta.sessionId
    }
  } catch (error) {
    console.error('发送消息失败:', error)
    const errorText = '抱歉，' + (error.message || '发送消息时出现错误，请稍后重试')
    if (assistantMsg.content) {
      // 已有部分内容：保留并标注可能不完整
      assistantMsg.content += '\n\n*（回复生成中断，以上内容可能不完整）*'
    } else {
      assistantMsg.content = errorText
    }
  } finally {
    isLoading.value = false
    assistantMsg.streaming = false
  }
}

onMounted(() => {
  loadKnowledgeBases()
  sessionId.value = generateSessionId()
})
</script>

<style scoped>
.rag-view {
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.rag-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 20px 60px;
  background: var(--bg-deep);
  border-bottom: 1px solid var(--border);
  position: relative;
  z-index: 10;
}

.toolbar-left {
  display: flex;
  align-items: center;
}

.page-title {
  margin: 0;
  font-size: 26px;
  font-weight: 700;
  color: var(--text-1);
  letter-spacing: -0.4px;
}

.toolbar-right {
  display: flex;
  align-items: center;
}

/* 新建按钮：仅尺寸微调，外观由主题 token 驱动 */
.toolbar-right :deep(.ant-btn-primary) {
  height: 40px;
  padding: 0 24px;
  border-radius: 20px;
  font-weight: 600;
}

.rag-content {
  flex: 1;
  overflow: hidden;
  background: var(--bg-base);
  padding: 24px 60px 32px;
}

.sidebar-card,
.chat-card {
  height: 100%;
  display: flex;
  flex-direction: column;
  box-shadow: var(--shadow-sm);
  border-radius: var(--radius-lg);
  border: 1px solid var(--border);
  overflow: hidden;
  transition: all 0.3s ease;
}

.sidebar-card:hover,
.chat-card:hover {
  box-shadow: var(--shadow-md);
  transform: translateY(-2px);
}

.sidebar-card :deep(.ant-card-head),
.chat-card :deep(.ant-card-head) {
  background: var(--bg-deep);
  border-bottom: 1px solid var(--border);
  padding: 0 24px;
  min-height: 56px;
}

.sidebar-card :deep(.ant-card-head-title),
.chat-card :deep(.ant-card-head-title) {
  padding: 16px 0;
}

.sidebar-card :deep(.ant-card-body),
.chat-card :deep(.ant-card-body) {
  flex: 1;
  display: flex;
  flex-direction: column;
  padding: 0;
  overflow: hidden;
  height: 100%;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: var(--text-1);
  font-size: 16px;
  font-weight: 600;
  gap: 12px;
  width: 100%;
}

.card-header > span {
  flex: 1;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.card-header :deep(.ant-btn) {
  flex-shrink: 0;
  font-size: 14px;
}

.card-header :deep(.ant-tag) {
  font-size: 15px;
  padding: 6px 16px;
}

.kb-list {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
  min-height: 0;
  max-height: calc(100vh - 380px);
}

.kb-list :deep(.ant-list-item) {
  padding: 18px;
  border-radius: var(--radius-md);
  margin-bottom: 12px;
  cursor: pointer;
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
  border: 1px solid var(--border);
  background: var(--bg-deep);
  position: relative;
  overflow: hidden;
}

/* 列表项左侧 hover 竖条：蓝色渐变 */
.kb-list :deep(.ant-list-item::before) {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
  background: var(--accent-gradient);
  transform: scaleY(0);
  transition: transform 0.3s ease;
}

.kb-list :deep(.ant-list-item:hover) {
  background: var(--accent-soft);
  border-color: rgba(22, 119, 255, 0.25);
  transform: translateX(4px);
  box-shadow: var(--shadow-sm);
}

.kb-list :deep(.ant-list-item:hover::before) {
  transform: scaleY(1);
}

/* 选中知识库：浅蓝底 + 蓝描边（.active 与 .ant-list-item 同元素） */
.kb-list :deep(.ant-list-item.active) {
  background: var(--accent-soft);
  border-color: var(--accent);
  box-shadow: var(--shadow-sm);
}

.kb-list :deep(.ant-list-item.active)::before {
  transform: scaleY(1);
}

.kb-list :deep(.ant-list-item.active) .ant-list-item-meta-title {
  color: var(--accent);
}

.kb-name {
  font-weight: 600;
  font-size: 16px;
}

.kb-list :deep(.ant-list-item-meta-description) {
  font-size: 14px;
}

.upload-section {
  padding: 16px 20px 20px;
  background: var(--bg-base);
  border-top: 1px solid var(--border);
  max-height: 240px;
  overflow-y: auto;
}

.upload-section h4 {
  margin-bottom: 12px;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-1);
}

.upload-section :deep(.ant-upload-drag) {
  border-radius: var(--radius-md);
  border: 2px dashed var(--border-strong);
  background: var(--bg-deep);
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
  padding: 20px 12px;
}

.upload-section :deep(.ant-upload-drag:hover) {
  border-color: var(--accent);
  background: var(--accent-soft);
  transform: scale(1.01);
  box-shadow: var(--shadow-sm);
}

.upload-section :deep(.ant-upload-text) {
  font-size: 14px;
}

.upload-section :deep(.ant-upload-hint) {
  font-size: 12px;
}

.upload-section :deep(.ant-upload-drag-icon) {
  margin-bottom: 8px;
}

.messages-container {
  flex: 1;
  overflow-y: auto;
  padding: 32px 40px;
  background: transparent;
  min-height: 0;
}

.empty-icon {
  font-size: 96px;
  margin-bottom: 20px;
  opacity: 0.4;
}

/* ===== 对话气泡（ant-design-x Bubble） ===== */
.chat-bubble {
  margin-bottom: 24px;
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

/* 助手气泡：白底 + 描边 + 浅阴影；靠近头像的左上角收小 */
.chat-bubble--assistant :deep(.ant-bubble-content) {
  background: var(--bg-deep);
  border: 1px solid var(--border);
  box-shadow: var(--shadow-sm);
  padding: 16px 20px;
  border-radius: 4px 20px 20px 20px;
  color: var(--text-1);
  font-size: 15px;
  line-height: 1.7;
}

/* 用户气泡：antd 蓝底白字；靠近头像的右上角收小 */
.chat-bubble--user :deep(.ant-bubble-content) {
  background: var(--accent);
  border: none;
  box-shadow: 0 4px 12px rgba(22, 119, 255, 0.2);
  padding: 16px 20px;
  border-radius: 20px 4px 20px 20px;
  color: white;
  font-size: 15px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

/* 头像（沿用原 44px 观感） */
.chat-avatar {
  width: 44px;
  height: 44px;
  font-size: 24px;
  background: var(--bg-deep);
  border: 2px solid var(--border);
  box-shadow: var(--shadow-sm);
  flex-shrink: 0;
}

.chat-avatar--user {
  background: var(--accent);
  border-color: transparent;
}

/* 思考过程折叠块（Think）与正文间距 */
.chat-bubble--assistant :deep(.ant-think) {
  margin-bottom: 12px;
}

/* 加载占位："正在思考..."（loadingRender 内容无 scoped 属性，经 :deep 穿透生效） */
.chat-bubble :deep(.stream-waiting) {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--text-3);
}

/* 气泡 footer：时间戳 */
.bubble-time {
  font-size: 13px;
  color: var(--text-3);
  display: flex;
  align-items: center;
  gap: 6px;
}

/* ===== 输入区（ant-design-x Sender） ===== */
.input-area {
  flex-shrink: 0;
  padding: 16px 24px 20px;
  background: var(--bg-deep);
  border-top: 1px solid var(--border);
}

/* Sender：圆角 + 聚焦蓝色光圈 */
.message-sender {
  border-radius: 12px;
  transition: all 0.3s ease;
}

.message-sender:focus-within {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-soft);
}

/* 输入文字与原 textarea 观感一致 */
.message-sender :deep(.ant-sender-input),
.message-sender :deep(.ant-sender-input textarea) {
  font-size: 15px;
  line-height: 1.6;
}

</style>
