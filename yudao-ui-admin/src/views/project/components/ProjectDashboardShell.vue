<template>
  <div class="project-dashboard">
    <section class="dashboard-hero">
      <div>
        <div class="hero-kicker">ERP APPROVAL COMMAND CENTER</div>
        <h1>项目审批运营看板</h1>
        <p>围绕项目进度、费用、领料、库存预警和 AI 风险形成一屏演示闭环。</p>
      </div>
      <div class="hero-actions">
        <el-button type="primary" @click="refresh">
          <Icon icon="ep:refresh" class="mr-5px" /> 刷新数据
        </el-button>
      </div>
    </section>

    <el-alert
      v-if="loadError"
      type="error"
      show-icon
      :closable="false"
      :title="loadError"
      class="mb-16px"
    />

    <el-skeleton :loading="loading" animated>
      <section class="metric-grid">
        <article v-for="metric in metrics" :key="metric.label" class="metric-card">
          <div class="metric-icon"><Icon :icon="metric.icon" :size="22" /></div>
          <div>
            <span>{{ metric.value }}</span>
            <small>{{ metric.label }}</small>
          </div>
        </article>
      </section>

      <el-row :gutter="16" class="mt-16px">
        <el-col :xl="15" :lg="15" :md="24" :sm="24" :xs="24">
          <ContentWrap title="项目进度排行">
            <div v-for="item in projectRank" :key="item.projectId || item.projectCode" class="rank-row">
              <div class="rank-main">
                <strong>{{ item.projectName || `项目 ${item.projectId || '-'}` }}</strong>
                <span>{{ item.projectCode || '-' }}</span>
              </div>
              <el-progress
                :percentage="toNumber(item.progressPercent)"
                :stroke-width="10"
                color="#c7a265"
              />
            </div>
            <el-empty v-if="!projectRank.length" description="暂无项目进度数据" />
          </ContentWrap>
        </el-col>
        <el-col :xl="9" :lg="9" :md="24" :sm="24" :xs="24">
          <ContentWrap title="AI 风险洞察">
            <div class="risk-summary">
              <div>
                <span>{{ aiInsights.totalResultCount || 0 }}</span>
                <small>分析结果</small>
              </div>
              <div>
                <span>{{ aiInsights.highRiskCount || 0 }}</span>
                <small>高风险</small>
              </div>
              <div>
                <span>{{ aiInsights.mediumRiskCount || 0 }}</span>
                <small>中风险</small>
              </div>
            </div>
            <div v-for="item in insightList" :key="item.resultId" class="insight-row">
              <ProjectStatusTag :value="item.riskLevel" />
              <div>
                <strong>{{ item.summary || '暂无摘要' }}</strong>
                <span>{{ item.bizType }} #{{ item.bizId }}</span>
              </div>
            </div>
            <el-empty v-if="!insightList.length" description="暂无 AI 风险结果" />
          </ContentWrap>
        </el-col>
      </el-row>

      <el-row :gutter="16" class="mt-16px">
        <el-col :xl="8" :lg="8" :md="24" :sm="24" :xs="24">
          <ContentWrap title="成本结构">
            <div v-for="item in costStructure" :key="item.structureType" class="compact-row">
              <span>{{ item.structureType || '未分类' }}</span>
              <strong>{{ formatMoney(item.amount) }}</strong>
            </div>
            <el-empty v-if="!costStructure.length" description="暂无成本结构数据" />
          </ContentWrap>
        </el-col>
        <el-col :xl="8" :lg="8" :md="24" :sm="24" :xs="24">
          <ContentWrap title="库存预警">
            <div v-for="item in warningList" :key="item.materialId" class="compact-row">
              <span>{{ item.materialName || item.materialCode }}</span>
              <ProjectStatusTag :value="item.warningLevel" />
            </div>
            <el-empty v-if="!warningList.length" description="暂无库存预警" />
          </ContentWrap>
        </el-col>
        <el-col :xl="8" :lg="8" :md="24" :sm="24" :xs="24">
          <ContentWrap title="回款趋势">
            <div v-for="item in receiptTrend" :key="item.receiptDate" class="compact-row">
              <span>{{ item.receiptDate }}</span>
              <strong>{{ formatMoney(item.receiptAmount) }}</strong>
            </div>
            <el-empty v-if="!receiptTrend.length" description="暂无回款趋势" />
          </ContentWrap>
        </el-col>
      </el-row>
    </el-skeleton>
  </div>
</template>

<script lang="ts" setup>
import { ProjectApi } from '@/api/project'
import ProjectStatusTag from './ProjectStatusTag.vue'
import { formatMoney } from './format'

defineOptions({ name: 'ProjectDashboardShell' })

const loading = ref(false)
const loadError = ref('')
const summary = ref<any>({})
const progress = ref<any>({})
const cost = ref<any>({})
const warning = ref<any>({})
const receipt = ref<any>({})
const aiInsights = ref<any>({})

const toNumber = (value: any) => {
  const numberValue = Number(value || 0)
  if (!Number.isFinite(numberValue)) return 0
  return Math.max(0, Math.min(100, Math.round(numberValue)))
}

const metrics = computed(() => [
  { label: '项目总数', value: summary.value.projectCount || 0, icon: 'ep:folder-opened' },
  { label: '进行中项目', value: summary.value.inProgressProjectCount || 0, icon: 'ep:trend-charts' },
  { label: '逾期项目', value: summary.value.overdueProjectCount || 0, icon: 'ep:warning' },
  { label: '待办审批', value: summary.value.todoApprovalCount || 0, icon: 'ep:finished' },
  { label: '合同总额', value: formatMoney(summary.value.totalContractAmount), icon: 'ep:wallet' },
  { label: '平均进度', value: `${toNumber(summary.value.averageProgressPercent)}%`, icon: 'ep:data-line' }
])

const projectRank = computed(() => progress.value.rankList || progress.value.projectProgressRankList || [])
const insightList = computed(() => aiInsights.value.insightList || [])
const costStructure = computed(() => cost.value.costTypeStructureList || [])
const warningList = computed(() => warning.value.warningList || [])
const receiptTrend = computed(() => receipt.value.trendList || [])

const getErrorMessage = (error: unknown) => {
  if (error instanceof Error) return error.message
  if (typeof error === 'string') return error
  return '看板数据加载失败，请检查登录态、权限或后端服务状态'
}

const refresh = async () => {
  loading.value = true
  loadError.value = ''
  try {
    const [summaryData, progressData, costData, warningData, receiptData, aiData] =
      await Promise.all([
      ProjectApi.getDashboardSummary(),
      ProjectApi.getProjectProgress(),
      ProjectApi.getCostStructure(),
      ProjectApi.getWarningList(),
      ProjectApi.getReceiptTrend(),
      ProjectApi.getAiInsights()
    ])
    summary.value = summaryData || {}
    progress.value = progressData || {}
    cost.value = costData || {}
    warning.value = warningData || {}
    receipt.value = receiptData || {}
    aiInsights.value = aiData || {}
  } catch (error) {
    loadError.value = getErrorMessage(error)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  refresh()
})
</script>

<style scoped lang="scss">
.project-dashboard {
  --project-gold: #c7a265;
  --project-ink: #172033;
  --project-muted: #667085;
}

.dashboard-hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 26px 28px;
  margin-bottom: 16px;
  color: var(--project-ink);
  background:
    radial-gradient(circle at 92% 18%, rgba(199, 162, 101, 0.22), transparent 24%),
    linear-gradient(135deg, #ffffff 0%, #fbf7ef 100%);
  border: 1px solid rgba(199, 162, 101, 0.3);
  border-radius: 8px;
  box-shadow: 0 18px 46px rgba(23, 32, 51, 0.07);
}

.hero-kicker {
  margin-bottom: 8px;
  font-size: 12px;
  font-weight: 800;
  color: #9b7433;
}

.dashboard-hero h1 {
  margin: 0;
  font-size: 28px;
  font-weight: 850;
  letter-spacing: 0;
}

.dashboard-hero p {
  margin: 8px 0 0;
  color: var(--project-muted);
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 14px;
}

.metric-card {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 92px;
  padding: 16px;
  background: #fff;
  border: 1px solid rgba(199, 162, 101, 0.18);
  border-radius: 8px;
  box-shadow: 0 12px 28px rgba(23, 32, 51, 0.05);
}

.metric-icon {
  display: flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 42px;
  height: 42px;
  color: #7c5b28;
  background: #f8efd8;
  border-radius: 8px;
}

.metric-card span {
  display: block;
  font-size: 20px;
  font-weight: 800;
  color: var(--project-ink);
}

.metric-card small,
.rank-main span,
.insight-row span {
  color: var(--project-muted);
}

.rank-row,
.compact-row,
.insight-row {
  padding: 12px 0;
  border-bottom: 1px solid #f0e7d7;
}

.rank-row:last-child,
.compact-row:last-child,
.insight-row:last-child {
  border-bottom: none;
}

.rank-main,
.compact-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.insight-row {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}

.risk-summary {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-bottom: 8px;
}

.risk-summary div {
  padding: 12px;
  text-align: center;
  background: #fbf7ef;
  border: 1px solid rgba(199, 162, 101, 0.22);
  border-radius: 8px;
}

.risk-summary span {
  display: block;
  font-size: 20px;
  font-weight: 800;
  color: #7c5b28;
}

@media (max-width: 1200px) {
  .metric-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .dashboard-hero {
    align-items: flex-start;
    flex-direction: column;
    gap: 16px;
  }

  .metric-grid {
    grid-template-columns: 1fr;
  }
}
</style>
