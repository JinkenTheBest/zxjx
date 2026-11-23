import { computed, reactive, ref } from 'vue'
import { createReworkLabor, getReworkLaborPage, reviseReworkLabor, type ReworkLaborCreate, type ReworkLaborRecord, type ReworkLaborRevision, type ReworkRecord } from '@/api/quality'
import { dateAllowed } from '@/domain/businessCalendar'
import { createRequestId, today } from '@/domain/businessDisplay'
import { isSavedTaxRateLocked, savedTaxRate, taxRateError } from '@/domain/taxAmount'

export const isReworkUnfinished = (status: string): boolean => ['pending_rectification', 'rectifying'].includes(status)
export const isReworkVoided = (status: string): boolean => status === 'voided'
export const canCorrectLegacyCost = (item: ReworkRecord): item is ReworkRecord & { costAmount: string; feeDate: string } =>
  ['pending_recheck', 'recheck_qualified', 'recheck_unqualified'].includes(item.status)
  && item.costAmount != null && item.costAmount !== '' && Boolean(item.feeDate)

export const validateReworkLabor = (amount: string, feeDate: string, minimum = today()): string => {
  if (!/^\d{1,16}(?:\.\d{1,2})?$/.test(amount)) return '金额须为非负数，整数最多16位、小数最多两位'
  if (!dateAllowed(feeDate, minimum)) return '工费日期须为有效日期，且只能选择今天及以后'
  return ''
}

// 保存完整原载荷，接口失败或明细刷新后均不能用有效结果重建原创建请求。
export const createReworkSubmission = <T extends object>(prefix: string) => {
  let signature = '', payload: (T & { requestId: string }) | undefined
  return {
    prepare(data: T): T & { requestId: string } {
      const next = JSON.stringify(data)
      if (!payload || signature !== next) {
        signature = next
        payload = { ...data, requestId: createRequestId(prefix) }
      }
      return { ...payload }
    },
    reset() { signature = ''; payload = undefined }
  }
}

export type ReworkRevisionInput = Omit<ReworkLaborRevision, 'requestId'>
export interface ReworkRevisionForm extends ReworkRevisionInput { taxRateLocked: boolean }

export const createReworkRevisionForm = (
  row: Pick<ReworkLaborRecord, 'costAmount' | 'originalCostAmount' | 'taxRate' | 'feeDate'>
): ReworkRevisionForm => ({
  costAmount: String(row.originalCostAmount ?? row.costAmount).replace(/(\.\d*?[1-9])0+$|\.0+$/, '$1'),
  taxRate: savedTaxRate(row.taxRate),
  taxRateLocked: isSavedTaxRateLocked(row.taxRate),
  feeDate: row.feeDate,
  expectedAmount: String(row.costAmount),
  expectedFeeDate: row.feeDate,
  reason: ''
})

export const reworkRevisionInput = (form: ReworkRevisionForm): ReworkRevisionInput => {
  const { costAmount, taxRate, feeDate, expectedAmount, expectedFeeDate, reason } = form
  return { costAmount: costAmount.trim(), taxRate: savedTaxRate(taxRate), feeDate, expectedAmount, expectedFeeDate, reason: reason.trim() }
}

export const useReworkLabor = (record: () => ReworkRecord, canUpdate: () => boolean, changed: () => void) => {
  const rows = ref<ReworkLaborRecord[]>([]), total = ref(0), pageNo = ref(1), loading = ref(false)
  const pageSize = 10
  const loadError = ref(''), createError = ref(''), revisionError = ref('')
  const createBusy = ref(false), revisionBusy = ref(false), editingId = ref('')
  const createForm = reactive({ costAmount: '', taxRate: '0', feeDate: today(), remark: '' })
  const revisionForms = reactive<Record<string, ReworkRevisionForm>>({})
  const creation = createReworkSubmission<Omit<ReworkLaborCreate, 'requestId'>>('uni-rework-labor-create')
  const revisions = new Map<string, ReturnType<typeof createReworkSubmission<ReworkRevisionInput>>>()
  const canEdit = computed(() => canUpdate() && !isReworkVoided(record().status))
  const canCreate = computed(() => canEdit.value && isReworkUnfinished(record().status))
  let loadSequence = 0

  const load = async (nextPage = pageNo.value) => {
    const sequence = ++loadSequence
    loading.value = true
    loadError.value = ''
    try {
      const result = await getReworkLaborPage({ id: record().id, pageNo: nextPage, pageSize })
      if (sequence !== loadSequence) return
      rows.value = result.list
      total.value = result.total
      pageNo.value = nextPage
    } catch (reason) { if (sequence === loadSequence) loadError.value = reason instanceof Error ? reason.message : '返工月度工费读取：加载失败，请重试' }
    finally { if (sequence === loadSequence) loading.value = false }
  }

  const create = async (): Promise<boolean> => {
    if (createBusy.value) return false
    if (isReworkVoided(record().status)) { createError.value = '返工月度工费上报：已作废返工只读，不能新增工费'; return false }
    if (!canCreate.value) { createError.value = '返工月度工费上报：仅有修改权限且待整改或整改中的返工可以新增工费'; return false }
    const costAmount = createForm.costAmount.trim()
    const invalid = validateReworkLabor(costAmount, createForm.feeDate) || taxRateError(createForm.taxRate)
    if (invalid) { createError.value = `返工月度工费上报：${invalid}`; return false }
    const payload = creation.prepare({ costAmount, taxRate: savedTaxRate(createForm.taxRate), feeDate: createForm.feeDate, remark: createForm.remark.trim() || undefined })
    createBusy.value = true
    createError.value = ''
    try {
      await createReworkLabor(record().id, payload)
      creation.reset()
      Object.assign(createForm, { costAmount: '', taxRate: '0', feeDate: today(), remark: '' })
      changed()
      await load(1)
      return true
    } catch (reason) { createError.value = reason instanceof Error ? reason.message : '返工月度工费上报：提交失败，请重试'; return false }
    finally { createBusy.value = false }
  }

  const openRevision = (row: ReworkLaborRecord) => {
    if (isReworkVoided(record().status)) { revisionError.value = '返工月度工费更正：已作废返工只读，不能更正工费'; return }
    if (!canUpdate() || revisionBusy.value) return
    if (!revisionForms[row.id]) revisionForms[row.id] = createReworkRevisionForm(row)
    if (!revisions.has(row.id)) revisions.set(row.id, createReworkSubmission<ReworkRevisionInput>('uni-rework-labor-revision'))
    editingId.value = row.id
    revisionError.value = ''
  }

  const rebaseRevision = async (row: ReworkLaborRecord): Promise<boolean> => {
    if (revisionBusy.value) return false
    if (isReworkVoided(record().status)) { revisionError.value = '返工月度工费重填：已作废返工只读，不能重新填写'; return false }
    if (!canUpdate()) { revisionError.value = '返工月度工费重填：没有返工修改权限'; return false }
    if (!revisionForms[row.id]) { revisionError.value = '返工月度工费重填：请先打开本笔工费更正表单'; return false }
    const sequence = ++loadSequence
    revisionBusy.value = true
    loading.value = true
    revisionError.value = ''
    try {
      const result = await getReworkLaborPage({ id: record().id, pageNo: pageNo.value, pageSize })
      if (isReworkVoided(record().status)) throw new Error('返工月度工费重填：已作废返工只读，保留原草稿，不能重新填写')
      if (sequence !== loadSequence) { revisionError.value = '返工月度工费重填：明细读取已更新，请再次选择按最新值重新填写'; return false }
      const latest = result.list.find((item) => item.id === row.id)
      if (!latest) throw new Error('返工月度工费重填：当前页未找到本笔工费，请刷新并定位本笔后重试')
      rows.value = result.list
      total.value = result.total
      loadError.value = ''
      revisionForms[row.id] = createReworkRevisionForm(latest)
      revisions.set(row.id, createReworkSubmission<ReworkRevisionInput>('uni-rework-labor-revision'))
      editingId.value = row.id
      return true
    } catch (reason) { revisionError.value = reason instanceof Error ? reason.message : '返工月度工费重填：最新工费读取失败，请重试'; return false }
    finally { revisionBusy.value = false; if (sequence === loadSequence) loading.value = false }
  }

  const revise = async (row: ReworkLaborRecord): Promise<boolean> => {
    if (revisionBusy.value) return false
    if (isReworkVoided(record().status)) { revisionError.value = '返工月度工费更正：已作废返工只读，不能更正工费'; return false }
    if (!canUpdate()) { revisionError.value = '返工月度工费更正：没有返工修改权限'; return false }
    const form = revisionForms[row.id]
    if (!form) { revisionError.value = '返工月度工费更正：请先打开本笔工费更正表单'; return false }
    const invalid = validateReworkLabor(form.costAmount.trim(), form.feeDate) || taxRateError(form.taxRate)
    if (invalid) { revisionError.value = `返工月度工费更正：${invalid}`; return false }
    if (!form.reason.trim()) { revisionError.value = '返工月度工费更正：请填写更正原因'; return false }
    const payload = revisions.get(row.id)!.prepare(reworkRevisionInput(form))
    revisionBusy.value = true
    revisionError.value = ''
    try {
      if (await reviseReworkLabor(row.id, payload) !== true) throw new Error('返工月度工费更正：服务未确认更正成功，请重试')
      revisions.delete(row.id)
      delete revisionForms[row.id]
      editingId.value = ''
      changed()
      await load()
      return true
    } catch (reason) { revisionError.value = reason instanceof Error ? reason.message : '返工月度工费更正：提交失败，请重试'; return false }
    finally { revisionBusy.value = false }
  }

  return { rows, total, pageNo, pageSize, loading, loadError, createError, revisionError, createBusy, revisionBusy, editingId, createForm, revisionForms, canEdit, canCreate, load, create, openRevision, rebaseRevision, revise }
}
