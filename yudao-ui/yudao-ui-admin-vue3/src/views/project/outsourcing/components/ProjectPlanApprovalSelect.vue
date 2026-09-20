<template>
  <el-select
    :model-value="modelValue"
    :disabled="disabled || !projectId"
    clearable
    fit-input-width
    filterable
    remote
    :loading="loading"
    :placeholder="placeholder"
    :remote-method="search"
    @change="emit('update:modelValue', $event || undefined)"
    @visible-change="handleVisibleChange"
  >
    <el-option v-for="option in options" :key="option.id" :label="optionLabel(option)" :value="option.id">
      <span :title="optionLabel(option)">{{ optionLabel(option) }}</span>
    </el-option>
  </el-select>
</template>

<script lang="ts" setup>
import { ProjectPlanApprovalApi, type ProjectPlanApprovalVO } from '@/api/project/planApproval'

const props = withDefaults(defineProps<{
  modelValue?: string
  projectId?: string
  disabled?: boolean
  placeholder?: string
}>(), {
  disabled: false,
  placeholder: '请先选择项目，再选择已审批的外协计划'
})
const emit = defineEmits<{ 'update:modelValue': [value: string | undefined] }>()
const loading = ref(false)
const options = ref<ProjectPlanApprovalVO[]>([])
const optionLabel = (option: ProjectPlanApprovalVO) => option.planNo
const mergeOption = (option: ProjectPlanApprovalVO) => {
  const index = options.value.findIndex((item) => item.id === option.id)
  if (index === -1) options.value.unshift(option)
  else options.value[index] = option
}
const search = async (keyword = '') => {
  if (!props.projectId) {
    options.value = []
    return
  }
  loading.value = true
  try {
    const page = await ProjectPlanApprovalApi.getPlanPage({
      pageNo: 1,
      pageSize: 20,
      planNo: keyword.trim() || undefined,
      projectId: props.projectId,
      planType: 'outsourcing',
      status: 'approved'
    })
    options.value = page.list
  } finally {
    loading.value = false
  }
}
const handleVisibleChange = (visible: boolean) => { if (visible && !options.value.length) void search() }
watch(() => props.projectId, () => {
  options.value = []
})
watch(() => props.modelValue, async (id) => {
  if (!id || options.value.some((item) => item.id === id)) return
  try { mergeOption(await ProjectPlanApprovalApi.getPlan(id)) } catch (error) { console.error('[ProjectPlanApprovalSelect] failed to load selected option', error) }
}, { immediate: true })
</script>
