import { ref, watch } from 'vue'
import { AiDashboardApi, type AiDashboard, type AiEvidenceKey, type AiSource } from '@/api/aiDashboard'
import { requireSession } from '@/platform/pageAccess'
import { decidePermission } from '@/platform/permissions'
import { authState } from '@/stores/auth'

const hasAccess = () => decidePermission('project:ai:query') === 'allowed'

export function useAiInsights() {
  const dashboard = ref<AiDashboard>(), loading = ref(false), error = ref(''), allowed = ref(hasAccess())
  let generation = 0, active = false, disposed = false
  const clear = () => { generation++; dashboard.value = undefined; loading.value = false }
  const syncPermission = () => {
    allowed.value = hasAccess()
    // 认证刷新后旧快照不继续展示；再次读取仍由原接口校验当前范围。
    clear()
    if (!allowed.value) error.value = 'AI分析读取：当前账号没有查看权限'
    else if (active && !disposed) void load()
  }
  const load = async () => {
    if (loading.value || disposed || !active) return false
    allowed.value = hasAccess()
    if (!allowed.value) { clear(); error.value = 'AI分析读取：当前账号没有查看权限'; return false }
    const current = ++generation
    loading.value = true; dashboard.value = undefined; error.value = ''
    try {
      if (!await requireSession() || current !== generation || disposed || !active) return false
      const result = await AiDashboardApi.latest()
      if (current !== generation || disposed || !active) return false
      if (!hasAccess()) { allowed.value = false; clear(); error.value = 'AI分析读取：当前账号没有查看权限'; return false }
      dashboard.value = result ?? undefined
      return true
    } catch {
      if (current === generation && !disposed && active) { dashboard.value = undefined; error.value = 'AI分析读取失败：请刷新重试，或联系管理员核对分析结果' }
      return false
    } finally { if (current === generation && !disposed) loading.value = false }
  }
  const activate = () => { active = true; return load() }
  const deactivate = () => { active = false; clear() }
  // refreshAuth先更新authState再写storage，默认异步侦听读取完成后的权限快照。
  const stop = watch(() => [authState.permissions, authState.token, authState.ready], syncPermission)
  const dispose = () => { disposed = true; deactivate(); stop() }
  return { dashboard, loading, error, allowed, load, activate, deactivate, dispose }
}

export function useAiEvidence(key: () => AiEvidenceKey) {
  const rows = ref<AiSource[]>([]), total = ref(0), expanded = ref(false), loaded = ref(false), loading = ref(false), error = ref('')
  let generation = 0, pageNo = 1, disposed = false
  const signature = () => JSON.stringify([key().runId, key().sectionKey, key().findingId])
  const clear = () => { generation++; pageNo = 1; rows.value = []; total.value = 0; expanded.value = false; loaded.value = false; loading.value = false; error.value = '' }
  const load = async () => {
    if (disposed || loading.value) return
    if (!hasAccess()) { clear(); error.value = '业务依据读取：当前账号没有查看权限'; return }
    if (loaded.value && rows.value.length >= total.value) return
    const current = generation, currentKey = signature(), query = { ...key(), pageNo, pageSize: 10 }
    loading.value = true; error.value = ''
    try {
      const page = await AiDashboardApi.sources(query)
      if (disposed || current !== generation || currentKey !== signature()) return
      if (!hasAccess()) { clear(); error.value = '业务依据读取：当前账号没有查看权限'; return }
      if (!page.list.length && rows.value.length < page.total || page.total < rows.value.length + page.list.length || page.list.some(item => rows.value.some(old => old.id === item.id))) throw new Error('业务依据分页结果不一致')
      rows.value.push(...page.list); total.value = page.total; loaded.value = true; pageNo++
    } catch {
      if (!disposed && current === generation && currentKey === signature()) error.value = '业务依据读取失败：请重试当前页'
    } finally { if (!disposed && current === generation) loading.value = false }
  }
  const toggle = async () => { expanded.value = !expanded.value; if (expanded.value && !loaded.value) await load() }
  const stopKey = watch(signature, clear)
  const stopAuth = watch(() => [authState.permissions, authState.token, authState.ready], clear)
  const dispose = () => { disposed = true; clear(); stopKey(); stopAuth() }
  return { rows, total, expanded, loaded, loading, error, load, toggle, dispose }
}
