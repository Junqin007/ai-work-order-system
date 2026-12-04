<template>
  <div class="register-page">
    <section class="register-card">
      <div class="register-title">
        <div class="brand-mark">CS</div>
        <h1>创建客户账号</h1>
        <p>注册后可使用 AI 客服、提交人工工单并查看处理进度</p>
      </div>

      <el-form ref="formRef" :model="data.form" :rules="data.rules" class="register-form">
        <!-- 注册账号保存到 data.form.username，提交后写入 user.username。 -->
        <el-form-item prop="username">
          <el-input v-model="data.form.username" placeholder="请输入账号" size="large" :prefix-icon="User" />
        </el-form-item>
        <!-- 注册密码保存到 data.form.password，后端校验长度并生成 BCrypt 摘要。 -->
        <el-form-item prop="password">
          <el-input v-model="data.form.password" type="password" placeholder="请输入密码" size="large" show-password :prefix-icon="Lock" />
        </el-form-item>
        <!-- 确认密码只在前端参与一致性校验，不写入 user 表。 -->
        <el-form-item prop="confirmPassword">
          <el-input v-model="data.form.confirmPassword" type="password" placeholder="请确认密码" size="large" show-password :prefix-icon="Lock" @keyup.enter="register" />
        </el-form-item>
        <!-- 注册请求期间 data.loading 控制按钮加载状态。 -->
        <el-form-item>
          <el-button type="primary" size="large" class="submit-btn" @click="register" :loading="data.loading">注册账号</el-button>
        </el-form-item>
      </el-form>

      <div class="register-footer">
        <span>已有账号？</span>
        <!-- 已有账号的用户从这里返回登录页。 -->
        <a href="/login">返回登录</a>
      </div>
    </section>

    <section class="register-side">
      <h2>客服协作流程</h2>
      <div class="flow-list">
        <div class="flow-item">
          <span>01</span>
          <p>AI 接待用户问题并检索知识内容</p>
        </div>
        <div class="flow-item">
          <span>02</span>
          <p>复杂问题进入人工工单处理队列</p>
        </div>
        <div class="flow-item">
          <span>03</span>
          <p>客服结合 AI 回复建议完成闭环</p>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { reactive, ref } from "vue";
import { User, Lock } from "@element-plus/icons-vue";
import request from "@/utils/request.js";
import { ElMessage } from "element-plus";

const validatePass = (rule, value, callback) => {
  // 确认密码为空时阻止提交并提示用户。
  if (!value) {
    callback(new Error('请确认密码'))
  } else {
    // 两次密码不一致时阻止 POST /user/register。
    if (value !== data.form.password) {
      callback(new Error("两次输入的密码不一致"))
      return
    }
    // 一致时通知 Element Plus 当前字段校验通过。
    callback()
  }
}

const data = reactive({
  // 三个注册输入框都绑定到 form，接口只使用 username 和 password。
  form: {},
  // rules 在点击注册或确认密码框回车时由 formRef 统一执行。
  rules: {
    username: [
      { required: true, message: '请输入账号', trigger: 'blur' }
    ],
    password: [
      { required: true, message: '请输入密码', trigger: 'blur' }
    ],
    confirmPassword: [
      { validator: validatePass, trigger: 'blur' }
    ]
  },
  // 请求发出后设为 true，请求结束后恢复为 false。
  loading: false
})

// formRef 指向注册表单，用来触发必填与确认密码校验。
const formRef = ref()

const register = () => {
  // 表单校验通过后才提交注册请求。
  formRef.value.validate(valid => {
    if (valid) {
      // 打开注册按钮加载状态。
      data.loading = true
      // data.form 作为请求体进入 UserController.register。
      request.post('/user/register', data.form).then(res => {
        if (res.code === '200') {
          // 后端完成账号查重和 user 表插入后提示成功。
          ElMessage.success('注册成功')
          // 注册完成后返回登录页使用新账号登录。
          setTimeout(() => {
            location.href = '/login'
          }, 500)
        } else {
          // 账号重复或密码不合规时展示后端业务消息。
          ElMessage.error(res.msg)
        }
      }).finally(() => {
        // 无论注册成功还是失败，都关闭按钮加载状态。
        data.loading = false
      })
    }
  })
}
</script>

<style scoped>
.register-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 380px 420px;
  align-content: center;
  align-items: stretch;
  justify-content: center;
  gap: 0;
  padding: 32px 24px;
  background: #eef5f4;
}

.register-card {
  width: 100%;
  min-height: 360px;
  padding: 32px 30px;
  border-radius: 8px 0 0 8px;
  background: #fff;
  box-shadow: 0 18px 45px rgba(15, 23, 42, 0.12);
}

.register-title {
  margin-bottom: 24px;
}

.brand-mark {
  width: 40px;
  height: 40px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 16px;
  background: #f59e0b;
  color: #111827;
  font-weight: 800;
}

.register-title h1 {
  margin: 0;
  font-size: 24px;
  color: #111827;
}

.register-title p {
  margin: 10px 0 0;
  line-height: 1.7;
  color: #64748b;
}

.register-form :deep(.el-input__wrapper) {
  border-radius: 8px;
  padding: 6px 12px;
}

.register-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.submit-btn {
  width: 100%;
  height: 42px;
  border-radius: 8px;
  font-weight: 600;
  background: #0f766e;
  border-color: #0f766e;
}

.submit-btn:hover {
  background: #115e59;
  border-color: #115e59;
}

.register-footer {
  text-align: center;
  color: #64748b;
}

.register-footer a {
  margin-left: 8px;
  color: #0f766e;
  font-weight: 600;
}

.register-side {
  min-height: 100%;
  padding: 34px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  background:
      linear-gradient(135deg, rgba(15, 23, 42, 0.94), rgba(20, 83, 45, 0.88)),
      #111827;
  color: #fff;
  border-radius: 0 8px 8px 0;
  box-shadow: 0 18px 45px rgba(15, 23, 42, 0.12);
}

.register-side h2 {
  margin: 0 0 22px;
  font-size: 24px;
}

.flow-list {
  display: grid;
  gap: 12px;
  max-width: 560px;
}

.flow-item {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 12px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.18);
}

.flow-item span {
  width: 38px;
  height: 38px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #ccfbf1;
  color: #134e4a;
  font-weight: 800;
}

.flow-item p {
  margin: 0;
  line-height: 1.6;
}

@media (max-width: 900px) {
  .register-page {
    grid-template-columns: 1fr;
  }

  .register-card {
    min-height: auto;
    border-radius: 8px 8px 0 0;
  }

  .register-side {
    min-height: auto;
    padding: 30px 24px;
    border-radius: 0 0 8px 8px;
  }
}
</style>
