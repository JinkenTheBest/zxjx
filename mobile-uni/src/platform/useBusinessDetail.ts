import { ref, shallowRef } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { authState, refreshAuth } from '@/stores/auth'
import { normalizeLongId } from '@/domain/longId'
import { requireSession } from './pageAccess'
import { decidePermission } from './permissions'
import { useReadOnlySource } from './useReadOnlySource'

// 独立详情页共用读取生命周期；领域字段与业务动作仍由各页面负责。
export const useBusinessDetail = <T>(node: string, permission: () => string, read: (id: string) => Promise<T>) => {
  const id = ref(''), detail = shallowRef<T>(), loading = ref(false), error = ref('')
  let request = 0
  const access = useReadOnlySource(() => true, permission, () => {
    request++; detail.value = undefined; loading.value = false
    error.value = `${node}：页面或访问权限已变化，请重新加载`
  })
  const load = async () => {
    if (!await requireSession()) return
    try { if (!authState.ready) await refreshAuth() }
    catch { error.value = `${node}：权限读取失败，请重试`; return }
    const current = access.capture(), revision = ++request
    detail.value = undefined; error.value = ''; loading.value = false
    if (!normalizeLongId(id.value)) { error.value = `${node}：缺少有效记录编号`; return }
    if (decidePermission(permission()) !== 'allowed') { error.value = `${node}：当前账号没有查看权限`; return }
    if (!current()) return
    loading.value = true
    try {
      const result = await read(id.value)
      if (current() && revision === request) detail.value = result
    } catch (cause) {
      if (current() && revision === request) error.value = cause instanceof Error ? cause.message : `${node}：加载失败，请重试`
    } finally { if (current() && revision === request) loading.value = false }
  }
  onShow(load)
  return { id, detail, loading, error, load }
}
