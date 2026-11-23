<script setup lang="ts">
import ApprovalStatusBadge from '@/components/ApprovalStatusBadge.vue'
import { computed, ref } from 'vue'
import { onHide, onLoad, onShow, onUnload } from '@dcloudio/uni-app'

import { deleteApplication, getApplicationDetail, isGeneralPlanProcessConfigured, isOutsourcingPlanType, purchaseLineAmount, submitApplication, withdrawApplication, type ApplicationDetail, type ApplicationKind } from '@/api/applications'
import { getMaterialRequisitionOutbound, materialOutboundFailure, materialOutboundSummaryLabel, type MaterialRequisitionOutbound as OutboundResult } from '@/api/materialRequisitionOutbound'
import MaterialRequisitionOutbound from './MaterialRequisitionOutbound.vue'
import ApplicationAttachments from './ApplicationAttachments.vue'
import ApplicationApprovalTrace from '@/components/ApplicationApprovalTrace.vue'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber, toCustomEntries } from '@/domain/businessDisplay'
import { businessTypeLabel } from '@/domain/businessLabels'
import { effectiveAmount, formatTaxDetail } from '@/domain/taxAmount'
import { navigateBack } from '@/platform/navigation'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { BusinessRequestError } from '@/platform/request'
import { useReadOnlySource } from '@/platform/useReadOnlySource'

const COST_APPLY_STATUS_INVALID = 1050200002

const kind = ref<ApplicationKind>('cost')
const id = ref('')
const sourceContext = ref(false)
const pageActive = ref(true)
const detail = ref<ApplicationDetail>()
const outbound = ref<OutboundResult>()
const loading = ref(true)
const busy = ref(false)
const processReady = ref(false)
const error = ref('')
const withdrawReason = ref('')
const title = computed(() => kind.value === 'cost' ? '费用申请详情' : kind.value === 'material' ? '领料申请详情' : kind.value === 'purchase' ? '采购审批详情' : '计划申请详情')
const actions = computed(() => new Set(sourceContext.value ? [] : detail.value?.kind === 'material' && detail.value.status === 'confirmed' ? [] : detail.value?.availableActions || []))
const canEdit = computed(() => actions.value.has('EDIT')
  && (kind.value !== 'cost' || decidePermission('project:cost-apply:update') === 'allowed'))
const customFields = computed(() => toCustomEntries(detail.value?.customData))
const amountLabel = computed(() => {
  const value = detail.value
  if (value?.kind === 'material') return materialOutboundSummaryLabel(outbound.value?.summary)
  if (value?.kind === 'plan' && isOutsourcingPlanType(value.planType)) {
    return value.budget != null && value.budget !== '' ? `${formatNumber(value.budget)} 元` : '—'
  }
  const amount = value?.effectiveAmount ?? effectiveAmount(value?.amount, value?.netAmount)
  if (amount != null && amount !== '') return `${formatNumber(amount)} 元`
  return value?.kind === 'purchase' ? '待采购定价' : '—'
})
const infoRows = computed(() => {
  const value = detail.value
  if (!value) return []
  const budget = value.kind === 'purchase' || (value.kind === 'plan' && isOutsourcingPlanType(value.planType))
    ? value.budget : value.effectiveBudget ?? effectiveAmount(value.budget, value.netBudget)
  return [
    ['申请人', value.applicantUserName || '—'], ['申请部门', value.applicantDeptName || '—'],
    ['业务类型', businessTypeLabel(value.costType || value.planType, value.kind === 'material' ? '领料申请' : title.value)],
    ...(value.kind === 'cost' ? [['发生日期', formatDate(value.occurDate)]] : []),
    ...(value.kind === 'plan' || value.kind === 'purchase' ? [
      ['供应商', value.supplier || '—'],
      value.kind === 'purchase' ? ['预算金额', formatTaxDetail(budget)] : ['预算', budget != null && budget !== '' ? `${formatNumber(budget)} 元` : '—']
    ] : []),
    ['创建时间', formatDate(value.createTime, true)]
  ]
})
const taxRows = computed(() => {
  const value = detail.value
  if (!value) return []
  return [
    ...(value.kind === 'cost' ? [
      ['含税申请金额', formatTaxDetail(value.amount)],
      ['申请金额税率', formatTaxDetail(value.taxRate, '%')],
      ['税后申请金额', formatTaxDetail(value.netAmount)]
    ] : [])
  ]
})

let generation = 0, disposed = false
const sourceAccess = useReadOnlySource(() => sourceContext.value, () => kind.value === 'material' ? 'project:material-requisition:query' : 'project:cost-apply:query', () => { generation++; detail.value = undefined; outbound.value = undefined; processReady.value = false; loading.value = false; error.value = '费用来源已失效，请重新打开' })
const load = async () => {
  const sourceCurrent = sourceAccess.capture()
  const request = ++generation, selectedId = id.value, selectedKind = kind.value
  const current = () => !disposed && request === generation && sourceCurrent()
  loading.value = true
  error.value = ''
  detail.value = undefined
  outbound.value = undefined
  processReady.value = false
  try {
    if (!await requireSession() || !selectedId || !current()) return
    const loaded = await getApplicationDetail(selectedKind, selectedId, sourceContext.value)
    if (!current()) return
    const result = loaded.kind === 'material' ? await getMaterialRequisitionOutbound(selectedId, sourceContext.value) : undefined
    const configured = loaded.kind !== 'plan' || await isGeneralPlanProcessConfigured()
    if (!current()) return
    detail.value = loaded
    outbound.value = result
    kind.value = loaded.kind
    processReady.value = configured
  }
  catch (reason) { if (current()) error.value = selectedKind === 'material' ? materialOutboundFailure(reason) : reason instanceof Error ? reason.message : '申请详情读取：加载失败，请重试' }
  finally { if (current()) loading.value = false }
}
onLoad((query) => {
  const requestedKind = String(query?.kind || '')
  if (requestedKind === 'cost' || requestedKind === 'material' || requestedKind === 'plan' || requestedKind === 'purchase') kind.value = requestedKind
  id.value = String(query?.id || '')
  sourceContext.value = query?.source === 'cost-ledger' || kind.value === 'material' && query?.source === 'company-cost'
  if (!id.value) { error.value = '申请详情读取：申请标识缺失'; loading.value = false; return }
})
onShow(() => { pageActive.value = true; if (id.value) void load() })
onHide(() => { pageActive.value = false; generation++ })
onUnload(() => { disposed = true; generation++; detail.value = undefined; outbound.value = undefined; processReady.value = false })

const execute = async (action: 'submit' | 'delete' | 'withdraw') => {
  if (busy.value) return
  if (action === 'submit' && !processReady.value) { error.value = '计划审批流程待配置，请在Web端审批流程设置中完成配置'; return }
  if (action === 'withdraw' && !withdrawReason.value.trim()) { error.value = '申请撤回：请填写撤回原因'; return }
  if (action === 'delete') {
    const confirmed = await new Promise<boolean>((resolve) => uni.showModal({ title: '删除申请', content: '确认删除当前草稿申请？', success: (result) => resolve(result.confirm), fail: () => resolve(false) }))
    if (!confirmed) return
  }
  busy.value = true
  error.value = ''
  const request = generation
  try {
    if (action === 'submit') await submitApplication(kind.value, id.value)
    else if (action === 'delete') await deleteApplication(kind.value, id.value)
    else await withdrawApplication(kind.value, id.value, withdrawReason.value.trim())
    uni.showToast({ title: action === 'submit' ? '申请已提交' : action === 'delete' ? '申请已删除' : '申请已撤回', icon: 'success' })
    if (action === 'delete') await navigateBack()
    else await load()
  } catch (reason) {
    if (request !== generation) return
    if (action === 'submit' && kind.value === 'cost' && reason instanceof BusinessRequestError
      && reason.code === COST_APPLY_STATUS_INVALID) {
      await load()
      if (request + 1 !== generation || !detail.value) return
      if (Array.isArray(detail.value.availableActions) && !actions.value.has('SUBMIT')) {
        uni.showToast({ title: '申请状态已更新', icon: 'none' })
        return
      }
    }
    error.value = reason instanceof Error ? reason.message : '申请操作：处理失败，请重试'
  }
  finally { busy.value = false }
}
</script>

<template>
  <view class="business-page secondary-page">
    <PageHeader :title="title" eyebrow="申请详情" back />
    <view v-if="kind === 'plan' && !loading && !error && !processReady" class="process-notice"><text>审批流程待配置</text><text>请在 Web 端完成计划审批流程设置后提交。</text></view>
    <BusinessState v-if="loading" type="loading" title="正在读取申请详情" />
    <view v-else-if="error && !detail"><BusinessState type="error" title="申请详情加载失败" :description="error" /><button class="retry-button" @click="load">重新读取详情</button></view>
    <template v-else-if="detail">
      <view class="business-card zx-card application-summary"><view class="business-card__head"><view class="business-card__copy"><text class="business-card__title business-card__title--document">{{ detail.number }}</text><text class="business-card__sub">{{ detail.kind === 'material' ? (detail.ownerType === 'COMPANY' ? '公司领料' : detail.projectName || '项目名称不可用') : detail.projectName || '公司或项目申请' }}</text></view><ApprovalStatusBadge :status="detail.approvalStatus || detail.status" /></view><view class="application-summary__amount"><text>{{ detail.kind === 'material' ? '领料有效成本' : detail.kind === 'plan' && isOutsourcingPlanType(detail.planType) ? '预算金额' : '申请金额' }}</text><text>{{ amountLabel }}</text></view></view>
      <view class="detail-list zx-card"><text class="detail-section-title">基本信息</text><view v-for="item in infoRows" :key="item[0]" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view>
      <view v-if="taxRows.length" class="detail-list zx-card">
        <text class="detail-section-title">价税明细</text>
        <view v-for="row in taxRows" :key="row[0]" class="detail-row"><text>{{ row[0] }}</text><text>{{ row[1] }}</text></view>
      </view>
      <view v-if="detail.kind === 'material' && (detail.planApprovalId || detail.planApprovalNo)" class="detail-list zx-card"><view class="detail-row"><text>历史关联计划</text><text>{{ detail.planApprovalNo || '历史计划单号不可用' }}</text></view></view>
      <ApplicationApprovalTrace :kind="detail.kind" :application-id="detail.id" :source-context="sourceContext" :active="pageActive" />
      <MaterialRequisitionOutbound v-if="detail.kind === 'material' && outbound" :result="outbound" />
      <view class="form-card zx-card"><text class="form-card__title">申请说明</text><view v-if="detail.description" class="description-section"><text>用途 / 说明</text><text>{{ detail.description }}</text></view><view v-if="detail.content" class="description-section"><text>计划内容</text><text>{{ detail.content }}</text></view><view v-if="detail.reason" class="description-section"><text>申请原因</text><text>{{ detail.reason }}</text></view><view v-if="!detail.description&&!detail.reason&&!detail.content" class="description-section"><text>未填写申请说明</text></view><view v-if="detail.kind !== 'material' || detail.remark" class="description-section"><text>备注</text><text>{{ detail.remark||'未填写' }}</text></view></view>
      <view v-if="detail.items?.length || detail.purchaseItems?.length" class="form-card zx-card">
        <text class="form-card__title">申请明细</text>
        <view v-for="(item,index) in detail.items || detail.purchaseItems" :key="item.id || index" class="application-item">
          <view><text>{{ index + 1 }}. {{ item.materialName || '物料名称不可用' }}</text><text>{{ item.specModel || '规格—' }} · {{ item.unit || '单位—' }}</text></view>
          <text>数量 {{ formatNumber(item.qty) }}</text>
          <text v-if="detail.kind === 'material'" class="application-item__warehouse">领料仓库：{{ item.warehouseName || '仓库信息不可用' }}</text>
          <text v-if="item.ownerType">{{ item.ownerType === 'COMPANY' ? '公司归属' : item.projectName || '项目归属' }}</text>
          <template v-if="detail.kind !== 'material' && item.unitPrice != null && item.unitPrice !== ''">
            <text>含税单价 {{ formatTaxDetail(item.unitPrice) }}</text>
            <text>含税行金额 {{ formatTaxDetail(purchaseLineAmount(item, 8)) }}</text>
          </template>
          <text v-else-if="detail.kind === 'purchase'">待采购定价</text>
        </view>
      </view>
      <view v-if="detail.attachmentUrls?.length" class="form-card zx-card"><text class="form-card__title">附件</text><AttachmentEditor :model-value="detail.attachmentUrls" disabled /></view>
      <ApplicationAttachments
        v-else-if="!sourceContext && (detail.kind === 'cost' || detail.kind === 'material')"
        :kind="detail.kind" :application-id="detail.id"
      />
      <view v-if="customFields.length" class="detail-list zx-card">
        <text class="detail-section-title">补充字段</text>
        <view v-for="entry in customFields" :key="entry.key" class="detail-row"><text>{{ entry.key }}</text><text>{{ entry.value }}</text></view>
      </view>
      <text v-if="error" class="form-error">{{ error }}</text>
      <label v-if="actions.has('WITHDRAW')" class="form-field"><text>撤回原因 *</text><textarea v-model="withdrawReason" placeholder="请填写撤回原因" /></label>
      <view class="business-actions"><button v-if="canEdit" :disabled="busy" @click="navigateTo(`/pages/applications/form?kind=${kind}&id=${id}`)">编辑草稿</button><button v-if="actions.has('SUBMIT')" class="primary-action" :disabled="busy || !processReady" @click="execute('submit')">提交审批</button><button v-if="actions.has('WITHDRAW')" :disabled="busy" @click="execute('withdraw')">撤回申请</button><button v-if="actions.has('DELETE')" class="danger" :disabled="busy" @click="execute('delete')">删除草稿</button></view>
    </template>
  </view>
</template>

<style scoped>
.application-summary__amount { min-width:0; overflow-wrap:anywhere; }
.retry-button{margin-top:20rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;color:var(--zx-color-primary-dark);font-size:25rpx}
.application-item__warehouse{grid-column:1/-1;overflow-wrap:anywhere}
.process-notice{display:flex;gap:8rpx;flex-direction:column;margin-top:20rpx;padding:22rpx 26rpx;border-radius:18rpx;background:var(--zx-color-warning-soft);color:#956525;font-size:23rpx;line-height:1.6}.process-notice text:first-child{font-weight:600}.application-summary{background:linear-gradient(140deg,#fff,#f4fbf8)}.application-summary__amount{display:flex;flex-direction:column;gap:12rpx;margin-top:28rpx}.application-summary__amount text:first-child{color:var(--zx-color-muted);font-size:23rpx}.application-summary__amount text:last-child{color:var(--zx-color-title);font-size:46rpx;font-weight:600;line-height:1.3}.detail-section-title{display:block;padding:24rpx 0 4rpx;color:var(--zx-color-title);font-size:30rpx;font-weight:600}.description-section{display:flex;flex-direction:column;gap:14rpx;margin-top:24rpx;font-size:26rpx;line-height:1.65;overflow-wrap:anywhere}.description-section text:first-child{color:var(--zx-color-muted);font-size:24rpx}.description-section text:last-child{color:var(--zx-color-title);font-weight:400}
.application-item{display:flex;min-width:0;flex-direction:column;gap:16rpx;margin-top:24rpx;padding:24rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:var(--zx-color-surface-muted,#f9fbfc)}.application-item>view{display:flex;min-width:0;flex-direction:column;gap:10rpx;padding-bottom:16rpx;border-bottom:1rpx solid var(--zx-color-border)}.application-item>view text:first-child{color:var(--zx-color-title);font-size:28rpx;font-weight:650;white-space:normal;overflow-wrap:anywhere}.application-item>view text:last-child,.application-item>text{color:var(--zx-color-text);font-size:25rpx;line-height:1.6;overflow-wrap:anywhere}.application-item>text:last-child{color:var(--zx-color-primary-dark)}
</style>

