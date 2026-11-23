<template>
  <dl class="tax-detail-amounts">
    <div><dt>含税</dt><dd :title="rawValue(gross)">{{ formatTaxMoney(gross) }}</dd></div>
    <div><dt>去税</dt><dd :title="rawValue(net)">{{ formatTaxMoney(net) }}</dd></div>
    <div v-if="showTaxRate"><dt>税率</dt><dd>{{ taxRate == null ? '—' : `${formatTaxMoney(taxRate)}%` }}</dd></div>
  </dl>
</template>

<script setup lang="ts">
import { formatTaxMoney, type TaxMoneyValue } from './taxMoney'

defineProps<{ gross: TaxMoneyValue; net: TaxMoneyValue; taxRate?: TaxMoneyValue; showTaxRate?: boolean }>()

const rawValue = (value: TaxMoneyValue) => value == null ? undefined : String(value)
</script>

<style scoped>
.tax-detail-amounts { display: grid; gap: 3px; margin: 0; font-variant-numeric: tabular-nums; }
.tax-detail-amounts div { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: 8px; }
.tax-detail-amounts dt { color: var(--ui-text-secondary); }
.tax-detail-amounts dd { margin: 0; overflow-wrap: anywhere; text-align: right; }
</style>
