import { hasSession } from './session'
import { AUTH_ENTRY_PATH, resetTo } from './navigation'

export const requireSession = async (): Promise<boolean> => {
  if (hasSession()) return true
  await resetTo(AUTH_ENTRY_PATH)
  return false
}
