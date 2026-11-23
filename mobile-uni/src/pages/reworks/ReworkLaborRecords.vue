<script setup lang="ts">
import { onMounted } from 'vue'
import type { ReworkLaborRecord, ReworkRecord } from '@/api/quality'
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import { formatDate, today } from '@/domain/businessDisplay'
import { formatTaxDetail, isSavedTaxRateLocked, taxRateError } from '@/domain/taxAmount'
import { useReworkLabor } from './useReworkLabor'

const props = defineProps<{ record: ReworkRecord; canUpdate: boolean }>()
const emit = defineEmits<{ (event: 'changed'): void }>()
const { rows, total, pageNo, pageSize, loading, loadError, createError, revisionError, createBusy, revisionBusy, editingId, createForm, revisionForms, canEdit, canCreate, load, create, openRevision, rebaseRevision, revise } = useReworkLabor(() => props.record, () => props.canUpdate, () => emit('changed'))
const submitCreate = async () => { if (await create()) uni.showToast({ title: '实际工费已上报', icon: 'success' }) }
const submitRevision = async (row: ReworkLaborRecord) => { if (await revise(row)) uni.showToast({ title: '本笔工费已更正', icon: 'success' }) }
const completionBlocker = () => {
  if (loading.value || createBusy.value || revisionBusy.value) return '请等待工费读取或保存完成'
  if (loadError.value) return '工费明细读取失败，请重试后核对'
  if (createForm.costAmount.trim() || isSavedTaxRateLocked(createForm.taxRate) || taxRateError(createForm.taxRate) || createForm.remark.trim() || editingId.value) return '请先保存工费，或清空未提交的金额、税率、备注并退出更正'
  return ''
}
defineExpose({ completionBlocker })
onMounted(() => load())
</script>

<template>
  <view class="labor-records">
    <view class="labor-heading"><text class="form-card__title">返工工费登记</text><button class="labor-link" :disabled="loading" @click="load()">刷新明细</button></view>
    <text class="labor-note">逐月填写实际金额，上报成功即计入项目成本。</text>
    <text v-if="loading" class="labor-note">正在读取工费明细…</text>
    <text v-if="loadError" class="form-error">{{ loadError }}</text>
    <text v-else-if="!loading&&!rows.length" class="labor-note">暂无已上报的实际工费。</text>
    <view v-for="row in rows" :key="row.id" class="labor-row">
      <view class="labor-row__head"><text>{{ row.laborMonth }} 月工费</text><text class="labor-amount">有效工费 {{ formatTaxDetail(row.costAmount) }}</text></view>
      <view class="detail-list">
        <view class="detail-row"><text>含税工费</text><text>{{ formatTaxDetail(row.originalCostAmount) }}</text></view>
        <view class="detail-row"><text>税率</text><text>{{ formatTaxDetail(row.taxRate, '%') }}</text></view>
        <view class="detail-row"><text>税后工费</text><text>{{ formatTaxDetail(row.netCostAmount) }}</text></view>
        <view class="detail-row"><text>工费日期</text><text>{{ row.feeDate }}</text></view>
        <view v-if="row.creatorName" class="detail-row"><text>记录人</text><text>{{ row.creatorName }}</text></view>
        <view class="detail-row"><text>记录时间</text><text>{{ formatDate(row.createTime,true) }}</text></view>
        <view class="detail-row"><text>工费备注</text><text>{{ row.remark||'—' }}</text></view>
      </view>
      <button v-if="canEdit&&editingId!==row.id" class="labor-link labor-row__action" :disabled="revisionBusy" @click="openRevision(row)">更正本笔工费</button>
      <view v-if="canEdit&&editingId===row.id" class="labor-form">
        <text class="form-card__title">更正本笔工费</text>
        <TaxAmountFields v-model:amount="revisionForms[row.id].costAmount" v-model:tax-rate="revisionForms[row.id].taxRate"
          amount-label="含税工费（元）*" net-label="税后工费（元）"
          :amount-disabled="revisionBusy" :locked="revisionBusy || revisionForms[row.id].taxRateLocked" />
        <label class="form-field"><text>新工费日期 *</text><BusinessDatePicker :start="today()" :value="revisionForms[row.id].feeDate" :disabled="revisionBusy" @change="revisionForms[row.id].feeDate=String($event.detail.value)"><view class="picker-like">{{ revisionForms[row.id].feeDate }}</view></BusinessDatePicker></label>
        <label class="form-field"><text>更正原因 *</text><textarea v-model="revisionForms[row.id].reason" :disabled="revisionBusy" /></label>
        <text v-if="revisionError" class="form-error">{{ revisionError }}</text>
        <view class="business-actions"><button class="primary-submit" :disabled="revisionBusy" @click="submitRevision(row)">{{ revisionBusy?'处理中…':'确认更正' }}</button><button :disabled="revisionBusy" @click="editingId=''">取消</button></view>
        <text class="labor-note">保留当前输入可继续重试；放弃后会清空本次输入，重新读取最新有效工费。</text>
        <button class="labor-link" :disabled="revisionBusy||loading" @click="rebaseRevision(row)">放弃本次更正，按最新值重新填写</button>
      </view>
    </view>
    <view v-if="total>pageSize" class="labor-pagination"><button :disabled="loading||pageNo<=1" @click="load(pageNo-1)">上一页</button><text>第 {{ pageNo }} 页 · 共 {{ total }} 笔</text><button :disabled="loading||pageNo*pageSize>=total" @click="load(pageNo+1)">下一页</button></view>
    <view v-if="canCreate" class="labor-form labor-create">
      <text class="form-card__title">上报实际工费</text>
      <TaxAmountFields v-model:amount="createForm.costAmount" v-model:tax-rate="createForm.taxRate"
        amount-label="含税工费（元）*" net-label="税后工费（元）" placeholder="可填 0"
        :amount-disabled="createBusy" :locked="createBusy" />
      <label class="form-field"><text>工费日期 *</text><BusinessDatePicker :start="today()" :value="createForm.feeDate" :disabled="createBusy" @change="createForm.feeDate=String($event.detail.value)"><view class="picker-like">{{ createForm.feeDate }}</view></BusinessDatePicker></label>
      <text class="labor-note">费用月份：{{ createForm.feeDate?createForm.feeDate.slice(0,7):'请选择工费日期' }}</text>
      <label class="form-field"><text>工费备注</text><textarea v-model="createForm.remark" placeholder="可填写本次工费说明" :disabled="createBusy" /></label>
      <text v-if="createError" class="form-error">{{ createError }}</text>
      <button class="primary-submit" :disabled="createBusy" @click="submitCreate">{{ createBusy?'正在上报…':'上报实际工费' }}</button>
    </view>
    <text v-else-if="record.status==='voided'" class="labor-note">已作废返工仅供查看，工费明细可继续查询。</text>
    <text v-else-if="canEdit&&['pending_recheck','recheck_qualified','recheck_unqualified'].includes(record.status)" class="labor-note">返工已完成，可更正已有工费。</text>
  </view>
</template>

<style scoped>
.labor-records .labor-heading .form-card__title{margin:0}
.labor-records .labor-heading{padding-bottom:20rpx;border-bottom:1rpx solid var(--zx-color-border);flex-wrap:wrap}
.labor-records .labor-row{padding:24rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:var(--zx-color-surface-muted,#f9fbfc)}
.labor-records .labor-row__head{flex-wrap:wrap;padding-bottom:18rpx;border-bottom:1rpx solid var(--zx-color-border)}
.labor-records .labor-amount{min-width:0;white-space:normal;overflow-wrap:anywhere}
.labor-records .labor-row__action{padding:14rpx 20rpx;border:1rpx solid var(--zx-color-border);border-radius:12rpx;background:#fff}
.labor-records .labor-form{padding:24rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff}
.labor-records .form-error{padding:0;background:transparent}
.labor-records .labor-create{margin-top:20rpx;background:var(--zx-color-primary-soft)}
.labor-records.labor-records{padding-top:0;border-top:0}
.labor-records{display:flex;flex-direction:column;gap:18rpx;padding-top:24rpx;border-top:1rpx solid var(--zx-color-border)}.labor-heading,.labor-row__head{display:flex;align-items:center;justify-content:space-between;gap:18rpx}.labor-note{color:var(--zx-color-muted);font-size:25rpx;line-height:1.7}.labor-link{margin:0;padding:0;border:0;background:transparent;color:var(--zx-color-primary-dark);font-size:25rpx;line-height:1.6}.labor-link::after{border:0}.labor-link[disabled]{opacity:.5}.labor-row{display:flex;flex-direction:column;gap:16rpx;padding:22rpx 0;border-top:1rpx solid var(--zx-color-border)}.labor-row__head{color:var(--zx-color-title);font-size:28rpx;font-weight:600}.labor-amount{white-space:nowrap;font-variant-numeric:tabular-nums}.labor-row__action{align-self:flex-end}.labor-form{display:flex;flex-direction:column;gap:18rpx;padding-top:20rpx;border-top:1rpx solid var(--zx-color-border)}.labor-pagination{display:flex;align-items:center;justify-content:space-between;gap:12rpx;color:var(--zx-color-muted);font-size:24rpx}.labor-pagination button{margin:0;font-size:24rpx}.labor-create{margin-top:4rpx}
</style>
