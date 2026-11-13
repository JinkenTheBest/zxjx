<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'

import { clearAuthState, loginAccount } from '@/stores/auth'
import { hasSession } from '@/platform/session'
import { customNavigationPadding, resetTo } from '@/platform/navigation'

const form = reactive({ username: '', password: '' })
const loading = ref(false)
const error = ref('')
const expired = ref(false)
const navigationPadding = customNavigationPadding(48)
const canSubmit = computed(() => Boolean(form.username.trim() && form.password && !loading.value))

onLoad((query) => {
  expired.value = query?.expired === '1'
})

onShow(() => {
  if (hasSession()) void resetTo('/pages/home/index')
  else clearAuthState()
})

const submit = async () => {
  if (!canSubmit.value) {
    if (!form.username.trim() || !form.password) error.value = '账号登录：请输入账号和密码'
    return
  }
  loading.value = true
  error.value = ''
  try {
    await loginAccount({ username: form.username.trim(), password: form.password })
    uni.showToast({ title: '登录成功', icon: 'success' })
    await resetTo('/pages/home/index')
  } catch (reason) {
    error.value = reason instanceof Error ? reason.message : '账号登录：登录失败，请稍后重试'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <view class="login-page" :style="navigationPadding">
    <view class="login-brand zx-motion">
      <view class="login-brand__mark">ZX</view>
      <view><text class="login-brand__name">智造项目审批平台</text><text class="login-brand__sub">移动现场协同</text></view>
    </view>
    <view class="login-message">
      <text class="login-message__eyebrow">MOBILE OPERATIONS</text>
      <text class="login-message__title">让每一次现场推进<br />都有清晰记录</text>
      <text class="login-message__desc">工序、报工、申请、审批与交付，在同一条业务轨迹中协同。</text>
    </view>
    <view class="login-card zx-card zx-motion">
      <text class="login-card__eyebrow">欢迎回来</text>
      <text class="login-card__title">登录移动工作台</text>
      <text class="login-card__desc">使用系统账号继续处理现场任务。</text>
      <view v-if="expired" class="login-notice">登录状态已失效，请重新登录。</view>
      <view class="login-field">
        <text class="login-field__label">账号</text>
        <input v-model="form.username" autocomplete="username" placeholder="请输入账号" confirm-type="next" />
      </view>
      <view class="login-field">
        <text class="login-field__label">密码</text>
        <input v-model="form.password" password autocomplete="current-password" placeholder="请输入密码" confirm-type="done" @confirm="submit" />
      </view>
      <view v-if="error" class="login-error" role="alert">{{ error }}</view>
      <button class="login-submit zx-pressable" :disabled="!canSubmit" :loading="loading" @click="submit">{{ loading ? '登录中…' : '登录' }}</button>
      <text class="login-footnote">登录即进入当前账号被授权的业务范围。</text>
    </view>
  </view>
</template>

<style scoped lang="scss">
.login-page { min-height: 100vh; padding: calc(env(safe-area-inset-top) + 48rpx) 34rpx 56rpx; background: radial-gradient(circle at 85% 10%, rgba(34,164,137,.3), transparent 32%), linear-gradient(155deg,#0e2b41,#123a52 55%,#0d5e54); color:#fff; }
.login-brand { display:flex; align-items:center; gap:18rpx; }
.login-brand__mark { display:flex; width:72rpx; height:72rpx; align-items:center; justify-content:center; border:1rpx solid rgba(255,255,255,.25); border-radius:22rpx; background:rgba(255,255,255,.12); color:#f2c96d; font-size:24rpx; font-weight:900; }
.login-brand__name,.login-brand__sub { display:block; }
.login-brand__name { font-size:31rpx; font-weight:800; }
.login-brand__sub { margin-top:4rpx; color:rgba(255,255,255,.62); font-size:21rpx; }
.login-message { display:flex; flex-direction:column; margin:62rpx 0 48rpx; }
.login-message__eyebrow,.login-card__eyebrow { color:#75dec4; font-size:20rpx; font-weight:800; letter-spacing:2rpx; }
.login-message__title { margin-top:12rpx; font-size:54rpx; font-weight:900; line-height:1.18; letter-spacing:-1rpx; }
.login-message__desc { margin-top:24rpx; color:rgba(255,255,255,.72); font-size:25rpx; line-height:1.7; }
.login-card { padding:34rpx; color:var(--zx-color-text); animation:lift-in 320ms ease-out both; }
.login-card__eyebrow { color:var(--zx-color-warning); }
.login-card__title { display:block; margin-top:8rpx; color:var(--zx-color-title); font-size:36rpx; font-weight:900; }
.login-card__desc { display:block; margin:8rpx 0 28rpx; color:var(--zx-color-muted); font-size:23rpx; }
.login-notice,.login-error { margin-bottom:18rpx; padding:18rpx 20rpx; border-radius:16rpx; background:var(--zx-color-danger-soft); color:var(--zx-color-danger); font-size:23rpx; line-height:1.5; }
.login-field { display:flex; align-items:center; min-height:94rpx; border-bottom:1rpx solid var(--zx-color-border); }
.login-field__label { width:94rpx; color:var(--zx-color-title); font-size:26rpx; font-weight:800; }
.login-field input { min-width:0; flex:1; font-size:28rpx; }
.login-submit { width:100%; height:90rpx; margin:30rpx 0 0; border-radius:20rpx; background:var(--zx-color-primary); color:#fff; font-size:29rpx; font-weight:800; line-height:90rpx; }
.login-submit[disabled] { opacity:.48; }
.login-footnote { display:block; margin-top:22rpx; color:var(--zx-color-muted); font-size:21rpx; text-align:center; }
@keyframes lift-in { from{opacity:0;transform:translateY(20rpx)} to{opacity:1;transform:translateY(0)} }
</style>
