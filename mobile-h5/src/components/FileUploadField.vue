<template>
  <section
    class="file-upload-field"
    :data-readonly="readonly || undefined"
    :data-disabled="disabled || undefined"
    :aria-busy="busy ? 'true' : undefined"
    :aria-label="label"
  >
    <div class="file-upload-heading">
      <div class="file-upload-heading__copy">
        <strong>{{ label }}</strong>
        <p v-if="hint">{{ hint }}</p>
      </div>

      <button
        v-if="!readonly"
        type="button"
        class="file-upload-select"
        data-test="file-upload-select"
        data-testid="file-upload-select"
        :disabled="disabled || busy || !canSelect"
        @click="openPicker"
      >
        选择文件
      </button>
    </div>

    <input
      ref="fileInput"
      class="file-upload-input"
      type="file"
      :accept="accept"
      :capture="capture"
      :multiple="multiple"
      :disabled="disabled || busy"
      @change="handleFileChange"
    />

    <ul v-if="items.length" class="file-upload-list">
      <li
        v-for="(item, index) in items"
        :key="item.id"
        class="file-upload-item"
        :data-status="item.status"
        :data-test="`file-upload-item-${index + 1}`"
        :data-testid="`file-upload-item-${index + 1}`"
      >
        <div class="file-upload-item__icon" aria-hidden="true">{{ item.status === 'error' ? '!' : '文' }}</div>

        <div class="file-upload-item__body">
          <strong class="file-upload-item__name" :title="item.name">{{ item.name }}</strong>
          <span v-if="item.size !== undefined" class="file-upload-item__meta">
            {{ formatFileSize(item.size) }}
          </span>

          <div
            v-if="item.status === 'uploading'"
            class="file-upload-progress"
            role="progressbar"
            aria-label="文件上传进度"
            :aria-valuenow="item.progress"
            aria-valuemin="0"
            aria-valuemax="100"
          >
            <span :style="{ width: `${item.progress}%` }"></span>
          </div>

          <span v-if="item.status === 'uploading'" class="file-upload-item__status">
            上传中 {{ item.progress }}%
          </span>
          <span v-else-if="item.status === 'success'" class="file-upload-item__status is-success">
            已上传
          </span>
          <p v-else class="file-upload-item__error" role="alert">{{ item.error }}</p>
        </div>

        <div v-if="item.status === 'success' || (!readonly && item.status === 'error')" class="file-upload-item__actions">
          <a
            v-if="item.status === 'success' && safeUrl(item.url)"
            class="file-upload-action"
            data-test="file-upload-preview"
            data-testid="file-upload-preview"
            :href="safeUrl(item.url)"
            target="_blank"
            rel="noopener noreferrer"
          >预览</a>
          <button
            v-if="item.status === 'error' && item.retryable"
            type="button"
            class="file-upload-action"
            data-test="file-upload-retry"
            data-testid="file-upload-retry"
            :disabled="disabled || busy"
            @click="retryItem(item)"
          >重试</button>
          <button
            v-if="!readonly && (item.status === 'error' || item.status === 'success')"
            type="button"
            class="file-upload-action file-upload-action--danger"
            data-test="file-upload-remove"
            data-testid="file-upload-remove"
            :disabled="disabled || busy"
            @click="removeItem(item)"
          >移除</button>
        </div>
      </li>
    </ul>

    <p v-else class="file-upload-empty">暂无文件</p>

    <p v-if="constraintError" class="file-upload-error" role="alert">{{ constraintError }}</p>
    <p v-if="!readonly && !constraintError && !items.length && !hint" class="file-upload-note">
      请选择需要上传的文件
    </p>
  </section>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'

type UploadHandler = (file: File, onProgress: (percent: number) => void) => Promise<string>
type UploadItemStatus = 'uploading' | 'success' | 'error'

interface FileUploadFieldProps {
  modelValue?: string[]
  upload?: UploadHandler
  multiple?: boolean
  maxCount?: number
  /** Maximum file size in bytes. */
  maxSize?: number
  accept?: string
  capture?: boolean | 'user' | 'environment'
  readonly?: boolean
  disabled?: boolean
  label?: string
  hint?: string
}

interface UploadItem {
  id: number
  file?: File
  name: string
  size?: number
  type?: string
  status: UploadItemStatus
  progress: number
  url?: string
  error?: string
  retryable: boolean
}

const props = withDefaults(defineProps<FileUploadFieldProps>(), {
  modelValue: () => [],
  multiple: false,
  accept: '*/*',
  capture: undefined,
  readonly: false,
  disabled: false,
  label: '附件'
})

const emit = defineEmits<{
  'update:modelValue': [value: string[]]
}>()

const fileInput = ref<HTMLInputElement>()
const items = ref<UploadItem[]>([])
const activeUploads = ref(0)
const previousSingleItem = ref<UploadItem | null>(null)
const pendingExternalUrls = ref<string[] | null>(null)
const lastEmittedUrls = ref<string[] | null>(null)
let nextItemId = 0

const busy = computed(() => activeUploads.value > 0)
const maxCountValue = computed(() => {
  if (!props.multiple) return 1
  if (props.maxCount === undefined || !Number.isFinite(props.maxCount)) return Number.POSITIVE_INFINITY
  return Math.max(1, Math.floor(props.maxCount))
})
const successfulItems = computed(() => items.value.filter((item) => item.status === 'success' && item.url))
const currentUrls = computed(() => successfulItems.value.map((item) => item.url as string))
const hasErrors = computed(() => items.value.some((item) => item.status === 'error'))
const countIsValid = computed(() => items.value.length <= maxCountValue.value)
const valid = computed(() => !busy.value && !hasErrors.value && countIsValid.value)
const canSelect = computed(() => props.multiple
  ? items.value.length < maxCountValue.value
  : true)
const constraintError = computed(() => {
  if (!countIsValid.value) return `最多可上传 ${maxCountValue.value} 个文件`
  return ''
})

const sameUrls = (left: string[], right: string[]) => left.length === right.length
  && left.every((url, index) => url === right[index])

const normalizeUrls = (value: string[] | undefined) => (value || [])
  .filter((url): url is string => typeof url === 'string' && url.trim().length > 0)
  .map((url) => url.trim())

const fileNameFromUrl = (url: string, index: number) => {
  try {
    const parsed = new URL(url, typeof window === 'undefined' ? 'http://localhost' : window.location.origin)
    const name = decodeURIComponent(parsed.pathname.split('/').pop() || '').trim()
    return name || `文件 ${index + 1}`
  } catch {
    return `文件 ${index + 1}`
  }
}

const syncFromModel = (urls: string[]) => {
  items.value = urls.map((url, index) => ({
    id: ++nextItemId,
    name: fileNameFromUrl(url, index),
    status: 'success',
    progress: 100,
    url,
    retryable: false
  }))
  previousSingleItem.value = null
  lastEmittedUrls.value = [...urls]
}

watch(
  () => props.modelValue,
  (value) => {
    const urls = normalizeUrls(value)
    if (sameUrls(urls, currentUrls.value)) {
      lastEmittedUrls.value = [...urls]
      return
    }
    if (busy.value) {
      pendingExternalUrls.value = urls
      return
    }
    if (lastEmittedUrls.value && sameUrls(urls, lastEmittedUrls.value)) return
    syncFromModel(urls)
  },
  { immediate: true }
)

watch(busy, (isBusy) => {
  if (isBusy || !pendingExternalUrls.value) return
  const urls = pendingExternalUrls.value
  pendingExternalUrls.value = null
  if (!sameUrls(urls, currentUrls.value)) syncFromModel(urls)
})

const formatFileSize = (size: number) => {
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${Math.round(size / 1024)} KB`
  if (size < 1024 * 1024 * 1024) return `${(size / (1024 * 1024)).toFixed(1)} MB`
  return `${(size / (1024 * 1024 * 1024)).toFixed(1)} GB`
}

const safeUrl = (value: string | undefined) => {
  if (!value?.trim()) return ''
  try {
    const parsed = new URL(value.trim(), typeof window === 'undefined' ? 'http://localhost' : window.location.origin)
    return ['http:', 'https:', 'blob:'].includes(parsed.protocol) ? parsed.href : ''
  } catch {
    return ''
  }
}

const getErrorMessage = (error: unknown) => error instanceof Error && error.message.trim()
  ? error.message
  : '文件上传失败，请重试'

const acceptFile = (file: File) => {
  const acceptedTypes = props.accept.split(',').map((entry) => entry.trim().toLowerCase()).filter(Boolean)
  if (!acceptedTypes.length || acceptedTypes.includes('*/*')) return true

  const fileName = file.name.toLowerCase()
  const fileType = file.type.toLowerCase()
  return acceptedTypes.some((acceptedType) => {
    if (acceptedType.startsWith('.')) return fileName.endsWith(acceptedType)
    if (acceptedType.endsWith('/*')) return fileType.startsWith(acceptedType.slice(0, -1))
    return fileType === acceptedType
  })
}

const validationError = (file: File) => {
  if (!acceptFile(file)) return '文件类型不符合要求'
  if (props.maxSize !== undefined && Number.isFinite(props.maxSize) && file.size > props.maxSize) {
    return `文件不能超过 ${formatFileSize(props.maxSize)}`
  }
  return ''
}

const createUploadItem = (file: File): UploadItem => {
  const noUploadHandler = !props.upload
  const error = validationError(file) || (noUploadHandler ? '当前组件未配置上传处理器，无法上传文件' : '')
  // 异步上传持有的也必须是响应式对象，否则后续照片完成时不会刷新 currentUrls。
  return reactive<UploadItem>({
    id: ++nextItemId,
    file,
    name: file.name || '未命名文件',
    size: file.size,
    type: file.type,
    status: error ? 'error' : 'uploading',
    progress: 0,
    error: error || undefined,
    retryable: noUploadHandler
  })
}

const createLimitErrorItem = (file: File): UploadItem => ({
  id: ++nextItemId,
  file,
  name: file.name || '未命名文件',
  size: file.size,
  type: file.type,
  status: 'error',
  progress: 0,
  error: `最多可上传 ${maxCountValue.value} 个文件`,
  retryable: false
})

const emitUrls = (urls = currentUrls.value) => {
  const nextUrls = [...urls]
  lastEmittedUrls.value = nextUrls
  emit('update:modelValue', nextUrls)
}

const uploadItem = async (item: UploadItem) => {
  if (!item.file) return
  const upload = props.upload
  if (!upload) {
    item.status = 'error'
    item.error = '当前组件未配置上传处理器，无法上传文件'
    item.retryable = true
    return
  }
  activeUploads.value += 1
  item.status = 'uploading'
  item.error = undefined
  item.progress = 0
  try {
    const url = await upload(item.file, (progress) => {
      if (item.status !== 'uploading') return
      item.progress = Number.isFinite(progress) ? Math.min(100, Math.max(0, Math.round(progress))) : 0
    })
    if (typeof url !== 'string' || !url.trim()) throw new Error('上传未返回文件地址，请重试')
    const normalizedUrl = url.trim()
    if (!safeUrl(normalizedUrl)) throw new Error('上传返回的文件地址无效，请重试')
    item.url = normalizedUrl
    item.progress = 100
    item.status = 'success'
    item.retryable = false
    if (!props.multiple) previousSingleItem.value = null
    emitUrls()
  } catch (error) {
    item.status = 'error'
    item.error = getErrorMessage(error)
    item.retryable = true
  } finally {
    activeUploads.value -= 1
  }
}

const openPicker = () => {
  if (props.disabled || props.readonly || busy.value || !canSelect.value) return
  fileInput.value?.click()
}

const handleFileChange = (event: Event) => {
  const input = event.target as HTMLInputElement
  const selectedFiles = Array.from(input.files || [])
  input.value = ''
  if (props.disabled || props.readonly || busy.value || !selectedFiles.length) return

  if (!props.multiple) {
    previousSingleItem.value = items.value[0]?.status === 'success' ? items.value[0] : null
    const item = createUploadItem(selectedFiles[0])
    items.value = [item]
    if (item.status === 'uploading') void uploadItem(item)
    return
  }

  const availableCount = Math.max(0, maxCountValue.value - items.value.length)
  selectedFiles.forEach((file, index) => {
    const item = index < availableCount ? createUploadItem(file) : createLimitErrorItem(file)
    items.value.push(item)
    if (item.status === 'uploading') void uploadItem(item)
  })
}

const retryItem = (item: UploadItem) => {
  if (props.disabled || props.readonly || busy.value || item.status !== 'error' || !item.file) return
  if (!props.upload) {
    item.error = '当前组件未配置上传处理器，无法重试'
    item.retryable = true
    return
  }
  const error = validationError(item.file)
  if (error) {
    item.error = error
    return
  }
  void uploadItem(item)
}

const removeItem = (item: UploadItem) => {
  if (props.disabled || props.readonly || busy.value) return
  const index = items.value.indexOf(item)
  if (index < 0) return
  items.value.splice(index, 1)
  if (!props.multiple && previousSingleItem.value) {
    items.value = [previousSingleItem.value]
    previousSingleItem.value = null
  }
  emitUrls()
}

defineExpose({ busy, valid })
</script>

<style scoped>
.file-upload-field {
  padding: 14px;
  border: 1px solid var(--ui-border, #dde5ef);
  border-radius: var(--ui-radius-lg, 16px);
  background: var(--ui-surface, #fff);
  box-shadow: var(--ui-shadow-card, 0 2px 8px rgb(14 42 82 / 6%));
}

.file-upload-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.file-upload-heading__copy {
  min-width: 0;
}

.file-upload-heading strong {
  color: var(--ui-text, #102a4c);
  font-size: 15px;
  line-height: 1.4;
}

.file-upload-heading p,
.file-upload-note,
.file-upload-empty {
  margin: 4px 0 0;
  color: var(--ui-text-secondary, #60738d);
  font-size: 13px;
  line-height: 1.5;
}

.file-upload-select,
.file-upload-action {
  display: inline-flex;
  min-height: 44px;
  align-items: center;
  justify-content: center;
  padding: 0 12px;
  border: 1px solid rgb(40 120 232 / 32%);
  border-radius: var(--ui-radius-sm, 8px);
  color: var(--ui-blue-600, #2878e8);
  background: rgb(247 250 255 / 92%);
  font: 700 13px/1 var(--ui-font-body, sans-serif);
  text-decoration: none;
  touch-action: manipulation;
  transition: background-color var(--ui-motion-fast, 160ms) var(--ui-ease-out, ease),
    border-color var(--ui-motion-fast, 160ms) var(--ui-ease-out, ease),
    opacity var(--ui-motion-fast, 160ms) var(--ui-ease-out, ease);
}

.file-upload-select:disabled,
.file-upload-action:disabled {
  cursor: not-allowed;
  opacity: 0.58;
}

.file-upload-input {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0 0 0 0);
  clip-path: inset(50%);
  white-space: nowrap;
}

.file-upload-list {
  display: grid;
  gap: 8px;
  margin: 14px 0 0;
  padding: 0;
  list-style: none;
}

.file-upload-item {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  padding: 10px;
  border: 1px solid var(--ui-border, #dde5ef);
  border-radius: var(--ui-radius-sm, 8px);
  background: #fbfdff;
}

.file-upload-item[data-status="error"] {
  border-color: rgb(227 73 73 / 28%);
  background: #fff7f7;
}

.file-upload-item__icon {
  display: grid;
  flex: 0 0 auto;
  width: 36px;
  height: 36px;
  place-items: center;
  border-radius: 10px;
  color: var(--ui-blue-600, #2878e8);
  background: rgb(40 120 232 / 10%);
  font-size: 13px;
  font-weight: 800;
}

.file-upload-item[data-status="error"] .file-upload-item__icon {
  color: var(--ui-danger, #e34949);
  background: rgb(227 73 73 / 12%);
}

.file-upload-item__body {
  display: grid;
  flex: 1 1 auto;
  gap: 3px;
  min-width: 0;
}

.file-upload-item__name {
  overflow: hidden;
  color: var(--ui-text, #102a4c);
  font-size: 13px;
  line-height: 1.4;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.file-upload-item__meta,
.file-upload-item__status {
  color: var(--ui-text-secondary, #60738d);
  font-size: 11px;
  line-height: 1.4;
}

.file-upload-item__status.is-success {
  color: var(--ui-success, #1f9d6a);
}

.file-upload-item__error,
.file-upload-error {
  margin: 0;
  color: var(--ui-danger, #e34949);
  font-size: 12px;
  line-height: 1.45;
}

.file-upload-progress {
  height: 5px;
  overflow: hidden;
  border-radius: 999px;
  background: #e8eef6;
}

.file-upload-progress span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, var(--ui-blue-500, #3488f4), var(--ui-blue-600, #2878e8));
  transition: width var(--ui-motion-fast, 160ms) var(--ui-ease-out, ease);
}

.file-upload-item__actions {
  display: flex;
  flex: 0 0 auto;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 6px;
}

.file-upload-action--danger {
  border-color: rgb(227 73 73 / 28%);
  color: var(--ui-danger, #e34949);
  background: #fff;
}

.file-upload-empty {
  padding: 16px 0 2px;
  text-align: center;
}

.file-upload-error {
  margin-top: 10px;
}

.file-upload-note {
  margin-top: 10px;
}

@media (max-width: 374px) {
  .file-upload-heading,
  .file-upload-item {
    align-items: stretch;
    flex-direction: column;
  }

  .file-upload-select,
  .file-upload-item__actions,
  .file-upload-action {
    width: 100%;
  }

  .file-upload-item__actions {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (prefers-reduced-motion: reduce) {
  .file-upload-select,
  .file-upload-action,
  .file-upload-progress span {
    transition: none;
  }
}
</style>
