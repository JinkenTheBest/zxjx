<script setup lang="ts">
import FloatingAction from '@/components/FloatingAction.vue'
import { computed, ref, watch } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'

import { getProject, getRepairLaborPage, getRepairLaborSummary, type Project, type RepairLaborRow, type RepairLaborSummary } from '@/api/projectProcess'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate } from '@/domain/businessDisplay'
import { effectiveAmount, formatTaxDetail, formatTaxTotal } from '@/domain/taxAmount'
import { normalizeLongId } from '@/domain/longId'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const PAGE_SIZE = 10
const projectId = ref('')
const project = ref<Project>()
const summary = ref<RepairLaborSummary>()
const rows = ref<RepairLaborRow[]>([])
const pageNo = ref(1)
const total = ref(0)
const loading = ref(false)
const error = ref('')
const queryPermission = computed(() => decidePermission('project:base:query'))
const canCreate = computed(() => decidePermission('project:repair-labor:create') === 'allowed' && Boolean(summary.value) && !summary.value?.locked)

const loadRecords = async () => {
  const result = await getRepairLaborPage(projectId.value, pageNo.value, PAGE_SIZE)
  rows.value = result.list
  total.value = result.total
}
const load = async () => {
  if (!await requireSession()) return
  if (!projectId.value) { error.value = '维修普通工费查询：缺少有效项目编号'; return }
  if (queryPermission.value !== 'allowed') { error.value = '维修普通工费查询：当前账号没有项目查看权限'; return }
  loading.value = true; error.value = ''
  try {
    const item = await getProject(projectId.value)
    if (item.projectType !== 'REPAIR') throw new Error('维修普通工费查询：只允许查看维修项目')
    project.value = item
    const [summaryResult] = await Promise.all([getRepairLaborSummary(projectId.value), loadRecords()])
    summary.value = summaryResult
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '维修普通工费查询：加载失败，请重试'
  } finally {
    loading.value = false
  }
}
const openCreate = () => navigateTo(`/pages/repair-labor/form?projectId=${encodeURIComponent(projectId.value)}`)

watch(pageNo, async () => {
  if (!projectId.value) return
  loading.value = true; error.value = ''
  try { await loadRecords() }
  catch (reason) { error.value = reason instanceof Error ? reason.message : '维修普通工费记录读取：加载失败，请重试' }
  finally { loading.value = false }
})
onLoad((query) => { projectId.value = normalizeLongId(query?.projectId) || '' })
onShow(() => void load())
</script>

<template>
  <view class="business-page repair-detail-page secondary-page">
    <PageHeader title="工费详情" eyebrow="REPAIR LABOR DETAIL" back>
      
    </PageHeader>
    <BusinessState v-if="queryPermission === 'denied'" type="denied" title="无项目查看权限" :description="error" />
    <BusinessState v-else-if="loading && !project" type="loading" title="维修普通工费加载中" />
    <BusinessState v-else-if="error && !project" type="error" title="维修普通工费加载失败" :description="error" @click="load" />
    <template v-if="project">
      <view class="project-hero zx-card"><text class="project-hero__eyebrow">维修项目</text><text class="project-hero__label">项目名称</text><text class="project-hero__title">{{ project.projectName }}</text><text class="project-hero__code">项目编号 · {{ project.projectCode }}</text></view>
      <view class="summary-grid">
        <view class="summary-card zx-card"><text>普通工费累计</text><text class="data-value">{{ formatTaxTotal(summary?.totalAmount) }} 元</text></view>
        <view class="summary-card zx-card"><text>录入状态</text><text class="data-value" :class="{ locked: summary?.locked }">{{ summary?.locked ? '已锁定' : '可继续录入' }}</text></view>
      </view>
      <view class="rule-note" :class="{ 'rule-note--locked': summary?.locked }">
        {{ summary?.locked ? (summary.lockReason || '首次验收已提交，整个项目普通工费已锁定。') : '费用日期用于归属月份；普通工费与返工费用分别记录。' }}
        <text v-if="summary?.locked">返工工费仍在返工记录中按权限单独登记。</text>
      </view>
      <view class="section-heading"><view><text>费用明细</text><text class="data-value">工费记录</text></view><text>共 {{ total }} 条</text></view>
      <BusinessState v-if="error" type="error" title="工费记录加载失败" :description="error" @click="load" />
      <BusinessState v-else-if="loading" type="loading" title="工费记录加载中" />
      <BusinessState v-else-if="!rows.length" type="empty" title="暂无普通工费记录" description="有录入权限且未锁定时，可新增普通工费。" />
      <view v-else class="record-list">
        <view v-for="row in rows" :key="row.id" class="record-card zx-card">
          <view class="record-card__amount"><text>有效工费</text><text class="data-value">{{ formatTaxDetail(effectiveAmount(row.amount, row.netAmount)) }}</text></view>
          <view class="detail-list record-fields">
            <view class="detail-row"><text>含税工费</text><text>{{ formatTaxDetail(row.amount) }}</text></view>
            <view class="detail-row"><text>税率</text><text>{{ formatTaxDetail(row.taxRate, '%') }}</text></view>
            <view class="detail-row"><text>税后工费</text><text>{{ formatTaxDetail(row.netAmount) }}</text></view>
          </view>
          <view class="detail-list record-fields"><view class="detail-row"><text>部门</text><text>{{ row.ownerDeptName || (row.ownerDeptId ? '名称不可用' : '历史未记录') }}</text></view><view class="detail-row"><text>负责人</text><text>{{ row.ownerUserName || (row.ownerUserId ? '名称不可用' : '历史未记录') }}</text></view></view>
          <view class="detail-list record-fields"><view class="detail-row"><text>费用日期</text><text>{{ formatDate(row.feeDate) }}</text></view><view class="detail-row"><text>记录人</text><text>{{ row.operatorName || '名称不可用' }}</text></view><view class="detail-row"><text>记录时间</text><text>{{ formatDate(row.createTime, true) }}</text></view></view>
        </view>
        <BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" />
      </view>
    </template>
    <view class="empty-gap" />
  <FloatingAction v-if="canCreate" label="新增工费" @click="openCreate" />
  </view>
</template>

<style scoped lang="scss">
.repair-detail-page{padding-bottom:60rpx}.header-action{height:60rpx;margin:0;padding:0 17rpx;border:0;border-radius:16rpx;background:var(--zx-color-primary);color:#fff;font-size:21rpx;line-height:60rpx}.project-hero{display:flex;flex-direction:column;gap:7rpx;margin-top:18rpx;padding:28rpx;background:linear-gradient(135deg,#fff8e8 0%,#f0fbf7 100%)}.project-hero__eyebrow,.section-heading>view>text{color:var(--zx-color-warning);font-size:18rpx;font-weight:850;letter-spacing:2rpx}.project-hero__label{margin-top:4rpx;color:var(--zx-color-muted);font-size:19rpx}.project-hero__title{overflow:hidden;color:var(--zx-color-title);font-size:34rpx;font-weight:900;text-overflow:ellipsis;white-space:nowrap}.project-hero__code{color:var(--zx-color-muted);font-size:22rpx}.summary-grid{display:grid;grid-template-columns:1.35fr 1fr;gap:14rpx;margin-top:16rpx}.summary-card{display:flex;min-width:0;flex-direction:column;gap:8rpx;padding:22rpx}.summary-card text{color:var(--zx-color-muted);font-size:21rpx}.summary-card .data-value{overflow:hidden;color:var(--zx-color-title);font-size:28rpx;text-overflow:ellipsis;white-space:nowrap}.summary-card .data-value.locked{color:var(--zx-color-danger)}.rule-note{margin-top:16rpx;padding:20rpx;border-radius:17rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:22rpx;line-height:1.55}.rule-note text{display:block;margin-top:6rpx}.rule-note--locked{background:var(--zx-color-warning-soft);color:#8c5700}.section-heading{display:flex;align-items:flex-end;justify-content:space-between;gap:20rpx;margin:30rpx 0 16rpx}.section-heading>view{display:flex;flex-direction:column;gap:4rpx}.section-heading .data-value{color:var(--zx-color-title);font-size:31rpx}.section-heading>text{color:var(--zx-color-muted);font-size:21rpx}.record-list{display:flex;flex-direction:column}.record-card{margin-bottom:16rpx;padding:24rpx}.record-card__amount{display:flex;align-items:baseline;justify-content:space-between;gap:20rpx}.record-card__amount text{color:var(--zx-color-muted);font-size:21rpx}.record-card__amount .data-value{min-width:0;overflow-wrap:anywhere;text-align:right;color:var(--zx-color-title);font-size:31rpx}.record-fields{margin-top:16rpx;padding:0}.record-fields .detail-row{padding:14rpx 0}
</style>
