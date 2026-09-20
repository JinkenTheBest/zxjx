import { ref, shallowRef, onMounted } from 'vue'
import { hasStoredPermission } from '@/utils/permissions'
export const statusNames: Record<string, string> = {
  DRAFT: '草稿',
  RELEASED: '已发布',
  IN_PROGRESS: '进行中',
  PARTIALLY_RECEIVED: '部分收货',
  PENDING_RECONCILIATION: '待对账',
  RECONCILED: '已对账',
  CANCELLED: '已取消',
  CONFIRMED: '已确认',
  REVERSED: '已冲销',
  ACTIVE: '启用',
  DISABLED: '停用',
}
export const failure = (error: unknown) =>
  error instanceof Error ? error.message : '操作失败，请重试'
export function useOutsourcingRegister<T extends { id: string }>(
  loadPage: (
    pageNo: number,
    keyword: string,
    status: string,
  ) => Promise<{ list: T[]; total: number }>,
  get: (id: string) => Promise<T>,
) {
  const rows = shallowRef<T[]>([]),
    detail = shallowRef<T>(),
    pageNo = ref(1),
    total = ref(0),
    keyword = ref(''),
    status = ref(''),
    loading = ref(false),
    error = ref('')
  const editing = shallowRef<T>(),
    editorVisible = ref(false)
  let loadSequence = 0
  let openSequence = 0
  async function load() {
    const sequence = ++loadSequence
    loading.value = true
    error.value = ''
    try {
      const data = await loadPage(
        pageNo.value,
        keyword.value.trim(),
        status.value,
      )
      if (sequence !== loadSequence) return
      rows.value = data.list
      total.value = data.total
    } catch (e) {
      if (sequence === loadSequence) error.value = failure(e)
    } finally {
      if (sequence === loadSequence) loading.value = false
    }
  }
  async function open(id: string, edit = false) {
    const sequence = ++openSequence
    error.value = ''
    try {
      const value = await get(id)
      if (sequence !== openSequence) return
      if (edit) {
        editing.value = value
        editorVisible.value = true
      } else detail.value = value
    } catch (e) {
      if (sequence === openSequence) error.value = failure(e)
    }
  }
  function create() {
    editing.value = undefined
    editorVisible.value = true
  }
  async function saved() {
    editorVisible.value = false
    detail.value = undefined
    await load()
  }
  function search() {
    pageNo.value = 1
    void load()
  }
  onMounted(load)
  return {
    rows,
    detail,
    pageNo,
    total,
    keyword,
    status,
    loading,
    error,
    editing,
    editorVisible,
    load,
    open,
    create,
    saved,
    search,
  }
}
export const permitted = (domain: string, action: string) =>
  hasStoredPermission(`project:outsourcing-${domain}:${action}`)
