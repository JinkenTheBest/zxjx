<script setup lang="ts">
import { onLoad } from '@dcloudio/uni-app'
import BusinessState from '@/components/BusinessState.vue'
import ReconciliationAmounts from './ReconciliationAmounts.vue'
import ReconciliationPreview from './ReconciliationPreview.vue'
import ReconciliationReceiptTrace from './ReconciliationReceiptTrace.vue'
import PageHeader from '@/components/PageHeader.vue'
import { normalizeLongId } from '@/domain/longId'
import { useBusinessDetail } from '@/platform/useBusinessDetail'
import { computed, ref } from 'vue'
import { getOutsourcingDetail, type OutsourcingRow, type OutsourcingType } from '@/api/outsourcing'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { effectiveReconciliationPayable } from '@/domain/outsourcingActions'
import { formatTaxDetail } from '@/domain/taxAmount'
const definitions = {
  vendor: { title: '外协供应商', permission: 'project:outsourcing-vendor' }, order: { title: '外协订单', permission: 'project:outsourcing-order' },
  issue: { title: '外协发出', permission: 'project:outsourcing-issue' }, receipt: { title: '外协返回', permission: 'project:outsourcing-receipt' },
  reconciliation: { title: '外协对账', permission: 'project:outsourcing-reconciliation' }
} as const
const type = ref<OutsourcingType>('order'), invalidType = ref(false)
const { id, detail, loading, error, load } = useBusinessDetail('外协详情读取', () => `${definitions[type.value].permission}:query`, value => {
  if (invalidType.value) throw new Error('外协详情读取：业务类型无效')
  return getOutsourcingDetail(type.value, value)
})
onLoad(query => {
  id.value = normalizeLongId(query?.id) || ''
  const value = String(query?.type || 'order')
  invalidType.value = !Object.prototype.hasOwnProperty.call(definitions, value)
  if (!invalidType.value) type.value = value as OutsourcingType
})
const numberOf = (row: OutsourcingRow) => ({vendor:row.vendorCode,order:row.orderNo,issue:row.issueNo,receipt:row.receiptNo,reconciliation:row.reconciliationNo}[type.value] || '单号不可用')
const itemLabel = (value?: string) => ({INPUT:'送修产品',OUTPUT:'维修返回产品',REPAIRED_RETURN:'修好返回',UNUSED_INPUT_RETURN:'未修好返回'}[value||''] || '维修产品')
const statusLabel = (value?: string) => ({ ACTIVE: '启用', DISABLED: '停用', DRAFT: '草稿', RELEASED: '已发布', IN_PROGRESS: '进行中', PARTIALLY_RECEIVED: '部分返回', PENDING_RECONCILIATION: '待对账', RECONCILED: '已对账', CANCELLED: '已取消', CONFIRMED: '已确认', REVERSED: '已冲销' }[value || ''] || '未知状态')
const isHistorical = (row: OutsourcingRow) => type.value !== 'vendor' && row.virtualFlow !== true
const productSummary = computed(() => {
  const row = detail.value
  if (!row) return []
  const amount = type.value === 'reconciliation' ? effectiveReconciliationPayable(row) : row.payableAmount ?? row.serviceGrossAmount
  const rows = [
    { label: '产品', value: row.productNameSnapshot || '产品未命名' },
    { label: '项目数量', value: `${formatNumber(row.productQtySnapshot)} ${row.productUnitSnapshot || ''}` },
    { label: row.finalPayableAmount != null ? '有效应付金额' : '应付/服务费', value: formatTaxDetail(amount) }
  ]
  if (type.value === 'reconciliation' && row.finalPayableAmount != null) {
    rows.push(
      { label: '最终含税应付原额', value: formatTaxDetail(row.finalPayableAmount) },
      { label: '最终应付税率', value: formatTaxDetail(row.finalTaxRate, '%') },
      { label: '最终税后金额', value: formatTaxDetail(row.finalNetPayableAmount) }
    )
  }
  return rows
})
</script>
<template>
<view class="business-page secondary-page">
<PageHeader title="外协详情" back />
<BusinessState v-if="loading" type="loading" title="正在读取外协详情" />
<BusinessState v-else-if="error" type="error" title="外协详情加载失败" :description="error" @click="load" />
<template v-else-if="detail">
<view v-if="isHistorical(detail)" class="history-tag">历史实仓单据 · 只读</view>
    <view class="form-card zx-card info-section">
      <text class="info-section-title">{{ numberOf(detail) }}</text>
      <view class="detail-list">
        <view v-if="type === 'issue' || type === 'receipt' || type === 'reconciliation'" class="detail-row">
          <text>原外协订单号</text><text>{{ detail.orderNo || '单号不可用' }}</text>
        </view>
        <view v-for="item in [['项目',detail.projectName||'—'],['供应商',detail.vendorName||detail.vendorNameSnapshot||'—'],['状态',statusLabel(detail.status)],['创建时间',formatDate(detail.createTime,true)]]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view>
      </view>
    </view>
    <view v-if="type === 'vendor'" class="form-card zx-card info-section">
      <text class="info-section-title">供应商资料</text>
      <view class="detail-list">
        <view class="detail-row"><text>联系人</text><text>{{ detail.contactName || '—' }}</text></view>
        <view class="detail-row"><text>联系电话</text><text>{{ detail.contactPhone || '—' }}</text></view>
        <view class="detail-row"><text>税号</text><text>{{ detail.taxNumber || '—' }}</text></view>
      </view>
    </view>
    <view v-else class="form-card zx-card info-section">
      <text class="info-section-title">产品与费用</text>
      <view class="detail-list">
        <view v-for="item in productSummary" :key="item.label" class="detail-row"><text>{{ item.label }}</text><text>{{ item.value }}</text></view>
      </view>
    </view>
    <ReconciliationPreview v-if="type === 'reconciliation' && detail.virtualFlow === true && detail.status === 'DRAFT'" :key="detail.id" :id="detail.id" payable-tax-shown />
    <ReconciliationAmounts v-if="type === 'reconciliation' && (detail.status === 'CONFIRMED' || detail.status === 'REVERSED')" :detail="detail" payable-tax-shown />
    <ReconciliationReceiptTrace v-if="type === 'reconciliation' && detail.receiptSnapshots != null" :receipts="detail.receiptSnapshots" frozen />
    <view class="form-card zx-card info-section"><text class="info-section-title">计划与说明</text><view class="detail-list"><view v-for="item in [['计划开始',formatDate(detail.plannedStartDate)],['计划结束',formatDate(detail.plannedEndDate)],['备注',detail.remark||'—']]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view></view>
    <view v-if="detail.items?.length" class="form-card zx-card info-section">
      <text class="info-section-title">产品明细</text>
      <view v-for="(item,index) in detail.items" :key="item.id||index" class="item-card">
        <text>明细 {{ index+1 }} · {{ itemLabel(item.itemType||item.itemRole) }}</text>
        <text>数量 {{ formatNumber(item.quantity||item.plannedQuantity) }} {{ item.unitSnapshot||'' }}</text>
        <template v-if="type === 'order'">
          <text>有效参考服务单价 {{ formatTaxDetail(item.netUnitPrice ?? item.taxIncludedUnitPriceText ?? item.taxIncludedUnitPrice) }}</text>
          <text>原含税参考单价 {{ formatTaxDetail(item.taxIncludedUnitPriceText ?? item.taxIncludedUnitPrice) }}</text>
          <text>参考税率 {{ formatTaxDetail(item.taxRate, '%') }}</text>
          <text>参考税后单价 {{ formatTaxDetail(item.netUnitPrice) }}</text>
        </template>
      </view>
    </view>
</template><view class="empty-gap" /></view>
</template>
<style scoped>
.history-tag{display:inline-flex;margin-bottom:14rpx;padding:7rpx 12rpx;border-radius:999rpx;background:#f1f3f5;color:#68727d;font-size:18rpx}
.detail-card{margin-top:20rpx}.detail-head{display:flex;align-items:center;justify-content:space-between}
.item-card{display:flex;flex-direction:column;gap:7rpx;margin-top:14rpx;padding:17rpx;border-radius:15rpx;background:var(--zx-color-primary-soft);font-size:21rpx;overflow-wrap:anywhere}.item-card text:first-child{font-weight:800}
</style>
