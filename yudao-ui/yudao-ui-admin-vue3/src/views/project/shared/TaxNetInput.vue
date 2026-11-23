<template>
  <el-input class="tax-net-input" :model-value="result" :title="result" :aria-label="label || '税后金额'" readonly />
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { calculateNetAmount, type TaxMoneyValue } from './taxMoney'

const props = defineProps<{ amount: TaxMoneyValue; taxRate: TaxMoneyValue; label?: string }>()
const result = computed(() => calculateNetAmount(props.amount, props.taxRate) ?? '—')
</script>

<style scoped>
.tax-net-input :deep(.el-input__wrapper) { background: var(--el-disabled-bg-color); }
</style>
