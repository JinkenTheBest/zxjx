<script setup lang="ts">
import { computed } from 'vue'
import type { ReportResult } from '@/api/report'
import { formatNumber, formatDate } from '@/domain/businessDisplay'
import { normalizeReportCode } from '@/domain/reportCatalog'
const props = defineProps<{ result: ReportResult }>()
const definitions: Record<string, { dimension: string; label: string; value: string; title: string }> = {
  'cost-structure': { dimension: '成本类型', label: 'cost_type', value: 'amount', title: '成本类型金额' },
  'receipt-trend': { dimension: '日期', label: 'receipt_date', value: 'receipt_amount', title: '回款金额趋势' },
  'profit-rank': { dimension: '项目', label: 'project_name', value: 'profit_amount', title: '项目利润对比' }
}
const definition = computed(() => definitions[normalizeReportCode(props.result.reportCode)])
const labels: Record<string, string> = { labor: '人工', material: '材料', rework: '返工', outsourcing: '外协', freight: '运费', manufacturing: '制造费用', social_insurance: '五险一金', expense: '费用' }
const points = computed(() => {
  const item = definition.value
  if (!item) return []
  const section = props.result.sections?.find(section => section.columns.some(column => column.fieldCode === item.label) && section.columns.some(column => column.fieldCode === item.value) && section.rows.length && section.rows.every(row => row.dimension === item.dimension))
  if (!section) return []
  const values = section.rows.map(row => {
    const raw = row[item.value], rawLabel = row[item.label]
    const label = item.label === 'receipt_date' ? formatDate(rawLabel) : item.label === 'cost_type' ? labels[String(rawLabel).toLowerCase()] || String(rawLabel || '') : String(rawLabel || '')
    return { label, raw, value: Number(raw) }
  })
  if (values.some(value => !value.label || value.label === '—' || value.raw == null || String(value.raw).trim() === '' || !['string','number'].includes(typeof value.raw) || !Number.isFinite(value.value))) return []
  if (item.label === 'receipt_date') values.sort((a,b) => a.label.localeCompare(b.label))
  return values
})
const minimum = computed(() => Math.min(0,...points.value.map(item => item.value)))
const maximum = computed(() => Math.max(0,...points.value.map(item => item.value)))
const range = computed(() => maximum.value - minimum.value)
const zero = computed(() => range.value ? -minimum.value / range.value * 100 : 0)
const pointStyle = (value: number) => ({ left: `${range.value ? (Math.min(0,value) - minimum.value) / range.value * 100 : 0}%`, width: `${range.value ? Math.abs(value) / range.value * 100 : 0}%` })
</script>
<template>
  <view v-if="definition" class="report-chart"><view class="chart-heading"><text>{{ definition.title }}</text><text>金额 · 元</text></view>
    <template v-if="points.length"><view class="chart-axis"><text>{{ minimum }}</text><text>{{ maximum }}</text></view><view v-for="(point,index) in points" :key="index" :data-point="point.label" class="chart-row"><view class="chart-label"><text>{{ point.label }}</text><text>{{ formatNumber(point.raw) }}</text></view><view class="chart-track"><view class="chart-zero" :style="{left:zero+'%'}" /><view class="chart-bar" :class="{'chart-bar--negative':point.value<0}" :data-negative="point.value<0" :style="pointStyle(point.value)" /></view></view></template>
    <text v-else class="chart-empty">图表数据不足，请查看上方明细或调整查询条件</text>
  </view>
</template>
<style scoped>
.report-chart{margin:30rpx 0;padding:28rpx;border-radius:22rpx;background:#fff}.chart-heading{display:flex;justify-content:space-between;align-items:baseline;gap:20rpx;font-size:29rpx;font-weight:600}.chart-heading>text+text{font-size:22rpx;font-weight:400;color:var(--zx-color-muted)}.chart-axis{display:flex;justify-content:space-between;margin:26rpx 0 8rpx;color:var(--zx-color-muted);font-size:21rpx}.chart-row{margin:24rpx 0}.chart-label{display:flex;justify-content:space-between;gap:20rpx;font-size:24rpx;line-height:1.5}.chart-label>text{min-width:0;overflow-wrap:anywhere}.chart-label>text+text{flex-shrink:0;font-variant-numeric:tabular-nums}.chart-track{position:relative;height:22rpx;margin-top:12rpx;background:#f1f3ee;border-radius:5rpx}.chart-bar{position:absolute;top:0;height:100%;border-radius:5rpx;background:var(--zx-color-primary);transition:width .2s ease}.chart-bar--negative{background:#ba725c}.chart-zero{position:absolute;top:-4rpx;width:1px;height:30rpx;background:#99a8a0}.chart-empty{display:block;margin-top:26rpx;color:var(--zx-color-muted);font-size:25rpx;line-height:1.6}@media(prefers-reduced-motion:reduce){.chart-bar{transition:none}}
</style>
