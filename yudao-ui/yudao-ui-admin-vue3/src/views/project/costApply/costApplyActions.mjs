import { formatDecimalDisplay } from '../../../utils/numberDisplay.mjs'
export const canUseDraftActions = (record) =>
  ['EDIT', 'SUBMIT', 'DELETE'].every((action) => record.availableActions?.includes(action))

export const canChangeCostApply = (record) =>
  record.availableActions?.includes('CHANGE') === true

const MAX_AMOUNT_CENTS = 999999999999999999n

export const isValidCostAmount = (amount) => {
  if (typeof amount !== 'string' || !/^(?:0|[1-9]\d{0,15})(?:\.\d{1,2})?$/.test(amount)) {
    return false
  }
  const [integerPart, decimalPart = ''] = amount.split('.')
  const cents = BigInt(integerPart) * 100n + BigInt(`${decimalPart}00`.slice(0, 2))
  return cents > 0n && cents <= MAX_AMOUNT_CENTS
}

export const formatCostAmount = (amount) => formatDecimalDisplay(amount)

export const runCostApplySubmission = async (submitState, task) => {
  if (submitState.submitting) return false
  submitState.submitting = true
  try {
    await task()
    return true
  } finally {
    submitState.submitting = false
  }
}

const isDialogCancel = (error) => error === 'cancel' || error === 'close'

export const runCostApplyAction = async ({ confirm, request, onSuccess }) => {
  try {
    await confirm()
  } catch (error) {
    if (isDialogCancel(error)) return false
    throw error
  }

  await request()
  if (onSuccess) await onSuccess()
  return true
}
