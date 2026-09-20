<template>
  <main class="page page-with-nav contract-detail-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow title="合同详情" class="luxury-nav" @click-left="goBack(router)" />

    <van-loading v-if="loading" class="page-loading" color="#2878e8" vertical>读取合同</van-loading>
    <template v-else>
      <section v-if="detailError" class="page-error detail-error" data-test="contract-detail-error" role="alert">
        <div><strong>合同详情读取失败</strong><p>{{ detailError }}</p></div>
        <button type="button" data-test="contract-detail-retry" data-size="44" @click="loadContract">重新加载</button>
      </section>

      <template v-if="contract">
        <header class="detail-hero" data-test="contract-detail-hero">
          <div class="detail-heading">
            <div>
              <p class="eyebrow">合同编号</p>
              <h1>{{ contract.contractNo }}</h1>
            </div>
            <span class="status-badge" :data-status="contract.status">{{ statusText(contract.status) }}</span>
          </div>
          <p class="hero-remark">{{ contract.remark || '未填写合同备注' }}</p>
          <div class="hero-track" aria-hidden="true"><i></i><i></i><i></i></div>
        </header>

        <section class="metric-grid" aria-label="合同摘要">
          <article class="metric-card">
            <span class="metric-icon"><van-icon name="cluster-o" /></span>
            <div><strong>{{ contract.projectIds.length }}</strong><span>关联订单</span></div>
          </article>
          <article class="metric-card metric-card--gold">
            <span class="metric-icon"><van-icon name="description" /></span>
            <div><strong>{{ contract.attachmentUrls?.length || 0 }}</strong><span>合同附件</span></div>
          </article>
        </section>

        <section class="detail-card information-card">
          <div class="card-heading">
            <div><span class="section-kicker">PROFILE</span><h2>合同信息</h2></div>
            <van-icon name="notes-o" aria-hidden="true" />
          </div>
          <dl class="information-list">
            <div><dt>合同编号</dt><dd>{{ contract.contractNo }}</dd></div>
            <div><dt>合同状态</dt><dd>{{ statusText(contract.status) }}</dd></div>
            <div><dt>创建时间</dt><dd>{{ displayContractTime(contract.createTime) }}</dd></div>
            <div><dt>更新时间</dt><dd>{{ displayContractTime(contract.updateTime, '未提供') }}</dd></div>
            <div class="wide-row"><dt>合同备注</dt><dd>{{ contract.remark || '未填写' }}</dd></div>
          </dl>
          <CustomFieldsEditor :model-value="contract.customData || {}" readonly />
        </section>

        <section class="detail-card attachment-card">
          <div class="card-heading">
            <div><span class="section-kicker">FILES</span><h2>合同附件</h2></div>
            <span class="card-count">{{ contract.attachmentUrls?.length || 0 }} 份</span>
          </div>
          <FileUploadField
            :model-value="contract.attachmentUrls || []"
            label="合同附件"
            multiple
            readonly
          />
        </section>

        <section class="detail-card order-section">
          <div class="card-heading">
            <div><span class="section-kicker">ORDERS</span><h2>关联订单</h2></div>
            <span class="card-count">{{ contract.projectIds.length }} 个</span>
          </div>
          <van-empty v-if="!contract.projectIds.length" image-size="72" description="当前合同未关联订单" />
          <div v-else class="order-list">
            <article v-for="projectId in contract.projectIds" :key="projectId" class="order-card">
              <div class="order-heading">
                <span class="order-icon"><van-icon name="orders-o" /></span>
                <div><span>关联项目</span><h3>{{ contract.projectNames?.[projectId] || '项目名称不可用' }}</h3></div>
              </div>
              <div v-if="contract.status === 'active'" class="order-actions">
                <van-button class="secondary-button" :loading="submittingProjectId === projectId" :disabled="actionBusy" @click="unbind(projectId)">移出{{ contract.projectNames?.[projectId] || '项目名称不可用' }}</van-button>
                <van-button class="primary-button" :loading="submittingProjectId === projectId" :disabled="actionBusy" @click="transfer(projectId)">转移{{ contract.projectNames?.[projectId] || '项目名称不可用' }}</van-button>
              </div>
            </article>
          </div>
        </section>

        <section v-if="contract.status === 'active'" class="detail-card action-card" data-test="contract-action-zone">
          <div class="card-heading">
            <div><span class="section-kicker">OWNERSHIP</span><h2>订单归属变更</h2></div>
            <van-icon name="exchange" aria-hidden="true" />
          </div>
          <p class="change-note">归集、移出或转移只调整订单的合同归属，不改写订单业务数据。</p>
          <div class="action-fields">
            <van-field v-model="changeReason" label="合同变更原因" maxlength="500" placeholder="移出或转移时必填" />
            <ContractSelectField
              v-model="targetContractId"
              :exclude-id="contract.id"
              label="目标合同"
              placeholder="请选择或检索目标合同"
            />
          </div>
          <div class="bind-form" data-test="contract-bind-form">
            <h3>归集新订单</h3>
            <ProjectSelectField v-model="bindProjectId" label="待归集项目/订单" placeholder="请选择或检索项目/订单" />
            <van-button block class="primary-button" :loading="binding" :disabled="actionBusy" @click="bindProject" data-test="contract-bind">归集到当前合同</van-button>
            <p v-if="bindError" class="page-error" data-test="contract-bind-error" role="alert">
              {{ bindError }}
              <button v-if="!binding" type="button" data-test="contract-bind-retry" data-size="44" :disabled="actionBusy" @click="retryBind">重试归集</button>
            </p>
          </div>
        </section>

        <section v-if="actionError" class="page-error" data-test="contract-action-error" role="alert">
          <p>{{ actionError }}</p>
          <button v-if="!actionBusy" type="button" data-test="contract-action-retry" data-size="44" @click="retryAction">重试操作</button>
        </section>

        <section v-if="contract.status === 'active'" class="danger-zone">
          <div><strong>作废合同</strong><p>作废后不能再新增订单关联，历史资料继续保留。</p></div>
          <van-button class="void-button" :loading="voiding" :disabled="actionBusy" @click="voidCurrentContract">作废合同</van-button>
        </section>
      </template>
    </template>
  </main>
</template>

<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'

import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'
import ContractSelectField from '@/components/ContractSelectField.vue'
import ProjectSelectField from '@/components/ProjectSelectField.vue'
import FileUploadField from '@/components/FileUploadField.vue'
import {
  bindOrderToContract,
  getContract,
  transferOrderContract,
  unbindOrderFromContract,
  voidContract,
  type Contract,
  type ContractLongId
} from '@/api/mobileContract'
import { normalizeLongId } from '@/api/mobileReport'
import { confirmProjectAction } from '@/utils/confirmProjectAction'

const route = useRoute()
const router = useRouter()
const contractId = computed(() => normalizeLongId(route.query.id))
const contract = ref<Contract>()
const changeReason = ref('')
const targetContractId = ref('')
const bindProjectId = ref('')
const loading = ref(false)
const detailError = ref('')
const voiding = ref(false)
const submittingProjectId = ref<ContractLongId>()
const binding = ref(false)
const bindError = ref('')
const actionError = ref('')
const actionRetry = ref<(() => Promise<void>)>()
const actionLock = ref(false)
const actionBusy = computed(() => Boolean(
  actionLock.value || submittingProjectId.value || binding.value || voiding.value
))

const acquireActionLock = () => {
  if (actionBusy.value) return false
  actionLock.value = true
  return true
}

const releaseActionLock = () => {
  actionLock.value = false
}

const errorMessage = (error: unknown) =>
  error instanceof Error && error.message ? error.message : '读取失败，请稍后重试'

const statusText = (status: string) => status === 'active' ? '有效' : status === 'voided' ? '已作废' : '未知状态'
const displayContractTime = (value: unknown, emptyText = '-') => value == null || value === ''
  ? emptyText : formatDisplayDateTime(value, '日期异常')

const loadContract = async () => {
  if (!contractId.value) {
    showFailToast('缺少合同信息')
    return
  }
  loading.value = true
  detailError.value = ''
  try {
    contract.value = await getContract(contractId.value)
  } catch (error) {
    detailError.value = errorMessage(error)
  } finally {
    loading.value = false
  }
}

const requireReason = () => {
  const reason = changeReason.value.trim()
  if (!reason) showFailToast('请输入合同变更原因')
  return reason
}

const executeUnbind = async (projectId: ContractLongId, reason: string) => {
  submittingProjectId.value = projectId
  actionError.value = ''
  actionRetry.value = () => executeUnbind(projectId, reason)
  try {
    await unbindOrderFromContract({ projectId, reason })
    showSuccessToast('订单已移出合同')
    actionRetry.value = undefined
    await loadContract()
  } catch (error) {
    actionError.value = errorMessage(error)
  } finally {
    submittingProjectId.value = undefined
  }
}

const unbind = async (projectId: ContractLongId) => {
  if (actionBusy.value) return
  const normalizedProjectId = normalizeLongId(projectId)
  if (!normalizedProjectId) {
    showFailToast('订单 ID 无效')
    return
  }
  const reason = requireReason()
  if (!reason) return
  if (!acquireActionLock()) return
  try {
    const confirmed = await confirmProjectAction({
      title: '确认移出订单',
      message: `订单将不再归属于当前合同，订单数据本身保持不变（${contract.value?.projectNames?.[normalizedProjectId] || '关联项目'}）。`
    })
    if (!confirmed) return
    await executeUnbind(normalizedProjectId, reason)
  } finally {
    releaseActionLock()
  }
}

const executeTransfer = async (
  projectId: ContractLongId,
  targetContractIdValue: ContractLongId,
  reason: string
) => {
  submittingProjectId.value = projectId
  actionError.value = ''
  actionRetry.value = () => executeTransfer(projectId, targetContractIdValue, reason)
  try {
    await transferOrderContract({
      projectId,
      targetContractId: targetContractIdValue,
      reason
    })
    showSuccessToast('订单合同已转移')
    actionRetry.value = undefined
    await loadContract()
  } catch (error) {
    actionError.value = errorMessage(error)
  } finally {
    submittingProjectId.value = undefined
  }
}

const transfer = async (projectId: ContractLongId) => {
  if (actionBusy.value) return
  const normalizedProjectId = normalizeLongId(projectId)
  if (!normalizedProjectId) {
    showFailToast('订单 ID 无效')
    return
  }
  const reason = requireReason()
  if (!reason) return
  const targetContractIdValue = normalizeLongId(targetContractId.value)
  if (!targetContractIdValue) {
    showFailToast('请选择目标合同')
    return
  }
  if (!acquireActionLock()) return
  try {
    const confirmed = await confirmProjectAction({
      title: '确认转移订单',
      message: `${contract.value?.projectNames?.[normalizedProjectId] || '关联项目'} 将从当前合同转移到已选择的目标合同。`
    })
    if (!confirmed) return
    await executeTransfer(normalizedProjectId, targetContractIdValue, reason)
  } finally {
    releaseActionLock()
  }
}

const bindProject = async () => {
  if (actionBusy.value) return
  const projectId = normalizeLongId(bindProjectId.value)
  if (!projectId || !contractId.value) {
    bindError.value = '请输入有效订单 ID'
    return
  }
  if (!acquireActionLock()) return
  binding.value = true
  bindError.value = ''
  try {
    await bindOrderToContract({ contractId: contractId.value, projectId })
    bindProjectId.value = ''
    showSuccessToast('订单已归集')
    await loadContract()
  } catch (error) {
    bindError.value = errorMessage(error)
  } finally {
    binding.value = false
    releaseActionLock()
  }
}

const retryBind = () => {
  if (!binding.value) void bindProject()
}

const executeVoid = async (id: ContractLongId) => {
  voiding.value = true
  actionError.value = ''
  actionRetry.value = () => executeVoid(id)
  try {
    await voidContract(id)
    showSuccessToast('合同已作废')
    actionRetry.value = undefined
    await loadContract()
  } catch (error) {
    actionError.value = errorMessage(error)
  } finally {
    voiding.value = false
  }
}

const voidCurrentContract = async () => {
  if (actionBusy.value || !contract.value) return
  if (!acquireActionLock()) return
  try {
    const confirmed = await confirmProjectAction({
      title: '确认作废合同',
      message: `合同 ${contract.value.contractNo} 作废后不能再新增订单关联。`
    })
    if (!confirmed) return
    await executeVoid(contract.value.id)
  } finally {
    releaseActionLock()
  }
}

const retryAction = () => {
  if (actionBusy.value || !actionRetry.value || !acquireActionLock()) return
  void actionRetry.value().finally(releaseActionLock)
}

onMounted(loadContract)
</script>

<style scoped>
.contract-detail-page {
  padding-right: 18px;
  padding-left: 18px;
  background: linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 48%, #edf3fa 100%);
}

.contract-detail-page :deep(.van-nav-bar__arrow) {
  color: var(--ui-navy-900);
}

.page-loading {
  margin-top: 84px;
}

.detail-hero {
  position: relative;
  overflow: hidden;
  padding: 18px 16px 15px;
  border: 1px solid rgb(14 42 82 / 10%);
  border-radius: var(--ui-radius-lg);
  color: var(--ui-text);
  background: rgb(255 255 255 / 98%);
  box-shadow: var(--ui-shadow-card);
}

.detail-hero::before {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 3px;
  background: linear-gradient(90deg, var(--ui-gold-600), rgb(230 185 92 / 0%));
  content: '';
}

.detail-heading {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
}

.detail-heading .eyebrow,
.detail-heading h1,
.hero-remark {
  margin: 0;
}

.detail-heading .eyebrow {
  color: var(--ui-gold-700);
  font-size: 11px;
  letter-spacing: 0.12em;
}

.detail-heading h1 {
  margin-top: 7px;
  overflow-wrap: anywhere;
  font-size: clamp(24px, 7vw, 30px);
  line-height: 1.25;
}

.status-badge {
  flex: 0 0 auto;
  padding: 6px 10px;
  border: 1px solid rgb(31 157 106 / 16%);
  border-radius: 999px;
  color: var(--ui-success);
  background: rgb(31 157 106 / 10%);
  font-size: 12px;
  font-weight: 800;
}

.status-badge[data-status='voided'] {
  color: var(--ui-text-secondary);
  background: var(--ui-canvas);
}

.hero-remark {
  position: relative;
  z-index: 1;
  max-width: 290px;
  margin-top: 13px;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.65;
}

.hero-meta {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-top: 22px;
  color: rgb(255 255 255 / 58%);
  font-size: 11px;
}

.hero-meta strong {
  color: #fff;
  font-family: var(--ui-font-number);
  font-size: 13px;
  overflow-wrap: anywhere;
}

.hero-track {
  display: none;
}

.hero-track i {
  position: absolute;
  top: -4px;
  width: 8px;
  height: 8px;
  border: 2px solid var(--ui-gold-400);
  border-radius: 50%;
  background: var(--ui-navy-800);
}

.hero-track i:nth-child(1) { left: 0; }
.hero-track i:nth-child(2) { left: 52%; }
.hero-track i:nth-child(3) { right: 0; }

.metric-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin: 12px 0 16px;
  position: relative;
  z-index: 2;
}

.metric-card {
  display: flex;
  min-width: 0;
  min-height: 88px;
  align-items: center;
  gap: 10px;
  padding: 13px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.metric-icon {
  display: grid;
  width: 42px;
  height: 42px;
  flex: 0 0 42px;
  place-items: center;
  border-radius: 13px;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 9%);
  font-size: 21px;
}

.metric-card--gold .metric-icon {
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
}

.metric-card strong,
.metric-card span {
  display: block;
}

.metric-card strong {
  color: var(--ui-text);
  font-family: var(--ui-font-number);
  font-size: 25px;
  line-height: 1.15;
}

.metric-card div > span {
  margin-top: 3px;
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.detail-card {
  margin-bottom: 14px;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.card-heading {
  display: flex;
  min-height: 66px;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 14px 16px;
  border-bottom: 1px solid var(--ui-border);
  background: linear-gradient(180deg, #fff, #f8fbff);
}

.card-heading h2,
.card-heading p {
  margin: 0;
}

.card-heading h2 {
  margin-top: 3px;
  color: var(--ui-text);
  font-size: 17px;
}

.section-kicker {
  color: var(--ui-gold-700);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0.12em;
}

.card-heading > .van-icon {
  color: var(--ui-blue-600);
  font-size: 22px;
}

.card-count {
  color: var(--ui-text-secondary);
  font-family: var(--ui-font-number);
  font-size: 12px;
}

.information-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  margin: 0;
  padding: 4px 16px 12px;
}

.information-list > div {
  min-width: 0;
  padding: 12px 4px;
  border-bottom: 1px solid var(--ui-border);
}

.information-list > div:nth-last-child(-n + 2):not(.wide-row) {
  border-bottom: 0;
}

.information-list .wide-row {
  grid-column: 1 / -1;
}

.information-list dt {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.information-list dd {
  margin: 5px 0 0;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-size: 13px;
  font-weight: 650;
  line-height: 1.55;
}

.information-card :deep(.custom-fields-editor) {
  margin: 0 16px 16px;
  border-color: var(--ui-border);
  background: var(--ui-canvas);
  box-shadow: none;
}

.order-icon {
  display: grid;
  width: 42px;
  height: 42px;
  place-items: center;
  border-radius: 13px;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 9%);
  font-size: 21px;
}

.order-list {
  display: grid;
  gap: 10px;
  padding: 14px 16px 16px;
}

.order-card {
  padding: 13px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-canvas);
}

.order-heading {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 10px;
}

.order-heading > div {
  min-width: 0;
}

.order-heading span,
.order-heading h3 {
  margin: 0;
}

.order-heading > div > span {
  color: var(--ui-text-secondary);
  font-size: 11px;
}

.order-heading h3 {
  margin-top: 3px;
  overflow-wrap: anywhere;
  color: var(--ui-text);
  font-family: var(--ui-font-number);
  font-size: 14px;
}

.order-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 9px;
  margin-top: 12px;
}

.action-card .card-heading {
  border-bottom: 0;
}

.change-note {
  margin: 0;
  padding: 0 16px 14px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}

.action-fields {
  padding: 0 16px;
  border-top: 1px solid var(--ui-border);
}

.action-card :deep(.van-cell) {
  min-height: 52px;
  padding-right: 0;
  padding-left: 0;
  border-bottom: 1px solid var(--ui-border);
}

.action-card :deep(.van-field__label) {
  color: var(--ui-text);
  font-weight: 650;
}

.action-card :deep(.van-field__control) {
  min-height: 32px;
  color: var(--ui-text);
  font-size: 16px;
}

.bind-form {
  margin: 14px 16px 16px;
  padding: 14px;
  border: 1px solid rgb(40 120 232 / 18%);
  border-radius: var(--ui-radius-md);
  background: #f7faff;
}

.bind-form h3 {
  margin: 0 0 5px;
  color: var(--ui-text);
  font-size: 14px;
}

.bind-form > .primary-button {
  width: 100%;
  margin-top: 12px;
}

.primary-button,
.secondary-button,
.void-button {
  min-height: 46px;
  border-radius: 10px;
  font-weight: 800;
}

.primary-button {
  border: 0;
  color: #fff;
  background: linear-gradient(135deg, var(--ui-blue-500), var(--ui-blue-600));
  box-shadow: 0 9px 18px rgb(40 120 232 / 20%);
}

.secondary-button {
  border: 1px solid rgb(40 120 232 / 28%);
  color: var(--ui-blue-600);
  background: var(--ui-surface);
}

.primary-button.van-button--disabled,
.secondary-button.van-button--disabled,
.void-button.van-button--disabled {
  opacity: 0.5;
}

.page-error {
  display: grid;
  gap: 10px;
  margin: 0 16px 14px;
  padding: 12px;
  border: 1px solid rgb(227 73 73 / 34%);
  border-radius: var(--ui-radius-md);
  color: var(--ui-danger);
  background: rgb(227 73 73 / 5%);
  font-size: 13px;
  line-height: 1.55;
}

.detail-error {
  margin-right: 0;
  margin-left: 0;
}

.page-error p {
  margin: 4px 0 0;
}

.page-error button {
  min-height: 44px;
  padding: 0 13px;
  border: 1px solid currentColor;
  border-radius: var(--ui-radius-sm);
  color: inherit;
  background: transparent;
  font: inherit;
  font-weight: 700;
}

.danger-zone {
  display: grid;
  gap: 14px;
  margin-top: 20px;
  padding: 16px;
  border: 1px solid rgb(227 73 73 / 28%);
  border-radius: var(--ui-radius-lg);
  background: rgb(227 73 73 / 5%);
}

.danger-zone strong,
.danger-zone p {
  margin: 0;
}

.danger-zone strong {
  color: var(--ui-danger);
  font-size: 15px;
}

.danger-zone p {
  margin-top: 5px;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.55;
}

.void-button {
  width: 100%;
  border: 1px solid rgb(227 73 73 / 34%);
  color: var(--ui-danger);
  background: var(--ui-surface);
}

@media (max-width: 359px) {
  .information-list {
    grid-template-columns: 1fr;
  }

  .information-list .wide-row {
    grid-column: auto;
  }

  .order-actions {
    grid-template-columns: 1fr;
  }
}

@media (min-width: 430px) {
  .contract-detail-page {
    padding-right: 18px;
    padding-left: 18px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .detail-card,
  .metric-card {
    transition: none;
  }
}
</style>
