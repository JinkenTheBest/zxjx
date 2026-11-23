<script setup lang="ts">
import BusinessDatePicker from '@/components/BusinessDatePicker.vue'
import { reactive, ref, type ComponentPublicInstance } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'

import { finishRework, getRework, getReworkPage, reviseReworkCost, type ReworkRecord } from '@/api/quality'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessState from '@/components/BusinessState.vue'
import CustomFieldsEditor, { type CustomFieldEntry } from '@/components/CustomFieldsEditor.vue'
import PageHeader from '@/components/PageHeader.vue'
import TaxAmountFields from '@/components/TaxAmountFields.vue'
import { formatDate, formatNumber, fromCustomEntries, today } from '@/domain/businessDisplay'
import { formatTaxDetail, formatTaxTotal, taxRateError } from '@/domain/taxAmount'
import { acceptanceQueryPermission } from '@/domain/acceptanceAccess'
import { navigateTo } from '@/platform/navigation'
import { normalizeLongId } from '@/domain/longId'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { useReadOnlySource } from '@/platform/useReadOnlySource'
import ReworkLaborRecords from './ReworkLaborRecords.vue'
import { canCorrectLegacyCost, createReworkRevisionForm, createReworkSubmission, isReworkUnfinished, isReworkVoided,
  reworkRevisionInput, validateReworkLabor, type ReworkRevisionForm, type ReworkRevisionInput } from './useReworkLabor'

interface FinishForm { attachmentUrls: string[]; customEntries: CustomFieldEntry[]; remark: string }
interface AttachmentHandle { busy: boolean; valid: boolean }
const rows = ref<ReworkRecord[]>([])
const loading = ref(true)
const busyId = ref('')
const editingCostId = ref('')
const error = ref('')
const finishForms = reactive<Record<string, FinishForm>>({})
const revisionForms = reactive<Record<string, ReworkRevisionForm>>({})
const revisionSubmissions = new Map<string, ReturnType<typeof createReworkSubmission<ReworkRevisionInput>>>()
const attachmentRefs = new Map<string, AttachmentHandle>()
const laborRefs = new Map<string, { completionBlocker: () => string }>()
const setLaborRef = (id: string, value: Element | ComponentPublicInstance | null) => {
  if (value && 'completionBlocker' in value) laborRefs.set(id, value as ComponentPublicInstance & { completionBlocker: () => string })
  else laborRefs.delete(id)
}
const showLabor = (id: string) => uni.pageScrollTo({
  selector: `#rework-labor-${id}`, duration: 200,
  fail: () => { error.value = '工费定位失败，请在本单下方“返工工费登记”区域填写' }
})
const canUpdate = () => !sourceReworkId.value && decidePermission('project:rework-record:update') === 'allowed'
const currentRework = (id: string) => rows.value.find((item) => item.id === id)
const isFinishable = isReworkUnfinished
const statusLabel = (value: string) => ({ pending_rectification: '待整改', rectifying: '整改中', pending_recheck: '待复验', recheck_qualified: '复验合格', recheck_unqualified: '复验不合格', voided: '已作废' }[value] || value || '状态不可用')
const pendingReinspectionLabel = (item: ReworkRecord) => {
  if (item.pendingReinspectionApplicationStatus === 'processing') return '复验处理中'
  if (item.pendingReinspectionApplicationStatus === 'submitted') return '复验待检验'
  return '复验已提交'
}
const setAttachmentRef = (id: string, value: Element | ComponentPublicInstance | null) => {
  if (value && 'busy' in value && 'valid' in value) attachmentRefs.set(id, value as ComponentPublicInstance & AttachmentHandle)
  else attachmentRefs.delete(id)
}
const sourceReworkId = ref('')
onLoad(query => { sourceReworkId.value = normalizeLongId(query?.id) || '' })
let loadSequence = 0
const sourceAccess = useReadOnlySource(() => Boolean(sourceReworkId.value), () => 'project:base:query', () => { loadSequence++; rows.value = []; loading.value = false; error.value = '返工来源已失效，请重新打开' })
const load = async (quiet = rows.value.length > 0) => {
  const sequence = ++loadSequence, sourceCurrent = sourceAccess.capture()
  if (!await requireSession()) return
  if (sourceReworkId.value && decidePermission('project:base:query') !== 'allowed') { rows.value = []; loading.value = false; error.value = '返工来源读取：当前账号没有项目查看权限'; return }
  if (sequence !== loadSequence || !sourceCurrent()) return
  if (!quiet) loading.value = true
  error.value = ''
  try {
    const result = sourceReworkId.value ? { list: [await getRework(sourceReworkId.value)], total: 1 } : await getReworkPage({ pageNo: 1, pageSize: 100 })
    if (sequence !== loadSequence || !sourceCurrent()) return
    rows.value = result.list
    for (const item of result.list) {
      if (isFinishable(item.status) && !finishForms[item.id]) finishForms[item.id] = { attachmentUrls: [], customEntries: [], remark: '' }
    }
  } catch (reason) { if (sequence === loadSequence && sourceCurrent()) { if (!quiet) rows.value = []; error.value = reason instanceof Error ? reason.message : '返工记录读取：加载失败，请重试' } }
  finally { if (sequence === loadSequence && sourceCurrent()) loading.value = false }
}
const finish = async (item: ReworkRecord) => {
  if (!canUpdate() || busyId.value) return
  const current = currentRework(item.id)
  if (!current || !isFinishable(current.status)) { error.value = current && isReworkVoided(current.status) ? '返工完成：已作废返工只读，不能完成返工' : '返工完成：当前状态不允许完成，请刷新后重试'; return }
  const form = finishForms[item.id]
  const attachment = attachmentRefs.get(item.id)
  if (attachment?.busy || attachment?.valid === false) { error.value = '返工完成：请等待附件上传完成并处理上传错误'; return }
  const blocker = laborRefs.get(item.id)?.completionBlocker() ?? '工费明细尚未就绪，请稍后重试'
  if (blocker) { error.value = `返工完成：${blocker}`; return }
  busyId.value = item.id
  error.value = ''
  try {
    const confirmed = await new Promise<boolean>((resolve, reject) => uni.showModal({ title: '确认完成返工', content: `返工完成后不能新增工费，请确认已登记完整。已有工费仍可按权限更正。是否确认完成返工单 ${current.displayName || current.reworkNo} 并进入待复验？`, confirmText: '确认完成', cancelText: '返回核对', success: (value) => resolve(value.confirm), fail: () => reject(new Error('返工完成：确认窗口打开失败，请重试')) }))
    if (!confirmed) return
    const latest = currentRework(item.id)
    if (!latest || !isFinishable(latest.status) || !canUpdate()) throw new Error('返工完成：确认期间状态或权限已变化，请刷新后重试')
    const latestBlocker = laborRefs.get(item.id)?.completionBlocker() ?? '工费明细尚未就绪，请稍后重试'
    if (latestBlocker) throw new Error(`返工完成：${latestBlocker}`)
    if (await finishRework(item.id, { attachmentUrls: form.attachmentUrls, customData: fromCustomEntries(form.customEntries), remark: form.remark.trim() || undefined }) !== true) throw new Error('返工完成：服务未确认完成成功，请重试')
    uni.showToast({ title: '返工已完成', icon: 'success' })
    await load(true)
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '返工完成：提交失败，请重试' }
  finally { busyId.value = '' }
}
const openRevision = (item: ReworkRecord) => {
  if (!canUpdate() || busyId.value) return
  const current = currentRework(item.id)
  if (!current || !canCorrectLegacyCost(current)) { error.value = current && isReworkVoided(current.status) ? '返工工费更正：已作废返工只读，不能更正工费' : '返工工费更正：当前记录不支持旧单笔更正，请刷新后重试'; return }
  if (!revisionForms[item.id]) revisionForms[item.id] = createReworkRevisionForm(current)
  if (!revisionSubmissions.has(item.id)) revisionSubmissions.set(item.id, createReworkSubmission<ReworkRevisionInput>('uni-rework-revision'))
  editingCostId.value = item.id
}
const revise = async (item: ReworkRecord) => {
  if (!canUpdate() || busyId.value) return
  const current = currentRework(item.id)
  if (!current || !canCorrectLegacyCost(current)) { error.value = current && isReworkVoided(current.status) ? '返工工费更正：已作废返工只读，不能更正工费' : '返工工费更正：当前记录不支持旧单笔更正，请刷新后重试'; return }
  const form = revisionForms[item.id]
  const invalid = validateReworkLabor(form.costAmount.trim(), form.feeDate) || taxRateError(form.taxRate)
  if (invalid) { error.value = `返工工费更正：${invalid}`; return }
  if (!form.reason.trim()) { error.value = '返工工费更正：请填写更正原因'; return }
  busyId.value = item.id
  error.value = ''
  try {
    const payload = revisionSubmissions.get(item.id)!.prepare(reworkRevisionInput(form))
    if (await reviseReworkCost(item.id, payload) !== true) throw new Error('返工工费更正：服务未确认更正成功，请重试')
    revisionSubmissions.delete(item.id)
    delete revisionForms[item.id]
    editingCostId.value = ''
    uni.showToast({ title: '返工工费已更正', icon: 'success' })
    await load(true)
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '返工工费更正：提交失败，请重试' }
  finally { busyId.value = '' }
}
const enterReinspection = (item: ReworkRecord) => {
  const current = currentRework(item.id)
  if (sourceReworkId.value || !current || current.status !== 'pending_recheck') { error.value = current && isReworkVoided(current.status) ? '返工复验：已作废返工只读，不能进入复验' : '返工复验：当前状态不允许进入复验，请刷新后重试'; return }
  if (current.pendingReinspection) { error.value = '返工复验：本轮申请已提交'; return }
  return navigateTo(`/pages/acceptances/form?projectId=${current.projectId}&sourceAcceptanceId=${current.acceptanceId}&reworkId=${current.id}`)
}
const openReinspectionApplication = async (item: ReworkRecord) => {
  const applicationId = currentRework(item.id)?.pendingReinspectionApplicationId
  if (!applicationId || decidePermission(acceptanceQueryPermission) !== 'allowed') return
  try {
    await navigateTo(`/pages/acceptances/detail?id=${applicationId}&mode=application`)
  } catch {
    error.value = '复验申请详情打开失败，请重试'
  }
}
onShow(() => load())
</script>

<template>
  <view class="business-page secondary-page">
    <PageHeader title="返工与复验" eyebrow="质量闭环" back />
    <BusinessState v-if="loading" type="loading" title="正在读取返工记录" />
    <BusinessState v-else-if="error&&!rows.length" type="error" title="返工记录加载失败" :description="error" />
    <BusinessState v-else-if="!rows.length" type="empty" title="暂无返工记录" description="当前没有需要整改或复验的记录。" />
    <view class="record-list" v-else><view v-for="item in rows" :key="item.id" class="rework-group">
      <view class="business-card zx-card rework-card">
      <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ item.displayName||item.reworkNo }}</text><text class="business-card__sub">{{ item.projectName||'项目名称不可用' }} · 第 {{ item.roundNo }} 轮</text></view><text class="business-status">{{ item.pendingReinspection ? pendingReinspectionLabel(item) : statusLabel(item.status) }}</text></view>
      <view v-if="isFinishable(item.status)&&canUpdate()" class="labor-entry"><text>完成后不能新增工费，请先登记完整。</text><button class="secondary-submit" :disabled="Boolean(busyId)" @click="showLabor(item.id)">登记／核对返工工费</button></view>
      <view class="detail-list">
        <view v-for="field in [['返工数量',formatNumber(item.reworkQty)],['来源验收',item.acceptanceNo||'—'],['复验单',item.pendingReinspectionApplicationNo||item.verifyAcceptanceNo||'—'],['不合格原因',item.reason||'未记录'],['整改要求',item.requirement||'未记录'],['开始整改',formatDate(item.startTime,true)],['完成整改',formatDate(item.finishTime,true)],['返工工费合计',item.costAmount!=null?`${formatTaxTotal(item.costAmount)} 元`:'—'],['旧单笔工费日期',item.feeDate||'—'],['完成备注',item.remark||'—']]"
          :key="String(field[0])" class="detail-row"><text>{{ field[0] }}</text><text>{{ field[1] }}</text></view>
        <template v-if="item.feeDate || item.originalCostAmount != null">
          <view class="detail-row"><text>旧单笔含税工费</text><text>{{ formatTaxDetail(item.originalCostAmount) }}</text></view>
          <view class="detail-row"><text>旧单笔税率</text><text>{{ formatTaxDetail(item.taxRate, '%') }}</text></view>
          <view class="detail-row"><text>旧单笔税后工费</text><text>{{ formatTaxDetail(item.netCostAmount) }}</text></view>
        </template>
      </view>
      </view>
      <view v-if="item.attachmentUrls?.length" class="form-card zx-card info-section"><text class="info-section-title">返工凭证</text><AttachmentEditor :model-value="item.attachmentUrls" disabled /></view>
      <view :id="`rework-labor-${item.id}`" class="form-card zx-card rework-labor-section"><ReworkLaborRecords :ref="(value)=>setLaborRef(item.id,value)" :record="item" :can-update="canUpdate()&&!busyId" @changed="load(true)" /></view>
      <view v-if="isFinishable(item.status)&&canUpdate()" class="form-card zx-card rework-completion">
        <text class="form-card__title">登记整改结果</text>
        <view class="form-field"><text>返工附件</text><AttachmentEditor :ref="(value)=>setAttachmentRef(item.id,value)" v-model="finishForms[item.id].attachmentUrls" :max-count="5" directory="project/rework" /></view>
        <CustomFieldsEditor v-model="finishForms[item.id].customEntries" />
        <label class="form-field"><text>完成备注</text><textarea v-model="finishForms[item.id].remark" /></label>
        <button class="primary-submit" :disabled="Boolean(busyId)" @click="finish(item)">{{ busyId===item.id?'提交中…':'完成返工' }}</button>
      </view>
      <view v-if="item.pendingReinspection" class="form-card zx-card info-section">
        <text class="info-section-title">后续办理</text>
        <text>复验申请已提交，等待检验人员办理。</text>
        <view v-if="item.pendingReinspectionApplicationId && decidePermission(acceptanceQueryPermission) === 'allowed'" class="business-actions">
          <button @click="openReinspectionApplication(item)">查看复验申请</button>
        </view>
      </view>
      <view v-else-if="!sourceReworkId&&item.status==='pending_recheck'" class="form-card zx-card"><text class="info-section-title">后续办理</text><view class="business-actions"><button @click="enterReinspection(item)">进入复验</button></view></view>
      <view v-if="canUpdate()&&canCorrectLegacyCost(item)" class="revision-area form-card zx-card">
        <button v-if="editingCostId!==item.id" class="secondary-submit" @click="openRevision(item)">更正旧单笔工费</button>
        <view v-else class="action-panel">
          <text class="form-card__title">授权更正</text>
          <TaxAmountFields v-model:amount="revisionForms[item.id].costAmount" v-model:tax-rate="revisionForms[item.id].taxRate"
            amount-label="含税工费（元）*" net-label="税后工费（元）"
            :amount-disabled="Boolean(busyId)" :locked="Boolean(busyId) || revisionForms[item.id].taxRateLocked" />
          <label class="form-field"><text>新工费日期 *</text><BusinessDatePicker :start="today()" :value="revisionForms[item.id].feeDate" @change="revisionForms[item.id].feeDate=String($event.detail.value)"><view class="picker-like">{{ revisionForms[item.id].feeDate }}</view></BusinessDatePicker></label>
          <label class="form-field"><text>更正原因 *</text><textarea v-model="revisionForms[item.id].reason" /></label>
          <view class="business-actions"><button :disabled="Boolean(busyId)" @click="revise(item)">确认更正</button><button @click="editingCostId=''">取消</button></view>
        </view>
      </view>
    </view></view>
    <text v-if="error&&rows.length" class="form-error">{{ error }}</text>
  </view>
</template>

<style scoped>
.rework-group{display:flex;min-width:0;flex-direction:column;gap:24rpx;padding:16rpx;border:1rpx solid var(--zx-color-border);border-radius:26rpx;background:#eaf0f5}
.secondary-page .rework-group>.form-card{margin:0;padding:28rpx}
.rework-completion{display:flex;flex-direction:column;gap:18rpx}
.business-page>.form-error{padding:0;background:transparent}
.labor-entry{display:flex;flex-direction:column;gap:16rpx;padding:22rpx;border-radius:16rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:25rpx;line-height:1.6}.labor-entry button{margin:0}
.rework-card{display:flex;flex-direction:column;gap:20rpx}.action-panel{display:flex;flex-direction:column;gap:18rpx;padding:22rpx;border:1rpx solid var(--zx-color-border);border-radius:20rpx;background:#f9fbfc}.revision-area{display:flex;flex-direction:column;gap:14rpx}
</style>
