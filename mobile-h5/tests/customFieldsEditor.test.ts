import { existsSync, readFileSync } from 'node:fs'
import { resolve } from 'node:path'

import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import { defineComponent, nextTick, reactive } from 'vue'

import CustomFieldsEditor from '@/components/CustomFieldsEditor.vue'

const projectRoot = resolve(import.meta.dirname, '..')
const componentPath = resolve(projectRoot, 'src/components/CustomFieldsEditor.vue')
const customDataPages = [
  'AcceptanceApplicationPage.vue',
  'ApplyListPage.vue',
  'DeliverySignoffPage.vue',
  'MaterialApplyFormPage.vue',
  'CostApplyFormPage.vue',
  'ProductOutboundPage.vue',
  'WorkReportFormPage.vue'
]
const editableCustomDataPages = customDataPages.filter((fileName) => fileName !== 'ApplyListPage.vue')

interface CustomFieldsEditorHandle {
  isValid: boolean
  validate: () => boolean
}

describe('H5 global custom fields editor migration', () => {
  it('edits friendly rows while preserving untouched legacy value types', async () => {
    const legacyMeta = { level: 2, tags: ['A', 'B'] }
    const wrapper = mount(CustomFieldsEditor, {
      props: {
        modelValue: {
          meta: legacyMeta,
          enabled: true
        }
      }
    })

    expect(wrapper.get('[data-test="custom-data-value-1"]').element).toHaveProperty(
      'value',
      'level：2；tags：A、B'
    )
    expect(wrapper.text()).not.toContain('{"level"')

    await wrapper.get('[data-test="custom-data-add"]').trigger('click')
    await wrapper.get('[data-test="custom-data-key-3"]').setValue('note')
    await wrapper.get('[data-test="custom-data-value-3"]').setValue('keep')

    const emitted = wrapper.emitted<Record<string, unknown>[]>('update:modelValue') || []
    const latest = emitted.at(-1)?.[0]
    expect(latest).toEqual({
      meta: legacyMeta,
      enabled: true,
      note: 'keep'
    })
    expect(latest?.meta).toBe(legacyMeta)
  })

  it('shows an explicit error for an empty field name', async () => {
    const wrapper = mount(CustomFieldsEditor, { props: { modelValue: {} } })

    await wrapper.get('[data-test="custom-data-add"]').trigger('click')
    await wrapper.get('[data-test="custom-data-value-1"]').setValue('缺少名称')

    const editor = wrapper.vm as unknown as CustomFieldsEditorHandle
    expect(editor.isValid).toBe(false)
    expect(editor.validate()).toBe(false)
    expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    expect(wrapper.get('[role="alert"]').text()).toContain('自定义字段名称不能为空')
  })

  it('shows an explicit error for duplicate trimmed field names', async () => {
    const wrapper = mount(CustomFieldsEditor, { props: { modelValue: { source: 'A' } } })

    await wrapper.get('[data-test="custom-data-add"]').trigger('click')
    await wrapper.get('[data-test="custom-data-key-2"]').setValue(' source ')
    await wrapper.get('[data-test="custom-data-value-2"]').setValue('B')

    const editor = wrapper.vm as unknown as CustomFieldsEditorHandle
    expect(editor.isValid).toBe(false)
    expect(editor.validate()).toBe(false)
    expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    expect(wrapper.get('[role="alert"]').text()).toContain('自定义字段名称重复：source')
  })

  it('renders readonly values as readable field rows instead of JSON text', () => {
    const wrapper = mount(CustomFieldsEditor, {
      props: {
        readonly: true,
        modelValue: {
          source: '现场',
          options: { urgent: true, teams: ['A', 'B'] }
        }
      }
    })

    expect(wrapper.find('[data-test="custom-data-add"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('source')
    expect(wrapper.text()).toContain('现场')
    expect(wrapper.text()).toContain('urgent：是；teams：A、B')
    expect(wrapper.text()).not.toContain('{"urgent"')
  })

  it('keeps the active input stable for reactive v-model updates and still accepts parent resets', async () => {
    const Host = defineComponent({
      components: { CustomFieldsEditor },
      setup() {
        const form = reactive({ customData: { source: 'A' } as Record<string, unknown> })
        return { form }
      },
      template: '<CustomFieldsEditor v-model="form.customData" />'
    })
    const wrapper = mount(Host)
    const keyInput = wrapper.get('[data-test="custom-data-key-1"]')
    const originalInputElement = keyInput.element

    await keyInput.setValue('origin')
    await nextTick()

    expect(wrapper.get('[data-test="custom-data-key-1"]').element).toBe(originalInputElement)
    const host = wrapper.vm as unknown as { form: { customData: Record<string, unknown> } }
    expect(host.form.customData).toEqual({ origin: 'A' })

    host.form.customData = { reset: 'B' }
    await nextTick()
    expect(wrapper.get('[data-test="custom-data-key-1"]').element).toHaveProperty('value', 'reset')
  })

  it('provides one application-level component with validation and mobile touch hooks', () => {
    expect(existsSync(componentPath)).toBe(true)
    const source = existsSync(componentPath) ? readFileSync(componentPath, 'utf8') : ''

    expect(source).toContain('字段名称')
    expect(source).toContain('字段内容')
    expect(source).toContain('自定义字段名称不能为空')
    expect(source).toContain('自定义字段名称重复')
    expect(source).toContain('isValid')
    expect(source).toContain('defineExpose')
    expect(source).toContain('min-height: 48px')
  })

  it.each(customDataPages)('migrates %s away from local JSON/customData editors', (fileName) => {
    const source = readFileSync(resolve(projectRoot, 'src/views', fileName), 'utf8')

    expect(source).toContain('CustomFieldsEditor')
    expect(source).not.toContain('customDataEntries')
    expect(source).not.toContain('buildCustomData')
    expect(source).not.toContain('formatCustomData')
    expect(source).not.toContain('JSON.stringify')
  })

  it.each(editableCustomDataPages)('blocks %s submission against the editor local validity', (fileName) => {
    const source = readFileSync(resolve(projectRoot, 'src/views', fileName), 'utf8')

    expect(source).toContain('customFieldsEditor.value?.validate() !== true')
  })
})
