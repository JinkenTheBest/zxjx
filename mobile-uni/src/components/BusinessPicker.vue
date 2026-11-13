<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import SelectionPanel from './SelectionPanel.vue'

export interface PickerOption {
  label: string
  value: string | number
  description?: string
}
const props = withDefaults(defineProps<{
  modelValue?: string | number
  options: PickerOption[]
  placeholder?: string
  title?: string
  disabled?: boolean
}>(), { modelValue: '', placeholder: '请选择', title: '请选择', disabled: false })
const emit = defineEmits<{ (event: 'update:modelValue', value: string | number): void }>()
const open = ref(false), keyword = ref('')
const selectedLabel = computed(() => props.options.find(item => item.value === props.modelValue)?.label || props.placeholder)
const filteredOptions = computed(() => {
  const query = keyword.value.trim().toLocaleLowerCase()
  return query ? props.options.filter(item => `${item.label} ${item.description || ''}`.toLocaleLowerCase().includes(query)) : props.options
})
const show = () => { if (!props.disabled) { keyword.value = ''; open.value = true } }
const close = () => { open.value = false }
const select = (option: PickerOption) => {
  if (props.disabled) return
  emit('update:modelValue', option.value); close()
}
watch(() => props.disabled, value => { if (value) close() })
</script>

<template>
  <view class="picker-shell" @click.stop>
    <view class="picker-field" :class="{ 'picker-field--placeholder': modelValue === '', 'picker-field--disabled': disabled }" role="button" @click.stop="show"><text class="picker-field__label">{{ selectedLabel }}</text><uni-icons v-if="!disabled" class="picker-field__arrow" :type="open ? 'top' : 'bottom'" :size="18" color="#727f80" /></view>
    <SelectionPanel :open="open" :title="title" v-model:keyword="keyword" @close="close">
      <uni-list :border="false">
        <uni-list-item v-for="option in filteredOptions" :key="`${typeof option.value}:${option.value}`" :title="option.label" :note="option.description || ''" :disabled="disabled" clickable :custom-style="{ padding: '18px 12px', backgroundColor: option.value === modelValue ? '#edf5f0' : '#fff' }" @click="select(option)">
          <template #footer><view class="picker-choice__check"><uni-icons :type="option.value === modelValue ? 'checkbox-filled' : 'circle'" :size="22" :color="option.value === modelValue ? '#338a73' : '#c9d2d8'" /></view></template>
        </uni-list-item>
      </uni-list>
      <view v-if="!filteredOptions.length" class="picker-empty"><text>{{ keyword.trim() ? '没有匹配的选项' : '暂无可选内容' }}</text><text v-if="keyword.trim()">试试其他名称，或清空搜索条件</text></view>
    </SelectionPanel>
  </view>
</template>

<style scoped>
.picker-shell{width:100%;min-width:0}.picker-field{display:flex;align-items:center;justify-content:space-between;gap:20rpx;min-height:88rpx;padding:18rpx 24rpx;border:1rpx solid var(--zx-color-border);border-radius:var(--zx-radius-control);background:#fff;color:var(--zx-color-title);font-size:28rpx;line-height:1.5}.picker-field__label{flex:1;min-width:0;overflow-wrap:anywhere}.picker-field--placeholder{color:var(--zx-color-muted)}.picker-field--disabled{background:#f3f6f9;color:var(--zx-color-muted)}.picker-field__arrow{flex:0 0 auto}.picker-choice__check{display:flex;align-items:center;padding-left:20rpx}
.picker-empty{display:flex;flex-direction:column;gap:16rpx;padding:80rpx 24rpx;text-align:center;color:var(--zx-color-muted);font-size:26rpx;line-height:1.6}
</style>
