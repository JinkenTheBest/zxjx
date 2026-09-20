import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({ get: vi.fn() }))

vi.mock('@/utils/request', () => ({
  request: { get: mocks.get },
  TENANT_ID_KEY: 'project_mobile_tenant_id'
}))

describe('mobile profile API', () => {
  beforeEach(() => vi.clearAllMocks())

  it('reads the formal logged-in profile endpoint', async () => {
    mocks.get.mockResolvedValue({ id: '9007199254740993' })
    const { getUserProfile } = await import('@/api/auth')

    await getUserProfile()

    expect(mocks.get).toHaveBeenCalledWith({ url: '/system/user/profile/get' })
  })
})
