<script setup lang="ts">
import { computed, ref } from 'vue'
import { onHide, onShow, onUnload } from '@dcloudio/uni-app'

import { getApprovalTodoTotal } from '@/api/workbench'
import BottomNav from '@/components/BottomNav.vue'
import AcceptancePendingBadge from '@/components/AcceptancePendingBadge.vue'
import AppIcon from '@/components/AppIcon.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { availableRoutedBusinessEntries, type RoutedBusinessEntry } from '@/domain/businessMenuCatalog'
import { requireSession } from '@/platform/pageAccess'
import { navigateTo } from '@/platform/navigation'
import { authState, refreshAuth } from '@/stores/auth'

const keyword = ref('')
const loading = ref(true)
const error = ref('')
const approvalEntry = 'project/approval/index'
const approvalTodo = ref<number | '?'>()
const entries = computed(() => availableRoutedBusinessEntries(authState.menus, authState.permissions))
let approvalRequest = 0
const groups = computed(() => {
  const normalized = keyword.value.trim()
  const result: Array<{ name: string; entries: RoutedBusinessEntry[] }> = []
  for (const entry of entries.value) {
    if (normalized && !`${entry.title}${entry.group}`.includes(normalized)) continue
    const group = result.find((item) => item.name === entry.group)
    if (group) group.entries.push(entry)
    else result.push({ name: entry.group, entries: [entry] })
  }
  return result
})

const loadApprovalTodo = async (request: number) => {
  if (request !== approvalRequest || !entries.value.some((entry) => entry.component === approvalEntry)) return
  const token = authState.token
  const isCurrent = () => request === approvalRequest && token === authState.token
  try {
    const { total } = await getApprovalTodoTotal()
    if (!Number.isSafeInteger(total) || total < 0) throw new Error('待办审批统计：服务返回的数量无效')
    if (isCurrent()) approvalTodo.value = total
  } catch (reason) {
    if (isCurrent()) {
      approvalTodo.value = '?'
      console.error('待办审批统计：读取失败', reason)
    }
  }
}

const load = async () => {
  const request = ++approvalRequest
  approvalTodo.value = undefined
  if (!await requireSession()) return
  loading.value = true
  error.value = ''
  try {
    await refreshAuth()
    void loadApprovalTodo(request)
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '功能读取：读取失败，请重试'
  } finally {
    loading.value = false
  }
}

const open = async (entry: RoutedBusinessEntry) => navigateTo(entry.route)

onShow(load)
const clearApprovalTodo = () => {
  approvalRequest++
  approvalTodo.value = undefined
}
onHide(clearApprovalTodo)
onUnload(clearApprovalTodo)
</script>

<template>
  <view class="features-page">
    <view class="zx-page-shell">
      <PageHeader title="全部功能" eyebrow="业务导航" />
      <view class="search-box"><text class="search-box__label">搜索</text><input v-model="keyword" placeholder="输入功能名称" /></view>
      <BusinessState v-if="loading" type="loading" title="功能加载中" description="正在同步当前账号的菜单与权限。" />
      <BusinessState v-else-if="error" type="error" title="功能加载失败" :description="error" />
      <BusinessState v-else-if="!groups.length" type="empty" title="没有匹配功能" description="请调整搜索词，或联系管理员核对账号权限。" />
      <view v-for="group in groups" v-else :key="group.name" class="feature-group">
        <view class="feature-group__title"><view><view class="feature-group__mark"></view><text>{{ group.name }}</text></view><text>{{ group.entries.length }} 项</text></view>
        <view class="feature-grid">
          <button v-for="entry in group.entries" :key="entry.component" class="feature-card zx-card zx-pressable" @click="open(entry)">
            <view class="feature-card__icon"><AppIcon :name="entry.icon" /></view><text class="feature-card__name">{{ entry.title }}</text><text class="feature-card__arrow">›</text><AcceptancePendingBadge v-if="entry.component === 'project/quality/acceptanceapplication/index'" />
            <text
              v-if="entry.component === approvalEntry && approvalTodo"
              class="approval-todo-badge"
              :class="{ 'approval-todo-badge--failed': approvalTodo === '?' }"
              :aria-label="approvalTodo === '?' ? '待我审批数量暂不可用' : `待我审批 ${approvalTodo} 项`"
            >{{ approvalTodo === '?' ? '?' : approvalTodo > 99 ? '99+' : approvalTodo }}</text>
          </button>
        </view>
      </view>
      <view class="page-bottom-space"></view>
    </view>
    <BottomNav active="features" />
  </view>
</template>

<style scoped>
.features-page{min-height:100vh;padding:0 28rpx;background:radial-gradient(circle at 12% 0,rgba(19,138,114,.08),transparent 24%),var(--zx-color-canvas)}.search-box{display:flex;align-items:center;gap:16rpx;height:84rpx;margin:18rpx 0 30rpx;padding:0 20rpx;border:1rpx solid var(--zx-color-border);border-radius:21rpx;background:rgba(255,255,255,.92);box-shadow:0 8rpx 24rpx rgba(24,52,82,.04)}.search-box__label{padding:7rpx 13rpx;border-radius:99rpx;background:var(--zx-color-primary-soft);color:var(--zx-color-primary-dark);font-size:19rpx;font-weight:700}.search-box input{min-width:0;flex:1;color:var(--zx-color-title);font-size:24rpx}.feature-group{margin-top:32rpx}.feature-group__title{display:flex;align-items:center;justify-content:space-between;margin:0 4rpx 17rpx;color:var(--zx-color-title);font-size:28rpx;font-weight:900}.feature-group__title>view{display:flex;align-items:center;gap:11rpx}.feature-group__mark{width:7rpx;height:26rpx;border-radius:99rpx;background:linear-gradient(180deg,var(--zx-color-primary),#4bbba3)}.feature-group__title>text{color:var(--zx-color-muted);font-size:20rpx;font-weight:500}.feature-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16rpx}.feature-card{display:flex;min-height:98rpx;align-items:center;gap:12rpx;margin:0;padding:15rpx 16rpx;text-align:left}.feature-card__icon{display:flex;width:54rpx;height:54rpx;box-sizing:border-box;align-items:center;justify-content:center;flex:0 0 auto;padding:10rpx;border-radius:17rpx;background:linear-gradient(145deg,var(--zx-color-primary-soft),#dff3ee)}.feature-card__name{min-width:0;flex:1;overflow:hidden;color:var(--zx-color-title);font-size:21rpx;font-weight:750;text-overflow:ellipsis;white-space:nowrap}.feature-card__arrow{color:#9aabba;font-size:28rpx;font-weight:400}.page-bottom-space{height:calc(132rpx + env(safe-area-inset-bottom))}@media(max-width:359px){.feature-grid{grid-template-columns:1fr}}
</style>

<style scoped>
.feature-card { position: relative; }
.approval-todo-badge {
  position: absolute;
  z-index: 1;
  top: 8rpx;
  right: 10rpx;
  display: flex;
  min-width: 32rpx;
  height: 32rpx;
  box-sizing: border-box;
  align-items: center;
  justify-content: center;
  padding: 0 7rpx;
  border: 2rpx solid #fff;
  border-radius: 99rpx;
  background: #e5484d;
  color: #fff;
  font-size: 19rpx;
  font-weight: 700;
  line-height: 1;
}
.approval-todo-badge--failed { background: #b7791f; }
</style>
