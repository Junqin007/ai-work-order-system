<template>
  <div>
    <div class="card" style="margin-bottom: 5px">
      <el-input v-model="data.title" @clear="reset" clearable @keyup.enter="load" prefix-icon="Search" style="width: 220px; margin-right: 10px" placeholder="请输入文档标题"></el-input>
      <el-select v-model="data.knowledgeBaseId" @change="load" clearable @clear="reset" style="width: 220px; margin-right: 10px" placeholder="请选择知识库">
        <el-option v-for="item in data.knowledgeBaseList" :key="item.id" :label="item.name" :value="item.id"></el-option>
      </el-select>
      <el-select v-model="data.parseStatus" @change="load" clearable @clear="reset" style="width: 150px; margin-right: 10px" placeholder="解析状态">
        <el-option label="待解析" value="待解析"></el-option>
        <el-option label="已解析" value="已解析"></el-option>
        <el-option label="解析失败" value="解析失败"></el-option>
      </el-select>
      <el-button type="primary" plain @click="handleAdd">上传文档</el-button>
      <el-button type="danger" plain @click="delBatch">批量删除</el-button>
    </div>

    <div class="card" style="margin-bottom: 5px">
      <el-table stripe :data="data.tableData" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="55" />
        <el-table-column prop="title" label="文档标题" min-width="180" />
        <el-table-column prop="knowledgeBaseName" label="所属知识库" min-width="160" />
        <el-table-column prop="fileName" label="文件名" min-width="220" show-overflow-tooltip />
        <el-table-column prop="fileType" label="类型" width="90" />
        <el-table-column prop="fileSize" label="大小" width="100" />
        <el-table-column prop="parseStatus" label="解析状态" width="110">
          <template v-slot="scope">
            <el-tag type="warning" v-if="scope.row.parseStatus === '待解析'">待解析</el-tag>
            <el-tag type="success" v-else-if="scope.row.parseStatus === '已解析'">已解析</el-tag>
            <el-tag type="danger" v-else>解析失败</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="vectorStatus" label="向量化状态" width="120">
          <template v-slot="scope">
            <el-tag type="info" v-if="scope.row.vectorStatus === '未向量化'">未向量化</el-tag>
            <el-tag type="success" v-else-if="scope.row.vectorStatus === '已向量化'">已向量化</el-tag>
            <el-tag type="danger" v-else>向量化失败</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column prop="parseTime" label="解析时间" width="170" />
        <el-table-column label="操作" width="300" fixed="right">
          <template v-slot="scope">
            <div class="action-buttons">
            <el-tooltip content="解析文档" placement="top" :show-after="0">
              <el-button type="warning" circle :icon="MagicStick" @click="parse(scope.row)"></el-button>
            </el-tooltip>
            <el-tooltip content="生成知识片段" placement="top" :show-after="0">
              <el-button type="primary" circle :icon="Scissor" @click="generateSegment(scope.row)"></el-button>
            </el-tooltip>
            <el-tooltip content="查看解析文本" placement="top" :show-after="0">
              <el-button type="info" circle :icon="View" @click="viewParsedText(scope.row)"></el-button>
            </el-tooltip>
            <el-tooltip content="下载原文档" placement="top" :show-after="0">
              <el-button type="success" circle :icon="Download" @click="download(scope.row.fileUrl)"></el-button>
            </el-tooltip>
            <el-tooltip content="编辑文档信息" placement="top" :show-after="0">
              <el-button type="primary" circle :icon="Edit" @click="handleEdit(scope.row)"></el-button>
            </el-tooltip>
            <el-tooltip content="删除文档" placement="top" :show-after="0">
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

    <el-dialog title="知识文档信息" v-model="data.formVisible" width="44%" destroy-on-close>
      <el-form ref="formRef" :model="data.form" :rules="data.rules" label-width="100px" style="padding: 20px">
        <el-form-item prop="knowledgeBaseId" label="所属知识库">
          <el-select v-model="data.form.knowledgeBaseId" style="width: 100%" placeholder="请选择知识库">
            <el-option v-for="item in data.knowledgeBaseList" :key="item.id" :label="item.name" :value="item.id"></el-option>
          </el-select>
        </el-form-item>
        <el-form-item prop="title" label="文档标题">
          <el-input v-model="data.form.title" placeholder="请输入文档标题"></el-input>
        </el-form-item>
        <el-form-item prop="fileUrl" label="文档文件">
          <el-upload
              :action="baseUrl + '/files/uploadDocument'"
              :headers="uploadHeaders"
              accept=".pdf,.docx,.txt,.md"
              :before-upload="beforeDocumentUpload"
              :on-success="handleFileUpload"
              :show-file-list="false"
          >
            <el-button type="primary">选择文件</el-button>
          </el-upload>
          <div class="file-info" v-if="data.form.fileName">
            {{ data.form.fileName }} · {{ data.form.fileSize }}
          </div>
        </el-form-item>
        <el-form-item label="解析状态">
          <el-tag type="warning" v-if="data.form.parseStatus === '待解析'">待解析</el-tag>
          <el-tag type="success" v-else-if="data.form.parseStatus === '已解析'">已解析</el-tag>
          <el-tag type="danger" v-else>解析失败</el-tag>
        </el-form-item>
        <el-form-item label="向量化状态">
          <el-tag type="info" v-if="data.form.vectorStatus === '未向量化'">未向量化</el-tag>
          <el-tag type="success" v-else-if="data.form.vectorStatus === '已向量化'">已向量化</el-tag>
          <el-tag type="danger" v-else>向量化失败</el-tag>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="data.formVisible = false">取 消</el-button>
          <el-button type="primary" @click="save">确 定</el-button>
        </span>
      </template>
    </el-dialog>

    <el-dialog title="解析文本" v-model="data.textVisible" width="58%" destroy-on-close>
      <el-input type="textarea" :rows="18" readonly v-model="data.parsedText" placeholder="当前文档还没有解析文本"></el-input>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref } from "vue";
import request from "@/utils/request.js";
import { ElMessage, ElMessageBox } from "element-plus";
import { Delete, Download, Edit, MagicStick, Scissor, View } from "@element-plus/icons-vue";

// 后端接口基础地址，上传组件会拼接成 /files/uploadDocument。
const baseUrl = import.meta.env.VITE_BASE_URL
// 表单引用，用来触发 Element Plus 表单校验。
const formRef = ref()
// el-upload 不经过 Axios 请求封装，单独携带当前登录令牌
const uploadHeaders = { token: JSON.parse(localStorage.getItem('sys-user') || '{}').token || '' }

const data = reactive({
  // 控制新增和编辑弹窗是否显示。
  formVisible: false,
  // 控制解析文本弹窗是否显示。
  textVisible: false,
  // 新增或编辑时绑定的表单对象。
  form: {},
  // 解析文本弹窗展示的内容。
  parsedText: '',
  // 知识文档表格数据。
  tableData: [],
  // 所属知识库下拉框数据。
  knowledgeBaseList: [],
  pageNum: 1,
  pageSize: 10,
  total: 0,
  // title、knowledgeBaseId、parseStatus 会作为文档分页查询参数。
  title: null,
  knowledgeBaseId: null,
  parseStatus: null,
  ids: [],
  // 文档必须选择知识库、填写标题并完成文件上传后才能保存。
  rules: {
    knowledgeBaseId: [
      { required: true, message: '请选择知识库', trigger: 'change' }
    ],
    title: [
      { required: true, message: '请输入文档标题', trigger: 'blur' }
    ],
    fileUrl: [
      { required: true, message: '请上传文档文件', trigger: 'change' }
    ]
  }
})

const loadKnowledgeBase = () => {
  request.get('/knowledgeBase/selectAll', {
    params: {
      status: '启用'
    }
  }).then(res => {
    if (res.code === '200') {
      data.knowledgeBaseList = res.data || []
    }
  })
}

const load = () => {
  request.get('/knowledgeDocument/selectPage', {
    params: {
      pageNum: data.pageNum,
      pageSize: data.pageSize,
      title: data.title,
      knowledgeBaseId: data.knowledgeBaseId,
      parseStatus: data.parseStatus
    }
  }).then(res => {
    if (res.code === '200') {
      data.tableData = res.data?.list || []
      data.total = res.data?.total
    }
  })
}

const handleAdd = () => {
  // 新文档默认还没有解析。
  data.form = {
    parseStatus: '待解析',
    vectorStatus: '未向量化'
  }
  // 打开知识文档弹窗。
  data.formVisible = true
}

const handleEdit = (row) => {
  data.form = JSON.parse(JSON.stringify(row))
  data.formVisible = true
}

const add = () => {
  // 把表单里的知识库、标题、文件信息和状态保存到后端。
  request.post('/knowledgeDocument/add', data.form).then(res => {
    if (res.code === '200') {
      ElMessage.success('操作成功')
      data.formVisible = false
      load()
    } else {
      ElMessage.error(res.msg)
    }
  })
}

const update = () => {
  // 编辑文档时同样提交整个 form。
  request.put('/knowledgeDocument/update', data.form).then(res => {
    if (res.code === '200') {
      ElMessage.success('操作成功')
      data.formVisible = false
      load()
    } else {
      ElMessage.error(res.msg)
    }
  })
}

const save = () => {
  // 先执行 Element Plus 表单校验。
  formRef.value.validate(valid => {
    if (valid) {
      // 有 id 是编辑，没有 id 是新增。
      data.form.id ? update() : add()
    }
  })
}

const del = (id) => {
  ElMessageBox.confirm('删除后数据无法恢复，您确定删除吗？', '删除确认', { type: 'warning' }).then(() => {
    request.delete('/knowledgeDocument/delete/' + id).then(res => {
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
  if (!data.ids.length) {
    ElMessage.warning("请选择数据")
    return
  }
  ElMessageBox.confirm('删除后数据无法恢复，您确定删除吗？', '删除确认', { type: 'warning' }).then(() => {
    request.delete("/knowledgeDocument/delete/batch", { data: data.ids }).then(res => {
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
  data.ids = rows.map(v => v.id)
}

const parse = (row) => {
  confirmReparse(row).then(() => {
    request.post('/knowledgeDocument/parse/' + row.id).then(res => {
      if (res.code === '200') {
        ElMessage.success('解析成功')
        data.parsedText = res.data?.parsedText || ''
        data.textVisible = true
        load()
      } else {
        ElMessage.error(res.msg)
        load()
      }
    })
  }).catch(() => {})
}

const confirmReparse = (row) => {
  if (!hasGeneratedData(row)) {
    return Promise.resolve()
  }
  return ElMessageBox.confirm(
    '当前文档已经存在解析文本、知识片段或向量化结果。重新解析会清空旧解析文本、旧知识片段和旧 PGVector 向量，并重新写入解析文本；解析完成后向量化状态会变成“未向量化”。确定继续解析吗？',
    '重新解析确认',
    {
      type: 'warning',
      confirmButtonText: '继续解析',
      cancelButtonText: '取消'
    }
  )
}

const viewParsedText = (row) => {
  // 表格行里已经带着 parsedText，直接放进弹窗变量。
  data.parsedText = row.parsedText || ''
  // 打开弹窗。
  data.textVisible = true
}

const generateSegment = (row) => {
  ElMessageBox.confirm(
    '生成片段会先删除该文档已有的知识片段和 PGVector 向量记录，然后按当前解析文本重新切片。重新切片后，文档向量化状态会变成“未向量化”，需要重新向量化。确定继续吗？',
    '重新切片确认',
    {
      type: 'warning',
      confirmButtonText: '继续生成',
      cancelButtonText: '取消'
    }
  ).then(() => {
    request.post('/knowledgeSegment/generate/' + row.id).then(res => {
      if (res.code === '200') {
        ElMessage.success('生成成功，共 ' + (res.data?.length || 0) + ' 个片段')
        load()
      } else {
        ElMessage.error(res.msg)
      }
    })
  }).catch(() => {})
}

const beforeDocumentUpload = () => {
  if (!data.form.id || !hasGeneratedData(data.form)) {
    return true
  }
  return ElMessageBox.confirm(
    '当前文档已经存在解析文本、知识片段或向量化结果。重新上传文件后，系统会清空旧解析文本、旧知识片段和旧 PGVector 向量，并把解析状态改为“待解析”、向量化状态改为“未向量化”。确定继续上传新文件吗？',
    '重新上传确认',
    {
      type: 'warning',
      confirmButtonText: '继续上传',
      cancelButtonText: '取消'
    }
  ).then(() => true).catch(() => false)
}

const hasGeneratedData = (row) => {
  return !!row.parsedText
      || row.parseStatus === '已解析'
      || row.parseStatus === '解析失败'
      || row.vectorStatus === '已向量化'
      || row.vectorStatus === '向量化失败'
}

const handleFileUpload = (res, file) => {
  // 业务失败时不把文件信息写进表单
  if (res.code !== '200') {
    ElMessage.error(res.msg || '上传失败')
    return
  }
  // 上传接口返回访问地址、原始文件名、磁盘文件名、类型和字节数
  // 后端返回的访问地址用于下载。
  data.form.fileUrl = res.data.url
  // 原始文件名用于页面展示。
  data.form.fileName = res.data.originalName
  // UUID 磁盘文件名用于服务端解析与删除。
  data.form.storedName = res.data.storedName
  // 文件类型已经由后端白名单校验。
  data.form.fileType = res.data.fileType
  // 使用后端收到的实际字节数格式化页面大小。
  data.form.fileSize = formatFileSize(res.data.fileSize)
  // 新上传文件后，旧解析文本不能继续使用。
  data.form.parsedText = null
  // 新上传文件后，旧解析时间也要清空。
  data.form.parseTime = null
  // 新文件需要重新解析。
  data.form.parseStatus = '待解析'
  // 新文件生成的片段还没有向量化。
  data.form.vectorStatus = '未向量化'
  if (!data.form.title) {
    // 如果用户还没输入标题，就用文件名去掉后缀作为标题。
    data.form.title = file.name.replace(/\.[^/.]+$/, '')
  }
}

const getFileType = (fileName) => {
  const index = fileName.lastIndexOf('.')
  return index > -1 ? fileName.substring(index + 1).toLowerCase() : 'unknown'
}

const formatFileSize = (size) => {
  // 文件大小为空时展示 0KB。
  if (!size) {
    return '0KB'
  }
  // 小于 1MB 时按 KB 展示。
  if (size < 1024 * 1024) {
    return Math.ceil(size / 1024) + 'KB'
  }
  // 大于等于 1MB 时按 MB 展示，保留两位小数。
  return (size / 1024 / 1024).toFixed(2) + 'MB'
}

const download = (url) => {
  // url 就是 /files/download/{fileName}。
  if (url) {
    window.open(url)
  }
}

const reset = () => {
  data.title = null
  data.knowledgeBaseId = null
  data.parseStatus = null
  load()
}

loadKnowledgeBase()
load()
</script>

<style scoped>
.file-info {
  margin-left: 12px;
  color: #666;
  font-size: 13px;
}
.action-buttons {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
