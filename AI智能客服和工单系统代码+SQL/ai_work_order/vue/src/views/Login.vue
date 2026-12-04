<template>
  <div class="auth-page">
    <section class="auth-panel">
      <div class="brand">
        <div class="brand-mark">AI</div>
        <div>
          <h1>智能客服与工单处理系统</h1>
          <p>知识问答、人工协同、工单闭环</p>
        </div>
      </div>

      <div class="conversation-preview">
        <div class="message user-message">客户：订单付款后一直没有收到开通短信。</div>
        <div class="message ai-message">AI：已识别为售后开通问题，建议优先查询订单状态并创建工单。</div>
        <div class="message service-message">客服：已接手处理，预计 10 分钟内给出反馈。</div>
      </div>

      <div class="feature-row">
        <div>
          <strong>7x24</strong>
          <span>智能接待</span>
        </div>
        <div>
          <strong>RAG</strong>
          <span>知识检索</span>
        </div>
        <div>
          <strong>工单</strong>
          <span>自动流转</span>
        </div>
      </div>
    </section>

    <section class="form-panel">
      <div class="form-header">
        <h2>账号登录</h2>
        <p>进入客服工作台处理咨询和工单</p>
      </div>

      <el-form ref="formRef" :model="data.form" :rules="data.rules" class="auth-form">
        <!-- 账号输入框把用户输入保存到 data.form.username，提交时作为登录请求参数。 -->
        <el-form-item prop="username">
          <el-input v-model="data.form.username" placeholder="请输入账号" size="large" :prefix-icon="User" />
        </el-form-item>
        <!-- 密码输入框把原始密码保存到 data.form.password，按回车与点击按钮使用同一个 login 方法。 -->
        <el-form-item prop="password">
          <el-input v-model="data.form.password" type="password" placeholder="请输入密码" size="large" show-password :prefix-icon="Lock" @keyup.enter="login" />
        </el-form-item>
        <!-- 登录请求期间 data.loading 为 true，按钮显示加载状态并避免重复操作。 -->
        <el-form-item>
          <el-button type="primary" size="large" class="submit-btn" @click="login" :loading="data.loading">登录工作台</el-button>
        </el-form-item>
      </el-form>

      <div class="form-footer">
        <span>还没有账号？</span>
        <!-- 未注册用户从这里进入客户账号注册页。 -->
        <a href="/register">创建客户账号</a>
      </div>
    </section>
  </div>
</template>

<script setup>
import { reactive, ref } from "vue";
import { User, Lock } from "@element-plus/icons-vue";
import request from "@/utils/request.js";
import { ElMessage } from "element-plus";

const data = reactive({
  // 登录页两个输入框共同绑定这个对象，请求体会提交 username 和 password。
  form: {},
  // 点击登录前由 Element Plus 校验账号和密码是否为空。
  rules: {
    username: [
      { required: true, message: '请输入账号', trigger: 'blur' }
    ],
    password: [
      { required: true, message: '请输入密码', trigger: 'blur' }
    ]
  },
  // 请求发出后设为 true，请求结束后恢复为 false。
  loading: false
})

// formRef 指向页面 el-form，用于主动触发 rules 校验。
const formRef = ref()

const login = () => {
  // 只有表单校验通过才向后端发送登录请求。
  formRef.value.validate(valid => {
    if (valid) {
      // 打开登录按钮的加载状态。
      data.loading = true
      // data.form 作为请求体提交给 UserController.login。
      request.post('/user/login', data.form).then(res => {
        if (res.code === '200') {
          // 统一结果码为 200 表示后端已经完成账号和密码校验。
          ElMessage.success('登录成功')
          // 保存用户资料和 JWT，request.js 会从 sys-user 中读取 token。
          localStorage.setItem('sys-user', JSON.stringify(res.data))
          // 普通客户进入客户端，管理员进入管理端。
          setTimeout(() => {
            location.href = res.data.role === 'ADMIN' ? '/manager/home' : '/front/home'
          }, 500)
        } else {
          // 账号不存在或密码错误时展示后端业务消息。
          ElMessage.error(res.msg)
        }
      }).finally(() => {
        // 无论请求成功还是失败，都关闭加载状态。
        data.loading = false
      })
    }
  })
}
</script>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 520px 360px;
  justify-content: center;
  align-content: center;
  align-items: stretch;
  padding: 32px 24px;
  background: #eef3f2;
  color: #17212b;
}

.auth-panel {
  height: 500px;
  padding: 34px 34px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  background:
      linear-gradient(140deg, rgba(13, 148, 136, 0.9), rgba(15, 23, 42, 0.96)),
      linear-gradient(45deg, #0f766e, #111827);
  color: #fff;
  border-radius: 8px 0 0 8px;
  box-shadow: 0 18px 45px rgba(15, 23, 42, 0.12);
}

.brand {
  display: flex;
  align-items: center;
  gap: 16px;
}

.brand-mark {
  width: 42px;
  height: 42px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f59e0b;
  color: #111827;
  font-weight: 800;
}

.brand h1 {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
}

.brand p {
  margin: 6px 0 0;
  color: rgba(255, 255, 255, 0.78);
}

.conversation-preview {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-width: 420px;
}

.message {
  padding: 10px 12px;
  border-radius: 8px;
  line-height: 1.6;
  box-shadow: 0 8px 22px rgba(0, 0, 0, 0.12);
}

.user-message {
  align-self: flex-start;
  background: #ffffff;
  color: #17212b;
}

.ai-message {
  align-self: flex-end;
  background: #ccfbf1;
  color: #134e4a;
}

.service-message {
  align-self: flex-start;
  background: #fef3c7;
  color: #78350f;
}

.feature-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  max-width: 430px;
}

.feature-row div {
  padding: 10px 12px;
  border: 1px solid rgba(255, 255, 255, 0.22);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.08);
}

.feature-row strong {
  display: block;
  font-size: 18px;
  margin-bottom: 4px;
}

.feature-row span {
  color: rgba(255, 255, 255, 0.78);
}

.form-panel {
  height: 500px;
  padding: 44px 38px;
  background: #ffffff;
  display: flex;
  flex-direction: column;
  justify-content: center;
  border-radius: 0 8px 8px 0;
  box-shadow: 0 18px 45px rgba(15, 23, 42, 0.12);
}

.form-header {
  margin-bottom: 24px;
}

.form-header h2 {
  margin: 0;
  font-size: 22px;
  color: #111827;
}

.form-header p {
  margin: 8px 0 0;
  color: #64748b;
}

.auth-form :deep(.el-input__wrapper) {
  border-radius: 8px;
  padding: 6px 12px;
}

.auth-form :deep(.el-form-item) {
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

.form-footer {
  margin-top: 6px;
  text-align: center;
  color: #64748b;
}

.form-footer a {
  margin-left: 8px;
  color: #0f766e;
  font-weight: 600;
}

@media (max-width: 900px) {
  .auth-page {
    grid-template-columns: 1fr;
  }

  .auth-panel {
    min-height: auto;
    padding: 28px 24px;
    gap: 28px;
    border-radius: 8px 8px 0 0;
  }

  .form-panel {
    min-height: auto;
    padding: 30px 24px;
    border-radius: 0 0 8px 8px;
  }
}
</style>
