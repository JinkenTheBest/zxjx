import { beforeEach, describe, expect, it, vi } from 'vitest'
import { getMaterialOption, getMaterialOptions } from '@/api/mobileMaterial'

const api = vi.hoisted(() => ({ get: vi.fn() }))
vi.mock('@/utils/request', () => ({ request: api }))
const material = { id: '9007199254740993', materialCode: 'M-001', materialName: '钢板', referencePrice: '30.00' }

beforeEach(() => api.get.mockReset())

describe('material selection API', () => {
  it('uses the login-only option endpoint for search and preserves Long IDs', async () => {
    api.get.mockResolvedValue({ list: [material], total: 1 })
    const params = { pageNo: 2, pageSize: 20, materialName: '钢板' }
    expect(await getMaterialOptions(params)).toEqual({ list: [material], total: 1 })
    expect(api.get).toHaveBeenCalledWith({ url: '/project/material/option-page', params })
  })

  it('uses the option endpoint rather than the management detail endpoint on edit', async () => {
    api.get.mockResolvedValue(material)
    expect(await getMaterialOption(material.id)).toEqual(material)
    expect(api.get).toHaveBeenCalledWith({
      url: '/project/material/option-get', params: { id: material.id }
    })
  })

  it('does not hide query failures as an empty list', async () => {
    api.get.mockRejectedValue(new Error('登录已过期'))
    await expect(getMaterialOptions({ pageNo: 1, pageSize: 20 })).rejects.toThrow('登录已过期')
  })

  it.each(['0.00', '9999999999999999.99', null])('preserves the material reference price %s', async (referencePrice) => {
    api.get.mockResolvedValue({ ...material, referencePrice })
    expect((await getMaterialOption(material.id)).referencePrice).toBe(referencePrice)
  })
})
