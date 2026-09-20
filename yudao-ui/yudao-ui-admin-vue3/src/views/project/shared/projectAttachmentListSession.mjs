export const createAttachmentListSession = () => {
  let latestRequestId = 0

  return {
    /** @param {() => void} onStart */
    start(onStart) {
      const requestId = ++latestRequestId
      onStart()
      return requestId
    },

    /**
     * @param {number} requestId
     * @param {() => void} effect
     */
    runIfLatest(requestId, effect) {
      if (requestId !== latestRequestId) return false
      effect()
      return true
    }
  }
}
