<template>
  <div>
    <el-select
      :model-value="modelValue == null ? '' : String(modelValue)"
      :disabled="!orderId || loading || Boolean(error)"
      :loading="loading"
      :placeholder="orderId ? '请选择订单物料明细' : '请先选择外协订单'"
      filterable
      clearable
      class="!w-100%"
      @change="emit('update:modelValue', $event == null ? '' : String($event))"
    >
      <el-option v-for="item in items" :key="item.id" :value="String(item.id)" :label="itemLabel(item)" />
    </el-select>
    <div v-if="error" role="alert">
      <span>{{ error }}</span>
      <el-button link type="primary" @click="reload">重新加载</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { ProjectOutsourcingOrderApi, type ProjectOutsourcingOrderItemVO } from '@/api/project/outsourcing/order'

const props = defineProps<{ orderId?: string; modelValue?: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()
const items = ref<ProjectOutsourcingOrderItemVO[]>([])
const loading = ref(false)
const error = ref('')
let generation = 0
const reload = async () => {
  const current = ++generation
  items.value = []
  error.value = ''
  loading.value = Boolean(props.orderId)
  if (!props.orderId) return
  try {
    const order = await ProjectOutsourcingOrderApi.getOrder(String(props.orderId))
    if (current === generation) items.value = order.items ?? []
  } catch {
    if (current === generation) error.value = '订单明细加载失败，请重试'
  } finally {
    if (current === generation) loading.value = false
  }
}
const itemLabel = (item: ProjectOutsourcingOrderItemVO) =>
  [item.materialNameSnapshot || '物料名称不可用', item.materialCodeSnapshot, item.specModelSnapshot,
    item.itemRole === 'INPUT' ? '投入' : '产出'].filter(Boolean).join(' · ')
watch(() => props.orderId, reload, { immediate: true })
onBeforeUnmount(() => ++generation)
</script>
