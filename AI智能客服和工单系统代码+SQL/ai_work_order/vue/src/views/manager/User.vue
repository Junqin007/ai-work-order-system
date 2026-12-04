<template>
  <div>
    <div class="card" style="margin-bottom: 5px">
      <el-input
        v-model="data.name"
        @clear="reset"
        clearable
        @keyup.enter="load"
        prefix-icon="Search"
        style="width: 240px; margin-right: 10px"
        placeholder="请输入名称查询">
      </el-input>
      <el-button type="primary" plain @click="handleAdd">新增</el-button>
      <el-button type="danger" plain @click="delBatch">批量删除</el-button>
    </div>

    <div class="card" style="margin-bottom: 5px">
      <el-table stripe :data="data.tableData" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="55" />
        <el-table-column prop="username" label="账号" />
        <el-table-column prop="avatar" label="头像">
          <template v-slot="scope">
            <el-avatar :size="40" :src="scope.row.avatar">
              <el-icon><UserFilled /></el-icon>
            </el-avatar>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="姓名" />
        <el-table-column prop="role" label="角色" />
        <el-table-column prop="phone" label="电话" />
        <el-table-column prop="email" label="邮箱" />
        <el-table-column label="操作" width="100" fixed="right">
          <template v-slot="scope">
            <el-button type="primary" circle :icon="Edit" @click="handleEdit(scope.row)"></el-button>
            <el-button type="danger" circle :icon="Delete" @click="del(scope.row.id)"></el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <div class="card" v-if="data.total">
<!-- 切换页码时会修改 data.pageNum，并再次调用 load。 -->
      <el-pagination
        @current-change="load"
        background
        layout="prev, pager, next"
        :page-size="data.pageSize"
        v-model:current-page="data.pageNum"
        :total="data.total" />
    </div>

    <el-dialog title="用户信息" v-model="data.formVisible" width="40%" destroy-on-close>
      <el-form ref="form" :model="data.form" label-width="70px" style="padding: 20px">
        <el-form-item prop="username" label="用户名">
          <el-input v-model="data.form.username" placeholder="请输入用户名"></el-input>
        </el-form-item>
        <el-form-item prop="avatar" label="头像">
          <el-upload
              :action="baseUrl + '/files/upload'"
              :headers="uploadHeaders"
              :on-success="handleFileUpload"
              list-type="picture">
            <el-button type="primary">点击上传</el-button>
          </el-upload>
        </el-form-item>
        <el-form-item prop="name" label="姓名">
          <el-input v-model="data.form.name" placeholder="请输入姓名"></el-input>
        </el-form-item>
        <el-form-item prop="phone" label="电话">
          <el-input v-model="data.form.phone" placeholder="请输入电话"></el-input>
        </el-form-item>
        <el-form-item prop="email" label="邮箱">
          <el-input v-model="data.form.email" placeholder="请输入邮箱"></el-input>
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

import {reactive} from "vue";
import request from "@/utils/request.js";
import {ElMessage, ElMessageBox} from "element-plus";
import {Delete, Edit, UserFilled} from "@element-plus/icons-vue";

// 后端基础地址，用来拼接文件上传接口
const baseUrl = import.meta.env.VITE_BASE_URL
// el-upload 不经过 Axios 请求封装，需要单独携带登录令牌
const uploadHeaders = { token: JSON.parse(localStorage.getItem('sys-user') || '{}').token || '' }

const data = reactive({
  // 控制新增和编辑弹窗显示
  formVisible: false,
  // 弹窗表单对象，新增和编辑都使用它
  form: {},
  // 表格数据
  tableData: [],
  // 当前页码
  pageNum: 1,
  // 每页条数
  pageSize: 10,
  // 总记录数
  total: 0,
  // 姓名查询条件
  name: null,
  // 表格勾选的用户 ID 集合
  ids: []
})

const load = () => {
  // 查询用户分页列表
  request.get('/user/selectPage', {
    params: {
      // 当前页码
      pageNum: data.pageNum,
      // 每页条数
      pageSize: data.pageSize,
      // 姓名查询条件
      name: data.name
    }
  }).then(res => {
    if (res.code === '200') {
      // PageInfo.list 是当前页数据
      data.tableData = res.data?.list || []
      // PageInfo.total 是总条数
      data.total = res.data?.total
    }
  })
}
const handleAdd = () => {
  // 新增用户时初始化表单，默认角色为 USER
  data.form = {
    role: 'USER'
  }
  // 打开用户弹窗
  data.formVisible = true
}
const handleEdit = (row) => {
  // 编辑时深拷贝当前行，避免直接修改表格行对象
  data.form = JSON.parse(JSON.stringify(row))
  // 打开用户弹窗
  data.formVisible = true
}
const add = () => {
  // 新增用户
  request.post('/user/add', data.form).then(res => {
    if (res.code === '200') {
      ElMessage.success('操作成功')
      // 关闭弹窗
      data.formVisible = false
      // 刷新列表
      load()
    } else {
      ElMessage.error(res.msg)
    }
  })
}

const update = () => {
  // 编辑用户
  request.put('/user/update', data.form).then(res => {
    if (res.code === '200') {
      ElMessage.success('操作成功')
      // 关闭弹窗
      data.formVisible = false
      // 刷新列表
      load()
    }
  })
}

const save = () => {
  // data.form.id 存在表示编辑，不存在表示新增
  data.form.id ? update() : add()
}

const del = (id) => {
  // 删除前先弹确认框
  ElMessageBox.confirm('删除后数据无法恢复，您确定删除吗？', '删除确认', { type: 'warning' }).then(res => {
    // 根据用户 ID 删除单个用户
    request.delete('/user/delete/' + id).then(res => {
      if (res.code === '200') {
        ElMessage.success("删除成功")
        // 删除成功后刷新列表
        load()
      } else {
        ElMessage.error(res.msg)
      }
    })
  }).catch(err => {
    console.error(err)
  })
}
const delBatch = () => {
  // 没有勾选数据时不允许批量删除
  if (!data.ids.length) {
    ElMessage.warning("请选择数据")
    return
  }
  // 批量删除前弹确认框
  ElMessageBox.confirm('删除后数据无法恢复，您确定删除吗？', '删除确认', { type: 'warning' }).then(res => {
    // DELETE 请求体通过 data 传递 ID 数组
    request.delete("/user/delete/batch", {data: data.ids}).then(res => {
      if (res.code === '200') {
        ElMessage.success('操作成功')
        // 删除成功后刷新列表
        load()
      } else {
        ElMessage.error(res.msg)
      }
    })
  }).catch(err => {
    console.error(err)
  })
}
const handleSelectionChange = (rows) => {
  // rows 是当前勾选的表格行
  data.ids = rows.map(v => v.id)
}

const handleFileUpload = (res) => {
  // 文件上传成功后，后端返回头像访问地址
  data.form.avatar = res.data
}

const reset = () => {
  // 清空姓名查询条件
  data.name = null
  // 重新加载用户列表
  load()
}

// 页面进入时加载第一页数据
load()
</script>
