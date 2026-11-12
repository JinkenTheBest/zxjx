<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from 'vue'
import { getMaterialWarehouseStock, getMaterialWarehouseStockPage, warehouseFailure, type MaterialWarehouseStock } from '@/api/warehouse'
import SelectionPanel from '@/components/SelectionPanel.vue'

const props = withDefaults(defineProps<{ modelValue: string; warehouseId: string; disabled?: boolean }>(), { disabled: false })
const emit = defineEmits<{ (event: 'update:modelValue', value: string): void }>()
const open = ref(false), keyword = ref(''), queryKeyword = ref(''), loading = ref(false), error = ref(''), labelError = ref('')
const options = ref<MaterialWarehouseStock[]>([]), selected = ref<MaterialWarehouseStock>()
const page = ref(1), total = ref(0)
let request = 0, labelRequest = 0, disposed = false
const label = (item: MaterialWarehouseStock) => item.materialName
const stockLabel = (item: MaterialWarehouseStock) => `剩余库存 ${String(item.availableStock).replace(/(\.\d*?)0+$/, '$1').replace(/\.$/, '')} ${item.unit}`.trim()
const selectedLabel = computed(() => selected.value ? `${label(selected.value)} / ${stockLabel(selected.value)}` : props.modelValue ? '正在读取物料名称…' : props.warehouseId ? '请选择或检索本仓物料' : '请先选择仓库')
const close = () => { open.value = false; request++; loading.value = false }
const loadPage = async (nextPage: number) => {
  if (props.disabled || !props.warehouseId || !open.value) return
  const token = ++request, warehouseId = props.warehouseId
  loading.value = true; error.value = ''
  if (nextPage === 1) { options.value = []; total.value = 0; page.value = 1 }
  const current = () => !disposed && open.value && !props.disabled && token === request && warehouseId === props.warehouseId
  try {
    const result = await getMaterialWarehouseStockPage(warehouseId, nextPage, queryKeyword.value)
    if (!current()) return
    const items = nextPage === 1 ? result.list : [...options.value, ...result.list]
    options.value = [...new Map(items.map(item => [item.materialId, item])).values()]
    page.value = nextPage; total.value = result.total
  } catch (cause) {
    if (current()) error.value = warehouseFailure(cause, '领料本仓物料查询')
  } finally { if (current()) loading.value = false }
}
const search = async () => { queryKeyword.value = keyword.value.trim(); await loadPage(1) }
const show = () => {
  if (props.disabled || !props.warehouseId) return
  open.value = true; keyword.value = ''; queryKeyword.value = ''; void loadPage(1)
}
const select = (item: MaterialWarehouseStock) => {
  if (props.disabled || item.warehouseId !== props.warehouseId) return
  selected.value = item; emit('update:modelValue', item.materialId); close()
}
const loadSelected = async () => {
  const token = ++labelRequest, warehouseId = props.warehouseId, materialId = props.modelValue
  selected.value = options.value.find(item => item.warehouseId === warehouseId && item.materialId === materialId)
  labelError.value = ''
  if (!warehouseId || !materialId || selected.value || props.disabled) return
  try {
    const stock = await getMaterialWarehouseStock(warehouseId, materialId)
    if (!disposed && token === labelRequest && warehouseId === props.warehouseId && materialId === props.modelValue && !props.disabled) selected.value = stock
  } catch (cause) {
    if (!disposed && token === labelRequest && warehouseId === props.warehouseId && materialId === props.modelValue) labelError.value = warehouseFailure(cause, '领料已选物料读取')
  }
}
watch(() => props.warehouseId, () => { close(); options.value = []; selected.value = undefined }, { flush: 'sync' })
watch(() => [props.warehouseId, props.modelValue, props.disabled], () => { if (props.disabled) close(); void loadSelected() }, { immediate: true })
onUnmounted(() => { disposed = true; request++; labelRequest++ })
</script>

<template>
  <view @click.stop>
    <view class="material-picker__field" :class="{ 'material-picker__field--disabled': disabled || !warehouseId }" role="button" @click.stop="show"><text>{{ selectedLabel }}</text><text>⌄</text></view>
    <view v-if="labelError" class="material-picker__notice"><text class="form-error">{{ labelError }}</text><button @click="loadSelected">重试物料名称</button></view>
    <SelectionPanel :open="open" title="选择本仓物料" v-model:keyword="keyword" search-placeholder="输入物料名称搜索" search-action @search="search" @close="close">
          <view v-for="item in options" :key="item.materialId" class="material-picker__option" :class="{ 'material-picker__option--selected': item.materialId === modelValue }" role="button" @click.stop="select(item)"><view class="material-picker__copy"><text class="material-picker__name">{{ label(item) }}</text><text class="material-picker__stock">{{ stockLabel(item) }}</text></view><text class="material-picker__check">{{ item.materialId === modelValue ? '✓' : '' }}</text></view>
          <text v-if="loading" class="material-picker__notice">正在读取本仓物料…</text>
          <view v-else-if="error" class="material-picker__notice"><text class="form-error">{{ error }}</text><button @click="loadPage(page === 1 && !options.length ? 1 : page + 1)">重试</button></view>
          <text v-else-if="!options.length" class="material-picker__notice">本仓没有匹配物料</text>
          <button v-else-if="page * 20 < total" class="material-picker__more" @click="loadPage(page + 1)">加载更多</button>
    </SelectionPanel>
  </view>
</template>

<style scoped>
.material-picker__field{display:flex;align-items:center;justify-content:space-between;gap:18rpx;min-height:88rpx;padding:0 26rpx;border:1rpx solid var(--zx-color-border);border-radius:var(--zx-radius-control);background:#fff;font-size:28rpx}.material-picker__field>text:first-child{min-width:0;overflow-wrap:anywhere}.material-picker__field--disabled{background:#f3f6f9;color:var(--zx-color-muted)}
.material-picker__option{display:flex;align-items:center;justify-content:space-between;gap:24rpx;min-height:112rpx;padding:24rpx 20rpx;margin:4rpx 0;border-radius:14rpx}.material-picker__option--selected{background:var(--zx-color-primary-soft)}.material-picker__copy{display:flex;min-width:0;flex-direction:column;gap:12rpx}.material-picker__name{color:var(--zx-color-title);font-size:28rpx;line-height:1.6;overflow-wrap:anywhere}.material-picker__stock{color:var(--zx-color-muted);font-size:24rpx;line-height:1.5}.material-picker__check{display:flex;align-items:center;justify-content:center;flex-shrink:0;width:38rpx;height:38rpx;border:2rpx solid var(--zx-color-border);border-radius:50%;font-size:24rpx}.material-picker__option--selected .material-picker__check{border-color:var(--zx-color-primary);background:var(--zx-color-primary);color:#fff}.material-picker__notice{display:flex;align-items:flex-start;flex-direction:column;gap:18rpx;padding:40rpx 20rpx;color:var(--zx-color-muted);font-size:25rpx;line-height:1.6}.material-picker__notice button,.material-picker__more{margin:0;padding:20rpx 24rpx;border:0;border-radius:14rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:26rpx;line-height:1.5}.material-picker__more{width:100%;margin-top:20rpx}
</style>
