<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'

import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import BusinessMultiPicker from '@/components/BusinessMultiPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  bindProjectToContract,
  getContract,
  getContractPage,
  getProjectOptions,
  transferProjectContract,
  unbindProjectFromContract,
  voidContract,
  type Contract
} from '@/api/contracts'
import { normalizeLongId } from '@/domain/longId'
import { formatTaxTotal } from '@/domain/taxAmount'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const contractId = ref('')
const contract = ref<Contract>()
const loading = ref(true)
const error = ref('')
const actionBusy = ref(false)
const actionError = ref('')
const bindResult = ref('')
const changeReason = ref('')
const bindProjectIds = ref<string[]>([])
const targetContractId = ref('')
const projectOptions = ref<Array<{ label: string; value: string }>>([])
const contractOptions = ref<Array<{ label: string; value: string }>>([])

const isActive = computed(() => contract.value?.status === 'active')
const canBind = computed(() => decidePermission('project:contract:bind') === 'allowed')
const canUnbind = computed(() => decidePermission('project:contract:unbind') === 'allowed')
const canTransfer = computed(() => decidePermission('project:contract:transfer') === 'allowed')
const canVoid = computed(() => decidePermission('project:contract:void') === 'allowed')
const customEntries = computed(() => Object.entries(contract.value?.customData || {}))

const statusText = (value?: string) => value === 'active' ? '有效' : value === 'voided' ? '已作废' : '未知状态'
const formatTime = (value?: string) => {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '日期异常'
  const pad = (number: number) => String(number).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

const load = async () => {
  if (!await requireSession()) return
  if (!contractId.value) { error.value = '合同详情读取：缺少有效合同编号'; loading.value = false; return }
  loading.value = true; error.value = ''
  try { contract.value = await getContract(contractId.value) }
  catch (reason) { error.value = reason instanceof Error ? reason.message : '合同详情读取：读取失败，请重试' }
  finally { loading.value = false }
}

const loadActionOptions = async () => {
  try {
    if (canBind.value) {
      const projects = await getProjectOptions()
      projectOptions.value = projects
        .filter((item) => !contract.value?.projectIds.includes(item.id))
        .map((item) => ({ label: item.projectName, value: item.id }))
    }
    if (canTransfer.value) {
      const page = await getContractPage({ pageNo: 1, pageSize: 100, status: 'active' })
      contractOptions.value = (page.list || page.records || [])
        .filter((item) => item.id !== contractId.value)
        .map((item) => ({ label: item.contractNo, value: item.id }))
    }
  } catch (reason) {
    actionError.value = reason instanceof Error ? reason.message : '合同操作选项：读取失败，请重试'
  }
}

const confirmAction = (title: string, content: string): Promise<boolean> => new Promise((resolve) => {
  uni.showModal({ title, content, success: ({ confirm }) => resolve(confirm), fail: () => resolve(false) })
})

const execute = async (action: () => Promise<unknown>, success: string) => {
  if (actionBusy.value) return
  actionBusy.value = true; actionError.value = ''
  try { await action(); uni.showToast({ title: success, icon: 'success' }); await load(); await loadActionOptions() }
  catch (reason) { actionError.value = reason instanceof Error ? reason.message : '合同操作：处理失败，请重试' }
  finally { actionBusy.value = false }
}

const bindProject = async () => {
  if (actionBusy.value) return
  const projectIds = [...new Set(bindProjectIds.value.map((id) => normalizeLongId(id)))]
  if (!projectIds.length || projectIds.some((id) => !id)) { actionError.value = '合同项目归集：请选择项目'; return }
  const targetId = contractId.value
  actionBusy.value = true
  actionError.value = ''
  bindResult.value = ''
  try {
    if (!await confirmAction('确认归集订单', `将所选 ${projectIds.length} 个订单归集到合同 ${contract.value?.contractNo}？逐项处理，失败项将保留供重试。`)) return
    const failedIds: string[] = []
    const failures: string[] = []
    for (const id of projectIds) {
      const projectId = id!
      const label = projectOptions.value.find((option) => option.value === projectId)?.label || projectId
      try { await bindProjectToContract(targetId, projectId) }
      catch (reason) {
        failedIds.push(projectId)
        failures.push(`${label}：${reason instanceof Error ? reason.message : '归集失败，请重试'}`)
      }
    }
    bindProjectIds.value = failedIds
    bindResult.value = `归集结果：成功 ${projectIds.length - failedIds.length} 个，失败 ${failedIds.length} 个。${failures.join('；')}`
    await load()
    await loadActionOptions()
    if (!failures.length) uni.showToast({ title: `已归集 ${projectIds.length} 个订单`, icon: 'success' })
  } catch (reason) {
    actionError.value = reason instanceof Error ? reason.message : '合同项目归集：处理失败，请重试'
  } finally { actionBusy.value = false }
}

const unbindProject = async (projectId: string) => {
  const reason = changeReason.value.trim()
  if (!reason) { actionError.value = '合同项目移出：请输入合同变更原因'; return }
  if (!await confirmAction('确认移出项目', '项目将不再归属于当前合同，项目数据本身保持不变。')) return
  await execute(() => unbindProjectFromContract(projectId, reason), '项目已移出')
}

const transferProject = async (projectId: string) => {
  const reason = changeReason.value.trim()
  const targetId = normalizeLongId(targetContractId.value)
  if (!reason) { actionError.value = '合同项目转移：请输入合同变更原因'; return }
  if (!targetId) { actionError.value = '合同项目转移：请选择目标合同'; return }
  if (!await confirmAction('确认转移项目', '项目将从当前合同转移到目标合同。')) return
  await execute(() => transferProjectContract(projectId, targetId, reason), '项目合同已转移')
}

const voidCurrent = async () => {
  if (!contract.value || !await confirmAction('确认作废合同', `合同 ${contract.value.contractNo} 作废后不能再新增项目关联。`)) return
  await execute(() => voidContract(contract.value!.id), '合同已作废')
}

onLoad((query) => { contractId.value = normalizeLongId(query?.id) || '' })
onShow(async () => { await load(); if (contract.value) await loadActionOptions() })
</script>

<template>
  <view class="detail-page secondary-page">
    <PageHeader title="合同详情" eyebrow="CONTRACT DETAIL" back />
    <view v-if="bindResult" class="bind-result">{{ bindResult }}</view>
    <view v-if="actionError" class="action-error">{{ actionError }}</view>
    <BusinessState v-if="loading" type="loading" title="合同详情加载中" />
    <BusinessState v-else-if="error" type="error" title="合同详情加载失败" :description="error" />
    <template v-else-if="contract">
      <view class="detail-hero zx-card">
        <view><text class="detail-hero__eyebrow">合同编号</text><text class="detail-hero__title">{{ contract.contractNo }}</text></view>
        <text class="contract-status" :class="`contract-status--${contract.status}`">{{ statusText(contract.status) }}</text>
        <view class="detail-stats"><view><text>{{ contract.projectIds.length }}</text><text>关联项目</text></view><view><text>{{ contract.attachmentUrls?.length || 0 }}</text><text>附件</text></view></view>
      </view>
      <view class="detail-card zx-card">
        <text class="detail-card__title">基本信息</text>
        <view class="detail-row"><text>客户</text><text>{{ contract.customerName || '未选择' }}</text></view>
        <view class="detail-row"><text>合同金额（元）</text><text>{{ formatTaxTotal(contract.contractAmount) }}</text></view>
        <view class="detail-row"><text>创建时间</text><text>{{ formatTime(contract.createTime) }}</text></view>
        <view class="detail-row"><text>更新时间</text><text>{{ formatTime(contract.updateTime) }}</text></view>
        <view class="detail-row detail-row--block"><text>备注</text><text>{{ contract.remark || '—' }}</text></view>
      </view>
      <view class="detail-card zx-card"><text class="detail-card__title">合同附件</text><AttachmentEditor :model-value="contract.attachmentUrls || []" disabled utf8-text-preview allow-download /></view>
      <view v-if="customEntries.length" class="detail-card zx-card"><text class="detail-card__title">补充字段</text><view v-for="([key,value]) in customEntries" :key="key" class="detail-row"><text>{{ key }}</text><text>{{ value }}</text></view></view>
      <view class="detail-card zx-card">
        <view class="detail-card__head"><text class="detail-card__title">关联项目</text><text>{{ contract.projectIds.length }} 个</text></view>
        <BusinessState v-if="!contract.projectIds.length" type="empty" title="暂无关联项目" />
        <view v-for="projectId in contract.projectIds" v-else :key="projectId" class="project-item">
          <view><text class="project-item__name">{{ contract.projectNames?.[projectId] || `项目 ${projectId}` }}</text><text class="project-item__id">编号 {{ projectId }}</text></view>
          <view v-if="isActive && (canUnbind || canTransfer)" class="project-actions"><button v-if="canUnbind" :disabled="actionBusy" @click="unbindProject(projectId)">移出</button><button v-if="canTransfer" :disabled="actionBusy" @click="transferProject(projectId)">转移</button></view>
        </view>
      </view>
      <view v-if="isActive && (canBind || canUnbind || canTransfer)" class="detail-card zx-card action-card">
        <text class="detail-card__title">合同项目操作</text>
        <view v-if="canUnbind || canTransfer" class="form-field"><text>合同变更原因</text><textarea v-model="changeReason" maxlength="500" placeholder="移出或转移项目时必填"></textarea></view>
        <view v-if="canTransfer" class="form-field"><text>目标合同</text><BusinessPicker v-model="targetContractId" :options="contractOptions" placeholder="请选择目标合同" /></view>
        <view v-if="canBind" class="form-field"><text>归集项目（可多选）</text><BusinessMultiPicker v-model="bindProjectIds" :options="projectOptions" :disabled="actionBusy" placeholder="请选择需要归集的项目/订单" /><button class="primary-button" :disabled="actionBusy || !bindProjectIds.length" @click="bindProject">归集到当前合同（{{ bindProjectIds.length }}）</button></view>
      </view>
      <view v-if="isActive && canVoid" class="danger-card"><view><text>作废合同</text><text>作废后不能新增项目关联，已有记录保留。</text></view><button :disabled="actionBusy" @click="voidCurrent">确认作废</button></view>
    </template>
    <view class="page-bottom-space"></view>
  </view>
</template>

<style scoped lang="scss">
.bind-result{margin-top:20rpx;padding:24rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;color:var(--zx-color-title);font-size:26rpx;line-height:1.7;overflow-wrap:anywhere}
.detail-page{min-height:100vh;padding:0 28rpx;background:var(--zx-color-canvas)}.detail-hero{display:grid;grid-template-columns:minmax(0,1fr) auto;gap:22rpx;margin-top:20rpx;padding:30rpx}.detail-hero>view:first-child{display:flex;min-width:0;flex-direction:column}.detail-hero__eyebrow{color:var(--zx-color-primary);font-size:19rpx;font-weight:800;letter-spacing:2rpx}.detail-hero__title{margin-top:6rpx;overflow:hidden;color:var(--zx-color-title);font-size:36rpx;font-weight:900;text-overflow:ellipsis;white-space:nowrap}.contract-status{align-self:start;padding:9rpx 15rpx;border-radius:99rpx;font-size:20rpx;font-weight:800}.contract-status--active{background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark)}.contract-status--voided{background:#edf1f5;color:var(--zx-color-muted)}.detail-stats{display:flex;grid-column:1/-1;gap:18rpx;padding-top:20rpx;border-top:1rpx solid var(--zx-color-border)}.detail-stats>view{display:flex;flex:1;flex-direction:column}.detail-stats text:first-child{color:var(--zx-color-title);font-size:31rpx;font-weight:900}.detail-stats text:last-child{color:var(--zx-color-muted);font-size:21rpx}.detail-card{margin-top:20rpx;padding:26rpx}.detail-card__title{display:block;color:var(--zx-color-title);font-size:28rpx;font-weight:900}.detail-card__head{display:flex;align-items:center;justify-content:space-between}.detail-card__head>text:last-child{color:var(--zx-color-muted);font-size:21rpx}.detail-row{display:flex;align-items:flex-start;justify-content:space-between;gap:24rpx;padding:20rpx 0;border-bottom:1rpx solid #edf1f5;font-size:23rpx}.detail-row:last-child{border-bottom:0}.detail-row>text:first-child{flex:0 0 145rpx;color:var(--zx-color-muted)}.detail-row>text:last-child{min-width:0;flex:1;color:var(--zx-color-title);font-weight:600;text-align:right;overflow-wrap:anywhere}.detail-row--block{flex-direction:column}.detail-row--block>text:last-child{text-align:left;line-height:1.6}.project-item{padding:22rpx 0;border-bottom:1rpx solid #edf1f5}.project-item>view:first-child{display:flex;min-width:0;flex-direction:column;gap:6rpx}.project-item__name{overflow:hidden;color:var(--zx-color-title);font-size:25rpx;font-weight:800;text-overflow:ellipsis;white-space:nowrap}.project-item__id{color:var(--zx-color-muted);font-size:20rpx}.project-actions{display:grid;grid-template-columns:1fr 1fr;gap:12rpx;margin-top:16rpx}.project-actions button{height:62rpx;margin:0;border:1rpx solid var(--zx-color-border);border-radius:14rpx;background:#fff;color:var(--zx-color-primary-dark);font-size:21rpx;line-height:60rpx}.action-card{display:flex;flex-direction:column;gap:22rpx}.form-field{display:flex;flex-direction:column;gap:11rpx;color:var(--zx-color-title);font-size:23rpx;font-weight:700}.form-field textarea{width:100%;min-height:130rpx;padding:18rpx 20rpx;border:1rpx solid var(--zx-color-border);border-radius:16rpx;background:#fff;font-size:24rpx;font-weight:400}.primary-button{height:70rpx;margin:2rpx 0 0;border-radius:15rpx;background:var(--zx-color-primary);color:#fff;font-size:23rpx;line-height:70rpx}.action-error{padding:18rpx;border-radius:15rpx;background:var(--zx-color-danger-soft);color:var(--zx-color-danger);font-size:22rpx;line-height:1.5}.danger-card{display:flex;align-items:center;gap:20rpx;margin-top:20rpx;padding:24rpx;border:1rpx solid rgba(199,68,68,.25);border-radius:24rpx;background:var(--zx-color-danger-soft)}.danger-card>view{display:flex;min-width:0;flex:1;flex-direction:column;gap:5rpx}.danger-card>view text:first-child{color:var(--zx-color-danger);font-size:25rpx;font-weight:900}.danger-card>view text:last-child{color:#8b5a5a;font-size:20rpx;line-height:1.45}.danger-card button{height:62rpx;margin:0;padding:0 18rpx;border-radius:14rpx;background:#fff;color:var(--zx-color-danger);font-size:21rpx;line-height:62rpx}.page-bottom-space{height:calc(50rpx + env(safe-area-inset-bottom))}
</style>
