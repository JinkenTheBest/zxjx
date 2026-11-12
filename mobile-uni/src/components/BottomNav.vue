<script setup lang="ts">
import AppIcon from '@/components/AppIcon.vue'
import { resetTo } from '@/platform/navigation'
import { decidePermission } from '@/platform/permissions'

defineProps<{ active: 'home' | 'features' | 'reports' | 'profile' }>()

const items = [
  { key: 'home', label: '首页', icon: 'home', url: '/pages/home/index' },
  { key: 'features', label: '功能', icon: 'features', url: '/pages/features/index' },
  { key: 'reports', label: '报工', icon: 'report', url: '/pages/my-processes/index', permission: 'project:work-report:query' },
  { key: 'profile', label: '我的', icon: 'profile', url: '/pages/profile/index' }
] as const

const open = async (item: typeof items[number]) => {
  if ('permission' in item && decidePermission(item.permission) !== 'allowed') {
    uni.showToast({ title: `${item.label}：当前账号没有查看权限`, icon: 'none' })
    return
  }
  await resetTo(item.url)
}
</script>

<template>
  <view class="bottom-nav">
    <button v-for="item in items" :key="item.key" class="bottom-nav__item" :class="{ 'bottom-nav__item--active': active === item.key }" @click="open(item)">
      <view class="bottom-nav__icon"><AppIcon :name="item.icon" /></view>
      <text>{{ item.label }}</text>
    </button>
  </view>
</template>

<style scoped>
.bottom-nav {
  position: fixed;
  z-index: 30;
  bottom: 0;
  left: 50%;
  display: flex;
  width: calc(100% - 56rpx);
  max-width: 520px;
  padding: 14rpx 8rpx calc(12rpx + env(safe-area-inset-bottom));
  border: 1rpx solid var(--zx-color-border);
  border-bottom: 0;
  border-radius: 24rpx 24rpx 0 0;
  background: rgba(255,255,255,.97);
  box-shadow: 0 -14rpx 38rpx rgba(24,52,82,.08);
  transform: translateX(-50%);
}

.bottom-nav__item {
  display: flex;
  height: auto;
  min-height: 72rpx;
  flex: 1;
  align-items: center;
  flex-direction: column;
  gap: 5rpx;
  margin: 0;
  padding: 0;
  border: 0;
  border-radius: 0;
  background: transparent;
  box-shadow: none;
  color: var(--zx-color-muted);
  font-size: 20rpx;
  line-height: 1.2;
}

.bottom-nav__item::after { border: 0; }

.bottom-nav__icon {
  display: flex;
  width: 42rpx;
  height: 36rpx;
  box-sizing: border-box;
  align-items: center;
  justify-content: center;
  padding: 5rpx 8rpx;
  border-radius: 99rpx;
  opacity: .62;
}

.bottom-nav__item--active { color: var(--zx-color-primary-dark); font-weight: 800; }
.bottom-nav__item--active .bottom-nav__icon { background: var(--zx-color-primary-soft); opacity: 1; }
</style>
