<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import { computed, ref, watch } from 'vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import { onLoad } from '@dcloudio/uni-app'

import { createRepairLabor, getProject, getRepairLaborSummary, getDepts, getUsers, type Project } from '@/api/projectProcess'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import { createRequestId, eventValue, today } from '@/domain/businessDisplay'
import { savedTaxRate, taxRateError } from '@/domain/taxAmount'
import { normalizeLongId } from '@/domain/longId'
import { navigateBack } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const projectId = ref('')
const project = ref<Project>()
const ownerDeptId = ref(''), ownerUserId = ref('')
const depts = ref<Awaited<ReturnType<typeof getDepts>>>([])
const users = ref<Awaited<ReturnType<typeof getUsers>>>([])
const deptOptions = computed(() => depts.value.map(item => ({ value: item.id, label: item.name })))
const userOptions = computed(() => users.value.filter(item => item.deptId === ownerDeptId.value).map(item => ({ value: item.id, label: item.name })))
watch(ownerDeptId, () => { ownerUserId.value = '' })
const amount = ref('')
const taxRate = ref('0')
const feeDate = ref(today())
const requestId = ref('')
const loading = ref(false)
const saving = ref(false)
const ready = ref(false)
const locked = ref(false)
const error = ref('')
const allowed = computed(() => decidePermission('project:repair-labor:create'))

const load = async () => {
  if (!await requireSession()) return
  if (!projectId.value) { error.value = '维修普通工费表单：缺少有效项目编号'; return }
  if (allowed.value !== 'allowed') { error.value = '维修普通工费表单：当前账号没有工费录入权限'; return }
  loading.value = true; error.value = ''; ready.value = false
  try {
    const [item, summary, departments, people] = await Promise.all([getProject(projectId.value), getRepairLaborSummary(projectId.value), getDepts(), getUsers()])
    if (item.projectType !== 'REPAIR') throw new Error('维修普通工费表单：只允许维修项目录入普通工费')
    if (summary.locked) throw new Error(summary.lockReason || '维修普通工费表单：首次验收已提交，整个项目普通工费已锁定')
    project.value = item; locked.value = false; ready.value = true
    depts.value = departments; users.value = people
  } catch (reason) {
    locked.value = reason instanceof Error && reason.message.includes('锁定')
    error.value = reason instanceof Error ? reason.message : '维修普通工费表单：加载失败，请重试'
  } finally {
    loading.value = false
  }
}

const cancel = async () => { if (!saving.value) await navigateBack() }
const save = async () => {
  if (saving.value || !ready.value || locked.value) return
  if (allowed.value !== 'allowed') { error.value = '维修普通工费新增失败：当前账号没有工费录入权限'; return }
  if (!deptOptions.value.some(item => item.value === ownerDeptId.value) || !userOptions.value.some(item => item.value === ownerUserId.value)) {
    error.value = '维修普通工费新增失败：请选择部门及该部门负责人'; return
  }
  const value = amount.value.trim()
  if (!/^\d{1,16}(\.\d{1,2})?$/.test(value)) { error.value = '维修普通工费新增失败：请填写非负金额，最多16位整数和2位小数'; return }
  const taxIssue = taxRateError(taxRate.value)
  if (taxIssue) { error.value = `维修普通工费新增失败：${taxIssue}`; return }
  const date = new Date(`${feeDate.value}T00:00:00`)
  if (!/^\d{4}-\d{2}-\d{2}$/.test(feeDate.value) || Number.isNaN(date.getTime()) || feeDate.value < today()
    || `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}` !== feeDate.value) {
    error.value = '维修普通工费新增失败：费用日期只能选择今天及以后'; return
  }
  saving.value = true; error.value = ''
  try {
    await createRepairLabor({ projectId: projectId.value, ownerDeptId: ownerDeptId.value, ownerUserId: ownerUserId.value, amount: value, taxRate: savedTaxRate(taxRate.value), feeDate: feeDate.value, requestId: requestId.value })
    uni.showToast({ title: '维修普通工费已保存', icon: 'success' })
    await navigateBack()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '维修普通工费新增：保存失败，请重试'
  } finally {
    saving.value = false
  }
}

onLoad((query) => {
  projectId.value = normalizeLongId(query?.projectId) || ''
  requestId.value = createRequestId('repair-labor')
  void load()
})
</script>

<template>
  <view class="business-page repair-form-page secondary-page">
    <PageHeader title="新增维修普通工费" eyebrow="REPAIR LABOR FORM" back />
    <BusinessState v-if="allowed === 'denied'" type="denied" title="无工费录入权限" :description="error" />
    <BusinessState v-else-if="loading" type="loading" title="维修项目加载中" />
    <BusinessState v-else-if="error && !ready" :type="locked ? 'denied' : 'error'" title="维修普通工费表单不可用" :description="error" @click="load" />
    <view v-else-if="project" class="form-card zx-card">
      <text class="form-card__title">维修项目</text>
      <view class="readonly-project"><view><text>项目编号</text><text class="data-value">{{ project.projectCode }}</text></view><view><text>项目名称</text><text class="data-value">{{ project.projectName }}</text></view></view>
      <view class="form-field"><text>部门 *</text><BusinessPicker v-model="ownerDeptId" title="选择部门" :options="deptOptions" :disabled="saving" /></view>
      <view class="form-field"><text>负责人 *</text><BusinessPicker v-model="ownerUserId" title="选择负责人" :options="userOptions" :disabled="saving || !ownerDeptId" :placeholder="ownerDeptId ? '请选择负责人' : '请先选择部门'" /></view>
      <TaxAmountFields v-model:amount="amount" v-model:tax-rate="taxRate" amount-label="含税工费 *"
        net-label="税后工费" placeholder="填写本次普通工费" :amount-disabled="saving" :locked="saving" />
      <label class="form-field"><text>费用日期 *</text><BusinessDatePicker :start="today()" :value="feeDate" @change="feeDate=eventValue($event)"><view class="picker-like">{{ feeDate }}</view></BusinessDatePicker></label>
      <text class="section-note">费用日期只能选择当天及以后；提交后累计到当前项目，普通工费不能修改或作废。</text>
      <text v-if="error" class="form-error">{{ error }}</text>
      <view class="form-actions"><button class="secondary-submit" :disabled="saving" @click="cancel">取消</button><button class="primary-submit" :disabled="saving || !ready" @click="save">{{ saving ? '保存中…' : '保存工费' }}</button></view>
    </view>
  </view>
</template>

<style scoped lang="scss">
.form-error{padding:0;background:none}
.repair-form-page{padding-bottom:60rpx}.readonly-project{display:flex;flex-direction:column;gap:2rpx;margin-top:18rpx;padding:12rpx 20rpx;border-radius:17rpx;background:#f7fafc}.readonly-project>view{display:flex;align-items:flex-start;justify-content:space-between;gap:24rpx;padding:14rpx 0;border-bottom:1rpx solid var(--zx-color-border)}.readonly-project>view:last-child{border-bottom:0}.readonly-project text{flex:0 0 120rpx;color:var(--zx-color-muted);font-size:21rpx}.readonly-project .data-value{min-width:0;flex:1;overflow:hidden;color:var(--zx-color-title);font-size:23rpx;text-align:right;text-overflow:ellipsis;white-space:nowrap}.picker-like{display:flex;height:82rpx;align-items:center;padding:0 22rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;color:var(--zx-color-title);font-size:25rpx}.form-actions{display:grid;grid-template-columns:1fr 1.5fr;gap:14rpx}.form-actions button{width:100%;margin-top:24rpx}.form-actions .primary-submit{border:0}
</style>
