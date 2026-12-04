<template>
  <div class="page">
    <div class="card toolbar">
      <el-button type="primary" @click="openAdd">提交人工工单</el-button>
      <el-select v-model="data.status" clearable placeholder="处理状态" @change="load">
        <el-option v-for="status in statuses" :key="status" :label="status" :value="status" />
      </el-select>
    </div>

    <div class="card">
      <el-table :data="data.list" stripe>
        <el-table-column prop="ticketNo" label="工单编号" width="190" />
        <el-table-column prop="title" label="标题" min-width="180" />
        <el-table-column prop="categoryName" label="分类" width="130" />
        <el-table-column prop="priority" label="优先级" width="90" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="scope"><el-tag>{{ scope.row.status }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="handleResult" label="处理结果" min-width="180" show-overflow-tooltip />
        <el-table-column prop="createTime" label="提交时间" width="170" />
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="scope">
            <el-button link type="danger" @click="del(scope.row.id)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="data.total" v-model:current-page="data.pageNum" :page-size="10" :total="data.total" layout="prev,pager,next" @current-change="load" />
    </div>

    <el-dialog v-model="data.visible" title="提交人工工单" width="520px">
      <el-form ref="formRef" :model="data.form" :rules="rules" label-width="90px">
        <el-form-item label="问题标题" prop="title"><el-input v-model="data.form.title" maxlength="200" /></el-form-item>
        <el-form-item label="问题分类">
          <el-select v-model="data.form.categoryId" clearable>
            <el-option v-for="category in data.categories" :key="category.id" :label="category.name" :value="category.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="问题描述" prop="content"><el-input v-model="data.form.content" type="textarea" :rows="6" maxlength="5000" show-word-limit /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="data.visible = false">取消</el-button>
        <el-button type="primary" @click="submit">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import request from '@/utils/request.js'
import { ElMessage, ElMessageBox } from 'element-plus'

const formRef = ref()
const statuses = ['待处理', '处理中', '已解决', '已关闭']
const rules = {
  title: [{ required: true, message: '请输入问题标题' }],
  content: [{ required: true, message: '请输入问题描述' }]
}
const data = reactive({ list: [], categories: [], status: null, pageNum: 1, total: 0, visible: false, form: {} })

const load = async () => {
  const res = await request.get('/customerTicket/selectPage', { params: { pageNum: data.pageNum, pageSize: 10, status: data.status } })
  if (res.code === '200') {
    data.list = res.data.list || []
    data.total = res.data.total || 0
  }
}

const openAdd = async () => {
  data.form = {}
  data.visible = true
  if (!data.categories.length) {
    const res = await request.get('/customerTicket/categories')
    if (res.code === '200') data.categories = res.data || []
  }
}

const submit = () => formRef.value.validate(async valid => {
  if (!valid) return
  const res = await request.post('/customerTicket/add', data.form)
  if (res.code === '200') {
    ElMessage.success('工单提交成功')
    data.visible = false
    load()
  } else {
    ElMessage.error(res.msg)
  }
})

const del = (id) => {
  ElMessageBox.confirm('删除后该工单将不再显示，确定删除吗？', '删除确认', { type: 'warning' }).then(async () => {
    const res = await request.delete('/customerTicket/delete/' + id)
    if (res.code === '200') {
      ElMessage.success('删除成功')
      load()
    } else {
      ElMessage.error(res.msg)
    }
  }).catch(err => console.error(err))
}

load()
</script>

<style scoped>
.page { padding: 24px; max-width: 1200px; margin: auto; }
.card { padding: 18px; background: #fff; border-radius: 10px; margin-bottom: 14px; }
.toolbar { display: flex; gap: 12px; justify-content: space-between; }
.el-pagination { margin-top: 18px; justify-content: flex-end; }
</style>
