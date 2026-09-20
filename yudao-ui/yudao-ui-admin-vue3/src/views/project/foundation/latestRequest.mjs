/**
 * @template {unknown[]} TArgs
 * @template TResult
 * @typedef {Object} LatestRequestOptions
 * @property {(...args: TArgs) => Promise<TResult>} request
 * @property {TArgs} args
 * @property {() => void} onStart
 * @property {(value: Awaited<TResult>) => void} onSuccess
 * @property {(error: unknown) => void} onError
 * @property {() => void} onFinish
 */

export const createLatestRequest = () => {
  let latestRequestId = 0

  /**
   * @template {unknown[]} TArgs
   * @template TResult
   * @param {LatestRequestOptions<TArgs, TResult>} options
   */
  const runLatestRequest = async ({ request, args, onStart, onSuccess, onError, onFinish }) => {
    const requestId = ++latestRequestId
    onStart()

    /** @type {{ success: true, value: Awaited<TResult> } | { success: false, error: unknown }} */
    let outcome
    try {
      outcome = { success: true, value: await request(...args) }
    } catch (error) {
      outcome = { success: false, error }
    }

    if (requestId !== latestRequestId) return

    try {
      if (outcome.success) {
        onSuccess(outcome.value)
      } else {
        onError(outcome.error)
      }
    } finally {
      if (requestId === latestRequestId) onFinish()
    }
  }

  return runLatestRequest
}
