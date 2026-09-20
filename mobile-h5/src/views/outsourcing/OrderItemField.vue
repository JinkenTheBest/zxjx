<template>
  <label class="outsourcing-select">
    <span>{{ label || '订单明细' }}</span>
    <select
      :value="modelValue"
      @change="
        $emit('update:modelValue', ($event.target as HTMLSelectElement).value)
      "
    >
      <option value="">请选择明细</option>
      <option
        v-for="(item, index) in items"
        :key="item.id"
        :value="String(item.id)"
      >
        {{ index + 1 }} · {{ item.itemRole === 'INPUT' ? '投入' : '产出' }} ·
        {{ item.materialNameSnapshot || item.materialCodeSnapshot || '物料' }} ·
        {{ formatDisplayNumber(item.plannedQuantity) }}{{ item.unitSnapshot }}
      </option>
    </select>
  </label>
</template>
<script setup lang="ts">
import { formatDisplayNumber } from '@/utils/numberDisplay'

import type { ProjectOutsourcingOrderItemVO } from '@/api/mobileOutsourcing'
defineProps<{
  modelValue?: string
  label?: string
  items: ProjectOutsourcingOrderItemVO[]
}>()
defineEmits<{ 'update:modelValue': [value: string] }>()
</script>
