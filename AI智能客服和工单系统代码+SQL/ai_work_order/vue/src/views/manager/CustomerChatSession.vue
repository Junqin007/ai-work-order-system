<template>
  <div>
    <div class="card" style="margin-bottom: 5px">
<!-- 输入客户名称，清空时执行 reset，按回车时执行 load。 -->
      <el-input v-model="data.customerName" @clear="reset" clearable @keyup.enter="load" prefix-icon="Search" style="width: 190px; margin-right: 10px" placeholder="请输入客户名称"></el-input>
<!-- 输入会话标题，清空时执行 reset，按回车时执行 load。 -->
      <el-input v-model="data.title" @clear="reset" clearable @keyup.enter="load" prefix-icon="Search" style="width: 230px; margin-right: 10px" placeholder="请输入会话标题"></el-input>
<!-- 选择状态后立即执行 load。 -->
      <el-select v-model="data.status" clearable placeholder="会话状态" style="width: 140px; margin-right: 10px" @change="load">
        <el-option label="会话中" value="会话中"></el-option>
        <el-option label="已评价" value="已评价"></el-option>
      </el-select>
<!-- 选择满意度后立即执行 load。 -->
      <el-select v-model="data.satisfactionScore" clearable placeholder="满意度" style="width: 140px; margin-right: 10px" @change="load">
        <el-option v-for="item in [5,4,3,2,1]" :key="item" :label="item + ' 星'" :value="item"></el-option>
      </el-select>
<!-- 点击查询按钮，执行 load。 -->
      <el-button type="primary" plain @click="load">查询</el-button>
<!-- 点击重置按钮，执行 reset。 -->
      <el-button plain @click="reset">重置</el-button>
    </div>

    <div class="card" style="margin-bottom: 5px">
<!-- data.tableData 是后端分页接口返回的当前页会话列表。 -->
      <el-table stripe :data="data.tableData">
        <el-table-column prop="id" label="会话ID" width="90" />
        <el-table-column prop="customerName" label="客户名称" width="140" />
        <el-table-column prop="title" label="会话标题" min-width="220" show-overflow-tooltip />
  <!-- 状态字段根据不同值显示不同标签。 -->
        <el-table-column prop="status" label="状态" width="100">
          <template v-slot="scope">
            <el-tag type="success" v-if="scope.row.status === '已评价'">已评价</el-tag>
            <el-tag type="primary" v-else>会话中</el-tag>
          </template>
        </el-table-column>
  <!-- 有满意度评分时展示星级，没有评分时展示未评价。 -->
        <el-table-column prop="satisfactionScore" label="满意度" width="130">
          <template v-slot="scope">
            <el-rate v-if="scope.row.satisfactionScore" v-model="scope.row.satisfactionScore" disabled />
            <el-tag v-else type="info">未评价</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="satisfactionTag" label="评价标签" width="130" />
        <el-table-column prop="evaluateTime" label="评价时间" width="170" />
        <el-table-column prop="updateTime" label="更新时间" width="170" />
  <!-- 每行有两个操作：查看详情和满意度评价。 -->
        <el-table-column label="操作" width="150" fixed="right">
          <template v-slot="scope">
<!-- 点击查看按钮，把当前行数据传给 openDetail。 -->
            <el-button type="info" circle :icon="View" @click="openDetail(scope.row)"></el-button>
<!-- 点击评价按钮，把当前行会话传给 openEvaluate。 -->
            <el-button type="warning" circle :icon="Star" @click="openEvaluate(scope.row)"></el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="card" v-if="data.total">
      <el-pagination @current-change="load" background layout="prev, pager, next" :page-size="data.pageSize" v-model:current-page="data.pageNum" :total="data.total" />
    </div>

<!-- detailVisible 为 true 时展示会话详情弹窗。 -->
    <el-dialog title="会话详情" v-model="data.detailVisible" width="72%" destroy-on-close>
  <!-- 展示会话标题、客户名称、满意度。 -->
      <div class="session-summary" v-if="data.currentSession.id">
        <div>
          <strong>{{ data.currentSession.title }}</strong>
          <span>客户：{{ data.currentSession.customerName }}</span>
        </div>
        <el-rate v-if="data.currentSession.satisfactionScore" v-model="data.currentSession.satisfactionScore" disabled />
      </div>
  <!-- 遍历消息列表，客户消息和 AI 消息使用不同 class。 -->
      <div class="message-detail">
        <div v-for="item in data.messages" :key="item.id" :class="['detail-message', item.role === 'USER' ? 'user' : 'assistant']">
          <div class="detail-bubble">
            <div class="detail-role">{{ item.role === 'USER' ? '客户' : 'AI 客服' }} · {{ item.createTime }}</div>
            <div class="detail-content">{{ item.content }}</div>
        <!-- 只有 AI 回答才展示引用来源。 -->
            <div class="source-box" v-if="item.role === 'ASSISTANT' && sourceList(item.id).length">
              <div class="source-title">引用来源</div>
              <div class="source-item" v-for="source in sourceList(item.id)" :key="source.id">
                <div>
                  <b>{{ source.documentTitle || '知识片段 #' + source.segmentId }}</b>
                  <el-tag size="small">相似度 {{ formatSimilarity(source.similarity) }}</el-tag>
                </div>
                <p>{{ source.content }}</p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </el-dialog>

<!-- evaluateVisible 为 true 时展示满意度评价弹窗。 -->
    <el-dialog title="满意度评价" v-model="data.evaluateVisible" width="42%" destroy-on-close>
      <el-form ref="formRef" :model="data.form" :rules="data.rules" label-width="95px" style="padding: 20px">
    <!-- satisfactionScore 绑定评分组件，必填。 -->
        <el-form-item label="满意度" prop="satisfactionScore">
          <el-rate v-model="data.form.satisfactionScore" />
        </el-form-item>
    <!-- satisfactionTag 绑定评价标签下拉框。 -->
        <el-form-item label="评价标签" prop="satisfactionTag">
          <el-select v-model="data.form.satisfactionTag" placeholder="请选择评价标签" style="width: 100%">
            <el-option label="回答准确" value="回答准确"></el-option>
            <el-option label="处理及时" value="处理及时"></el-option>
            <el-option label="资料不足" value="资料不足"></el-option>
            <el-option label="需要人工跟进" value="需要人工跟进"></el-option>
          </el-select>
        </el-form-item>
    <!-- satisfactionComment 绑定评价内容输入框。 -->
        <el-form-item label="评价内容" prop="satisfactionComment">
          <el-input v-model="data.form.satisfactionComment" type="textarea" :rows="4" placeholder="记录客户对本次 AI 客服服务的评价"></el-input>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="data.evaluateVisible = false">取消</el-button>
          <el-button type="primary" @click="saveEvaluate">确定</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref } from "vue";
import request from "@/utils/request.js";
import { ElMessage } from "element-plus";
import { Star, View } from "@element-plus/icons-vue";

// formRef 用来触发 Element Plus 表单校验。
const formRef = ref()

// data 保存页面上所有业务状态。
const data = reactive({
  // 控制会话详情弹窗显示隐藏。
  detailVisible: false,
  // 控制满意度评价弹窗显示隐藏。
  evaluateVisible: false,
  // 当前正在查看的会话基础信息。
  currentSession: {},
  // 满意度评价表单对象。
  form: {},
  // 会话列表数据。
  tableData: [],
  // 当前会话的消息列表。
  messages: [],
  // 当前会话的 RAG 引用来源列表。
  sources: [],
  // 当前页码。
  pageNum: 1,
  // 每页数量。
  pageSize: 10,
  // 总记录数。
  total: 0,
  // 客户名称筛选条件。
  customerName: null,
  // 会话标题筛选条件。
  title: null,
  // 会话状态筛选条件。
  status: null,
  // 满意度评分筛选条件。
  satisfactionScore: null,
  // 表单校验规则，评价时必须选择满意度评分。
  rules: {
    satisfactionScore: [{ required: true, message: '请选择满意度评分', trigger: 'change' }]
  }
})

// load 负责把筛选条件和分页参数提交给后端。
const load = () => {
  request.get('/customerChatSession/selectPage', {
    params: {
      // 当前页码。
      pageNum: data.pageNum,
      // 每页数量。
      pageSize: data.pageSize,
      // 客户名称模糊查询条件。
      customerName: data.customerName,
      // 会话标题模糊查询条件。
      title: data.title,
      // 会话状态精确筛选条件。
      status: data.status,
      // 满意度评分精确筛选条件。
      satisfactionScore: data.satisfactionScore
    }
  }).then(res => {
    if (res.code === '200') {
      // 后端 PageInfo.list 是当前页数据。
      data.tableData = res.data?.list || []
      // 后端 PageInfo.total 是总记录数，用于分页组件展示页数。
      data.total = res.data?.total
    }
  })
}

// openDetail 根据会话 ID 请求详情。
const openDetail = (row) => {
  request.get('/customerChatSession/detail/' + row.id).then(res => {
    if (res.code === '200') {
      // session 是会话基础信息。
      data.currentSession = res.data?.session || {}
      // messages 是该会话下的全部消息。
      data.messages = res.data?.messages || []
      // sources 是该会话下所有 AI 回答引用来源。
      data.sources = res.data?.sources || []
      // 数据加载完成后打开详情弹窗。
      data.detailVisible = true
    } else {
      // 后端返回错误时提示用户。
        // 后端校验失败时展示错误信息。
      ElMessage.error(res.msg)
    }
  })
}

// openEvaluate 负责把当前行会话数据复制到评价表单。
const openEvaluate = (row) => {
  // 深拷贝当前行，避免弹窗中修改 form 时直接影响表格行数据。
  data.form = JSON.parse(JSON.stringify(row))
  // 如果这条会话还没有评分，默认给 5 星，方便管理员快速评价。
  if (!data.form.satisfactionScore) {
    data.form.satisfactionScore = 5
  }
  // 打开评价弹窗。
  data.evaluateVisible = true
}

// saveEvaluate 负责校验表单并提交评价。
const saveEvaluate = () => {
  formRef.value.validate(valid => {
    // 校验不通过就停止提交。
    if (!valid) {
      return
    }
    // 把 data.form 提交给后端，里面包含 id、satisfactionScore、satisfactionTag、satisfactionComment。
    request.put('/customerChatSession/evaluate', data.form).then(res => {
      if (res.code === '200') {
        // 评价成功后提示用户。
        ElMessage.success('评价成功')
        // 关闭评价弹窗。
        data.evaluateVisible = false
        // 重新加载列表，让评分、标签、评价时间、状态刷新出来。
  // 重新请求列表。
        load()
      } else {
        ElMessage.error(res.msg)
      }
    })
  })
}

// 根据 AI 消息 ID，从来源列表中筛选属于这条回答的来源。
const sourceList = (messageId) => {
  return data.sources.filter(item => item.messageId === messageId)
}

// 把相似度格式化为两位小数，页面展示更整齐。
const formatSimilarity = (value) => {
  return Number(value || 0).toFixed(2)
}

// reset 清空所有筛选条件，然后重新查询第一页数据。
// reset 清空筛选条件并重新查询。
const reset = () => {
  // 清空客户名称。
  data.customerName = null
  // 清空会话标题。
  data.title = null
  // 清空会话状态。
  data.status = null
  // 清空满意度评分。
  data.satisfactionScore = null
  load()
}

load()
</script>

<style scoped>
.session-summary {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 14px;
  margin-bottom: 12px;
  border: 1px solid #e8ecf2;
  border-radius: 8px;
  background: #f8fafc;
}

.session-summary span {
  margin-left: 14px;
  color: #606266;
}

.message-detail {
  max-height: 60vh;
  overflow-y: auto;
  padding: 12px;
  background: #f7f9fc;
  border-radius: 8px;
}

.detail-message {
  display: flex;
  margin-bottom: 14px;
}

.detail-message.user {
  justify-content: flex-end;
}

.detail-bubble {
  max-width: 78%;
  padding: 12px 14px;
  border: 1px solid #e8ecf2;
  border-radius: 8px;
  background: #ffffff;
}

.detail-message.user .detail-bubble {
  color: #ffffff;
  background: #2563eb;
  border-color: #2563eb;
}

.detail-role {
  margin-bottom: 6px;
  font-size: 12px;
  opacity: 0.72;
}

.detail-content {
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.source-box {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid #e8ecf2;
}

.source-title {
  margin-bottom: 8px;
  color: #303133;
  font-weight: 600;
}

.source-item {
  padding: 10px;
  margin-bottom: 8px;
  border-radius: 6px;
  background: #fbfdff;
  border: 1px solid #edf0f5;
}

.source-item div {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
}

.source-item p {
  margin: 0;
  color: #4b5563;
  line-height: 1.6;
  word-break: break-word;
}
</style>
