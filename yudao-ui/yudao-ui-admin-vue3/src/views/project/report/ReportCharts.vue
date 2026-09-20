<template>
  <section v-if="chart" class="report-chart-card" aria-label="报表图表">
    <header><h3>{{ chart.title }}</h3><span>金额 · 元</span></header>
    <Echart :key="chart.key" :options="chart.options" height="260px" />
  </section>
</template>

<script setup lang="ts">
import { formatGroupedDecimalDisplay } from '@/utils/numberDisplay'
import type { EChartsOption } from 'echarts'
import type { ProjectReportQueryRespVO } from '@/api/project/report'
import { Echart } from '@/components/Echart'
import { formatDisplayDate } from '@/utils/dateDisplay'
import { formatCostType, normalizeDisplayReportCode } from '@/views/project/shared/businessDisplay'

const props = defineProps<{ result: ProjectReportQueryRespVO }>()
const definitions: Record<string, { dimension: string; label: string; value: string; title: string }> = {
  cost_structure: { dimension: '成本类型', label: 'cost_type', value: 'amount', title: '成本类型金额' },
  receipt_trend: { dimension: '日期', label: 'receipt_date', value: 'receipt_amount', title: '回款金额趋势' },
  profit_rank: { dimension: '项目', label: 'project_name', value: 'profit_amount', title: '项目利润对比' }
}
const chart = computed(() => {
  const code = normalizeDisplayReportCode(props.result.reportCode)
  const definition = definitions[code]
  if (!definition) return undefined
  // 分组查询不返回分区；只使用后端明确拆分的同粒度明细，不重算或合并金额。
  const section = props.result.sections?.find(section =>
    section.columns.some(column => column.fieldCode === definition.label)
    && section.columns.some(column => column.fieldCode === definition.value)
    && section.rows.length > 0
    && section.rows.every(row => row.dimension === definition.dimension))
  if (!section) return undefined
  const points = section.rows.map(row => ({
    label: code === 'receipt_trend' ? formatDisplayDate(row[definition.label], '')
      : code === 'cost_structure' ? formatCostType(row[definition.label])
      : String(row.project_name ?? '').trim(),
    rawValue: row[definition.value],
    value: Number(row[definition.value])
  }))
  // 缺数不按零绘制，避免把不完整结果误呈现为完整图表。
  if (points.some(point => !point.label || point.label === '—'
    || point.rawValue == null || String(point.rawValue).trim() === ''
    || !['string', 'number'].includes(typeof point.rawValue) || !Number.isFinite(point.value))) return undefined
  if (code === 'receipt_trend') points.sort((left, right) => left.label.localeCompare(right.label))
  const isRing = code === 'cost_structure' && points.every(point => point.value >= 0) && points.some(point => point.value > 0)
  if (isRing) {
    const options: EChartsOption = {
      color: ['#2878e8', '#5398ed', '#80b4f2', '#adcff7', '#1b55a8', '#7399c7'],
      tooltip: { trigger: 'item', renderMode: 'richText', valueFormatter: value => `${formatGroupedDecimalDisplay(value)} 元` },
      legend: { type: 'scroll', bottom: 10, textStyle: { color: '#627087' } },
      series: [{ name: definition.title, type: 'pie', radius: ['44%', '68%'], center: ['50%', '44%'], label: { show: false }, data: points.map(point => ({ name: point.label, value: point.value })) }]
    }
    return { title: definition.title, key: `${code}-ring`, options }
  }
  const options: EChartsOption = {
    color: ['#2878e8'],
    tooltip: { trigger: 'axis', renderMode: 'richText', valueFormatter: value => `${formatGroupedDecimalDisplay(value)} 元` },
    grid: { left: 18, right: 24, top: 24, bottom: points.length > 10 ? 56 : 24, containLabel: true },
    xAxis: { type: 'category', data: points.map(point => point.label), axisLabel: { color: '#627087', width: 100, overflow: 'truncate' }, axisLine: { lineStyle: { color: '#e4e9f0' } }, axisTick: { show: false } },
    yAxis: { type: 'value', axisLabel: { color: '#627087' }, splitLine: { lineStyle: { color: '#edf1f6' } } },
    dataZoom: points.length > 10 ? [{ type: 'slider', startValue: 0, endValue: 9, height: 16, bottom: 10 }] : [],
    series: code === 'receipt_trend'
      ? [{ name: definition.title, type: 'line', data: points.map(point => point.value) }]
      : [{ name: definition.title, type: 'bar', barMaxWidth: 28, data: points.map(point => point.value), itemStyle: { borderRadius: [3, 3, 0, 0] } }]
  }
  return { title: definition.title, key: `${code}-${points.length}`, options }
})
</script>

<style scoped lang="scss">
.report-chart-card { min-width: 0; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
header { display: flex; min-height: 44px; align-items: center; justify-content: space-between; padding: 0 16px; border-bottom: 1px solid var(--ui-border); }
h3 { margin: 0; color: var(--ui-navy-900); font-size: 14px; }
header span { color: var(--ui-text-secondary); font-size: 11px; }
</style>
