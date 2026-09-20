<template>
  <div v-if="props.readonly" class="custom-fields-editor custom-fields-editor--readonly" data-test="custom-fields-editor">
    <div class="custom-fields-readonly-header"><span>字段名称</span><span>字段内容</span></div>
    <div v-if="readonlyEntries.length" class="custom-fields-readonly-list">
      <div v-for="([name, value], index) in readonlyEntries" :key="`${name}-${index}`" class="custom-fields-readonly-row">
        <span class="custom-fields-readonly-name">{{ name }}</span>
        <span class="custom-fields-readonly-value">{{ formatReadonlyValue(value) }}</span>
      </div>
    </div>
    <el-empty v-else :image-size="54" description="暂无自定义字段" />
  </div>
  <div v-else class="custom-fields-editor" data-test="custom-fields-editor">
    <div v-for="row in rows" :key="row.id" class="custom-field-row">
      <div class="custom-field-control">
        <label :for="`${row.id}-name`" class="custom-field-label">字段名称</label>
        <el-input
          :id="`${row.id}-name`"
          :model-value="row.name"
          aria-label="字段名称"
          placeholder="请输入字段名称"
          @update:model-value="updateRowName(row, $event)"
        />
        <div v-if="errors[row.id]" class="custom-field-error" role="alert">
          {{ errors[row.id] }}
        </div>
      </div>

      <div class="custom-field-control">
        <label :for="`${row.id}-value`" class="custom-field-label">字段内容</label>
        <el-input
          :id="`${row.id}-value`"
          :disabled="row.complex"
          :model-value="row.valueText"
          aria-label="字段内容"
          placeholder="请输入字段内容"
          @update:model-value="updateRowValue(row, $event)"
        />
      </div>

      <el-button class="custom-field-remove" text type="danger" @click="removeRow(row.id)">
        删除
      </el-button>
    </div>

    <el-button class="custom-field-add" plain type="primary" @click="addRow">新增字段</el-button>
  </div>
</template>

<script lang="ts" setup>
import { computed, ref, watch } from 'vue'
import {
  buildCustomFieldsValue,
  createCustomFieldRows,
  createEmptyCustomFieldRow,
  isSameCustomFieldsValue,
  type CustomFieldRow
} from './model'

defineOptions({ name: 'CustomFieldsEditor' })

const props = withDefaults(defineProps<{ readonly?: boolean }>(), { readonly: false })
const modelValue = defineModel<Record<string, unknown>>({ default: () => ({}) })
const valid = defineModel<boolean>('valid', { default: true })
const rows = ref<CustomFieldRow[]>([])
const errors = ref<Record<string, string>>({})
const readonlyEntries = computed(() => Object.entries(modelValue.value || {}))

const formatReadonlyValue = (value: unknown): string => {
  if (value == null || value === '') return '-'
  if (typeof value === 'boolean') return value ? '是' : '否'
  if (Array.isArray(value)) {
    const items = value.map(formatReadonlyValue).filter((item) => item !== '-')
    return items.length ? items.join('、') : '-'
  }
  if (typeof value === 'object') {
    const entries = Object.entries(value as Record<string, unknown>)
    return entries.length
      ? entries.map(([key, item]) => `${key}：${formatReadonlyValue(item)}`).join('；')
      : '-'
  }
  return String(value)
}

const updateValidationState = (nextErrors: Record<string, string>) => {
  errors.value = nextErrors
  valid.value = Object.keys(nextErrors).length === 0
}

const commitRows = () => {
  const result = buildCustomFieldsValue(rows.value)
  updateValidationState(result.errors)
  if (!result.value || isSameCustomFieldsValue(result.value, modelValue.value)) return
  modelValue.value = result.value
}

const addRow = () => {
  rows.value.push(createEmptyCustomFieldRow())
  commitRows()
}

const removeRow = (id: string) => {
  rows.value = rows.value.filter((row) => row.id !== id)
  commitRows()
}

const updateRowName = (row: CustomFieldRow, value: string) => {
  row.name = value
  commitRows()
}

const updateRowValue = (row: CustomFieldRow, value: string) => {
  if (row.complex) return
  row.valueText = value
  row.valueTouched = true
  commitRows()
}

watch(
  () => modelValue.value,
  (value) => {
    const current = buildCustomFieldsValue(rows.value)
    if (current.value && isSameCustomFieldsValue(current.value, value)) return
    rows.value = createCustomFieldRows(value)
    const nextErrors = buildCustomFieldsValue(rows.value).errors
    if (!props.readonly) updateValidationState(nextErrors)
    else errors.value = nextErrors
  },
  { deep: true, immediate: true }
)
</script>

<style lang="scss" scoped>
.custom-fields-editor {
  display: flex;
  flex-direction: column;
  gap: 12px;
  width: 100%;
}

.custom-fields-editor--readonly {
  gap: 0;
}

.custom-fields-readonly-header,
.custom-fields-readonly-row {
  display: grid;
  grid-template-columns: minmax(110px, 0.4fr) minmax(0, 1.6fr);
  gap: 12px;
  align-items: start;
}

.custom-fields-readonly-header {
  padding: 0 0 8px;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.custom-fields-readonly-list {
  border-top: 1px solid var(--ui-border);
}

.custom-fields-readonly-row {
  padding: 11px 0;
  border-bottom: 1px dashed var(--ui-border);
}

.custom-fields-readonly-name {
  color: var(--ui-text-secondary);
  font-size: 12px;
  overflow-wrap: anywhere;
}

.custom-fields-readonly-value {
  color: var(--ui-text);
  font-size: 13px;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.custom-field-row {
  display: grid;
  grid-template-columns: minmax(160px, 0.9fr) minmax(220px, 1.4fr) auto;
  gap: 12px;
  align-items: start;
  padding: 12px;
  background: var(--ui-surface);
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
}

.custom-field-control {
  min-width: 0;
}

.custom-field-label {
  display: block;
  margin-bottom: 6px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 18px;
}

.custom-field-error {
  margin-top: 6px;
  color: var(--ui-danger);
  font-size: 12px;
  line-height: 18px;
}

.custom-field-remove {
  margin-top: 24px;
}

.custom-field-add {
  align-self: flex-start;
}

@media (max-width: 767px) {
  .custom-fields-readonly-header,
  .custom-fields-readonly-row {
    grid-template-columns: 1fr;
    gap: 5px;
  }

  .custom-field-row {
    grid-template-columns: 1fr;
  }

  .custom-field-remove {
    justify-self: end;
    margin-top: 0;
  }
}
</style>
