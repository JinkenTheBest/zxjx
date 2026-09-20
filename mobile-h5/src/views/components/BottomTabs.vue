<template>
  <van-tabbar
    :model-value="selected"
    role="navigation"
    aria-label="移动端主导航"
    fixed
    class="bottom-tabs"
    active-color="var(--ui-blue-600)"
    inactive-color="var(--ui-text-secondary)"
    safe-area-inset-bottom
  >
    <van-tabbar-item name="home" @click="router.push('/home')" icon="wap-home-o" :aria-current="selected === 'home' ? 'page' : undefined">
      首页
    </van-tabbar-item>
    <van-tabbar-item
      v-if="canOpen('/business/projects')"
      name="project"
      @click="router.push('/business/projects')"
      icon="todo-list-o"
      :aria-current="selected === 'project' ? 'page' : undefined"
    >项目</van-tabbar-item>
    <van-tabbar-item
      v-if="entries.some(entry => entry.group === '申请')"
      name="apply"
      @click="router.push('/applications')"
      icon="gold-coin-o"
      :aria-current="selected === 'apply' ? 'page' : undefined"
    >申请</van-tabbar-item>
    <van-tabbar-item
      v-if="canOpen('/approval/tasks')"
      name="approval"
      @click="router.push('/approval/tasks')"
      icon="passed"
      :aria-current="selected === 'approval' ? 'page' : undefined"
    >审批</van-tabbar-item>
    <van-tabbar-item name="profile" @click="router.push('/profile')" icon="user-o" :aria-current="selected === 'profile' ? 'page' : undefined">我的</van-tabbar-item>
  </van-tabbar>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { TOKEN_KEY, useAuthStore } from '@/stores/auth'
import { availableBusinessEntries } from '@/router/businessMenuCatalog'

defineProps<{
  active?: 'home' | 'process' | 'reports' | 'apply' | 'approval'
}>()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const entries = computed(() => auth.menuOwnerToken === window.localStorage.getItem(TOKEN_KEY)
  ? availableBusinessEntries(auth.businessMenus, auth.businessPermissions) : [])
const canOpen = (path: string) => entries.value.some(entry => entry.path === path)
const selected = computed(() => {
  if (route.path === '/profile') return 'profile'
  if (route.path.startsWith('/approval')) return 'approval'
  if (route.path === '/applications' || route.path === '/applies' || route.path.startsWith('/apply/') || route.path.includes('-applications')) return 'apply'
  if (route.path.startsWith('/business/projects') || route.path.startsWith('/contracts')) return 'project'
  return 'home'
})
</script>

<style scoped>
.bottom-tabs {
  position: fixed;
  right: 0;
  bottom: 0;
  left: 0;
  width: min(100%, 520px);
  margin: 0 auto;
  z-index: 100;
  min-height: 64px;
  border-top: 1px solid var(--ui-border);
  background: rgb(255 255 255 / 98%);
  box-shadow: 0 -10px 28px rgb(14 42 82 / 9%);
  backdrop-filter: blur(14px);
}

.bottom-tabs :deep(.van-tabbar-item) {
  position: relative;
  min-width: 0;
  min-height: 60px;
  padding-top: 5px;
  font-size: 11px;
  font-weight: 600;
  transition:
    color var(--ui-motion-fast) var(--ui-ease-out),
    background-color var(--ui-motion-fast) var(--ui-ease-out);
}

.bottom-tabs :deep(.van-tabbar-item__icon) {
  margin-bottom: 3px;
  font-size: 23px;
}

.bottom-tabs :deep(.van-tabbar-item--active) {
  background: linear-gradient(180deg, rgb(40 120 232 / 7%), transparent 82%);
}

.bottom-tabs :deep(.van-tabbar-item--active::after) {
  position: absolute;
  right: 50%;
  bottom: 2px;
  width: 22px;
  height: 3px;
  border-radius: 999px;
  background: linear-gradient(90deg, var(--ui-gold-400), var(--ui-gold-700));
  content: '';
  transform: translateX(50%);
}

@media (prefers-reduced-motion: reduce) {
  .bottom-tabs :deep(.van-tabbar-item) {
    transition: none;
  }
}
</style>
