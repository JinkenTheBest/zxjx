<template>
  <section class="custom-fields-editor" aria-label="自定义字段">
    <div class="custom-fields-heading">
      <div>
        <strong>自定义字段</strong>
        <p v-if="!readonly">按字段名称和内容补充信息。</p>
      </div>
      <button
        v-if="!readonly"
        type="button"
        class="add-button"
        data-test="custom-data-add"
        data-testid="custom-data-add"
        @click="addEntry"
      >
        新增字段
      </button>
    </div>

    <template v-if="readonly">
      <dl v-if="entries.length" class="readonly-list">
        <div v-for="entry in entries" :key="entry.id" class="readonly-row">
          <dt>{{ entry.key }}</dt>
          <dd>{{ entry.value }}</dd>
        </div>
      </dl>
      <p v-else class="empty-text">暂无自定义字段</p>
    </template>

    <template v-else>
      <div v-if="entries.length" class="editable-list">
        <div v-for="(entry, index) in entries" :key="entry.id" class="editable-row">
          <label>
            <span>字段名称</span>
            <input
              v-model="entry.key"
              type="text"
              :aria-label="`自定义字段名称${index + 1}`"
              :data-test="`custom-data-key-${index + 1}`"
              :data-testid="`custom-data-key-${index + 1}`"
              placeholder="例如：现场区域"
              @input="publish"
            />
          </label>
          <label>
            <span>字段内容</span>
            <input
              v-model="entry.value"
              type="text"
              :aria-label="`自定义字段值${index + 1}`"
              :data-test="`custom-data-value-${index + 1}`"
              :data-testid="`custom-data-value-${index + 1}`"
              placeholder="请输入字段内容"
              @input="publish"
            />
          </label>
          <button
            type="button"
            class="remove-button"
            :aria-label="`删除自定义字段${index + 1}`"
            :data-test="`custom-data-remove-${index + 1}`"
            :data-testid="`custom-data-remove-${index + 1}`"
            @click="removeEntry(index)"
          >
            删除
          </button>
        </div>
      </div>
      <p v-else class="empty-text">暂无自定义字段，可按需新增。</p>
      <p v-if="errorMessage" class="error-text" role="alert">{{ errorMessage }}</p>
    </template>
  </section>
</template>

<script setup lang="ts">
import { ref, toRaw, watch } from 'vue'

interface Props {
  modelValue?: Record<string, unknown>
  readonly?: boolean
}

interface CustomFieldEntry {
  id: number
  key: string
  value: string
  originalValue: unknown
  originalDisplayValue: string
}

interface ValidationResult {
  valid: boolean
  message: string
  value: Record<string, unknown>
}

const props = withDefaults(defineProps<Props>(), {
  modelValue: () => ({}),
  readonly: false
})

const emit = defineEmits<{
  'update:modelValue': [value: Record<string, unknown>]
}>()

const entries = ref<CustomFieldEntry[]>([])
const errorMessage = ref('')
const isValid = ref(true)
let nextEntryId = 0
let lastEmittedValue: Record<string, unknown> | undefined

const formatValue = (value: unknown, visited = new Set<object>()): string => {
  if (value === null) return '空值'
  if (value === undefined) return '未设置'
  if (typeof value === 'boolean') return value ? '是' : '否'
  if (typeof value !== 'object') return String(value)
  if (visited.has(value)) return '复杂内容'

  visited.add(value)
  let result: string
  if (Array.isArray(value)) {
    result = value.length ? value.map((item) => formatValue(item, visited)).join('、') : '空列表'
  } else {
    const pairs = Object.entries(value)
    result = pairs.length
      ? pairs.map(([key, item]) => `${key}：${formatValue(item, visited)}`).join('；')
      : '空对象'
  }
  visited.delete(value)
  return result
}

const syncEntries = (value: Record<string, unknown>) => {
  entries.value = Object.entries(value).map(([key, originalValue]) => {
    const displayValue = formatValue(originalValue)
    return {
      id: ++nextEntryId,
      key,
      value: displayValue,
      originalValue,
      originalDisplayValue: displayValue
    }
  })
  errorMessage.value = ''
  isValid.value = true
}

watch(
  () => props.modelValue,
  (value) => {
    if (toRaw(value) === lastEmittedValue) return
    syncEntries(value || {})
  },
  { immediate: true }
)

const collectValue = (): ValidationResult => {
  const value: Record<string, unknown> = {}
  const names = new Set<string>()

  for (const entry of entries.value) {
    const key = entry.key.trim()
    if (!key) {
      return { valid: false, message: '自定义字段名称不能为空', value: {} }
    }
    if (names.has(key)) {
      return { valid: false, message: `自定义字段名称重复：${key}`, value: {} }
    }
    names.add(key)
    value[key] = entry.value === entry.originalDisplayValue
      ? entry.originalValue
      : entry.value.trim()
  }

  return { valid: true, message: '', value }
}

const applyValidation = (result: ValidationResult) => {
  isValid.value = result.valid
  errorMessage.value = result.message
  return result.valid
}

const publish = () => {
  const result = collectValue()
  if (!applyValidation(result)) return
  lastEmittedValue = result.value
  emit('update:modelValue', result.value)
}

const addEntry = () => {
  entries.value.push({
    id: ++nextEntryId,
    key: '',
    value: '',
    originalValue: '',
    originalDisplayValue: ''
  })
  isValid.value = false
  errorMessage.value = ''
}

const removeEntry = (index: number) => {
  entries.value.splice(index, 1)
  publish()
}

const validate = () => applyValidation(collectValue())

defineExpose({
  isValid,
  validate
})
</script>

<style scoped>
.custom-fields-editor {
  padding: 14px;
  border: 1px solid var(--ui-border, #d9dee8);
  border-radius: var(--ui-radius-md, 12px);
  background: var(--ui-surface, #fff);
}

.custom-fields-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.custom-fields-heading strong {
  color: var(--ui-text, #1f2a44);
}

.custom-fields-heading p,
.empty-text {
  margin: 4px 0 0;
  color: var(--ui-text-secondary, #687386);
  font-size: 13px;
  line-height: 1.5;
}

.add-button,
.remove-button,
.editable-row input {
  min-height: 48px;
  font: inherit;
}

.add-button,
.remove-button {
  padding: 0 14px;
  border: 1px solid var(--ui-primary, #0f766e);
  border-radius: var(--ui-radius-sm, 8px);
  background: transparent;
  color: var(--ui-primary, #0f766e);
}

.editable-list,
.readonly-list {
  display: grid;
  gap: 12px;
  margin: 14px 0 0;
}

.editable-row {
  display: grid;
  grid-template-columns: minmax(0, 0.9fr) minmax(0, 1.3fr) auto;
  align-items: end;
  gap: 10px;
}

.editable-row label {
  display: grid;
  gap: 6px;
  min-width: 0;
  color: var(--ui-text-secondary, #687386);
  font-size: 13px;
}

.editable-row input {
  width: 100%;
  min-width: 0;
  padding: 0 12px;
  border: 1px solid var(--ui-border, #d9dee8);
  border-radius: var(--ui-radius-sm, 8px);
  background: #fff;
  color: var(--ui-text, #1f2a44);
  box-sizing: border-box;
}

.editable-row input:focus {
  border-color: var(--ui-primary, #0f766e);
  outline: 2px solid color-mix(in srgb, var(--ui-primary, #0f766e) 20%, transparent);
  outline-offset: 1px;
}

.remove-button {
  border-color: var(--ui-danger, #c2413b);
  color: var(--ui-danger, #c2413b);
}

.readonly-list {
  padding: 0;
}

.readonly-row {
  display: grid;
  grid-template-columns: minmax(92px, 0.4fr) minmax(0, 1fr);
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px solid var(--ui-border, #e5e7eb);
}

.readonly-row:last-child {
  border-bottom: 0;
}

.readonly-row dt {
  color: var(--ui-text-secondary, #687386);
}

.readonly-row dd {
  min-width: 0;
  margin: 0;
  color: var(--ui-text, #1f2a44);
  overflow-wrap: anywhere;
}

.error-text {
  margin: 10px 0 0;
  color: var(--ui-danger, #c2413b);
  font-size: 14px;
  line-height: 1.5;
}

@media (max-width: 374px) {
  .custom-fields-heading,
  .editable-row {
    grid-template-columns: 1fr;
  }

  .custom-fields-heading {
    display: grid;
  }

  .add-button,
  .remove-button {
    width: 100%;
  }

  .readonly-row {
    grid-template-columns: 1fr;
    gap: 4px;
  }
}
</style>
