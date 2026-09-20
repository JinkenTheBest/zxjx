<template>
  <el-select
    :model-value="modelValue"
    :loading="loading"
    :remote-method="search"
    :no-data-text="error || '暂无匹配工序任务'"
    placeholder="请选择或检索工序名称"
    clearable
    filterable
    remote
    @change="selectTask"
    @visible-change="openOptions"
  >
    <el-option v-for="task in options" :key="task.id" :value="String(task.id)" :label="taskLabel(task)" />
    <template #footer>
      <div class="process-task-options-footer">
        <span :role="error ? 'alert' : 'status'">{{ error || `已加载 ${rows.length} / ${total} 条匹配工序` }}</span>
        <el-button v-if="error || rows.length < total" link type="primary" :loading="loading" @click="loadMore">
          {{ error ? '重试' : '加载更多' }}
        </el-button>
      </div>
    </template>
  </el-select>
</template>

<script lang="ts" setup>
import { ProjectProcessTaskApi, type ProjectProcessTaskVO } from '@/api/project/processTask'

const props = defineProps<{ modelValue?: string; projectId?: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string | undefined] }>()
const rows = ref<ProjectProcessTaskVO[]>([])
const selectedTask = ref<ProjectProcessTaskVO>()
const total = ref(0)
const pageNo = ref(1)
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const opened = ref(false)
let sequence = 0
const options = computed(() => {
  const selected = selectedTask.value
  return selected && String(selected.id) === props.modelValue && !rows.value.some((row) => String(row.id) === props.modelValue)
    ? [selected, ...rows.value] : rows.value
})
const taskLabel = (task: ProjectProcessTaskVO) =>
  [task.processName || '工序名称不可用', task.processCode, task.projectName, `任务 ${task.id}`].filter(Boolean).join(' · ')
const loadMore = async () => {
  if (loading.value) return
  const current = ++sequence
  loading.value = true
  error.value = ''
  try {
    const page = await ProjectProcessTaskApi.getProcessTaskPage({
      pageNo: pageNo.value, pageSize: 50, projectId: props.projectId,
      processName: keyword.value || undefined
    })
    if (current !== sequence) return
    if (!page.list.length && rows.value.length < page.total) throw new Error('工序分页结果不完整，请重试')
    rows.value = [...rows.value, ...page.list]
    total.value = page.total
    pageNo.value += 1
  } catch (cause) {
    if (current === sequence) error.value = cause instanceof Error ? cause.message : '工序选项加载失败，请重试'
  } finally {
    if (current === sequence) loading.value = false
  }
}
const resetOptions = () => {
  sequence += 1
  rows.value = []
  pageNo.value = 1
  total.value = 0
  loading.value = false
  error.value = ''
}
const search = (value: string) => {
  keyword.value = value.trim()
  resetOptions()
  void loadMore()
}
const openOptions = (visible: boolean) => {
  opened.value = visible
  if (visible) search('')
}
const selectTask = (value?: string) => {
  selectedTask.value = rows.value.find((task) => String(task.id) === value) ||
    (String(selectedTask.value?.id) === value ? selectedTask.value : undefined)
  emit('update:modelValue', value || undefined)
}
watch(() => props.projectId, () => {
  resetOptions()
  selectedTask.value = undefined
  keyword.value = ''
  if (opened.value) void loadMore()
})
watch(() => props.modelValue, (value) => {
  if (!value) selectedTask.value = undefined
})
onBeforeUnmount(() => { sequence += 1 })
</script>

<style scoped>
.process-task-options-footer { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; max-width: 480px; color: var(--el-text-color-secondary); font-size: 12px; }
</style>
