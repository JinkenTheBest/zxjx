const dialogCancellationValues = new Set(['cancel', 'close'])

export const createFormSessionGuard = () => {
  let activeSessionId = 0

  return {
    startSession: () => ++activeSessionId,
    invalidate: () => {
      activeSessionId += 1
    },
    isActive: (sessionId) => sessionId === activeSessionId
  }
}

export const runSessionMutation = async ({
  sessionGuard,
  sessionId,
  request,
  isSuccessful,
  onStart,
  onFinish,
  onSuccess,
  onUnsuccessful = () => undefined
}) => {
  if (!sessionGuard.isActive(sessionId)) return false
  onStart()

  let result
  try {
    result = await request()
  } catch (error) {
    if (sessionGuard.isActive(sessionId)) onFinish()
    throw error
  }

  if (!sessionGuard.isActive(sessionId)) return false
  const successful = isSuccessful(result)
  onFinish()
  if (!successful) {
    onUnsuccessful(result)
    return false
  }

  await onSuccess(result)
  return true
}

export const isPlanActionAllowed = (plan, action) => {
  const actionMap = { edit: 'EDIT', submit: 'SUBMIT', delete: 'DELETE', withdraw: 'WITHDRAW' }
  return plan.availableActions?.includes(actionMap[action]) === true
}

export const runConfirmedPlanAction = async ({ confirm, content, request, onUnsuccessful }) => {
  try {
    await confirm(content)
  } catch (error) {
    if (dialogCancellationValues.has(error)) return false
    throw error
  }

  const result = await request()
  if (result !== true) {
    onUnsuccessful?.()
    return false
  }
  return true
}

const runReasonedPlanAction = async ({
  plan,
  objectName = '计划审批',
  reason,
  warn,
  confirm,
  request,
  onUnsuccessful
}) => {
  const normalizedReason = reason.trim()
  if (!normalizedReason) {
    warn('撤回原因不能为空')
    return false
  }

  return runConfirmedPlanAction({
    confirm,
    content: `确认撤回${objectName} ${plan.planNo} 吗？撤回后当前审批流程将终止。`,
    request: () => request(plan.id, normalizedReason),
    onUnsuccessful
  })
}

export const withdrawPlanWithConfirmation = (options) =>
  runReasonedPlanAction(options)
