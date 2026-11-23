<template>
  <div class="tax-money-fields">
    <p class="tax-money-fields__hint">{{ TAX_LOCK_HINT }}</p>
    <div class="tax-money-fields__inputs">
      <slot></slot>
      <el-form-item label="税率" label-position="top">
        <TaxRateInput :model-value="taxRate" :locked="locked" :disabled="disabled" @update:model-value="$emit('update:taxRate', $event)" />
      </el-form-item>
      <el-form-item :label="netLabel" label-position="top">
        <TaxNetInput :amount="amount" :tax-rate="taxRate" :label="netLabel" />
      </el-form-item>
    </div>
  </div>
</template>

<script setup lang="ts">
import TaxRateInput from './TaxRateInput.vue'
import TaxNetInput from './TaxNetInput.vue'
import { TAX_LOCK_HINT, type TaxMoneyValue } from './taxMoney'

withDefaults(defineProps<{
  amount: TaxMoneyValue
  taxRate: string
  locked?: boolean
  disabled?: boolean
  netLabel?: string
}>(), { netLabel: '税后金额' })
defineEmits<{ 'update:taxRate': [value: string] }>()
</script>

<style scoped>
.tax-money-fields { min-width: 0; width: 100%; grid-column: 1 / -1; }
.tax-money-fields__hint {
  margin: 0 0 6px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.5;
  overflow-wrap: anywhere;
}
.tax-money-fields__inputs {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 150px), 1fr));
  column-gap: 12px;
  align-items: start;
}
.tax-money-fields__inputs > :deep(.el-form-item) { min-width: 0; }
</style>
