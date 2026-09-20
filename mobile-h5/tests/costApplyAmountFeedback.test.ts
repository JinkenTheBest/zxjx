import { mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'
import CostApplyFormPage from '@/views/CostApplyFormPage.vue'

vi.mock('vue-router', () => ({ useRouter: () => ({ back: vi.fn(), replace: vi.fn() }) }))
vi.mock('@/utils/permissions', () => ({ hasStoredPermission: () => true }))
vi.mock('@/api/mobileApply', () => ({ createCostApply: vi.fn() }))

const mountForm = () => mount(CostApplyFormPage, {
  global: {
    stubs: {
      ProjectSelectField: true,
      CustomFieldsEditor: true,
      VanNavBar: true,
      VanIcon: true,
      VanButton: { template: '<button><slot /></button>' },
      VanForm: { template: '<form><slot /></form>' },
      VanField: {
        props: ['modelValue', 'errorMessage'],
        emits: ['update:modelValue'],
        template: `<label><input :value="modelValue" @input="$emit('update:modelValue', $event.target.value)" /><span role="alert">{{ errorMessage }}</span></label>`
      }
    }
  }
})

describe('cost amount feedback and preview', () => {
  it('shows a precision error without rounding the input or previewing an invalid amount', async () => {
    const wrapper = mountForm()
    const field = wrapper.get('[data-accessibility-field="amount"]')
    const input = field.get('input')
    await input.setValue('59.9999999')
    expect(field.get('[role="alert"]').text()).toBe('金额最多保留两位小数')
    expect(input.element.value).toBe('59.9999999')
    expect(wrapper.get('.amount-preview strong').text()).toBe('—')

    await input.setValue('59.99')
    expect(field.get('[role="alert"]').text()).toBe('')
    expect(wrapper.get('.amount-preview strong').text()).toBe('¥ 59.99')
    wrapper.unmount()
  })

  it.each([
    ['59', '¥ 59.00'],
    ['59.9', '¥ 59.90'],
    ['0.01', '¥ 0.01'],
    ['9999999999999999.99', '¥ 9999999999999999.99']
  ])('previews %s with exact two-decimal string formatting', async (value, preview) => {
    const wrapper = mountForm()
    await wrapper.get('[data-accessibility-field="amount"] input').setValue(value)
    expect(wrapper.get('.amount-preview strong').text()).toBe(preview)
    wrapper.unmount()
  })

  it.each([
    ['0', '金额必须大于 0'],
    ['10000000000000000', '金额整数部分最多 16 位']
  ])('distinguishes invalid amount %s from excessive decimal precision', async (value, error) => {
    const wrapper = mountForm()
    await wrapper.get('[data-accessibility-field="amount"] input').setValue(value)
    expect(wrapper.get('[data-accessibility-field="amount"] [role="alert"]').text()).toBe(error)
    expect(wrapper.get('.amount-preview strong').text()).toBe('—')
    wrapper.unmount()
  })
})
