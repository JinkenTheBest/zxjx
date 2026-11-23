<script setup lang="ts">
import { onLoad, onShow } from '@dcloudio/uni-app'
import { computed, reactive, ref, watch } from 'vue'

import { getMyProcessProjectOptions, getWorkReportPage, type WorkReport } from '@/api/production'
import { getUserProfile } from '@/api/auth'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BottomNav from '@/components/BottomNav.vue'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessPicker, { type PickerOption } from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { normalizeLongId } from '@/domain/longId'
import { navigateTo } from '@/platform/navigation'
import { decidePermission } from '@/platform/permissions'
import { authState } from '@/stores/auth'

const PAGE_SIZE = 10

const filters = reactive({
  projectId: '',
  processTaskId: ''
})
const rows = ref<WorkReport[]>([])
const pageNo = ref(1)
const total = ref(0)
const loading = ref(false)
const error = ref('')
const optionError = ref('')
const identityError = ref('')
const loginUserId = ref('')
const identityToken = ref('')
const projectOptions = ref<PickerOption[]>([])
const expandedIds = ref<string[]>([])
const canUpdate = computed(() => decidePermission('project:work-report:update') === 'allowed')

const loadOptions = async () => {
  optionError.value = ''
  try {
    const projects = await getMyProcessProjectOptions()
    projectOptions.value = projects.map((item) => ({ label: item.name, value: item.id }))
  } catch (reason) {
    projectOptions.value = []
    optionError.value = reason instanceof Error ? reason.message : '报工筛选：项目选项读取失败'
  }
}

const loadIdentity = async () => {
  identityError.value = ''
  loginUserId.value = ''
  identityToken.value = ''
  const token = authState.token
  try {
    const profile = await getUserProfile()
    if (token !== authState.token) return
    const id = normalizeLongId(profile.id)
    if (!id) throw new Error('报工身份读取：用户编号无效')
    loginUserId.value = id
    identityToken.value = token
  } catch (reason) {
    if (token !== authState.token) return
    identityError.value = reason instanceof Error ? reason.message : '报工身份读取：加载失败，请重试'
  }
}

const buildQuery = () => {
  const processTaskId = filters.processTaskId.trim()
  if (processTaskId && !normalizeLongId(processTaskId)) throw new Error('报工记录查询：工序任务编号无效')
  return {
    pageNo: pageNo.value,
    pageSize: PAGE_SIZE,
    projectId: filters.projectId || undefined,
    processTaskId: processTaskId || undefined
  }
}

const load = async () => {
  if (loading.value) return
  loading.value = true
  error.value = ''
  try {
    const result = await getWorkReportPage(buildQuery())
    rows.value = result.list
    total.value = result.total
  } catch (reason) {
    rows.value = []
    total.value = 0
    error.value = reason instanceof Error ? reason.message : '报工记录读取：加载失败'
  } finally {
    loading.value = false
  }
}

const changeProject = () => {
  if (pageNo.value === 1) void load()
  else pageNo.value = 1
}
const edit = (report: WorkReport) => navigateTo(`/pages/work-reports/form?taskId=${report.processTaskId}&reportId=${report.id}`)
const editable = (report: WorkReport) => canUpdate.value && !!loginUserId.value && !!identityToken.value && identityToken.value === authState.token && report.reportUserId === loginUserId.value && report.status === 'normal' && report.processStatus === 'in_progress'
const toggle = (reportId: string) => {
  expandedIds.value = expandedIds.value.includes(reportId) ? expandedIds.value.filter((id) => id !== reportId) : [...expandedIds.value, reportId]
}
const reportText = (reportId: string, value?: string) => {
  if (!value || expandedIds.value.includes(reportId) || value.length <= 100) return value || ''
  return `${value.slice(0, 100)}…`
}
const hasLongText = (report: WorkReport) => [report.reportContent, report.problemDesc, report.nextPlan].some((value) => (value?.length || 0) > 100)

watch(pageNo, () => void load())
onLoad((query) => {
  filters.processTaskId = String(query?.processTaskId || '')
  void loadOptions()
})
onShow(() => { void loadIdentity(); void load() })
</script>

<template>
  <view class="business-page report-page secondary-page">
    <PageHeader title="报工记录" eyebrow="WORK REPORTS" back />

    <view class="filter-card zx-card">
      <text class="form-card__title">筛选记录</text>
      <label class="form-field"><text>项目</text><BusinessPicker v-model="filters.projectId" :options="[{ label: '全部项目', value: '' }, ...projectOptions]" title="选择项目" @update:model-value="changeProject" /></label>
      <text v-if="optionError" class="form-error">{{ optionError }}</text>
      <text v-if="identityError" class="form-error">{{ identityError }}</text>
      <button v-if="identityError" @click="loadIdentity">重新读取身份</button>
    </view>

    <view class="report-results">
      <BusinessState v-if="loading" type="loading" title="正在读取报工记录" />
      <BusinessState v-else-if="error" type="error" title="报工记录加载失败" :description="error" @click="load" />
      <BusinessState v-else-if="!rows.length" type="empty" title="暂无报工记录" description="可以从我的工序选择未完成工序发起数量报工。" />
      <view class="record-list" v-else><view v-for="report in rows" :key="report.id" class="business-card report-card zx-card">
      <view class="business-card__head">
        <view class="business-card__copy">
          <text class="business-card__title">{{ report.projectName || '项目名称暂缺' }}</text>
          <text class="business-card__sub">{{ report.projectCode || '项目编号暂缺' }} · {{ report.processName || '工序名称暂缺' }}</text>
        </view>
        <text class="business-status" :class="{ 'business-status--warn': report.status === 'revoked' }">{{ report.status === 'revoked' ? '已撤销' : '正常' }}</text>
      </view>
      <view class="progress-panel">
        <view><text>当前进度</text><text class="data-value">{{ formatNumber(report.currentProgressPercent || report.progressPercent) }}%</text></view>
        <view class="progress-track"><view :style="{ width: `${Math.min(100, Math.max(0, Number(report.currentProgressPercent || report.progressPercent || 0)))}%` }" /></view>
      </view>
      <view class="business-grid">
        <view><text>完成数量</text><text>{{ formatNumber(report.completedQty) }}</text></view>
        <view><text>报工日期</text><text>{{ formatDate(report.reportDate) }}</text></view>
        <view><text>报工人</text><text>{{ report.reportUserName || '人员名称暂缺' }}</text></view>
        <view><text>报工部门</text><text>{{ report.reportDeptName || '部门名称暂缺' }}</text></view>
      </view>
      <view v-if="report.reportContent || report.problemDesc || report.nextPlan" class="report-notes">
        <view v-if="report.reportContent"><text>工作内容</text><text>{{ reportText(report.id, report.reportContent) }}</text></view>
        <view v-if="report.problemDesc"><text>问题说明</text><text>{{ reportText(report.id, report.problemDesc) }}</text></view>
        <view v-if="report.nextPlan"><text>下一步计划</text><text>{{ reportText(report.id, report.nextPlan) }}</text></view>
        <button v-if="hasLongText(report)" @click="toggle(report.id)">{{ expandedIds.includes(report.id) ? '收起全文' : '展开全文' }}</button>
      </view>
      <AttachmentEditor v-if="report.attachmentUrls?.length" :model-value="report.attachmentUrls" disabled />
      <view v-if="editable(report)" class="business-actions"><button @click="edit(report)">编辑报工</button></view>
      </view></view>
      <BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" />
    </view>
    <BottomNav active="reports" />
  </view>
</template>

<style scoped>
.report-page{display:flex;flex-direction:column;padding-bottom:calc(150rpx + env(safe-area-inset-bottom))}.filter-card{margin-top:18rpx;padding:24rpx}.report-results{display:flex;min-height:0;flex-direction:column}.progress-panel{margin-top:20rpx;padding:18rpx;border-radius:16rpx;background:var(--zx-color-primary-soft)}.progress-panel>view:first-child{display:flex;align-items:center;justify-content:space-between;color:var(--zx-color-primary-dark);font-size:21rpx}.progress-panel .data-value{font-size:28rpx}.progress-track{height:9rpx;margin-top:12rpx;overflow:hidden;border-radius:99rpx;background:rgba(19,138,114,.14)}.progress-track view{height:100%;border-radius:inherit;background:var(--zx-color-primary);transition:width .35s ease}.report-notes{margin-top:18rpx;padding:18rpx;border-radius:16rpx;background:#f7fafc}.report-notes>view{margin-top:14rpx}.report-notes>view:first-child{margin-top:0}.report-notes text{display:block;color:var(--zx-color-text);font-size:22rpx;line-height:1.6;overflow-wrap:anywhere}.report-notes text:first-child{margin-bottom:4rpx;color:var(--zx-color-muted);font-size:19rpx;font-weight:800}.report-notes button{height:58rpx;margin:14rpx 0 0;padding:0 18rpx;border:0;background:transparent;color:var(--zx-color-primary);font-size:21rpx;line-height:58rpx}.report-card :deep(.attachment-editor){margin-top:18rpx}
</style>
