<template>
  <div style="min-height: 100vh">
    <div style="width: 40%; margin: 20px auto" class="card">
      <div style="font-weight: bold; font-size: 18px; padding: 10px">修改密码</div>
      <el-form ref="formRef" :rules="data.rules" :model="data.user" label-width="80px" style="padding: 20px">
        <!-- 原密码只用于后端校验当前身份，不直接写入数据库。 -->
        <el-form-item label="原密码" prop="password">
          <el-input v-model="data.user.password" placeholder="请输入原密码" show-password></el-input>
        </el-form-item>
        <!-- newPassword 通过服务端校验后会转换为 BCrypt 摘要。 -->
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="data.user.newPassword" placeholder="请输入新密码" show-password></el-input>
        </el-form-item>
        <!-- confirmPassword 只在前端校验两次输入，不是 user 表字段。 -->
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="data.user.confirmPassword" placeholder="请确认新密码" show-password></el-input>
        </el-form-item>
        <div style="text-align: center">
          <el-button type="primary" @click="updatePassword">保 存</el-button>
        </div>
      </el-form>
    </div>
  </div>
</template>

<script setup>
import {reactive, ref} from "vue";
import request from "@/utils/request.js";
import {ElMessage} from "element-plus";
import router from "@/router/index.js";

// 表单引用，用来执行 Element Plus 校验
const formRef = ref()

const validatePass = (rule, value, callback) => {
  // 确认密码不能为空
  if (!value) {
    callback(new Error('请确认密码'))
  } else {
    // 确认密码必须和新密码一致
    if (value !== data.user.newPassword) {
      callback(new Error("两次输入的新密码不一致"))
      return
    }
    // 校验通过
    callback()
  }
}
const data = reactive({
  // 当前登录用户，里面会写入 password、newPassword、confirmPassword
  user: JSON.parse(localStorage.getItem('sys-user') || '{}'),
  // 修改密码表单校验规则
  rules: {
    password: [
      // 原密码必填
      { required: true, message: '请输入原密码', trigger: 'blur' },
    ],
    newPassword: [
      // 新密码必填
      { required: true, message: '请输入新密码', trigger: 'blur' },
    ],
    confirmPassword: [
      // 确认密码使用自定义校验
      { validator: validatePass, trigger: 'blur' }
    ]
  }
})

const updatePassword = () => {
  // 先执行前端表单校验
  formRef.value.validate(valid => {
    if (valid) {
      // 调用修改密码接口
      request.put('/user/updatePassword', data.user).then(res => {
        if (res.code === '200') {
          ElMessage.success('保存成功')
          // 修改密码成功后退出登录
          logout()
        } else {
          ElMessage.error(res.msg)
        }
      })
    }
  })
}

const logout = () => {
  // 清除本地登录用户
  localStorage.removeItem('sys-user')
  // 跳转登录页，要求用户使用新密码重新登录
  router.push('/login')
}

</script>
