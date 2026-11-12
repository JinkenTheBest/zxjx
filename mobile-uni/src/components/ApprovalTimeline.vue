<script setup lang="ts">
import type { ApprovalNode } from '@/api/applications'
import { approvalStatusLabel } from '@/domain/approvalDisplay'
import { formatDate } from '@/domain/businessDisplay'

withDefaults(defineProps<{ nodes?: ApprovalNode[]; status?: number; started?: boolean }>(), { started: undefined })
</script>

<template>
  <view class="form-card zx-card approval-timeline">
    <view class="timeline-heading"><text class="form-card__title">审批流程</text><text v-if="started !== false">{{ approvalStatusLabel(status) }}</text></view>
    <text v-if="started === false" class="timeline-empty">尚未发起审批流程，提交审批后显示实际节点。</text>
    <text v-else-if="!nodes?.length" class="timeline-empty">暂无审批节点信息，请刷新详情重试。</text>
    <view v-for="(node, index) in started === false ? [] : nodes" :key="`${node.id}-${index}`" class="timeline-node" :class="{ 'is-current': node.status === 0 || node.status === 1 || node.status === 7, 'is-done': node.status === 2 }">
      <view class="timeline-dot" />
      <view class="timeline-node__head"><text>{{ node.name || '节点名称未提供' }}</text><text class="timeline-status">{{ approvalStatusLabel(node.status) }}</text></view>
      <view v-for="(task, taskIndex) in node.tasks" :key="task.id || taskIndex" class="timeline-person">
        <text>办理人：{{ task.assigneeUser?.nickname || '未记录' }}<text v-if="task.assigneeUser?.deptName"> · {{ task.assigneeUser.deptName }}</text></text>
        <text v-if="task.ownerUser">任务归属人：{{ task.ownerUser.nickname || '未记录' }}</text>
        <text>办理状态：{{ approvalStatusLabel(task.status) }}</text>
        <text v-if="task.reason" class="timeline-reason">意见：{{ task.reason }}</text>
      </view>
      <text v-if="node.candidateUsers?.length" class="timeline-candidates">候选办理人：{{ node.candidateUsers.map(user => user.nickname || '名称未提供').join('、') }}</text>
      <text v-else-if="!node.tasks?.length" class="timeline-candidates">{{ node.nodeType === 1 ? '流程结束节点' : '办理人待确定' }}</text>
      <text v-if="node.startTime != null && node.startTime !== ''" class="timeline-time">到达：{{ formatDate(node.startTime, true) }}</text>
      <text v-if="node.endTime != null && node.endTime !== ''" class="timeline-time">完成：{{ formatDate(node.endTime, true) }}</text>
    </view>
  </view>
</template>

<style scoped>
.timeline-heading{display:flex;align-items:baseline;justify-content:space-between;gap:20rpx;margin-bottom:28rpx}.timeline-heading>text:last-child{font-size:22rpx;color:var(--zx-color-primary)}.timeline-heading .form-card__title{margin:0}.timeline-node{position:relative;margin-left:10rpx;padding:0 0 32rpx 30rpx;border-left:2rpx solid var(--zx-color-border)}.timeline-node:last-child{padding-bottom:0;border-left-color:transparent}.timeline-dot{position:absolute;left:-8rpx;top:8rpx;width:14rpx;height:14rpx;border-radius:50%;background:#bcc9c3}.is-done .timeline-dot{background:var(--zx-color-primary)}.is-current .timeline-dot{background:#c88922;box-shadow:0 0 0 7rpx #fbefda}.timeline-node__head{display:flex;flex-wrap:wrap;justify-content:space-between;gap:10rpx;margin-bottom:12rpx;color:var(--zx-color-title);font-size:25rpx;font-weight:600}.timeline-status{font-size:21rpx;font-weight:400;color:var(--zx-color-muted)}.is-current .timeline-status{color:#a66a12}.is-done .timeline-status{color:var(--zx-color-primary)}.timeline-person{display:flex;flex-direction:column;gap:8rpx;margin-top:12rpx;font-size:23rpx;line-height:1.6;color:var(--zx-color-title)}.timeline-reason{white-space:pre-wrap;overflow-wrap:anywhere}.timeline-time,.timeline-candidates,.timeline-empty{display:block;margin-top:10rpx;font-size:21rpx;line-height:1.6;color:var(--zx-color-muted)}
</style>
