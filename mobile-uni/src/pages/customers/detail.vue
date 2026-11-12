<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { onLoad } from '@dcloudio/uni-app'

import { getCustomer, getCustomerProjectPage, type Customer, type CustomerProject } from '@/api/customers'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { normalizeLongId } from '@/domain/longId'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const PAGE_SIZE = 10
const customerId = ref('')
const detail = ref<Customer>()
const projects = ref<CustomerProject[]>([])
const pageNo = ref(1)
const total = ref(0)
const loading = ref(false)
const projectsLoading = ref(false)
const error = ref('')
const projectError = ref('')
const allowed = computed(() => decidePermission('project:customer:query'))

const projectTypes: Record<string, string> = { PROCESS: '制作', REPAIR: '维修' }
const projectStatuses: Record<string, string> = {
  opened: '已开单', technical_preparing: '技术准备中', technical_confirmed: '技术已确认', pending_dispatch: '待分派',
  dispatched: '已分派', producing: '生产中', pending_acceptance: '待验收', reworking: '返修中', pending_inbound: '待入库',
  partial_inbound: '部分入库', pending_outbound: '待发货', partial_outbound: '部分发货', delivered: '已发货',
  warranty: '售后/质保中', completed: '已完成', cancelled: '已取消', voided: '已作废'
}

const loadDetail = async () => {
  loading.value = true
  error.value = ''
  try {
    detail.value = await getCustomer(customerId.value)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '客户详情读取：加载失败，请重试'
  } finally {
    loading.value = false
  }
}

const loadProjects = async () => {
  projectsLoading.value = true
  projectError.value = ''
  try {
    const result = await getCustomerProjectPage({ customerId: customerId.value, pageNo: pageNo.value, pageSize: PAGE_SIZE })
    projects.value = result.list
    total.value = result.total
  } catch (reason) {
    projectError.value = reason instanceof Error ? reason.message : '客户所属项目读取：加载失败，请重试'
  } finally {
    projectsLoading.value = false
  }
}

const load = async () => {
  if (!await requireSession()) return
  if (!customerId.value) {
    error.value = '客户详情读取：缺少有效客户编号'
    return
  }
  if (allowed.value !== 'allowed') {
    error.value = '客户详情读取：当前账号没有客户查看权限'
    return
  }
  await Promise.all([loadDetail(), loadProjects()])
}

const openProject = async (id: string) => {
  try { await navigateTo(`/pages/projects/detail?id=${encodeURIComponent(id)}`) }
  catch { projectError.value = '项目详情页面打开失败，请重试' }
}

watch(pageNo, () => void loadProjects())
onLoad((query) => {
  customerId.value = normalizeLongId(query?.id) || ''
  void load()
})
</script>

<template>
  <view class="business-page customer-detail-page secondary-page">
    <PageHeader title="客户详情" eyebrow="CUSTOMER PROFILE" back />
    <BusinessState v-if="allowed === 'denied'" type="denied" title="无客户查看权限" :description="error" />
    <BusinessState v-else-if="loading" type="loading" title="客户详情加载中" />
    <BusinessState v-else-if="error && !detail" type="error" title="客户详情加载失败" :description="error" @click="loadDetail" />

    <template v-if="detail">
      <view class="customer-hero zx-card">
        <text class="customer-hero__eyebrow">客户档案</text>
        <text class="customer-hero__title">{{ detail.customerName }}</text>
        <text class="customer-hero__date">客户创建日期 · {{ formatDate(detail.customerDate) }}</text>
      </view>
      <view class="summary-grid">
        <view class="summary-card zx-card"><text>订单数（项目数）</text><text class="data-value">{{ formatNumber(detail.projectCount) }}</text></view>
        <view class="summary-card zx-card"><text>项目成本合计</text><text class="data-value">{{ formatNumber(detail.totalCostAmount) }} 元</text></view>
        <view class="summary-card zx-card"><text>项目利润合计</text><text class="data-value">{{ formatNumber(detail.profitAmount) }} 元</text></view>
      </view>
      <text class="section-note">利润沿用已收金额减项目成本，按当前所属项目汇总。</text>
    </template>

    <view class="section-heading"><view><text>客户项目</text><text class="data-value">所属项目</text></view><text>共 {{ total }} 个</text></view>
    <BusinessState v-if="projectsLoading" type="loading" title="所属项目加载中" />
    <BusinessState v-else-if="projectError" type="error" title="所属项目加载失败" :description="projectError" @click="loadProjects" />
    <BusinessState v-else-if="!projects.length" type="empty" title="暂无所属项目" description="该客户当前没有关联项目。" />
    <view v-else class="project-list">
      <view class="record-list" v-if="projects.length"><view v-for="project in projects" :key="project.id" class="business-card zx-card">
        <view class="business-card__head">
          <view class="business-card__copy"><text class="project-name-label">项目名称</text><text class="business-card__title">{{ project.projectName }}</text><text class="business-card__sub">项目编号 · {{ project.projectCode }}</text></view>
          <text class="business-status">{{ projectStatuses[project.status] || project.status }}</text>
        </view>
        <view class="detail-list project-fields">
          <view class="detail-row"><text>项目类型</text><text>{{ projectTypes[project.projectType] || project.projectType }}</text></view>
          <view class="detail-row"><text>产品名称</text><text>{{ project.productName || '—' }}</text></view>
          <view class="detail-row"><text>数量</text><text>{{ formatNumber(project.productQty) }} {{ project.productUnit || '' }}</text></view>
          <view class="detail-row"><text>成本</text><text>{{ formatNumber(project.totalCostAmount) }} 元</text></view>
          <view class="detail-row"><text>已收</text><text>{{ formatNumber(project.receivedAmount) }} 元</text></view>
          <view class="detail-row"><text>利润</text><text>{{ formatNumber(project.profitAmount) }} 元</text></view>
        </view>
        <view class="business-actions"><button @click="openProject(project.id)">查看项目详情</button></view>
      </view></view>
      <BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" />
    </view>
    <view class="empty-gap" />
  </view>
</template>

<style scoped lang="scss">
.customer-detail-page{padding-bottom:60rpx}.customer-hero{display:flex;flex-direction:column;margin-top:18rpx;padding:30rpx;background:linear-gradient(135deg,#fff9eb 0%,#f0fbf7 100%)}.customer-hero__eyebrow,.section-heading>view>text{color:var(--zx-color-warning);font-size:18rpx;font-weight:850;letter-spacing:2rpx}.customer-hero__title{margin-top:8rpx;overflow:hidden;color:var(--zx-color-title);font-size:36rpx;font-weight:900;text-overflow:ellipsis;white-space:nowrap}.customer-hero__date{margin-top:8rpx;color:var(--zx-color-muted);font-size:22rpx}.summary-grid{display:grid;grid-template-columns:1fr 1fr;gap:14rpx;margin-top:16rpx}.summary-card{display:flex;min-width:0;flex-direction:column;gap:8rpx;padding:22rpx}.summary-card:first-child{grid-column:1/-1}.summary-card text{color:var(--zx-color-muted);font-size:21rpx}.summary-card .data-value{overflow:hidden;color:var(--zx-color-title);font-size:29rpx;text-overflow:ellipsis;white-space:nowrap}.section-heading{display:flex;align-items:flex-end;justify-content:space-between;gap:20rpx;margin:30rpx 0 16rpx}.section-heading>view{display:flex;flex-direction:column;gap:4rpx}.section-heading .data-value{color:var(--zx-color-title);font-size:31rpx}.section-heading>text{color:var(--zx-color-muted);font-size:21rpx}.project-list{display:flex;flex-direction:column}.project-name-label{display:block;margin-bottom:4rpx;color:var(--zx-color-muted);font-size:19rpx}.project-fields{margin-top:18rpx;padding:0;background:#f8fafc}.project-fields .detail-row{padding:15rpx 4rpx}.project-fields .detail-row text:first-child{flex-basis:130rpx}
</style>
