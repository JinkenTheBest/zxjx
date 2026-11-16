<script setup lang="ts">
import { onLoad } from '@dcloudio/uni-app'
import { computed, ref } from 'vue'

import { createWorkReport, getMyProcess, getWorkReport, updateWorkReport, type MyProcess, type WorkReport } from '@/api/production'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessState from '@/components/BusinessState.vue'
import CustomFieldsEditor, { type CustomFieldEntry } from '@/components/CustomFieldsEditor.vue'
import PageHeader from '@/components/PageHeader.vue'
import { createRequestId, formatDate, formatNumber, fromCustomEntries, toCustomEntries, today } from '@/domain/businessDisplay'
import { getReportQuantityIssue } from '@/domain/processReporting'
import { replaceWith } from '@/platform/navigation'
import { decidePermission } from '@/platform/permissions'

const taskId = ref('')
const reportId = ref('')
const task = ref<MyProcess>()
const report = ref<WorkReport>()
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const completedQty = ref('')
const reportDate = ref(today())
const reportContent = ref('')
const problemDesc = ref('')
const nextPlan = ref('')
const attachmentUrls = ref<string[]>([])
const customEntries = ref<CustomFieldEntry[]>([])
const attachmentEditor = ref<{ busy: boolean; valid: boolean }>()
const editing = computed(() => Boolean(reportId.value))
const submitLabel = computed(() => busy.value ? '提交中…' : editing.value ? '保存报工修改' : '提交数量报工')
const quantityIssue = computed(() => task.value ? getReportQuantityIssue(task.value) : '')

const fillReport = (value: WorkReport) => {
  report.value = value
  completedQty.value = formatNumber(value.completedQty) === '—' ? '' : formatNumber(value.completedQty)
  reportDate.value = formatDate(value.reportDate)
  reportContent.value = value.reportContent || ''
  problemDesc.value = value.problemDesc || ''
  nextPlan.value = value.nextPlan || ''
  attachmentUrls.value = [...(value.attachmentUrls || [])]
  customEntries.value = toCustomEntries(value.customData)
}

const load = async () => {
  loading.value = true
  error.value = ''
  try {
    if (!taskId.value) throw new Error('数量报工读取：缺少工序任务编号')
    task.value = await getMyProcess(taskId.value)
    if (reportId.value) {
      if (decidePermission('project:work-report:update') !== 'allowed') throw new Error('报工记录修改：当前账号没有修改权限')
      const value = await getWorkReport(reportId.value)
      if (value.processTaskId !== taskId.value) throw new Error('报工记录修改：记录与工序任务不匹配')
      if (value.status !== 'normal') throw new Error('报工记录修改：已撤销记录不能修改')
      fillReport(value)
    } else if (decidePermission('project:work-report:create') !== 'allowed') {
      throw new Error('数量报工读取：当前账号没有新增权限')
    }
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '数量报工读取：加载失败'
  } finally {
    loading.value = false
  }
}

const submit = async () => {
  if (busy.value) return
  error.value = ''
  if (!task.value) {
    error.value = '数量报工提交：工序信息尚未加载'
    return
  }
  if (task.value.status !== 'in_progress') {
    error.value = '数量报工提交：仅进行中的工序允许报工或修改'
    return
  }
  if (quantityIssue.value) return
  if (!Number.isFinite(Number(completedQty.value)) || Number(completedQty.value) <= 0) {
    error.value = '数量报工提交：本次产品数量须大于0'
    return
  }
  if (attachmentEditor.value?.busy) {
    error.value = '数量报工提交：附件仍在上传，请稍候'
    return
  }
  if (attachmentEditor.value && !attachmentEditor.value.valid) {
    error.value = '数量报工提交：附件上传失败，请处理后重试'
    return
  }
  busy.value = true
  try {
    const common = {
      processTaskId: taskId.value,
      reportDate: reportDate.value,
      completedQty: completedQty.value,
      reportContent: reportContent.value.trim() || undefined,
      problemDesc: problemDesc.value.trim() || undefined,
      nextPlan: nextPlan.value.trim() || undefined,
      attachmentUrls: attachmentUrls.value,
      customData: fromCustomEntries(customEntries.value)
    }
    if (editing.value) {
      if (!report.value) throw new Error('报工记录修改：原记录尚未加载')
      await updateWorkReport({
        ...common,
        id: reportId.value,
        reportUserId: report.value.reportUserId,
        reportDeptId: report.value.reportDeptId
      })
      uni.showToast({ title: '报工修改已保存', icon: 'success' })
    } else {
      await createWorkReport({ ...common, requestId: createRequestId('work-report') })
      uni.showToast({ title: '报工已提交', icon: 'success' })
    }
    await replaceWith(`/pages/work-reports/index?processTaskId=${taskId.value}`)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : `${editing.value ? '报工记录修改' : '数量报工提交'}：操作失败`
  } finally {
    busy.value = false
  }
}

onLoad((query) => {
  taskId.value = String(query?.taskId || query?.processTaskId || '')
  reportId.value = String(query?.reportId || '')
  void load()
})
</script>

<template>
  <view class="business-page report-form-page secondary-page">
    <PageHeader :title="editing ? '编辑报工' : '数量报工'" eyebrow="WORK REPORT" back />
    <BusinessState v-if="loading" type="loading" title="正在读取工序信息" />
    <BusinessState v-else-if="error && !task" type="error" title="报工信息读取失败" :description="error" @click="load" />
    <template v-else-if="task">
      <view class="context-card zx-card">
        <text class="context-card__eyebrow">当前工序</text>
        <text class="context-card__title">{{ task.projectName || '项目名称暂缺' }}</text>
        <text class="context-card__sub">{{ task.projectCode || '项目编号暂缺' }} · {{ task.processName }}</text>
        <view class="business-grid">
          <view><text>目标数量</text><text>{{ formatNumber(task.targetQty) }}</text></view>
          <view><text>已报数量</text><text>{{ formatNumber(task.reportedQty) }}</text></view>
          <view><text>剩余数量</text><text>{{ formatNumber(task.remainingQty) }}</text></view>
          <view><text>当前进度</text><text>{{ formatNumber(task.progressPercent) }}%</text></view>
        </view>
        <text v-if="quantityIssue" class="form-error">{{ quantityIssue }}</text>
      </view>

      <view class="form-card zx-card">
        <text class="form-card__title">{{ editing ? '修改本次报工' : '本次报工' }}</text>
        <label class="form-field"><text>本次产品数量 *</text><input v-model="completedQty" type="digit" placeholder="填写本次完成数量" /></label>
        <label class="form-field"><text>报工日期</text><input v-model="reportDate" disabled /></label>
        <text class="section-note">报工人、报工部门和时间由系统自动记录；工序进度由累计数量计算。</text>
      </view>

      <view class="form-card zx-card">
        <text class="form-card__title">补充信息（选填）</text>
        <label class="form-field"><text>工作内容</text><textarea v-model="reportContent" placeholder="记录本次完成的工作" /></label>
        <label class="form-field"><text>问题说明</text><textarea v-model="problemDesc" placeholder="记录现场问题" /></label>
        <label class="form-field"><text>下一步计划</text><textarea v-model="nextPlan" placeholder="记录后续安排" /></label>
        <view class="form-field"><text>现场附件</text><AttachmentEditor ref="attachmentEditor" v-model="attachmentUrls" directory="project/work-report" /></view>
        <view class="form-field"><text>补充字段</text><CustomFieldsEditor v-model="customEntries" /></view>
      </view>
      <text v-if="error" class="form-error">{{ error }}</text>
      <button class="primary-submit" :disabled="busy || task.status !== 'in_progress' || !!quantityIssue" @click="submit">{{ submitLabel }}</button>
      <text v-if="task.status !== 'in_progress'" class="status-note">当前工序不是进行中状态，不能新增或修改报工。</text>
    </template>
  </view>
</template>

<style scoped>
.report-form-page{padding-bottom:calc(48rpx + env(safe-area-inset-bottom))}.context-card{margin-top:18rpx;padding:26rpx;background:linear-gradient(135deg,#fff9eb,#eefaf7)}.context-card text{display:block}.context-card__eyebrow{color:var(--zx-color-warning);font-size:19rpx;font-weight:850;letter-spacing:2rpx}.context-card__title{margin-top:9rpx;overflow:hidden;color:var(--zx-color-title);font-size:31rpx;font-weight:900;text-overflow:ellipsis;white-space:nowrap}.context-card__sub{margin-top:7rpx;overflow:hidden;color:var(--zx-color-muted);font-size:21rpx;text-overflow:ellipsis;white-space:nowrap}.status-note{display:block;margin-top:12rpx;color:var(--zx-color-muted);font-size:21rpx;text-align:center}
</style>
