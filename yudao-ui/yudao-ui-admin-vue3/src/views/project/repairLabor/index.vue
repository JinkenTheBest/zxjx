<template>
  <div class="repair-labor-page">
    <header class="repair-labor-hero">
      <p class="repair-labor-eyebrow">生产执行 · 维修工费</p>
      <div class="repair-labor-title-row">
        <span class="repair-labor-icon" aria-hidden="true"><Icon icon="ep:money" :size="24" /></span>
        <div><h1>维修工费</h1><p>选择维修项目，登记普通工费并查看累计记录。</p></div>
      </div>
      <div class="repair-labor-trail" aria-hidden="true"><i></i><i></i><i></i></div>
    </header>
    <ContentWrap class="repair-labor-filter" :body-style="{ padding: '20px 22px' }">
      <div class="repair-labor-card-heading">
        <div><span>项目筛选</span><h2>选择维修项目</h2></div>
        <p>首次验收提交后，整个项目普通工费锁定</p>
      </div>
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="维修项目">
          <ProjectSelect v-model="projectId" project-type="REPAIR" placeholder="请选择或搜索维修项目" class="!w-360px max-w-full" />
        </el-form-item>
      </el-form>
      <p class="repair-labor-filter-hint">费用日期只能选择当天及以后。</p>
    </ContentWrap>
    <ContentWrap v-if="error" class="repair-labor-state"><el-alert :title="error" type="error" :closable="false" /><el-button class="mt-12px" @click="loadProject">重新加载</el-button></ContentWrap>
    <ContentWrap v-else-if="loading" class="repair-labor-state">正在读取维修项目…</ContentWrap>
    <template v-else-if="project">
      <ProjectRepairLabor :key="project.id" standalone :project-id="project.id" :project-code="project.projectCode" :project-name="project.projectName" />
    </template>
    <ContentWrap v-else><el-empty description="请选择维修项目，查看或新增工费" /></ContentWrap>
  </div>
</template>

<script setup lang="ts">
import ProjectSelect from '@/components/ProjectSelect/index.vue'
import { ProjectBaseApi, type ProjectBaseVO } from '@/api/project/base'
import ProjectRepairLabor from '../base/ProjectRepairLabor.vue'
import { normalizePositiveLong } from '@/api/project/productOutbound'
import { checkPermi } from '@/utils/permission'

defineOptions({ name: 'ProjectRepairLaborPage' })
const projectId = ref<string>()
const project = ref<ProjectBaseVO>()
const loading = ref(false)
const error = ref('')
let sequence = 0
const loadProject = async () => {
  const current = ++sequence
  const id = projectId.value
  project.value = undefined
  error.value = ''
  loading.value = !!id
  if (!id) return
  try {
    const data = await ProjectBaseApi.getProject(id)
    if (current !== sequence) return
    if (data.projectType !== 'REPAIR') {
      error.value = '维修工费查询失败：请选择维修项目'
      return
    }
    project.value = data
  } catch {
    if (current === sequence) error.value = '维修项目读取失败，请重新加载'
  } finally {
    if (current === sequence) loading.value = false
  }
}
watch(projectId, loadProject, { flush: 'sync' })
onMounted(() => {
  const route = useRoute(), sourcePath = route.fullPath
  let stop: (() => void) | undefined
  const activate = () => {
    if (stop || route.fullPath !== sourcePath) return
    stop = watch(() => route.query.sourceProjectId, value => {
      if (route.fullPath !== sourcePath || value == null) return
      sequence++; project.value = undefined; projectId.value = undefined; error.value = ''
      if (!checkPermi(['project:repair-labor:create'])) { error.value = '维修工费来源查询失败：没有查看权限'; return }
      const id = typeof value === 'string' ? normalizePositiveLong(value) : undefined
      if (!id) { error.value = '维修工费来源查询失败：来源标识无效'; return }
      projectId.value = id
    }, { immediate: true })
  }
  const deactivate = () => { stop?.(); stop = undefined; sequence++; project.value = undefined; projectId.value = undefined; loading.value = false }
  onActivated(activate); onDeactivated(deactivate); onBeforeUnmount(deactivate); activate()
})
onBeforeUnmount(() => { sequence++ })
</script>

<style scoped lang="scss">
.repair-labor-page { min-width: 0; padding: 4px 4px 28px; color: var(--ui-text); }
.repair-labor-hero { position: relative; min-height: 132px; margin-bottom: 16px; padding: 22px 24px 26px; overflow: hidden; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); box-shadow: var(--ui-shadow-card); }
.repair-labor-hero::before { position: absolute; inset: 0 auto 0 0; width: 4px; background: var(--ui-navy-900); content: ''; }
.repair-labor-eyebrow, .repair-labor-card-heading span { margin: 0; color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .14em; }
.repair-labor-title-row { display: flex; align-items: center; gap: 14px; margin-top: 8px; }
.repair-labor-icon { display: inline-flex; align-items: center; justify-content: center; flex: 0 0 48px; height: 48px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); color: var(--ui-blue-600); background: var(--ui-canvas); }
h1 { margin: 0; color: var(--ui-navy-950); font-size: 30px; line-height: 1.2; letter-spacing: -.025em; }
.repair-labor-title-row p { margin: 7px 0 0; color: var(--ui-text-secondary); font-size: 13px; line-height: 1.7; }
.repair-labor-trail { position: absolute; bottom: 8px; left: 24px; width: min(420px, 46%); height: 1px; background: var(--ui-gold-400); }
.repair-labor-trail i { position: absolute; bottom: -4px; width: 9px; height: 9px; border: 2px solid var(--ui-gold-400); border-radius: 50%; background: var(--ui-surface); }
.repair-labor-trail i:nth-child(1) { left: 0; } .repair-labor-trail i:nth-child(2) { left: 48%; } .repair-labor-trail i:nth-child(3) { right: 0; }
.repair-labor-filter { border: 1px solid var(--ui-border); border-radius: var(--ui-radius-md); box-shadow: var(--ui-shadow-card); }
.repair-labor-card-heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; margin-bottom: 18px; }
.repair-labor-card-heading h2 { margin: 4px 0 0; color: var(--ui-navy-900); font-size: 17px; }
.repair-labor-card-heading p, .repair-labor-filter-hint { margin: 0; color: var(--ui-text-secondary); font-size: 12px; }
.repair-labor-filter :deep(.el-form-item) { margin-bottom: 12px; }
@media (max-width: 1279px) { .repair-labor-page { padding: 0 0 24px; } .repair-labor-hero { padding: 20px 20px 24px; } }
@media (max-width: 960px) { .repair-labor-card-heading { align-items: flex-start; flex-direction: column; gap: 10px; } }
</style>
