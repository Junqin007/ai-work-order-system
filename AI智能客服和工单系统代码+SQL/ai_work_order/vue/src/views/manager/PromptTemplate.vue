<template>
  <div>
    <div class="card" style="margin-bottom: 5px">
      <el-input v-model="data.name" @clear="reset" clearable @keyup.enter="load" prefix-icon="Search" style="width: 220px; margin-right: 10px" placeholder="请输入模板名称"></el-input>
      <el-input v-model="data.code" @clear="reset" clearable @keyup.enter="load" prefix-icon="Search" style="width: 190px; margin-right: 10px" placeholder="请输入模板编码"></el-input>
      <el-select v-model="data.scene" clearable placeholder="场景" style="width: 160px; margin-right: 10px" @change="load">
        <el-option label="客服问答" value="客服问答"></el-option>
        <el-option label="工单分类" value="工单分类"></el-option>
        <el-option label="回复建议" value="回复建议"></el-option>
        <el-option label="服务质检" value="服务质检"></el-option>
      </el-select>
      <el-button type="primary" plain @click="handleAdd">新增模板</el-button>
      <el-button type="danger" plain @click="delBatch">批量删除</el-button>
    </div>

    <div class="card" style="margin-bottom: 5px">
      <el-table stripe :data="data.tableData" @selection-change="handleSelectionChange" tooltip-effect="dark myEffect">
        <el-table-column type="selection" width="55" />
        <el-table-column prop="name" label="模板名称" min-width="160" />
        <el-table-column prop="code" label="模板编码" min-width="180" />
        <el-table-column prop="scene" label="适用场景" width="110" />
        <el-table-column prop="variables" label="变量说明" min-width="220" show-overflow-tooltip />
        <el-table-column prop="content" label="Prompt内容" min-width="280" show-overflow-tooltip />
        <el-table-column prop="enabled" label="状态" width="90">
          <template v-slot="scope">
            <el-tag :type="scope.row.enabled === '是' ? 'success' : 'info'">{{ scope.row.enabled === '是' ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template v-slot="scope">
            <el-button type="primary" circle :icon="Edit" @click="handleEdit(scope.row)"></el-button>
            <el-button type="danger" circle :icon="Delete" @click="del(scope.row.id)"></el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="card" v-if="data.total">
      <el-pagination @current-change="load" background layout="prev, pager, next" :page-size="data.pageSize" v-model:current-page="data.pageNum" :total="data.total" />
    </div>

    <el-dialog title="Prompt模板" v-model="data.formVisible" width="58%" destroy-on-close>
      <el-form :model="data.form" label-width="90px" style="padding: 20px">
        <el-form-item prop="name" label="模板名称">
          <el-input v-model="data.form.name" placeholder="例如 RAG 客服问答模板"></el-input>
        </el-form-item>
        <el-form-item prop="code" label="模板编码">
          <el-input v-model="data.form.code" placeholder="例如 CUSTOMER_SERVICE_RAG"></el-input>
        </el-form-item>
        <el-form-item prop="scene" label="适用场景">
          <el-select v-model="data.form.scene" placeholder="请选择场景" style="width: 100%">
            <el-option label="客服问答" value="客服问答"></el-option>
            <el-option label="工单分类" value="工单分类"></el-option>
            <el-option label="回复建议" value="回复建议"></el-option>
            <el-option label="服务质检" value="服务质检"></el-option>
          </el-select>
        </el-form-item>
        <el-form-item prop="variables" label="变量说明">
          <el-input v-model="data.form.variables" type="textarea" :rows="3" placeholder="例如 {question} 用户问题；{context} 召回知识片段"></el-input>
        </el-form-item>
        <el-form-item prop="content" label="Prompt">
          <el-input v-model="data.form.content" type="textarea" :rows="10" placeholder="请输入 Prompt 内容，可以使用变量占位符"></el-input>
        </el-form-item>
        <el-form-item prop="enabled" label="状态">
          <el-radio-group v-model="data.form.enabled">
            <el-radio-button label="是">启用</el-radio-button>
            <el-radio-button label="否">停用</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item prop="remark" label="备注">
          <el-input v-model="data.form.remark" type="textarea" :rows="3" placeholder="记录模板说明"></el-input>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="data.formVisible = false">取 消</el-button>
          <el-button type="primary" @click="save">确 定</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive } from "vue";
import request from "@/utils/request.js";
import { ElMessage, ElMessageBox } from "element-plus";
import { Delete, Edit } from "@element-plus/icons-vue";

const data = reactive({
  formVisible: false,
  form: {},
  tableData: [],
  pageNum: 1,
  pageSize: 10,
  total: 0,
  name: null,
  code: null,
  scene: null,
  ids: []
})

const load = () => {
  // 按模板名称、编码和场景查询 Prompt 模板。
  request.get('/promptTemplate/selectPage', {
    params: {
      pageNum: data.pageNum,
      pageSize: data.pageSize,
      name: data.name,
      code: data.code,
      scene: data.scene
    }
  }).then(res => {
    if (res.code === '200') {
      data.tableData = res.data?.list || []
      data.total = res.data?.total
    }
  })
}

const handleAdd = () => {
  // 新增模板时默认场景是客服问答，默认启用。
  data.form = {
    scene: '客服问答',
    enabled: '是'
  }
  data.formVisible = true
}

const handleEdit = (row) => {
  // 深拷贝当前行到弹窗表单。
  data.form = JSON.parse(JSON.stringify(row))
  data.formVisible = true
}

const add = () => {
  request.post('/promptTemplate/add', data.form).then(res => {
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
  request.put('/promptTemplate/update', data.form).then(res => {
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
  // 模板名称不能为空。
  if (!data.form.name) {
    ElMessage.warning('请输入模板名称')
    return
  }
  // 模板编码不能为空，后端业务就是靠 code 读取模板。
  if (!data.form.code) {
    ElMessage.warning('请输入模板编码')
    return
  }
  data.form.id ? update() : add()
}

const del = (id) => {
  ElMessageBox.confirm('删除后数据无法恢复，您确定删除吗？', '删除确认', { type: 'warning' }).then(() => {
    request.delete('/promptTemplate/delete/' + id).then(res => {
      if (res.code === '200') {
        ElMessage.success('删除成功')
        load()
      } else {
        ElMessage.error(res.msg)
      }
    })
  }).catch(() => {})
}

const delBatch = () => {
  if (!data.ids.length) {
    ElMessage.warning('请选择数据')
    return
  }
  ElMessageBox.confirm('删除后数据无法恢复，您确定删除吗？', '删除确认', { type: 'warning' }).then(() => {
    request.delete('/promptTemplate/delete/batch', { data: data.ids }).then(res => {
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

const reset = () => {
  data.name = null
  data.code = null
  data.scene = null
  load()
}

load()
</script>
<style>
.myEffect {
  max-width: 30%;
}
</style>
