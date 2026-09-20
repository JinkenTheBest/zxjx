<template>
  <main class="page home-page" data-motion="page-enter">
    <section class="home-hero" aria-labelledby="home-title">
      <div class="hero-heading">
        <div>
          <p class="hero-date">{{ todayLabel }}</p>
          <h1 id="home-title">{{ greetingLabel }}，现场工作台</h1>
          <p class="hero-copy">聚焦今天的工序推进、业务申请与待办审批。</p>
        </div>
        <div class="hero-actions">
          <button class="profile-button" data-test="profile-entry" data-size="44" type="button" aria-label="进入个人中心" @click="router.push('/profile')">
            <van-icon name="user-o" aria-hidden="true" />
            <span>个人中心</span>
          </button>
          <button
            class="logout-button"
            data-test="logout-button"
            data-size="44"
            type="button"
            :disabled="logoutLoading"
            :aria-busy="logoutLoading"
            @click="handleLogout"
          >{{ logoutLoading ? '退出中…' : '退出登录' }}</button>
        </div>
      </div>
      <div class="flow-line" aria-hidden="true"><i></i><i></i><i></i></div>
    </section>

    <section v-if="hasAnyStoredPermission(OVERVIEW_PERMISSIONS) || showHandoverMetric" class="today-section" aria-labelledby="today-overview">
      <div class="section-heading">
        <div>
          <span class="section-kicker">TODAY</span>
          <h2 id="today-overview">今日概览</h2>
        </div>
        <span class="section-note">实时业务数据</span>
      </div>
      <div class="metric-grid">
        <button
          v-if="showHandoverMetric && handoverMetric.status === 'ready'"
          type="button"
          class="metric-card metric-card--handover"
          data-motion="pressable"
          :aria-label="`查看 ${handoverMetric.total} 条待审核交接`"
          @click="router.push({ path: '/process-handover/reviews', query: { status: 'pending' } })"
        >
          <div class="metric-icon"><van-icon name="exchange" aria-hidden="true" /></div>
          <div class="metric-content">
            <p class="metric-value">{{ handoverMetric.total }}</p>
            <div class="metric-label">待审核交接</div>
          </div>
        </button>
        <article v-else-if="showHandoverMetric" class="metric-card metric-card--handover">
          <div class="metric-icon"><van-icon name="exchange" aria-hidden="true" /></div>
          <div class="metric-content">
            <div v-if="handoverMetric.status === 'loading'" class="metric-loading" role="status">读取中…</div>
            <div v-else class="metric-error" role="alert">
              <span>{{ handoverMetric.error }}</span>
              <button type="button" aria-label="重试待审核交接统计" @click="loadHandover">重试</button>
            </div>
            <div class="metric-label">待审核交接</div>
          </div>
        </article>
        <article v-if="hasStoredPermission('project:process-task:query')" class="metric-card metric-card--process" data-motion="pressable">
          <div class="metric-icon"><van-icon name="records-o" aria-hidden="true" /></div>
          <div class="metric-content">
            <p v-if="processMetric.status === 'ready'" class="metric-value" data-test="metric-process-value">
              {{ processMetric.total }}
            </p>
            <div v-else-if="processMetric.status === 'loading'" class="metric-loading">
              <p class="metric-value" data-test="metric-process-loading">读取中…</p>
              <button data-test="metric-process-retry" data-size="44" type="button" disabled aria-busy="true">读取中…</button>
            </div>
            <div v-else class="metric-error" data-test="metric-process-error" role="alert">
              <span>{{ processMetric.error }}</span>
              <button data-test="metric-process-retry" data-size="44" type="button" aria-label="重试我的工序" @click="loadProcess">重试</button>
            </div>
            <div class="metric-label">我的工序</div>
          </div>
        </article>
        <article v-if="hasStoredPermission('project:work-report:query')" class="metric-card metric-card--report" data-motion="pressable">
          <div class="metric-icon"><van-icon name="orders-o" aria-hidden="true" /></div>
          <div class="metric-content">
            <p v-if="reportMetric.status === 'ready'" class="metric-value" data-test="metric-report-value">
              {{ reportMetric.total }}
            </p>
            <div v-else-if="reportMetric.status === 'loading'" class="metric-loading">
              <p class="metric-value" data-test="metric-report-loading">读取中…</p>
              <button data-test="metric-report-retry" data-size="44" type="button" disabled aria-busy="true">读取中…</button>
            </div>
            <div v-else class="metric-error" data-test="metric-report-error" role="alert">
              <span>{{ reportMetric.error }}</span>
              <button data-test="metric-report-retry" data-size="44" type="button" aria-label="重试报工记录" @click="loadReport">重试</button>
            </div>
            <div class="metric-label">报工记录</div>
          </div>
        </article>
        <article v-if="hasStoredPermission('project:approval:query')" class="metric-card metric-card--approval" data-motion="pressable">
          <div class="metric-icon"><van-icon name="passed" aria-hidden="true" /></div>
          <div class="metric-content">
            <p v-if="approvalMetric.status === 'ready'" class="metric-value" data-test="metric-approval-value">
              {{ approvalMetric.total }}
            </p>
            <div v-else-if="approvalMetric.status === 'loading'" class="metric-loading">
              <p class="metric-value" data-test="metric-approval-loading">读取中…</p>
              <button data-test="metric-approval-retry" data-size="44" type="button" disabled aria-busy="true">读取中…</button>
            </div>
            <div v-else class="metric-error" data-test="metric-approval-error" role="alert">
              <span>{{ approvalMetric.error }}</span>
              <button data-test="metric-approval-retry" data-size="44" type="button" aria-label="重试待办审批" @click="loadApproval">重试</button>
            </div>
            <div class="metric-label">待办审批</div>
          </div>
        </article>
      </div>
    </section>

    <section v-if="permissionDeniedLabel" class="permission-alert" role="alert">
      <strong>权限不足</strong>
      <p>当前账号无权访问{{ permissionDeniedLabel }}。</p>
    </section>

    <section v-if="hasCommonActions() || fallbackEntries.length" class="quick-section" aria-labelledby="quick-title">
      <div class="section-heading">
        <div>
          <span class="section-kicker">OPERATIONS</span>
          <h2 id="quick-title">常用操作</h2>
        </div>
        <van-button plain size="small" type="primary" @click="router.push('/features')">全部功能 <van-icon name="arrow" /></van-button>
      </div>
      <div class="quick-grid">
        <button v-for="entry in fallbackEntries" :key="entry.path" class="quick-action" type="button" data-motion="pressable" @click="router.push(entry.path)">
          <span class="quick-icon"><van-icon :name="entry.icon" /></span><span>{{ entry.title }}</span>
        </button>
        <button v-if="hasStoredPermission('project:dashboard:query')" class="quick-action quick-action--gold" type="button" data-motion="pressable" @click="router.push('/dashboard')">
          <span class="quick-icon"><van-icon name="chart-trending-o" /></span><span>经营驾驶舱</span>
        </button>
        <button v-if="hasStoredPermission('project:process-task:query')" class="quick-action" type="button" data-motion="pressable" @click="router.push('/processes')">
          <span class="quick-icon"><van-icon name="records-o" /></span><span>我的工序</span>
        </button>
        <button v-if="hasStoredPermission('project:work-report:query')" class="quick-action quick-action--gold" type="button" data-motion="pressable" @click="router.push('/work-reports')">
          <span class="quick-icon"><van-icon name="orders-o" /></span><span>报工记录</span>
        </button>
        <button v-if="hasAnyStoredPermission(APPLY_QUERY_PERMISSIONS)" class="quick-action" type="button" data-motion="pressable" @click="router.push('/applies')">
          <span class="quick-icon"><van-icon name="gold-coin-o" /></span><span>申请单</span>
        </button>
        <button v-if="hasStoredPermission('project:plan-approval:create')" class="quick-action quick-action--gold" type="button" data-motion="pressable" @click="router.push('/apply/outsourcing/create')">
          <span class="quick-icon"><van-icon name="logistics" /></span><span>外协申请</span>
        </button>
        <button v-if="hasStoredPermission('project:acceptance-application:create')" class="quick-action" type="button" data-motion="pressable" @click="router.push('/acceptance/application/create')">
          <span class="quick-icon"><van-icon name="certificate" /></span><span>验收申请</span>
        </button>
      </div>
    </section>

  </main>
</template>

<script setup lang="ts">
import { showConfirmDialog, showFailToast } from 'vant'
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { getApprovalTodoPage } from '@/api/mobileApply'
import { getMyProcessTaskPage, getMyWorkReportPage } from '@/api/mobileReport'
import { getProcessHandoverPage } from '@/api/mobileProcess'
import { TOKEN_KEY, useAuthStore } from '@/stores/auth'
import { availableBusinessEntries } from '@/router/businessMenuCatalog'
import { hasAnyStoredPermission, hasStoredPermission } from '@/utils/permissions'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const now = new Date()
const greetingLabel = now.getHours() < 12 ? '早上好' : now.getHours() < 18 ? '下午好' : '晚上好'
const todayLabel = new Intl.DateTimeFormat('zh-CN', {
  month: 'long',
  day: 'numeric',
  weekday: 'long'
}).format(now)
type MetricState = {
  status: 'loading' | 'ready' | 'error'
  total?: number
  error?: string
}

const processMetric = ref<MetricState>({ status: 'loading' })
const reportMetric = ref<MetricState>({ status: 'loading' })
const approvalMetric = ref<MetricState>({ status: 'loading' })
const handoverMetric = ref<MetricState>({ status: 'loading' })
const handoverRequesting = ref(false)
const showHandoverMetric = computed(() => hasStoredPermission('project:process-handover:query')
  && (handoverMetric.value.status !== 'ready' || (handoverMetric.value.total ?? 0) > 0))
const processRequesting = ref(false)
const reportRequesting = ref(false)
const approvalRequesting = ref(false)
const logoutLoading = ref(false)
const APPLY_QUERY_PERMISSIONS = ['project:cost-apply:query', 'project:material-requisition:query', 'project:plan-approval:query']
const OVERVIEW_PERMISSIONS = ['project:process-task:query', 'project:work-report:query', 'project:approval:query']
const hasCommonActions = () => hasAnyStoredPermission([
  'project:dashboard:query', 'project:process-task:query', 'project:work-report:query',
  ...APPLY_QUERY_PERMISSIONS, 'project:plan-approval:create', 'project:acceptance-application:create'
])
const fallbackEntries = computed(() => {
  if (!authStore.menuOwnerToken || authStore.menuOwnerToken !== window.localStorage.getItem(TOKEN_KEY)) return []
  const entries = availableBusinessEntries(authStore.businessMenus, authStore.businessPermissions)
  return hasCommonActions() ? [] : entries.slice(0, 6)
})
const deniedPermissionLabels: Record<string, string> = {
  'project:dashboard:query': '经营驾驶舱',
  'project:plan-approval:create': '外协申请',
  'project:acceptance-application:create': '验收申请',
  'project:product-outbound:query': '成品出库',
  'project:delivery-signoff:query': '客户签收'
}
const permissionDeniedLabel = computed(() => {
  const denied = Array.isArray(route.query.denied) ? route.query.denied[0] : route.query.denied
  return typeof denied === 'string' ? deniedPermissionLabels[denied] || '该功能' : ''
})

const errorMessage = (error: unknown) =>
  error instanceof Error && error.message ? error.message : '读取失败，请稍后重试'

const loadMetric = async (
  state: { value: MetricState },
  requesting: { value: boolean },
  load: () => Promise<{ total: number }>
) => {
  if (requesting.value) return
  requesting.value = true
  state.value = { status: 'loading' }
  try {
    const page = await load()
    state.value = { status: 'ready', total: page.total ?? 0 }
  } catch (error) {
    state.value = { status: 'error', error: errorMessage(error) }
  } finally {
    requesting.value = false
  }
}

const loadProcess = () => loadMetric(
  processMetric,
  processRequesting,
  () => getMyProcessTaskPage({ pageNo: 1, pageSize: 1 })
)

const loadReport = () => loadMetric(
  reportMetric,
  reportRequesting,
  () => getMyWorkReportPage({ pageNo: 1, pageSize: 1 })
)

const loadApproval = () => loadMetric(
  approvalMetric,
  approvalRequesting,
  () => getApprovalTodoPage({ pageNo: 1, pageSize: 1 })
)

const loadHandover = () => loadMetric(
  handoverMetric,
  handoverRequesting,
  async () => {
    const page = await getProcessHandoverPage({ pageNo: 1, pageSize: 1, status: 'pending' })
    if (!Number.isSafeInteger(page.total) || page.total < 0) throw new Error('待审核交接数量无效，请重试')
    return page
  }
)

const handleLogout = async () => {
  if (logoutLoading.value) return
  logoutLoading.value = true
  try {
    try {
      await showConfirmDialog({
        title: '确认退出登录',
        message: '退出后需要重新登录'
      })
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
  if (hasStoredPermission('project:process-task:query')) void loadProcess()
  if (hasStoredPermission('project:work-report:query')) void loadReport()
  if (hasStoredPermission('project:approval:query')) void loadApproval()
  if (hasStoredPermission('project:process-handover:query')) void loadHandover()
})
</script>

<style scoped>
.home-page { max-width: 520px; width: 100%; box-sizing: border-box; margin-left: auto; margin-right: auto; padding-left: 18px; padding-right: 18px; background: linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 48%, #edf3fa 100%); }

.home-hero { position: relative; overflow: hidden; margin: 0; padding: 18px 16px 15px; color: var(--ui-text); border: 1px solid rgb(14 42 82 / 10%); border-radius: var(--ui-radius-lg); background: rgb(255 255 255 / 98%); box-shadow: var(--ui-shadow-card); }

.home-hero::after { position: absolute; top: 0; right: 0; left: 0; height: 3px; background: linear-gradient(90deg, var(--ui-gold-600), rgb(230 185 92 / 0%)); content: ""; }

.hero-heading { display: grid; gap: 14px; }

.hero-actions { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; }

.hero-actions button { display: inline-flex; min-height: 44px; align-items: center; justify-content: center; padding: 0 12px; border: 1px solid rgb(40 120 232 / 24%); border-radius: var(--ui-radius-sm); color: var(--ui-blue-600); background: rgb(40 120 232 / 6%); font: inherit; font-size: 12px; font-weight: 700; }

.hero-actions .profile-button {
  gap: 6px;
  padding: 0 11px;
  color: var(--ui-blue-600);
}

.hero-actions .profile-button .van-icon {
  font-size: 18px;
}

.hero-actions button:disabled {
  opacity: 0.58;
}

.hero-date,
.hero-copy,
.hero-heading h1 {
  margin: 0;
}

.hero-date {
  color: var(--ui-gold-700);
  font-size: 12px;
}

.hero-heading h1 {
  margin-top: 7px;
  font-size: clamp(23px, 7vw, 28px);
  line-height: 1.22;
  letter-spacing: -0.02em;
}

.hero-copy {
  max-width: 250px;
  margin-top: 9px;
  color: var(--ui-text-secondary);
  font-size: 13px;
  line-height: 1.55;
}

.flow-line { display: none; }

.flow-line i {
  position: absolute;
  top: -4px;
  width: 8px;
  height: 8px;
  border: 2px solid var(--ui-gold-400);
  border-radius: 50%;
  background: var(--ui-navy-800);
}

.flow-line i:nth-child(1) { left: 0; }
.flow-line i:nth-child(2) { left: 52%; }
.flow-line i:nth-child(3) { right: 0; }

.today-section,
.quick-section {
  position: relative;
  z-index: 1;
}

.today-section { margin-top: 0; }

.section-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  margin: 22px 2px 12px;
}

.section-heading h2,
.section-kicker,
.section-note {
  margin: 0;
}

.section-heading h2 {
  margin-top: 3px;
  color: var(--ui-text);
  font-size: 18px;
  line-height: 1.25;
}

.section-kicker {
  color: var(--ui-gold-700);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0.12em;
}

.section-note {
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  margin: 0;
}

.metric-card {
  display: flex;
  min-height: 96px;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 12px 8px;
  text-align: center;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
}

.metric-icon {
  display: grid;
  width: 44px;
  height: 44px;
  flex: 0 0 44px;
  place-items: center;
  border-radius: 14px;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 9%);
  font-size: 23px;
}

.metric-card--report .metric-icon {
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
}

.metric-card--approval .metric-icon {
  color: var(--ui-success);
  background: rgb(31 157 106 / 9%);
}

.metric-card--handover { font: inherit; color: var(--ui-text); }
button.metric-card--handover { cursor: pointer; }
.metric-card--handover .metric-icon { color: var(--ui-gold-700); background: var(--ui-gold-050); }

.metric-content {
  min-width: 0;
}

.metric-value {
  margin-top: 4px;
  font-size: 27px;
}

.metric-label {
  margin: 0;
  color: var(--ui-text-secondary);
  font-size: 12px;
}

.metric-error {
  display: grid;
  gap: 6px;
  min-height: 48px;
  color: var(--pm-red);
  font-size: 12px;
}

.metric-loading {
  display: grid;
  gap: 6px;
  min-height: 48px;
  font-size: 12px;
}

.metric-loading p {
  margin: 0;
}

.metric-loading button,
.metric-error button {
  width: fit-content;
  min-height: 44px;
  padding: 0 12px;
  border: 1px solid currentColor;
  border-radius: 8px;
  color: inherit;
  background: transparent;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.permission-alert {
  margin: 16px 0;
  padding: 14px 16px;
  border: 1px solid rgba(179, 54, 54, 0.35);
  border-radius: var(--pm-radius);
  color: var(--pm-red);
  background: var(--pm-surface);
}

.permission-alert p {
  margin: 6px 0 0;
  color: var(--pm-muted);
  font-size: 13px;
}

.quick-action {
  display: grid;
  min-height: 92px;
  place-items: center;
  align-content: center;
  gap: 8px;
  padding: 12px 8px;
  border: 1px solid var(--ui-border);
  border-radius: var(--ui-radius-lg);
  color: var(--ui-text);
  background: var(--ui-surface);
  box-shadow: var(--ui-shadow-card);
  font: inherit;
  font-size: 13px;
  font-weight: 700;
  text-align: center;
}

.quick-icon {
  display: grid;
  width: 42px;
  height: 42px;
  place-items: center;
  border-radius: 13px;
  color: var(--ui-blue-600);
  background: rgb(40 120 232 / 9%);
  font-size: 22px;
}

.quick-action--gold .quick-icon {
  color: var(--ui-gold-700);
  background: var(--ui-gold-050);
}

.quick-action--wide {
  grid-column: 1 / -1;
  min-height: 72px;
  grid-template-columns: 42px auto;
  justify-content: start;
  justify-items: start;
  padding-right: 18px;
  padding-left: 18px;
  text-align: left;
}

.quick-action--wide small {
  grid-column: 2;
  margin-top: -7px;
  color: var(--ui-text-secondary);
  font-size: 11px;
  font-weight: 500;
}

@media (max-width: 359px) {
  .hero-heading {
    display: grid;
  }

  .hero-actions {
    justify-content: flex-start;
  }

  .quick-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .quick-action--wide {
    grid-column: 1 / -1;
  }
}

</style>
