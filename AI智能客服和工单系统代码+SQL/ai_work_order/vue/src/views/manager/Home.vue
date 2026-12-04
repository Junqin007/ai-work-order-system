<template>
  <div>
    <div class="home-hero">
      <div>
        <div class="eyebrow">客服工作台</div>
        <h1>您好，{{ data.user?.name }}，欢迎进入 AI 智能客服工单系统</h1>
        <p>系统将围绕知识库问答、客户会话、工单流转、AI 回复建议和服务质检构建完整客服闭环。</p>
      </div>
      <div class="hero-badge">
        <span>当前角色</span>
        <strong>{{ data.user?.role }}</strong>
      </div>
    </div>

    <div class="overview-grid">
      <div class="overview-item">
        <div class="label">智能接待</div>
        <div class="value">AI Chat</div>
        <p>统一承接客户咨询，结合企业知识生成回复。</p>
      </div>
      <div class="overview-item">
        <div class="label">人工协同</div>
        <div class="value">Work Order</div>
        <p>复杂问题沉淀为工单，客服跟进处理过程。</p>
      </div>
      <div class="overview-item">
        <div class="label">服务复盘</div>
        <div class="value">Quality</div>
        <p>记录问答与处理结果，为质检和优化提供依据。</p>
      </div>
    </div>
  </div>
</template>

<script setup>

import {reactive} from "vue";
const data = reactive({
  user: JSON.parse(localStorage.getItem('sys-user') || '{}')
})

</script>

<style scoped>
.home-hero {
  min-height: 180px;
  padding: 28px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  background: linear-gradient(135deg, #0f766e, #111827);
  color: #fff;
  margin-bottom: 16px;
}

.eyebrow {
  color: #fbbf24;
  font-weight: 700;
  margin-bottom: 10px;
}

.home-hero h1 {
  margin: 0;
  font-size: 26px;
  font-weight: 700;
}

.home-hero p {
  margin: 12px 0 0;
  line-height: 1.8;
  max-width: 760px;
  color: rgba(255, 255, 255, 0.78);
}

.hero-badge {
  min-width: 130px;
  padding: 18px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.12);
  border: 1px solid rgba(255, 255, 255, 0.18);
}

.hero-badge span {
  display: block;
  color: rgba(255, 255, 255, 0.76);
  margin-bottom: 8px;
}

.hero-badge strong {
  font-size: 24px;
}

.overview-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
}

.overview-item {
  padding: 20px;
  background: #fff;
  border-radius: 8px;
  box-shadow: 0 0 10px rgba(15, 23, 42, 0.08);
}

.overview-item .label {
  color: #64748b;
}

.overview-item .value {
  margin-top: 8px;
  font-size: 24px;
  font-weight: 700;
  color: #0f766e;
}

.overview-item p {
  margin: 10px 0 0;
  line-height: 1.7;
  color: #475569;
}

@media (max-width: 900px) {
  .home-hero {
    align-items: flex-start;
    flex-direction: column;
  }

  .overview-grid {
    grid-template-columns: 1fr;
  }
}
</style>
