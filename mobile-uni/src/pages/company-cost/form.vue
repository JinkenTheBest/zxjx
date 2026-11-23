<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'

import { createCompanyCost } from '@/api/companyCost'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import { createRequestId, eventValue, formatDate, today } from '@/domain/businessDisplay'
import { savedTaxRate, taxRateError } from '@/domain/taxAmount'
import { navigateBack } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const saving = ref(false)
const ready = ref(false)
const error = ref('')
const requestId = ref('')
const allowed = computed(() => decidePermission('project:company-cost:create'))
const form = reactive({ occurDate: today(), costType: '', amount: '', taxRate: '0', purpose: '', remark: '' })
const amountPattern = /^\d{1,16}(\.\d{1,2})?$/

const load = async () => {
  if (!await requireSession()) return
  if (allowed.value !== 'allowed') {
    error.value = '公司成本表单加载：当前账号没有新增权限'
    return
  }
  requestId.value = createRequestId('company-cost')
  ready.value = true
}

const cancel = async () => { if (!saving.value) await navigateBack() }
const save = async () => {
  if (saving.value || !ready.value) return
  if (allowed.value !== 'allowed') { error.value = '公司成本提交：当前账号没有新增权限'; return }
  const occurDate = formatDate(form.occurDate).replace('—', '')
  const costType = form.costType.trim()
  const amount = form.amount.trim()
  if (!occurDate || occurDate !== form.occurDate) { error.value = '公司成本提交：请选择有效的费用日期'; return }
  if (!costType) { error.value = '公司成本提交：请填写费用类型'; return }
  if (!amountPattern.test(amount)) { error.value = '公司成本提交：金额必须非负且最多16位整数和2位小数'; return }
  const rateError = taxRateError(form.taxRate)
  if (rateError) { error.value = `公司成本提交失败：${rateError}`; return }
  saving.value = true; error.value = ''
  try {
    await createCompanyCost({ requestId: requestId.value, occurDate, costType, amount, taxRate: savedTaxRate(form.taxRate), purpose: form.purpose.trim(), remark: form.remark.trim() })
    uni.showToast({ title: '公司费用已提交', icon: 'success' })
    await navigateBack()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '公司成本提交：保存失败，请重试'
  } finally {
    saving.value = false
  }
}

onLoad(() => void load())
</script>

<template>
  <view class="business-page company-cost-form-page secondary-page">
    <PageHeader title="新增公司费用" eyebrow="MANUAL COST" back />
    <BusinessState v-if="allowed === 'denied'" type="denied" title="无公司成本新增权限" :description="error" />
    <BusinessState v-else-if="!ready && !error" type="loading" title="公司成本表单加载中" />
    <view v-else class="form-card zx-card">
      <view class="form-intro"><text>手工登记</text><text class="data-value">登记公司运营支出</text><text>提交后直接计入公司成本，无需审批，已提交记录不可修改。</text></view>
      <label class="form-field"><text>费用日期 *</text><BusinessDatePicker :value="form.occurDate" @change="form.occurDate=eventValue($event)"><view class="picker-like">{{ form.occurDate || '请选择费用日期' }}</view></BusinessDatePicker></label>
      <label class="form-field"><text>费用类型 *</text><input v-model="form.costType" maxlength="255" placeholder="如水电费、办公用品" /></label>
      <TaxAmountFields v-model:amount="form.amount" v-model:tax-rate="form.taxRate"
        amount-label="含税金额（元） *" net-label="税后金额（元）" placeholder="最多2位小数"
        :amount-disabled="saving" :locked="saving" />
      <label class="form-field"><text>用途</text><textarea v-model="form.purpose" auto-height maxlength="1000" placeholder="填写费用用途" /></label>
      <label class="form-field"><text>备注</text><textarea v-model="form.remark" auto-height maxlength="1000" placeholder="填写补充说明（选填）" /></label>
      <text v-if="error" class="form-error">{{ error }}</text>
      <view class="form-actions"><button class="secondary-submit" :disabled="saving" @click="cancel">取消</button><button class="primary-submit" :disabled="saving || !ready" @click="save">{{ saving ? '提交中…' : '提交费用' }}</button></view>
    </view>
  </view>
</template>

<style scoped lang="scss">
.company-cost-form-page{padding-bottom:60rpx}.form-card{margin-top:18rpx}.form-intro{display:flex;flex-direction:column;gap:7rpx;margin:-24rpx -24rpx 22rpx;padding:25rpx 24rpx;border-radius:18rpx 18rpx 0 0;background:linear-gradient(135deg,#fff8e8,#edf9f5)}.form-intro text:first-child{color:var(--zx-color-warning);font-size:18rpx;font-weight:850;letter-spacing:2rpx}.form-intro .data-value{color:var(--zx-color-title);font-size:30rpx}.form-intro text:last-child{color:var(--zx-color-muted);font-size:21rpx;line-height:1.55}.picker-like{display:flex;height:82rpx;align-items:center;padding:0 22rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;color:var(--zx-color-title);font-size:25rpx}.form-field textarea{box-sizing:border-box;width:100%;min-height:120rpx;padding:20rpx 22rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;color:var(--zx-color-title);font-size:24rpx;line-height:1.55}.form-actions{display:grid;grid-template-columns:1fr 1.5fr;gap:14rpx}.form-actions button{width:100%;margin-top:24rpx}.primary-submit{border:0}
.company-cost-form-page .form-error{padding:0;background:transparent}
</style>
