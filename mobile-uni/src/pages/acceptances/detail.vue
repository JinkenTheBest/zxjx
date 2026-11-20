<script setup lang="ts">
import { onLoad } from '@dcloudio/uni-app'
import AcceptanceProgress from '@/components/AcceptanceProgress.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { acceptanceCreatePermission, acceptanceQueryPermission } from '@/domain/acceptanceAccess'
import { normalizeLongId } from '@/domain/longId'
import { useBusinessDetail } from '@/platform/useBusinessDetail'
import { computed, ref } from 'vue'
import { getAcceptanceApplication, getAcceptanceRecord, submitAcceptanceApplication, type AcceptanceApplication, type AcceptanceRecord } from '@/api/quality'
import AttachmentEditor from '@/components/AttachmentEditor.vue'
import { decidePermission } from '@/platform/permissions'
import { navigateTo } from '@/platform/navigation'
const mode = ref('application'), busy = ref(false), actionError = ref('')
const { id, detail, loading, error, load } = useBusinessDetail<AcceptanceApplication | AcceptanceRecord>('验收详情读取',
  () => mode.value === 'record' ? 'project:acceptance-record:query' : acceptanceQueryPermission,
  value => { if (!['application', 'record'].includes(mode.value)) throw new Error('验收详情读取：验收类型无效'); return mode.value === 'record' ? getAcceptanceRecord(value) : getAcceptanceApplication(value) })
const canCreate = computed(() => mode.value === 'application' && decidePermission(acceptanceCreatePermission) === 'allowed')
const canProcess = computed(() => mode.value === 'application' && decidePermission('project:acceptance-application:process') === 'allowed')
onLoad(query => { id.value = normalizeLongId(query?.id) || ''; mode.value = String(query?.mode || 'application') })
const process = async () => { try { await navigateTo(`/pages/acceptances/process?id=${id.value}`) } catch { actionError.value = '处理验收页面打开失败，请重试' } }
const statusLabel = (value: string) => ({ draft: '草稿', submitted: '待检验', processing: '处理中', wait_inbound: '待入库', rework_pending: '待返工', completed: '已完成', canceled: '已取消', qualified: '验收合格', mixed: '部分合格', unqualified: '验收不合格', voided: '已作废' }[value] || '未知状态')
const resultLabel = (value?: string) => ({ qualified: '全部合格', mixed: '部分合格', unqualified: '全部不合格' }[value || ''] || '待检验')
const submitDraft = async () => {
  if (busy.value || !detail.value || detail.value.status !== 'draft' || !canCreate.value) return
  busy.value = true
  actionError.value = ''
  const draftId = detail.value.id
  try {
    const confirmed = await new Promise<boolean>((resolve, reject) => uni.showModal({ title: '提交验收申请', content: '确认提交当前历史草稿？', success: (value) => resolve(value.confirm), fail: () => reject(new Error('验收申请提交：确认窗口打开失败，请重试')) }))
    if (!confirmed) return
    if (detail.value?.id !== draftId || detail.value.status !== 'draft' || decidePermission(acceptanceCreatePermission) !== 'allowed') throw new Error('验收申请提交：记录或权限已变化，请重新加载')
    await submitAcceptanceApplication(draftId); uni.showToast({ title: '已提交验收', icon: 'success' }); await load()
  }
  catch (reason) { actionError.value = reason instanceof Error ? reason.message : '验收申请提交：失败，请重试' }
  finally { busy.value = false }
}
</script>
<template>
  <view class="business-page secondary-page">
    <PageHeader title="验收详情" back />
    <BusinessState v-if="loading" type="loading" title="正在读取验收详情" />
    <BusinessState v-else-if="error" type="error" title="验收详情加载失败" :description="error" @click="load" />
    <template v-else-if="detail">
<AcceptanceProgress v-if="mode === 'application'" :progress="'currentProgress' in detail ? detail.currentProgress : undefined" />
<view class="form-card zx-card info-section"><text class="info-section-title">验收基本信息</text>
  <view class="detail-list"><view v-for="item in [['验收单号',detail.acceptanceNo||'待生成'],['项目',detail.projectName||'—'],['验收类型',detail.acceptanceType==='reinspection'?'返工复验':'初次验收'],['申请/验收日期',formatDate('applyTime' in detail ? detail.applyTime : ('acceptanceDate' in detail ? detail.acceptanceDate : undefined),true)],[mode === 'application' ? '原申请状态' : '状态',statusLabel(detail.status)]]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view>
</view>
<view class="form-card zx-card info-section"><text class="info-section-title">关联来源</text>
  <view class="detail-list"><view v-for="item in [['来源工序',detail.processName||'—'],['来源验收',detail.sourceAcceptanceNo||'—'],['返工单',detail.reworkNo||'—']]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view>
</view>
<view class="form-card zx-card info-section"><text class="info-section-title">检验结果</text>
  <view class="detail-list"><view v-for="item in [['结果',resultLabel(detail.result)],['本批数量',formatNumber(detail.batchQty)],['合格数量',formatNumber(detail.qualifiedQty)],['不合格数量',formatNumber(detail.unqualifiedQty)],['问题描述','problemDesc' in detail?detail.problemDesc||'—':'—'],['检验人',detail.inspectorUserName||'—'],['备注',detail.remark||'—']]" :key="String(item[0])" class="detail-row"><text>{{ item[0] }}</text><text>{{ item[1] }}</text></view></view>
</view>
<view v-if="detail.attachmentUrls?.length" class="form-card zx-card info-section"><text class="info-section-title">验收附件</text><AttachmentEditor :model-value="detail.attachmentUrls" disabled /></view>
<text v-if="actionError" class="form-error">{{ actionError }}</text>
<view class="business-actions"><button v-if="detail.status==='draft'&&canCreate" :disabled="busy" @click="submitDraft">提交历史草稿</button><button v-if="['submitted','processing'].includes(detail.status)&&canProcess" @click="process">处理验收</button></view>
    </template>
    <view class="empty-gap" />
  </view>
</template>
