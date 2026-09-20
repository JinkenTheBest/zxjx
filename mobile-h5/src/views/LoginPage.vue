<template>
  <main class="login-page" data-motion="page-enter">
    <div class="industrial-grid" aria-hidden="true"></div>
    <section class="brand-intro" aria-labelledby="login-title">
      <div class="brand-lockup">
        <span class="brand-shield" aria-hidden="true"><span>ZX</span></span>
        <div>
          <p class="brand-name">智造项目审批平台</p>
          <p class="brand-caption">移动端</p>
        </div>
      </div>
      <p class="eyebrow">移动现场协同</p>
      <h1 id="login-title">让每一次现场推进<br />都有清晰记录</h1>
      <p class="brand-description">工序、报工、申请、审批与交付，在同一条业务轨迹中协同。</p>
      <div class="flow-track" aria-hidden="true">
        <i></i><i></i><i></i>
      </div>
    </section>

    <section class="login-panel" aria-label="账号登录">
      <div class="login-heading">
        <p class="eyebrow">欢迎回来</p>
        <h2>登录移动工作台</h2>
        <p>使用系统账号继续处理现场任务。</p>
      </div>

      <van-form ref="formElement" class="login-form" @submit="handleSubmit" @failed="syncFieldAccessibility">
        <p v-if="loginError" class="login-error" role="alert">{{ loginError }}</p>
        <van-cell-group inset class="login-fields">
          <van-field
            id="login-username"
            data-accessibility-field="username"
            v-model="form.username"
            name="username"
            label="账号"
            placeholder="请输入账号"
            left-icon="manager-o"
            autocomplete="username"
            :rules="[{ required: true, message: '请输入账号' }]"
          />
          <van-field
            id="login-password"
            data-accessibility-field="password"
            v-model="form.password"
            type="password"
            name="password"
            label="密码"
            placeholder="请输入密码"
            left-icon="lock"
            autocomplete="current-password"
            :rules="[{ required: true, message: '请输入密码' }]"
          />
        </van-cell-group>
        <van-button block native-type="submit" class="login-button" :loading="loading" :disabled="loading">
          登录
        </van-button>
      </van-form>
      <p class="login-footnote">登录即进入当前账号被授权的业务范围。</p>
    </section>
  </main>
</template>

<script setup lang="ts">
import { nextTick, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'

import { TENANT_ID_KEY } from '@/api/auth'
import { TOKEN_KEY, useAuthStore } from '@/stores/auth'
import { clearPermissions } from '@/utils/permissions'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()
const SINGLE_TENANT_ID = '166'

const loading = ref(false)
const loginError = ref('')
const formElement = ref<{ $el?: HTMLElement } | null>(null)
const form = reactive({
  username: '',
  password: ''
})

const syncFieldAccessibility = async () => {
  await nextTick()
  const root = formElement.value?.$el
  if (!root) return
  for (const name of ['username', 'password']) {
    const field = root.querySelector(`[data-accessibility-field="${name}"]`)
    const input = field?.querySelector('.van-field__control')
    if (!(input instanceof HTMLInputElement || input instanceof HTMLTextAreaElement)) continue
    const inputId = `login-${name}`
    const errorId = `${inputId}-error`
    const errorElement = field?.querySelector('.van-field__error-message')
    if (errorElement instanceof HTMLElement) {
      errorElement.id = errorId
      errorElement.setAttribute('role', 'alert')
      input.setAttribute('aria-invalid', 'true')
      input.setAttribute('aria-describedby', errorId)
    } else {
      input.removeAttribute('aria-invalid')
      input.removeAttribute('aria-describedby')
    }
  }
}

watch(
  () => [form.username, form.password],
  () => { void syncFieldAccessibility() },
  { flush: 'post' }
)

const handleSubmit = async () => {
  if (loading.value) return
  loading.value = true
  try {
    loginError.value = ''
    window.localStorage.removeItem(TOKEN_KEY)
    window.localStorage.setItem(TENANT_ID_KEY, SINGLE_TENANT_ID)
    clearPermissions()
    authStore.token = ''

    await authStore.login({ username: form.username, password: form.password })
    showSuccessToast('登录成功')
    await router.replace(String(route.query.redirect || '/home'))
  } catch (error) {
    loginError.value = error instanceof Error && error.message
      ? error.message
      : '登录失败，请稍后重试'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  position: relative;
  min-height: 100dvh;
  display: grid;
  align-content: center;
  gap: 24px;
  overflow: hidden;
  padding: calc(36px + env(safe-area-inset-top)) 20px calc(28px + env(safe-area-inset-bottom));
  background:
    radial-gradient(circle at 88% 8%, rgb(52 136 244 / 18%), transparent 30%),
    linear-gradient(155deg, var(--ui-navy-950) 0%, var(--ui-navy-900) 44%, #0f3565 100%);
}

.industrial-grid {
  position: absolute;
  inset: 0;
  opacity: 0.18;
  background-image:
    linear-gradient(rgb(255 255 255 / 8%) 1px, transparent 1px),
    linear-gradient(90deg, rgb(255 255 255 / 8%) 1px, transparent 1px);
  background-size: 44px 44px;
  mask-image: linear-gradient(135deg, transparent 4%, #000 45%, transparent 90%);
  pointer-events: none;
}

.brand-intro,
.login-panel {
  position: relative;
  z-index: 1;
  width: min(100%, 440px);
  margin: 0 auto;
}

.brand-lockup {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 28px;
}

.brand-shield {
  display: grid;
  width: 48px;
  height: 54px;
  place-items: center;
  color: var(--ui-navy-950);
  background: linear-gradient(145deg, var(--ui-gold-400), var(--ui-gold-700));
  clip-path: polygon(50% 0, 92% 14%, 88% 70%, 50% 100%, 12% 70%, 8% 14%);
  filter: drop-shadow(0 8px 18px rgb(0 0 0 / 22%));
}

.brand-shield span {
  font-family: var(--ui-font-number);
  font-size: 13px;
  font-weight: 900;
  letter-spacing: -0.04em;
}

.brand-name,
.brand-caption {
  margin: 0;
}

.brand-name {
  color: #fff;
  font-size: 20px;
  font-weight: 800;
  letter-spacing: 0.08em;
}

.brand-caption {
  margin-top: 3px;
  color: rgb(255 255 255 / 66%);
  font-size: 12px;
}

.brand-intro .eyebrow,
.login-heading .eyebrow {
  margin: 0 0 8px;
  color: var(--ui-gold-400);
}

.brand-intro h1 {
  margin: 0;
  color: #fff;
  font-size: clamp(30px, 9vw, 42px);
  font-weight: 800;
  line-height: 1.18;
  letter-spacing: -0.03em;
}

.brand-description {
  max-width: 360px;
  margin: 14px 0 0;
  color: rgb(255 255 255 / 72%);
  font-size: 14px;
  line-height: 1.7;
}

.flow-track {
  position: relative;
  width: 180px;
  height: 24px;
  margin-top: 20px;
  border-top: 1px solid rgb(230 185 92 / 55%);
  transform: skewY(-5deg);
}

.flow-track i {
  position: absolute;
  top: -4px;
  width: 8px;
  height: 8px;
  border: 2px solid var(--ui-gold-400);
  border-radius: 50%;
  background: var(--ui-navy-900);
}

.flow-track i:nth-child(1) { left: 0; }
.flow-track i:nth-child(2) { left: 48%; }
.flow-track i:nth-child(3) { right: 0; }

.login-panel {
  padding: 24px 18px 18px;
  border: 1px solid rgb(255 255 255 / 72%);
  border-radius: 20px;
  background: rgb(255 255 255 / 97%);
  box-shadow: 0 28px 70px rgb(0 16 44 / 28%);
}

.login-heading h2,
.login-heading p {
  margin: 0;
}

.login-heading h2 {
  color: var(--ui-text);
  font-size: 22px;
  line-height: 1.3;
}

.login-heading > p:last-child {
  margin-top: 6px;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.55;
}

.login-form {
  margin-top: 20px;
}

.login-error {
  margin: 0 0 12px;
  padding: 11px 12px;
  border: 1px solid rgb(227 73 73 / 26%);
  border-radius: var(--ui-radius-sm);
  color: var(--ui-danger);
  background: rgb(227 73 73 / 7%);
  font-size: 13px;
  line-height: 1.5;
}

.login-fields {
  margin: 0;
  overflow: hidden;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-md);
  background: var(--ui-surface);
}

.login-fields :deep(.van-cell) {
  min-height: 58px;
  align-items: center;
  padding: 10px 14px;
}

.login-fields :deep(.van-field__label) {
  width: 54px;
  color: var(--ui-text);
  font-weight: 700;
}

.login-fields :deep(.van-field__left-icon) {
  margin-right: 9px;
  color: var(--ui-blue-600);
  font-size: 20px;
}

.login-button {
  min-height: 50px;
  margin-top: 18px;
  border: 0;
  border-radius: 10px;
  color: #fff;
  background: linear-gradient(135deg, var(--ui-blue-500), var(--ui-blue-600));
  box-shadow: 0 12px 24px rgb(40 120 232 / 24%);
  font-weight: 800;
}

.login-footnote {
  margin: 14px 0 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.5;
  text-align: center;
}

@media (min-width: 720px) {
  .login-page {
    grid-template-columns: minmax(0, 1fr) minmax(360px, 440px);
    align-items: center;
    gap: clamp(40px, 8vw, 110px);
    padding-right: max(8vw, 40px);
    padding-left: max(8vw, 40px);
  }

  .brand-intro,
  .login-panel {
    width: 100%;
  }
}

@media (max-height: 760px) and (max-width: 719px) {
  .login-page {
    align-content: start;
    gap: 18px;
  }

  .brand-lockup {
    margin-bottom: 18px;
  }

  .brand-intro h1 {
    font-size: 28px;
  }

  .brand-description,
  .flow-track {
    display: none;
  }
}
</style>
