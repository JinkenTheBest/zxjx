<script setup lang="ts">
import { ref, watch } from 'vue'
import { onLoad, onShow, onUnload } from '@dcloudio/uni-app'
import { monthlyExpenseStatusLabel, monthlyExpenseTypeLabel } from '@/api/monthlyExpense'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { normalizeLongId } from '@/domain/longId'
import { effectiveAmount, formatTaxDetail } from '@/domain/taxAmount'
import { navigateBack, navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { authState } from '@/stores/auth'
import MonthlyExpensePreview from './MonthlyExpensePreview.vue'
import MonthlyExpenseAllocation from './MonthlyExpenseAllocation.vue'
import { formatMonthlyMonth, monthlyFailure, useMonthlyExpense, useMonthlyExpenseDetail } from './useMonthlyExpense'

const recordId = ref(''), groupId = ref(''), queryAllowed = ref(false), canUpdate = ref(false), canConfirm = ref(false), navigationError = ref('')
const allowed = (action: string) => decidePermission(`project:monthly-expense:${action}`) === 'allowed'
const data = useMonthlyExpenseDetail(() => recordId.value, () => allowed('query'), () => groupId.value)
const { detail, group, loading, error, history, historyLoading, historyError, historyPage, historyTotal } = data
const expandedHistoryId = ref('')
const snapshotSide = ref<'before' | 'after'>('after')
const toggleHistory = (id: string) => {
  expandedHistoryId.value = expandedHistoryId.value === id ? '' : id
  snapshotSide.value = 'after'
}
watch(history, () => { expandedHistoryId.value = '' })
const action = useMonthlyExpense(allowed, async () => { uni.showToast({ title: '月度费用已确认', icon: 'success' }); if (!await data.load()) throw new Error('刷新失败') })
const { preview, visible, busy, target, error: actionError, notice, loading: actionLoading, save, restart, close } = action
const refreshPermissions = () => {
  queryAllowed.value = allowed('query'); canUpdate.value = allowed('update'); canConfirm.value = allowed('confirm')
  if (!queryAllowed.value) {
    detail.value = undefined; group.value = undefined; history.value = []; historyTotal.value = 0
    visible.value = false; target.value = undefined
    void data.load()
  } else if (!canConfirm.value) { visible.value = false; target.value = undefined }
}
const load = async () => {
  refreshPermissions()
  try {
    if (!await requireSession()) return
    queryAllowed.value = allowed('query'); canUpdate.value = allowed('update'); canConfirm.value = allowed('confirm')
    await data.load()
  } catch (cause) { error.value = monthlyFailure(cause, '月度费用详情读取') }
}
const edit = async () => {
  if (groupId.value || loading.value || busy.value || !allowed('query') || !allowed('update') || !detail.value || error.value) return
  try { await navigateTo(`/pages/monthly-expense/form?id=${encodeURIComponent(recordId.value)}`) }
  catch { navigationError.value = '月度费用修改页面打开失败：请重试' }
}
const confirm = async () => {
  if (groupId.value || loading.value || busy.value || !allowed('query') || !allowed('confirm') || detail.value?.record.status !== 'pending' || error.value) return
  await action.open('confirm', recordId.value)
}
const back = async () => { if (busy.value) return; try { await navigateBack() } catch { navigationError.value = '月度费用返回失败：请重试' } }
watch(historyPage, () => void data.loadHistory())
// 默认异步侦听，等 refreshAuth 将权限写入存储后再读取。
watch(() => [authState.permissions, authState.token, authState.ready], refreshPermissions)
onLoad((query) => {
  recordId.value = query?.id !== undefined ? normalizeLongId(query.id) || 'invalid' : ''
  groupId.value = query?.groupId !== undefined ? normalizeLongId(query.groupId) || 'invalid' : ''
})
onShow(() => void load())
onUnload(() => { data.dispose(); action.dispose() })
</script>

<template>
  <view class="business-page secondary-page monthly-detail-page">
    <PageHeader :title="groupId ? '月度费用来源' : '月度费用详情'" eyebrow="财务管理" back :back-action="back" />
    <BusinessState v-if="loading" type="loading" title="月度费用详情加载中" />
    <BusinessState v-else-if="!queryAllowed" type="denied" title="无月度费用查看权限" :description="error" />
    <BusinessState v-else-if="error" type="error" title="月度费用详情加载失败" :description="error" />
    <text v-if="notice" class="notice">{{ notice }}</text><text v-if="navigationError" class="form-error">{{ navigationError }}</text>
    <button v-if="queryAllowed" class="refresh-action" data-action="refresh" :disabled="loading || busy" @click="load">刷新详情与历史</button>
    <template v-if="(detail || group) && queryAllowed && !loading && !error">
      <view v-if="detail" class="record-card zx-card">
        <view class="record-heading"><text>{{ formatMonthlyMonth(detail.record.expenseMonth) }} · {{ monthlyExpenseTypeLabel(detail.record.expenseType) }}</text><text class="business-status">{{ monthlyExpenseStatusLabel(detail.record.status) }}</text></view>
        <view class="record-amount"><text>本笔有效金额（元）</text><text data-field="totalAmount">{{ formatNumber(effectiveAmount(detail.record.totalAmount, detail.record.netTotalAmount)) }}</text></view>
        <view class="detail-row"><text>含税原值</text><text>{{ formatTaxDetail(detail.record.totalAmount) }}</text></view>
        <view class="detail-row"><text>税率</text><text>{{ formatTaxDetail(detail.record.taxRate, '%') }}</text></view>
        <view class="detail-row"><text>税后金额</text><text>{{ formatTaxDetail(detail.record.netTotalAmount) }}</text></view>
        <view class="detail-row"><text>录入人</text><text>{{ detail.record.creatorName || '—' }}</text></view><view class="detail-row"><text>录入时间</text><text>{{ formatDate(detail.record.createTime, true) }}</text></view>
        <template v-if="detail.record.status==='confirmed'"><view class="detail-row"><text>确认人</text><text>{{ detail.record.confirmUserName || '—' }}</text></view><view class="detail-row"><text>确认时间</text><text>{{ formatDate(detail.record.confirmTime, true) }}</text></view></template>
      </view>
      <view v-else-if="group" class="record-card zx-card"><view class="record-heading"><text>{{ formatMonthlyMonth(group.expenseMonth) }} · {{ monthlyExpenseTypeLabel(group.expenseType) }}</text><text class="business-status">来源汇总</text></view><text class="history-note">本页展示同月同类型的有效分摊和历史，不对应单笔录入记录。</text></view>
      <MonthlyExpensePreview v-if="detail?.preview" :preview="detail.preview" />
      <view class="section-card zx-card" data-section="current" data-snapshot="current"><text class="section-title">本月当前有效分摊</text><MonthlyExpenseAllocation :monthly="group || detail?.monthly" /></view>
      <view class="history-section" data-section="history">
        <text class="section-title">本月操作历史</text><text class="history-note">旧快照仅用于追溯，不再累计到当前成本。</text>
        <BusinessState v-if="historyLoading" type="loading" title="操作历史加载中" />
        <template v-else-if="historyError"><BusinessState type="error" title="操作历史加载失败" :description="historyError" /><button class="refresh-action" data-action="history-retry" @click="data.loadHistory">重新加载历史</button></template>
        <BusinessState v-else-if="!history.length" type="empty" title="暂无操作历史" />
        <template v-else>
          <view v-for="item in history" :key="item.id" class="history-item zx-card" :data-history-id="item.id">
            <view class="history-heading"><text>{{ item.actionName }}</text><text>{{ item.operatorName || '—' }}</text></view><text class="history-time">{{ formatDate(item.operateTime, true) }}</text><text v-if="item.reason" class="history-reason" :class="{ 'history-reason--collapsed': expandedHistoryId !== item.id }">{{ item.reason }}</text>
            <button class="history-toggle" :aria-expanded="expandedHistoryId === item.id" @click="toggleHistory(item.id)"><text>{{ expandedHistoryId === item.id ? '收起分摊记录' : '展开分摊记录' }}</text><uni-icons :type="expandedHistoryId === item.id ? 'top' : 'bottom'" :size="16" color="#338a73" /></button>
            <view v-if="expandedHistoryId === item.id" class="history-snapshots">
              <view class="snapshot-tabs"><button :class="{ selected: snapshotSide === 'before' }" @click="snapshotSide = 'before'">操作前</button><button :class="{ selected: snapshotSide === 'after' }" @click="snapshotSide = 'after'">操作后</button></view>
              <view v-if="snapshotSide === 'before'" class="snapshot" data-snapshot="before">
                <template v-if="item.beforeSnapshot?.record">
                  <view class="snapshot-record"><text>含税原值</text><text data-field="totalAmount">{{ formatTaxDetail(item.beforeSnapshot.record.totalAmount) }}</text></view>
                  <view class="snapshot-record"><text>税率</text><text>{{ formatTaxDetail(item.beforeSnapshot.record.taxRate, '%') }}</text></view>
                  <view class="snapshot-record"><text>税后金额</text><text>{{ formatTaxDetail(item.beforeSnapshot.record.netTotalAmount) }}</text></view>
                </template>
                <MonthlyExpenseAllocation :monthly="item.beforeSnapshot?.monthly" />
              </view>
              <view v-else class="snapshot" data-snapshot="after">
                <template v-if="item.afterSnapshot?.record">
                  <view class="snapshot-record"><text>含税原值</text><text data-field="totalAmount">{{ formatTaxDetail(item.afterSnapshot.record.totalAmount) }}</text></view>
                  <view class="snapshot-record"><text>税率</text><text>{{ formatTaxDetail(item.afterSnapshot.record.taxRate, '%') }}</text></view>
                  <view class="snapshot-record"><text>税后金额</text><text>{{ formatTaxDetail(item.afterSnapshot.record.netTotalAmount) }}</text></view>
                </template>
                <MonthlyExpenseAllocation :monthly="item.afterSnapshot?.monthly" />
              </view>
            </view>
          </view>
          <BusinessPager v-model:page="historyPage" :page-size="10" :total="historyTotal" />
        </template>
      </view>
      <view v-if="!groupId && detail && (canUpdate || (canConfirm && detail.record.status==='pending'))" class="monthly-footer"><view class="monthly-footer__inner"><button v-if="canUpdate" class="secondary-submit" data-action="edit" :disabled="busy" @click="edit">修改金额</button><button v-if="canConfirm && detail.record.status==='pending'" class="primary-submit" data-action="confirm" :disabled="busy" @click="confirm">确认费用</button></view></view>
    </template>
    <view v-if="visible" class="confirm-mask" @click="close"><view class="confirm-sheet" @click.stop><text class="section-title">确认本笔费用</text><BusinessState v-if="actionLoading" type="loading" title="读取本笔最新金额" /><template v-else-if="target"><text class="confirm-copy">{{ target.expenseMonth }} · {{ monthlyExpenseTypeLabel(target.expenseType) }}</text><text class="confirm-amount">{{ formatNumber(effectiveAmount(target.totalAmount, target.netTotalAmount)) }} 元</text><text class="confirm-copy">确认后纳入本月同类型费用合计并直接分摊，无需审批。</text></template><MonthlyExpensePreview v-if="preview && !actionLoading" :preview="preview" /><text v-if="actionError" class="form-error">{{ actionError }}</text><text v-if="notice" class="notice">{{ notice }}</text><button v-if="actionError" class="refresh-action" data-action="restart" :disabled="busy" @click="restart">按最新金额重新读取</button><view class="confirm-actions"><button class="secondary-submit" :disabled="busy" @click="close">取消</button><button class="primary-submit" data-action="save" :disabled="busy || !target || !preview" @click="save">{{ busy ? '处理中…' : '确认分摊' }}</button></view></view></view>
  </view>
</template>

<style scoped>
.history-heading{align-items:flex-start}.history-heading>text:first-child{min-width:0;flex:1;overflow-wrap:anywhere}.history-heading>text:last-child{max-width:35%;text-align:right;overflow-wrap:anywhere}.history-reason.history-reason--collapsed{display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}.history-toggle{display:flex;align-items:center;justify-content:space-between;gap:16rpx;width:100%;margin:18rpx 0 0;padding:14rpx 0 0;border:0;border-top:1rpx solid var(--zx-color-border);border-radius:0;background:transparent;color:var(--zx-color-primary-dark);font-size:23rpx;line-height:1.6}.history-toggle::after,.snapshot-tabs button::after{border:0}.snapshot-tabs{display:flex;gap:8rpx;padding:6rpx;margin-top:22rpx;border-radius:12rpx;background:#f0f3f6}.snapshot-tabs button{flex:1;min-width:0;margin:0;padding:0 16rpx;border:0;border-radius:9rpx;background:transparent;color:var(--zx-color-muted);font-size:24rpx;line-height:64rpx}.snapshot-tabs button.selected{background:#fff;color:var(--zx-color-primary-dark);font-weight:600}.history-snapshots .snapshot{margin-top:20rpx;padding-top:0;border-top:0}
.monthly-detail-page{padding-bottom:calc(170rpx + env(safe-area-inset-bottom))}.record-card,.section-card,.history-item{margin-top:18rpx;padding:26rpx}.record-heading{display:flex;align-items:center;justify-content:space-between;gap:12rpx;color:var(--zx-color-title);font-size:27rpx}.record-amount{display:flex;justify-content:space-between;align-items:baseline;gap:16rpx;margin:26rpx 0 18rpx}.record-amount text:first-child{color:var(--zx-color-muted);font-size:24rpx}.record-amount text:last-child{color:var(--zx-color-primary-dark);font-size:36rpx;font-weight:600;overflow-wrap:anywhere}.detail-row{padding:12rpx 0}.section-title{display:block;margin-bottom:20rpx;color:var(--zx-color-title);font-size:29rpx;font-weight:600}.history-section{margin-top:36rpx}.history-note,.history-time,.history-reason{display:block;color:var(--zx-color-muted);font-size:23rpx;line-height:1.65}.history-note{margin-top:-10rpx;margin-bottom:18rpx}.history-heading{display:flex;justify-content:space-between;gap:16rpx;color:var(--zx-color-title);font-size:26rpx}.history-time{margin-top:8rpx}.history-reason{margin-top:12rpx;color:var(--zx-color-title)}.snapshot{margin-top:22rpx;padding-top:22rpx;border-top:1rpx solid var(--zx-color-border)}.snapshot-title{display:block;margin-bottom:16rpx;color:var(--zx-color-primary-dark);font-size:25rpx;font-weight:600}.snapshot-record{display:flex;justify-content:space-between;gap:16rpx;margin-bottom:18rpx;color:var(--zx-color-title);font-size:24rpx}.snapshot-record text:last-child{overflow-wrap:anywhere}.refresh-action{margin:14rpx 0;padding:12rpx 0;border:0;background:transparent;color:var(--zx-color-primary-dark);font-size:24rpx;line-height:1.6}.notice,.form-error{display:block;margin-top:16rpx;font-size:24rpx;line-height:1.65}.notice{color:var(--zx-color-primary-dark)}.monthly-footer{position:fixed;z-index:80;bottom:0;left:0;right:0}.monthly-footer__inner{display:flex;gap:16rpx;width:100%;max-width:520px;box-sizing:border-box;margin:0 auto;padding:18rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));background:var(--zx-color-page,#f6f5f1)}.monthly-footer button,.confirm-actions button{flex:1;height:88rpx;margin:0;padding:0 18rpx;border-radius:18rpx;font-size:27rpx;line-height:88rpx}.primary-submit{border:0}.confirm-mask{position:fixed;inset:0;z-index:1300;display:flex;justify-content:center;align-items:flex-end;background:rgba(25,43,39,.32);padding:0 18rpx}.confirm-sheet{max-height:85vh;overflow-y:auto;box-sizing:border-box;width:100%;max-width:520px;padding:28rpx 28rpx calc(24rpx + env(safe-area-inset-bottom));border-radius:28rpx 28rpx 0 0;background:#fff}.confirm-copy{display:block;color:var(--zx-color-muted);font-size:25rpx;line-height:1.65}.confirm-amount{display:block;margin:20rpx 0;color:var(--zx-color-primary-dark);font-size:36rpx;font-weight:600;overflow-wrap:anywhere}.confirm-actions{display:flex;gap:16rpx;margin-top:26rpx}
.monthly-detail-page .form-error{padding:0;background:transparent}
</style>
