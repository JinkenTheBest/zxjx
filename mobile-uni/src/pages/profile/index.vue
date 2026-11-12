<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'

import BottomNav from '@/components/BottomNav.vue'
import BusinessState from '@/components/BusinessState.vue'
import PageHeader from '@/components/PageHeader.vue'
import { getUserProfile, type UserProfileResponse } from '@/api/auth'
import { requireSession } from '@/platform/pageAccess'
import { resetTo } from '@/platform/navigation'
import { logoutAccount } from '@/stores/auth'

const profile = ref<UserProfileResponse>()
const loading = ref(true)
const error = ref('')
const logoutLoading = ref(false)

const display = (value: unknown) => value === undefined || value === null || value === '' ? '—' : String(value)
const displayDateTime = (value: string | number | undefined) => {
  if (value === undefined || value === '') return '—'
  const normalized = typeof value === 'string' && /^\d{11,}$/.test(value) ? Number(value) : value
  const date = new Date(normalized)
  if (Number.isNaN(date.getTime())) return '日期异常'
  const pad = (number: number) => String(number).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}
const names = (items?: Array<{ name?: string }>) => (items || []).map((item) => item.name).filter(Boolean).join('、') || '—'
const sexText = (sex?: number) => sex === 1 ? '男' : sex === 2 ? '女' : '—'

const load = async () => {
  if (!await requireSession()) return
  loading.value = true
  error.value = ''
  try {
    profile.value = await getUserProfile()
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '个人信息读取：加载失败，请重试'
  } finally {
    loading.value = false
  }
}

const logout = () => {
  if (logoutLoading.value) return
  uni.showModal({
    title: '确认退出登录',
    content: '退出后需要重新登录。',
    success: async ({ confirm }) => {
      if (!confirm) return
      logoutLoading.value = true
      const warning = await logoutAccount()
      if (warning) uni.showToast({ title: '退出服务暂不可用，已结束本地登录', icon: 'none' })
      await resetTo('/pages/login/index')
      logoutLoading.value = false
    }
  })
}

onShow(load)
</script>

<template>
  <view class="profile-page">
    <PageHeader title="个人中心" eyebrow="ACCOUNT PROFILE" />
    <BusinessState v-if="loading" type="loading" title="个人信息加载中" />
    <BusinessState v-else-if="error" type="error" title="个人信息加载失败" :description="error" />
    <template v-else-if="profile">
      <view class="profile-hero zx-card">
        <view class="profile-avatar">{{ (profile.nickname || profile.username).slice(0, 1) }}</view>
        <view class="profile-main"><text class="profile-name">{{ profile.nickname || profile.username }}</text><text class="profile-account">账号 {{ profile.username }}</text></view>
      </view>
      <view class="profile-card zx-card">
        <view class="profile-card__heading">组织信息</view>
        <view class="profile-row"><text>部门</text><text>{{ display(profile.dept?.name) }}</text></view>
        <view class="profile-row"><text>岗位</text><text>{{ names(profile.posts) }}</text></view>
        <view class="profile-row"><text>角色</text><text>{{ names(profile.roles) }}</text></view>
      </view>
      <view class="profile-card zx-card">
        <view class="profile-card__heading">账号信息</view>
        <view class="profile-row"><text>性别</text><text>{{ sexText(profile.sex) }}</text></view>
        <view class="profile-row"><text>手机</text><text>{{ display(profile.mobile) }}</text></view>
        <view class="profile-row"><text>邮箱</text><text>{{ display(profile.email) }}</text></view>
        <view class="profile-row"><text>最近登录</text><text>{{ displayDateTime(profile.loginDate) }}</text></view>
        <view class="profile-row"><text>登录IP</text><text>{{ display(profile.loginIp) }}</text></view>
      </view>
      <button class="logout-button zx-pressable" :loading="logoutLoading" @click="logout">退出登录</button>
    </template>
    <view class="page-bottom-space"></view>
    <BottomNav active="profile" />
  </view>
</template>

<style scoped>
.profile-page{min-height:100vh;padding:0 28rpx;background:var(--zx-color-canvas)}.profile-hero{display:flex;align-items:center;gap:22rpx;margin-top:20rpx;padding:30rpx}.profile-avatar{display:flex;width:92rpx;height:92rpx;flex:0 0 92rpx;align-items:center;justify-content:center;border-radius:28rpx;background:linear-gradient(145deg,var(--zx-color-primary),#28aa8c);color:#fff;font-size:36rpx;font-weight:900}.profile-main{display:flex;min-width:0;flex:1;flex-direction:column;gap:7rpx}.profile-name{overflow:hidden;color:var(--zx-color-title);font-size:34rpx;font-weight:900;text-overflow:ellipsis;white-space:nowrap}.profile-account{color:var(--zx-color-muted);font-size:22rpx}.profile-card{margin-top:22rpx;padding:28rpx}.profile-card__heading{padding-bottom:18rpx;border-bottom:1rpx solid var(--zx-color-border);color:var(--zx-color-title);font-size:28rpx;font-weight:900}.profile-row{display:flex;align-items:flex-start;justify-content:space-between;gap:28rpx;padding:21rpx 0;border-bottom:1rpx solid #edf1f5;font-size:24rpx}.profile-row:last-child{border-bottom:0}.profile-row text:first-child{flex:0 0 130rpx;color:var(--zx-color-muted)}.profile-row text:last-child{min-width:0;flex:1;color:var(--zx-color-title);font-weight:600;text-align:right;overflow-wrap:anywhere}.logout-button{width:100%;height:86rpx;margin-top:26rpx;border:1rpx solid rgba(199,68,68,.3);border-radius:20rpx;background:#fff;color:var(--zx-color-danger);font-size:27rpx;font-weight:800;line-height:84rpx}.page-bottom-space{height:calc(132rpx + env(safe-area-inset-bottom))}
</style>
