<template>
  <el-select
    :model-value="modelValue"
    :loading="loading"
    :no-data-text="loadError || '暂无可选人员'"
    :placeholder="placeholder"
    clearable
    filterable
    @update:model-value="emit('update:modelValue', $event || undefined)"
    @visible-change="handleVisibleChange"
  >
    <el-option v-for="user in options" :key="user.id" :label="user.label" :value="user.id" />
  </el-select>
</template>

<script lang="ts" setup>
import { getSimpleUserList } from '@/api/system/user'

defineOptions({ name: 'FilterUserSelect' })
const props = withDefaults(defineProps<{ modelValue?: string; placeholder?: string }>(), {
  placeholder: '请选择或检索人员'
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
    const users = await getSimpleUserList()
    options.value = users.map((user) => ({ id: String(user.id), label: user.nickname }))
    loaded.value = true
  } catch {
    loadError.value = '人员加载失败，请重新打开下拉框重试'
    message.error(loadError.value)
  } finally {
    loading.value = false
  }
}
const handleVisibleChange = (visible: boolean) => { if (visible) void loadOptions() }
watch(() => props.modelValue, (value) => { if (value) void loadOptions() }, { immediate: true })
</script>
