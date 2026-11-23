<template>
  <div class="tax-rate-input">
    <el-input
      :model-value="modelValue"
      :disabled="locked || disabled"
      :aria-invalid="Boolean(error)"
      aria-label="税率"
      inputmode="decimal"
      placeholder="0"
      @update:model-value="$emit('update:modelValue', $event)"
    >
      <template #suffix>%</template>
    </el-input>
    <div v-if="error" class="tax-rate-input__error" role="alert">{{ error }}</div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { taxRateError } from './taxMoney'

const props = defineProps<{ modelValue: string; locked?: boolean; disabled?: boolean }>()
defineEmits<{ 'update:modelValue': [value: string] }>()
const error = computed(() => taxRateError(props.modelValue))
</script>

<style scoped>
.tax-rate-input { width: 100%; min-width: 0; }
.tax-rate-input__error {
  color: var(--el-color-danger);
  font-size: 12px;
  line-height: 1.4;
  padding-top: 4px;
  overflow-wrap: anywhere;
}
</style>
