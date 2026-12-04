<template>
  <div style="width: 50%" class="card">
    <el-form ref="user" :model="data.user" label-width="70px" style="padding: 20px">
      <!-- 上传成功后把后端返回的地址写入 data.user.avatar。 -->
      <el-form-item prop="avatar" label="头像">
        <el-upload
            :action="baseUrl + '/files/upload'"
            :headers="uploadHeaders"
            :on-success="handleFileUpload"
            :show-file-list="false"
            class="avatar-uploader"
        >
          <img v-if="data.user.avatar" :src="data.user.avatar" class="avatar" />
          <el-icon v-else class="avatar-uploader-icon"><Plus /></el-icon>
        </el-upload>
      </el-form-item>
      <!-- username 是登录账号，个人资料页只展示不允许修改。 -->
      <el-form-item prop="username" label="用户名">
        <el-input disabled v-model="data.user.username" placeholder="请输入用户名"></el-input>
      </el-form-item>
      <!-- 姓名、电话和邮箱随 PUT /user/update 写入 user 表。 -->
      <el-form-item prop="name" label="姓名">
        <el-input v-model="data.user.name" placeholder="请输入姓名"></el-input>
      </el-form-item>
      <el-form-item prop="phone" label="电话">
        <el-input v-model="data.user.phone" placeholder="请输入电话"></el-input>
      </el-form-item>
      <el-form-item prop="email" label="邮箱">
        <el-input v-model="data.user.email" placeholder="请输入邮箱"></el-input>
      </el-form-item>
      <div style="text-align: center">
        <!-- 保存成功后同时更新 localStorage 和外层布局。 -->
        <el-button type="primary" @click="update">保 存</el-button>
      </div>
    </el-form>
  </div>
</template>

<script setup>
import { reactive } from "vue";
import request from "@/utils/request.js";
import {ElMessage} from "element-plus";

// 后端基础地址，用来拼接头像上传接口
const baseUrl = import.meta.env.VITE_BASE_URL
// 文件上传不经过 request.js，el-upload 使用该请求头携带当前登录 Token。
const uploadHeaders = { token: JSON.parse(localStorage.getItem('sys-user') || '{}').token || '' }

const data = reactive({
  // 从登录时保存的 sys-user 中读取当前用户资料
  user: JSON.parse(localStorage.getItem('sys-user') || '{}')
})

const handleFileUpload = (res) => {
  // 上传接口返回头像访问地址
  data.user.avatar = res.data
}

// 向外层 Manager.vue 发送 updateUser 事件
const emit = defineEmits(['updateUser'])
const update = () => {
  // 保存当前用户资料
  request.put('/user/update', data.user).then(res => {
    if (res.code === '200') {
      ElMessage.success('保存成功')
      // 更新浏览器中的当前用户信息
      localStorage.setItem('sys-user', JSON.stringify(data.user))
      // 通知外层布局刷新顶部头像和姓名
      emit('updateUser')
    } else {
      ElMessage.error(res.msg)
    }
  })
}
</script>

<style>
.avatar-uploader {
  height: 120px;
}
.avatar-uploader .avatar {
  width: 120px;
  height: 120px;
  display: block;
}
.avatar-uploader .el-upload {
  border: 1px dashed var(--el-border-color);
  border-radius: 6px;
  cursor: pointer;
  position: relative;
  overflow: hidden;
  transition: var(--el-transition-duration-fast);
}

.avatar-uploader .el-upload:hover {
  border-color: var(--el-color-primary);
}

.el-icon.avatar-uploader-icon {
  font-size: 28px;
  color: #8c939d;
  width: 120px;
  height: 120px;
  text-align: center;
}
</style>
