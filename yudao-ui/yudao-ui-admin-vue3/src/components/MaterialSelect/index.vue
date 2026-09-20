<template>
  <el-select
    :model-value="selectedValue"
    :disabled="disabled"
    :loading="loading"
    :no-data-text="errorMessage || '没有找到匹配物料'"
    :placeholder="placeholder"
    :remote-method="search"
    clearable
    filterable
    remote
    remote-show-suffix
    @change="selectMaterial"
    @visible-change="onVisibleChange"
  >
    <el-option v-for="item in options" :key="item.id" :label="item.materialName" :value="String(item.id)" />
    <template v-if="errorMessage" #footer>
      <el-button link type="primary" @click="retry">{{ errorMessage }}，重新加载</el-button>
    </template>
  </el-select>
</template>

<script lang="ts" setup>
import { computed, ref, watch } from 'vue'
import { ProjectMaterialApi, type ProjectMaterialVO } from '@/api/project/material'

defineOptions({ name: 'MaterialSelect' })
const props = withDefaults(defineProps<{
  modelValue?: string
  disabled?: boolean
  placeholder?: string
}>(), {
  modelValue: '',
  disabled: false,
  placeholder: '请选择或检索物料'
})
const emit = defineEmits<{
  'update:modelValue': [value: string]
  change: [material?: ProjectMaterialVO]
}>()
const options = ref<ProjectMaterialVO[]>([])
const loading = ref(false)
const errorMessage = ref('')
const keyword = ref('')
let requestSequence = 0
const selectedValue = computed(() =>
  options.value.some((item) => String(item.id) === props.modelValue) ? props.modelValue : undefined
)
const merge = (items: ProjectMaterialVO[]) =>
  [...new Map(items.map((item) => [String(item.id), item])).values()]

const search = async (value = '') => {
  keyword.value = value.trim()
  const sequence = ++requestSequence
  loading.value = true
  errorMessage.value = ''
  try {
    const params = { pageNo: 1, pageSize: 20, status: 0 }
    const pages = await Promise.all(keyword.value ? [
      ProjectMaterialApi.getMaterialPage({ ...params, materialName: keyword.value }),
      ProjectMaterialApi.getMaterialPage({ ...params, materialCode: keyword.value })
    ] : [ProjectMaterialApi.getMaterialPage(params)])
    if (sequence !== requestSequence) return
    options.value = merge([
      ...options.value.filter((item) => String(item.id) === props.modelValue),
      ...pages.flatMap((page) => page.list ?? [])
    ])
  } catch {
    if (sequence === requestSequence) errorMessage.value = '物料加载失败'
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

const loadSelected = async (id: string) => {
  if (!id) {
    emit('change', undefined)
    return
  }
  const selected = options.value.find((item) => String(item.id) === id)
  if (selected) {
    emit('change', selected)
    return
  }
  try {
    const item = await ProjectMaterialApi.getMaterial(id)
    if (props.modelValue !== id) return
    if (!item) throw new Error('物料不存在')
    options.value = merge([...options.value, item])
    errorMessage.value = ''
    emit('change', item)
  } catch {
    if (props.modelValue === id) errorMessage.value = '已选物料加载失败'
  }
}
const selectMaterial = (value?: string) => emit('update:modelValue', value ? String(value) : '')
const retry = async () => {
  await search(keyword.value)
  await loadSelected(props.modelValue)
}
const onVisibleChange = (visible: boolean) => {
  if (visible) void retry()
}
watch(() => props.modelValue, (id) => void loadSelected(id), { immediate: true })
</script>

<style scoped>
.el-select { width: 100%; }
</style>
