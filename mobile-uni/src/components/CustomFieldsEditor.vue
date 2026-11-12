<script setup lang="ts">
export interface CustomFieldEntry {
  key: string
  value: string
}

defineProps<{
  modelValue: CustomFieldEntry[]
  disabled?: boolean
}>()

const emit = defineEmits<{
  (event: 'update:modelValue', value: CustomFieldEntry[]): void
}>()

const inputValue = (event: Event): string => {
  const value = (event as Event & { detail?: { value?: unknown } }).detail?.value
  return typeof value === 'string' ? value : ''
}

const updateEntry = (entries: CustomFieldEntry[], index: number, field: keyof CustomFieldEntry, value: string) => {
  const next = entries.map((entry, current) => current === index ? { ...entry, [field]: value } : entry)
  emit('update:modelValue', next)
}

const addEntry = (entries: CustomFieldEntry[]) => emit('update:modelValue', [...entries, { key: '', value: '' }])
const removeEntry = (entries: CustomFieldEntry[], index: number) => emit('update:modelValue', entries.filter((_, current) => current !== index))
</script>

<template>
  <view class="custom-fields">
    <view v-for="(entry, index) in modelValue" :key="index" class="custom-fields__row">
      <input
        class="custom-fields__input custom-fields__key"
        :value="entry.key"
        :disabled="disabled"
        placeholder="补充字段"
        @input="updateEntry(modelValue, index, 'key', inputValue($event))"
      />
      <input
        class="custom-fields__input"
        :value="entry.value"
        :disabled="disabled"
        placeholder="字段内容"
        @input="updateEntry(modelValue, index, 'value', inputValue($event))"
      />
      <button v-if="!disabled" class="custom-fields__remove" @click="removeEntry(modelValue, index)">删除</button>
    </view>
    <button v-if="!disabled" class="custom-fields__add zx-pressable" @click="addEntry(modelValue)">+ 添加补充字段</button>
  </view>
</template>

<style scoped>
.custom-fields {
  display: flex;
  flex-direction: column;
  gap: 16rpx;
}

.custom-fields__row {
  display: grid;
  grid-template-columns: 0.8fr 1.2fr auto;
  gap: 12rpx;
}

.custom-fields__input {
  min-width: 0;
  height: 76rpx;
  padding: 0 18rpx;
  border: 1rpx solid var(--zx-color-border);
  border-radius: 14rpx;
  background: #fff;
  font-size: 26rpx;
}

.custom-fields__remove,
.custom-fields__add {
  margin: 0;
  border-radius: 14rpx;
  background: var(--zx-color-primary-soft);
  color: var(--zx-color-primary-dark);
  font-size: 24rpx;
}

.custom-fields__remove {
  padding: 0 20rpx;
}

.custom-fields__add {
  align-self: flex-start;
  padding: 0 26rpx;
}
</style>
