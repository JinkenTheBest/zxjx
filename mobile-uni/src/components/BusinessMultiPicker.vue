<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import SelectionPanel from './SelectionPanel.vue'

const props = withDefaults(defineProps<{
  modelValue: string[]
  options: Array<{ label: string; value: string }>
  placeholder?: string
  title?: string
  disabled?: boolean
}>(), { placeholder: '请选择，可多选', title: '选择项目/订单', disabled: false })
const emit = defineEmits<{ (event: 'update:modelValue', value: string[]): void }>()
const open = ref(false)
const keyword = ref('')
const draft = ref<string[]>([])
const knownLabels = ref<Record<string, string>>({})
watch(() => props.options, (options) => {
  for (const option of options) knownLabels.value[option.value] = option.label
}, { immediate: true })
const filteredOptions = computed(() => props.options.filter((option) => option.label.toLocaleLowerCase().includes(keyword.value.trim().toLocaleLowerCase())))
const labels = computed(() => props.modelValue.map((id) => knownLabels.value[id] || `项目 ${id}`))
const remove = (id: string) => {
  if (!props.disabled) emit('update:modelValue', props.modelValue.filter((value) => value !== id))
}
const show = () => {
  if (props.disabled) return
  draft.value = [...props.modelValue]
  keyword.value = ''
  open.value = true
}
const toggle = (id: string) => {
  if (props.disabled) return
  draft.value = draft.value.includes(id) ? draft.value.filter((value) => value !== id) : [...draft.value, id]
}
const confirm = () => {
  if (props.disabled) return
  emit('update:modelValue', [...draft.value])
  open.value = false
}
watch(() => props.disabled, (disabled) => { if (disabled) open.value = false })
</script>

<template>
  <view class="multi-picker" @click.stop>
    <view class="multi-field" :class="{ 'multi-field--disabled': disabled }" role="button" @click="show">
      <view class="multi-labels"><view v-for="(label, index) in labels" :key="modelValue[index]" class="multi-tag"><text>{{ label }}</text><view v-if="!disabled" class="multi-remove" role="button" :aria-label="`取消选择${label}`" @click.stop="remove(modelValue[index])"><uni-icons type="closeempty" :size="18" color="#338a73" /></view></view><text v-if="!labels.length" class="multi-placeholder">{{ placeholder }}</text></view>
      <uni-icons v-if="!disabled" type="bottom" :size="18" color="#727f80" />
    </view>
    <SelectionPanel :open="open" :title="title" tip="可勾选多个项目，点击确定保存选择" v-model:keyword="keyword" @close="open = false">
      <uni-list :border="false">
        <uni-list-item v-for="option in filteredOptions" :key="option.value" :title="option.label" clickable :disabled="disabled" :custom-style="{ padding: '18px 12px' }" @click="toggle(option.value)">
          <template #footer><uni-icons :type="draft.includes(option.value) ? 'checkbox-filled' : 'circle'" :size="22" :color="draft.includes(option.value) ? '#338a73' : '#c9d2d8'" /></template>
        </uni-list-item>
      </uni-list>
      <view v-if="!filteredOptions.length" class="multi-empty">暂无匹配项目</view>
      <template #footer><view class="multi-actions"><button @click="open = false">取消</button><button :disabled="disabled" class="multi-confirm" @click="confirm">确定（{{ draft.length }}）</button></view></template>
    </SelectionPanel>
  </view>
</template>

<style scoped>
.multi-tag{display:flex;align-items:center;gap:12rpx}.multi-tag>text{min-width:0;flex:1}.multi-remove{display:flex;align-items:center;justify-content:center;flex-shrink:0;min-width:56rpx;min-height:56rpx}
.multi-picker{width:100%;min-width:0}.multi-field{display:flex;align-items:center;gap:20rpx;min-height:88rpx;padding:18rpx 24rpx;border:1rpx solid var(--zx-color-border);border-radius:var(--zx-radius-control);background:#fff;font-size:28rpx;line-height:1.5}.multi-field--disabled{background:#f3f6f9}.multi-labels{display:flex;flex:1;min-width:0;flex-wrap:wrap;gap:12rpx}.multi-tag{max-width:100%;padding:6rpx 14rpx;border-radius:10rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);overflow-wrap:anywhere}.multi-placeholder,.multi-empty{color:var(--zx-color-muted)}.multi-empty{padding:60rpx 20rpx;text-align:center}.multi-actions{display:flex;gap:20rpx}.multi-actions button{flex:1;margin:0;font-size:28rpx;line-height:80rpx;border-radius:14rpx}.multi-actions .multi-confirm{background:var(--zx-color-primary);color:#fff}
</style>
