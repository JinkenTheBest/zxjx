<template>
  <section class="project-expenses">
    <header><Icon icon="ep:coin" /><h3>支出明细</h3></header>
    <p class="project-expenses__hint">按已入账成本展示，包含冲销记录；报工单独统计工时，尚未计价的人工金额显示“—”。</p>
    <div class="project-expenses__summary">
      <div><span>项目总成本</span><strong>{{ formatDecimalDisplay(totalCostAmount, '—') }}</strong><small>元</small></div>
      <div><span>累计工时</span><strong>{{ formatDecimalDisplay(totalWorkHours, '—') }}</strong><small>小时</small></div>
    </div>
    <p v-if="!canQuery" class="project-expenses__hint">当前账号没有成本台账查看权限。</p>
    <template v-else>
      <div v-if="errorMessage" class="project-expenses__error" role="alert">
        <span>{{ errorMessage }}</span>
        <el-button :loading="loading" link type="primary" @click="load">重试</el-button>
      </div>
      <el-table v-loading="loading" :data="list" row-key="id" :empty-text="errorMessage ? '明细加载失败' : '暂无已入账成本'">
        <el-table-column label="发生日期" width="112">
          <template #default="{ row }">{{ formatDisplayDate(row.occurDate, row.occurDate == null || row.occurDate === '' ? '—' : '日期异常') }}</template>
        </el-table-column>
        <el-table-column label="费用类型" min-width="110">
          <template #default="{ row }">{{ formatCostType(row.costType) }}</template>
        </el-table-column>
        <el-table-column label="业务来源" min-width="170">
          <template #default="{ row }">
            <div>{{ formatCostSource(row.sourceType) }}</div>
            <div class="project-expenses__source">{{ formatBusinessName(row.sourceNo || row.sourceDescription, row.sourceId) }}</div>
            <div v-if="row.sourceNo && row.sourceDescription && row.sourceNo !== row.sourceDescription" class="project-expenses__source">{{ row.sourceDescription }}</div>
          </template>
        </el-table-column>
        <el-table-column label="金额（元）" align="right" min-width="120">
          <template #default="{ row }">{{ row.sourceType === 'work_report' && row.costType === 'labor' ? '—' : formatDecimalDisplay(row.amount, '—') }}</template>
        </el-table-column>
        <el-table-column label="工时（小时）" align="right" min-width="115">
          <template #default="{ row }">{{ row.sourceType === 'work_report' && row.costType === 'labor' && row.workHours != null && row.workHours !== '' ? formatDecimalDisplay(row.workHours) : '—' }}</template>
        </el-table-column>
      </el-table>
      <Pagination v-if="total > 0" v-model:page="pageNo" v-model:limit="pageSize" :total="total" @pagination="load" />
    </template>
  </section>
</template>

<script setup lang="ts">
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ProjectCostLedgerApi, type ProjectCostLedgerVO } from '@/api/project/costLedger'
import { checkPermi } from '@/utils/permission'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { formatBusinessName, formatCostSource, formatCostType } from '@/views/project/shared/businessDisplay'

const props = defineProps<{ projectId: string; totalCostAmount?: string; totalWorkHours?: string }>()
const canQuery = computed(() => checkPermi(['project:cost-ledger:query']))
const list = ref<ProjectCostLedgerVO[]>([])
const total = ref(0)
const pageNo = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const errorMessage = ref('')
let requestId = 0

const load = async () => {
  const currentRequest = ++requestId
  list.value = []
  errorMessage.value = ''
  if (!canQuery.value || !props.projectId) {
    total.value = 0
    loading.value = false
    return
  }
  loading.value = true
  try {
    const data = await ProjectCostLedgerApi.getCostLedgerPage({
      projectId: String(props.projectId), pageNo: pageNo.value, pageSize: pageSize.value
    })
    if (currentRequest !== requestId) return
    list.value = data.list
    total.value = data.total
  } catch {
    if (currentRequest !== requestId) return
    errorMessage.value = '支出明细加载失败，请重试。'
  } finally {
    if (currentRequest === requestId) loading.value = false
  }
}

watch(() => [props.projectId, canQuery.value], () => {
  pageNo.value = 1
  total.value = 0
  void load()
}, { immediate: true, flush: 'sync' })
onBeforeUnmount(() => { requestId += 1 })
</script>

<style scoped>
.project-expenses { min-width: 0; padding: 18px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); }
.project-expenses header { display: flex; align-items: center; gap: 8px; color: var(--ui-blue-600); }
.project-expenses h3 { margin: 0; color: var(--ui-navy-900); font-size: 15px; }
.project-expenses__hint { margin: 10px 0 14px; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
.project-expenses__summary { display: flex; flex-wrap: wrap; gap: 12px 30px; margin-bottom: 16px; padding: 14px; border-radius: var(--ui-radius-md); background: var(--ui-canvas); }
.project-expenses__summary > div { display: flex; align-items: baseline; gap: 8px; }
.project-expenses__summary span, .project-expenses__summary small { color: var(--ui-text-secondary); font-size: 12px; }
.project-expenses__summary strong { color: var(--ui-navy-900); font-size: 20px; font-variant-numeric: tabular-nums; }
.project-expenses__source { color: var(--ui-text-secondary); font-size: 12px; overflow-wrap: anywhere; }
.project-expenses__error { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-bottom: 12px; color: var(--ui-danger); }
</style>
