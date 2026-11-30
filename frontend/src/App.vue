<script setup>
import { ref, watch, computed } from 'vue'
import { useRoute } from 'vue-router'
import {
  MessageOutlined,
  TeamOutlined,
  BookOutlined,
  ApiOutlined,
  ApartmentOutlined
} from '@ant-design/icons-vue'

const route = useRoute()
const selectedKeys = ref(['chat'])
const collapsed = ref(false)

// 顶栏导航高亮映射：聊天双入口归属 chat，Agent 管理归属 agents
const NAV_ITEMS = [
  { key: 'chat', path: '/chat', match: ['/', '/chat', '/agent-chat'], icon: MessageOutlined, label: '对话' },
  { key: 'agents', path: '/agents', match: ['/agents'], icon: TeamOutlined, label: '我的 Agents' },
  { key: 'rag', path: '/rag', match: ['/rag'], icon: BookOutlined, label: 'RAG 知识库' },
  { key: 'mcp', path: '/mcp', match: ['/mcp'], icon: ApiOutlined, label: 'MCP 工具' },
  { key: 'workflow', path: '/workflow', match: ['/workflow'], icon: ApartmentOutlined, label: '工作流' }
]

watch(
  () => route.path,
  (newPath) => {
    const hit = NAV_ITEMS.find((item) => item.match.includes(newPath))
    selectedKeys.value = hit ? [hit.key] : []
  },
  { immediate: true }
)

// antd 浅色主题（Ant Design X 独立 WebApp 风格）：默认算法 + 蓝 token 微调
const themeConfig = computed(() => ({
  token: {
    colorPrimary: '#1677ff',
    colorInfo: '#1677ff',
    colorBgLayout: '#f5f7fa',
    borderRadius: 8,
    fontFamily: "-apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif"
  },
  components: {
    Menu: {
      itemSelectedBg: 'rgba(22, 119, 255, 0.08)',
      itemSelectedColor: '#1677ff',
      itemColor: '#595959',
      itemHoverColor: '#1f1f1f',
      activeBarHeight: 2
    }
  }
}))
</script>

<template>
  <a-config-provider :theme="themeConfig">
    <div id="app-container" class="app-column">
      <!-- 顶栏导航（独立 WebApp 模式：无侧边栏，全屏内容区） -->
      <header class="topbar">
        <div class="topbar-brand" @click="$router.push('/chat')">
          <span class="logo-icon">◉</span>
          <span class="logo-text">Spring AI Agent</span>
        </div>
        <a-menu v-model:selectedKeys="selectedKeys" mode="horizontal" class="topbar-menu">
          <a-menu-item v-for="item in NAV_ITEMS" :key="item.key" @click="$router.push(item.path)">
            <template #icon>
              <component :is="item.icon" />
            </template>
            <span>{{ item.label }}</span>
          </a-menu-item>
        </a-menu>
      </header>

      <!-- 全屏内容区 -->
      <div class="content">
        <router-view />
      </div>
    </div>
  </a-config-provider>
</template>

<style scoped>
.app-column {
  height: 100vh;
  display: flex;
  flex-direction: column;
  width: 100%;
}

/* 顶栏：白底细底边，品牌左、导航右 */
.topbar {
  height: 56px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 20px;
  background: var(--bg-deep);
  border-bottom: 1px solid var(--border);
}

.topbar-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  user-select: none;
}

.logo-icon {
  font-size: 22px;
  line-height: 1;
  color: var(--accent);
}

.logo-text {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 0.2px;
  color: var(--text-1);
  white-space: nowrap;
}

.topbar-menu {
  flex: 1;
  justify-content: flex-end;
  border-bottom: none;
  background: transparent;
  min-width: 0;
}

/* 全屏内容区（聊天页占满，其余页面自行滚动） */
.content {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  background: var(--bg-base);
}

@media (max-width: 992px) {
  .topbar {
    padding: 0 12px;
  }
  .topbar-menu :deep(.ant-menu-item) {
    padding-inline: 10px;
  }
}
</style>
