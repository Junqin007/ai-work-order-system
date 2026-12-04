<template>
  <div class="service-chat">
    <div class="chat-config card">
      <el-select v-model="data.chatModelConfigId" clearable style="width: 250px" placeholder="请选择聊天模型">
        <el-option v-for="item in data.chatModelList" :key="item.id" :label="item.name + '（' + item.modelName + '）'" :value="item.id"></el-option>
      </el-select>
      <el-select v-model="data.embeddingModelConfigId" clearable style="width: 250px" placeholder="请选择向量模型">
        <el-option v-for="item in data.embeddingModelList" :key="item.id" :label="item.name + '（' + item.modelName + '）'" :value="item.id"></el-option>
      </el-select>
      <div class="config-item">
        <span>召回数量</span>
        <el-input-number v-model="data.topK" :min="1" :max="10" controls-position="right" style="width: 110px" />
      </div>
      <div class="config-item similarity-item">
        <span>相似度</span>
        <el-slider v-model="data.similarityThreshold" :min="0" :max="1" :step="0.05" style="width: 150px" />
        <b>{{ data.similarityThreshold.toFixed(2) }}</b>
      </div>
      <el-button @click="newSession">新会话</el-button>
    </div>

    <div class="chat-layout">
      <section class="dialog-panel card">
        <div class="dialog-header">
          <div>
            <h3>AI 客服接待台</h3>
            <p>基于已向量化的客服知识片段回答客户问题</p>
          </div>
          <el-tag type="success" v-if="data.sessionId">会话 #{{ data.sessionId }}</el-tag>
          <el-tag type="info" v-else>新会话</el-tag>
        </div>

        <div class="message-list" ref="messageRef">
          <div v-for="(item, index) in data.messages" :key="index" :class="['message-row', item.role]">
            <div class="message-bubble">
              <div class="message-name">{{ item.role === 'user' ? '客户' : 'AI 客服' }}</div>
              <div class="message-content">{{ item.content }}</div>
            </div>
          </div>
        </div>

        <div class="question-area">
          <el-input
              v-model="data.question"
              type="textarea"
              :rows="3"
              resize="none"
              placeholder="请输入客户咨询内容，例如：发票开错了应该怎么处理？"
              @keyup.ctrl.enter="ask"
          ></el-input>
          <el-button type="primary" :loading="data.loading" @click="ask">发送</el-button>
        </div>
      </section>

      <aside class="source-panel card">
        <div class="source-header">
          <div>
            <h3>RAG 引用来源</h3>
            <p>展示本轮回答命中的知识片段</p>
          </div>
          <el-tag type="warning" v-if="data.sources.length">{{ data.sources.length }} 条</el-tag>
          <el-tag type="info" v-else>暂无</el-tag>
        </div>

        <div class="source-list" v-if="data.sources.length">
          <div class="source-item" v-for="item in data.sources" :key="item.segmentId">
            <div class="source-title">
              <span>{{ item.documentTitle || '知识片段 #' + item.segmentId }}</span>
              <el-tag size="small">相似度 {{ formatSimilarity(item.similarity) }}</el-tag>
            </div>
            <p>{{ item.content }}</p>
          </div>
        </div>
        <el-empty v-else description="发送问题后展示引用来源" />
      </aside>
    </div>
  </div>
</template>

<script setup>
import { nextTick, reactive, ref } from "vue";
import request from "@/utils/request.js";
import { ElMessage } from "element-plus";

const messageRef = ref()

const data = reactive({
  // 聊天模型下拉框数据。
  chatModelList: [],
  // 向量模型下拉框数据。
  embeddingModelList: [],
  // 当前选择的聊天模型 ID。
  chatModelConfigId: null,
  // 当前选择的向量模型 ID。
  embeddingModelConfigId: null,
  // 召回知识片段数量。
  topK: 5,
  // 相似度阈值。
  similarityThreshold: 0.2,
  // 当前会话 ID，没有值表示新会话。
  sessionId: null,
  // 输入框里的客户问题。
  question: '',
  // 发送按钮 loading。
  loading: false,
  // 页面聊天消息。
  messages: [
    {
      role: 'assistant',
      content: '你好，我是 AI 智能客服。请输入客户问题，我会检索知识库并给出可追溯来源的回答。'
    }
  ],
  // 本轮回答命中的 RAG 引用来源。
  sources: []
})

const loadModelList = () => {
  // 查询所有启用的模型配置。
  request.get('/aiModelConfig/options', {
    params: {
      enabled: '是'
    }
  }).then(res => {
    if (res.code === '200') {
      const list = res.data || []
      // 聊天模型用于生成 AI 客服回答。
      data.chatModelList = list.filter(item => item.modelType === '聊天模型')
      // 向量模型用于把客户问题转成 Embedding。
      data.embeddingModelList = list.filter(item => item.modelType === '向量模型')
      // 默认选中第一个聊天模型。
      if (!data.chatModelConfigId && data.chatModelList.length) {
        data.chatModelConfigId = data.chatModelList[0].id
      }
      // 默认选中第一个向量模型。
      if (!data.embeddingModelConfigId && data.embeddingModelList.length) {
        data.embeddingModelConfigId = data.embeddingModelList[0].id
      }
    }
  })
}

const ask = () => {
  // 没选聊天模型时，不能发送问题。
  // 没有选择聊天模型时不能发送。
  if (!data.chatModelConfigId) {
    ElMessage.warning('请选择聊天模型')
    return
  }
  // 没选向量模型时，不能做问题向量化。
  // 没有选择向量模型时不能发送。
  if (!data.embeddingModelConfigId) {
    ElMessage.warning('请选择向量模型')
    return
  }
  // 问题为空时不请求后端。
  if (!data.question.trim()) {
    ElMessage.warning('请输入客户问题')
    return
  }

  // 取出问题文本。
  // 取出客户问题。
  const question = data.question.trim()
  // 先把客户问题追加到页面消息列表。
  // 先把客户问题显示到左侧聊天列表。
  data.messages.push({ role: 'user', content: question })
  // 清空输入框。
  data.question = ''
  // 开启发送按钮 loading。
  data.loading = true
  scrollToBottom()

  request.post('/customerChat/ask', {
    sessionId: data.sessionId,
    question,
    chatModelConfigId: data.chatModelConfigId,
    embeddingModelConfigId: data.embeddingModelConfigId,
    topK: data.topK,
    similarityThreshold: data.similarityThreshold
  }, {
    timeout: 120000
  }).then(res => {
    if (res.code === '200') {
      // 保存后端返回的会话 id。
      // 保存后端返回的会话 ID。
      data.sessionId = res.data?.sessionId
      // 保存 RAG 召回来源，右侧来源面板会展示。
      // 保存本轮回答的引用来源。
      data.sources = res.data?.sources || []
      // 把 AI 回答追加到聊天消息列表。
      // 把 AI 回答追加到聊天列表。
      data.messages.push({
        role: 'assistant',
        content: res.data?.answer || '暂无回答'
      })
      scrollToBottom()
    } else {
      ElMessage.error(res.msg)
    }
  }).finally(() => {
    data.loading = false
  })
}

const newSession = () => {
  // 清空当前会话 ID，下次发送问题时后端会创建新会话。
  data.sessionId = null
  data.question = ''
  // 清空右侧引用来源。
  data.sources = []
  // 重置聊天列表。
  data.messages = [
    {
      role: 'assistant',
      content: '已开启新的客服会话，请输入客户问题。'
    }
  ]
}

const scrollToBottom = () => {
  nextTick(() => {
    if (messageRef.value) {
      messageRef.value.scrollTop = messageRef.value.scrollHeight
    }
  })
}

const formatSimilarity = (value) => {
  // 相似度统一保留两位小数展示。
  return Number(value || 0).toFixed(2)
}

loadModelList()
</script>

<style scoped>
.service-chat {
  height: calc(100vh - 92px);
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.chat-config {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 62px;
}

.config-item {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #606266;
}

.similarity-item {
  min-width: 240px;
}

.similarity-item b {
  color: #2563eb;
  font-weight: 600;
}

.chat-layout {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 380px;
  gap: 12px;
}

.dialog-panel,
.source-panel {
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.dialog-header,
.source-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  padding-bottom: 12px;
  border-bottom: 1px solid #edf0f5;
}

.dialog-header h3,
.source-header h3 {
  margin: 0 0 6px;
  font-size: 18px;
}

.dialog-header p,
.source-header p {
  margin: 0;
  color: #8a95a5;
  font-size: 13px;
}

.message-list {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
  margin-top: 12px;
  background: #f7f9fc;
  border: 1px solid #edf0f5;
  border-radius: 6px;
}

.message-row {
  display: flex;
  margin-bottom: 14px;
}

.message-row.user {
  justify-content: flex-end;
}

.message-bubble {
  max-width: 76%;
  padding: 12px 14px;
  border-radius: 8px;
  background: #ffffff;
  border: 1px solid #e8ecf2;
}

.message-row.user .message-bubble {
  color: #ffffff;
  background: #2563eb;
  border-color: #2563eb;
}

.message-name {
  margin-bottom: 6px;
  font-size: 12px;
  opacity: 0.72;
}

.message-content {
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.question-area {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 96px;
  gap: 10px;
  margin-top: 12px;
}

.source-list {
  flex: 1;
  overflow-y: auto;
  padding-top: 12px;
}

.source-item {
  padding: 12px;
  margin-bottom: 10px;
  border: 1px solid #e6ebf2;
  border-radius: 8px;
  background: #fbfdff;
}

.source-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
  color: #303133;
  font-weight: 600;
}

.source-item p {
  margin: 0;
  color: #4b5563;
  line-height: 1.65;
  word-break: break-word;
}
</style>
