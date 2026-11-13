<script setup lang="ts">
import { computed, ref } from 'vue'
import BusinessState from '@/components/BusinessState.vue'
import { customNavigationPadding } from '@/platform/navigation'

type DemoState = 'normal' | 'loading' | 'empty' | 'error' | 'denied' | 'submitting'
type DemoSection = 'workbench' | 'process' | 'report' | 'approval'

const activeSection = ref<DemoSection>('workbench')
const activeState = ref<DemoState>('normal')
const reportQuantity = ref('12')
const supplementalExpanded = ref(false)
const navigationPadding = customNavigationPadding(28)

const sections: Array<{ key: DemoSection; label: string; index: string }> = [
  { key: 'workbench', label: '工作台', index: '01' },
  { key: 'process', label: '工序', index: '02' },
  { key: 'report', label: '报工', index: '03' },
  { key: 'approval', label: '审批', index: '04' }
]

const states: Array<{ key: DemoState; label: string }> = [
  { key: 'normal', label: '正常' },
  { key: 'loading', label: '加载中' },
  { key: 'empty', label: '暂无数据' },
  { key: 'error', label: '加载失败' },
  { key: 'denied', label: '暂无权限' },
  { key: 'submitting', label: '提交中' }
]

const stateCopy = computed(() => ({
  loading: { title: '加载中', description: '正在读取最新业务数据，请稍候。' },
  empty: { title: '暂无数据', description: '当前筛选条件下没有可处理记录。' },
  error: { title: '加载失败', description: '工作台查询：网络连接失败，请稍后重试。' },
  denied: { title: '暂无权限', description: '当前账号没有此功能权限，请联系管理员。' },
  submitting: { title: '提交中', description: '正在保存业务数据，请勿重复提交。' }
})[activeState.value as Exclude<DemoState, 'normal'>])

const submitPreview = () => {
  if (activeState.value === 'submitting') return
  activeState.value = 'submitting'
  setTimeout(() => {
    activeState.value = 'normal'
    uni.showToast({ title: '样板提交完成', icon: 'success' })
  }, 700)
}
</script>

<template>
  <view class="foundation-page" :style="navigationPadding">
    <view class="hero zx-motion">
      <view class="hero__topline">
        <view class="brand-mark" aria-hidden="true">
          <text class="brand-mark__line"></text>
          <text class="brand-mark__line brand-mark__line--short"></text>
          <text class="brand-mark__dot"></text>
        </view>
        <view class="hero__identity">
          <text class="hero__eyebrow">MOBILE OPERATIONS</text>
          <text class="hero__title">智造移动作业台</text>
        </view>
        <view class="hero__badge">视觉基线</view>
      </view>
      <text class="hero__summary">业务数据、待办节点与现场操作在同一条信息路径中清晰呈现。</text>
      <view class="hero__meta">
        <view class="hero__meta-item">
          <text class="hero__meta-value">8</text>
          <text class="hero__meta-label">我的待办</text>
        </view>
        <view class="hero__divider"></view>
        <view class="hero__meta-item">
          <text class="hero__meta-value">3</text>
          <text class="hero__meta-label">逾期关注</text>
        </view>
        <view class="hero__divider"></view>
        <view class="hero__meta-item">
          <text class="hero__meta-value">92%</text>
          <text class="hero__meta-label">本周进度</text>
        </view>
      </view>
    </view>

    <scroll-view class="section-switcher" scroll-x :show-scrollbar="false">
      <view class="section-switcher__inner">
        <button
          v-for="item in sections"
          :key="item.key"
          class="section-tab zx-pressable"
          :class="{ 'section-tab--active': activeSection === item.key }"
          @click="activeSection = item.key"
        >
          <text class="section-tab__index">{{ item.index }}</text>
          <text>{{ item.label }}</text>
        </button>
      </view>
    </scroll-view>

    <view class="state-lab zx-card">
      <view class="section-heading">
        <view>
          <text class="section-heading__eyebrow">STATE CHECK</text>
          <text class="section-heading__title">页面状态</text>
        </view>
        <text class="section-heading__hint">点选核对</text>
      </view>
      <scroll-view class="state-switcher" scroll-x :show-scrollbar="false">
        <view class="state-switcher__inner">
          <button
            v-for="item in states"
            :key="item.key"
            class="state-chip zx-pressable"
            :class="{ 'state-chip--active': activeState === item.key }"
            @click="activeState = item.key"
          >{{ item.label }}</button>
        </view>
      </scroll-view>
      <BusinessState
        v-if="activeState !== 'normal' && stateCopy"
        :type="activeState"
        :title="stateCopy.title"
        :description="stateCopy.description"
      />
    </view>

    <view v-if="activeState === 'normal'" class="demo-stage">
      <view v-if="activeSection === 'workbench'" class="demo-card zx-card zx-motion">
        <view class="section-heading">
          <view>
            <text class="section-heading__eyebrow">TODAY'S PRIORITY</text>
            <text class="section-heading__title">今日优先处理</text>
          </view>
          <view class="count-pill">3 项</view>
        </view>
        <view class="priority-item zx-pressable">
          <view class="priority-item__icon">采</view>
          <view class="priority-item__body">
            <view class="priority-item__title-line">
              <text class="priority-item__title">采购申请待定价</text>
              <text class="status status--warning">待处理</text>
            </view>
            <text class="priority-item__meta">CG-2026-1008 · 4 项物料</text>
          </view>
          <text class="priority-item__arrow">›</text>
        </view>
        <view class="priority-item zx-pressable">
          <view class="priority-item__icon priority-item__icon--green">验</view>
          <view class="priority-item__body">
            <view class="priority-item__title-line">
              <text class="priority-item__title">加工初验待处理</text>
              <text class="status status--primary">处理中</text>
            </view>
            <text class="priority-item__meta text-ellipsis">ZX-260918-01 · 高精度装配支架生产项目</text>
          </view>
          <text class="priority-item__arrow">›</text>
        </view>
      </view>

      <view v-else-if="activeSection === 'process'" class="demo-card zx-card zx-motion">
        <view class="task-header">
          <view>
            <text class="section-heading__eyebrow">PROCESS TASK</text>
            <text class="task-header__title text-ellipsis">ZX-260918-01 · 精密加工项目</text>
          </view>
          <text class="status status--primary">进行中</text>
        </view>
        <view class="task-focus">
          <text class="task-focus__sequence">工序 03 / 05</text>
          <text class="task-focus__name">精铣与尺寸复核</text>
          <text class="task-focus__owner">负责人：张师傅</text>
        </view>
        <view class="progress-head">
          <text>已完成 72 / 120 件</text>
          <text class="progress-head__value">60%</text>
        </view>
        <view class="progress-track"><view class="progress-track__value"></view></view>
        <view class="task-meta-grid">
          <view><text class="task-meta__label">计划完成</text><text class="task-meta__value">10月10日</text></view>
          <view><text class="task-meta__label">剩余数量</text><text class="task-meta__value">48 件</text></view>
        </view>
      </view>

      <view v-else-if="activeSection === 'report'" class="demo-card zx-card zx-motion">
        <view class="section-heading">
          <view>
            <text class="section-heading__eyebrow">QUANTITY REPORT</text>
            <text class="section-heading__title">数量报工</text>
          </view>
          <text class="section-heading__hint">剩余 48 件</text>
        </view>
        <view class="form-group">
          <view class="field-label"><text>本次完成数量</text><text class="required">必填</text></view>
          <view class="quantity-field">
            <input v-model="reportQuantity" type="number" class="quantity-field__input" placeholder="请输入整数数量" />
            <text class="quantity-field__unit">件</text>
          </view>
          <text class="field-help">只填产品数量；全部报满后仍需点击完成工序。</text>
        </view>
        <button class="supplement-toggle zx-pressable" @click="supplementalExpanded = !supplementalExpanded">
          <text>选填补充信息</text>
          <text>{{ supplementalExpanded ? '收起' : '展开' }}</text>
        </button>
        <view v-if="supplementalExpanded" class="supplement-panel zx-motion">
          <textarea class="supplement-input" placeholder="工作内容、问题或下一步计划（选填）" maxlength="500"></textarea>
        </view>
        <button class="primary-button zx-pressable" @click="submitPreview">提交报工</button>
      </view>

      <view v-else class="demo-card zx-card zx-motion">
        <view class="approval-title-row">
          <view>
            <text class="section-heading__eyebrow">PURCHASE APPROVAL</text>
            <text class="section-heading__title">采购申请详情</text>
          </view>
          <text class="status status--warning">采购定价</text>
        </view>
        <view class="approval-summary">
          <text class="approval-summary__label">申请单号</text>
          <text class="approval-summary__value">CG-2026-1008</text>
          <text class="approval-summary__label">归属</text>
          <text class="approval-summary__value">项目 · ZX-260918-01</text>
        </view>
        <view class="price-line">
          <view>
            <text class="price-line__name">不锈钢紧固件</text>
            <text class="price-line__meta">数量 120 件</text>
          </view>
          <view class="price-line__amount">
            <text class="price-line__label">采购单价</text>
            <text class="price-line__value">¥ 3.50</text>
          </view>
        </view>
        <view class="approval-node">
          <view class="approval-node__dot"></view>
          <view><text class="approval-node__title">当前节点：采购定价</text><text class="approval-node__meta">采购角色 cgy1 · 单价必填后可通过</text></view>
        </view>
        <button class="primary-button zx-pressable" @click="submitPreview">确认并通过</button>
      </view>
    </view>

    <view class="safe-space"></view>
    <view class="bottom-bar">
      <view v-for="item in sections" :key="item.key" class="bottom-item" :class="{ 'bottom-item--active': activeSection === item.key }" @click="activeSection = item.key">
        <view class="bottom-item__mark">{{ item.index }}</view>
        <text>{{ item.label }}</text>
      </view>
    </view>
  </view>
</template>

<style scoped lang="scss">
.foundation-page {
  min-height: 100vh;
  padding: calc(env(safe-area-inset-top) + 28rpx) 28rpx 0;
  background:
    radial-gradient(circle at 96% 2%, rgba(19, 138, 114, 0.12), transparent 30%),
    var(--zx-color-canvas);
}

.hero {
  position: relative;
  overflow: hidden;
  padding: 34rpx;
  border-radius: 34rpx;
  background: linear-gradient(138deg, #112b3e 0%, #16495a 58%, #137762 100%);
  box-shadow: 0 24rpx 48rpx rgba(17, 43, 62, 0.18);
  color: #fff;
  animation: lift-in 320ms ease-out both;
}

.hero::after {
  position: absolute;
  right: -40rpx;
  bottom: -80rpx;
  width: 260rpx;
  height: 260rpx;
  border: 1rpx solid rgba(255, 255, 255, 0.16);
  border-radius: 50%;
  content: '';
}

.hero__topline,
.priority-item__title-line,
.task-header,
.approval-title-row,
.section-heading,
.progress-head,
.field-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18rpx;
}

.brand-mark {
  position: relative;
  display: flex;
  width: 64rpx;
  height: 64rpx;
  flex: 0 0 64rpx;
  flex-direction: column;
  justify-content: center;
  gap: 8rpx;
  padding: 0 14rpx;
  border: 1rpx solid rgba(255, 255, 255, 0.28);
  border-radius: 20rpx;
  background: rgba(255, 255, 255, 0.12);
}

.brand-mark__line {
  width: 34rpx;
  height: 4rpx;
  border-radius: 4rpx;
  background: #f5c870;
}

.brand-mark__line--short { width: 24rpx; }
.brand-mark__dot { position: absolute; right: 12rpx; bottom: 12rpx; width: 8rpx; height: 8rpx; border-radius: 50%; background: #59d5b6; }
.hero__identity { display: flex; min-width: 0; flex: 1; flex-direction: column; }
.hero__eyebrow, .section-heading__eyebrow { color: #79dec5; font-size: 20rpx; font-weight: 700; letter-spacing: 2rpx; }
.hero__title { margin-top: 4rpx; font-size: 36rpx; font-weight: 800; letter-spacing: 1rpx; }
.hero__badge { z-index: 1; padding: 10rpx 16rpx; border: 1rpx solid rgba(255,255,255,.24); border-radius: 99rpx; background: rgba(255,255,255,.1); font-size: 21rpx; }
.hero__summary { display: block; max-width: 600rpx; margin-top: 28rpx; color: rgba(255,255,255,.78); font-size: 26rpx; line-height: 1.65; }
.hero__meta { display: flex; align-items: center; margin-top: 30rpx; padding-top: 26rpx; border-top: 1rpx solid rgba(255,255,255,.15); }
.hero__meta-item { display: flex; flex: 1; flex-direction: column; gap: 4rpx; }
.hero__meta-value { font-size: 34rpx; font-weight: 800; }
.hero__meta-label { color: rgba(255,255,255,.66); font-size: 21rpx; }
.hero__divider { width: 1rpx; height: 48rpx; margin: 0 18rpx; background: rgba(255,255,255,.15); }

.section-switcher { width: calc(100% + 56rpx); margin: 28rpx -28rpx 0; white-space: nowrap; }
.section-switcher__inner, .state-switcher__inner { display: inline-flex; gap: 14rpx; padding: 0 28rpx; }
.section-tab { display: inline-flex; align-items: center; gap: 10rpx; min-width: 142rpx; height: 70rpx; margin: 0; padding: 0 20rpx; border: 1rpx solid var(--zx-color-border); border-radius: 22rpx; background: #fff; color: var(--zx-color-text); font-size: 25rpx; box-shadow: 0 8rpx 22rpx rgba(24,52,82,.06); }
.section-tab__index { color: var(--zx-color-muted); font-size: 20rpx; font-weight: 800; }
.section-tab--active { border-color: var(--zx-color-primary); background: var(--zx-color-primary); color: #fff; }
.section-tab--active .section-tab__index { color: #b9f0e2; }

.state-lab, .demo-card { margin-top: 24rpx; padding: 28rpx; }
.section-heading { margin-bottom: 24rpx; }
.section-heading > view:first-child { display: flex; flex-direction: column; gap: 5rpx; }
.section-heading__eyebrow { color: var(--zx-color-primary); }
.section-heading__title { color: var(--zx-color-title); font-size: 33rpx; font-weight: 800; }
.section-heading__hint { color: var(--zx-color-muted); font-size: 23rpx; }
.state-switcher { width: calc(100% + 56rpx); margin: 0 -28rpx 24rpx; white-space: nowrap; }
.state-chip { height: 56rpx; margin: 0; padding: 0 21rpx; border: 1rpx solid var(--zx-color-border); border-radius: 99rpx; background: #f8fafc; color: var(--zx-color-text); font-size: 22rpx; line-height: 54rpx; }
.state-chip--active { border-color: rgba(19,138,114,.32); background: var(--zx-color-primary-soft); color: var(--zx-color-primary-dark); font-weight: 700; }

.demo-stage { animation: lift-in 260ms ease-out both; }
.count-pill, .status { display: inline-flex; align-items: center; padding: 8rpx 14rpx; border-radius: 99rpx; font-size: 21rpx; font-weight: 700; white-space: nowrap; }
.count-pill { background: var(--zx-color-primary-soft); color: var(--zx-color-primary-dark); }
.status--warning { background: var(--zx-color-warning-soft); color: var(--zx-color-warning); }
.status--primary { background: var(--zx-color-primary-soft); color: var(--zx-color-primary-dark); }
.priority-item { display: flex; align-items: center; gap: 18rpx; padding: 22rpx 0; border-top: 1rpx solid #edf1f5; }
.priority-item__icon { display: flex; width: 72rpx; height: 72rpx; flex: 0 0 72rpx; align-items: center; justify-content: center; border-radius: 22rpx; background: var(--zx-color-warning-soft); color: var(--zx-color-warning); font-size: 27rpx; font-weight: 800; }
.priority-item__icon--green { background: var(--zx-color-primary-soft); color: var(--zx-color-primary-dark); }
.priority-item__body { min-width: 0; flex: 1; }
.priority-item__title { color: var(--zx-color-title); font-size: 28rpx; font-weight: 700; }
.priority-item__meta { display: block; max-width: 450rpx; margin-top: 8rpx; color: var(--zx-color-muted); font-size: 23rpx; }
.priority-item__arrow { color: #9aa7b6; font-size: 42rpx; }
.text-ellipsis { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

.task-header { align-items: flex-start; }
.task-header > view { min-width: 0; flex: 1; }
.task-header__title { display: block; margin-top: 6rpx; color: var(--zx-color-title); font-size: 31rpx; font-weight: 800; }
.task-focus { display: flex; flex-direction: column; gap: 8rpx; margin: 28rpx 0; padding: 28rpx; border-radius: 22rpx; background: linear-gradient(135deg, #eef9f6, #f8fbfd); }
.task-focus__sequence { color: var(--zx-color-primary); font-size: 21rpx; font-weight: 800; letter-spacing: 1rpx; }
.task-focus__name { color: var(--zx-color-title); font-size: 34rpx; font-weight: 800; }
.task-focus__owner, .price-line__meta { color: var(--zx-color-muted); font-size: 23rpx; }
.progress-head { color: var(--zx-color-text); font-size: 24rpx; }
.progress-head__value { color: var(--zx-color-primary-dark); font-weight: 800; }
.progress-track { overflow: hidden; height: 14rpx; margin-top: 14rpx; border-radius: 99rpx; background: #e6edf3; }
.progress-track__value { width: 60%; height: 100%; border-radius: inherit; background: linear-gradient(90deg, #19a889, #62d2b5); }
.task-meta-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 18rpx; margin-top: 28rpx; }
.task-meta-grid > view { display: flex; flex-direction: column; gap: 8rpx; padding: 20rpx; border: 1rpx solid var(--zx-color-border); border-radius: 18rpx; }
.task-meta__label { color: var(--zx-color-muted); font-size: 22rpx; }
.task-meta__value { color: var(--zx-color-title); font-size: 27rpx; font-weight: 700; }

.form-group { padding-top: 4rpx; }
.field-label { justify-content: flex-start; color: var(--zx-color-title); font-size: 26rpx; font-weight: 700; }
.required { padding: 5rpx 10rpx; border-radius: 8rpx; background: var(--zx-color-danger-soft); color: var(--zx-color-danger); font-size: 19rpx; }
.quantity-field { display: flex; align-items: center; margin-top: 16rpx; border: 2rpx solid rgba(19,138,114,.4); border-radius: 20rpx; background: #fff; }
.quantity-field__input { height: 100rpx; min-width: 0; flex: 1; padding: 0 24rpx; color: var(--zx-color-title); font-size: 38rpx; font-weight: 800; }
.quantity-field__unit { padding-right: 24rpx; color: var(--zx-color-muted); font-size: 25rpx; }
.field-help { display: block; margin-top: 12rpx; color: var(--zx-color-muted); font-size: 22rpx; line-height: 1.5; }
.supplement-toggle { display: flex; width: 100%; align-items: center; justify-content: space-between; height: 76rpx; margin: 24rpx 0 0; padding: 0 22rpx; border-radius: 18rpx; background: #f4f7fa; color: var(--zx-color-text); font-size: 24rpx; }
.supplement-panel { margin-top: 14rpx; }
.supplement-input { width: 100%; min-height: 150rpx; padding: 20rpx; border: 1rpx solid var(--zx-color-border); border-radius: 18rpx; background: #fff; font-size: 25rpx; }
.primary-button { width: 100%; height: 88rpx; margin: 28rpx 0 0; border-radius: 20rpx; background: var(--zx-color-primary); color: #fff; font-size: 29rpx; font-weight: 800; line-height: 88rpx; box-shadow: 0 12rpx 24rpx rgba(19,138,114,.2); }

.approval-summary { display: grid; grid-template-columns: auto 1fr; gap: 14rpx 24rpx; padding: 22rpx; border-radius: 20rpx; background: #f7f9fb; }
.approval-title-row > view { display: flex; min-width: 0; flex: 1; flex-direction: column; gap: 5rpx; }
.approval-summary__label { color: var(--zx-color-muted); font-size: 23rpx; }
.approval-summary__value { color: var(--zx-color-title); font-size: 24rpx; font-weight: 700; }
.price-line { display: flex; align-items: center; justify-content: space-between; gap: 20rpx; margin-top: 22rpx; padding: 24rpx 0; border-bottom: 1rpx solid #edf1f5; }
.price-line > view:first-child { display: flex; flex-direction: column; gap: 8rpx; }
.price-line__name { color: var(--zx-color-title); font-size: 28rpx; font-weight: 700; }
.price-line__amount { display: flex; flex-direction: column; align-items: flex-end; gap: 6rpx; }
.price-line__label { color: var(--zx-color-muted); font-size: 21rpx; }
.price-line__value { color: var(--zx-color-warning); font-size: 30rpx; font-weight: 800; }
.approval-node { display: flex; gap: 18rpx; margin-top: 24rpx; padding: 22rpx; border-radius: 20rpx; background: var(--zx-color-primary-soft); }
.approval-node__dot { width: 18rpx; height: 18rpx; flex: 0 0 18rpx; margin-top: 9rpx; border: 5rpx solid #bce8dc; border-radius: 50%; background: var(--zx-color-primary); }
.approval-node > view { display: flex; flex-direction: column; gap: 6rpx; }
.approval-node__title { color: var(--zx-color-primary-dark); font-size: 25rpx; font-weight: 800; }
.approval-node__meta { color: #4a7167; font-size: 22rpx; line-height: 1.5; }

.safe-space { height: calc(156rpx + env(safe-area-inset-bottom)); }
.bottom-bar { position: fixed; z-index: 20; right: 0; bottom: 0; left: 0; display: flex; padding: 16rpx 22rpx calc(14rpx + env(safe-area-inset-bottom)); border-top: 1rpx solid rgba(220,229,239,.9); background: rgba(255,255,255,.96); box-shadow: 0 -14rpx 40rpx rgba(24,52,82,.08); }
.bottom-item { display: flex; flex: 1; align-items: center; flex-direction: column; gap: 6rpx; color: var(--zx-color-muted); font-size: 20rpx; }
.bottom-item__mark { display: flex; width: 44rpx; height: 36rpx; align-items: center; justify-content: center; border-radius: 99rpx; font-size: 18rpx; font-weight: 800; }
.bottom-item--active { color: var(--zx-color-primary-dark); font-weight: 700; }
.bottom-item--active .bottom-item__mark { background: var(--zx-color-primary-soft); }

@keyframes lift-in {
  from { opacity: 0; transform: translateY(14rpx); }
  to { opacity: 1; transform: translateY(0); }
}
</style>
