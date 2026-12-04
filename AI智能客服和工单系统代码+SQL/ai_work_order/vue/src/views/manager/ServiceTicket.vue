<template>
  <div>
    <div class="card" style="margin-bottom: 5px">
<!-- 按工单编号模糊查询。 -->
      <el-input v-model="data.ticketNo" @clear="reset" clearable @keyup.enter="load" prefix-icon="Search" style="width: 180px; margin-right: 10px" placeholder="请输入工单编号"></el-input>
<!-- 按工单标题模糊查询。 -->
      <el-input v-model="data.title" @clear="reset" clearable @keyup.enter="load" prefix-icon="Search" style="width: 220px; margin-right: 10px" placeholder="请输入工单标题"></el-input>
<!-- 按工单分类筛选。 -->
      <el-select v-model="data.categoryId" clearable placeholder="工单分类" style="width: 150px; margin-right: 10px" @change="load">
        <el-option v-for="item in data.categoryList" :key="item.id" :label="item.name" :value="item.id"></el-option>
      </el-select>
<!-- 按优先级筛选。 -->
      <el-select v-model="data.priority" clearable placeholder="优先级" style="width: 120px; margin-right: 10px" @change="load">
        <el-option label="高" value="高"></el-option>
        <el-option label="中" value="中"></el-option>
        <el-option label="低" value="低"></el-option>
      </el-select>
<!-- 按状态筛选。 -->
      <el-select v-model="data.status" clearable placeholder="状态" style="width: 130px; margin-right: 10px" @change="load">
        <el-option label="待处理" value="待处理"></el-option>
        <el-option label="处理中" value="处理中"></el-option>
        <el-option label="已解决" value="已解决"></el-option>
        <el-option label="已关闭" value="已关闭"></el-option>
      </el-select>
<!-- AI 分类需要聊天模型。 -->
<!-- 选择聊天模型，供 AI 分类和 AI 回复建议使用。 -->
<!-- 选择聊天模型，负责生成回复文本。 -->
      <el-select v-model="data.modelConfigId" clearable placeholder="请选择AI模型" style="width: 210px; margin-right: 10px">
        <el-option v-for="item in data.chatModelList" :key="item.id" :label="item.name" :value="item.id"></el-option>
      </el-select>
<!-- 选择向量模型，负责把工单内容转成 Embedding。 -->
<!-- 选择向量模型，供 AI 回复建议检索知识库使用。 -->
      <el-select v-model="data.embeddingModelConfigId" clearable placeholder="请选择向量模型" style="width: 210px; margin-right: 10px">
        <el-option v-for="item in data.embeddingModelList" :key="item.id" :label="item.name" :value="item.id"></el-option>
      </el-select>
      <el-button type="danger" plain @click="delBatch">批量删除</el-button>
    </div>

    <div class="card" style="margin-bottom: 5px">
      <el-table stripe :data="data.tableData" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="55" />
        <el-table-column prop="ticketNo" label="工单编号" width="170" />
        <el-table-column prop="title" label="工单标题" min-width="200" show-overflow-tooltip />
        <el-table-column prop="customerName" label="客户名称" width="130" />
        <el-table-column prop="categoryName" label="分类" width="120" />
        <el-table-column prop="priority" label="优先级" width="90">
          <template v-slot="scope">
            <el-tag type="danger" v-if="scope.row.priority === '高'">高</el-tag>
            <el-tag type="warning" v-else-if="scope.row.priority === '中'">中</el-tag>
            <el-tag type="info" v-else>低</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template v-slot="scope">
            <el-tag type="info" v-if="scope.row.status === '待处理'">待处理</el-tag>
            <el-tag type="primary" v-else-if="scope.row.status === '处理中'">处理中</el-tag>
            <el-tag type="success" v-else-if="scope.row.status === '已解决'">已解决</el-tag>
            <el-tag type="warning" v-else>已关闭</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="assigneeName" label="处理人" width="120" />
        <el-table-column prop="source" label="来源" width="110" />
<!-- 展示 AI 识别出的分类名称。 -->
        <el-table-column prop="aiCategoryName" label="AI分类" width="120" />
<!-- 展示 AI 识别出的优先级。 -->
        <el-table-column prop="aiPriority" label="AI优先级" width="100">
          <template v-slot="scope">
            <el-tag type="danger" v-if="scope.row.aiPriority === '高'">高</el-tag>
            <el-tag type="warning" v-else-if="scope.row.aiPriority === '中'">中</el-tag>
            <el-tag type="info" v-else-if="scope.row.aiPriority === '低'">低</el-tag>
            <el-tag type="info" v-else>未识别</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="updateTime" label="更新时间" width="170" />
        <el-table-column label="操作" width="300" fixed="right">
          <template v-slot="scope">
            <div class="action-buttons">
            <el-tooltip content="查看工单内容" placement="top" :show-after="0">
              <span><el-button type="info" circle :icon="View" :disabled="isResolved(scope.row)" @click="viewContent(scope.row)"></el-button></span>
            </el-tooltip>
<!-- AI 分类按钮。 -->
<!-- 点击魔法棒按钮，执行当前工单的 AI 分类。 -->
            <el-tooltip content="AI分类和优先级识别" placement="top" :show-after="0">
              <span><el-button type="warning" circle :icon="MagicStick" :disabled="isResolved(scope.row)" :loading="data.currentClassifyId === scope.row.id" @click="classifyTicket(scope.row)"></el-button></span>
            </el-tooltip>
<!-- AI 回复建议按钮。 -->
<!-- 点击绿色按钮，为当前行工单生成 AI 回复建议。 -->
            <el-tooltip content="生成AI回复建议" placement="top" :show-after="0">
              <span><el-button type="success" circle :icon="ChatLineRound" :disabled="isResolved(scope.row)" :loading="data.currentReplyId === scope.row.id" @click="suggestReply(scope.row)"></el-button></span>
            </el-tooltip>
<!-- 打开客服处理弹窗。 -->
<!-- 点击处理按钮，打开客服处理弹窗。 -->
            <el-tooltip content="处理工单" placement="top" :show-after="0">
              <span><el-button type="primary" circle :icon="Finished" :disabled="isResolved(scope.row)" @click="openHandle(scope.row)"></el-button></span>
            </el-tooltip>
            <el-tooltip content="删除工单" placement="top" :show-after="0">
              <el-button type="danger" circle :icon="Delete" @click="del(scope.row.id)"></el-button>
            </el-tooltip>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="card" v-if="data.total">
      <el-pagination @current-change="load" background layout="prev, pager, next" :page-size="data.pageSize" v-model:current-page="data.pageNum" :total="data.total" />
    </div>

    <el-dialog title="工单内容" v-model="data.contentVisible" width="50%" destroy-on-close>
<!-- 展示基础信息。 -->
      <el-descriptions :column="2" border style="margin-bottom: 12px">
        <el-descriptions-item label="工单编号">{{ data.current.ticketNo }}</el-descriptions-item>
        <el-descriptions-item label="客户名称">{{ data.current.customerName }}</el-descriptions-item>
        <el-descriptions-item label="分类">{{ data.current.categoryName }}</el-descriptions-item>
        <el-descriptions-item label="优先级">{{ data.current.priority }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ data.current.status }}</el-descriptions-item>
        <el-descriptions-item label="处理人">{{ data.current.assigneeName }}</el-descriptions-item>
        <el-descriptions-item label="AI分类">{{ data.current.aiCategoryName || '未识别' }}</el-descriptions-item>
        <el-descriptions-item label="AI优先级">{{ data.current.aiPriority || '未识别' }}</el-descriptions-item>
      </el-descriptions>
<!-- 只读展示工单内容。 -->
      <el-input type="textarea" :rows="8" readonly v-model="data.current.content"></el-input>
<!-- 有 AI 分类结果时展示。 -->
<!-- 已经有 AI 理由或建议时展示这一块。 -->
      <el-descriptions :column="1" border style="margin-top: 12px" v-if="data.current.aiReason || data.current.aiSuggestion">
        <el-descriptions-item label="AI识别理由">{{ data.current.aiReason }}</el-descriptions-item>
        <el-descriptions-item label="AI处理建议">{{ data.current.aiSuggestion }}</el-descriptions-item>
        <el-descriptions-item label="AI识别时间">{{ data.current.aiClassifyTime }}</el-descriptions-item>
      </el-descriptions>
<!-- 有回复或处理结果时展示。 -->
<!-- 有 AI 回复建议、客户回复或处理结果时展示。 -->
      <el-descriptions :column="1" border style="margin-top: 12px" v-if="data.current.aiReplySuggestion || data.current.customerReply || data.current.handleResult">
        <el-descriptions-item label="AI回复建议">{{ data.current.aiReplySuggestion }}</el-descriptions-item>
        <el-descriptions-item label="实际客户回复">{{ data.current.customerReply }}</el-descriptions-item>
        <el-descriptions-item label="处理结果">{{ data.current.handleResult }}</el-descriptions-item>
        <el-descriptions-item label="处理时间">{{ data.current.handleTime }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>

    <el-dialog title="客服处理" v-model="data.handleVisible" width="52%" destroy-on-close>
      <el-form ref="handleFormRef" :model="data.handleForm" :rules="data.handleRules" label-width="95px" style="padding: 20px">
<!-- 工单状态必填。 -->
        <el-form-item label="工单状态" prop="status">
          <el-select v-model="data.handleForm.status" style="width: 100%">
            <el-option label="处理中" value="处理中"></el-option>
            <el-option label="已解决" value="已解决"></el-option>
            <el-option label="已关闭" value="已关闭"></el-option>
          </el-select>
        </el-form-item>
<!-- AI 建议只读展示。 -->
<!-- AI 建议只读展示，客服不能在这里直接改 AI 原文。 -->
        <el-form-item label="AI建议">
          <el-input type="textarea" :rows="5" readonly v-model="data.handleForm.aiReplySuggestion" placeholder="可先生成AI回复建议"></el-input>
        </el-form-item>
<!-- 客户回复必填。 -->
<!-- 客服最终回复必填，可以基于 AI 建议修改。 -->
        <el-form-item label="客户回复" prop="customerReply">
          <el-input type="textarea" :rows="5" v-model="data.handleForm.customerReply" placeholder="填写最终发送给客户的回复内容"></el-input>
        </el-form-item>
<!-- 处理结果必填。 -->
        <el-form-item label="处理结果" prop="handleResult">
          <el-input type="textarea" :rows="3" v-model="data.handleForm.handleResult" placeholder="记录工单处理结论"></el-input>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="data.handleVisible = false">取消</el-button>
          <el-button type="primary" @click="saveHandle">确定</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref } from "vue";
import request from "@/utils/request.js";
import { ElMessage, ElMessageBox } from "element-plus";
import { ChatLineRound, Delete, Finished, MagicStick, View } from "@element-plus/icons-vue";

// 工单处理表单引用。
const handleFormRef = ref()

// data 保存工单管理页面全部状态。
const data = reactive({
  // 控制工单内容弹窗。
  contentVisible: false,
  // 控制客服处理弹窗。
  handleVisible: false,
  // 客服处理表单。
  handleForm: {},
  // 当前查看的工单。
  current: {},
  // 工单表格数据。
  tableData: [],
  // 启用分类列表。
  categoryList: [],
  // 聊天模型列表，用于 AI 分类和回复建议。
  chatModelList: [],
  // 向量模型列表，用于 AI 回复建议。
  embeddingModelList: [],
  pageNum: 1,
  pageSize: 10,
  total: 0,
  ticketNo: null,
  title: null,
  categoryId: null,
  priority: null,
  status: null,
  modelConfigId: null,
  embeddingModelConfigId: null,
  currentClassifyId: null,
  currentReplyId: null,
  ids: [],
  handleRules: {
    status: [{ required: true, message: '请选择工单状态', trigger: 'change' }],
    customerReply: [{ required: true, message: '请输入客户回复', trigger: 'blur' }],
    handleResult: [{ required: true, message: '请输入处理结果', trigger: 'blur' }]
  }
})

// 加载启用分类，用于查询条件。
const loadCategory = () => {
  request.get('/ticketCategory/selectAll', { params: { status: '启用' } }).then(res => {
    if (res.code === '200') {
      data.categoryList = res.data || []
    }
  })
}

// 加载启用的聊天模型。
const loadChatModel = () => {
  request.get('/aiModelConfig/options', {
    params: {
      modelType: '聊天模型',
      enabled: '是'
    }
  }).then(res => {
    if (res.code === '200') {
      data.chatModelList = res.data || []
      if (!data.modelConfigId && data.chatModelList.length) {
        data.modelConfigId = data.chatModelList[0].id
      }
    }
  })
}

// 加载启用的向量模型。
const loadEmbeddingModel = () => {
  request.get('/aiModelConfig/options', {
    params: {
      modelType: '向量模型',
      enabled: '是'
    }
  }).then(res => {
    if (res.code === '200') {
      data.embeddingModelList = res.data || []
      if (!data.embeddingModelConfigId && data.embeddingModelList.length) {
        data.embeddingModelConfigId = data.embeddingModelList[0].id
      }
    }
  })
}

// load 分页查询工单列表。
const load = () => {
  request.get('/serviceTicket/selectPage', {
    params: {
      pageNum: data.pageNum,
      pageSize: data.pageSize,
      ticketNo: data.ticketNo,
      title: data.title,
      categoryId: data.categoryId,
      priority: data.priority,
      status: data.status
    }
  }).then(res => {
    if (res.code === '200') {
      data.tableData = res.data?.list || []
      data.total = res.data?.total
    }
  })
}

// 保存当前行并打开查看弹窗。
const viewContent = (row) => {
  data.current = row
  data.contentVisible = true
}

// classifyTicket 调用 AI 分类接口。
// classifyTicket 调用后端 AI 分类接口。
const classifyTicket = (row) => {
  // 必须先选择聊天模型。
  // 必须先选择聊天模型。
  if (!data.modelConfigId) {
    ElMessage.warning('请选择AI模型')
    return
  }
  // 记录当前正在识别的工单 ID，让按钮显示 loading。
  data.currentClassifyId = row.id
  request.post('/serviceTicket/classify/' + row.id, null, {
    params: {
      // 把聊天模型配置 ID 传给后端。
      modelConfigId: data.modelConfigId
    },
    // 模型调用时间可能较长，所以设置 120 秒超时。
    // 模型调用可能较慢，设置 120 秒超时。
    timeout: 120000
  }).then(res => {
    if (res.code === '200') {
      ElMessage.success('AI识别完成')
      load()
    } else {
      ElMessage.error(res.msg)
    }
  }).finally(() => {
    // 请求结束后清空 loading 状态。
    data.currentClassifyId = null
  })
}

// suggestReply 调用 AI 回复建议接口。
// suggestReply 为当前工单生成 AI 回复建议。
const suggestReply = (row) => {
  if (!data.modelConfigId) {
    ElMessage.warning('请选择AI模型')
    return
  }
  // 必须先选择向量模型。
  if (!data.embeddingModelConfigId) {
    ElMessage.warning('请选择向量模型')
    return
  }
  // 记录当前正在生成建议的工单 ID，让按钮显示 loading。
  data.currentReplyId = row.id
  request.post('/serviceTicket/replySuggest/' + row.id, {
    // 聊天模型配置 ID。
    chatModelConfigId: data.modelConfigId,
    // 向量模型配置 ID。
    embeddingModelConfigId: data.embeddingModelConfigId,
    // 最多召回 5 条知识片段。
    topK: 5,
    similarityThreshold: 0.2
  }, {
    timeout: 120000
  }).then(res => {
    if (res.code === '200') {
      ElMessage.success('AI回复建议已生成')
      const updatedTicket = res.data || {}
      updateTicketInTable(updatedTicket)
      openHandle(updatedTicket)
      load()
    } else {
      ElMessage.error(res.msg)
    }
  }).finally(() => {
    data.currentReplyId = null
  })
}

const updateTicketInTable = (ticket) => {
  if (!ticket.id) {
    return
  }
  const index = data.tableData.findIndex(item => item.id === ticket.id)
  if (index > -1) {
    data.tableData[index] = {
      ...data.tableData[index],
      ...ticket
    }
  }
}

const isResolved = (row) => row.status === '已解决'

// openHandle 初始化处理表单。
// openHandle 初始化客服处理表单。
const openHandle = (row) => {
  // 深拷贝当前行工单数据。
  data.handleForm = JSON.parse(JSON.stringify(row))
  // 待处理工单默认切换到处理中。
  if (!data.handleForm.status || data.handleForm.status === '待处理') {
    data.handleForm.status = '处理中'
  }
  // 如果客户回复为空，但已经有 AI 建议，默认把 AI 建议带入客户回复。
  if (!data.handleForm.customerReply && data.handleForm.aiReplySuggestion) {
    data.handleForm.customerReply = data.handleForm.aiReplySuggestion
  }
  // 打开处理弹窗。
  data.handleVisible = true
}

// saveHandle 保存客服处理结果。
// saveHandle 保存客服最终处理结果。
const saveHandle = () => {
  handleFormRef.value.validate(valid => {
    if (!valid) {
      return
    }
    request.put('/serviceTicket/handle', data.handleForm).then(res => {
      if (res.code === '200') {
        ElMessage.success('处理结果已保存')
        data.handleVisible = false
        load()
      } else {
        ElMessage.error(res.msg)
      }
    })
  })
}

const del = (id) => {
  ElMessageBox.confirm('删除后数据无法恢复，您确定删除吗？', '删除确认', { type: 'warning' }).then(() => {
    request.delete('/serviceTicket/delete/' + id).then(res => {
      if (res.code === '200') {
        ElMessage.success("删除成功")
        load()
      } else {
        ElMessage.error(res.msg)
      }
    })
  }).catch(() => {})
}

// 批量删除工单。
const delBatch = () => {
  if (!data.ids.length) {
    ElMessage.warning("请选择数据")
    return
  }
  ElMessageBox.confirm('删除后数据无法恢复，您确定删除吗？', '删除确认', { type: 'warning' }).then(() => {
    request.delete("/serviceTicket/delete/batch", { data: data.ids }).then(res => {
      if (res.code === '200') {
        ElMessage.success('操作成功')
        load()
      } else {
        ElMessage.error(res.msg)
      }
    })
  }).catch(() => {})
}

// 表格勾选变化时记录选中的工单 ID。
const handleSelectionChange = (rows) => {
  data.ids = rows.map(v => v.id)
}

// 清空工单筛选条件和模型选择并重新查询。
const reset = () => {
  data.ticketNo = null
  data.title = null
  data.categoryId = null
  data.priority = null
  data.status = null
  data.modelConfigId = null
  data.embeddingModelConfigId = null
  load()
}

// 页面初始化时依次加载基础数据和工单列表。
loadCategory()
loadChatModel()
loadEmbeddingModel()
load()
</script>

<style scoped>
.action-buttons {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
