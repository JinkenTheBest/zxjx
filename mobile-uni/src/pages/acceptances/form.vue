<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'

import { createAcceptanceApplication, getAcceptanceCapacity, getAcceptanceRecord, type AcceptanceCapacity } from '@/api/quality'
import { getProjectOptions } from '@/api/projectProcess'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessPicker from '@/components/BusinessPicker.vue'
import BusinessState from '@/components/BusinessState.vue'
import CustomFieldsEditor, { type CustomFieldEntry } from '@/components/CustomFieldsEditor.vue'
import PageHeader from '@/components/PageHeader.vue'
import { createRequestId, fromCustomEntries } from '@/domain/businessDisplay'
import { normalizeLongId } from '@/domain/longId'
import { navigateBack } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { authState, refreshAuth } from '@/stores/auth'

const projectId = ref('')
const sourceAcceptanceId = ref('')
const reworkId = ref('')
const batchQty = ref('')
const remark = ref('')
const attachmentUrls = ref<string[]>([])
const customEntries = ref<CustomFieldEntry[]>([])
const projectOptions = ref<Array<{ label: string; value: string }>>([])
const capacity = ref<AcceptanceCapacity>()
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const attachments = ref<InstanceType<typeof AttachmentEditor>>()
const requestId = createRequestId('uni-acceptance')
const isReinspection = computed(() => Boolean(sourceAcceptanceId.value || reworkId.value))
const title = computed(() => isReinspection.value ? '返工复验申请' : '维修验收申请')
const displayQuantity = (value: string | number) => String(value).replace(/(\.\d*?[1-9])0+$|\.0+$/, '$1')

const scaled = (value: string): bigint | undefined => {
  if (!/^\d+(?:\.\d{1,4})?$/.test(value)) return undefined
  const [whole, fraction = ''] = value.split('.')
  return BigInt(whole) * 10000n + BigInt(fraction.padEnd(4, '0'))
}
const loadCapacity = async () => {
  capacity.value = undefined
  if (!projectId.value || isReinspection.value) return
  try {
    const result = await getAcceptanceCapacity(projectId.value)
    if (result.projectType !== 'REPAIR') throw new Error('加工项目在末道工序完成后自动提交初验，不能在此手工分批申请')
    capacity.value = result
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '验收数量读取：失败，请重试' }
}
const load = async () => {
  if (!await requireSession()) return
  loading.value = true
  error.value = ''
  try {
    if (!authState.ready) await refreshAuth()
    if (decidePermission('project:acceptance-application:create') !== 'allowed') throw new Error('验收申请读取：当前账号没有新增权限')
    const projects = await getProjectOptions(isReinspection.value ? undefined : 'REPAIR')
    projectOptions.value = projects.map((item) => ({ label: item.name, value: item.id }))
    if (isReinspection.value) {
      if (!normalizeLongId(projectId.value) || !normalizeLongId(sourceAcceptanceId.value) || !normalizeLongId(reworkId.value)) throw new Error('返工复验申请：来源项目、验收单或返工单标识缺失')
      const source = await getAcceptanceRecord(sourceAcceptanceId.value)
      if (source.projectId !== projectId.value) throw new Error('返工复验申请：来源验收与项目不一致')
      batchQty.value = String(source.unqualifiedQty || '')
    } else await loadCapacity()
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '验收申请读取：加载失败，请重试' }
  finally { loading.value = false }
}
const changeProject = (value: string | number) => { projectId.value = String(value); batchQty.value = ''; error.value = ''; void loadCapacity() }
const save = async () => {
  if (saving.value) return
  error.value = ''
  const qty = scaled(batchQty.value)
  if (!normalizeLongId(projectId.value)) error.value = isReinspection.value ? '返工复验申请：来源项目标识缺失，请从返工记录重新进入' : '验收申请提交：请选择维修项目'
  else if (qty === undefined || qty <= 0n) error.value = '验收申请提交：申请数量须大于0且最多四位小数'
  else if (!isReinspection.value && (!capacity.value || capacity.value.projectType !== 'REPAIR')) error.value = '验收申请提交：请先读取维修项目剩余数量'
  else if (!isReinspection.value && qty > (scaled(capacity.value?.remainingQty || '') || 0n)) error.value = `验收申请提交：本次数量超过剩余可申请数量 ${displayQuantity(capacity.value?.remainingQty || '0')}`
  else if (attachments.value?.busy || attachments.value?.valid === false) error.value = '验收申请提交：请等待附件上传完成并处理上传错误'
  if (error.value) return
  saving.value = true
  try {
    const result = await createAcceptanceApplication({ projectId: projectId.value, requestId, batchQty: batchQty.value, sourceAcceptanceId: isReinspection.value ? sourceAcceptanceId.value : undefined, reworkId: isReinspection.value ? reworkId.value : undefined, attachmentUrls: attachmentUrls.value, customData: fromCustomEntries(customEntries.value), remark: remark.value.trim() || undefined })
    if (!normalizeLongId(result)) throw new Error('验收申请提交：服务未返回有效申请编号')
    uni.showToast({ title: '验收申请已提交', icon: 'success' })
    await navigateBack()
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '验收申请提交：失败，请重试' }
  finally { saving.value = false }
}
onLoad((query) => {
  projectId.value = String(query?.projectId || '')
  sourceAcceptanceId.value = String(query?.sourceAcceptanceId || '')
  reworkId.value = String(query?.reworkId || '')
  void load()
})
</script>

<template>
  <view class="business-page secondary-page">
    <PageHeader :title="title" eyebrow="质量验收" back />
    <BusinessState v-if="loading" type="loading" title="正在读取验收申请" />
    <template v-else>
      <view class="form-card zx-card">
        <text class="form-card__title">验收项目</text>
        <label class="form-field"><text>{{ isReinspection ? '复验项目 *' : '维修项目 *' }}</text><BusinessPicker :model-value="projectId" :options="projectOptions" :disabled="isReinspection" @update:model-value="changeProject" /></label>
        <view v-if="!isReinspection" class="rule-note"><text>加工项目在末道工序完成后自动提交初验</text><text>此入口仅办理维修项目分批初验；首批提交后普通工费将锁定。</text></view>
        <view v-if="capacity" class="capacity-grid"><view><text>项目数量</text><text>{{ displayQuantity(capacity.productQty) }}</text></view><view><text>累计已申请</text><text>{{ displayQuantity(capacity.appliedQty) }}</text></view><view><text>剩余可申请</text><text>{{ displayQuantity(capacity.remainingQty) }}</text></view></view>
        <view v-if="isReinspection" class="rule-note"><text>返工复验</text><text>数量取来源验收的不合格数量，来源验收和返工记录保持关联。</text></view>
      </view>
      <view class="form-card zx-card">
        <text class="form-card__title">本批信息</text>
        <label class="form-field"><text>申请数量 *</text><input v-model="batchQty" type="digit" :disabled="isReinspection" placeholder="大于0，最多四位小数" /></label>
        <label class="form-field"><text>申请备注</text><textarea v-model="remark" maxlength="500" /></label>
        <view class="form-field"><text>申请附件</text><AttachmentEditor ref="attachments" v-model="attachmentUrls" directory="project/acceptance-application" /></view>
      </view>
      <view class="form-card zx-card"><text class="form-card__title">补充信息</text><CustomFieldsEditor v-model="customEntries" /></view>
      <text v-if="error" class="form-error">{{ error }}</text>
      <button class="primary-submit" :disabled="saving" @click="save">{{ saving?'提交中…':'提交验收申请' }}</button>
    </template>
  </view>
</template>

<style scoped>
.rule-note{display:flex;flex-direction:column;gap:12rpx;margin-top:12rpx;padding:24rpx;border-radius:16rpx;background:#fff6df;line-height:1.7}.rule-note text:first-child{color:#9a5a00;font-size:23rpx;font-weight:850}.rule-note text:last-child{color:#8c6b35;font-size:22rpx}.capacity-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:12rpx;margin-top:24rpx}.capacity-grid>view{display:flex;min-width:0;flex-direction:column;gap:12rpx;padding:20rpx 16rpx;border-radius:15rpx;background:var(--zx-color-primary-soft)}.capacity-grid text:first-child{color:var(--zx-color-muted);font-size:22rpx;line-height:1.5}.capacity-grid text:last-child{color:var(--zx-color-title);font-size:30rpx;font-weight:900;overflow-wrap:anywhere}
</style>
