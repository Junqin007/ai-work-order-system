import { createRouter, createWebHistory } from 'vue-router'

import Login from '@/views/Login.vue'
import Register from '@/views/Register.vue'
import FourOFour from '@/views/404.vue'

import Home from '@/views/manager/Home.vue'
import User from '@/views/manager/User.vue'
import Person from '@/views/manager/Person.vue'
import Password from '@/views/manager/Password.vue'
import KnowledgeBase from '@/views/manager/KnowledgeBase.vue'
import KnowledgeDocument from '@/views/manager/KnowledgeDocument.vue'
import KnowledgeSegment from '@/views/manager/KnowledgeSegment.vue'
import AiModelConfig from '@/views/manager/AiModelConfig.vue'
import PromptTemplate from '@/views/manager/PromptTemplate.vue'
import CustomerChat from '@/views/manager/CustomerChat.vue'
// 引入会话记录评价页面。
import CustomerChatSession from '@/views/manager/CustomerChatSession.vue'
// 引入工单分类管理页面。
import TicketCategory from '@/views/manager/TicketCategory.vue'
// 引入工单管理页面。
import ServiceTicket from '@/views/manager/ServiceTicket.vue'
// 引入质检统计分析页面。
import ServiceQuality from '@/views/manager/ServiceQuality.vue'

import FrontHome from '@/views/front/Home.vue'
import FrontPerson from '@/views/front/Person.vue'
import FrontPassword from '@/views/front/Password.vue'
import FrontTicket from '@/views/front/Ticket.vue'
import FrontSession from '@/views/front/Session.vue'


const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: '/login' },
    {
      path: '/manager',
      component: () => import('@/views/Manager.vue'),
      children: [
        { path: 'home', meta: { name: '系统首页' }, component: () => Home,  },
        { path: 'knowledgeBase', meta: { name: '客服知识库' }, component: () => KnowledgeBase, },
        { path: 'knowledgeDocument', meta: { name: '知识管理' }, component: () => KnowledgeDocument, },
        { path: 'knowledgeSegment', meta: { name: '知识片段管理' }, component: () => KnowledgeSegment, },
        { path: 'customerChat', meta: { name: 'AI客服聊天' }, component: () => CustomerChat, },
// 在后台 manager 子路由中注册页面地址。
        { path: 'customerChatSession', meta: { name: '会话记录评价' }, component: () => CustomerChatSession, },
// 注册后台工单分类页面。
        { path: 'ticketCategory', meta: { name: '工单分类管理' }, component: () => TicketCategory, },
// 注册后台工单管理页面。
        { path: 'serviceTicket', meta: { name: '工单管理' }, component: () => ServiceTicket, },
// 注册后台质检统计分析路由。
        { path: 'serviceQuality', meta: { name: '质检统计分析' }, component: () => ServiceQuality, },
        { path: 'aiModelConfig', meta: { name: 'AI模型配置' }, component: () => AiModelConfig, },
        { path: 'promptTemplate', meta: { name: 'Prompt模板管理' }, component: () => PromptTemplate, },
        { path: 'user', meta: { name: '用户信息' }, component: () => User, },
        { path: 'person', meta: { name: '个人资料' }, component: () => Person, },
        { path: 'password', meta: { name: '修改密码' }, component: () => Password, },
      ]
    },
    {
      path: '/front',
      component: () => import('@/views/Front.vue'),
      children: [
        { path: '', redirect: '/front/home' },
        { path: 'home', component: () => FrontHome,  },
        { path: 'ticket', component: () => FrontTicket,  },
        { path: 'session', component: () => FrontSession,  },
        { path: 'person', component: () => FrontPerson,  },
        { path: 'password', component: () => FrontPassword,  },
      ]
    },
    { path: '/login', component: () => Login },
    { path: '/register', component: () => Register },
    { path: '/404', component: () => FourOFour },
    { path: '/:pathMatch(.*)', redirect: '/404' }
  ]
})

router.beforeEach((to) => {
  const user = JSON.parse(localStorage.getItem('sys-user') || '{}')
  if ((to.path.startsWith('/manager') || to.path.startsWith('/front')) && !user.token) {
    return '/login'
  }
  if (to.path.startsWith('/manager') && user.role !== 'ADMIN') {
    return user.role === 'USER' ? '/front/home' : '/login'
  }
  if (to.path.startsWith('/front') && user.role === 'ADMIN') {
    return '/manager/home'
  }
})

export default router
