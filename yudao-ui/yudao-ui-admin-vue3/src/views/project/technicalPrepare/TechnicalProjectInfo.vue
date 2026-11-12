<template>
  <section v-if="projectId" class="technical-project-info" aria-label="项目资料">
    <p v-if="loading">项目资料加载中…</p>
    <p v-else-if="error" class="technical-project-info__error">{{ error }} <button type="button" @click="load">重试</button></p>
    <dl v-else-if="project">
      <div v-for="item in fields" :key="item.label"><dt>{{ item.label }}</dt><dd :title="String(item.value ?? '—')">{{ item.value ?? '—' }}</dd></div>
    </dl>
    <p v-if="project?.projectType === 'REPAIR'" class="technical-project-info__note">维修技术资料仅供参考，不影响项目流转。</p>
  </section>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ProjectBaseApi, type ProjectBaseVO } from '@/api/project/base'
const props = defineProps<{ projectId?: string }>()
const project = ref<ProjectBaseVO>()
const loading = ref(false)
const error = ref('')
let requestId = 0
const fields = computed(() => [
  { label: '项目编号', value: project.value?.projectCode },
  { label: '项目名称', value: project.value?.projectName },
  { label: '项目类型', value: project.value?.projectType === 'REPAIR' ? '维修项目' : project.value?.projectType === 'PROCESS' ? '加工项目' : '—' },
  { label: '客户', value: project.value?.customerName },
  { label: '数量', value: project.value?.productQty }
])
async function load() {
  const current = ++requestId
  const id = props.projectId
  project.value = undefined; error.value = ''; loading.value = false
  if (!id) return
  loading.value = true
  try {
    const result = await ProjectBaseApi.getProject(id)
    if (current !== requestId) return
    if (!result || String(result.id) !== String(id)) throw new Error('项目响应不一致')
    project.value = result
  } catch {
    if (current === requestId) error.value = '技术准备项目资料加载失败，请重试'
  } finally {
    if (current === requestId) loading.value = false
  }
}
watch(() => props.projectId, load, { immediate: true, flush: 'sync' })
onBeforeUnmount(() => { requestId++ })
</script>
<style scoped>
.technical-project-info { margin-top: 12px; padding: 12px 14px; border: 1px solid var(--ui-border, #dde5ef); border-radius: 10px; background: var(--ui-canvas, #f4f7fb); }
.technical-project-info dl { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px 16px; margin: 0; }
.technical-project-info dl > div { min-width: 0; }
.technical-project-info dt { color: var(--ui-text-secondary, #60738d); font-size: 12px; }
.technical-project-info dd { overflow: hidden; margin: 4px 0 0; color: var(--ui-text, #102a4c); text-overflow: ellipsis; white-space: nowrap; }
.technical-project-info p { margin: 0; font-size: 13px; }
.technical-project-info .technical-project-info__note { margin-top: 10px; color: var(--ui-text-secondary, #60738d); }
.technical-project-info__error { color: #b42318; }
.technical-project-info button { border: 0; background: transparent; color: inherit; text-decoration: underline; cursor: pointer; }
</style>
