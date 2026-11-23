export const validateLabor = (amount: string, feeDate: string, today: string): string => {
  if (!amount.trim()) return ''
  if (!/^\d{1,16}(\.\d{1,2})?$/.test(amount.trim())) return '追加工费金额须为非负数，最多16位整数、2位小数'
  const date = new Date(`${feeDate}T00:00:00`)
  const actual = `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`
  return !/^\d{4}-\d{2}-\d{2}$/.test(feeDate) || actual !== feeDate || feeDate < today ? '工费日期请选择当天或未来日期' : ''
}
export const laborTimingNote = (startTime: unknown): string => startTime != null && startTime !== ''
  ? '工序已开始：本次追加计入操作当月，未来工费日期不会延后入账；原工费归属不变。'
  : '工序未开始：追加累积初始工费，实际开始时计入；不按跨月均摊。'

interface LaborPayload { id: string; action: string; ownerDeptId: string; ownerUserId: string; reason?: string; additionalLaborAmount: string; taxRate: string; feeDate: string }
export const createLaborSubmission = (createId: () => string) => {
  let previous = '', requestId = ''
  return {
    reset() { previous = ''; requestId = '' },
    prepare(payload: LaborPayload): { additionalLaborAmount?: string; taxRate?: string; feeDate?: string; requestId?: string } {
      if (!payload.additionalLaborAmount.trim()) return {}
      const normalized = { ...payload, additionalLaborAmount: payload.additionalLaborAmount.trim() }
      const signature = JSON.stringify(normalized)
      if (signature !== previous) { requestId = createId(); previous = signature }
      return {
        additionalLaborAmount: normalized.additionalLaborAmount,
        taxRate: normalized.taxRate,
        feeDate: payload.feeDate,
        requestId
      }
    }
  }
}
