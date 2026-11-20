<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import SelectionPanel from '@/components/SelectionPanel.vue'
import { getReconciliationOrderOptions } from '@/api/outsourcing'
import { getProjectPage } from '@/api/projectProcess'

interface Option { value: string; label: string; description?: string }
const props = defineProps<{ modelValue: string; selectedLabel: string; projectId?: string; disabled?: boolean }>()
const emit = defineEmits<{ (event: 'select', item: Option): void }>()
const title = computed(() => props.projectId === undefined ? '选择项目' : '选择本项目外协维修订单')
const placeholder = computed(() => props.projectId === '' ? '请先选择项目' : title.value)
const disabled = computed(() => props.disabled || props.projectId === '')
const open = ref(false), keyword = ref(''), searched = ref(''), loading = ref(false), error = ref('')
const options = ref<Option[]>([]), page = ref(0), total = ref(0)
const pageSize = 20
let generation = 0

const close = () => {
  open.value = false
  loading.value = false
  generation++
}
const load = async (next = 1) => {
  if (!open.value || disabled.value) return
  const current = ++generation, projectId = props.projectId
  if (next === 1) {
    searched.value = keyword.value.trim()
    options.value = []; page.value = 0; total.value = 0
  }
  error.value = ''; loading.value = true
  try {
    const search = searched.value || undefined
    let result: { list: Option[]; total: number }
    if (projectId === undefined) {
      const projects = await getProjectPage({ pageNo: next, pageSize, projectName: search })
      result = { list: projects.list.map(project => ({ value: project.id, label: project.projectName, description: project.projectCode })), total: projects.total }
    } else {
      const orders = await getReconciliationOrderOptions(projectId, next, pageSize, search)
      result = { list: orders.list.map(order => ({ value: order.id, label: order.orderNo || '订单编号不可用' })), total: orders.total }
    }
    if (current !== generation) return
    options.value = next === 1 ? result.list : [...options.value, ...result.list]
    page.value = next; total.value = result.total
  } catch (reason) {
    if (current === generation) error.value = reason instanceof Error ? reason.message : title.value + '：加载失败，请重试'
  } finally {
    if (current === generation) loading.value = false
  }
}
const show = () => {
  if (disabled.value) return
  open.value = true; keyword.value = ''
  void load()
}
const select = (item: Option) => {
  if (disabled.value) return
  emit('select', item)
  close()
}
watch(() => [props.projectId, props.disabled], close, { flush: 'sync' })
onBeforeUnmount(close)
</script>

<template>
  <view @click.stop>
    <view class="picker-field" :class="{ 'picker-field--disabled': disabled }" role="button" @click.stop="show">
      <text>{{ selectedLabel || placeholder }}</text>
      <uni-icons v-if="!disabled" type="bottom" :size="18" color="#727f80" />
    </view>
    <SelectionPanel :open="open" :title="title" v-model:keyword="keyword"
      :search-placeholder="projectId === undefined ? '输入项目名称搜索' : '输入外协订单号搜索'"
      search-action @search="load()" @close="close">
      <uni-list :border="false">
        <uni-list-item v-for="option in options" :key="option.value" :title="option.label" :note="option.description || ''"
          clickable :custom-style="{ padding: '18px 12px', backgroundColor: option.value === modelValue ? '#edf5f0' : '#fff' }"
          @click="select(option)" />
      </uni-list>
      <view v-if="loading" class="picker-message">正在读取选项…</view>
      <view v-else-if="error" class="picker-message">
        <text>{{ error }}</text>
        <button class="secondary-submit" @click="load(page + 1)">重试</button>
      </view>
      <view v-else-if="!options.length" class="picker-message">{{ projectId === undefined ? '没有匹配的项目' : '没有匹配的外协维修订单' }}</view>
      <button v-else-if="page * pageSize < total" class="secondary-submit" @click="load(page + 1)">加载更多</button>
    </SelectionPanel>
  </view>
</template>

<style scoped>
.picker-field{display:flex;align-items:center;justify-content:space-between;gap:20rpx;min-height:88rpx;padding:18rpx 24rpx;border:1rpx solid var(--zx-color-border);border-radius:var(--zx-radius-control);background:#fff;color:var(--zx-color-title);font-size:28rpx;line-height:1.5}
.picker-field>text{min-width:0;overflow-wrap:anywhere}.picker-field--disabled{background:#f3f6f9;color:var(--zx-color-muted)}
.picker-message{padding:36rpx 20rpx;color:var(--zx-color-muted);font-size:25rpx;line-height:1.5}
</style>
