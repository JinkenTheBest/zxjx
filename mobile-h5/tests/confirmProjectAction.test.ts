import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  showConfirmDialog: vi.fn()
}))

vi.mock('vant', () => ({
  showConfirmDialog: mocks.showConfirmDialog
}))

import { confirmProjectAction } from '@/utils/confirmProjectAction'

describe('confirmProjectAction', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('returns true after confirmation', async () => {
    mocks.showConfirmDialog.mockResolvedValueOnce(undefined)

    await expect(confirmProjectAction({ title: '确认操作' })).resolves.toBe(true)
  })

  it.each(['cancel', 'close'])('returns false for dialog dismissal %s', async (dismissal) => {
    mocks.showConfirmDialog.mockRejectedValueOnce(dismissal)

    await expect(confirmProjectAction({ title: '确认操作' })).resolves.toBe(false)
  })

  it('keeps non-dismissal errors visible to the caller', async () => {
    const error = new Error('确认服务异常')
    mocks.showConfirmDialog.mockRejectedValueOnce(error)

    await expect(confirmProjectAction({ title: '确认操作' })).rejects.toBe(error)
  })
})
