<template>
  <!-- ant-design-x-vue-next 内置 XMarkdown（对齐官方 @ant-design/x-markdown）：GFM 渲染 + 流式淡入 + LaTeX -->
  <XMarkdown
    :content="content"
    :components="markdownComponents"
    :streaming="streamingConfig"
    :config="latexConfig"
    escape-raw-html
    class="markdown-message"
  />
</template>

<script setup>
// 统一的 Markdown 渲染组件：三个对话视图共用，保证样式与行为一致。
// 基于 ant-design-x-vue-next 内置 XMarkdown（对齐官方 @ant-design/x-markdown）：
// - 默认样式：main.js 已引入 'ant-design-x-vue-next/dist/style.css'（含 .x-markdown 默认样式）
// - LaTeX 公式：官方推荐接入路径 —— Latex() 生成 marked 扩展数组，经 config.extensions 注入；
//   Latex.mjs 不自带 katex 样式，故此处保留 katex/dist/katex.min.css 引入
// - 代码块：覆盖 components.code 后 XMarkdown 内置默认分发（mermaid→Mermaid、其余→CodeHighlighter）被替换，
//   故自行分发：echarts 语言块交由 EchartsBlock 流式安全渲染；mermaid 语言块交由包内 Mermaid 组件
//   （与内置默认分发一致：children 传源码，自带图/码切换、缩放、复制、串行渲染防抖）；其余交由
//   CodeHighlighter（头部含语言标题与复制按钮，代码区限高 420px 内部滚动）
// - GFM 表格经 components.table 拦截，提取数据渲染为 a-table
// - escapeRawHtml 开启：转义原始 HTML（不解析模型输出 HTML 的安全基线）
// - streaming 为 true 时开启增量缓存（hasNextChunk 使自定义组件收到 streamStatus='loading'）
//   与块级文本淡入动画
import { computed, defineComponent, h } from 'vue'
import { XMarkdown, CodeHighlighter, Mermaid, Latex } from 'ant-design-x-vue-next'
import 'katex/dist/katex.min.css'
import MarkdownTable from './MarkdownTable.vue'
import EchartsBlock from './EchartsBlock.vue'

const props = defineProps({
  content: {
    type: String,
    default: ''
  },
  streaming: {
    type: Boolean,
    default: false
  }
})

// 代码块分发组件：lang/block/content/streamStatus 由 XMarkdown 注入（见 htmlToVNodes）。
// streamStatus='loading' 表示仍有后续内容块，EchartsBlock 据此显示骨架屏
const CodeBlock = defineComponent({
  name: 'MarkdownCodeBlock',
  props: {
    lang: { type: String, default: '' },
    block: { type: Boolean, default: false },
    content: { type: String, default: '' },
    streamStatus: { type: String, default: 'done' }
  },
  setup(codeProps) {
    return () => {
      const text = codeProps.content || ''
      // 行内代码：保持 XMarkdown 内置默认形态（原生 code 元素）
      if (!codeProps.block) {
        return h('code', { class: codeProps.lang ? `language-${codeProps.lang}` : undefined }, text)
      }
      // echarts 语言块：内容为纯 JSON option，交由 EchartsBlock 流式安全渲染
      if (codeProps.lang === 'echarts') {
        return h(EchartsBlock, { content: text, streamStatus: codeProps.streamStatus })
      }
      // mermaid 语言块：包内 Mermaid 组件，行为与 XMarkdown 内置默认分发完全一致
      if (codeProps.lang === 'mermaid') {
        return h(Mermaid, { children: text })
      }
      // 其余语言：CodeHighlighter（Prism 高亮，头部含复制按钮）；代码区限高内部滚动
      return h(CodeHighlighter, {
        lang: codeProps.lang,
        children: text,
        styles: { code: { maxHeight: '420px', overflow: 'auto' } }
      })
    }
  }
})

// 自定义标签映射：code 统一分发 + table 交给 a-table 增强
const markdownComponents = {
  code: CodeBlock,
  table: MarkdownTable
}

// 流式配置：streaming=true 时开启增量缓存与块级淡入动画；hasNextChunk 决定 streamStatus（loading/done）
const streamingConfig = computed(() =>
  props.streaming ? { hasNextChunk: true, enableAnimation: true } : undefined
)

// LaTeX 公式：Latex() 返回 marked 扩展数组，经 config.extensions 接入（官方推荐路径）
const latexConfig = { extensions: Latex() }
</script>

<style scoped>
.markdown-message {
  font-size: inherit;
  line-height: inherit;
  word-break: break-word;
}
</style>
