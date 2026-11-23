<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onUnload } from '@dcloudio/uni-app'
import type { MonthlyExpenseType } from '@/api/monthlyExpense'
import { monthlyExpenseTypeLabel } from '@/api/monthlyExpense'
import BusinessMonthPicker from '@/components/BusinessMonthPicker.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import { eventValue } from '@/domain/businessDisplay'
import { isSavedTaxRateLocked } from '@/domain/taxAmount'
import { navigateBack } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { formatMonthlyMonth, monthlyFailure, useMonthlyExpense } from './useMonthlyExpense'

const starting = ref(true), access = ref(false)
const types = [{ label: '制造费用', value: 'manufacturing' }, { label: '五险一金', value: 'social_insurance' }]
const allowed = (action: string) => decidePermission(`project:monthly-expense:${action}`) === 'allowed'
const state = useMonthlyExpense(allowed, async () => { uni.showToast({ title: '月度费用已保存', icon: 'success' }); await navigateBack() })
const { form, mode, target, loading, busy, error, notice, completed, save, restart } = state
const setType = (value: string | number) => { form.expenseType = value as MonthlyExpenseType }
const cancel = async () => { if (busy.value) return; try { await navigateBack() } catch { error.value = '月度费用返回失败：请使用左上角返回入口重试' } }
onLoad(async (query) => {
  try {
    if (!await requireSession()) return
    const action = query?.id !== undefined ? 'update' : 'create'
    access.value = allowed(action) && (action === 'create' || allowed('query'))
    await state.open(action, query?.id)
  } catch (cause) { error.value = monthlyFailure(cause, '月度费用表单读取') }
  finally { starting.value = false }
})
onUnload(state.dispose)
</script>

<template>
  <view class="business-page secondary-page monthly-form-page">
    <PageHeader :title="mode==='update' ? '修改费用金额' : '新增月度费用'" eyebrow="财务管理" back :back-action="cancel" />
    <BusinessState v-if="starting || loading" type="loading" title="月度费用表单加载中" />
    <BusinessState v-else-if="!access" type="denied" title="无月度费用操作权限" :description="error" />
    <view v-else class="form-card zx-card">
      <text class="form-note">{{ mode==='update' ? '已确认费用保存后自动重算月度分摊。' : '同月同类型可录入多笔，保存后由有权限的人员确认，无需审批。' }}</text>
      <template v-if="mode==='create' || target">
        <label class="form-field" data-field="expenseMonth"><text>费用月份 *</text><BusinessMonthPicker v-if="mode==='create'" :value="form.expenseMonth" :disabled="busy || completed" @change="form.expenseMonth=eventValue($event)"><view class="picker-like">{{ formatMonthlyMonth(form.expenseMonth) || '请选择费用月份' }}</view></BusinessMonthPicker><view v-else class="readonly-value">{{ formatMonthlyMonth(form.expenseMonth) }}</view></label>
        <label class="form-field" data-field="expenseType"><text>费用类型 *</text><BusinessPicker v-if="mode==='create'" :model-value="form.expenseType" :options="types" :disabled="busy || completed" title="选择费用类型" @update:model-value="setType" /><view v-else class="readonly-value">{{ monthlyExpenseTypeLabel(form.expenseType) }}</view></label>
        <TaxAmountFields v-model:amount="form.totalAmount" v-model:tax-rate="form.taxRate" data-field="totalAmount"
          amount-label="含税金额（元） *" net-label="税后金额（元）" placeholder="最多2位小数"
          :amount-disabled="busy || completed" :locked="busy || completed || isSavedTaxRateLocked(target?.taxRate)" />
      </template>
      <text v-if="error" class="form-error">{{ error }}</text><text v-if="notice" class="form-note">{{ notice }}</text>
      <button v-if="mode==='update' && !completed" class="restart-action" data-action="restart" :disabled="busy" @click="restart">放弃本次修改，按最新金额重新填写</button>
    </view>
    <view v-if="access && !starting" class="monthly-footer"><view class="monthly-footer__inner"><button class="secondary-submit" :disabled="busy" @click="cancel">{{ completed ? '返回列表' : '取消' }}</button><button v-if="!completed" class="primary-submit" data-action="save" :disabled="busy || (mode==='update' && !target)" @click="save">{{ busy ? '保存中…' : '保存费用' }}</button></view></view>
  </view>
</template>

<style scoped>
.monthly-form-page{padding-bottom:calc(170rpx + env(safe-area-inset-bottom))}.form-card{margin-top:18rpx;padding:26rpx}.form-note{display:block;color:var(--zx-color-muted);font-size:24rpx;line-height:1.65}.picker-like,.readonly-value{display:flex;min-height:86rpx;align-items:center;padding:0 24rpx;border:1rpx solid var(--zx-color-border);border-radius:var(--zx-radius-control);background:#fff;color:var(--zx-color-title);font-size:27rpx}.readonly-value{background:var(--zx-color-surface-soft,#f5f7f3)}.restart-action{margin:22rpx 0 0;padding:10rpx 0;border:0;background:transparent;color:var(--zx-color-primary-dark);font-size:23rpx;line-height:1.7}.monthly-footer{position:fixed;z-index:80;bottom:0;left:0;right:0}.monthly-footer__inner{display:flex;gap:16rpx;width:100%;max-width:520px;box-sizing:border-box;margin:0 auto;padding:18rpx 28rpx calc(20rpx + env(safe-area-inset-bottom));background:var(--zx-color-page,#f6f5f1)}.monthly-footer button{flex:1;height:88rpx;margin:0;padding:0 18rpx;border-radius:18rpx;font-size:27rpx;line-height:88rpx}.monthly-footer .primary-submit{flex:1.6;border:0}.form-error{display:block;margin-top:18rpx}
.monthly-form-page .form-error{padding:0;background:transparent}
</style>
