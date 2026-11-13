<script setup lang="ts">
import { computed } from 'vue'
import { customNavigationPadding, navigateBack } from '@/platform/navigation'

const props = withDefaults(defineProps<{
  title: string
  eyebrow?: string
  back?: boolean
  backAction?: () => void
}>(), {
  eyebrow: '',
  back: false
})
const eyebrowNames: Record<string,string> = {
  'CONTRACTS':'合同档案','CONTRACT DETAIL':'合同档案','CUSTOMERS':'客户档案','CUSTOMER PROFILE':'客户档案','CUSTOMER FORM':'客户档案','COST DETAIL':'公司财务','MANUAL COST':'公司财务','COMPANY COST':'公司财务','FREIGHT':'运费管理','FREIGHT DETAIL':'运费管理','FREIGHT FORM':'运费管理','PROCESS':'生产执行','MY PROCESS':'生产执行','PROCESS TASK':'生产执行','PROCESS TEMPLATE':'生产准备','DISPATCH HISTORY':'生产调度','PROJECTS':'项目管理','TECHNICAL':'生产准备','REPAIR LABOR':'维修工费','REPAIR LABOR DETAIL':'维修工费','REPAIR LABOR FORM':'维修工费','WORK REPORT':'现场报工','WORK REPORTS':'现场报工','ACCOUNT PROFILE':'个人中心'
}
const eyebrowLabel = computed(() => eyebrowNames[props.eyebrow] || props.eyebrow)
const navigationPadding = customNavigationPadding(12)

const goBack = async () => {
  if (props.backAction) { props.backAction(); return }
  try {
    await navigateBack()
  } catch {
    uni.reLaunch({ url: '/pages/home/index' })
  }
}
</script>

<template>
  <view class="page-header" :style="navigationPadding">
    <button v-if="back" class="page-header__back zx-pressable" aria-label="返回" @click="goBack">‹</button>
    <view class="page-header__copy">
      <text v-if="eyebrowLabel" class="page-header__eyebrow">{{ eyebrowLabel }}</text>
      <text class="page-header__title">{{ title }}</text>
    </view>
    <slot />
  </view>
</template>

<style scoped>
.page-header {
  display: flex;
  min-height: 120rpx;
  align-items: center;
  gap: 20rpx;
  margin-bottom: 8rpx;
  padding-top: calc(env(safe-area-inset-top) + 12rpx);
}

.page-header__back {
  display: flex;
  width: 64rpx;
  height: 64rpx;
  flex: 0 0 64rpx;
  align-items: center;
  justify-content: center;
  margin: 0;
  padding: 0 0 7rpx;
  border: 0;
  border-radius: 50%;
  background: #fff;
  color: var(--zx-color-title);
  font-size: 48rpx;
  line-height: 1;
}

.page-header__copy {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 3rpx;
}

.page-header__eyebrow {
  color: var(--zx-color-primary);
  font-size: 19rpx;
  font-weight: 500;
  letter-spacing: 1rpx;
}

.page-header__title {
  overflow: hidden;
  color: var(--zx-color-title);
  font-size: 39rpx;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
