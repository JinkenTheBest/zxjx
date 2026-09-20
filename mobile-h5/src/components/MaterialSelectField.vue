<template>
  <section class="material-select-field" :class="attrs.class" :style="attrs.style">
    <van-field
      v-bind="fieldAttrs"
      label="物料"
      :model-value="selected?.materialName || (modelValue ? selectedError || '正在读取物料名称' : '')"
      placeholder="请选择或搜索物料"
      :required="required"
      :disabled="disabled"
      readonly
      is-link
      @click="openPicker"
    />
    <van-popup v-model:show="visible" position="bottom" teleport="body" round class="material-picker">
      <header>
        <strong>选择物料</strong>
        <button type="button" @click="visible = false">关闭</button>
      </header>
      <van-search v-model="keyword" placeholder="输入物料名称或编码搜索" @update:model-value="scheduleSearch" />
      <div class="material-picker__list">
        <van-cell
          v-for="item in options" :key="item.id" :title="item.materialName"
          clickable @click="selectMaterial(item)"
        />
        <div v-if="loadError" class="material-picker__state" role="alert">
          <p>{{ loadError }}</p>
          <van-button plain type="primary" size="small" @click="search(pageNo + 1)">重新加载</van-button>
        </div>
        <van-loading v-else-if="loading" class="material-picker__state" vertical>正在加载物料</van-loading>
        <van-empty v-else-if="!options.length" description="没有找到匹配物料" />
        <van-button v-else-if="hasMore" block plain @click="search(pageNo + 1)">加载更多</van-button>
      </div>
    </van-popup>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, useAttrs, watch } from 'vue'
import { getMaterialOption, getMaterialOptions, type MaterialOption } from '@/api/mobileMaterial'

defineOptions({ inheritAttrs: false })
const props = withDefaults(defineProps<{ modelValue?: string; required?: boolean; disabled?: boolean }>(), {
  modelValue: '', required: false, disabled: false
})
const emit = defineEmits<{
  'update:modelValue': [value: string]
  select: [material: MaterialOption]
}>()
const attrs = useAttrs()
const fieldAttrs = computed(() => {
  const { class: _class, style: _style, ...rest } = attrs
  return rest
})
const visible = ref(false)
const keyword = ref('')
const selected = ref<MaterialOption>()
const selectedError = ref('')
const options = ref<MaterialOption[]>([])
const loading = ref(false)
const loadError = ref('')
const hasMore = ref(false)
const pageNo = ref(0)
let sequence = 0
let selectionSequence = 0
let timer: ReturnType<typeof setTimeout> | undefined

const search = async (page = 1) => {
  const current = ++sequence
  loading.value = true
  loadError.value = ''
  try {
    const value = keyword.value.trim()
    const params = { pageNo: page, pageSize: 20 }
    const pages = await Promise.all(value ? [
      getMaterialOptions({ ...params, materialName: value }),
      getMaterialOptions({ ...params, materialCode: value })
    ] : [getMaterialOptions(params)])
    if (current !== sequence) return
    options.value = [...new Map([
      ...(page === 1 ? [] : options.value), ...pages.flatMap((result) => result.list)
    ].map((item) => [item.id, item])).values()]
    hasMore.value = pages.some((result) => page * 20 < result.total)
    pageNo.value = page
  } catch (error) {
    if (current === sequence) loadError.value = error instanceof Error ? error.message : '物料加载失败，请重试'
  } finally {
    if (current === sequence) loading.value = false
  }
}
const scheduleSearch = () => {
  if (timer) clearTimeout(timer)
  ++sequence
  pageNo.value = 0
  options.value = []
  loadError.value = ''
  loading.value = true
  timer = setTimeout(() => void search(), 250)
}
const loadSelected = async (id: string) => {
  const current = ++selectionSequence
  if (selected.value?.id === id) return
  selected.value = undefined
  selectedError.value = ''
  if (!id) return
  try {
    const item = await getMaterialOption(id)
    if (current === selectionSequence) selected.value = item
  } catch (error) {
    if (current === selectionSequence) selectedError.value = error instanceof Error ? error.message : '物料名称加载失败，请重新选择'
  }
}
const openPicker = () => {
  if (props.disabled) return
  if (timer) clearTimeout(timer)
  visible.value = true
  keyword.value = ''
  options.value = []
  pageNo.value = 0
  void search()
}
const selectMaterial = (item: MaterialOption) => {
  ++selectionSequence
  selected.value = item
  selectedError.value = ''
  emit('update:modelValue', item.id)
  emit('select', item)
  visible.value = false
}
watch(() => props.modelValue, (id) => void loadSelected(id), { immediate: true })
onBeforeUnmount(() => {
  if (timer) clearTimeout(timer)
  ++sequence
  ++selectionSequence
})
</script>

<style scoped>
.material-select-field { min-width: 0; }
.material-picker { display: flex; flex-direction: column; height: min(72vh, 620px); overflow: hidden; }
.material-picker header { display: flex; align-items: center; justify-content: space-between; padding: 14px 16px 0; color: var(--ui-text, #102a4c); }
.material-picker header button { min-height: 44px; border: 0; background: transparent; color: var(--ui-blue-600, #2878e8); font: inherit; }
.material-picker__list { flex: 1; min-height: 0; overflow-y: auto; padding-bottom: calc(16px + env(safe-area-inset-bottom)); }
.material-picker__state { display: grid; justify-items: center; gap: 8px; padding: 20px 16px; color: var(--ui-text-secondary, #60738d); }
</style>
