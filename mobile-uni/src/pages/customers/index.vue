<script setup lang="ts">
import FloatingAction from '@/components/FloatingAction.vue'
import { computed, reactive, ref, watch } from 'vue'
import { onShow } from '@dcloudio/uni-app'

import { getCustomerPage, type Customer } from '@/api/customers'
import BusinessPager from '@/components/BusinessPager.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { formatDate, formatNumber } from '@/domain/businessDisplay'
import { formatTaxTotal } from '@/domain/taxAmount'
import { navigateTo } from '@/platform/navigation'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'

const PAGE_SIZE = 10
const rows = ref<Customer[]>([])
const pageNo = ref(1)
const total = ref(0)
const loading = ref(false)
const error = ref('')
const filters = reactive({ customerName: '' })

const queryPermission = computed(() => decidePermission('project:customer:query'))
const canCreate = computed(() => decidePermission('project:customer:create') === 'allowed')
const canUpdate = computed(() => decidePermission('project:customer:update') === 'allowed')

const load = async () => {
  if (!await requireSession()) return
  if (queryPermission.value !== 'allowed') {
    rows.value = []
    total.value = 0
    error.value = '客户列表读取：当前账号没有客户查看权限'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const result = await getCustomerPage({
      pageNo: pageNo.value,
      pageSize: PAGE_SIZE,
      customerName: filters.customerName.trim() || undefined
    })
    rows.value = result.list
    total.value = result.total
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '客户列表读取：加载失败，请重试'
  } finally {
    loading.value = false
  }
}

const search = () => {
  if (pageNo.value === 1) void load()
  else pageNo.value = 1
}
const reset = () => {
  filters.customerName = ''
  search()
}
const openCreate = () => navigateTo('/pages/customers/form')
const openEdit = (id: string) => navigateTo(`/pages/customers/form?id=${encodeURIComponent(id)}`)
const openDetail = (id: string) => navigateTo(`/pages/customers/detail?id=${encodeURIComponent(id)}`)

watch(pageNo, () => void load())
onShow(() => void load())
</script>

<template>
  <view class="business-page customer-page secondary-page">
    <PageHeader title="客户管理" eyebrow="CUSTOMERS" back>
      
    </PageHeader>

    <view class="customer-intro zx-card">
      <text class="customer-intro__label">客户档案</text>
      <text class="customer-intro__title">客户、项目与利润一处查看</text>
      <text class="customer-intro__note">按客户名称检索档案，进入详情可查看所属项目及成本利润。</text>
    </view>

    <view class="filter-card zx-card">
      <label class="form-field">
        <text>客户名称</text>
        <input v-model="filters.customerName" maxlength="255" placeholder="请输入客户名称" confirm-type="search" @confirm="search" />
      </label>
      <view class="filter-actions">
        <button class="secondary-action" @click="reset">重置</button>
        <button class="primary-action" @click="search">查询</button>
      </view>
    </view>

    <BusinessState v-if="queryPermission === 'denied'" type="denied" title="无客户查看权限" description="请联系管理员配置客户管理权限。" />
    <BusinessState v-else-if="loading" type="loading" title="客户列表加载中" />
    <BusinessState v-else-if="error" type="error" title="客户列表加载失败" :description="error" @click="load" />
    <BusinessState v-else-if="!rows.length" type="empty" title="暂无客户" description="当前筛选条件下没有客户档案。" />

    <view v-else class="customer-list">
      <view class="record-list" v-if="rows.length"><view v-for="item in rows" :key="item.id" class="business-card zx-card">
        <view class="business-card__head">
          <view class="business-card__copy">
            <text class="customer-card__eyebrow">客户档案</text>
            <text class="business-card__title">{{ item.customerName }}</text>
            <text class="business-card__sub">客户创建日期 · {{ formatDate(item.customerDate) }}</text>
          </view>
          <text class="business-status">{{ formatNumber(item.projectCount) }} 个项目</text>
        </view>
        <view class="business-grid">
          <view><text>项目成本合计</text><text>{{ formatTaxTotal(item.totalCostAmount) }} 元</text></view>
          <view><text>项目利润合计</text><text>{{ formatTaxTotal(item.profitAmount) }} 元</text></view>
        </view>
        <view class="business-actions">
          <button @click="openDetail(item.id)">详情</button>
          <button v-if="canUpdate" @click="openEdit(item.id)">编辑</button>
        </view>
      </view></view>
      <BusinessPager v-model:page="pageNo" :page-size="PAGE_SIZE" :total="total" />
      <text class="list-end">共 {{ total }} 条客户档案</text>
    </view>
    <view class="empty-gap" />
  <FloatingAction v-if="canCreate" label="新增客户" @click="openCreate" />
  </view>
</template>

<style scoped lang="scss">
.customer-page{padding-bottom:60rpx}.header-action{height:60rpx;margin:0;padding:0 18rpx;border:0;border-radius:16rpx;background:var(--zx-color-primary);color:#fff;font-size:22rpx;line-height:60rpx}.customer-intro{display:flex;flex-direction:column;gap:7rpx;margin-top:18rpx;padding:28rpx;background:linear-gradient(135deg,#fff9eb 0%,#f2fbf8 100%)}.customer-intro__label,.customer-card__eyebrow{color:var(--zx-color-warning);font-size:18rpx;font-weight:850;letter-spacing:2rpx}.customer-intro__title{color:var(--zx-color-title);font-size:31rpx;font-weight:900}.customer-intro__note{color:var(--zx-color-muted);font-size:22rpx;line-height:1.55}.filter-card{margin:18rpx 0;padding:24rpx}.filter-card .form-field{margin-top:0}.filter-actions{display:grid;grid-template-columns:1fr 1.5fr;gap:14rpx;margin-top:18rpx}.filter-actions button{height:72rpx;margin:0;border-radius:15rpx;font-size:23rpx;line-height:72rpx}.secondary-action{border:1rpx solid var(--zx-color-border);background:#fff;color:var(--zx-color-primary-dark)}.primary-action{border:0;background:var(--zx-color-primary);color:#fff}.customer-list{display:flex;flex-direction:column}.customer-card__eyebrow{display:block;margin-bottom:6rpx}.list-end{padding:10rpx 0;color:var(--zx-color-muted);font-size:21rpx;text-align:center}
</style>
