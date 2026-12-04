<template>
  <div class="manager-container">
    <div class="manager-header">
      <div class="manager-header-left">
        <img src="@/assets/imgs/logo.png" alt="">
        <div class="title">AI 智能客服工单</div>
      </div>
      <div class="manager-header-center">
        <el-breadcrumb separator="/">
          <el-breadcrumb-item :to="{ path: '/manager/home' }">首页</el-breadcrumb-item>
          <el-breadcrumb-item>{{ router.currentRoute.value.meta.name }}</el-breadcrumb-item>
        </el-breadcrumb>
      </div>
      <div class="manager-header-right">
        <el-dropdown style="cursor: pointer">
          <div style="padding-right: 20px; display: flex; align-items: center">
            <el-avatar :size="40" :src="data.user.avatar">
              <el-icon><UserFilled /></el-icon>
            </el-avatar>
            <span style="margin-left: 5px">{{ data.user.name }}</span><el-icon><arrow-down /></el-icon>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="router.push('/manager/person')">个人资料</el-dropdown-item>
              <el-dropdown-item @click="router.push('/manager/password')">修改密码</el-dropdown-item>
              <el-dropdown-item @click="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </div>
    <!-- 下面部分开始 -->
    <div style="display: flex">
      <div class="manager-main-left">
        <el-menu :default-active="router.currentRoute.value.path"
                 :default-openeds="['1', '2']"
                 router
        >
          <el-menu-item index="/manager/home">
            <el-icon><HomeFilled /></el-icon>
            <span>系统首页</span>
          </el-menu-item>
          <el-menu-item v-if="data.user.role === 'ADMIN'" index="/manager/user">
            <el-icon><User /></el-icon>
            <span>用户管理</span>
          </el-menu-item>
          <el-menu-item v-if="data.user.role === 'ADMIN'" index="/manager/aiModelConfig">
            <el-icon><SetUp /></el-icon>
            <span>AI模型配置</span>
          </el-menu-item>
          <el-menu-item v-if="data.user.role === 'ADMIN'" index="/manager/promptTemplate">
            <el-icon><Memo /></el-icon>
            <span>Prompt模板管理</span>
          </el-menu-item>
          <el-menu-item v-if="data.user.role === 'ADMIN'" index="/manager/knowledgeBase">
            <el-icon><Collection /></el-icon>
            <span>客服知识库</span>
          </el-menu-item>
          <el-menu-item v-if="data.user.role === 'ADMIN'" index="/manager/knowledgeDocument">
            <el-icon><Files /></el-icon>
            <span>知识管理</span>
          </el-menu-item>
          <el-menu-item v-if="data.user.role === 'ADMIN'" index="/manager/knowledgeSegment">
            <el-icon><Tickets /></el-icon>
            <span>知识片段管理</span>
          </el-menu-item>
          <el-menu-item index="/manager/customerChat">
            <el-icon><ChatDotRound /></el-icon>
            <span>AI客服聊天</span>
          </el-menu-item>
<!-- 点击菜单后跳转到 /manager/customerChatSession 页面。 -->
          <el-menu-item index="/manager/customerChatSession">
            <el-icon><Comment /></el-icon>
            <span>会话记录评价</span>
          </el-menu-item>
<!-- 点击后进入 /manager/ticketCategory。 -->
          <el-menu-item v-if="data.user.role === 'ADMIN'" index="/manager/ticketCategory">
            <el-icon><FolderOpened /></el-icon>
            <span>工单分类管理</span>
          </el-menu-item>
<!-- 点击后进入 /manager/serviceTicket。 -->
          <el-menu-item index="/manager/serviceTicket">
            <el-icon><DocumentChecked /></el-icon>
            <span>工单管理</span>
          </el-menu-item>
          <el-menu-item index="/manager/serviceQuality">
            <el-icon><DataAnalysis /></el-icon>
            <span>质检统计分析</span>
          </el-menu-item>
          <el-menu-item @click="logout">
            <el-icon><Bell /></el-icon>
            <span>退出系统</span>
          </el-menu-item>
        </el-menu>
      </div>
      <div class="manager-main-right">
        <RouterView @updateUser="updateUser" />
      </div>
    </div>
    <!-- 下面部分结束 -->


  </div>
</template>

<script setup>
import { reactive } from "vue";
import router from "@/router/index.js";
import {ElMessage} from "element-plus";
import { UserFilled } from "@element-plus/icons-vue";
const data = reactive({
  // 外层布局初始化时读取当前登录用户
  user: JSON.parse(localStorage.getItem('sys-user') || '{}')
})

const logout = () => {
  localStorage.removeItem('sys-user')
  router.push('/login')
}

const updateUser = () => {
  // 子页面保存个人资料后，重新读取 sys-user
  data.user =  JSON.parse(localStorage.getItem('sys-user') || '{}')
}

if (!data.user.id) {
  logout()
  ElMessage.error('请登录！')
}
</script>

<style scoped>
@import "@/assets/css/manager.css";
</style>
