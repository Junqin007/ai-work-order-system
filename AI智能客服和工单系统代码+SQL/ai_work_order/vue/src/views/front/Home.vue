<template>
  <div class="chat-page">
    <section class="chat-card">
      <header>
        <div><h1>AI 智能客服</h1><p>回答将基于已启用的企业知识库生成</p></div>
        <el-button v-if="data.sessionId" plain @click="newSession">新会话</el-button>
      </header>
      <main ref="messageBox">
        <div v-if="!data.messages.length" class="welcome">
          <h2>您好，需要什么帮助？</h2>
          <p>可以咨询产品、订单、退款、部署和售后问题。</p>
        </div>
        <div v-for="(item, index) in data.messages" :key="index" :class="['message', item.role.toLowerCase()]">
          <!-- 用户消息是纯文本原样展示；AI 回答按 Markdown 渲染，流式过程中也逐帧重绘 -->
          <div v-if="item.role === 'USER'" class="bubble">{{ item.content }}</div>
          <div v-else class="bubble markdown-body">
            <span v-if="item.pending" class="thinking">{{ item.status }}<i class="dot" /></span>
            <template v-else>
              <div v-html="renderMarkdown(item.content)"></div>
              <!-- 生成过程中在末尾显示光标，让用户看到还在输出 -->
              <span v-if="item.streaming" class="caret" />
            </template>
          </div>
          <div v-if="item.sources?.length" class="sources">
            <span v-for="source in item.sources" :key="source.segmentId">{{ source.documentTitle || '知识库资料' }}</span>
          </div>
          <div v-if="item.role === 'ASSISTANT' && !item.streaming && !item.pending" class="ticket-tip">
            如果还没有解决您的问题，可以
            <el-button type="primary" link @click="goTicket">提交人工工单处理</el-button>
          </div>
        </div>
      </main>
      <footer>
        <el-input v-model="data.question" type="textarea" :rows="3" maxlength="2000" show-word-limit
                  placeholder="请输入您的问题，Ctrl + Enter 发送" @keydown.ctrl.enter="ask" />
        <!-- 生成中把发送按钮换成停止，用户可以随时中断 -->
        <el-button v-if="data.loading" type="danger" plain @click="stop">停止</el-button>
        <el-button v-else type="primary" :disabled="!data.question.trim()" @click="ask">发送</el-button>
      </footer>
    </section>
  </div>
</template>

<script setup>
import { nextTick, onBeforeUnmount, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { renderMarkdown } from '@/utils/markdown.js'

const messageBox = ref()
const router = useRouter()
const baseUrl = import.meta.env.VITE_BASE_URL
const data = reactive({ sessionId: null, question: '', loading: false, messages: [] })

// 当前请求的中止控制器，停止按钮和页面卸载时用它断开连接
let controller = null
// 待渲染文本缓冲：模型可能一秒吐几十个片段，逐个赋值会触发大量重绘
let pendingText = ''
// 当前帧是否已经排队，避免重复注册
let frameId = 0

const scrollBottom = () => nextTick(() => {
  if (messageBox.value) messageBox.value.scrollTop = messageBox.value.scrollHeight
})

// 用户是否停在底部。用户往上翻看历史时不要强行拉回去
const isAtBottom = () => {
  const box = messageBox.value
  if (!box) return true
  return box.scrollHeight - box.scrollTop - box.clientHeight < 60
}

const ask = async () => {
  const question = data.question.trim()
  if (!question || data.loading) return
  data.messages.push({ role: 'USER', content: question })
  const assistantMessage = reactive({
    role: 'ASSISTANT',
    content: '',
    sources: [],
    // pending 表示还没收到第一个字，此时显示检索提示而不是空气泡
    pending: true,
    status: '正在检索知识库...',
    streaming: true
  })
  data.messages.push(assistantMessage)
  data.question = ''
  data.loading = true
  scrollBottom()
  try {
    await askStream(question, assistantMessage)
  } catch (e) {
    if (e.name === 'AbortError') {
      // 用户主动停止：保留已经生成的内容，不当作错误
      assistantMessage.pending = false
    } else {
      assistantMessage.pending = false
      if (!assistantMessage.content) assistantMessage.content = ''
      ElMessage.error(e.message || 'AI客服回复失败')
    }
  } finally {
    flushText(assistantMessage)
    assistantMessage.streaming = false
    assistantMessage.pending = false
    data.loading = false
    controller = null
  }
}

const stop = () => {
  if (controller) controller.abort()
}

/**
 * 把缓冲区里的文本一次性写进消息体。
 * 用 requestAnimationFrame 合并，保证每帧最多重绘一次，
 * 既跟得上模型输出速度，也不会因为频繁更新把页面卡住。
 */
const scheduleRender = (assistantMessage) => {
  if (frameId) return
  frameId = requestAnimationFrame(() => {
    frameId = 0
    flushText(assistantMessage)
  })
}

const flushText = (assistantMessage) => {
  if (!pendingText) return
  const stick = isAtBottom()
  assistantMessage.content += pendingText
  pendingText = ''
  assistantMessage.pending = false
  if (stick) scrollBottom()
}

const askStream = async (question, assistantMessage) => {
  const user = JSON.parse(localStorage.getItem('sys-user') || '{}')
  controller = new AbortController()
  const response = await fetch(baseUrl + '/customerChat/ask/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json;charset=utf-8',
      token: user.token || ''
    },
    body: JSON.stringify({ sessionId: data.sessionId, question }),
    signal: controller.signal
  })
  if (!response.ok || !response.body) {
    throw new Error('网络连接失败，请稍后重试')
  }
  // Token 失效等情况后端会走全局异常处理，返回的是普通 JSON 而不是 SSE 流。
  // 这里必须识别出来，否则当成 SSE 解析会一条数据都读不到，页面一直停在等待状态。
  const contentType = response.headers.get('content-type') || ''
  if (!contentType.includes('text/event-stream')) {
    const text = await response.text()
    let message = 'AI客服回复失败'
    try {
      const result = JSON.parse(text)
      message = result.msg || message
      if (result.code === '401') {
        localStorage.removeItem('sys-user')
        router.push('/login')
      }
    } catch (err) {
      console.error(err)
    }
    throw new Error(message)
  }
  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  try {
    while (true) {
      const { value, done } = await reader.read()
      if (done) break
      // stream: true 保证多字节汉字被拆到两个数据包时不会解码出乱码
      buffer += decoder.decode(value, { stream: true })
      buffer = buffer.replace(/\r\n/g, '\n')
      // SSE 用空行分隔事件，最后一段可能不完整，留到下次循环再拼
      const blocks = buffer.split('\n\n')
      buffer = blocks.pop() || ''
      for (const block of blocks) {
        handleSseBlock(block, assistantMessage)
      }
    }
    if (buffer.trim()) handleSseBlock(buffer, assistantMessage)
  } finally {
    // 无论正常结束还是中途异常，都要释放读取器，否则连接不会关闭
    reader.cancel().catch(() => {})
  }
}

const handleSseBlock = (block, assistantMessage) => {
  const lines = block.split('\n')
  // 以冒号开头的是注释行，后端心跳就走这里，直接忽略
  if (lines.every(line => !line || line.startsWith(':'))) return

  const eventLine = lines.find(line => line.startsWith('event:'))
  const event = eventLine ? eventLine.slice(6).trim() : 'message'
  const raw = lines.filter(line => line.startsWith('data:'))
      .map(line => line.slice(5).trim())
      .join('')
  if (!raw) return
  const payload = JSON.parse(raw)

  if (event === 'progress') {
    // 首个字还没到，更新等待提示
    if (assistantMessage.pending) assistantMessage.status = payload.text || '正在检索知识库...'
  } else if (event === 'chunk') {
    pendingText += payload.text || ''
    scheduleRender(assistantMessage)
  } else if (event === 'meta') {
    data.sessionId = payload.sessionId
  } else if (event === 'done') {
    data.sessionId = payload.sessionId
    flushText(assistantMessage)
    assistantMessage.sources = payload.sources || []
    // 兜底：一个 chunk 都没收到时，用整段答案补上
    if (!assistantMessage.content && payload.answer) {
      assistantMessage.content = payload.answer
      assistantMessage.pending = false
    }
    assistantMessage.streaming = false
  } else if (event === 'error') {
    throw new Error(payload.message || 'AI客服回复失败')
  }
}

const goTicket = () => {
  router.push('/front/ticket')
}

const newSession = () => {
  if (controller) controller.abort()
  data.sessionId = null
  data.messages = []
  data.question = ''
}

// 页面卸载时断开未完成的请求，避免组件销毁后继续写响应式数据
onBeforeUnmount(() => {
  if (controller) controller.abort()
  if (frameId) cancelAnimationFrame(frameId)
})
</script>

<style scoped>
.chat-page { padding: 24px; }
.chat-card { height: calc(100vh - 132px); max-width: 1000px; margin: 0 auto; display: grid; grid-template-rows: auto 1fr auto; background: #fff; border-radius: 12px; box-shadow: 0 8px 28px rgba(15, 23, 42, .08); overflow: hidden; }
header { padding: 20px 24px; display: flex; justify-content: space-between; border-bottom: 1px solid #e5e7eb; }
header h1 { margin: 0; font-size: 22px; color: #0f766e; }
header p { margin: 6px 0 0; color: #64748b; }
main { padding: 24px; overflow-y: auto; background: #f8fafc; }
.welcome { text-align: center; margin-top: 12vh; color: #64748b; }
.welcome h2 { color: #1e293b; }
.message { margin-bottom: 18px; display: flex; flex-direction: column; align-items: flex-start; }
.message.user { align-items: flex-end; }
.bubble { max-width: 78%; padding: 12px 16px; line-height: 1.7; white-space: pre-wrap; background: #fff; border: 1px solid #e2e8f0; border-radius: 12px; }
.user .bubble { color: #fff; background: #0f766e; border-color: #0f766e; }
/* Markdown 渲染出的是块级标签，这里关掉 pre-wrap，否则标签之间的换行会变成多余空行 */
.bubble.markdown-body { white-space: normal; }
.sources { margin-top: 6px; max-width: 78%; }
.sources span { display: inline-block; margin: 3px 6px 0 0; padding: 2px 8px; color: #0f766e; background: #ccfbf1; border-radius: 10px; font-size: 12px; }
.ticket-tip { max-width: 78%; margin-top: 6px; color: #64748b; font-size: 13px; }
.ticket-tip .el-button { padding: 0 2px; vertical-align: baseline; }
footer { padding: 16px 20px; display: flex; gap: 12px; align-items: flex-end; border-top: 1px solid #e5e7eb; }
footer .el-button { height: 40px; min-width: 88px; }

/* 等待首字时的提示，圆点做呼吸动画 */
.thinking { color: #64748b; }
.thinking .dot { display: inline-block; width: 6px; height: 6px; margin-left: 6px; border-radius: 50%; background: #0f766e; animation: blink 1s infinite; vertical-align: middle; }
/* 生成中的光标，跟在文字末尾闪烁 */
.caret { display: inline-block; width: 2px; height: 15px; margin-left: 2px; background: #0f766e; animation: blink 1s step-end infinite; vertical-align: text-bottom; }
@keyframes blink { 0%, 100% { opacity: 1; } 50% { opacity: 0; } }

/* Markdown 正文样式 */
.markdown-body :deep(p) { margin: 6px 0; }
.markdown-body :deep(p:first-child) { margin-top: 0; }
.markdown-body :deep(p:last-child) { margin-bottom: 0; }
.markdown-body :deep(ul) { margin: 6px 0; padding-left: 20px; }
.markdown-body :deep(li) { margin: 2px 0; }
.markdown-body :deep(h1), .markdown-body :deep(h2), .markdown-body :deep(h3), .markdown-body :deep(h4) { margin: 10px 0 6px; font-size: 15px; color: #0f172a; }
.markdown-body :deep(code) { padding: 1px 5px; border-radius: 4px; background: #f1f5f9; color: #be123c; font-size: 13px; }
.markdown-body :deep(pre) { margin: 8px 0; padding: 10px 12px; border-radius: 8px; background: #0f172a; overflow-x: auto; }
.markdown-body :deep(pre code) { padding: 0; background: transparent; color: #e2e8f0; }
.markdown-body :deep(table) { width: 100%; margin: 8px 0; border-collapse: collapse; }
.markdown-body :deep(th), .markdown-body :deep(td) { padding: 6px 10px; border: 1px solid #e2e8f0; text-align: left; }
.markdown-body :deep(th) { background: #f8fafc; }
</style>
