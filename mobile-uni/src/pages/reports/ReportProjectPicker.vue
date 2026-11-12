<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import SelectionPanel from '@/components/SelectionPanel.vue'
import { getProject, getProjectPage, type Project } from '@/api/projectProcess'
const props = defineProps<{ modelValue?: string }>()
const emit = defineEmits<{ (event: 'update:modelValue', value: string): void }>()
const open = ref(false), keyword = ref(''), searched = ref(''), selectedName = ref('')
const rows = ref<Project[]>([]), page = ref(1), total = ref(0), loading = ref(false), error = ref('')
let generation = 0
let disposed = false
const load = async (next = 1) => {
  const current = ++generation
  if (next === 1) { searched.value = keyword.value.trim(); rows.value = []; total.value = 0 }
  loading.value = true; error.value = ''
  try {
    const result = await getProjectPage({ pageNo: next, pageSize: 20, projectName: searched.value || undefined })
    if (current !== generation || !open.value) return
    rows.value = next === 1 ? result.list : [...rows.value, ...result.list]
    page.value = next; total.value = result.total
  } catch { if (current === generation) error.value = '项目选项加载失败，请重试' }
  finally { if (current === generation) loading.value = false }
}
const close = () => { open.value = false; generation++; loading.value = false }
const show = () => { open.value = true; keyword.value = ''; void load() }
const select = (project?: Project) => {
  selectedName.value = project?.projectName || ''
  emit('update:modelValue', project?.id || ''); close()
}
watch(() => props.modelValue, async value => {
  if (!value) { selectedName.value = ''; return }
  if (selectedName.value) return
  try {
    const project = await getProject(value)
    if (!disposed && props.modelValue === value) selectedName.value = project.projectName
  } catch {
    if (!disposed && props.modelValue === value) selectedName.value = '项目名称加载失败，请重新选择'
  }
}, { immediate: true })
onBeforeUnmount(() => { disposed = true; close() })
</script>
<template>
  <view>
    <view class="project-field" role="button" @click="show"><text>{{ modelValue ? selectedName : '全部项目，可搜索选择' }}</text><uni-icons type="bottom" :size="18" color="#727f80" /></view>
    <SelectionPanel :open="open" title="选择项目" v-model:keyword="keyword" search-action @search="load()" @close="close">
      <view class="project-option" role="button" @click="select()">全部项目</view>
      <view v-for="row in rows" :key="row.id" class="project-option" :class="{ selected: row.id === modelValue }" role="button" @click="select(row)">{{ row.projectName }}</view>
      <view v-if="loading" class="project-message">正在加载项目…</view>
      <view v-else-if="error" class="project-message"><text>{{ error }}</text><button @click="load(rows.length ? page + 1 : 1)">重试</button></view>
      <view v-else-if="!rows.length" class="project-message">没有匹配的项目</view>
      <button v-else-if="rows.length < total" @click="load(page + 1)">加载更多</button>
    </SelectionPanel>
  </view>
</template>
<style scoped>
.project-field{display:flex;align-items:center;justify-content:space-between;gap:16rpx;min-height:88rpx;padding:0 24rpx;border:1rpx solid var(--zx-color-border);border-radius:14rpx;background:#fff;font-size:27rpx}.project-field text:first-child{min-width:0;overflow-wrap:anywhere}.project-option{padding:28rpx 20rpx;border-bottom:1rpx solid var(--zx-color-border);font-size:28rpx;line-height:1.6;overflow-wrap:anywhere}.project-option.selected{color:var(--zx-color-primary-dark);background:var(--zx-color-primary-soft);font-weight:600}.project-message{padding:32rpx 20rpx;color:var(--zx-color-muted);font-size:26rpx}
</style>
