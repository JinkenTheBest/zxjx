<template>
  <figure class="snapshot-chart" :aria-label="title">
    <figcaption>{{ title }}<small>本次快照</small></figcaption>
    <div v-if="sectionKey === 'expense-anomaly' && expenseAmount !== undefined" class="snapshot-chart__numbers">
      <div><small>已记录费用</small><strong>{{ formatNumber(expenseAmount) }}<em>元</em></strong></div>
      <div><small>费用申请</small><strong>{{ expenseCount === undefined ? '—' : formatNumber(expenseCount) }}<em>笔</em></strong></div>
      <p>金额不代表异常金额，风险需结合合同金额及规则判断。</p>
    </div>
    <div v-else-if="rows.length" :class="['snapshot-chart__body', { 'snapshot-chart__body--cost': sectionKey === 'cost-risk' }]">
      <div v-if="sectionKey === 'cost-risk' && total > 0 && rows.length === 3 && rows.every(row => row.value >= 0)" class="snapshot-chart__donut" :style="{ background: donutBackground }" role="img" :aria-label="'非人工成本合计 ' + formatNumber(total) + ' 元'"><div><small>非人工成本</small><strong>{{ formatNumber(total) }}</strong><small>元</small></div></div>
      <div class="snapshot-chart__bars">
        <div v-for="row in rows" :key="row.label" class="snapshot-chart__row">
          <div><span><i :style="{ background: row.color }"></i>{{ row.label }}</span><strong>{{ formatNumber(row.value) }}{{ unit }}</strong></div>
          <div class="snapshot-chart__track"><span :style="{ width: (max > 0 ? Math.abs(row.value) / max * 100 : 0) + '%', background: row.color }"></span></div>
        </div>
      </div>
    </div>
    <div v-else class="snapshot-chart__empty"><Icon icon="ep:data-analysis" /><span>{{ status === 'success' ? '本次没有可绘制的数值指标' : '本次未取得可绘图数据' }}</span><small>不使用示例数据代替真实结果</small></div>
  </figure>
</template>

<script setup lang="ts">
import { formatGroupedDecimalDisplay } from '@/utils/numberDisplay'
import { computed } from 'vue'
import type { ProjectAiDashboardSectionKey } from '@/api/project/ai/dashboard'

const props = defineProps<{
  sectionKey: ProjectAiDashboardSectionKey
  metrics?: Array<{ label: string; value: string | number }>
  findings?: Array<{ level?: string }>
  status?: string
}>()
const metric = (key: string) => {
  const item = props.metrics?.find((entry) => entry.label.split(' · ').pop() === key)
  if (item == null || item.value == null || String(item.value).trim() === '') return undefined
  const value = Number(item.value)
  return Number.isFinite(value) ? value : undefined
}
const titles = { 'project-summary': '项目经营概况', 'cost-risk': '实际成本构成', 'inventory-warning': '库存预警分布', 'expense-anomaly': '费用与申请概况', 'management-advice': '建议关注程度' }
const title = computed(() => titles[props.sectionKey])
const unit = computed(() => props.sectionKey === 'cost-risk' ? ' 元' : '')
const definitions: Record<string, Array<[string, string, string]>> = {
  'project-summary': [['visibleProjectCount', '项目总数', '#3076e8'], ['inProgressProjectCount', '进行中', '#37a583'], ['completedProjectCount', '已完成', '#79b7a6'], ['overdueProjectCount', '已逾期', '#e8a244']],
  'cost-risk': [['materialAmount', '材料成本', '#249fbc'], ['expenseAmount', '费用成本', '#56ad91'], ['otherAmount', '其他成本', '#a7b7da']],
  'inventory-warning': [['highWarningCount', '低于安全库存', '#eb8254'], ['mediumWarningCount', '接近安全库存', '#edb455'], ['incompleteMaterialCount', '数据待补充', '#a7b7da']]
}
const rows = computed(() => {
  if (props.sectionKey === 'management-advice') {
    if (!props.findings?.length) return []
    const priorities = [['high', '优先关注', '#e7a048'], ['medium', '持续跟进', '#9478cf'], ['low', '日常关注', '#52aab5']]
    const values = priorities.map(([key, label, color]) => ({ label, color, value: props.findings!.filter((item) => item.level === key).length }))
    const unknown = props.findings.filter(item => !priorities.some(([key]) => key === item.level)).length
    if (unknown > 0) values.push({ label: '关注程度未识别', color: '#91a0b7', value: unknown })
    return values
  }
  return (definitions[props.sectionKey] || []).flatMap(([key, label, color]) => {
    const value = metric(key)
    return value === undefined ? [] : [{ label, value, color }]
  })
})
const max = computed(() => Math.max(0, ...rows.value.map((row) => Math.abs(row.value))))
const total = computed(() => rows.value.reduce((sum, row) => sum + row.value, 0))
const donutBackground = computed(() => {
  let offset = 0
  return 'conic-gradient(' + rows.value.map((row) => {
    const start = offset
    offset += row.value / total.value * 100
    return `${row.color} ${start}% ${offset}%`
  }).join(', ') + ')'
})
const expenseAmount = computed(() => metric('expenseAmount'))
const expenseCount = computed(() => metric('expenseApplicationCount'))
const formatNumber = (value: number) => formatGroupedDecimalDisplay(value)
</script>

<style scoped>
.snapshot-chart { margin: 0; min-width: 0; padding: 15px 18px; border: 1px solid #edf0f5; border-radius: 12px; background: #fff; color: #132f58; }
figcaption { display: flex; justify-content: space-between; gap: 10px; margin-bottom: 18px; font-size: 13px; font-weight: 700; }
figcaption small { color: #7b879d; font-size: 10px; font-weight: 400; white-space: nowrap; }
.snapshot-chart__body--cost { display: flex; align-items: center; gap: 20px; }
.snapshot-chart__bars { flex: 1; min-width: 0; display: grid; gap: 12px; }
.snapshot-chart__row > div:first-child { display: flex; justify-content: space-between; gap: 10px; margin-bottom: 5px; font-size: 11px; }
.snapshot-chart__row i { display: inline-block; width: 6px; height: 6px; border-radius: 2px; margin-right: 6px; }
.snapshot-chart__row strong { font-variant-numeric: tabular-nums; }
.snapshot-chart__track { height: 6px; border-radius: 3px; overflow: hidden; background: #f0f3f8; }
.snapshot-chart__track span { display: block; height: 100%; border-radius: inherit; }
.snapshot-chart__donut { width: 112px; height: 112px; flex-shrink: 0; border-radius: 50%; display: grid; place-items: center; }
.snapshot-chart__donut > div { display: grid; align-content: center; text-align: center; width: 80px; height: 80px; border-radius: 50%; background: #fff; }
.snapshot-chart__donut small { font-size: 9px; color: #6c7d95; }
.snapshot-chart__donut strong { font-size: 15px; overflow-wrap: anywhere; }
.snapshot-chart__numbers { display: grid; grid-template-columns: 1.4fr 1fr; gap: 16px; }
.snapshot-chart__numbers small { display: block; color: #647794; font-size: 11px; }
.snapshot-chart__numbers strong { display: block; margin-top: 12px; color: #8260c6; font-size: 26px; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.snapshot-chart__numbers em { margin-left: 5px; font-size: 11px; font-style: normal; }
.snapshot-chart__numbers p { grid-column: 1/-1; margin: 0; color: #768299; font-size: 10px; line-height: 1.6; }
.snapshot-chart__empty { min-height: 102px; display: grid; align-content: center; justify-items: center; gap: 9px; font-size: 12px; color: #7385a0; }
.snapshot-chart__empty small { font-size: 10px; color: #8896aa; }
@media(max-width: 1200px) { .snapshot-chart__donut { width: 92px; height: 92px; } .snapshot-chart__donut > div { width: 64px; height: 64px; } .snapshot-chart__body--cost { gap: 12px; } }
</style>
