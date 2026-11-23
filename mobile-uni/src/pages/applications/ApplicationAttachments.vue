<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import { getDraftApplicationAttachments, type ApplicationAttachment, type AttachmentApplicationKind } from '@/api/applications'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessState from '@/components/BusinessState.vue'

const props = defineProps<{ kind: AttachmentApplicationKind; applicationId: string }>()
const attachments = ref<ApplicationAttachment[]>([])
const loading = ref(true)
const error = ref('')
const retry = ref(0)
const urls = computed(() => attachments.value.map(item => item.fileUrl))
const labels = computed(() => attachments.value.map(item => item.fileName))

watch(() => [props.kind, props.applicationId, retry.value] as const, async ([kind, applicationId], _, onCleanup) => {
  let current = true
  onCleanup(() => { current = false })
  attachments.value = []
  error.value = ''
  loading.value = true
  try {
    const items = await getDraftApplicationAttachments(kind, applicationId)
    if (current) attachments.value = items
  } catch (reason) {
    if (current) error.value = reason instanceof Error ? reason.message : '申请附件读取：加载失败'
  } finally {
    if (current) loading.value = false
  }
}, { immediate: true })
</script>

<template>
  <view class="form-card zx-card">
    <text class="form-card__title">附件</text>
    <BusinessState v-if="loading" type="loading" title="正在读取申请附件" />
    <template v-else-if="error">
      <text class="form-error">{{ error }}</text>
      <button class="mini-button" @click="retry++">重新读取附件</button>
    </template>
    <AttachmentEditor v-else-if="attachments.length" :model-value="urls" :labels="labels" disabled />
    <text v-else>暂无附件</text>
  </view>
</template>
