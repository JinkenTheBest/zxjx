<template>
  <van-field label="计划类型" required>
    <template #input>
      <select :value="modelValue" aria-label="计划类型" @change="emit('update:modelValue', ($event.target as HTMLSelectElement).value)">
        <option value="">请选择计划类型</option>
        <option v-if="modelValue && !options.some(item => item.value === modelValue)" :value="modelValue">{{ modelValue }}</option>
        <option v-for="item in options" :key="item.value" :value="item.value">{{ item.label }}</option>
      </select>
    </template>
  </van-field>
</template>
<script setup lang="ts">
defineProps<{ modelValue: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()
const options = [{ value: 'expense', label: '费用' }, { value: 'material', label: '领料' }, { value: 'outsourcing', label: '外协' }, { value: 'purchase', label: '采购' }]
</script>
<style scoped>
select { width: 100%; min-height: 32px; border: 0; background: transparent; color: inherit; font: inherit; }
</style>
