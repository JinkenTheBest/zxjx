export const confirmProjectAction = async (confirm, content) => {
  try {
    await confirm(content)
    return true
  } catch (error) {
    if (error === 'cancel' || error === 'close') return false
    throw error
  }
}
