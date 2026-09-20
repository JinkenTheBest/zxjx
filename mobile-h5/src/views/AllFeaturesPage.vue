<template>
  <section :class="embedded ? 'features-page features-embedded' : 'page page-with-nav features-page'">
    <van-nav-bar v-if="!embedded" :title="groupOnly || '全部功能'" left-arrow fixed class="luxury-nav" @click-left="goBack(router)" />
    <header class="features-heading">
      <span>WORKSPACE</span>
      <h2>{{ groupOnly ? '业务申请' : '全部业务操作' }}</h2>
      <p>{{ groupOnly ? '选择申请类型，查看单据或发起申请。' : '从项目推进到仓库交付，常用业务集中在这里。' }}</p>
    </header>
    <van-search v-model="keyword" placeholder="搜索功能名称" shape="round" aria-label="搜索功能名称" />
    <van-notice-bar v-if="denied" :text="`当前账号无权访问${denied}，请选择可用功能。`" wrapable />
    <div v-if="loading" class="features-loading"><van-loading vertical>正在读取可用功能</van-loading></div>
    <section v-else-if="error" class="features-error" role="alert">
      <strong>功能列表读取失败</strong><p>{{ error }}</p>
      <van-button size="small" type="primary" @click="load">重新读取</van-button>
    </section>
    <template v-else>
      <section v-for="group in groups" :key="group.name" class="features-group">
        <h2>{{ group.name }}<small>{{ group.entries.length }} 项</small></h2>
        <div class="features-grid">
          <button v-for="entry in group.entries" :key="entry.component" type="button" @click="router.push(entry.path)">
            <span class="feature-icon"><van-icon :name="entry.icon" aria-hidden="true" /></span>
            <span>{{ entry.title }}</span>
            <van-icon name="arrow" class="feature-arrow" aria-hidden="true" />
          </button>
        </div>
      </section>
      <van-empty v-if="!groups.length" :description="keyword ? '没有匹配的功能' : '当前账号暂无可用业务功能'" />
      <button type="button" class="refresh-features" @click="load"><van-icon name="replay" />刷新功能权限</button>
    </template>
  </section>
</template>

<script setup lang="ts">
import { goBack } from '@/router/goBack'
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { TOKEN_KEY, useAuthStore } from '@/stores/auth'
import { availableBusinessEntries, type BusinessEntry } from '@/router/businessMenuCatalog'

const router = useRouter()
const props = defineProps<{ embedded?: boolean; groupOnly?: string }>()
const route = useRoute()
const denied = computed(() => typeof route.query.denied === 'string' ? route.query.denied : '')
const auth = useAuthStore()
const keyword = ref('')
const loading = ref(false)
const error = ref('')
const groups = computed(() => {
  if (!auth.menuOwnerToken || auth.menuOwnerToken !== window.localStorage.getItem(TOKEN_KEY)) return []
  const result: Array<{ name: string; entries: BusinessEntry[] }> = []
  for (const entry of availableBusinessEntries(auth.businessMenus, auth.businessPermissions)) {
    if (props.groupOnly && entry.group !== props.groupOnly) continue
    if (!`${entry.title}${entry.group}`.includes(keyword.value.trim())) continue
    const existing = result.find((item) => item.name === entry.group)
    if (existing) existing.entries.push(entry)
    else result.push({ name: entry.group, entries: [entry] })
  }
  return result
})
async function load() {
  if (loading.value) return
  loading.value = true
  error.value = ''
  try { await auth.refreshBusinessMenus() }
  catch (cause) { error.value = cause instanceof Error ? cause.message : '读取失败，请稍后重试' }
  finally { loading.value = false }
}
onMounted(load)
</script>

<style scoped>
.features-page { max-width: 520px; width: 100%; box-sizing: border-box; margin-left: auto; margin-right: auto; padding-left: 18px; padding-right: 18px; background: linear-gradient(180deg, #f8fbff 0%, var(--ui-canvas) 48%, #edf3fa 100%); }
.features-heading { position: relative; overflow: hidden; padding: 18px 16px 15px; border: 1px solid rgb(14 42 82 / 10%); border-radius: var(--ui-radius-lg); background: rgb(255 255 255 / 98%); box-shadow: var(--ui-shadow-card); }
.features-heading::before { position: absolute; top: 0; right: 0; left: 0; height: 3px; background: linear-gradient(90deg, var(--ui-gold-600), rgb(230 185 92 / 0%)); content: ""; }
.features-heading > span { color: var(--ui-gold-700); font-size: 11px; font-weight: 700; letter-spacing: .12em; }
.features-heading h2 { margin: 9px 0; color: var(--ui-navy-950); font-size: 23px; }
.features-embedded { margin-top: 20px; }
.features-heading p { color: var(--ui-text-secondary); font-size: 13px; line-height: 1.6; }
.features-page :deep(.van-search) { margin-top: 14px; padding: 12px; border: 1px solid rgb(14 42 82 / 10%); border-radius: var(--ui-radius-lg); background: rgb(255 255 255 / 98%); box-shadow: var(--ui-shadow-card); }
.features-group { margin-top: 18px; }
.features-group h2 { display: flex; align-items: center; gap: 10px; font-size: 17px; color: var(--ui-navy-950); }
.features-group h2::before { width: 4px; height: 17px; border-radius: 4px; background: var(--ui-gold-700); content: ''; }
.features-group h2 small { margin-left: auto; color: var(--ui-text-secondary); font-size: 11px; font-weight: 400; }
.features-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.features-grid button { display: flex; align-items: center; gap: 10px; min-width: 0; min-height: 82px; padding: 14px 10px; border: 1px solid var(--ui-border); border-radius: var(--ui-radius-lg); background: var(--ui-surface); color: var(--ui-navy-950); font: inherit; font-size: 13px; text-align: left; box-shadow: var(--ui-shadow-card); }
.features-grid button > span:nth-child(2) { overflow-wrap: anywhere; }
.feature-icon { display: grid; flex: 0 0 34px; place-items: center; height: 38px; border-radius: 11px; background: #eff5ff; color: var(--ui-blue-600); font-size: 23px; }
.features-grid button:nth-child(even) .feature-icon { background: #fff8ed; color: var(--ui-gold-700); }
.feature-arrow { margin-left: auto; color: var(--ui-text-secondary); font-size: 12px; }
.features-loading, .features-error { padding: 36px 18px; text-align: center; }
.features-error { margin-top: 20px; border: 1px solid var(--ui-border); border-radius: 16px; background: white; }
.features-error p { color: var(--ui-text-secondary); }
.refresh-features { display: flex; align-items: center; justify-content: center; gap: 8px; width: 100%; min-height: 48px; margin: 20px 0; border: 1px solid rgb(40 120 232 / 24%); border-radius: var(--ui-radius-sm); background: white; color: var(--ui-blue-600); font: inherit; font-size: 13px; }
</style>
