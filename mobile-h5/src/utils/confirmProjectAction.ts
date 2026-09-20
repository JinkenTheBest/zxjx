import { showConfirmDialog } from 'vant'

export const confirmProjectAction = async (
  options: Parameters<typeof showConfirmDialog>[0]
): Promise<boolean> => {
  try {
    await showConfirmDialog(options)
    return true
  } catch (error) {
    if (error === 'cancel' || error === 'close') return false
    throw error
  }
}
