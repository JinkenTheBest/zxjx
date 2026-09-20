const preserveConfirmationError = (confirmationError, compensationError) => {
  if (
    confirmationError instanceof Error &&
    Object.isExtensible(confirmationError) &&
    !Object.prototype.hasOwnProperty.call(confirmationError, 'compensationError')
  ) {
    Object.defineProperty(confirmationError, 'compensationError', {
      configurable: true,
      value: compensationError,
      writable: true
    })
    return confirmationError
  }

  const wrappedError = new Error('Inbound confirmation and failure recovery both failed', {
    cause: confirmationError
  })
  Object.defineProperty(wrappedError, 'compensationError', {
    configurable: true,
    value: compensationError,
    writable: true
  })
  return wrappedError
}

export const confirmInboundThenRefresh = async ({
  confirmInbound,
  onConfirmed,
  refresh,
  onConfirmFailed
}) => {
  try {
    await confirmInbound()
  } catch (confirmationError) {
    try {
      await onConfirmFailed(confirmationError)
    } catch (compensationError) {
      throw preserveConfirmationError(confirmationError, compensationError)
    }
    throw confirmationError
  }

  await onConfirmed()
  await refresh()
}
