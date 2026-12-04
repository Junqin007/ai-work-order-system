<template>
  <div>
    <div class="card" style="margin-bottom: 5px">
      <el-input v-model="data.content" @clear="reset" clearable @keyup.enter="load" prefix-icon="Search" style="width: 220px; margin-right: 10px" placeholder="请输入片段内容"></el-input>
      <el-select v-model="data.knowledgeBaseId" @change="loadDocument(); load()" clearable @clear="reset" style="width: 220px; margin-right: 10px" placeholder="请选择知识库">
        <el-option v-for="item in data.knowledgeBaseList" :key="item.id" :label="item.name" :value="item.id"></el-option>
      </el-select>
      <el-select v-model="data.documentId" @change="load" clearable @clear="reset" style="width: 240px; margin-right: 10px" placeholder="请选择文档">
        <el-option v-for="item in data.documentList" :key="item.id" :label="item.title" :value="item.id"></el-option>
      </el-select>
      <el-select v-model="data.vectorStatus" @change="load" clearable @clear="reset" style="width: 150px; margin-right: 10px" placeholder="向量化状态">
        <el-option label="未向量化" value="未向量化"></el-option>
        <el-option label="已向量化" value="已向量化"></el-option>
        <el-option label="向量化失败" value="向量化失败"></el-option>
      </el-select>
      <el-select v-model="data.modelConfigId" clearable style="width: 220px; margin-right: 10px" placeholder="请选择向量模型">
        <el-option v-for="item in data.vectorModelList" :key="item.id" :label="item.name" :value="item.id"></el-option>
      </el-select>
      <el-button type="success" plain :loading="data.allVectorLoading" @click="vectorizeAll">全部向量化</el-button>
      <el-button type="danger" plain @click="delBatch">批量删除</el-button>
    </div>

    <div class="card" style="margin-bottom: 5px">
      <el-table stripe :data="data.tableData" @selection-change="handleSelectionChange" tooltip-effect="dark myEffect">
        <el-table-column type="selection" width="55" />
        <el-table-column prop="knowledgeBaseName" label="所属知识库" min-width="150" />
        <el-table-column prop="documentTitle" label="文档标题" min-width="170" />
        <el-table-column prop="segmentIndex" label="序号" width="80" />
        <el-table-column prop="content" label="片段内容" min-width="360" show-overflow-tooltip />
        <el-table-column prop="charCount" label="字符数" width="90" />
        <el-table-column prop="vectorStatus" label="向量化状态" width="120">
          <template v-slot="scope">
            <el-tag type="info" v-if="scope.row.vectorStatus === '未向量化'">未向量化</el-tag>
            <el-tag type="success" v-else-if="scope.row.vectorStatus === '已向量化'">已向量化</el-tag>
            <el-tag type="danger" v-else>向量化失败</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column label="操作" width="160" fixed="right">
          <template v-slot="scope">
            <div class="action-buttons">
<!-- 查看当前行工单内容。 -->
            <el-tooltip content="查看片段内容" placement="top" :show-after="0">
              <el-button type="info" circle :icon="View" @click="viewContent(scope.row)"></el-button>
            </el-tooltip>
            <el-tooltip content="单个片段向量化" placement="top" :show-after="0">
              <el-button type="warning" circle :icon="MagicStick" :loading="data.currentVectorId === scope.row.id" @click="vectorizeOne(scope.row)"></el-button>
            </el-tooltip>
            <el-tooltip content="删除片段" placement="top" :show-after="0">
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

    <el-dialog title="知识片段内容" v-model="data.contentVisible" width="55%" destroy-on-close>
      <el-input type="textarea" :rows="18" readonly v-model="data.currentContent" placeholder="暂无片段内容"></el-input>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive } from "vue";
import request from "@/utils/request.js";
import { ElMessage, ElMessageBox } from "element-plus";
import { Delete, MagicStick, View } from "@element-plus/icons-vue";

const data = reactive({
  // 控制片段内容弹窗是否显示。
  contentVisible: false,
  // 当前弹窗里展示的片段正文。
  currentContent: '',
  // 表格数据。
  tableData: [],
  // 知识库下拉框。
  knowledgeBaseList: [],
  // 文档下拉框。
  documentList: [],
  // 向量模型下拉框。
  vectorModelList: [],
  pageNum: 1,
  pageSize: 10,
  total: 0,
  content: null,
  knowledgeBaseId: null,
  documentId: null,
  vectorStatus: null,
  modelConfigId: null,
  allVectorLoading: false,
  currentVectorId: null,
  ids: [],
  selectedRows: []
})

const loadKnowledgeBase = () => {
  // 查询所有知识库，放入知识库筛选下拉框。
  request.get('/knowledgeBase/selectAll').then(res => {
    if (res.code === '200') {
      data.knowledgeBaseList = res.data || []
    }
  })
}

const loadDocument = () => {
  // 切换知识库后，先清空已选文档。
  data.documentId = null
  // 根据知识库 id 查询知识文档。
  request.get('/knowledgeDocument/selectAll', {
    params: {
      knowledgeBaseId: data.knowledgeBaseId
    }
  }).then(res => {
    if (res.code === '200') {
      data.documentList = res.data || []
    }
  })
}

const loadVectorModel = () => {
  // 只查询启用的向量模型。
  request.get('/aiModelConfig/options', {
    params: {
      modelType: '向量模型',
      enabled: '是'
    }
  }).then(res => {
    if (res.code === '200') {
      // 放入向量模型下拉框。
      data.vectorModelList = res.data || []
    }
  })
}

const load = () => {
  // 把筛选条件和分页条件提交给后端。
  request.get('/knowledgeSegment/selectPage', {
    params: {
      pageNum: data.pageNum,
      pageSize: data.pageSize,
      content: data.content,
      knowledgeBaseId: data.knowledgeBaseId,
      documentId: data.documentId,
      vectorStatus: data.vectorStatus
    }
  }).then(res => {
    if (res.code === '200') {
      // PageInfo.list 渲染表格。
      data.tableData = res.data?.list || []
      // PageInfo.total 渲染分页。
      data.total = res.data?.total
    }
  })
}

const viewContent = (row) => {
  // 把当前行片段正文放进弹窗变量。
  data.currentContent = row.content || ''
  // 打开片段内容弹窗。
  data.contentVisible = true
}

const checkModel = () => {
  // 没有选择向量模型时，不允许向量化。
  // 如果没有选择向量模型，直接提示并停止本次请求。
  if (!data.modelConfigId) {
    ElMessage.warning("请选择向量模型")
    return false
  }
  return true
}

const vectorizeOne = (row) => {
  if (!checkModel()) {
    return
  }
  confirmRevectorize([row]).then(() => {
    data.currentVectorId = row.id
    request.post('/knowledgeSegment/vectorize/' + row.id, null, {
      timeout: 120000,
      params: {
        modelConfigId: data.modelConfigId
      }
    }).then(res => {
      if (res.code === '200') {
        ElMessage.success("向量化成功")
        load()
      } else {
        ElMessage.error(res.msg)
      }
    }).finally(() => {
      data.currentVectorId = null
    })
  }).catch(() => {})
}

const vectorizeAll = () => {
  if (!checkModel()) {
    return
  }
  if (!data.total) {
    ElMessage.warning("没有符合条件的知识片段")
    return
  }
  ElMessageBox.confirm(
    `将按当前筛选条件对全部 ${data.total} 个知识片段执行向量化，不受当前分页和勾选限制。已向量化或向量化失败的片段会先删除 PGVector 旧向量后重新写入。确定继续吗？`,
    '全部向量化确认',
    {
      type: 'warning',
      confirmButtonText: '全部向量化',
      cancelButtonText: '取消'
    }
  ).then(() => {
    data.allVectorLoading = true
    request.post('/knowledgeSegment/vectorize/all', {
      modelConfigId: data.modelConfigId,
      content: data.content,
      knowledgeBaseId: data.knowledgeBaseId,
      documentId: data.documentId,
      vectorStatus: data.vectorStatus
    }, {
      timeout: 1800000
    }).then(res => {
      if (res.code === '200') {
        ElMessage.success(`全部向量化完成，共处理 ${res.data || data.total} 个片段`)
        load()
      } else {
        ElMessage.error(res.msg)
      }
    }).finally(() => {
      data.allVectorLoading = false
    })
  }).catch(() => {})
}

const confirmRevectorize = (rows) => {
  const hasVectorized = rows.some(row => row.vectorStatus === '已向量化' || row.vectorStatus === '向量化失败')
  if (!hasVectorized) {
    return Promise.resolve()
  }
  return ElMessageBox.confirm(
    '选中的知识片段已经存在向量化结果。本次重新向量化会先删除这些片段在 PGVector 中的旧向量记录，再调用向量模型生成并写入新向量。确定继续吗？',
    '重新向量化确认',
    {
      type: 'warning',
      confirmButtonText: '继续向量化',
      cancelButtonText: '取消'
    }
  )
}

const del = (id) => {
  // 删除前先弹确认框，避免误删。
  ElMessageBox.confirm('删除后数据无法恢复，您确定删除吗？', '删除确认', { type: 'warning' }).then(() => {
    request.delete('/knowledgeSegment/delete/' + id).then(res => {
      if (res.code === '200') {
        ElMessage.success("删除成功")
        load()
      } else {
        ElMessage.error(res.msg)
      }
    })
  }).catch(() => {})
}

const delBatch = () => {
  // 没有选择数据时不请求后端。
  if (!data.ids.length) {
    ElMessage.warning("请选择数据")
    return
  }
  ElMessageBox.confirm('删除后数据无法恢复，您确定删除吗？', '删除确认', { type: 'warning' }).then(() => {
    request.delete("/knowledgeSegment/delete/batch", { data: data.ids }).then(res => {
      if (res.code === '200') {
        ElMessage.success('操作成功')
        load()
      } else {
        ElMessage.error(res.msg)
      }
    })
  }).catch(() => {})
}

const handleSelectionChange = (rows) => {
  // rows 是当前选中的表格行数组。
  data.ids = rows.map(v => v.id)
  data.selectedRows = rows
}

const reset = () => {
  // 清空片段内容查询条件。
  data.content = null
  // 清空知识库筛选。
  data.knowledgeBaseId = null
  // 清空文档筛选。
  data.documentId = null
  // 清空向量化状态筛选。
  data.vectorStatus = null
  // 清空选中的向量模型。
  data.modelConfigId = null
  // 重新加载文档下拉框。
  loadDocument()
  // 重新加载片段列表。
  load()
}

loadKnowledgeBase()
loadDocument()
loadVectorModel()
load()
</script>
<style>
.myEffect {
  max-width: 30%;
}
.action-buttons {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
