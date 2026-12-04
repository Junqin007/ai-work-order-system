<template>
  <div>
    <div class="quality-grid">
      <div class="quality-card card">
        <span>工单总数</span>
<!-- 工单总数。 -->
        <strong>{{ data.overview.ticketTotal || 0 }}</strong>
      </div>
      <div class="quality-card card">
        <span>已解决工单</span>
<!-- 已解决工单。 -->
        <strong>{{ data.overview.resolvedCount || 0 }}</strong>
      </div>
      <div class="quality-card card">
        <span>平均质检分</span>
<!-- 平均质检分。 -->
        <strong>{{ formatNumber(data.overview.averageQualityScore) }}</strong>
      </div>
      <div class="quality-card card">
        <span>平均满意度</span>
<!-- 平均满意度。 -->
        <strong>{{ formatNumber(data.overview.averageSatisfactionScore) }}</strong>
      </div>
      <div class="quality-card card">
        <span>AI分类次数</span>
<!-- AI 分类次数。 -->
        <strong>{{ data.overview.aiClassifiedCount || 0 }}</strong>
      </div>
      <div class="quality-card card">
        <span>AI回复次数</span>
<!-- AI 回复次数。 -->
        <strong>{{ data.overview.aiReplyCount || 0 }}</strong>
      </div>
    </div>

    <div class="card" style="margin-bottom: 5px">
<!-- 选择质检模型。 -->
      <el-select v-model="data.modelConfigId" clearable placeholder="请选择质检模型" style="width: 240px; margin-right: 10px">
        <el-option v-for="item in data.chatModelList" :key="item.id" :label="item.name" :value="item.id"></el-option>
      </el-select>
<!-- 按工单状态筛选。 -->
      <el-select v-model="data.status" clearable placeholder="工单状态" style="width: 140px; margin-right: 10px" @change="load">
        <el-option label="待处理" value="待处理"></el-option>
        <el-option label="处理中" value="处理中"></el-option>
        <el-option label="已解决" value="已解决"></el-option>
        <el-option label="已关闭" value="已关闭"></el-option>
      </el-select>
<!-- 按工单标题搜索，清空或回车都会重新加载质检列表。 -->
      <el-input v-model="data.title" @clear="reset" clearable @keyup.enter="load" prefix-icon="Search" style="width: 240px; margin-right: 10px" placeholder="请输入工单标题"></el-input>
      <el-button type="primary" plain @click="load">查询</el-button>
      <el-button plain @click="reset">重置</el-button>
    </div>

    <div class="card" style="margin-bottom: 5px">
      <el-table stripe :data="data.tableData">
        <el-table-column prop="ticketNo" label="工单编号" width="170" />
        <el-table-column prop="title" label="工单标题" min-width="210" show-overflow-tooltip />
        <el-table-column prop="customerName" label="客户名称" width="130" />
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column prop="priority" label="优先级" width="90" />
        <el-table-column prop="qualityScore" label="质检分" width="100">
          <template v-slot="scope">
            <el-tag type="success" v-if="scope.row.qualityScore >= 90">{{ scope.row.qualityScore }}</el-tag>
            <el-tag type="warning" v-else-if="scope.row.qualityScore >= 75">{{ scope.row.qualityScore }}</el-tag>
            <el-tag type="danger" v-else-if="scope.row.qualityScore">{{ scope.row.qualityScore }}</el-tag>
            <el-tag type="info" v-else>未质检</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="qualityLevel" label="等级" width="100" />
        <el-table-column prop="qualityConclusion" label="质检结论" min-width="220" show-overflow-tooltip />
        <el-table-column prop="qualityCheckTime" label="质检时间" width="170" />
        <el-table-column label="操作" width="120" fixed="right">
          <template v-slot="scope">
<!-- 点击魔法棒按钮执行 AI 质检。 -->
            <el-button type="warning" circle :icon="MagicStick" :loading="data.currentQualityId === scope.row.id" @click="qualityCheck(scope.row)"></el-button>
<!-- 点击查看当前行质检详情。 -->
            <el-button type="info" circle :icon="View" @click="viewQuality(scope.row)"></el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="card" v-if="data.total">
      <el-pagination @current-change="load" background layout="prev, pager, next" :page-size="data.pageSize" v-model:current-page="data.pageNum" :total="data.total" />
    </div>

    <el-dialog title="质检详情" v-model="data.detailVisible" width="55%" destroy-on-close>
<!-- 质检基础信息。 -->
      <el-descriptions :column="2" border style="margin-bottom: 12px">
        <el-descriptions-item label="工单编号">{{ data.current.ticketNo }}</el-descriptions-item>
        <el-descriptions-item label="客户名称">{{ data.current.customerName }}</el-descriptions-item>
        <el-descriptions-item label="质检评分">{{ data.current.qualityScore || '未质检' }}</el-descriptions-item>
        <el-descriptions-item label="质检等级">{{ data.current.qualityLevel || '未质检' }}</el-descriptions-item>
        <el-descriptions-item label="质检时间">{{ data.current.qualityCheckTime }}</el-descriptions-item>
        <el-descriptions-item label="工单状态">{{ data.current.status }}</el-descriptions-item>
      </el-descriptions>
<!-- 质检结论和工单处理内容。 -->
      <el-descriptions :column="1" border>
        <el-descriptions-item label="质检结论">{{ data.current.qualityConclusion }}</el-descriptions-item>
        <el-descriptions-item label="风险点">{{ data.current.qualityRisk }}</el-descriptions-item>
        <el-descriptions-item label="改进建议">{{ data.current.qualitySuggestion }}</el-descriptions-item>
        <el-descriptions-item label="客户回复">{{ data.current.customerReply }}</el-descriptions-item>
        <el-descriptions-item label="处理结果">{{ data.current.handleResult }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive } from "vue";
import request from "@/utils/request.js";
import { ElMessage } from "element-plus";
import { MagicStick, View } from "@element-plus/icons-vue";

// data 保存质检统计页面所有业务状态。
const data = reactive({
  // 控制质检详情弹窗。
  detailVisible: false,
  // 顶部统计卡片数据。
  overview: {},
  current: {},
  // 工单列表。
  tableData: [],
  // 聊天模型列表。
  chatModelList: [],
  pageNum: 1,
  pageSize: 10,
  total: 0,
  // 标题筛选条件。
  title: null,
  status: null,
  // 质检模型 ID。
  modelConfigId: null,
  // 当前正在质检的工单 ID。
  currentQualityId: null
})

// loadOverview 调用统计接口。
const loadOverview = () => {
  request.get('/serviceTicket/overview').then(res => {
    if (res.code === '200') {
      data.overview = res.data || {}
    }
  })
}

// 查询启用的聊天模型，作为 AI 分类可选模型。
// 质检使用聊天模型。
const loadChatModel = () => {
  request.get('/aiModelConfig/options', {
    params: {
      modelType: '聊天模型',
      enabled: '是'
    }
  }).then(res => {
    if (res.code === '200') {
      // 保存聊天模型列表。
      data.chatModelList = res.data || []
      if (!data.modelConfigId && data.chatModelList.length) {
        data.modelConfigId = data.chatModelList[0].id
      }
    }
  })
}

const load = () => {
  request.get('/serviceTicket/selectPage', {
    params: {
      pageNum: data.pageNum,
      pageSize: data.pageSize,
      title: data.title,
      status: data.status
    }
  }).then(res => {
    if (res.code === '200') {
      data.tableData = res.data?.list || []
      data.total = res.data?.total
    }
  })
}

// qualityCheck 对当前工单执行 AI 服务质检。
const qualityCheck = (row) => {
  // 必须先选择质检模型。
  if (!data.modelConfigId) {
    ElMessage.warning('请选择质检模型')
    return
  }
  // 记录当前正在质检的工单 ID，让按钮显示 loading。
  data.currentQualityId = row.id
  request.post('/serviceTicket/qualityCheck/' + row.id, null, {
    params: {
      modelConfigId: data.modelConfigId
    },
    timeout: 120000
  }).then(res => {
    if (res.code === '200') {
      ElMessage.success('AI质检完成')
// 加载工单列表。
      // 刷新列表，显示最新质检分和质检结论。
      load()
// 加载统计卡片。
      // 刷新统计卡片，更新平均质检分和已质检数量。
      loadOverview()
    } else {
      ElMessage.error(res.msg)
    }
  }).finally(() => {
    // 请求结束后关闭当前行 loading。
    data.currentQualityId = null
  })
}

// viewQuality 打开详情弹窗。
const viewQuality = (row) => {
  data.current = row
  data.detailVisible = true
}

const reset = () => {
  data.title = null
  data.status = null
  load()
}

// formatNumber 把平均分格式化为两位小数。
const formatNumber = (value) => {
  return Number(value || 0).toFixed(2)
}

loadOverview()
// 加载启用聊天模型。
loadChatModel()
load()
</script>

<style scoped>
.quality-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 5px;
}

.quality-card {
  min-height: 86px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 8px;
}

.quality-card span {
  color: #6b7280;
  font-size: 13px;
}

.quality-card strong {
  color: #1f2937;
  font-size: 26px;
}
</style>
