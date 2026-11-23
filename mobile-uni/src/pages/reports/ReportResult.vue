<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { ReportColumn, ReportResult } from '@/api/report'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { businessStatusLabel } from '@/domain/businessLabels'
import { displayProfitRate } from '../dashboard/dashboardPresentation'
import { normalizeReportCode } from '@/domain/reportCatalog'
import { formatTaxTotal } from '@/domain/taxAmount'
const props = defineProps<{ result: ReportResult }>()
const columns = (items: ReportColumn[]) => items.filter(item => item.fieldCode !== 'work_hours')
const sections = computed(() => props.result.sections?.length ? props.result.sections : [{ sectionCode: 'result', title: '', columns: props.result.columns, rows: props.result.rows, total: props.result.total, totalUnit: props.result.totalLabel || '条' }])
const selectedSection = ref('')
const activeSection = computed(() => sections.value.some(item => item.sectionCode === selectedSection.value) ? selectedSection.value : sections.value.find(section => section.columns.some(column => column.fieldCode === 'cost_type'))?.sectionCode || sections.value[0]?.sectionCode)
const visibleSections = computed(() => sections.value.filter(item => item.sectionCode === activeSection.value))
watch(() => props.result, () => { selectedSection.value = '' })
const title = computed(() => normalizeReportCode(props.result.reportCode) === 'work-hours' ? '报工统计' : props.result.reportName)
const cards = computed(() => (props.result.summaryCards || []).filter(card => !['工时', '工时合计', '总工时', '累计工时', '投入工时'].includes(card.title)))
const costNames: Record<string, string> = { material: '材料', labor: '人工', rework: '返工', outsourcing: '外协', freight: '运费', manufacturing: '制造费用', social_insurance: '五险一金', expense: '费用', purchase: '采购', service: '服务', loss: '损耗', adjustment: '调整', other: '其他', outsourcing_service: '外协服务费', outsourcing_adjustment: '外协调整', outsourcing_loss: '外协损耗' }
const sourceNames: Record<string, string> = { project_purchase_inbound: '采购入库', project_purchase_inbound_reverse: '采购入库冲销', cost_apply: '费用申请', material_requisition: '领料申请', rework_record: '返工记录', repair_labor: '维修普通工费', freight_allocation: '运费分配', rework_labor: '返工工费', work_report: '报工', outsourcing_reconciliation: '外协对账', outsourcing_reconciliation_reverse: '外协对账冲销', monthly_manufacturing_allocation: '制造费用分摊', monthly_social_insurance_allocation: '五险一金分摊', process_initial_labor: '工序初始工费', process_dispatch_labor: '工序追加工费' }
const costLabel = (value: unknown) => costNames[String(value).toLowerCase()] || String(value)
const sourceLabel = (value: unknown) => sourceNames[String(value).toLowerCase()] || '未知来源'
const itemLabel = (value: unknown, dimension: unknown): string => {
  if (Array.isArray(dimension)) {
    const dimensions = [...new Set(dimension.filter(item => typeof item === 'string' && item))]
    return dimensions.length > 1 ? dimensions.map(item => `${itemLabel(value,item)}（${item}）`).join(' / ') : itemLabel(value,dimensions[0])
  }
  const code = normalizeReportCode(props.result.reportCode)
  if (code === 'cost-structure' && dimension === '来源类型') return sourceLabel(value)
  if (code === 'cost-structure' && dimension === '成本类型' || code === 'expense' && (dimension === '费用类型' || !dimension)) return costLabel(value)
  return String(value)
}
const formatValue = (row: Record<string, unknown>, field: string): string => {
  const value = row[field]
  if (value == null || value === '') return '—'
  if (['biz_date', 'plan_finish_date', 'period_start', 'period_end'].includes(field)) return formatDate(value)
  if (['status', 'latest_status'].includes(field)) return businessStatusLabel(String(value))
  if (field === 'cost_type') return costLabel(value)
  if (field === 'source_type') return sourceLabel(value)
  if (field === 'item_name') return itemLabel(value,row.dimension ?? row.itemDimensions)
  if (field === 'warning_level') return ({ high: '高', medium: '中', low: '低' } as Record<string, string>)[String(value).toLowerCase()] || String(value)
  if (field === 'profit_rate') return displayProfitRate(value as string | number)
  if (['amount', 'contract_amount', 'total_cost_amount', 'profit_amount'].includes(field)
    || field === 'metric_value' && row.metric_unit === '元') return formatTaxTotal(value)
  if (['progress_percent', 'task_progress_percent', 'rework_rate', 'completion_rate'].includes(field)) return `${formatNumber(value)}%`
  return formatNumber(value)
}
</script>
<template>
  <view class="report-results">
    <view v-if="cards.length" class="summary-list"><view v-for="(card,index) in cards" :key="index"><text>{{ card.title }}</text><text>{{ card.unit === '元' ? formatTaxTotal(card.value) : formatNumber(card.value) }}<text class="summary-unit"> {{ card.unit }}</text></text></view></view>
    <view class="result-heading"><text>{{ title }}</text><text>{{ result.total }} {{ result.totalLabel || '条明细' }}</text></view>
    <text v-if="result.description" class="result-description">{{ result.description }}</text>
    <view v-if="sections.length > 1" class="section-tabs"><button v-for="item in sections" :key="item.sectionCode" :class="{ selected: activeSection === item.sectionCode }" @click="selectedSection = item.sectionCode">{{ item.title }}</button></view><view v-for="section in visibleSections" :key="section.sectionCode" class="report-section">
      <view v-if="section.title" class="section-heading"><text>{{ section.title }}</text><text>{{ section.total }} {{ section.totalUnit }}</text></view>
      <scroll-view scroll-x class="table-scroll"><view class="report-table"><view class="table-row table-header"><text v-for="column in columns(section.columns)" :key="column.fieldCode" :style="{minWidth: Math.max(120,column.width || 120)+'px', textAlign: column.align || 'left'}">{{ column.title }}</text></view><view v-for="(row,index) in section.rows" :key="index" class="table-row"><text v-for="column in columns(section.columns)" :key="column.fieldCode" selectable :style="{minWidth: Math.max(120,column.width || 120)+'px', textAlign: column.align || 'left'}">{{ formatValue(row,column.fieldCode) }}</text></view></view></scroll-view>
      <view v-if="!section.rows.length" class="empty">暂无符合条件的数据，可调整条件后重新查询</view>
    </view>
  </view>
</template>
<style scoped>
.result-description{display:block;margin:0 4rpx 22rpx;font-size:24rpx;color:var(--zx-color-muted);line-height:1.65;overflow-wrap:anywhere}
.report-results{margin:30rpx 0}.summary-list{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:0 28rpx;margin-bottom:28rpx;padding:6rpx 28rpx;background:#fff;border-radius:22rpx}.summary-list>view{min-width:0;padding:24rpx 0;border-bottom:1rpx solid var(--zx-color-border)}.summary-list>view>text{display:block;font-size:24rpx;color:var(--zx-color-muted)}.summary-list>view>text+text{margin-top:10rpx;font-size:34rpx;font-weight:600;color:var(--zx-color-title);overflow-wrap:anywhere;font-variant-numeric:tabular-nums}.summary-unit{font-size:22rpx;font-weight:400}.result-heading,.section-heading{display:flex;justify-content:space-between;align-items:baseline;gap:20rpx;line-height:1.6}.result-heading{padding:0 4rpx 20rpx;font-size:32rpx;font-weight:600}.result-heading>text+text,.section-heading>text+text{font-size:23rpx;color:var(--zx-color-muted);font-weight:400}.report-section{margin-bottom:26rpx;padding:12rpx 0;background:#fff;border-radius:20rpx;overflow:hidden}.section-heading{padding:10rpx 26rpx 18rpx;font-size:28rpx}.table-scroll{width:100%;white-space:nowrap}.report-table{display:inline-block;min-width:100%;vertical-align:top}.table-row{display:flex;border-bottom:1rpx solid var(--zx-color-border)}.table-row:last-child{border-bottom:0}.table-row>text{box-sizing:border-box;flex:1 0 0;padding:22rpx 26rpx;font-size:25rpx;white-space:normal;overflow-wrap:anywhere;font-variant-numeric:tabular-nums}.table-header{background:#edf1eb;color:var(--zx-color-muted);font-weight:500}.empty{padding:40rpx 26rpx;color:var(--zx-color-muted);font-size:25rpx;text-align:center}
.section-tabs{display:flex;flex-wrap:wrap;gap:12rpx;margin:24rpx 0}.section-tabs button{margin:0;padding:0 22rpx;border-radius:12rpx;background:#fff;color:var(--zx-color-primary-dark);font-size:24rpx;line-height:70rpx;border:1rpx solid var(--zx-color-border)}.section-tabs button.selected{background:var(--zx-color-primary);color:#fff}.result-description{display:block;padding:20rpx 0;color:var(--zx-color-muted);font-size:24rpx;line-height:1.7}
</style>
