<script setup lang="ts">
import ApprovalStatusBadge from '@/components/ApprovalStatusBadge.vue'
import StockCostAdjustmentDetail from './StockCostAdjustmentDetail.vue'
import ApprovalMaterialDetails from './ApprovalMaterialDetails.vue'
import { computed, ref } from 'vue'
import { onHide, onLoad, onShow, onUnload } from '@dcloudio/uni-app'

import {
  approvalAmountLabel, approveApprovalTask, getApprovalTaskDetail, isOutsourcingPlanType, isPurchasePlanType, purchaseLineAmount, purchaseMaterialError, purchaseMaterialFields,
  purchasePricingError, purchaseTotalAmount, rejectApprovalTask, savePurchasePricing, type ApprovalTaskDetail
} from '@/api/applications'
import BusinessState from '@/components/BusinessState.vue'
import ApprovalTimeline from '@/components/ApprovalTimeline.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { businessTypeLabel } from '@/domain/businessLabels'
import { formatTaxDetail } from '@/domain/taxAmount'
import { navigateBack } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { BusinessRequestError } from '@/platform/request'
import { canHandleApproval } from '@/domain/approvalDisplay'

const TASK_NOT_EXISTS = 1009005002
const PROCESS_INSTANCE_NOT_EXISTS = 1009004000
const APPROVAL_CONCURRENT_CONFLICT = 1050200009

const processInstanceId = ref('')
const taskId = ref('')
const detail = ref<ApprovalTaskDetail>()
const reason = ref('')
const costFlowOpen = ref(false)
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const readonly = ref(false)
const handled = ref(false)
const pricingBusy = ref(false)
const pricingError = ref('')
let loadSequence = 0
const application = computed(() => detail.value?.application)
const stockCost = computed(() => detail.value?.stockCostAdjustment)
const isStockCost = computed(() => application.value?.applicationType === 'stock_cost_adjustment')
const purchaseItems = computed(() => detail.value?.purchaseItems || [])
const hasManualPurchase = computed(() => purchaseItems.value.some(item => item.manualMaterial === true))
const reversal = computed(() => detail.value?.inboundReversal?.application)
const isPurchase = computed(() => application.value?.applicationType === 'plan_approval'
  && (isPurchasePlanType(application.value.planType) || purchaseItems.value.length > 0))
const isOutsourcing = computed(() => application.value?.applicationType === 'plan_approval'
  && isOutsourcingPlanType(application.value.planType))
const applicationTypeLabel = computed(() => isPurchase.value ? '采购审批' : businessTypeLabel(application.value?.applicationType))
const taxRows = computed(() => {
  const value = application.value
  if (!value) return []
  return [
    ...(value.applicationType === 'cost_apply' ? [
      ['含税申请金额', formatTaxDetail(value.grossAmount)],
      ['申请金额税率', formatTaxDetail(value.taxRate, '%')],
      ['税后申请金额', formatTaxDetail(value.netAmount)]
    ] : [])
  ]
})
const ownerSummary = computed(() => {
  if (stockCost.value) return `${stockCost.value.warehouseName} · ${stockCost.value.materialName}`
  if (purchaseItems.value.length) {
    return [...new Set(purchaseItems.value.map(item => item.ownerType === 'COMPANY' ? '公司' : item.projectName || '项目名称不可用'))].join('、')
  }
  return application.value?.projectName || reversal.value?.warehouseName || '归属信息未提供'
})
const arrivalTime = computed(() => {
  const todo = detail.value?.approvalDetail?.todoTask
  if (todo?.id === taskId.value && todo.createTime) return todo.createTime
  const history = detail.value?.historyTasks?.find(task => task.id === taskId.value)
  if (history?.createTime) return history.createTime
  const node = detail.value?.approvalDetail?.activityNodes?.find(item => item.tasks?.some(task => task.id === taskId.value))
  return node?.startTime || application.value?.createTime
})
const isTodo = computed(() => !loading.value && !handled.value && canHandleApproval(detail.value, taskId.value, readonly.value)
  && (!isStockCost.value || (stockCost.value?.task?.taskId === taskId.value && (stockCost.value.task.canApprove || stockCost.value.task.canReject))))
const canApprove = computed(() => isTodo.value && (!isStockCost.value || stockCost.value?.task?.canApprove === true))
const canReject = computed(() => isTodo.value && (!isStockCost.value || stockCost.value?.task?.canReject === true))
const stockCostRequiresReason = computed(() => isStockCost.value && detail.value?.approvalDetail?.todoTask?.reasonRequire === true)
const canPrice = computed(() => isTodo.value && detail.value?.canPricePurchase === true)

const load = async (readLatestTask = false) => {
  const sequence = ++loadSequence
  loading.value = true
  error.value = ''
  pricingError.value = ''
  detail.value = undefined
  try {
    if (!await requireSession() || !processInstanceId.value) return false
    const result = await getApprovalTaskDetail(processInstanceId.value, readLatestTask ? undefined : taskId.value || undefined)
    if (sequence !== loadSequence) return false
    detail.value = result
    return true
  }
  catch (reasonValue) {
    if (sequence === loadSequence) {
      detail.value = undefined
      error.value = reasonValue instanceof Error ? reasonValue.message : '审批详情读取：加载失败，请重试'
    }
    return false
  }
  finally { if (sequence === loadSequence) loading.value = false }
}
onLoad((query) => {
  processInstanceId.value = String(query?.processInstanceId || '')
  taskId.value = String(query?.taskId || '')
  readonly.value = query?.mode === 'done'
  if (!processInstanceId.value) { error.value = '审批详情读取：流程标识缺失'; loading.value = false; return }
})
onShow(() => { if (processInstanceId.value) void load() })
const invalidate = () => { loadSequence += 1; loading.value = true }
onHide(invalidate)
onUnload(invalidate)

const savePricing = async (standalone = true): Promise<boolean> => {
  if (!canPrice.value || pricingBusy.value) return false
  error.value = ''
  pricingError.value = ''
  const feedback = standalone ? pricingError : error
  const validation = purchasePricingError(purchaseItems.value)
  if (validation) { feedback.value = validation; return false }
  for (const [index, item] of purchaseItems.value.entries()) {
    if (item.manualMaterial !== true) continue
    const materialError = purchaseMaterialError(item)
    if (materialError) { feedback.value = `采购定价第 ${index + 1} 行：${materialError}`; return false }
  }
  pricingBusy.value = true
  try {
    const saved = await savePurchasePricing({
      taskId: taskId.value,
      items: purchaseItems.value.map(item => ({
        id: item.id || '', unitPrice: String(item.unitPrice || ''),
        ...(item.manualMaterial === true ? purchaseMaterialFields(item) : {})
      }))
    })
    if (saved !== true) throw new Error('采购节点定价：未确认保存结果，请重新读取详情')
    if (!await load()) return false
    if (standalone) uni.showToast({ title: hasManualPurchase.value ? '采购明细及价格已保存' : '采购价格已保存', icon: 'success' })
    return true
  } catch (reasonValue) {
    feedback.value = reasonValue instanceof Error ? reasonValue.message : '采购节点定价：保存失败，请重试'
    return false
  }
  finally { pricingBusy.value = false }
}

const finish = async (message: string) => {
  handled.value = true
  uni.showToast({ title: message, icon: 'success' })
  const pages = getCurrentPages()
  if (/^\/?pages\/approvals\/index$/.test(pages[pages.length - 2]?.route || '')) {
    const returned = await navigateBack().then(() => true, () => false)
    if (returned) return
  }
  await load(true)
}

const handleActionFailure = async (cause: unknown, fallback: string, sequence: number) => {
  if (sequence !== loadSequence) return
  if (cause instanceof BusinessRequestError
    && (cause.code === TASK_NOT_EXISTS || cause.code === PROCESS_INSTANCE_NOT_EXISTS
      || cause.code === APPROVAL_CONCURRENT_CONFLICT)) {
    if (!await load(true) || sequence + 1 !== loadSequence) return
    if (detail.value?.approvalDetail && !isTodo.value) {
      reason.value = ''
      uni.showToast({ title: '审批任务状态已更新', icon: 'none' })
      return
    }
  }
  error.value = cause instanceof Error ? cause.message : fallback
}

const approve = async () => {
  if (!canApprove.value || busy.value || pricingBusy.value) return
  if (stockCostRequiresReason.value && !reason.value.trim()) {
    error.value = '成本调整办理失败：请填写当前节点要求的办理意见'
    return
  }
  busy.value = true
  error.value = ''
  let sequence = loadSequence
  try {
    if (detail.value?.canPricePurchase && !await savePricing(false)) return
    if (!isTodo.value) { error.value = '提交审批：当前任务已变化，请返回列表查看最新待办'; return }
    sequence = loadSequence
    const approved = await approveApprovalTask({ id: taskId.value, reason: reason.value.trim() })
    if (approved !== true) throw new Error('提交审批：未确认办理结果，请重新读取详情')
    if (sequence === loadSequence) await finish('审批已通过')
  } catch (cause) { await handleActionFailure(cause, '提交审批失败，请重试', sequence) }
  finally { busy.value = false }
}

const reject = async () => {
  if (!canReject.value || busy.value || pricingBusy.value) return
  if (!reason.value.trim()) { error.value = '审批拒绝：请填写拒绝原因'; return }
  busy.value = true
  error.value = ''
  const sequence = loadSequence
  try {
    const rejected = await rejectApprovalTask({ id: taskId.value, reason: reason.value.trim() })
    if (rejected !== true) throw new Error('审批拒绝：未确认办理结果，请重新读取详情')
    if (sequence === loadSequence) await finish('审批已拒绝')
  } catch (cause) { await handleActionFailure(cause, '提交驳回失败，请重试', sequence) }
  finally { busy.value = false }
}
</script>

<template>
  <view class="business-page secondary-page">
    <PageHeader title="审批详情" eyebrow="审批处理" back />
    <BusinessState v-if="loading" type="loading" title="正在读取审批详情" />
    <view v-else-if="error && !detail">
      <BusinessState type="error" title="审批详情加载失败" :description="error" />
      <button v-if="processInstanceId" class="secondary-submit" @click="load(true)">重新读取详情</button>
    </view>
    <template v-else-if="detail">
      <view class="business-card zx-card">
        <view class="business-card__head"><view class="business-card__copy">
          <text class="business-card__title" :class="{ 'cost-approval-title': isStockCost }">{{ stockCost ? `${stockCost.sourceDocumentNo} · 单价调整审批` : application?.applicationNo || '申请单号不可用' }}</text>
          <text class="business-card__sub">{{ ownerSummary }}</text>
        </view><ApprovalStatusBadge :status="detail.approvalDetail?.status" /></view>
        <view class="business-grid">
          <view><text>申请人</text><text>{{ stockCost?.applicantName || reversal?.applicantUserName || application?.applicantUserName || '—' }}</text></view>
          <view><text>申请类型</text><text>{{ applicationTypeLabel }}</text></view>
          <view v-if="stockCost"><text>当前办理阶段</text><text>{{ stockCost.statusName }}</text></view>
          <view v-else-if="!reversal && application?.applicationType !== 'material_requisition' && !isOutsourcing"><text>申请有效金额</text><text>{{ approvalAmountLabel(application) }}</text></view>
          <view v-if="isPurchase || isOutsourcing"><text>预算金额</text><text>{{ formatTaxDetail(application?.budgetText ?? application?.budget) }}</text></view>
          <view><text>{{ stockCost ? '提交时间' : '到达时间' }}</text><text>{{ formatDate(stockCost ? stockCost.submitTime : arrivalTime, true) }}</text></view>
        </view>
      </view>
      <view v-if="taxRows.length" class="detail-list zx-card">
        <text class="form-card__title">价税明细</text>
        <view v-for="row in taxRows" :key="row[0]" class="detail-row"><text>{{ row[0] }}</text><text>{{ row[1] }}</text></view>
      </view>
      <StockCostAdjustmentDetail v-if="stockCost" :key="stockCost.id" :detail="stockCost" />
      <ApprovalMaterialDetails :material-items="detail.materialItems" :reversal="reversal" />
      <view v-if="purchaseItems.length" class="form-card zx-card">
        <text class="form-card__title">采购明细</text>
        <view v-for="(item,index) in purchaseItems" :key="item.id || index" class="pricing-row">
          <view class="pricing-row__head">
            <view><text>{{ index + 1 }}. {{ item.materialName || '物料名称不可用' }}</text><text class="pricing-row__owner">归属：{{ item.ownerType === 'COMPANY' ? '公司' : item.projectName || '项目归属' }}</text></view>
            <text>数量 {{ formatNumber(item.qty) }}</text>
          </view>
          <template v-if="item.manualMaterial === true">
            <template v-if="canPrice">
              <label class="form-field"><text>物料名称 *</text><input v-model="item.materialName" maxlength="200" /></label>
              <label class="form-field"><text>规格型号 *</text><input v-model="item.specModel" maxlength="200" /></label>
              <label class="form-field"><text>单位 *</text><input v-model="item.unit" maxlength="32" /></label>
            </template>
            <view v-else class="pricing-row__amount"><text>规格型号 / 单位</text><text>{{ item.specModel || '未记录' }} / {{ item.unit || '未记录' }}</text></view>
          </template>
          <label v-if="canPrice" class="form-field"><text>含税单价（元）*</text><input v-model="item.unitPrice" type="digit" placeholder="大于0，最多八位小数" /></label>
          <view v-else class="pricing-row__amount"><text>含税单价</text><text>{{ item.unitPrice == null || item.unitPrice === '' ? '待采购定价' : formatTaxDetail(item.unitPrice) }}</text></view>
          <view class="pricing-row__amount"><text>含税行金额</text><text>{{ formatTaxDetail(purchaseLineAmount(item, 8)) }}</text></view>
        </view>
        <view class="pricing-row__amount"><text>采购总金额（汇总后四舍五入）</text><text>{{ purchaseTotalAmount(purchaseItems) }} 元</text></view>
        <text v-if="pricingError" class="form-error" role="alert">{{ pricingError }}</text>
        <button v-if="canPrice" class="secondary-submit" :disabled="busy || pricingBusy" @click="savePricing()">{{ hasManualPurchase ? '保存采购明细及价格' : '保存采购价格' }}</button>
      </view>
      <view v-if="stockCost" class="form-card zx-card cost-flow">
        <button class="cost-flow__toggle" @click="costFlowOpen = !costFlowOpen"><text>审批流程 · {{ stockCost.statusName }}</text><text>{{ costFlowOpen ? '收起 −' : '展开 ＋' }}</text></button>
        <ApprovalTimeline v-if="costFlowOpen" :nodes="detail.approvalDetail?.activityNodes" :status="detail.approvalDetail?.status" />
      </view>
      <ApprovalTimeline v-else :nodes="detail.approvalDetail?.activityNodes" :status="detail.approvalDetail?.status" />
      <view v-if="!isTodo" class="approval-readonly">{{ readonly || handled ? '该任务已办理，当前为只读详情。' : '当前没有可办理的任务，请查看审批流程中的最新进度。' }}</view>
      <text v-if="error && !isTodo" class="form-error" role="alert">{{ error }}</text>
      <template v-if="isTodo">
        <view :class="stockCost ? 'form-card zx-card cost-action-card' : ''">
          <text v-if="stockCost" class="form-card__title">审批操作 · {{ stockCost.status === 'warehouse_pending' ? '仓库核对' : '财务审核入账' }}</text>
          <label class="form-field"><text>审批意见{{ detail.canPricePurchase ? '（价格保存后通过）' : '' }}</text><textarea v-model="reason" :placeholder="stockCostRequiresReason ? '通过或拒绝时须填写意见' : '拒绝时必须填写原因'" /></label>
        </view>
        <view class="approval-action-space" :class="{ 'approval-action-space--error': error }" />
        <view class="approval-action-bar">
          <view class="approval-action-bar__inner">
            <view v-if="error" class="form-error approval-action-error" role="alert">{{ error }}</view>
            <view class="approval-action-buttons">
              <button v-if="canReject" class="approval-action approval-action--reject" :disabled="busy || pricingBusy" @click="reject">驳回</button>
              <button v-if="canApprove" class="approval-action approval-action--approve" :disabled="busy || pricingBusy" @click="approve">{{ busy ? '正在提交…' : pricingBusy ? '正在保存价格…' : stockCost?.status === 'warehouse_pending' ? '核对通过' : stockCost?.status === 'finance_pending' ? '审核入账' : '同意审批' }}</button>
            </view>
          </view>
        </view>
      </template>
    </template>
  </view>
</template>

<style scoped>
.cost-flow__toggle{display:flex;justify-content:space-between;align-items:center;gap:16rpx;min-height:88rpx;margin:0;padding:8rpx 0;background:transparent;border-radius:0;color:var(--zx-color-title);text-align:left;font-size:26rpx;font-weight:600;line-height:1.5}.cost-flow__toggle::after{border:0}.cost-flow__toggle>text:last-child{flex-shrink:0;font-size:23rpx;color:var(--zx-color-primary-dark)}.secondary-page.secondary-page .cost-action-card{border-top:6rpx solid var(--zx-color-primary);margin-top:30rpx}.cost-action-card .form-field{margin-bottom:0}
.business-card__title.cost-approval-title{white-space:normal;overflow-wrap:anywhere;line-height:1.5}
.approval-action-space{height:calc(130rpx + env(safe-area-inset-bottom))}
.approval-action-space--error{height:calc(310rpx + env(safe-area-inset-bottom))}
.approval-action-bar{position:fixed;z-index:80;right:0;bottom:0;left:0;pointer-events:none}
.approval-action-bar__inner{width:100%;max-width:520px;box-sizing:border-box;margin:0 auto;padding:22rpx 28rpx calc(22rpx + env(safe-area-inset-bottom));border-top:1rpx solid var(--zx-color-border);background:var(--zx-color-canvas)}
.approval-action-error{box-sizing:border-box;max-height:166rpx;margin:0 0 14rpx;padding:14rpx 18rpx;overflow-y:auto;overflow-wrap:anywhere;pointer-events:auto}
.approval-action-buttons{display:flex;gap:20rpx}
.approval-action{display:flex;flex:1;align-items:center;justify-content:center;min-width:0;height:96rpx;margin:0;padding:0 20rpx;border-radius:18rpx;font-size:29rpx;font-weight:600;line-height:1.4;pointer-events:auto}
.approval-action::after{border:0}
.approval-action--reject{border:2rpx solid var(--zx-color-danger);background:var(--zx-color-danger-soft);color:var(--zx-color-danger)}
.approval-action--approve{flex:1.6;border:2rpx solid var(--zx-color-primary);background:var(--zx-color-primary);color:#fff;box-shadow:0 6rpx 16rpx rgba(34,108,89,.15)}
.approval-action[disabled]{opacity:.5;box-shadow:none}
.pricing-row{margin-top:16rpx;padding:20rpx;border:1rpx solid var(--zx-color-border);border-radius:18rpx;background:#f8fbfc}.pricing-row__head{display:flex;align-items:flex-start;justify-content:space-between;gap:18rpx}.pricing-row__head>view{display:flex;min-width:0;flex:1;flex-direction:column;gap:12rpx}.pricing-row__head>view text:first-child{overflow:hidden;color:var(--zx-color-title);font-size:23rpx;font-weight:750;text-overflow:ellipsis;white-space:nowrap}.pricing-row__head>view .pricing-row__owner{align-self:flex-start;max-width:100%;box-sizing:border-box;padding:8rpx 14rpx;border-radius:10rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:24rpx;font-weight:600;line-height:1.5;overflow-wrap:anywhere}.pricing-row__head>text{flex:0 0 auto;color:var(--zx-color-muted);font-size:20rpx;white-space:nowrap}.pricing-row__amount{display:flex;justify-content:space-between;margin-top:14rpx;padding-top:14rpx;border-top:1rpx solid var(--zx-color-border);color:var(--zx-color-muted);font-size:21rpx}.pricing-row__amount text:last-child{color:var(--zx-color-title);font-weight:800}.approval-readonly{margin:20rpx 0;padding:22rpx 26rpx;border-radius:14rpx;background:#edf4f0;color:var(--zx-color-muted);font-size:23rpx;line-height:1.7}
</style>

