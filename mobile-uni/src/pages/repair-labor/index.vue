<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { onShow } from '@dcloudio/uni-app'

import { getProjectPage, type Project } from '@/api/projectProcess'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatNumber } from '@/domain/businessDisplay'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const PAGE_SIZE = 10
const rows = ref<Project[]>([])
const pageNo = ref(1)
const total = ref(0)
const loading = ref(false)
const error = ref('')
const filters = reactive({ keyword: '' })
const queryPermission = computed(() => decidePermission('project:base:query'))
const canCreate = computed(() => decidePermission('project:repair-labor:create') === 'allowed')
const statuses: Record<string, string> = {
  opened: '已开单', technical_preparing: '技术准备中', technical_confirmed: '技术已确认', pending_dispatch: '待分派',
  dispatched: '已分派', producing: '生产中', pending_acceptance: '待验收', reworking: '返修中', pending_inbound: '待入库',
  partial_inbound: '部分入库', pending_outbound: '待发货', partial_outbound: '部分发货', delivered: '已发货',
  warranty: '售后/质保中', completed: '已完成', cancelled: '已取消', voided: '已作废'
}

const load = async () => {
  if (!await requireSession()) return
  if (queryPermission.value !== 'allowed') {
    rows.value = []; total.value = 0; error.value = '维修项目读取：当前账号没有项目查看权限'
    return
  }
  loading.value = true; error.value = ''
  try {
    const result = await getProjectPage({
      pageNo: pageNo.value,
      pageSize: PAGE_SIZE,
      projectType: 'REPAIR',
      keyword: filters.keyword.trim() || undefined
    })
    rows.value = result.list.filter((item) => item.projectType === 'REPAIR')
    total.value = result.total
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '维修项目读取：加载失败，请重试'
  } finally {
    loading.value = false
  }
}
const search = () => { if (pageNo.value === 1) void load(); else pageNo.value = 1 }
const reset = () => { filters.keyword = ''; search() }
const openDetail = (projectId: string) => navigateTo(`/pages/repair-labor/detail?projectId=${encodeURIComponent(projectId)}`)
const openCreate = (projectId: string) => navigateTo(`/pages/repair-labor/form?projectId=${encodeURIComponent(projectId)}`)

watch(pageNo, () => void load())
onShow(() => void load())
</script>

<template>
  <view class="business-page repair-project-page secondary-page">
    <PageHeader title="维修普通工费" eyebrow="REPAIR LABOR" back />
    <view class="repair-intro zx-card">
      <text class="repair-intro__eyebrow">维修项目</text>
      <text class="repair-intro__title">逐笔登记，累计清晰可查</text>
      <text class="repair-intro__note">费用日期只能选择当天及以后；首批验收提交后，整个项目普通工费锁定。</text>
    </view>
    <view class="filter-card zx-card">
      <label class="form-field"><text>维修项目</text><input v-model="filters.keyword" placeholder="项目名称或编号" confirm-type="search" @confirm="search" /></label>
      <view class="filter-actions"><button class="secondary-action" @click="reset">重置</button><button class="primary-action" @click="search">查询</button></view>
    </view>
    <BusinessState v-if="queryPermission === 'denied'" type="denied" title="无项目查看权限" description="请联系管理员配置项目档案权限。" />
    <BusinessState v-else-if="loading" type="loading" title="维修项目加载中" />
    <BusinessState v-else-if="error" type="error" title="维修项目加载失败" :description="error" @click="load" />
    <BusinessState v-else-if="!rows.length" type="empty" title="暂无维修项目" description="当前筛选条件下没有可查看的维修项目。" />
    <view v-else class="project-list">
      <view class="record-list" v-if="rows.length"><view v-for="item in rows" :key="item.id" class="business-card zx-card">
        <view class="business-card__head"><view class="business-card__copy"><text class="business-card__title">{{ item.projectName }}</text><text class="business-card__sub">{{ item.projectCode }} · {{ item.customerName || '客户信息暂缺' }}</text></view><text class="business-status">{{ statuses[item.status] || item.status }}</text></view>
        <view class="business-grid"><view><text>产品</text><text>{{ item.productName || '—' }}</text></view><view><text>产品数量</text><text>{{ formatNumber(item.productQty) }} {{ item.productUnit || '' }}</text></view></view>
        <view class="business-actions"><button @click="openDetail(item.id)">查看详情</button><button v-if="canCreate" @click="openCreate(item.id)">新增工费</button></view>
      </view></view>
      <BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" />
      <text class="list-end">共 {{ total }} 个维修项目</text>
    </view>
    <view class="empty-gap" />
  </view>
</template>

<style scoped lang="scss">
.repair-project-page{padding-bottom:60rpx}.repair-intro{display:flex;flex-direction:column;gap:7rpx;margin-top:18rpx;padding:28rpx;background:linear-gradient(135deg,#fff8e8 0%,#f0fbf7 100%)}.repair-intro__eyebrow{color:var(--zx-color-warning);font-size:18rpx;font-weight:850;letter-spacing:2rpx}.repair-intro__title{color:var(--zx-color-title);font-size:31rpx;font-weight:900}.repair-intro__note{color:var(--zx-color-muted);font-size:22rpx;line-height:1.55}.filter-card{margin:18rpx 0;padding:24rpx}.filter-card .form-field{margin-top:0}.filter-actions{display:grid;grid-template-columns:1fr 1.5fr;gap:14rpx;margin-top:18rpx}.filter-actions button{height:72rpx;margin:0;border-radius:15rpx;font-size:23rpx;line-height:72rpx}.secondary-action{border:1rpx solid var(--zx-color-border);background:#fff;color:var(--zx-color-primary-dark)}.primary-action{border:0;background:var(--zx-color-primary);color:#fff}.project-list{display:flex;flex-direction:column}.list-end{padding:10rpx 0;color:var(--zx-color-muted);font-size:21rpx;text-align:center}
</style>
