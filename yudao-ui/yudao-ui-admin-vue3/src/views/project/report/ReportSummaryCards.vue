<template>
  <section v-if="loading || cards?.length" class="report-summary" aria-label="报表摘要" :aria-busy="loading">
    <template v-if="loading">
      <article v-for="index in 4" :key="index" class="report-summary__loading"><el-skeleton :rows="1" /></article>
    </template>
    <article v-for="(card, index) in loading ? [] : cards" :key="card.title" :class="{ 'is-gold': index % 3 === 0 }">
      <span class="report-summary__icon"><Icon :icon="card.unit === '%' ? 'ep:trend-charts' : card.unit === '元' ? 'ep:wallet' : 'ep:data-analysis'" :size="25" /></span>
      <div>
        <p>{{ card.title }}</p>
        <strong>{{ formatValue(card.value, card.title, card.unit) }}</strong><small>{{ card.unit }}</small>
      </div>
    </article>
  </section>
</template>

<script setup lang="ts">
import { formatDecimalDisplay, formatGroupedDecimalDisplay } from '@/utils/numberDisplay'
import { normalizeDisplayReportCode } from '@/views/project/shared/businessDisplay'
const props = defineProps<{ cards?: Array<{ title: string; value: unknown; unit?: string }>; loading?: boolean; reportCode?: string }>()

const formatValue = (value: unknown, title: string, unit?: string) => {
  if (value == null || value === '') return '—'
  if (normalizeDisplayReportCode(props.reportCode || '') === 'profit_rank' && title === '平均利润率' && unit === '%') return formatDecimalDisplay(value, '—', 2)
  return formatGroupedDecimalDisplay(value)
}
</script>

<style scoped lang="scss">
.report-summary { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 160px), 1fr)); gap: 10px; }
article { display: flex; min-width: 0; min-height: 94px; align-items: center; gap: 10px; padding: 14px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.report-summary__icon { display: flex; flex-shrink: 0; color: var(--ui-blue-600); }
.is-gold .report-summary__icon { color: var(--ui-gold-600); }
article > div { min-width: 0; }
p { margin: 0 0 8px; color: var(--ui-navy-800); font-size: 12px; }
strong { color: var(--ui-navy-950); font-size: 19px; font-weight: 700; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
small { margin-left: 4px; color: var(--ui-text-secondary); font-size: 11px; white-space: nowrap; }
@media (max-width: 640px) { article { min-height: 80px; padding: 12px; } }
</style>
