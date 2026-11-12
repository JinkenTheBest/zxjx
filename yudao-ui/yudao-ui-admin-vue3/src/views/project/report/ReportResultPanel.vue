<template>
  <ContentWrap class="report-result-card" :body-style="{ padding: '0' }">
    <header class="report-result-heading">
      <div>
        <h2 :title="result?.description || description">{{ result?.reportName || reportName || '报表结果' }} <InventoryWarningRuleHint v-if="normalizedCode === 'warning_list'" /></h2>
      </div>
      <div class="report-result-count"><span>结果总数</span><strong>{{ result?.total ?? 0 }}</strong><small>{{ result?.totalLabel || '条明细' }}</small></div>
    </header>
    <section v-if="errorMessage" class="report-error-state" role="alert">
      <span><Icon icon="ep:warning" :size="25" /></span>
      <div><strong>报表查询失败</strong><p>{{ errorMessage }}</p></div>
      <el-button :loading="loading" plain type="primary" @click="$emit('retry')">重试</el-button>
    </section>
    <el-alert v-if="exportErrorMessage" :closable="false" :title="exportErrorMessage" show-icon type="error" />
    <template v-if="result">
      <template v-if="result.sections?.length">
        <nav v-if="result.sections.length > 1" class="section-tabs" aria-label="查看维度"><el-button v-for="item in result.sections" :key="item.sectionCode" :type="activeSectionCode === item.sectionCode ? 'primary' : 'default'" @click="selectedSection = item.sectionCode">{{ item.title }}</el-button></nav><p v-if="normalizedCode === 'cost_structure'" class="scope-note">仅统计项目支出，不含公司成本。分类与来源是同一笔成本的两个查看方式，请勿重复相加。</p><section v-for="section in visibleSections" :key="section.sectionCode" class="report-section">
          <header><h3>{{ section.title }}</h3><span>{{ section.total }} {{ section.totalUnit }}</span></header>
          <div class="report-table-shell">
            <el-table v-loading="loading" class="report-table" :data="section.rows">
              <el-table-column v-for="column in section.columns" :key="column.fieldCode" :align="column.align || 'left'" :label="column.title" :min-width="column.width || 120" :prop="column.fieldCode" show-overflow-tooltip>
                <template #default="{ row }">{{ formatValue(row, column.fieldCode) }}</template>
              </el-table-column>
            </el-table>
          </div>
        </section>
      </template>
      <div v-else class="report-table-shell">
        <el-table v-loading="loading" class="report-table" :data="result.rows">
          <el-table-column v-for="column in fallbackColumns" :key="column.fieldCode" :align="column.align || 'left'" :fixed="column.fixed" :label="getBusinessReportColumnTitle(reportCode, column.fieldCode, column.title)" :min-width="column.width || 120" :prop="column.fieldCode" show-overflow-tooltip>
            <template #default="{ row }">{{ formatValue(row, column.fieldCode) }}</template>
          </el-table-column>
          <template #empty><div class="report-table-empty"><Icon icon="ep:document-remove" :size="30" /><strong>暂无符合条件的数据</strong><p>可调整筛选、分组或排序规则后重新查询。</p></div></template>
        </el-table>
      </div>
    </template>
    <div v-else-if="!loading && !errorMessage" class="report-table-empty report-table-empty--standalone"><Icon icon="ep:search" :size="30" /><strong>等待查询</strong><p>设置条件后点击“查询报表”查看结果。</p></div>
  </ContentWrap>
  <ReportCharts v-if="result && !errorMessage && !loading" :result="result" />
</template>

<script lang="ts" setup>
import { formatDecimalDisplay } from '@/utils/numberDisplay'
import { formatGroupedDecimalDisplay } from '@/utils/numberDisplay'
import type { ProjectReportQueryRespVO } from '@/api/project/report'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { formatBusinessReportValue, formatCostSource, formatCostType, formatReportItem, getBusinessReportColumnTitle, getVisibleBusinessReportColumns, normalizeDisplayReportCode } from '@/views/project/shared/businessDisplay'
import InventoryWarningRuleHint from '@/views/project/shared/InventoryWarningRuleHint.vue'
import ReportCharts from './ReportCharts.vue'

const props = defineProps<{ result?: ProjectReportQueryRespVO; reportCode: string; reportName?: string; description?: string; loading?: boolean; errorMessage?: string; exportErrorMessage?: string }>()
defineEmits<{ retry: [] }>()

const selectedSection = ref('')
const activeSectionCode = computed(() => props.result?.sections?.some(section => section.sectionCode === selectedSection.value) ? selectedSection.value : props.result?.sections?.find(section => section.columns.some(column => column.fieldCode === 'cost_type'))?.sectionCode || props.result?.sections?.[0]?.sectionCode)
const visibleSections = computed(() => props.result?.sections?.filter(section => section.sectionCode === activeSectionCode.value) || [])
watch(() => props.result, () => { selectedSection.value = '' })
const normalizedCode = computed(() => normalizeDisplayReportCode(props.reportCode))
const fallbackColumns = computed(() => getVisibleBusinessReportColumns(props.reportCode, props.result?.columns ?? []))
const dateFields = new Set(['biz_date', 'receipt_date', 'plan_finish_date', 'period_start', 'period_end'])
const moneyFields = new Set(['amount', 'contract_amount', 'received_amount', 'total_cost_amount', 'profit_amount', 'rework_cost_amount', 'receipt_amount', 'order_amount', 'approved_receipt_amount'])
const percentFields = new Set(['progress_percent', 'task_progress_percent', 'profit_rate', 'rework_rate', 'completion_rate'])

const formatSummary = (value: unknown) => {
  if (value == null || value === '') return '—'
  return formatGroupedDecimalDisplay(value)
}

const formatValue = (row: Record<string, unknown>, field: string) => {
  const value = row[field]
  if (value == null || value === '') return '—'
  if (['cost_structure', 'expense'].includes(normalizedCode.value) && field === 'cost_type') return formatCostType(value)
  if (normalizedCode.value === 'cost_structure' && field === 'source_type') return formatCostSource(value)
  if (dateFields.has(field)) return formatDisplayDate(value, '日期异常')
  if (moneyFields.has(field)) {
    return formatGroupedDecimalDisplay(value)
  }
  if (field === 'profit_rate') return `${formatDecimalDisplay(value, '—', 2)}%`
  if (percentFields.has(field)) return `${formatSummary(value)}%`
  if (field === 'item_name') return formatReportItem(props.reportCode, row.dimension ?? row.itemDimensions, value)
  return formatDecimalDisplay(formatBusinessReportValue(props.reportCode, field, value))
}
</script>

<style scoped lang="scss">
.report-result-card { margin-bottom: 0; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.report-result-heading { display: flex; min-height: 48px; box-sizing: border-box; align-items: center; justify-content: space-between; gap: 16px; padding: 10px 16px; border-bottom: 1px solid var(--ui-border); } .report-result-heading span { color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .12em; } h2, h3 { margin: 0; color: var(--ui-navy-900); } h2 { font-size: 14px; } h3 { font-size: 13px; } p { margin: 5px 0 0; color: var(--ui-text-secondary); font-size: 12px; line-height: 1.6; }
.report-result-count { display: flex; align-items: baseline; gap: 5px; padding-left: 18px; border-left: 1px solid var(--ui-border); } .report-result-count strong { color: var(--ui-navy-900); font-size: 18px; font-variant-numeric: tabular-nums; } .report-result-count small { color: var(--ui-text-secondary); font-size: 11px; }
.report-section + .report-section { border-top: 8px solid var(--ui-canvas); } .report-section > header { display: flex; align-items: center; justify-content: space-between; min-height: 36px; box-sizing: border-box; padding: 8px 16px; border-bottom: 1px solid var(--ui-border); } .report-section > header > span { color: var(--ui-text-secondary); font-size: 12px; }
.report-error-state { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 14px; margin: 18px 22px; padding: 18px; border: 1px solid var(--ui-border); border-left: 4px solid var(--ui-danger); border-radius: var(--ui-radius-md); background: var(--ui-canvas); } :deep(.el-alert) { margin: 18px 22px; width: auto; }
.report-table-shell { min-width: 0; overflow: hidden; } :deep(.report-table .el-table__header th.el-table__cell) { height: 36px; padding: 4px 0; color: var(--ui-navy-800); font-size: 12px; font-weight: 700; } :deep(.report-table .el-table__row td.el-table__cell) { height: 36px; padding: 4px 0; font-size: 12px; }
.report-table-empty { display: flex; min-height: 210px; align-items: center; justify-content: center; flex-direction: column; gap: 7px; padding: 30px; color: var(--ui-blue-600); text-align: center; } .report-table-empty strong { color: var(--ui-text); } .report-table-empty--standalone { min-height: 300px; }
@media (max-width: 860px) { .report-result-heading { align-items: flex-start; flex-direction: column; } .report-result-count { padding-left: 0; border-left: 0; } }
.section-tabs{display:flex;flex-wrap:wrap;gap:8px;padding:18px 16px;border-bottom:1px solid var(--ui-border)}.section-tabs .el-button{margin-left:0}.scope-note{padding:10px 16px;margin:0;background:var(--ui-canvas)}
</style>
