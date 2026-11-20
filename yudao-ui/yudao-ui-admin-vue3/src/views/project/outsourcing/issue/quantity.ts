import { toScaledQuantity } from '../../shared/quantity.mjs'

export type IssueStatus = 'DRAFT' | 'CONFIRMED' | 'REVERSED'

export const getIssueActions = (status: IssueStatus | string) => ({
  edit: status === 'DRAFT',
  delete: status === 'DRAFT',
  confirm: status === 'DRAFT',
  reverse: status === 'CONFIRMED'
})

export const canSubmitIssueDraft = (mode: 'create' | 'update', id?: string | number) =>
  mode === 'create' || (mode === 'update' && !!id)

export const normalizeActionReason = (reason: string) => {
  const normalizedReason = reason.trim()
  if (!normalizedReason) throw new Error('原因不能为空')
  if ([...normalizedReason].length > 500) throw new Error('原因不能超过 500 个字符')
  return normalizedReason
}

export const isPositiveQuantity = (value: string | number) => {
  try {
    return toScaledQuantity(value) > 0n
  } catch {
    return false
  }
}

export const hasFractionalQuantity = (value: string | number) => {
  try {
    return toScaledQuantity(value) % 10000n !== 0n
  } catch {
    return false
  }
}

export interface IssueQuantityInput {
  plannedQuantity: string | number
  cancelledQuantity: string | number
  confirmedNetQuantity: string | number
  draftQuantity: string | number
}

export const validateIssueQuantity = (input: IssueQuantityInput) => {
  try {
    const plannedQuantity = toScaledQuantity(input.plannedQuantity)
    const cancelledQuantity = toScaledQuantity(input.cancelledQuantity)
    const confirmedNetQuantity = toScaledQuantity(input.confirmedNetQuantity)
    const draftQuantity = toScaledQuantity(input.draftQuantity)
    if (draftQuantity <= 0n) return '发料数量必须大于 0'
    const remainingIssueQuantity = plannedQuantity - cancelledQuantity - confirmedNetQuantity
    if (remainingIssueQuantity < 0n || draftQuantity > remainingIssueQuantity) {
      return '发料数量不能超过剩余可发数量'
    }
    return undefined
  } catch {
    return '发料数量格式不正确'
  }
}
