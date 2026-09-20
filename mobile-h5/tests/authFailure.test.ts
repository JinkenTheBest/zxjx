import { beforeEach, describe, expect, it, vi } from 'vitest'

import { expireSessionForRequest, resolveLoginPath } from '@/utils/authFailure'

const requestMocks = vi.hoisted(() => ({
  get: vi.fn(),
  post: vi.fn()
}))

vi.mock('@/utils/request', () => ({
  request: requestMocks,
  TENANT_ID_KEY: 'project_mobile_tenant_id'
}))

beforeEach(() => {
  vi.resetModules()
  vi.clearAllMocks()
  window.localStorage.clear()
})

describe('authentication failure handling', () => {
  it('clears the current token and permission snapshot before redirecting under the H5 base', () => {
    const removeToken = vi.fn()
    const clearPermissions = vi.fn()
    const redirect = vi.fn()

    expect(expireSessionForRequest('current-token', {
      baseUrl: '/m/',
      clearPermissions,
      currentToken: () => 'current-token',
      redirect,
      removeToken
    })).toBe(true)

    expect(removeToken).toHaveBeenCalledTimes(1)
    expect(clearPermissions).toHaveBeenCalledTimes(1)
    expect(redirect).toHaveBeenCalledWith('/m/login')
    expect(resolveLoginPath('/m/')).toBe('/m/login')
  })

  it('does not let an old request clear a newer login', () => {
    const removeToken = vi.fn()
    const clearPermissions = vi.fn()
    const redirect = vi.fn()

    expect(expireSessionForRequest('old-token', {
      baseUrl: '/m/',
      clearPermissions,
      currentToken: () => 'new-token',
      redirect,
      removeToken
    })).toBe(false)

    expect(removeToken).not.toHaveBeenCalled()
    expect(clearPermissions).not.toHaveBeenCalled()
    expect(redirect).not.toHaveBeenCalled()
  })

  it('discovers tenant ids through the backend tenant-name endpoint', async () => {
    requestMocks.get.mockResolvedValue(42)
    const { getTenantIdByName } = await import('@/api/auth')

    await expect(getTenantIdByName('Acme')).resolves.toBe(42)
    expect(requestMocks.get).toHaveBeenCalledWith({
      url: '/system/tenant/get-id-by-name?name=Acme'
    })
  })

  it('clears the persisted tenant together with the session on logout', async () => {
    requestMocks.post.mockResolvedValue(true)
    window.localStorage.setItem('project_mobile_tenant_id', '42')
    const { logout } = await import('@/api/auth')

    await logout()

    expect(window.localStorage.getItem('project_mobile_tenant_id')).toBeNull()
  })
})
