<script setup lang="ts">
import { ref, watch } from 'vue'
import { onLoad } from '@dcloudio/uni-app'

import { getAcceptanceApplication, getLatestTechnical, processAcceptanceApplication, type AcceptanceApplication, type LatestTechnical } from '@/api/quality'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import BusinessState from '@/components/BusinessState.vue'
import CustomFieldsEditor, { type CustomFieldEntry } from '@/components/CustomFieldsEditor.vue'
import PageHeader from '@/components/PageHeader.vue'
import { fromCustomEntries } from '@/domain/businessDisplay'
import { navigateBack } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const id = ref('')
const application = ref<AcceptanceApplication>()
const latestTechnical = ref<LatestTechnical | null>()
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const batchQty = ref('')
const qualifiedQty = ref('0')
const unqualifiedQty = ref('0')
const fullRework = ref(false)
const problemDesc = ref('')
const reworkRequirement = ref('')
const remark = ref('')
const attachmentUrls = ref<string[]>([])
const customEntries = ref<CustomFieldEntry[]>([])
const attachments = ref<InstanceType<typeof AttachmentEditor>>()

const scaled = (value: string): bigint | undefined => {
  if (!/^\d+(?:\.\d{1,4})?$/.test(value)) return undefined
  const [whole, fraction = ''] = value.split('.')
  return BigInt(whole) * 10000n + BigInt(fraction.padEnd(4, '0'))
}
const switchValue = (event: Event) => Boolean((event as Event & { detail?: { value?: unknown } }).detail?.value)
const load = async () => {
  if (!await requireSession()) return
  loading.value = true
  error.value = ''
  try {
    if (decidePermission('project:acceptance-application:process') !== 'allowed') throw new Error('验收处理读取：当前账号没有处理权限')
    if (!id.value) throw new Error('验收处理读取：申请标识缺失')
    const detail = await getAcceptanceApplication(id.value)
    if (!['submitted', 'processing'].includes(detail.status)) throw new Error('验收处理读取：当前申请状态不可处理，请返回列表刷新')
    application.value = detail
    batchQty.value = String(detail.batchQty)
    qualifiedQty.value = String(detail.qualifiedQty || '0')
    unqualifiedQty.value = String(detail.unqualifiedQty || '0')
    fullRework.value = Boolean(detail.fullRework)
    problemDesc.value = detail.problemDesc || ''
    remark.value = detail.remark || ''
    attachmentUrls.value = [...(detail.attachmentUrls || [])]
    customEntries.value = Object.entries(detail.customData || {}).map(([key, value]) => ({ key, value: value == null ? '' : String(value) }))
    latestTechnical.value = await getLatestTechnical(detail.projectId)
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '验收处理读取：加载失败，请重试' }
  finally { loading.value = false }
}
watch([fullRework, batchQty], () => {
  if (fullRework.value) { qualifiedQty.value = '0'; unqualifiedQty.value = batchQty.value }
})
const save = async () => {
  if (!application.value || saving.value) return
  error.value = ''
  const batch = scaled(batchQty.value)
  const qualified = scaled(qualifiedQty.value)
  const unqualified = scaled(unqualifiedQty.value)
  if (batch === undefined || batch <= 0n || qualified === undefined || unqualified === undefined || qualified + unqualified !== batch) {
    error.value = '验收处理：数量最多四位小数，合格与不合格数量之和须等于本批数量'
  } else if (unqualified > 0n && (!problemDesc.value.trim() || !reworkRequirement.value.trim())) {
    error.value = '验收处理：存在不合格数量时必须填写问题描述和返修要求'
  } else if (attachments.value?.busy || attachments.value?.valid === false) {
    error.value = '验收处理：请等待附件上传完成并处理上传错误'
  }
  if (error.value) return
  const confirmed = await new Promise<boolean>((resolve) => uni.showModal({ title: '确认验收结果', content: '提交后将生成验收记录，不合格数量会进入返工流程。', success: (value) => resolve(value.confirm), fail: () => resolve(false) }))
  if (!confirmed) return
  saving.value = true
  try {
    await processAcceptanceApplication({ id: application.value.id, batchQty: batchQty.value, qualifiedQty: qualifiedQty.value, unqualifiedQty: unqualifiedQty.value, fullRework: fullRework.value, problemDesc: problemDesc.value.trim() || undefined, reworkRequirement: reworkRequirement.value.trim() || undefined, remark: remark.value.trim() || undefined, attachmentUrls: attachmentUrls.value, customData: fromCustomEntries(customEntries.value) })
    uni.showToast({ title: '验收结果已提交', icon: 'success' })
    await navigateBack()
  } catch (reason) { error.value = reason instanceof Error ? reason.message : '验收处理：提交失败，请重试' }
  finally { saving.value = false }
}
onLoad((query) => { id.value = String(query?.id || ''); void load() })
</script>

<template>
  <view class="business-page secondary-page">
    <PageHeader title="处理验收" eyebrow="质量验收" back />
    <BusinessState v-if="loading" type="loading" title="正在读取验收申请" />
    <BusinessState v-else-if="!application" type="error" title="验收申请不可处理" :description="error" />
    <template v-else>
      <view class="business-card zx-card"><view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ application.acceptanceNo || '验收单号待生成' }}</text><text class="business-card__sub">{{ application.projectName || '项目名称不可用' }}</text></view><text class="business-status">申请批次 {{ batchQty }}</text></view></view>
      <view v-if="latestTechnical" class="form-card zx-card"><text class="form-card__title">最新技术资料</text><view class="detail-list"><view v-for="item in [['图纸说明',latestTechnical.drawingDescription||'—'],['工艺要求',latestTechnical.processRequirement||'—'],['技术要求',latestTechnical.technicalRequirement||'—'],['安全要求',latestTechnical.safetyRequirement||'—']]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view><AttachmentEditor v-if="latestTechnical.drawingFiles?.length" :model-value="latestTechnical.drawingFiles.map(item=>item.url)" :labels="latestTechnical.drawingFiles.map(item=>item.name||'技术附件')" disabled /></view>
      <view class="form-card zx-card"><text class="form-card__title">验收数量</text><label class="form-field"><text>实际验收数量</text><input v-model="batchQty" disabled /></label><view class="switch-row"><view><text>整单返修</text><text>开启后本批全部记为不合格</text></view><switch :checked="fullRework" color="#168b74" @change="fullRework=switchValue($event)" /></view><label class="form-field"><text>合格数量 *</text><input v-model="qualifiedQty" type="digit" :disabled="fullRework" /></label><label class="form-field"><text>不合格数量 *</text><input v-model="unqualifiedQty" type="digit" :disabled="fullRework" /></label></view>
      <view class="form-card zx-card"><text class="form-card__title">检验说明</text><label class="form-field"><text>问题描述</text><textarea v-model="problemDesc" /></label><label class="form-field"><text>返修要求</text><textarea v-model="reworkRequirement" /></label><label class="form-field"><text>备注</text><textarea v-model="remark" /></label><view class="form-field"><text>验收附件</text><AttachmentEditor ref="attachments" v-model="attachmentUrls" directory="project/acceptance-application" /></view><text class="form-card__title custom-title">补充信息</text><CustomFieldsEditor v-model="customEntries" /></view>
      <text v-if="error" class="form-error">{{ error }}</text><button class="primary-submit" :disabled="saving" @click="save">{{ saving?'提交中…':'确认验收结果' }}</button>
    </template>
  </view>
</template>

<style scoped>
.switch-row{display:flex;align-items:center;justify-content:space-between;gap:20rpx;padding:18rpx;border-radius:16rpx;background:#f7fafb}.switch-row>view{display:flex;flex-direction:column;gap:4rpx}.switch-row text:first-child{color:var(--zx-color-title);font-size:23rpx;font-weight:800}.switch-row text:last-child{color:var(--zx-color-muted);font-size:19rpx}.custom-title{margin-top:8rpx}
</style>
