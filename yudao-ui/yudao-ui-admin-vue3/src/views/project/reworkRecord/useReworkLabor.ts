import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { ProjectReworkRecordApi, type ProjectReworkRecordVO, type ProjectReworkLaborVO,
  type ProjectReworkLaborCreateReqVO, type ProjectReworkLaborReviseReqVO } from '@/api/project/quality/reworkRecord'
import { formatTaxMoney, taxRateText } from '@/views/project/shared/taxMoney'
import { today, validateReworkFee } from './useReworkCostForm'

const failureText = (failure: unknown, node: string) => {
  const message = (failure as { message?: unknown })?.message
  return typeof message === 'string' && message.startsWith('返工工费') && message.length < 180
    && !/[\r\n]|Exception|SQL|stack/i.test(message) ? message : `${node}失败，请核对后重试`
}
export function useReworkLabor(record: () => ProjectReworkRecordVO, hasPermission: () => boolean, onSaved: () => void) {
  const rows = ref<ProjectReworkLaborVO[]>([]), page = ref(1), total = ref(0), loading = ref(false), error = ref(''), notice = ref('')
  const createOpen = ref(false), creating = ref(false), createError = ref('')
  const createForm = reactive({ costAmount: '', taxRate: '0', feeDate: today(), remark: '' })
  const revisionTarget = ref<ProjectReworkLaborVO>(), revising = ref(false), reviseError = ref('')
  const reviseForm = reactive({ costAmount: '', taxRate: '0', feeDate: today(), reason: '' })
  const resetReviseForm = (row: ProjectReworkLaborVO) => Object.assign(reviseForm, {
    costAmount: formatTaxMoney(row.originalCostAmount ?? row.costAmount),
    taxRate: taxRateText(row.taxRate),
    feeDate: row.feeDate,
    reason: ''
  })
  const readOnly = computed(() => record().status === 'voided')
  const canAdd = computed(() => hasPermission() && !readOnly.value && ['pending_rectification', 'rectifying'].includes(record().status) && !loading.value && !error.value)
  const canRevise = computed(() => hasPermission() && !readOnly.value)
  let sequence = 0, disposed = false
  let createRequest: { signature: string; payload: ProjectReworkLaborCreateReqVO } | undefined
  let revisionRequest: { signature: string; payload: ProjectReworkLaborReviseReqVO } | undefined
  let revisionDraft: ProjectReworkLaborVO | undefined

  const load = async () => {
    const current = ++sequence, id = String(record().id)
    loading.value = true; error.value = ''
    try {
      const result = await ProjectReworkRecordApi.laborPage(id, page.value, 10)
      if (disposed || current !== sequence || id !== String(record().id)) return false
      rows.value = result.list; total.value = result.total
      return true
    } catch (failure) {
      if (!disposed && current === sequence) error.value = failureText(failure, '返工工费明细查询')
      return false
    } finally { if (!disposed && current === sequence) loading.value = false }
  }
  const openCreate = () => {
    if (!canAdd.value || creating.value || revising.value) return
    if (!createError.value) {
      Object.assign(createForm, { costAmount: '', taxRate: '0', feeDate: today(), remark: '' })
      createRequest = undefined
    }
    notice.value = ''; createOpen.value = true
  }
  const closeCreate = () => { if (!creating.value) createOpen.value = false }
  const create = async () => {
    if (creating.value || revising.value || !createOpen.value) return
    if (!canAdd.value) { createError.value = '返工工费上报失败：仅有修改权限的待整改或整改中记录可以新增工费'; return }
    const costAmount = createForm.costAmount.trim(), taxRate = createForm.taxRate.trim() || '0', remark = createForm.remark.trim()
    createError.value = validateReworkFee(costAmount, taxRate, createForm.feeDate, '返工工费上报')
    if (createError.value) return
    if (remark.length > 500) { createError.value = '返工工费上报失败：备注最多500字'; return }
    const id = String(record().id), content = { costAmount, taxRate, feeDate: createForm.feeDate, remark }
    const signature = JSON.stringify({ id, ...content })
    if (createRequest?.signature !== signature) createRequest = { signature, payload: { ...content, requestId: crypto.randomUUID() } }
    creating.value = true
    try {
      await ProjectReworkRecordApi.createLabor(id, createRequest.payload)
      if (disposed || id !== String(record().id)) return
      createOpen.value = false; createRequest = undefined; createError.value = ''
      notice.value = '返工工费已上报，已计入实际成本'; page.value = 1
      await load(); onSaved()
    } catch (failure) {
      if (!disposed && id === String(record().id)) createError.value = failureText(failure, '返工工费上报')
    } finally { if (!disposed && id === String(record().id)) creating.value = false }
  }
  const openRevise = (row: ProjectReworkLaborVO) => {
    if (!canRevise.value || creating.value || revising.value) return
    if (!reviseError.value || String(revisionDraft?.id) !== String(row.id)) {
      revisionDraft = { ...row }; revisionRequest = undefined; reviseError.value = ''
      resetReviseForm(row)
    }
    revisionTarget.value = { ...revisionDraft! }; notice.value = ''
  }
  const closeRevise = () => { if (!revising.value) revisionTarget.value = undefined }
  const restartRevise = async () => {
    if (!revisionTarget.value || !canRevise.value || loading.value || creating.value || revising.value) return
    const id = String(revisionTarget.value.id), parentId = String(record().id)
    const loaded = await load()
    if (disposed || parentId !== String(record().id) || String(revisionTarget.value?.id) !== id) return
    if (!canRevise.value) return
    if (!loaded) { reviseError.value = '返工工费更正重填失败：未能读取最新工费，请重试查询；本次草稿已保留'; return }
    const latest = rows.value.find(row => String(row.id) === id)
    if (!latest) { reviseError.value = '返工工费更正重填失败：本笔工费不在当前页，请查询所在页后重试'; return }
    revisionDraft = { ...latest }; revisionTarget.value = { ...latest }; revisionRequest = undefined; reviseError.value = ''
    resetReviseForm(latest)
    notice.value = '已按最新工费重新填写，请核对金额、日期及更正原因'
  }
  const revise = async () => {
    if (revising.value || creating.value || loading.value || !revisionTarget.value) return
    if (!canRevise.value) { reviseError.value = readOnly.value ? '返工工费更正失败：已作废返工仅可查看' : '返工工费更正失败：没有返工修改权限'; return }
    const costAmount = reviseForm.costAmount.trim(), taxRate = reviseForm.taxRate.trim() || '0', reason = reviseForm.reason.trim()
    reviseError.value = validateReworkFee(costAmount, taxRate, reviseForm.feeDate, '返工工费更正')
    if (reviseError.value) return
    if (!reason || reason.length > 500) { reviseError.value = '返工工费更正失败：请填写更正原因，最多500字'; return }
    const parentId = String(record().id), target = revisionTarget.value
    const content = { costAmount, taxRate, feeDate: reviseForm.feeDate, expectedAmount: String(target.costAmount), expectedFeeDate: target.feeDate, reason }
    const signature = JSON.stringify({ id: String(target.id), ...content })
    if (revisionRequest?.signature !== signature) revisionRequest = { signature, payload: { ...content, requestId: crypto.randomUUID() } }
    revising.value = true
    try {
      await ProjectReworkRecordApi.reviseLabor(String(target.id), revisionRequest.payload)
      if (disposed || parentId !== String(record().id)) return
      revisionTarget.value = undefined; revisionDraft = undefined; revisionRequest = undefined; reviseError.value = ''
      notice.value = '返工工费已更正'; await load(); onSaved()
    } catch (failure) {
      if (!disposed && parentId === String(record().id)) reviseError.value = failureText(failure, '返工工费更正')
    } finally { if (!disposed && parentId === String(record().id)) revising.value = false }
  }
  watch(() => record().id, () => {
    createOpen.value = false; revisionTarget.value = undefined; creating.value = false; revising.value = false
    createRequest = undefined; revisionRequest = undefined; revisionDraft = undefined; createError.value = ''; reviseError.value = ''; notice.value = ''
    rows.value = []; total.value = 0; page.value = 1; void load()
  }, { immediate: true })
  onBeforeUnmount(() => { disposed = true; sequence++ })
  return { rows, page, total, loading, error, notice, readOnly, canAdd, canRevise, load,
    createOpen, createForm, createError, creating, openCreate, closeCreate, create,
    revisionTarget, reviseForm, reviseError, revising, openRevise, closeRevise, restartRevise, revise }
}
