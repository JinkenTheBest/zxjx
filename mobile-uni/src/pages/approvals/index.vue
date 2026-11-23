<script setup lang="ts">
import ApprovalStatusBadge from '@/components/ApprovalStatusBadge.vue'
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'

import { approvalAmountLabel, getApprovalPage, isOutsourcingPlanType, type ApprovalMode, type ApprovalTask } from '@/api/applications'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate } from '@/domain/businessDisplay'
import { businessTypeLabel } from '@/domain/businessLabels'
import { requireSession } from '@/platform/pageAccess'
import { navigateTo } from '@/platform/navigation'

const mode = ref<ApprovalMode>('todo')
const rows = ref<ApprovalTask[]>([])
const pageNo = ref(1)
const total = ref(0)
const loading = ref(true)
const error = ref('')
const applicationLabel = (row: ApprovalTask) => {
  const planType = row.planType?.trim().toLowerCase()
  return row.applicationType === 'plan_approval' && (planType === 'purchase' || planType === '采购')
    ? '采购审批' : businessTypeLabel(row.applicationType)
}

const load = async () => {
  if (!await requireSession()) return
  loading.value = true
  error.value = ''
  try {
    const result = await getApprovalPage(mode.value, { pageNo: pageNo.value, pageSize: 10 })
    rows.value = result.list
    total.value = result.total
  } catch (reason) {
    rows.value = []
    total.value = 0
    error.value = reason instanceof Error ? reason.message : '审批中心读取：加载失败，请重试'
  } finally {
    loading.value = false
  }
}
const switchMode = (value: ApprovalMode) => { mode.value = value; pageNo.value = 1; void load() }
const openDetail = (row: ApprovalTask) => navigateTo(`/pages/approvals/detail?processInstanceId=${row.processInstanceId}&taskId=${row.taskId || ''}&mode=${mode.value}`)
onShow(load)
</script>

<template>
  <view class="business-page secondary-page">
    <PageHeader title="我的审批" eyebrow="审批中心" back />
    <view class="approval-tabs"><button :class="{ active: mode === 'todo' }" @click="switchMode('todo')">待我审批</button><button :class="{ active: mode === 'done' }" @click="switchMode('done')">我已审批</button></view>
    <BusinessState v-if="loading" type="loading" title="正在读取审批任务" />
    <BusinessState v-else-if="error" type="error" title="审批列表加载失败" :description="error" />
    <BusinessState v-else-if="!rows.length" type="empty" :title="mode === 'todo' ? '暂无待办审批' : '暂无已办审批'" />
    <view class="record-list" v-else><view v-for="row in rows" :key="`${row.processInstanceId}-${row.taskId || 'done'}`" class="business-card zx-card">
      <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title business-card__title--document">{{ row.applicationNo || '申请单号未填写' }}</text><text class="business-card__sub">{{ row.projectName || applicationLabel(row) }}</text></view><ApprovalStatusBadge :status="row.status" /></view>
      <text v-if="row.taskName" class="approval-task-name">{{ mode === 'done' ? '已办节点' : '当前节点' }}：{{ row.taskName }}</text>
      <view class="business-grid"><view><text>申请类型</text><text>{{ applicationLabel(row) }}</text></view><view><text>申请人</text><text>{{ row.applicantUserName || '—' }}</text></view><view><text>{{ row.applicationType === 'plan_approval' && isOutsourcingPlanType(row.planType) ? '预算金额' : '金额' }}</text><text>{{ approvalAmountLabel(row) }}</text></view><view><text>{{ mode === 'todo' ? '到达时间' : '完成时间' }}</text><text>{{ formatDate(mode === 'todo' ? row.createTime : row.endTime, true) }}</text></view></view>
      <view class="business-actions"><button @click="openDetail(row)">查看审批详情</button></view>
    </view></view>
    <BusinessPager v-model:page="pageNo" :page-size="10" :total="total" @update:page="load" />
  </view>
</template>

<style scoped>
.approval-task-name{display:block;margin-top:16rpx;color:var(--zx-color-muted);font-size:23rpx;line-height:1.6}
.approval-tabs{display:grid;grid-template-columns:1fr 1fr;gap:12rpx;margin:18rpx 0}.approval-tabs button{height:66rpx;margin:0;border:1rpx solid var(--zx-color-border);border-radius:14rpx;background:#fff;color:var(--zx-color-muted);font-size:22rpx;line-height:64rpx}.approval-tabs .active{border-color:var(--zx-color-primary);background:var(--zx-color-primary);color:#fff;font-weight:750}
</style>

