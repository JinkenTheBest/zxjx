<script setup lang="ts">
import AcceptanceProgress from '@/components/AcceptanceProgress.vue'
import FloatingAction from '@/components/FloatingAction.vue'
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'

import { getAcceptanceApplicationPage, getAcceptanceRecordPage, type AcceptanceApplication, type AcceptanceRecord } from '@/api/quality'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { acceptanceCreatePermission, acceptanceQueryPermission, isH5Acceptance } from '@/domain/acceptanceAccess'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { useReadOnlySource } from '@/platform/useReadOnlySource'
import { authState, refreshAuth } from '@/stores/auth'

type Mode = 'application' | 'record'
type Row = AcceptanceApplication | AcceptanceRecord
const requestedMode = ref<Mode>('application')
const mode = ref<Mode>('application')
const rows = ref<Row[]>([])
const pageNo = ref(1)
const total = ref(0)
const loading = ref(true)
const error = ref('')
const definitions = [
  { value: 'application' as const, label: '验收申请', permission: acceptanceQueryPermission },
  { value: 'record' as const, label: '质量验收', permission: 'project:acceptance-record:query' }
]
const availableModes = computed(() => definitions.filter(({ permission }) =>
  authState.permissions.includes('*:*:*') || authState.permissions.includes(permission)))
const title = computed(() => mode.value === 'application' ? '验收申请' : '质量验收')
const canCreate = computed(() => mode.value === 'application' && authState.permissions.some(permission =>
  permission === '*:*:*' || permission === acceptanceCreatePermission))
const statusLabel = (value: string) => ({ draft: '草稿', submitted: '待检验', processing: '处理中', wait_inbound: '待入库', rework_pending: '待返工', completed: '已完成', canceled: '已取消', qualified: '验收合格', mixed: '部分合格', unqualified: '验收不合格', voided: '已作废' }[value] || '未知状态')
const resultLabel = (value?: string) => ({ qualified: '全部合格', mixed: '部分合格', unqualified: '全部不合格' }[value || ''] || '待检验')

onLoad((query) => { requestedMode.value = String(query?.mode || '') === 'record' ? 'record' : 'application' })
let generation = 0
const access = useReadOnlySource(() => isH5Acceptance,
  () => mode.value === 'application' ? acceptanceQueryPermission : 'project:acceptance-record:query', () => {
    generation++
    rows.value = []
    total.value = 0
    loading.value = false
  })
const load = async () => {
  if (!await requireSession()) return
  loading.value = true
  error.value = ''
  let current = () => true
  try {
    if (!authState.ready) await refreshAuth()
    const selected = availableModes.value.find((item) => item.value === requestedMode.value) || availableModes.value[0]
    if (!selected || decidePermission(selected.permission) !== 'allowed') throw new Error('质量验收读取：当前账号没有可用查询权限')
    mode.value = selected.value
    const token = ++generation
    const currentAccess = access.capture()
    current = () => token === generation && currentAccess()
    if (!current()) return
    rows.value = []
    total.value = 0
    loading.value = true
    const result = mode.value === 'application'
      ? await getAcceptanceApplicationPage({ pageNo: pageNo.value, pageSize: 10 })
      : await getAcceptanceRecordPage({ pageNo: pageNo.value, pageSize: 10 })
    if (!current()) return
    rows.value = result.list
    total.value = result.total
  } catch (reason) {
    if (!current()) return
    rows.value = []
    total.value = 0
    error.value = reason instanceof Error ? reason.message : '质量验收读取：加载失败，请重试'
  } finally { if (current()) loading.value = false }
}
const switchMode = (value: Mode) => { requestedMode.value = value; pageNo.value = 1; void load() }
const openDetail = async (row: Row) => {
  try { await navigateTo(`/pages/acceptances/detail?mode=${mode.value}&id=${encodeURIComponent(row.id)}`) }
  catch { error.value = '验收详情页面打开失败，请重试' }
}
onShow(load)
</script>

<template>
  <view class="business-page secondary-page">
    <PageHeader :title="title" eyebrow="质量管理" back />
    <view class="application-tabs"><button v-for="item in availableModes" :key="item.value" :class="{active:mode===item.value}" @click="switchMode(item.value)">{{ item.label }}</button></view>
    
    <BusinessState v-if="loading" type="loading" title="正在读取验收记录" />
    <BusinessState v-else-if="error && !rows.length" type="error" title="验收记录加载失败" :description="error" />
    <BusinessState v-else-if="!rows.length" type="empty" title="暂无验收记录" description="当前分类下没有可展示的验收记录。" />
    <view class="record-list" v-else><view v-for="row in rows" :key="row.id" class="business-card zx-card">
      <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title business-card__title--document">{{ row.acceptanceNo || '验收单号待生成' }}</text><text class="business-card__sub">{{ row.projectName || '项目名称不可用' }}</text></view><text class="business-status">{{ mode === 'application' ? '原状态：' : '' }}{{ statusLabel(row.status) }}</text></view>
      <AcceptanceProgress v-if="mode === 'application'" :progress="'currentProgress' in row ? row.currentProgress : undefined" />
      <view class="business-grid"><view><text>验收类型</text><text>{{ row.acceptanceType==='reinspection'?'返工复验':'初次验收' }}</text></view><view><text>批次数量</text><text>{{ formatNumber(row.batchQty) }}</text></view><view><text>验收结果</text><text>{{ resultLabel(row.result) }}</text></view><view><text>申请/验收日期</text><text>{{ formatDate('applyTime' in row ? row.applyTime : ('acceptanceDate' in row ? row.acceptanceDate : undefined), true) }}</text></view></view>
      <view class="business-actions"><button @click="openDetail(row)">查看详情</button></view>
    </view></view>
    <BusinessPager v-model:page="pageNo" :page-size="10" :total="total" @update:page="load" />
    <text v-if="error&&rows.length" class="form-error">{{ error }}</text>
  <FloatingAction v-if="canCreate" label="新建维修验收申请" @click="navigateTo('/pages/acceptances/form')" />
  </view>
</template>

<style scoped>
.application-tabs{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12rpx;margin:18rpx 0}.application-tabs button{height:66rpx;margin:0;border:1rpx solid var(--zx-color-border);border-radius:14rpx;background:#fff;color:var(--zx-color-muted);font-size:22rpx;line-height:64rpx}.application-tabs .active{border-color:var(--zx-color-primary);background:var(--zx-color-primary);color:#fff;font-weight:800}.create-button{margin:0 0 18rpx}.detail-card{margin-top:22rpx}.section-head{display:flex;align-items:center;justify-content:space-between}.mini-button{height:58rpx;margin:0;padding:0 18rpx;border:1rpx solid var(--zx-color-border);border-radius:13rpx;background:#fff;color:var(--zx-color-primary-dark);font-size:20rpx;line-height:56rpx}
</style>
