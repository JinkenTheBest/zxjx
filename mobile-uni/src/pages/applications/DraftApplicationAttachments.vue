<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import {
  createDraftApplicationAttachment, deleteDraftApplicationAttachment, getDraftApplicationAttachments,
  type ApplicationAttachment, type AttachmentApplicationKind, type DraftApplicationAttachment
} from '@/api/applications'
import { previewDocument, previewImages, uploadAttachment } from '@/platform/files'
import { apiUrl } from '@/platform/request'
import { createRequestId } from '@/domain/businessDisplay'

const props = defineProps<{ kind: AttachmentApplicationKind; applicationId: string; disabled?: boolean }>()
const existing = ref<DraftApplicationAttachment[]>([])
const pending = ref<ApplicationAttachment[]>([])
const removed = ref<DraftApplicationAttachment[]>([])
const loading = ref(false)
const uploading = ref(false)
const choosing = ref(false)
const error = ref('')
const loadError = ref('')
const busy = computed(() => loading.value || uploading.value || choosing.value)
const valid = computed(() => !loadError.value && !error.value)
let sequence = 0

const load = async () => {
  const current = ++sequence
  if (!props.applicationId) return
  loading.value = true
  loadError.value = ''
  try {
    const rows = await getDraftApplicationAttachments(props.kind, props.applicationId)
    if (current === sequence) existing.value = rows
  } catch (reason) {
    if (current === sequence) loadError.value = reason instanceof Error ? reason.message : '申请附件读取失败，请重试'
  } finally {
    if (current === sequence) loading.value = false
  }
}
watch(() => [props.kind, props.applicationId] as const, ([, id], previous) => {
  // 新建单保存后保留待关联文件，已有单进入编辑时读取原附件。
  if (id && (!previous || previous[1])) void load()
}, { immediate: true })

const upload = async (files: unknown) => {
  if (props.disabled || busy.value) return
  const selected = Array.isArray(files) ? files : []
  if (!selected.length) return
  error.value = ''
  uploading.value = true
  const failures: string[] = []
  try {
    for (const item of selected) {
      const file = item as { path?: unknown; name?: unknown }
      if (typeof file.path !== 'string' || !file.path || typeof file.name !== 'string' || !file.name.trim()) {
        failures.push('选取的文件缺少名称或地址')
        continue
      }
      try {
        const directory = `project/application/${createRequestId('attachment')}`
        const result = await uploadAttachment(apiUrl('/infra/file/upload'), file.path, file.name, { directory })
        const previouslyRemoved = removed.value.find(row => row.fileUrl === result.url)
        if (previouslyRemoved) {
          removed.value = removed.value.filter(row => row.id !== previouslyRemoved.id)
          existing.value.push(previouslyRemoved)
        } else if (!pending.value.some(row => row.fileUrl === result.url) && !existing.value.some(row => row.fileUrl === result.url)) {
          pending.value.push({ fileName: result.name, fileUrl: result.url })
        }
      } catch (reason) {
        failures.push(reason instanceof Error ? reason.message : `${file.name}上传失败`)
      }
    }
    error.value = failures.join('；')
  } finally {
    uploading.value = false
  }
}
const choose = () => {
  if (props.disabled || busy.value) return
  choosing.value = true
  // #ifdef H5
  uni.chooseFile({ count: 9, success: result => { choosing.value = false; void upload(result.tempFiles) },
    fail: () => { choosing.value = false } })
  // #endif
  // #ifdef MP-WEIXIN
  uni.chooseMessageFile({ count: 9, type: 'all', success: result => { choosing.value = false; void upload(result.tempFiles) },
    fail: () => { choosing.value = false } })
  // #endif
}
const removeExisting = (item: DraftApplicationAttachment) => {
  if (props.disabled || busy.value) return
  existing.value = existing.value.filter(row => row.id !== item.id)
  removed.value.push(item)
}
const removePending = (index: number) => {
  if (!props.disabled && !busy.value) pending.value.splice(index, 1)
}
const preview = async (file: ApplicationAttachment) => {
  try {
    if (/\.(png|jpe?g|gif|webp|bmp)(\?|$)/i.test(file.fileUrl)) previewImages([file.fileUrl])
    else await previewDocument(file.fileUrl)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '附件预览失败'
  }
}
const flush = async (id: string) => {
  if (busy.value) throw new Error('申请附件保存：附件正在处理，请稍后重试')
  if (loadError.value) throw new Error('申请附件保存：请先重新读取原附件')
  if (error.value) throw new Error('申请附件保存：请先处理附件错误')
  while (pending.value.length) {
    const file = pending.value[0]
    const attachmentId = await createDraftApplicationAttachment(props.kind, id, file)
    existing.value.push({ ...file, id: attachmentId })
    pending.value.shift()
  }
  while (removed.value.length) {
    const item = removed.value[0]
    try {
      await deleteDraftApplicationAttachment(item.id)
    } catch (reason) {
      // 请求可能在服务端成功后断线，只有重新读取确认不存在才视作删除完成。
      const current = await getDraftApplicationAttachments(props.kind, id)
      if (current.some(row => row.id === item.id)) throw reason
    }
    removed.value.shift()
  }
}
const snapshot = (): ApplicationAttachment[] => {
  if (busy.value || !valid.value) throw new Error('申请附件保存：请先完成附件处理')
  return pending.value.map(file => ({ ...file }))
}
onBeforeUnmount(() => { sequence++ })
defineExpose({ busy, valid, flush, snapshot })
</script>

<template>
  <view class="form-card zx-card">
    <text class="form-card__title">附件</text>
    <text v-if="loading" class="attachment-note">正在读取附件…</text>
    <template v-else-if="loadError">
      <text class="form-error">{{ loadError }}</text>
      <button class="mini-button" :disabled="disabled" @click="load">重新读取附件</button>
    </template>
    <template v-else>
      <view v-for="item in existing" :key="item.id" class="attachment-row">
        <button class="attachment-name" @click="preview(item)">{{ item.fileName }}</button>
        <button class="mini-button" :disabled="disabled || busy" @click="removeExisting(item)">移除</button>
      </view>
      <view v-for="(item, index) in pending" :key="item.fileUrl" class="attachment-row">
        <button class="attachment-name" @click="preview(item)">{{ item.fileName }}</button>
        <button class="mini-button" :disabled="disabled || busy" @click="removePending(index)">移除</button>
      </view>
      <button class="mini-button attachment-add" :disabled="disabled || busy" @click="choose">{{ uploading ? '上传中…' : '添加附件' }}</button>
      <text v-if="removed.length" class="attachment-note">移除操作将在保存草稿时生效。</text>
      <view v-if="error"><text class="form-error">{{ error }}</text><button class="mini-button" :disabled="disabled" @click="error = ''">关闭提示</button></view>
    </template>
  </view>
</template>

<style scoped>
.attachment-row{display:flex;align-items:center;gap:16rpx;margin-top:18rpx}
.attachment-name{min-width:0;flex:1;margin:0;padding:0 18rpx;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;text-align:left;background:#fff;border:1rpx solid var(--zx-color-border);border-radius:14rpx;color:var(--zx-color-primary-dark);font-size:24rpx;line-height:68rpx}
.attachment-add{margin-top:18rpx}
.attachment-note{display:block;margin-top:14rpx;color:var(--zx-color-muted);font-size:23rpx}
</style>
