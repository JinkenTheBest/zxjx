<template>
  <el-select
    :model-value="modelValue"
    :loading="loading"
    :no-data-text="loadError || '暂无可选部门'"
    :placeholder="placeholder"
    clearable
    filterable
    @update:model-value="emit('update:modelValue', $event || undefined)"
    @visible-change="handleVisibleChange"
  >
    <el-option v-for="dept in options" :key="dept.id" :label="dept.label" :value="dept.id" />
  </el-select>
</template>

<script lang="ts" setup>
import { getSimpleDeptList } from '@/api/system/dept'

defineOptions({ name: 'FilterDeptSelect' })
const props = withDefaults(defineProps<{ modelValue?: string; placeholder?: string }>(), {
  placeholder: '请选择或检索部门'
})
const emit = defineEmits<{ 'update:modelValue': [value: string | undefined] }>()
const message = useMessage()
const options = ref<Array<{ id: string; label: string }>>([])
const loading = ref(false)
const loaded = ref(false)
const loadError = ref('')

const loadOptions = async () => {
  if (loading.value || loaded.value) return
  loading.value = true
  loadError.value = ''
  try {
    const depts = await getSimpleDeptList()
    options.value = depts.map((dept) => ({ id: String(dept.id), label: dept.name }))
    loaded.value = true
  } catch {
    loadError.value = '部门加载失败，请重新打开下拉框重试'
    message.error(loadError.value)
  } finally {
    loading.value = false
  }
}
const handleVisibleChange = (visible: boolean) => { if (visible) void loadOptions() }
watch(() => props.modelValue, (value) => { if (value) void loadOptions() }, { immediate: true })
</script>
