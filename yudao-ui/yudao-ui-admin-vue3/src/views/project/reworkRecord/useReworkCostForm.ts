import { computed, ref, reactive } from 'vue'
import type { ProjectReworkLaborReviseReqVO } from '@/api/project/quality/reworkRecord'
import { formatTaxMoney, isTaxRateLocked, taxRateError, taxRateText } from '@/views/project/shared/taxMoney'

export const today = () => {
  const date = new Date()
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
export const validFeeDate = (value: string) => {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value) || value < today()) return false
  const date = new Date(`${value}T00:00:00`)
  return !Number.isNaN(date.getTime()) && date.getFullYear() === Number(value.slice(0, 4))
    && date.getMonth() + 1 === Number(value.slice(5, 7)) && date.getDate() === Number(value.slice(8, 10))
}
export const validateReworkFee = (amount: string, taxRate: string, date: string, node: string) => {
  if (!/^\d{1,16}(\.\d{1,2})?$/.test(amount)) return `${node}失败：金额必须非负，最多16位整数和2位小数`
  const taxError = taxRateError(taxRate)
  if (taxError) return `${node}失败：${taxError}`
  if (!validFeeDate(date)) return `${node}失败：费用日期只能选择今天及以后`
  return ''
}
export const reworkFeeError = (failure: unknown) => {
  const message = (failure as { message?: unknown })?.message
  return typeof message === 'string' && message.startsWith('返工工费') && message.length < 180
    && !/[\r\n]|Exception|SQL|stack/i.test(message) ? message : '返工工费更正失败，请核对后重试'
}
interface ReworkCostRow {
  id: string | number
  status: string
  costAmount?: string | number
  originalCostAmount?: string | number | null
  taxRate?: string | number | null
  feeDate?: string
}
export const canCorrectCost = (row: ReworkCostRow) =>
  ['pending_recheck', 'recheck_qualified', 'recheck_unqualified'].includes(row.status)
  && row.costAmount != null && !!row.feeDate

export function useReworkCostForm(
  send: (id: string, data: ProjectReworkLaborReviseReqVO) => Promise<unknown>,
  hasPermission: () => boolean,
  onSaved: () => void
) {
  const visible = ref(false), saving = ref(false), error = ref('')
  const form = reactive({ costAmount: '', taxRate: '0', feeDate: today(), reason: '' })
  const target = ref<ReworkCostRow>()
  const taxLocked = computed(() => isTaxRateLocked(target.value?.taxRate))
  let requestId = '', signature = ''
  const open = (row: ReworkCostRow) => {
    if (saving.value || !hasPermission() || !canCorrectCost(row)) return
    target.value = { ...row }; requestId = ''; signature = ''; error.value = ''
    Object.assign(form, {
      costAmount: formatTaxMoney(row.originalCostAmount ?? row.costAmount),
      taxRate: taxRateText(row.taxRate),
      feeDate: row.feeDate,
      reason: ''
    })
    visible.value = true
  }
  const close = () => { if (!saving.value) visible.value = false }
  const save = async () => {
    const row = target.value
    if (saving.value || !visible.value || !row || !hasPermission()) return
    const costAmount = form.costAmount.trim(), taxRate = form.taxRate.trim() || '0', reason = form.reason.trim()
    error.value = validateReworkFee(costAmount, taxRate, form.feeDate, '返工工费更正')
    if (error.value) return
    if (!reason || reason.length > 500) {
      error.value = '返工工费更正失败：请填写更正原因，最多500字'; return
    }
    const content = { costAmount, taxRate, feeDate: form.feeDate, expectedAmount: String(row.costAmount),
      expectedFeeDate: row.feeDate!, reason }
    const nextSignature = JSON.stringify(content)
    if (signature !== nextSignature) { requestId = crypto.randomUUID(); signature = nextSignature }
    saving.value = true
    try {
      await send(String(row.id), { ...content, requestId })
      visible.value = false
      onSaved()
    } catch (failure) { error.value = reworkFeeError(failure) }
    finally { saving.value = false }
  }
  return { visible, saving, error, form, taxLocked, open, close, save }
}

