<template>
  <el-select
    :model-value="modelValue == null ? undefined : String(modelValue)"
    clearable
    filterable
    remote
    :disabled="disabled"
    :loading="loading"
    :placeholder="placeholder"
    :remote-method="search"
    @change="emit('update:modelValue', $event == null || $event === '' ? undefined : String($event))"
    @visible-change="handleVisibleChange"
  >
    <el-option v-for="option in options" :key="option.id" :label="optionLabel(option)" :value="String(option.id)" :disabled="isUnavailable(option)" />
  </el-select>
</template>

<script lang="ts" setup>
import { ProjectOutsourcingOrderApi, type ProjectOutsourcingOrderVO } from '@/api/project/outsourcing/order'

const props = withDefaults(defineProps<{ modelValue?: string; disabled?: boolean; placeholder?: string; disableReconciled?: boolean; writableOnly?: boolean }>(), {
  disabled: false,
  placeholder: '请选择或检索外协订单'
})
const emit = defineEmits<{ 'update:modelValue': [value: string | undefined] }>()
const loading = ref(false)
const options = ref<ProjectOutsourcingOrderVO[]>([])
const isUnavailable = (option: ProjectOutsourcingOrderVO) =>
  (props.writableOnly && option.virtualFlow !== true) || (props.disableReconciled && option.status === 'RECONCILED')
const optionLabel = (option: ProjectOutsourcingOrderVO) =>
  props.writableOnly && option.virtualFlow !== true ? `${option.orderNo}（历史只读）`
    : props.disableReconciled && option.status === 'RECONCILED' ? `${option.orderNo}（已对账）` : option.orderNo
const mergeOption = (option: ProjectOutsourcingOrderVO) => {
  const index = options.value.findIndex((item) => String(item.id) === String(option.id))
  if (index === -1) options.value.unshift(option)
  else options.value[index] = option
}
const search = async (keyword = '') => {
  loading.value = true
  try {
    const page = await ProjectOutsourcingOrderApi.getOrderPage({ pageNo: 1, pageSize: 20, orderNo: keyword.trim() || undefined })
    options.value = page.list
  } finally {
    loading.value = false
  }
}
const handleVisibleChange = (visible: boolean) => { if (visible && (props.disableReconciled || !options.value.length)) void search() }
watch(() => props.modelValue, async (id) => {
  if (!id || options.value.some((item) => String(item.id) === String(id))) return
  try { mergeOption(await ProjectOutsourcingOrderApi.getOrder(id)) } catch (error) { console.error('[ProjectOutsourcingOrderSelect] failed to load selected option', error) }
}, { immediate: true })
</script>
