<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'

import { createFreight } from '@/api/freight'
import { getProjectOptions } from '@/api/projectProcess'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessPicker, { type PickerOption } from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import { createRequestId, eventValue, formatDate } from '@/domain/businessDisplay'
import { deriveTaxAmount, formatTaxTotal, savedTaxRate, sumTaxAmounts, taxRateError } from '@/domain/taxAmount'
import { navigateBack } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

type AllocationForm = { projectId: string; allocatedAmount: string; taxRate: string }
const blankAllocation = (): AllocationForm => ({ projectId: '', allocatedAmount: '', taxRate: '0' })
const saving = ref(false), loading = ref(false), ready = ref(false), error = ref(''), requestId = ref('')
const attachmentEditor = ref<InstanceType<typeof AttachmentEditor>>()
const projectOptions = ref<PickerOption[]>([])
const allowed = computed(() => decidePermission('project:freight:create'))
const directions: PickerOption[] = [{ label: '回厂', value: 'INBOUND' }, { label: '出厂', value: 'OUTBOUND' }]
const form = reactive({ occurDate: '', direction: 'INBOUND', attachmentUrls: [] as string[], allocations: [blankAllocation()] })
const amountPattern = /^\d{1,16}(\.\d{1,2})?$/
const cents = (value: string): bigint => { if (!amountPattern.test(value.trim())) throw new Error('金额必须非负且最多16位整数和2位小数'); const [whole, fraction = ''] = value.trim().split('.'); return BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0')) }
const money = (value: bigint): string => `${value < 0n ? '-' : ''}${String((value < 0n ? -value : value) / 100n)}.${String((value < 0n ? -value : value) % 100n).padStart(2, '0')}`
const effectiveTotal = computed(() => {
  if (form.allocations.some((item) => !amountPattern.test(item.allocatedAmount.trim()) || taxRateError(item.taxRate))) return '—'
  return formatTaxTotal(sumTaxAmounts(form.allocations.map((item) => deriveTaxAmount(item.allocatedAmount, item.taxRate) ?? item.allocatedAmount)))
})

const load = async () => {
  if (!await requireSession()) return
  if (allowed.value !== 'allowed') { error.value = '运费表单加载：当前账号没有新增权限'; return }
  loading.value = true; error.value = ''
  try { projectOptions.value = (await getProjectOptions()).map((item) => ({ label: item.name, value: item.id })); requestId.value = createRequestId('freight'); ready.value = true }
  catch (reason) { error.value = reason instanceof Error ? reason.message : '运费表单加载：项目选项读取失败' }
  finally { loading.value = false }
}
const addAllocation = () => form.allocations.push(blankAllocation())
const removeAllocation = (index: number) => { if (form.allocations.length > 1) form.allocations.splice(index, 1) }
const cancel = async () => { if (!saving.value && !attachmentEditor.value?.busy) await navigateBack() }
const save = async () => {
  if (saving.value || !ready.value) return
  error.value = ''
  if (allowed.value !== 'allowed') { error.value = '运费提交失败：当前账号没有新增权限'; return }
  if (attachmentEditor.value?.busy) { error.value = '运费提交失败：请等待附件上传完成'; return }
  if (attachmentEditor.value && !attachmentEditor.value.valid) { error.value = '运费提交失败：附件上传失败，请重新上传或重新打开表单'; return }
  let totalAmount = ''
  try {
    const occurDate = formatDate(form.occurDate).replace('—', '')
    if (!occurDate || occurDate !== form.occurDate) throw new Error('请选择有效的发生日期')
    if (!['INBOUND', 'OUTBOUND'].includes(form.direction)) throw new Error('请选择回厂或出厂')
    if (form.attachmentUrls.some((url) => !url.trim())) throw new Error('凭据附件地址无效')
    if (!form.allocations.length || form.allocations.some((item) => !item.projectId)) throw new Error('请选择每一行的项目')
    if (new Set(form.allocations.map((item) => item.projectId)).size !== form.allocations.length) throw new Error('同一项目不能重复分配')
    for (const [index, item] of form.allocations.entries()) {
      const rateError = taxRateError(item.taxRate)
      if (rateError) throw new Error(`项目 ${index + 1}：${rateError}`)
    }
    totalAmount = money(form.allocations.reduce((value, item) => value + cents(item.allocatedAmount), 0n))
    if (!amountPattern.test(totalAmount)) throw new Error('项目分配合计最多16位整数和2位小数')
  } catch (reason) { error.value = `运费提交失败：${reason instanceof Error ? reason.message : '请核对表单内容'}`; return }
  saving.value = true
  try {
    await createFreight({ requestId: requestId.value, occurDate: form.occurDate, direction: form.direction, totalAmount, attachmentUrls: [...form.attachmentUrls], allocations: form.allocations.map((item) => ({ projectId: item.projectId, allocatedAmount: item.allocatedAmount.trim(), taxRate: savedTaxRate(item.taxRate) })) })
    uni.showToast({ title: '运费已提交', icon: 'success' }); await navigateBack()
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '运费提交：保存失败，请重试，当前输入已保留' }
  finally { saving.value = false }
}
onLoad(() => void load())
</script>

<template>
  <view class="business-page freight-form-page secondary-page">
    <PageHeader title="新增运费" eyebrow="FREIGHT FORM" back />
    <BusinessState v-if="allowed === 'denied'" type="denied" title="无运费新增权限" :description="error" />
    <BusinessState v-else-if="loading" type="loading" title="运费表单加载中" />
    <BusinessState v-else-if="error && !ready" type="error" title="运费表单加载失败" :description="error" @click="load" />
    <template v-else>
      <view class="form-card zx-card"><view class="form-intro"><text>运费登记</text><text class="data-value">填写凭据与项目分配</text><text>提交后直接计入各项目成本，无需审批，已提交记录不可修改。</text></view>
        <label class="form-field"><text>发生日期 *</text><BusinessDatePicker :value="form.occurDate" @change="form.occurDate=eventValue($event)"><view class="picker-like">{{ form.occurDate || '请选择发生日期' }}</view></BusinessDatePicker></label>
        <label class="form-field"><text>运费方向 *</text><BusinessPicker v-model="form.direction" :options="directions" /></label>
        <view class="form-field"><text>有效总额（元）</text><view class="readonly-total">{{ effectiveTotal }}</view></view>
        <view class="form-field"><text>凭据附件（选填）</text><AttachmentEditor ref="attachmentEditor" v-model="form.attachmentUrls" directory="project/freight" add-label="选择凭据" unique-directory /></view>
      </view>
      <view class="form-card zx-card"><view class="allocation-head"><view><text>项目分配（元）</text><text>支持已完成项目，逐行填写承担金额。</text></view><button :disabled="saving" @click="addAllocation">+ 添加项目</button></view>
        <view v-for="(item,index) in form.allocations" :key="index" class="allocation-row">
          <text class="row-number">项目 {{ index + 1 }}</text>
          <label class="form-field"><text>项目 *</text><BusinessPicker v-model="item.projectId" :options="projectOptions" :disabled="saving" /></label>
          <view class="allocation-price">
            <TaxAmountFields v-model:amount="item.allocatedAmount" v-model:tax-rate="item.taxRate"
              amount-label="含税分配额 *" net-label="税后分配额"
              :amount-disabled="saving" :locked="saving" />
            <button class="remove-button" :disabled="saving || form.allocations.length===1" @click="removeAllocation(index)">移除</button>
          </view>
        </view>
      </view>
      <text v-if="error" class="form-error">{{ error }}</text>
      <view class="form-actions"><button class="secondary-submit" :disabled="saving" @click="cancel">取消</button><button class="primary-submit" :disabled="saving || attachmentEditor?.busy" @click="save">{{ saving ? '提交中…' : '提交运费' }}</button></view>
    </template>
    <view class="empty-gap" />
  </view>
</template>

<style scoped lang="scss">
.freight-form-page{padding-bottom:60rpx}.form-card{margin-top:18rpx}.form-intro{display:flex;flex-direction:column;gap:7rpx;margin:-24rpx -24rpx 22rpx;padding:25rpx 24rpx;background:linear-gradient(135deg,#fff8e8,#edf9f5)}.form-intro text:first-child{color:var(--zx-color-warning);font-size:18rpx;font-weight:850}.form-intro .data-value{font-size:30rpx}.form-intro text:last-child{color:var(--zx-color-muted);font-size:21rpx}.picker-like{display:flex;height:82rpx;align-items:center;padding:0 22rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;font-size:25rpx}.allocation-head{display:flex;align-items:center;justify-content:space-between;gap:16rpx}.allocation-head>view{display:flex;flex-direction:column;gap:5rpx}.allocation-head view text:first-child{font-size:28rpx;font-weight:900}.allocation-head view text:last-child{color:var(--zx-color-muted);font-size:20rpx}.allocation-head button{flex:none;height:66rpx;margin:0;padding:0 18rpx;border:1rpx solid rgba(19,138,114,.35);background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:21rpx;line-height:66rpx}.allocation-row{margin-top:18rpx;padding:18rpx;border:1rpx solid var(--zx-color-border);border-radius:17rpx;background:#f8fafc}.row-number{font-size:22rpx;font-weight:850}.remove-button{height:62rpx;margin:14rpx 0 0;border:0;background:var(--zx-color-danger-soft);color:var(--zx-color-danger);font-size:21rpx;line-height:62rpx}.form-actions{display:grid;grid-template-columns:1fr 1.5fr;gap:14rpx}.form-actions button{margin-top:20rpx}.primary-submit{border:0}
.readonly-total{display:flex;align-items:center;min-height:82rpx;box-sizing:border-box;padding:12rpx 20rpx;border:1rpx solid var(--zx-color-border);border-radius:var(--zx-radius-control);background:#f0f3f5;color:var(--zx-color-muted);font-size:26rpx;overflow-wrap:anywhere;word-break:break-all}
.allocation-price{display:grid;grid-template-columns:minmax(0,1fr) 80rpx;align-items:end;gap:12rpx}
.allocation-price .remove-button{height:80rpx;line-height:80rpx;margin:0;padding:0;white-space:nowrap}
@media (max-width: 390px) {
  .allocation-price { grid-template-columns: minmax(0, 1fr); }
  .allocation-price .remove-button { justify-self: end; min-width: 120rpx; }
}
.freight-form-page .form-error{padding:0;background:transparent}
</style>
