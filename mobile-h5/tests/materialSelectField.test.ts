import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Vant from 'vant'
import MaterialSelectField from '@/components/MaterialSelectField.vue'

const api = vi.hoisted(() => ({ page: vi.fn(), get: vi.fn() }))
vi.mock('@/api/mobileMaterial', () => ({ getMaterialOptions: api.page, getMaterialOption: api.get }))
const item = { id: '9007199254740993', materialCode: 'M-001', materialName: '钢板', referencePrice: '30.00' }
const wrappers: ReturnType<typeof mount>[] = []
const mountPicker = (modelValue = '') => {
  const wrapper = mount(MaterialSelectField, {
    props: { modelValue },
    global: { plugins: [Vant], stubs: { teleport: true } }
  })
  wrappers.push(wrapper)
  return wrapper
}
beforeEach(() => {
  api.page.mockReset().mockResolvedValue({ list: [item], total: 1 })
  api.get.mockReset().mockResolvedValue(item)
})
afterEach(() => {
  wrappers.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.useRealTimers()
})

describe('material name selector', () => {
  it('shows names and emits the unchanged Long string when selected', async () => {
    const wrapper = mountPicker()
    await wrapper.get('.van-field').trigger('click')
    await flushPromises()
    const option = wrapper.get('.material-picker__list .van-cell')
    expect(option.text()).toBe('钢板')
    await option.trigger('click')
    expect(wrapper.emitted('update:modelValue')).toEqual([[item.id]])
    expect(wrapper.emitted('select')).toEqual([[item]])
    expect(wrapper.get('.van-field__control').element).toHaveProperty('value', '钢板')
  })

  it('searches names and codes without duplicating matches', async () => {
    const wrapper = mountPicker()
    await wrapper.get('.van-field').trigger('click')
    await flushPromises()
    vi.useFakeTimers()
    await wrapper.get('.van-search input').setValue('钢')
    await vi.advanceTimersByTimeAsync(250)
    await flushPromises()
    expect(api.page).toHaveBeenCalledWith({ pageNo: 1, pageSize: 20, materialName: '钢' })
    expect(api.page).toHaveBeenCalledWith({ pageNo: 1, pageSize: 20, materialCode: '钢' })
    expect(wrapper.findAll('.material-picker__list .van-cell')).toHaveLength(1)
  })

  it('loads the current name on edit and clears it when the bound row changes', async () => {
    const wrapper = mountPicker(item.id)
    await flushPromises()
    expect(api.get).toHaveBeenCalledWith(item.id)
    expect(wrapper.emitted('select')).toBeUndefined()
    expect(wrapper.get('.van-field__control').element).toHaveProperty('value', '钢板')
    await wrapper.setProps({ modelValue: '' })
    expect(wrapper.get('.van-field__control').element).toHaveProperty('value', '')
  })

  it('shows query failures and supports explicit retry', async () => {
    api.page.mockRejectedValueOnce(new Error('没有物料查询权限'))
    const wrapper = mountPicker()
    await wrapper.get('.van-field').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('没有物料查询权限')
    await wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()
    expect(wrapper.get('.material-picker__list .van-cell').text()).toBe('钢板')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })
})
