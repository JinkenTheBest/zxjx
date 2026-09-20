export interface AuthFailureEnvironment {
  baseUrl: string
  currentToken: () => string | null
  removeToken: () => void
  clearPermissions: () => void
  redirect: (path: string) => void
}

export const resolveLoginPath = (baseUrl: string) => {
  const normalizedBase = baseUrl.endsWith('/') ? baseUrl : `${baseUrl}/`
  return `${normalizedBase}login`
}

export const expireSessionForRequest = (
  requestToken: string | undefined,
  environment: AuthFailureEnvironment
) => {
  if (!requestToken || requestToken !== environment.currentToken()) return false
  environment.removeToken()
  environment.clearPermissions()
  environment.redirect(resolveLoginPath(environment.baseUrl))
  return true
}
