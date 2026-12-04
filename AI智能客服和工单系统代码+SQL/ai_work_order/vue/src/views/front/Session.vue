<template>
  <div class="page">
    <div class="card">
      <el-table :data="data.list" stripe>
        <el-table-column prop="title" label="会话主题" min-width="200" />
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column prop="satisfactionScore" label="满意度" width="100">
          <template #default="scope">{{ scope.row.satisfactionScore ? scope.row.satisfactionScore + '分' : '未评价' }}</template>
        </el-table-column>
        <el-table-column prop="createTime" label="开始时间" width="170" />
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="scope">
            <el-button link type="primary" @click="detail(scope.row)">详情</el-button>
            <el-button v-if="!scope.row.satisfactionScore" link type="success" @click="evaluate(scope.row)">评价</el-button>
            <el-button link type="danger" @click="del(scope.row.id)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="data.total" v-model:current-page="data.pageNum" :page-size="10" :total="data.total" layout="prev,pager,next" @current-change="load" />
    </div>

    <el-dialog v-model="data.detailVisible" title="会话详情" width="650px">
      <div v-for="message in data.messages" :key="message.id" :class="['msg', message.role.toLowerCase()]">
        <b>{{ message.role === 'USER' ? '我' : 'AI客服' }}</b>
        <p>{{ message.content }}</p>
      </div>
    </el-dialog>

    <el-dialog v-model="data.evalVisible" title="满意度评价" width="460px">
      <el-form label-width="80px">
        <el-form-item label="评分"><el-rate v-model="data.form.satisfactionScore" /></el-form-item>
        <el-form-item label="评价内容"><el-input v-model="data.form.satisfactionComment" type="textarea" :rows="4" maxlength="500" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="data.evalVisible = false">取消</el-button>
        <el-button type="primary" @click="saveEval">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive } from 'vue'
import request from '@/utils/request.js'
import { ElMessage, ElMessageBox } from 'element-plus'

const data = reactive({ list: [], pageNum: 1, total: 0, detailVisible: false, evalVisible: false, messages: [], form: {} })

const load = async () => {
  const res = await request.get('/customerChatSession/selectPage', { params: { pageNum: data.pageNum, pageSize: 10 } })
  if (res.code === '200') {
    data.list = res.data.list || []
    data.total = res.data.total || 0
  }
}

const detail = async (row) => {
  const res = await request.get('/customerChatSession/detail/' + row.id)
  if (res.code === '200') {
    data.messages = res.data.messages || []
    data.detailVisible = true
  }
}

const evaluate = (row) => {
  data.form = { id: row.id, satisfactionScore: 5, satisfactionComment: '' }
  data.evalVisible = true
}

const saveEval = async () => {
  if (!data.form.satisfactionScore) {
    ElMessage.warning('请选择评分')
    return
  }
  const res = await request.put('/customerChatSession/evaluate', data.form)
  if (res.code === '200') {
    ElMessage.success('感谢您的评价')
    data.evalVisible = false
    load()
  } else {
    ElMessage.error(res.msg)
  }
}

const del = (id) => {
  ElMessageBox.confirm('删除后会话消息和引用来源将一起删除，确定删除吗？', '删除确认', { type: 'warning' }).then(async () => {
    const res = await request.delete('/customerChatSession/delete/' + id)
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
.page { padding: 24px; max-width: 1100px; margin: auto; }
.card { padding: 18px; background: #fff; border-radius: 10px; }
.el-pagination { margin-top: 18px; justify-content: flex-end; }
.msg { margin: 12px 0; padding: 12px; background: #f1f5f9; border-radius: 8px; }
.msg.user { background: #ccfbf1; }
.msg p { margin: 6px 0 0; white-space: pre-wrap; line-height: 1.6; }
</style>
