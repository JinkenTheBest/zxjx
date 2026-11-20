<template>
  <el-select
    :model-value="modelValue || undefined"
    :loading="loading"
    placeholder="请选择或检索本项目的外协订单"
    clearable
    filterable
    remote
    :remote-method="search"
    @change="emit('update:modelValue', $event || undefined)"
  >
    <el-option v-for="order in orders" :key="order.id" :label="order.orderNo" :value="String(order.id)" />
    <template #empty>{{ loading ? '加载中' : errorMessage || '没有找到匹配的外协订单' }}</template>
  </el-select>
</template>

<script setup lang="ts">
import {
  ProjectOutsourcingReconciliationApi,
  type ProjectOutsourcingReconciliationOrderOptionVO
} from '@/api/project/outsourcing/reconciliation'
import { createLatestRequest } from '@/views/project/foundation/latestRequest.mjs'

const props = defineProps<{ projectId: string; modelValue?: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string | undefined] }>()
const orders = ref<ProjectOutsourcingReconciliationOrderOptionVO[]>([])
const errorMessage = ref('')
const loading = ref(false)
const runLatest = createLatestRequest()

const search = (keyword = '') => runLatest({
  request: ProjectOutsourcingReconciliationApi.getOrderOptions,
  args: [{ projectId: props.projectId, orderNo: keyword.trim() || undefined, pageNo: 1, pageSize: 20 }],
  onStart: () => {
    loading.value = true
    errorMessage.value = ''
    orders.value = orders.value.filter((order) => String(order.id) === props.modelValue)
  },
  onSuccess: ({ list }) => {
    const selected = orders.value.find((order) => String(order.id) === props.modelValue)
    orders.value = selected && !list.some((order) => String(order.id) === props.modelValue)
      ? [selected, ...list] : list
  },
  onError: () => { errorMessage.value = '外协订单加载失败，请重新打开下拉框' },
  onFinish: () => { loading.value = false }
})
</script>
