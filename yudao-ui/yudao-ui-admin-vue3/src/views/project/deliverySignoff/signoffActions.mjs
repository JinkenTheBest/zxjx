export const createSubmitLock = () => {
  let locked = false

  return async (operation) => {
    if (locked) return false
    locked = true
    try {
      await operation()
      return true
    } finally {
      locked = false
    }
  }
}

export const createSignoffThenRefresh = async ({ confirm, request, refresh }) => {
  try {
    await confirm()
  } catch (error) {
    if (error === 'cancel' || error === 'close') return false
    throw error
  }

  await request()
  await refresh()
  return true
}
