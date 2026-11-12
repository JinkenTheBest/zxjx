<template>
  <section v-if="projectId && (loading || error || prepare)" class="project-technical-files" aria-label="最新技术资料">
    <header><h3>最新技术资料</h3><button type="button" :disabled="loading" @click="load">{{ error ? '重试' : '刷新资料' }}</button></header>
    <p v-if="loading">项目技术资料加载中…</p>
    <p v-else-if="error" class="project-technical-files__error" role="alert">{{ error }}</p>
    <template v-else-if="prepare">
      <ul v-if="files.length"><li v-for="file in files" :key="file.url"><a :href="safeUrl(file.url)" :title="file.name" target="_blank" rel="noopener noreferrer">{{ file.name }}</a></li></ul>
      <p v-else>当前技术准备未上传附件</p>
      <dl><template v-for="item in requirements" :key="item.label"><div v-if="item.value"><dt>{{ item.label }}</dt><dd>{{ item.value }}</dd></div></template></dl>
    </template>
  </section>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ProjectTechnicalPrepareApi, getTechnicalDrawings, type ProjectTechnicalPrepareVO, type TechnicalDrawingFile } from '@/api/project/technicalPrepare'
import request from '@/config/axios'
const props = defineProps<{ projectId?: string; refreshKey?: unknown }>()
const prepare = ref<ProjectTechnicalPrepareVO>()
const files = ref<TechnicalDrawingFile[]>([])
const loading = ref(false)
const error = ref('')
let requestId = 0
const requirements = computed(() => [
  { label: '图纸说明', value: prepare.value?.drawingDescription },
  { label: '工艺要求', value: prepare.value?.processRequirement },
  { label: '技术要求', value: prepare.value?.technicalRequirement },
  { label: '安全要求', value: prepare.value?.safetyRequirement }
])
function safeUrl(value: string) {
  try { const url = new URL(value, window.location.origin); return ['http:', 'https:'].includes(url.protocol) ? url.href : undefined } catch { return undefined }
}
async function load() {
  const current = ++requestId, id = props.projectId
  prepare.value = undefined; files.value = []; error.value = ''; loading.value = false
  if (!id) return
  loading.value = true
  try {
    const result = await ProjectTechnicalPrepareApi.getLatestByProject(id)
    if (current !== requestId || !result) return
    if (String(result.projectId) !== String(id)) throw new Error('项目响应不一致')
    const attachments = await request.get<Array<{ fileName: string; fileUrl: string }>>({ url: '/project/attachment/list', params: { objectCode: 'project_technical_prepare', bizId: result.id } })
    if (current !== requestId) return
    files.value = [...getTechnicalDrawings(result), ...attachments.map(item => ({ name: item.fileName, url: item.fileUrl }))]
    prepare.value = result
  } catch {
    if (current === requestId) error.value = '项目技术资料加载失败，请重试'
  } finally { if (current === requestId) loading.value = false }
}
watch(() => [props.projectId, props.refreshKey], load, { immediate: true, flush: 'sync' })
onBeforeUnmount(() => { requestId++ })
</script>
<style scoped>
.project-technical-files { margin-top: 16px; padding: 16px; border: 1px solid var(--ui-border, #dde5ef); border-radius: 12px; background: var(--ui-surface, #fff); color: var(--ui-text, #102a4c); }
.project-technical-files header { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
.project-technical-files h3 { margin: 0; font-size: 15px; }
.project-technical-files button { border: 0; background: transparent; color: var(--ui-blue-600, #176b57); cursor: pointer; }
.project-technical-files ul { display: grid; gap: 8px; margin: 12px 0; padding: 0; list-style: none; }
.project-technical-files li { min-width: 0; }
.project-technical-files a { display: block; overflow: hidden; color: var(--ui-blue-600, #176b57); text-overflow: ellipsis; white-space: nowrap; }
.project-technical-files dl { margin: 12px 0 0; }
.project-technical-files dl > div { margin-top: 8px; }
.project-technical-files dt { color: var(--ui-text-secondary, #60738d); font-size: 12px; }
.project-technical-files dd { margin: 4px 0 0; white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.6; }
.project-technical-files p { margin: 12px 0 0; font-size: 13px; }
.project-technical-files__error { color: #b42318; }
</style>
