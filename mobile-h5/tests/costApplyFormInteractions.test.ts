import { defineComponent } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { Button, Field, Form } from 'vant'
import CostApplyFormPage from '@/views/CostApplyFormPage.vue'

const api = vi.hoisted(() => ({ create: vi.fn(), replace: vi.fn() }))
vi.mock('@/api/mobileApply', () => ({ createCostApply: api.create }))
vi.mock('vue-router', () => ({ useRouter: () => ({ back: vi.fn(), replace: api.replace }) }))
vi.mock('@/utils/permissions', () => ({ hasStoredPermission: () => true }))

const ProjectPicker = defineComponent({
  props: ['modelValue'],
  emits: ['update:modelValue'],
  template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />'
})
const CustomFields = defineComponent({
  setup(_, { expose }) { expose({ validate: () => true }) },
  template: '<div />'
})
const mountForm = () => mount(CostApplyFormPage, {
  attachTo: document.body,
  global: {
    components: { VanForm: Form, VanField: Field, VanButton: Button },
    stubs: { ProjectSelectField: ProjectPicker, CustomFieldsEditor: CustomFields, VanIcon: true, VanNavBar: true }
  }
})
const wrappers: ReturnType<typeof mountForm>[] = []
const readyForm = async () => {
  const wrapper = mountForm()
  wrappers.push(wrapper)
  for (const [field, value] of Object.entries({
    applyNo: 'FY-TEST', costType: '运输费', occurDate: '2026-08-31', amount: '59.99'
  })) {
    await wrapper.get(`[data-accessibility-field="${field}"] input`).setValue(value)
  }
  await wrapper.get('[data-accessibility-field="projectId"]').setValue('2087123349853548554')
  return wrapper
}
beforeEach(() => {
  api.create.mockReset()
  api.replace.mockReset().mockResolvedValue(undefined)
})
afterEach(() => { wrappers.splice(0).forEach((wrapper) => wrapper.unmount()) })

describe('cost draft interactions', () => {
  it('opens the date picker from both the field background and its input', async () => {
    const wrapper = await readyForm()
    const field = wrapper.get('[data-accessibility-field="occurDate"]')
    const input = field.get('input')
    const showPicker = vi.fn()
    Object.defineProperty(input.element, 'showPicker', { configurable: true, value: showPicker })
    await field.trigger('click')
    await input.trigger('click')
    expect(showPicker).toHaveBeenCalledTimes(2)
    expect(input.element.value).toBe('2026-08-31')
  })

  it('allows the bottom save button to retry after failure without losing inputs or Long precision', async () => {
    api.create.mockRejectedValueOnce(new Error('项目不存在')).mockResolvedValueOnce('123')
    const wrapper = await readyForm()
    await wrapper.get('.submit-button').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-test="submit-error"]').text()).toBe('项目不存在')
    expect(wrapper.get('[data-accessibility-field="amount"] input').element).toHaveProperty('value', '59.99')
    await wrapper.get('.submit-button').trigger('click')
    await flushPromises()
    expect(api.create).toHaveBeenCalledTimes(2)
    expect(api.create).toHaveBeenLastCalledWith(expect.objectContaining({ projectId: '2087123349853548554', amount: '59.99' }))
    expect(api.replace).toHaveBeenCalledWith('/applies')
  })

  it('blocks repeated submits while a save is pending', async () => {
    let finish!: (id: string) => void
    api.create.mockImplementation(() => new Promise<string>((resolve) => { finish = resolve }))
    const wrapper = await readyForm()
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(api.create).toHaveBeenCalledTimes(1)
    finish('123')
    await flushPromises()
  })

  it('retries only navigation after a successful save and failed return to the list', async () => {
    api.create.mockResolvedValue('123')
    api.replace.mockRejectedValueOnce(new Error('navigation failed')).mockResolvedValueOnce(undefined)
    const wrapper = await readyForm()
    await wrapper.get('.submit-button').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-test="submit-error"]').text()).toContain('草稿已保存')
    await wrapper.get('[data-test="submit-retry"]').trigger('click')
    await flushPromises()
    expect(api.create).toHaveBeenCalledTimes(1)
    expect(api.replace).toHaveBeenCalledTimes(2)
  })
})
