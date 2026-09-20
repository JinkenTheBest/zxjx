<template>
  <el-drawer v-model="visible" :with-header="false" size="min(760px, 70vw)" @closed="clearError">
    <aside class="source-drawer" aria-labelledby="source-drawer-title">
      <header class="source-drawer__header">
        <div>
          <p>结论证据链</p>
          <h2 id="source-drawer-title">{{ sectionTitle || '来源明细' }}</h2>
          <span>查看形成当前结论的业务记录；数据范围继续遵循当前用户权限。</span>
        </div>
        <el-button aria-label="关闭来源明细" circle text @click="visible = false">
          <Icon icon="ep:close" />
        </el-button>
      </header>

      <section class="source-drawer__context" aria-label="来源查询上下文">
        <div><span>来源总数</span><strong>{{ total }} 条</strong></div>
      </section>

      <div v-if="errorMessage" class="source-drawer__error" role="alert">
        <el-alert :closable="false" :title="errorMessage" type="error" />
        <el-button :loading="loading" plain type="primary" @click="loadSources">重新加载来源</el-button>
      </div>

      <section class="source-drawer__data-card" aria-label="来源记录">
        <div class="source-drawer__data-heading">
          <div><strong>业务来源</strong></div>
          <el-tag type="info">只读</el-tag>
        </div>
        <el-table v-loading="loading" :data="sources" class="source-drawer__table" table-layout="auto">
          <el-table-column label="来源记录" min-width="190">
            <template #default="{ row }">
              <div class="source-title">{{ sourceRecordLabel(row) }}</div>
              <div class="source-subtitle">{{ sourceTypeLabel(row.sourceType) }}<span v-if="row.sourceNo"> · {{ row.sourceNo }}</span></div>
            </template>
          </el-table-column>
          <el-table-column label="所属项目" min-width="180">
            <template #default="{ row }">
              <div class="source-title">{{ formatBusinessName(row.projectName, row.projectId) }}</div>
              <div v-if="row.projectCode" class="source-subtitle">{{ row.projectCode }}</div>
            </template>
          </el-table-column>
          <el-table-column label="指标值" min-width="120" align="right">
            <template #default="{ row }"><strong class="source-value">{{ formatDecimalDisplay(row.value) }}</strong></template>
          </el-table-column>
          <el-table-column label="采集时间" min-width="168">
            <template #default="{ row }">{{ formatDisplayDateTime(row.capturedAt, row.capturedAt == null || row.capturedAt === '' ? '-' : '日期异常') }}</template>
          </el-table-column>
        </el-table>

        <el-empty v-if="!loading && !sources.length && !errorMessage" description="当前结论没有可展示的来源明细" />
        <el-pagination
          v-if="total > pageSize"
          v-model:current-page="pageNo"
          v-model:page-size="pageSize"
          :page-sizes="[10, 20, 50]"
          :total="total"
          background
          layout="total, sizes, prev, pager, next"
          @current-change="loadSources"
          @size-change="resetAndLoad"
        />
      </section>
    </aside>
  </el-drawer>
</template>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { computed, ref, watch } from 'vue'
import type { ProjectAiDashboardSectionKey, ProjectAiDashboardSourceVO } from '@/api/project/ai/dashboard'
import { ProjectAiDashboardApi } from '@/api/project/ai/dashboard'
import { getBusinessErrorMessage } from '@/config/axios/businessError.mjs'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { formatBusinessName, formatCostSource } from '@/views/project/shared/businessDisplay'

const props = defineProps<{
  modelValue: boolean
  runId: string
  sectionKey: ProjectAiDashboardSectionKey | ''
  sectionTitle: string
  findingId: string
}>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})
const loading = ref(false)
const errorMessage = ref('')
const sources = ref<ProjectAiDashboardSourceVO[]>([])
const total = ref(0)
const pageNo = ref(1)
const pageSize = ref(10)
let requestToken = 0

const sourceTypeLabels: Record<string, string> = {
  overdue_projects: '逾期项目',
  project_progress: '项目执行总览',
  project_status: '项目执行总览',
  project_rank: '项目执行总览',
  receipt_trend: '回款趋势',
  work_hours: '工时',
  profit_rank: '项目利润分析',
  cost_structure: '成本结构',
  material: '领料分析',
  warning_list: '库存预警',
  expense: '费用分析'
}
const sourceTypeLabel = (sourceType?: string) => Object.prototype.hasOwnProperty.call(sourceTypeLabels, sourceType || '') ? sourceTypeLabels[sourceType || ''] : '未知来源'

const sourceRecordLabel = (row: ProjectAiDashboardSourceVO) => {
  if (!row.label) return row.sourceNo || row.projectName || '-'
  const businessLabel = formatCostSource(row.label)
  if (businessLabel !== '未知来源') return businessLabel
  return Object.prototype.hasOwnProperty.call(sourceTypeLabels, row.label)
    ? sourceTypeLabels[row.label]
    : row.label
}

const loadSources = async () => {
  if (!visible.value || !props.runId || !props.sectionKey || !props.findingId) return
  const token = ++requestToken
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await ProjectAiDashboardApi.getSources({
      runId: props.runId,
      sectionKey: props.sectionKey,
      findingId: props.findingId,
      pageNo: pageNo.value,
      pageSize: pageSize.value
    })
    if (token !== requestToken) return
    sources.value = Array.isArray(result?.list) ? result.list : []
    total.value = Number(result?.total || 0)
  } catch (error) {
    if (token !== requestToken) return
    errorMessage.value = getBusinessErrorMessage(error, '来源明细加载')
  } finally {
    if (token === requestToken) loading.value = false
  }
}

const resetAndLoad = () => {
  pageNo.value = 1
  void loadSources()
}

const clearError = () => {
  errorMessage.value = ''
}

watch(
  () => [props.modelValue, props.runId, props.sectionKey, props.findingId],
  ([opened, _runId, _sectionKey, _findingId], previous) => {
    if (opened) {
      if (previous && (previous[1] !== _runId || previous[2] !== _sectionKey || previous[3] !== _findingId)) pageNo.value = 1
      void loadSources()
    }
  }
)
</script>

<style lang="scss" scoped>
.source-drawer { display: grid; min-height: 100%; align-content: start; gap: 16px; color: var(--ui-text); }
.source-drawer__header { display: flex; align-items: flex-start; justify-content: space-between; gap: 20px; margin: -20px -20px 0; padding: 24px 24px 28px; color: #fff; background: radial-gradient(circle at 100% 0, rgb(230 185 92 / 28%), transparent 42%), linear-gradient(125deg, var(--ui-navy-950), var(--ui-navy-800)); }
.source-drawer__header p { margin: 0 0 6px; color: var(--ui-gold-400); font-size: 12px; font-weight: 700; letter-spacing: .08em; }
.source-drawer__header h2 { margin: 0; color: #fff; font-size: 24px; }
.source-drawer__header span { display: block; margin-top: 8px; color: rgb(255 255 255 / 68%); font-size: 12px; line-height: 1.55; }
.source-drawer__header :deep(.el-button) { flex: 0 0 auto; color: #fff; }
.source-drawer__context { display: grid; grid-template-columns: minmax(0, 1fr); gap: 10px; }
.source-drawer__context div { min-width: 0; padding: 13px 14px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-sm); background: var(--ui-surface); }
.source-drawer__context span { display: block; color: var(--ui-text-secondary); font-size: 11px; }
.source-drawer__context strong { display: block; margin-top: 6px; overflow: hidden; color: var(--ui-navy-950); font-family: var(--ui-font-number, 'DIN Alternate', monospace); font-size: 14px; font-variant-numeric: tabular-nums; text-overflow: ellipsis; white-space: nowrap; }
.source-drawer__error { display: flex; align-items: center; gap: 12px; }
.source-drawer__error :deep(.el-alert) { flex: 1; }
.source-drawer__data-card { display: grid; gap: 14px; padding: 16px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.source-drawer__data-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.source-drawer__data-heading > div { display: grid; gap: 3px; }
.source-drawer__data-heading strong { color: var(--ui-navy-950); font-size: 16px; }
.source-drawer__table :deep(th.el-table__cell) { height: 44px; color: var(--ui-text-secondary); background: #f6f8fb; }
.source-drawer__table :deep(td.el-table__cell) { height: 52px; }
.source-title { color: var(--ui-text); font-weight: 600; }
.source-subtitle { margin-top: 4px; color: var(--ui-text-secondary); font-size: 12px; }
.source-subtitle--id { font-family: var(--ui-font-number, 'DIN Alternate', monospace); font-variant-numeric: tabular-nums; }
.source-value { color: var(--ui-navy-950); font-family: var(--ui-font-number, 'DIN Alternate', monospace); font-size: 15px; font-variant-numeric: tabular-nums; }
.source-drawer :deep(.el-pagination) { justify-content: flex-end; }
:deep(.el-drawer__body) { padding: 20px; background: var(--ui-canvas); }
:deep(.el-button:focus-visible) { outline: 2px solid var(--ui-gold-400); outline-offset: 3px; }
@media (max-width: 900px) { .source-drawer__context { grid-template-columns: 1fr; } }
@media (prefers-reduced-motion: reduce) { .source-drawer *, .source-drawer *::before, .source-drawer *::after { animation-duration: .01ms !important; animation-iteration-count: 1 !important; transition-duration: .01ms !important; } }
</style>
