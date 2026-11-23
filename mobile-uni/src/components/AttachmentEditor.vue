<script setup lang="ts">
import { computed, ref } from 'vue'
// #ifdef H5
import { onBeforeUnmount } from 'vue'
import { downloadContractAttachment } from '@/platform/files'
// #endif

import { previewDocument, previewImages, uploadAttachment } from '@/platform/files'
import { apiUrl } from '@/platform/request'
import { createRequestId } from '@/domain/businessDisplay'

const props = withDefaults(defineProps<{
  modelValue: string[]
  disabled?: boolean
  maxCount?: number
  directory?: string
  labels?: string[]
  addLabel?: string
  utf8TextPreview?: boolean
  allowDownload?: boolean
  uniqueDirectory?: boolean
}>(), { disabled: false, maxCount: 9, directory: 'project/contract', labels: () => [], addLabel: '添加附件' })

const emit = defineEmits<{ (event: 'update:modelValue', value: string[]): void }>()
const busy = ref(false)
const error = ref('')
const valid = computed(() => !error.value)
defineExpose({ busy, valid })

type ChosenAttachment = { path: string; name: string }

const normalizeChosen = (value: unknown): ChosenAttachment[] => {
  const values = Array.isArray(value) ? value : [value]
  return values.flatMap((item) => {
    if (!item || typeof item !== 'object') return []
    const candidate = item as { path?: unknown; name?: unknown }
    if (typeof candidate.path !== 'string' || !candidate.path) return []
    return [{ path: candidate.path, name: typeof candidate.name === 'string' && candidate.name ? candidate.name : '附件' }]
  })
}

const uploadChosen = async (files: ChosenAttachment[]) => {
  if (!files.length || busy.value) return
  busy.value = true
  error.value = ''
  const uploaded = [...props.modelValue]
  const initialCount = uploaded.length
  const failures: string[] = []
  try {
    for (const file of files.slice(0, props.maxCount - uploaded.length)) {
      try {
        const directory = props.uniqueDirectory ? `${props.directory}/${createRequestId('attachment')}` : props.directory
        const result = await uploadAttachment(apiUrl('/infra/file/upload'), file.path, file.name, { directory })
        uploaded.push(result.url)
      } catch (reason) {
        const message = reason instanceof Error ? reason.message : '附件上传：上传失败，请重试'
        failures.push(`${file.name}：${message}`)
      }
    }
    if (uploaded.length > initialCount) emit('update:modelValue', uploaded)
    error.value = failures.join('\n')
  } finally {
    busy.value = false
  }
}

const choose = () => {
  if (props.disabled || busy.value || props.modelValue.length >= props.maxCount) return
  // #ifdef H5
  uni.chooseFile({
    count: props.maxCount - props.modelValue.length,
    success: (result) => void uploadChosen(normalizeChosen(result.tempFiles))
  })
  // #endif
  // #ifdef MP-WEIXIN
  uni.chooseMessageFile({
    count: props.maxCount - props.modelValue.length,
    type: 'all',
    success: (result) => void uploadChosen(normalizeChosen(result.tempFiles))
  })
  // #endif
}

const remove = (index: number) => {
  if (busy.value) return
  emit('update:modelValue', props.modelValue.filter((_, current) => current !== index))
}
const isImage = (url: string) => /\.(png|jpe?g|gif|webp|bmp)(\?|$)/i.test(url)
const preview = async (url: string) => {
  try {
    if (isImage(url)) previewImages(props.modelValue.filter(isImage), url)
    else await previewDocument(url, props.utf8TextPreview)
  } catch (reason) {
    uni.showToast({ title: reason instanceof Error ? reason.message : '附件预览：打开失败', icon: 'none' })
  }
}

// #ifdef H5
const downloading = ref(false)
let mounted = true
onBeforeUnmount(() => { mounted = false })

const download = async (url: string) => {
  if (!props.allowDownload || downloading.value) return
  downloading.value = true
  try {
    await downloadContractAttachment(url, () => mounted && props.modelValue.includes(url))
  } catch (reason) {
    if (mounted) uni.showToast({ title: reason instanceof Error ? reason.message : '合同附件下载：下载失败', icon: 'none' })
  } finally {
    downloading.value = false
  }
}
// #endif
</script>

<template>
  <view class="attachment-editor">
    <view v-for="(url, index) in modelValue" :key="`${url}-${index}`" class="attachment-row">
      <button class="attachment-name" @click="preview(url)">{{ labels[index] || `附件 ${index + 1}` }}</button>
      <!-- #ifdef H5 -->
      <button v-if="allowDownload" class="attachment-download" :disabled="downloading" @click="download(url)">下载</button>
      <!-- #endif -->
      <button v-if="!disabled" class="attachment-remove" :disabled="busy" @click="remove(index)">移除</button>
    </view>
    <button v-if="!disabled && modelValue.length < maxCount" class="attachment-add zx-pressable" :disabled="busy" @click="choose">{{ busy ? '上传中…' : `+ ${addLabel}` }}</button>
    <text v-if="error" class="attachment-error" role="alert">{{ error }}</text>
  </view>
</template>

<style scoped>
.attachment-editor{display:flex;flex-direction:column;gap:12rpx}.attachment-row{display:flex;align-items:center;gap:12rpx}.attachment-name{min-width:0;height:68rpx;flex:1;margin:0;padding:0 18rpx;border:1rpx solid var(--zx-color-border);border-radius:14rpx;background:#fff;color:var(--zx-color-primary-dark);font-size:23rpx;line-height:66rpx;text-align:left;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.attachment-remove{height:68rpx;margin:0;padding:0 18rpx;border-radius:14rpx;background:var(--zx-color-danger-soft);color:var(--zx-color-danger);font-size:21rpx;line-height:68rpx}.attachment-add{height:72rpx;margin:0;border:1rpx dashed rgba(19,138,114,.45);border-radius:16rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:23rpx;line-height:70rpx}.attachment-error{color:var(--zx-color-danger);font-size:21rpx;line-height:1.5}
.attachment-error {
  white-space: pre-wrap;
  overflow-wrap: break-word;
}
.attachment-download {
  flex-shrink: 0;
  height: 68rpx;
  margin: 0;
  padding: 0 18rpx;
  border-radius: 14rpx;
  background: var(--zx-color-primary-soft);
  color: var(--zx-color-primary-dark);
  font-size: 21rpx;
  line-height: 68rpx;
}
</style>
