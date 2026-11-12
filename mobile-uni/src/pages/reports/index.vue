<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { onHide, onShow, onUnload } from '@dcloudio/uni-app'
import { getReportDefinitions, queryProjectReport, type ReportDefinition, type ReportFilter, type ReportQuery, type ReportResult as Result, type ReportSort } from '@/api/report'
import PageHeader from '@/components/PageHeader.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import { today } from '@/domain/businessDisplay'
import { canAccessProjectReports } from '@/domain/businessMenuCatalog'
import { visibleReports } from '@/domain/reportCatalog'
import { buildReportQuery, isReportField } from '@/domain/reportQuery'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { exportProjectReport } from '@/platform/reportExport'
import { authState } from '@/stores/auth'
import ReportCriteria from './ReportCriteria.vue'
import ReportResult from './ReportResult.vue'
import ReportChart from './ReportChart.vue'
import CompanyCostOverview from '@/components/CompanyCostOverview.vue'
const reportScope = ref<'project' | 'company'>('project')
const canCompany = computed(() => { authState.permissions; authState.ready; return decidePermission('project:company-cost:query') === 'allowed' })

const definitions = ref<ReportDefinition[]>([]), selectedCode = ref(''), result = ref<Result>()
const projectId = ref('')
const filters = ref<ReportFilter[]>([]), groupBy = ref<string[]>([]), sorts = ref<ReportSort[]>([]), asOfDate = ref(today())
const loading = ref(false), definitionsLoading = ref(false), exporting = ref(false), allowed = ref(false), error = ref(''), exportError = ref('')
const permissionRevision = ref(0)
const reports = computed(() => visibleReports(definitions.value))
const selected = computed(() => reports.value.find(item => item.reportCode === selectedCode.value))
const options = computed(() => reports.value.map(item => ({ value: item.reportCode, label: `${item.category} · ${item.name}` })))
const canExport = computed(() => { permissionRevision.value; return allowed.value && decidePermission('project:report:export') === 'allowed' })
let generation = 0, exportGeneration = 0, active = false, disposed = false
let accessToken = authState.token
const currentAccess = () => active && !disposed && canAccessProjectReports(authState.menus)
const syncAccess = () => {
  permissionRevision.value++
  allowed.value = canAccessProjectReports(authState.menus)
  const sessionChanged = accessToken !== authState.token
  accessToken = authState.token
  if (!allowed.value || !authState.token || sessionChanged) {
    generation++; exportGeneration++; definitions.value = []; selectedCode.value = ''; result.value = undefined
    projectId.value = ''; filters.value = []; groupBy.value = []; sorts.value = []
    loading.value = false; definitionsLoading.value = false
    error.value = allowed.value && authState.token ? '报表读取：账号会话已变更，请重新加载报表' : '报表读取：当前账号没有报表查看权限'
  }
}
const defaultSort = () => {
  const config = definitions.value.find(item => item.reportCode === selectedCode.value)?.sortConfig
  sorts.value = config?.field && isReportField(config.field) && (config.order === 'asc' || config.order === 'desc') ? [{ fieldCode: config.field, order: config.order }] : []
}
const currentQuery = (): ReportQuery => buildReportQuery({ reportCode: selectedCode.value, projectId: projectId.value, filters: filters.value, groupBy: groupBy.value, sorts: sorts.value, asOfDate: selected.value?.cutoffDate ? asOfDate.value : undefined })

const runQuery = async () => {
  syncAccess()
  if (!currentAccess() || !selected.value) return
  const current = ++generation, token = authState.token
  result.value = undefined; loading.value = false
  let query: ReportQuery
  try { query = currentQuery() } catch (cause) { error.value = cause instanceof Error ? cause.message : '报表条件：请检查筛选内容'; return }
  loading.value = true; error.value = ''; exportError.value = ''; result.value = undefined
  try {
    const data = await queryProjectReport(query)
    if (current !== generation || token !== authState.token || !currentAccess()) return
    result.value = data
  } catch { if (current === generation && currentAccess()) error.value = '报表查询：读取失败，请重新查询' }
  finally { if (current === generation) loading.value = false }
}
const load = async () => {
  syncAccess()
  const current = ++generation, token = authState.token
  if (!currentAccess() || !await requireSession() || current !== generation) return
  definitionsLoading.value = true; error.value = ''; exportError.value = ''; result.value = undefined
  let ready = false
  try {
    const first = await getReportDefinitions()
    if (current !== generation || token !== authState.token || !currentAccess()) return
    if (!Array.isArray(first.list) || !Number.isSafeInteger(first.total) || first.total < 0) throw new Error('目录格式无效')
    const rows = [...first.list], pageCount = Math.ceil(first.total / 100)
    for (let page = 2; page <= pageCount; page++) {
      if (current !== generation || !currentAccess()) return
      const next = await getReportDefinitions(page)
      if (current !== generation || token !== authState.token || !currentAccess()) return
      if (!Array.isArray(next.list) || !next.list.length) throw new Error('目录读取不完整')
      rows.push(...next.list)
    }
    definitions.value = rows
    if (!reports.value.some(item => item.reportCode === selectedCode.value)) { selectedCode.value = (reports.value.find(item => item.defaultFlag) || reports.value[0])?.reportCode || ''; projectId.value = ''; filters.value = []; groupBy.value = []; defaultSort() }
    ready = Boolean(selectedCode.value)
  } catch {
    if (current === generation && currentAccess()) { definitions.value = []; selectedCode.value = ''; error.value = '报表目录读取：加载失败，请重试' }
  } finally { if (current === generation) definitionsLoading.value = false }
  if (ready && current === generation && currentAccess()) await runQuery()
}
const selectReport = async (value: string | number) => {
  const code = String(value)
  if (code === selectedCode.value || !reports.value.some(item => item.reportCode === code)) return
  selectedCode.value = code; projectId.value = ''; filters.value = []; groupBy.value = []; asOfDate.value = today(); defaultSort(); result.value = undefined; exportGeneration++
  await runQuery()
}
const exportReport = async () => {
  syncAccess(); exportError.value = ''
  if (!currentAccess() || decidePermission('project:report:export') !== 'allowed') { exportError.value = '报表导出：当前账号没有导出权限'; return }
  if (exporting.value || !selected.value) return
  let query: ReportQuery
  try { query = currentQuery() } catch (cause) { exportError.value = cause instanceof Error ? cause.message : '报表条件：请检查筛选内容'; return }
  const current = ++exportGeneration, token = authState.token, code = selectedCode.value
  const isCurrent = () => current === exportGeneration && currentAccess() && token === authState.token && code === selectedCode.value && decidePermission('project:report:export') === 'allowed'
  exporting.value = true
  try { await exportProjectReport(query, `${selected.value.name}.xlsx`, isCurrent) }
  catch (cause) { if (active && !disposed) exportError.value = cause instanceof Error && cause.message.startsWith('报表导出：') ? cause.message : '报表导出：文件生成失败，请重试' }
  finally { exporting.value = false }
}
watch(() => [authState.menus, authState.permissions, authState.token, authState.ready], syncAccess)
onShow(() => { active = true; void load() })
onHide(() => { active = false; generation++; exportGeneration++; result.value = undefined; loading.value = false; definitionsLoading.value = false })
onUnload(() => { disposed = true; active = false; generation++; exportGeneration++ })
</script>

<template>
  <view class="business-page secondary-page reports-page">
    <PageHeader title="经营报表" eyebrow="经营分析" back />
    <view v-if="error" class="report-alert" role="alert"><text>{{ error }}</text><button v-if="allowed" :disabled="definitionsLoading" @click="load">重新加载</button></view>
    <template v-if="allowed"><view class="report-scope"><button :class="{ selected: reportScope === 'project' }" @click="reportScope = 'project'">项目经营</button><button v-if="canCompany" :class="{ selected: reportScope === 'company' }" @click="reportScope = 'company'">公司成本</button></view><CompanyCostOverview v-if="reportScope === 'company'" /><template v-else>
      <view class="report-directory"><view class="report-heading"><text>报表目录</text><button :disabled="definitionsLoading" @click="load">{{ definitionsLoading ? '读取中' : '刷新目录' }}</button></view><BusinessPicker :model-value="selectedCode" :options="options" :disabled="definitionsLoading" title="选择经营报表" placeholder="请选择报表" @update:model-value="selectReport" /><text v-if="!definitionsLoading && !reports.length" class="report-muted">当前没有可查看的报表</text></view>
      <template v-if="selected">
        <ReportCriteria :key="selectedCode" :report="selected" v-model:project-id="projectId" v-model:filters="filters" v-model:group-by="groupBy" v-model:sorts="sorts" v-model:as-of-date="asOfDate" />
        <view class="report-actions"><button data-action="query" class="primary" :disabled="loading || definitionsLoading" @click="runQuery">{{ loading ? '查询中…' : '查询' }}</button><button v-if="canExport" data-action="export" :disabled="exporting || definitionsLoading" @click="exportReport">{{ exporting ? '导出中…' : '按当前条件导出' }}</button></view>
        <text v-if="exportError" class="report-alert" role="alert">{{ exportError }}</text>
        <view v-if="loading" class="report-loading">正在读取报表数据…</view>
        <template v-else-if="result"><ReportResult :result="result" /><ReportChart :result="result" /></template>
      </template>
    </template></template>
  </view>
</template>

<style scoped>
.reports-page{padding-bottom:60rpx}.report-directory{margin:28rpx 0;padding:28rpx;background:#fff;border-radius:22rpx}.report-heading{display:flex;align-items:center;justify-content:space-between;margin-bottom:18rpx;font-size:30rpx;font-weight:600}.report-heading button{padding:0 6rpx;margin:0;color:var(--zx-color-primary-dark);background:transparent;font-size:24rpx}.report-muted{display:block;margin-top:20rpx;color:var(--zx-color-muted);font-size:25rpx}.report-actions{display:flex;gap:18rpx;margin:24rpx 0 32rpx}.report-actions button{flex:1;min-width:0;margin:0;padding:0 16rpx;border-radius:16rpx;color:var(--zx-color-primary-dark);background:#e9efea;font-size:26rpx;line-height:84rpx}.report-actions .primary{background:var(--zx-color-primary);color:#fff}.report-alert{display:block;margin:22rpx 0;padding:22rpx 26rpx;border-left:5rpx solid var(--zx-color-danger);background:#fff5f2;color:var(--zx-color-danger);font-size:26rpx;line-height:1.6;overflow-wrap:anywhere}.report-alert button{margin:12rpx 0 0;padding:0 15rpx;font-size:24rpx;color:var(--zx-color-danger);background:#fff}.report-loading{padding:50rpx;text-align:center;color:var(--zx-color-muted)}button::after{border:0}button[disabled]{opacity:.55}
.report-scope{display:flex;gap:16rpx;margin:24rpx 0}.report-scope button{flex:1;margin:0;border:1rpx solid var(--zx-color-border);border-radius:14rpx;background:#fff;font-size:28rpx;line-height:88rpx}.report-scope button.selected{background:var(--zx-color-primary);color:#fff}
</style>
