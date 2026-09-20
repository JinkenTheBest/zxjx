<template>
  <div class="app-shell" data-app-shell @click="openDatePicker">
    <a class="skip-link" href="#main-content">跳转到主内容</a>
    <RouterView v-slot="{ Component }">
      <component :is="Component" id="main-content" role="main" />
    </RouterView>
    <BottomTabs v-if="showBusinessNavigation" />
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { showFailToast } from 'vant'
import BottomTabs from '@/views/components/BottomTabs.vue'
import { businessMenuCatalog } from '@/router/businessMenuCatalog'

const route = useRoute()
const openDatePicker = (event: MouseEvent) => {
  if (event.defaultPrevented || !(event.target instanceof Element)) return
  const input = event.target.closest('input[type="date"]')
    ?? event.target.closest('.van-field')?.querySelector('input[type="date"]')
  if (!(input instanceof HTMLInputElement) || input.matches(':disabled') || input.readOnly) return
  input.focus()
  // 不支持 showPicker 的浏览器继续使用原生日期控件默认交互。
  if (typeof input.showPicker !== 'function') return
  try {
    input.showPicker()
    event.preventDefault()
  } catch {
    showFailToast('无法打开日期选择器，请点击日历图标或直接输入日期')
  }
}

// 既有页面自带导航；新业务列表统一挂载，表单和详情保留各自操作栏。
const pagesWithOwnNavigation = new Set(['/contracts', '/work-reports', '/approval/tasks', '/ai/insights'])
const showBusinessNavigation = computed(() => ['/home', '/features', '/applications'].includes(route.path)
  || businessMenuCatalog.some(entry => entry.path === route.path
    && !pagesWithOwnNavigation.has(entry.path)))
</script>

<style>
.app-shell:has(> .bottom-tabs) #main-content {
  padding-bottom: calc(160px + env(safe-area-inset-bottom));
}
.app-shell:has(.mobile-business-form-page) > .bottom-tabs {
  display: none;
}
</style>
