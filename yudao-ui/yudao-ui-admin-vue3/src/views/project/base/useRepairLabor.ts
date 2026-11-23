import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RepairLaborApi, type RepairLaborRow, type RepairLaborSummary } from '@/api/project/repairLabor'
import { getSimpleDeptList } from '@/api/system/dept'
import { getSimpleUserList } from '@/api/system/user'
import { taxRateError } from '@/views/project/shared/taxMoney'

const today = () => {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
const failureText = (failure: unknown, node: string) => {
  const message = (failure as { message?: unknown })?.message
  return typeof message === 'string' && message.startsWith('维修普通工费') && message.length < 180 && !/[\r\n]/.test(message)
    ? message : `${node}失败，请稍后重试`
}

export function useRepairLabor(projectId: () => string, hasPermission: () => boolean, onSaved: () => void) {
  const rows = ref<RepairLaborRow[]>([]), summary = ref<RepairLaborSummary>()
  const page = ref(1), total = ref(0), loading = ref(false), error = ref('')
  const formOpen = ref(false), amount = ref(''), feeDate = ref(today()), formError = ref('')
  const taxRate = ref('0')
  const saving = ref(false), notice = ref('')
  const ownerDeptId = ref(''), ownerUserId = ref(''), ownersLoading = ref(false)
  const deptOptions = ref<{ id: string; name: string }[]>([])
  const users = ref<{ id: string; name: string; deptId: string }[]>([])
  const userOptions = computed(() => users.value.filter(user => user.deptId === ownerDeptId.value))
  let ownerSequence = 0
  watch(ownerDeptId, () => { ownerUserId.value = '' })
  const canAdd = computed(() => hasPermission() && !!summary.value && !summary.value.locked && !loading.value && !error.value)
  let sequence = 0, disposed = false, requestId = ''

  const load = async () => {
    const current = ++sequence, id = projectId()
    loading.value = true; error.value = ''; summary.value = undefined; rows.value = []; total.value = 0
    try {
      const [summaryData, records] = await Promise.all([RepairLaborApi.summary(id), RepairLaborApi.page(id, page.value)])
      if (disposed || current !== sequence || id !== projectId()) return
      summary.value = summaryData; rows.value = records.list; total.value = records.total
    } catch (failure) {
      if (!disposed && current === sequence) error.value = failureText(failure, '维修普通工费查询')
    } finally { if (!disposed && current === sequence) loading.value = false }
  }
  const open = async () => {
    if (!canAdd.value || saving.value) return
    amount.value = ''; feeDate.value = today(); formError.value = ''; notice.value = ''
    taxRate.value = '0'
    requestId = crypto.randomUUID(); formOpen.value = true
    ownerDeptId.value = ''; ownerUserId.value = ''; deptOptions.value = []; users.value = []
    ownersLoading.value = true
    const current = ++ownerSequence
    try {
      const [depts, people] = await Promise.all([getSimpleDeptList(), getSimpleUserList()])
      if (disposed || current !== ownerSequence || !formOpen.value) return
      deptOptions.value = depts.map(item => ({ id: String(item.id), name: item.name }))
      users.value = people.map(item => ({ id: String(item.id), name: item.nickname || item.username, deptId: item.deptId == null ? '' : String(item.deptId) }))
    } catch {
      if (!disposed && current === ownerSequence && formOpen.value) formError.value = '维修普通工费新增：部门或人员加载失败，请关闭后重新打开'
    } finally { if (current === ownerSequence) ownersLoading.value = false }
  }
  const save = async () => {
    if (saving.value || ownersLoading.value || !formOpen.value || !canAdd.value) return
    formError.value = ''
    if (!deptOptions.value.some(item => item.id === ownerDeptId.value) || !userOptions.value.some(item => item.id === ownerUserId.value)) {
      formError.value = '维修普通工费新增失败：请选择部门及该部门负责人'; return
    }
    if (!/^\d{1,16}(\.\d{1,2})?$/.test(amount.value)) {
      formError.value = '维修普通工费新增失败：请填写非负金额，最多16位整数和2位小数'; return
    }
    const rateIssue = taxRateError(taxRate.value)
    if (rateIssue) {
      formError.value = `维修普通工费新增失败：${rateIssue}`; return
    }
    const date = new Date(`${feeDate.value}T00:00:00`)
    if (!/^\d{4}-\d{2}-\d{2}$/.test(feeDate.value) || Number.isNaN(date.getTime()) || feeDate.value < today()
      || `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}` !== feeDate.value) {
      formError.value = '维修普通工费新增失败：费用日期只能选择今天及以后'; return
    }
    const id = projectId()
    const payload = { projectId: id, ownerDeptId: ownerDeptId.value, ownerUserId: ownerUserId.value, amount: amount.value, taxRate: taxRate.value.trim() || '0', feeDate: feeDate.value, requestId }
    saving.value = true
    try {
      await RepairLaborApi.create(payload)
      if (disposed || id !== projectId()) return
      formOpen.value = false; notice.value = '维修普通工费已保存'; page.value = 1
      await load()
      if (!disposed && id === projectId()) onSaved()
    } catch (failure) {
      if (!disposed && id === projectId()) formError.value = failureText(failure, '维修普通工费新增')
    } finally { if (!disposed && id === projectId()) saving.value = false }
  }
  watch(projectId, () => {
    formOpen.value = false; saving.value = false; notice.value = ''; formError.value = ''; page.value = 1
    ownerSequence++; ownersLoading.value = false
    void load()
  }, { immediate: true })
  onBeforeUnmount(() => { disposed = true; sequence++ })
  return { rows, summary, page, total, loading, error, formOpen, amount, taxRate, feeDate, formError, saving, notice, canAdd, today, open, save, load, ownerDeptId, ownerUserId, deptOptions, userOptions, ownersLoading }
}
