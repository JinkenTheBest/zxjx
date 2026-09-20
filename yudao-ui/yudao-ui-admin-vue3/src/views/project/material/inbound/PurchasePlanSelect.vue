<template>
  <el-select :model-value="modelValue" :disabled="disabled" :loading="loading" filterable remote clearable fit-input-width :remote-method="search" placeholder="请选择已通过的采购计划" @update:model-value="emit('update:modelValue', String($event || ''))" @visible-change="visible => visible && search()">
    <el-option v-for="item in options" :key="item.id" :value="String(item.id)" :label="item.planNo" />
    <template #footer>
      <el-button v-if="error" link type="danger" @click="search(keyword)">{{ error }}，点击重试</el-button>
      <el-button v-else-if="hasMore" link type="primary" :loading="loading" @click="loadMore">加载更多</el-button>
    </template>
  </el-select>
</template>
<script setup lang="ts">
import { ProjectPlanApprovalApi, type ProjectPlanApprovalVO } from '@/api/project/planApproval'
const props = defineProps<{ modelValue: string; disabled?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()
const options = ref<ProjectPlanApprovalVO[]>([])
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const page = ref(1)
const hasMore = ref(false)
let sequence = 0
const search = async (value = '', append = false) => {
  const current = ++sequence
  const targetPage = append ? page.value + 1 : 1
  keyword.value = value
  if (!append) page.value = 1
  loading.value = true
  error.value = ''
  try {
    const pages = await Promise.all(['purchase', '采购'].map(planType => ProjectPlanApprovalApi.getPlanPage({ pageNo: targetPage, pageSize: 20, status: 'approved', planType, planNo: value || undefined })))
    if (current !== sequence) return
    const existing = append ? options.value : options.value.filter(item => String(item.id) === props.modelValue)
    options.value = [...new Map([...existing, ...pages.flatMap(result => result.list)].map(item => [String(item.id), item])).values()]
    page.value = targetPage
    hasMore.value = pages.some(result => result.total > targetPage * 20)
  } catch { if (current === sequence) error.value = '采购计划加载失败' }
  finally { if (current === sequence) loading.value = false }
}
const loadMore = () => { if (!loading.value) void search(keyword.value, true) }
watch(() => props.modelValue, async id => {
  if (!id || options.value.some(item => String(item.id) === id)) return
  try {
    const item = await ProjectPlanApprovalApi.getPlan(id)
    if (props.modelValue !== id) return
    if (item.status !== 'approved' || !['purchase', '采购'].includes(item.planType)) throw new Error('采购计划不可选')
    options.value = [...options.value, item]
  } catch { if (props.modelValue === id) error.value = '已选采购计划加载失败' }
}, { immediate: true })
</script>
