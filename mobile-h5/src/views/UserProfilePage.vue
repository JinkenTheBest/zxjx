<template>
  <main class="page page-with-nav profile-page" data-motion="page-enter">
    <van-nav-bar fixed left-arrow left-text="返回" @click-left="goBack(router)" title="个人中心" class="luxury-nav profile-nav" />

    <header class="profile-hero" data-testid="profile-hero">
      <div class="profile-avatar" :class="{ 'has-image': Boolean(profile?.avatar) }">
        <img v-if="profile?.avatar" :src="profile.avatar" :alt="`${profile.nickname || profile.username}的头像`" />
        <span v-else aria-hidden="true">{{ (profile?.nickname || profile?.username || '我').slice(0, 1) }}</span>
      </div>
      <div class="identity-copy">
        <p class="eyebrow">Account profile</p>
        <h1 class="headline">个人中心</h1>
        <strong>{{ profile?.nickname || profile?.username || '当前账号' }}</strong>
        <span>{{ profile?.username ? `@${profile.username}` : '正在读取账号资料' }}</span>
      </div>
      <span class="session-status"><i aria-hidden="true"></i>当前会话</span>
      <div class="identity-trace" aria-hidden="true"><span></span><span></span><span></span></div>
    </header>

    <section
      v-if="loading"
      class="detail-panel profile-panel profile-state loading-state"
      data-test="profile-loading"
      role="status"
      aria-live="polite"
      aria-busy="true"
    >
      <div class="state-heading">
        <span class="loading-ring" aria-hidden="true"></span>
        <div><strong>正在加载个人信息</strong><p>账号资料读取完成后会显示在这里。</p></div>
      </div>
      <div class="profile-skeleton" aria-hidden="true">
        <span></span><span></span><span></span><span></span>
      </div>
    </section>

    <section v-else-if="error" class="detail-panel profile-panel profile-state error-state" data-test="profile-error" role="alert">
      <div class="state-heading">
        <span class="error-symbol" aria-hidden="true">!</span>
        <div><strong>个人信息加载失败</strong><p>{{ error }}</p></div>
      </div>
      <button type="button" class="secondary-action retry-button" data-test="profile-retry" :disabled="requesting" @click="loadProfile">
        {{ requesting ? '重试中…' : '重试' }}
      </button>
    </section>

    <section
      v-else-if="profile"
      class="detail-panel profile-panel profile-info-card"
      data-testid="profile-summary"
      data-test="profile-panel"
      aria-label="当前账号信息"
    >
      <header class="profile-card-heading">
        <div><p>基础资料</p><h2 class="card-title">账号信息</h2></div>
        <span>PROFILE</span>
      </header>
      <dl class="profile-grid">
        <div><dt>用户 ID</dt><dd class="profile-value number-value" data-test="profile-id">{{ String(profile.id) }}</dd></div>
        <div><dt>账号</dt><dd class="profile-value" data-test="profile-username">{{ profile.username }}</dd></div>
        <div><dt>昵称</dt><dd class="profile-value" data-test="profile-nickname">{{ profile.nickname || '—' }}</dd></div>
        <div><dt>性别</dt><dd class="profile-value" data-test="profile-sex">{{ sexText(profile.sex) }}</dd></div>
        <div><dt>手机号</dt><dd class="profile-value number-value" data-test="profile-mobile">{{ profile.mobile || '—' }}</dd></div>
        <div><dt>邮箱</dt><dd class="profile-value" data-test="profile-email">{{ profile.email || '—' }}</dd></div>
      </dl>
    </section>

    <section v-if="profile" class="detail-panel profile-panel organization-card" aria-labelledby="organization-title">
      <header class="profile-card-heading">
        <div><p>组织关系</p><h2 id="organization-title" class="card-title">部门与权限</h2></div>
        <span>ORGANIZATION</span>
      </header>
      <dl class="profile-grid">
        <div><dt>部门</dt><dd class="profile-value" data-test="profile-dept">{{ profile.dept?.name || '—' }}</dd></div>
        <div><dt>岗位</dt><dd class="profile-value" data-test="profile-posts">{{ names(profile.posts) }}</dd></div>
        <div><dt>角色</dt><dd class="profile-value" data-test="profile-roles">{{ names(profile.roles) }}</dd></div>
      </dl>
      <p class="permission-note">权限由系统统一配置；如资料或权限不符，请联系系统管理员处理。</p>
    </section>

    <section v-if="profile" class="detail-panel profile-panel account-record-card" aria-labelledby="account-record-title">
      <header class="profile-card-heading">
        <div><p>账号记录</p><h2 id="account-record-title" class="card-title">登录与创建信息</h2></div>
        <span>SECURITY</span>
      </header>
      <dl class="profile-grid">
        <div><dt>最后登录</dt><dd class="profile-value number-value" data-test="profile-login-date">{{ formatDisplayDateTime(profile.loginDate, '—') }}</dd></div>
        <div><dt>登录 IP</dt><dd class="profile-value number-value" data-test="profile-login-ip">{{ profile.loginIp || '—' }}</dd></div>
        <div><dt>创建时间</dt><dd class="profile-value number-value" data-test="profile-create-time">{{ formatDisplayDateTime(profile.createTime) }}</dd></div>
      </dl>
    </section>

    <section class="detail-panel profile-panel profile-actions" data-testid="profile-actions" aria-label="账号操作">
      <div class="logout-copy">
        <span aria-hidden="true">!</span>
        <div><strong>退出当前账号</strong><p>退出后将结束当前登录，并返回登录页。</p></div>
      </div>
      <button
        type="button"
        class="primary-action danger-action"
        data-test="profile-logout"
        data-size="48"
        :disabled="logoutLoading"
        :aria-busy="logoutLoading"
        @click="handleLogout"
      >{{ logoutLoading ? '退出中…' : '退出登录' }}</button>
    </section>

    <BottomTabs active="home" />
  </main>
</template>

<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { formatDisplayDateTime } from '@/utils/dateDisplay'
import { showConfirmDialog, showFailToast } from 'vant'
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import { getUserProfile, type UserProfileResp } from '@/api/auth'
import BottomTabs from '@/views/components/BottomTabs.vue'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const authStore = useAuthStore()
const profile = ref<UserProfileResp | null>(null)
const loading = ref(true)
const error = ref('')
const requesting = ref(false)
const logoutLoading = ref(false)

const errorMessage = (reason: unknown) =>
  reason instanceof Error && reason.message ? reason.message : '个人信息加载失败，请重试'

const names = (items?: Array<{ name?: string }>) => {
  const values = (items || []).map((item) => item.name).filter(Boolean)
  return values.length ? values.join('、') : '—'
}

const sexText = (sex?: number) => ({ 1: '男', 2: '女' }[sex || 0] || '—')

const loadProfile = async () => {
  if (requesting.value) return
  requesting.value = true
  loading.value = true
  error.value = ''
  try {
    profile.value = await getUserProfile()
  } catch (reason) {
    error.value = errorMessage(reason)
  } finally {
    loading.value = false
    requesting.value = false
  }
}

const handleLogout = async () => {
  if (logoutLoading.value) return
  logoutLoading.value = true
  try {
    try {
      await showConfirmDialog({ title: '确认退出登录', message: '退出后需要重新登录' })
    } catch {
      return
    }

    try {
      await authStore.logout()
    } catch {
      showFailToast('退出服务暂时不可用，但已结束当前登录')
    }
    await router.replace('/login')
  } finally {
    logoutLoading.value = false
  }
}

onMounted(() => {
  void loadProfile()
})
</script>

<style scoped>
.profile-page { max-width: 520px; width: 100%; box-sizing: border-box; margin-left: auto; margin-right: auto; padding-left: 18px; padding-right: 18px; background: linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 48%, #edf3fa 100%); padding-bottom: calc(96px + env(safe-area-inset-bottom)); overflow-x: hidden; }

.profile-nav :deep(.van-nav-bar__title) {
  font-weight: 700;
  letter-spacing: .02em;
}

.profile-hero { position: relative; display: grid; grid-template-columns: 68px minmax(0, 1fr) auto; gap: 14px; align-items: center; padding: 18px 16px; overflow: hidden; border: 1px solid rgb(14 42 82 / 10%); border-radius: var(--ui-radius-lg); background: rgb(255 255 255 / 98%); box-shadow: var(--ui-shadow-card); }

.profile-hero::before { position: absolute; top: 0; right: 0; left: 0; height: 3px; background: linear-gradient(90deg, var(--ui-gold-600), rgb(230 185 92 / 0%)); content: ""; }
.profile-avatar {
  position: relative;
  z-index: 1;
  display: grid;
  width: 68px;
  height: 68px;
  place-items: center;
  overflow: hidden;
  border: 3px solid #fff;
  border-radius: 50%;
  color: #fff;
  background: linear-gradient(145deg, var(--ui-navy-800), var(--ui-blue-500));
  box-shadow: 0 0 0 1px rgb(40 120 232 / 18%), 0 10px 24px rgb(14 42 82 / 16%);
  font-size: 25px;
  font-weight: 700;
}

.profile-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.identity-copy {
  position: relative;
  z-index: 1;
  display: grid;
  min-width: 0;
}

.identity-copy .eyebrow {
  margin-bottom: 3px;
  color: var(--ui-gold-700);
  font-size: 10px;
  letter-spacing: .09em;
}

.identity-copy .headline {
  color: var(--ui-navy-950);
  font-size: 24px;
}

.identity-copy > strong {
  margin-top: 10px;
  color: var(--ui-text);
  font-size: 14px;
  line-height: 1.35;
  overflow-wrap: anywhere;
}

.identity-copy > span {
  margin-top: 2px;
  color: var(--ui-text-secondary);
  font-size: 11px;
  overflow-wrap: anywhere;
}

.session-status {
  position: relative;
  z-index: 1;
  display: inline-flex;
  min-height: 28px;
  align-items: center;
  gap: 6px;
  padding: 4px 9px;
  border-radius: 999px;
  color: var(--ui-success);
  background: rgb(31 157 106 / 10%);
  font-size: 11px;
  font-weight: 700;
  white-space: nowrap;
}

.session-status i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: currentColor;
}

.identity-trace { display: none; }

.identity-trace::before {
  position: absolute;
  top: 16px;
  right: 0;
  left: 0;
  height: 1px;
  background: linear-gradient(90deg, transparent, var(--ui-gold-400), var(--ui-gold-700));
  content: '';
}

.identity-trace span {
  position: absolute;
  top: 12px;
  width: 9px;
  height: 9px;
  border: 2px solid var(--ui-gold-400);
  border-radius: 50%;
  background: #fff;
}

.identity-trace span:nth-child(1) { left: 14px; }
.identity-trace span:nth-child(2) { left: 55px; top: 6px; }
.identity-trace span:nth-child(3) { right: 8px; }

.profile-panel {
  margin: 12px 0 0;
  padding: 17px 16px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: rgb(255 255 255 / 97%);
  box-shadow: var(--ui-shadow-card);
}

.profile-info-card {
  border-color: rgb(40 120 232 / 18%);
}

.organization-card {
  border-color: rgb(230 185 92 / 28%);
}

.profile-card-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid rgb(221 229 239 / 86%);
}

.profile-card-heading p {
  margin: 0 0 3px;
  color: var(--ui-gold-700);
  font-size: 10px;
  font-weight: 700;
  letter-spacing: .08em;
}

.profile-card-heading .card-title {
  color: var(--ui-navy-900);
  font-size: 17px;
}

.profile-card-heading > span {
  color: var(--ui-text-disabled);
  font-family: var(--ui-font-number);
  font-size: 9px;
  letter-spacing: .08em;
}

.profile-grid {
  display: grid;
  margin: 0;
}

.profile-grid > div {
  display: grid;
  grid-template-columns: 86px minmax(0, 1fr);
  gap: 12px;
  align-items: baseline;
  min-height: 47px;
  padding: 13px 0;
  border-bottom: 1px solid rgb(221 229 239 / 72%);
}

.profile-grid > div:last-child {
  border-bottom: 0;
}

.profile-grid dt,
.profile-grid dd {
  margin: 0;
}

.profile-grid dt {
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.profile-grid dd {
  color: var(--ui-text);
  font-size: 14px;
  font-weight: 600;
  line-height: 1.5;
  text-align: right;
  overflow-wrap: anywhere;
}

.profile-grid .number-value {
  font-family: var(--ui-font-number);
  font-variant-numeric: tabular-nums;
  font-weight: 500;
}

.permission-note {
  margin: 12px 0 0;
  padding: 11px 12px;
  border: 1px solid rgb(230 185 92 / 24%);
  border-radius: var(--ui-radius-sm);
  color: #8e5c10;
  background: var(--ui-gold-050);
  font-size: 11px;
  line-height: 1.55;
}

.profile-state {
  display: grid;
  gap: 16px;
  min-height: 156px;
  align-content: center;
}

.state-heading,
.logout-copy {
  display: grid;
  grid-template-columns: 34px minmax(0, 1fr);
  gap: 11px;
  align-items: start;
}

.state-heading > div,
.logout-copy > div {
  display: grid;
  gap: 4px;
}

.state-heading strong,
.logout-copy strong {
  color: var(--ui-text);
  font-size: 14px;
  line-height: 1.4;
}

.state-heading p,
.logout-copy p {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
  line-height: 1.55;
}

.loading-ring,
.error-symbol,
.logout-copy > span {
  display: inline-grid;
  width: 30px;
  height: 30px;
  place-items: center;
  border-radius: 50%;
}

.loading-ring {
  border: 3px solid rgb(40 120 232 / 14%);
  border-top-color: var(--ui-blue-600);
  animation: profile-loading 850ms linear infinite;
}

@keyframes profile-loading {
  to { transform: rotate(360deg); }
}

.profile-skeleton {
  display: grid;
  gap: 10px;
}

.profile-skeleton span {
  height: 12px;
  border-radius: 999px;
  background: linear-gradient(90deg, #edf1f6, #f7f9fc, #edf1f6);
  background-size: 200% 100%;
  animation: profile-skeleton 1.4s ease-in-out infinite;
}

.profile-skeleton span:nth-child(2) { width: 82%; }
.profile-skeleton span:nth-child(3) { width: 92%; }
.profile-skeleton span:nth-child(4) { width: 68%; }

@keyframes profile-skeleton {
  to { background-position: -200% 0; }
}

.error-state {
  border-color: rgb(227 73 73 / 24%);
  background: linear-gradient(145deg, #fff, #fff8f8);
}

.error-symbol,
.logout-copy > span {
  color: #fff;
  background: var(--ui-danger);
  font-family: var(--ui-font-number);
  font-weight: 800;
}

.retry-button {
  min-height: 48px;
  border: 1px solid rgb(40 120 232 / 28%);
  border-radius: var(--ui-radius-sm);
}

.profile-actions {
  display: grid;
  gap: 20px;
  margin: 24px 0;
  border-color: rgb(227 73 73 / 18%);
  background: linear-gradient(145deg, #fff, #fffafa);
}

.danger-action {
  min-height: 48px;
  border: 1px solid rgb(227 73 73 / 36%);
  border-radius: var(--ui-radius-sm);
  color: var(--ui-danger);
  background: #fff;
  box-shadow: none;
}

.danger-action:disabled {
  opacity: .58;
}

@media (max-width: 374px) {
  .profile-page {
    padding-right: 12px;
    padding-left: 12px;
  }

  .profile-hero {
    grid-template-columns: 58px minmax(0, 1fr);
    gap: 12px;
    padding: 18px 15px;
  }

  .profile-avatar {
    width: 58px;
    height: 58px;
  }

  .session-status {
    grid-column: 1 / -1;
    justify-self: start;
  }

  .profile-panel {
    padding-right: 14px;
    padding-left: 14px;
  }

  .profile-grid > div {
    grid-template-columns: 76px minmax(0, 1fr);
    gap: 8px;
  }
}

@media (min-width: 410px) {
  .profile-page {
    padding-right: 18px;
    padding-left: 18px;
  }

  .profile-hero {
    padding-right: 22px;
    padding-left: 22px;
  }

  .profile-panel {
    padding-right: 20px;
    padding-left: 20px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .loading-ring,
  .profile-skeleton span {
    animation: none;
  }

  .profile-hero,
  .profile-panel,
  .profile-actions,
  .danger-action,
  .retry-button {
    transition: none;
  }
}
</style>
