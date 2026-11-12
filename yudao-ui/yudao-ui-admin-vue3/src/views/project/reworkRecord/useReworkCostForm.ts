import { ref, reactive } from 'vue'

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
export const reworkFeeError = (failure: unknown) => {
  const message = (failure as { message?: unknown })?.message
  return typeof message === 'string' && message.startsWith('返工工费') && message.length < 180
    && !/[\r\n]|Exception|SQL|stack/i.test(message) ? message : '返工工费更正失败，请核对后重试'
}
interface ReworkCostRow {
  id: string | number
  status: string
  costAmount?: string | number
  feeDate?: string
}
export interface ReworkCostRequest {
  costAmount: string
  feeDate: string
  expectedAmount: string
  expectedFeeDate: string
  requestId: string
  reason: string
}
export const canCorrectCost = (row: ReworkCostRow) =>
  ['pending_recheck', 'recheck_qualified', 'recheck_unqualified'].includes(row.status)
  && row.costAmount != null && !!row.feeDate

export function useReworkCostForm(
  send: (id: string, data: ReworkCostRequest) => Promise<unknown>,
  hasPermission: () => boolean,
  onSaved: () => void
) {
  const visible = ref(false), saving = ref(false), error = ref('')
  const form = reactive({ costAmount: '', feeDate: today(), reason: '' })
  let target: ReworkCostRow | undefined, requestId = '', signature = ''
  const open = (row: ReworkCostRow) => {
    if (saving.value || !hasPermission() || !canCorrectCost(row)) return
    target = { ...row }; requestId = ''; signature = ''; error.value = ''
    Object.assign(form, { costAmount: String(row.costAmount), feeDate: row.feeDate, reason: '' })
    visible.value = true
  }
  const close = () => { if (!saving.value) visible.value = false }
  const save = async () => {
    if (saving.value || !visible.value || !target || !hasPermission()) return
    error.value = ''
    const costAmount = form.costAmount.trim(), reason = form.reason.trim()
    if (!/^\d{1,16}(\.\d{1,2})?$/.test(costAmount)) {
      error.value = '返工工费更正失败：金额必须非负，最多16位整数和2位小数'; return
    }
    if (!validFeeDate(form.feeDate)) {
      error.value = '返工工费更正失败：费用日期只能选择今天及以后'; return
    }
    if (!reason || reason.length > 500) {
      error.value = '返工工费更正失败：请填写更正原因，最多500字'; return
    }
    const content = { costAmount, feeDate: form.feeDate, expectedAmount: String(target.costAmount),
      expectedFeeDate: target.feeDate!, reason }
    const nextSignature = JSON.stringify(content)
    if (signature !== nextSignature) { requestId = crypto.randomUUID(); signature = nextSignature }
    saving.value = true
    try {
      await send(String(target.id), { ...content, requestId })
      visible.value = false
      onSaved()
    } catch (failure) { error.value = reworkFeeError(failure) }
    finally { saving.value = false }
  }
  return { visible, saving, error, form, open, close, save }
}

