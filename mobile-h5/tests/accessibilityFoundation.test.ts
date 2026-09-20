import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import Vant from 'vant'

import BottomTabs from '@/views/components/BottomTabs.vue'
import App from '@/App.vue'
import CostApplyFormPage from '@/views/CostApplyFormPage.vue'
import MaterialApplyFormPage from '@/views/MaterialApplyFormPage.vue'
import { storePermissions } from '@/utils/permissions'

const formMocks = vi.hoisted(() => ({
  createCostApply: vi.fn(),
  createMaterialRequisition: vi.fn(),
  router: {
    back: vi.fn(),
    replace: vi.fn()
  },
  showSuccessToast: vi.fn()
}))

vi.mock('@/api/mobileApply', () => ({
  createCostApply: formMocks.createCostApply,
  createMaterialRequisition: formMocks.createMaterialRequisition
}))

vi.mock('vue-router', () => ({
  useRouter: () => formMocks.router
}))

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')
  return {
    ...actual,
    showSuccessToast: formMocks.showSuccessToast
  }
})

const mobileH5Root = resolve(dirname(fileURLToPath(import.meta.url)), '..')
let injectedStyle: HTMLStyleElement | undefined

const stubs = {
  VanTabbar: {
    inheritAttrs: false,
    template: '<nav v-bind="$attrs"><slot /></nav>'
  },
  VanTabbarItem: {
    inheritAttrs: false,
    props: ['ariaCurrent', 'icon', 'name', 'to'],
    template: '<a :aria-current="ariaCurrent" :data-name="name" :href="to"><slot /></a>'
  }
}

afterEach(() => {
  injectedStyle?.remove()
  injectedStyle = undefined
})

beforeEach(() => {
  vi.clearAllMocks()
  storePermissions([
    'project:cost-apply:create',
    'project:material-requisition:create',
    'project:cost-apply:query',
    'project:process-task:query',
    'project:work-report:query',
    'project:approval:query'
  ])
  formMocks.createCostApply.mockResolvedValue(1)
  formMocks.createMaterialRequisition.mockResolvedValue(1)
})

describe('mobile accessibility foundation', () => {
  it('associates real Vant material required fields with labels and current errors', async () => {
    const wrapper = mount(MaterialApplyFormPage, {
      global: { plugins: [Vant] }
    })

    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const requiredFields = [
      ['requisitionNo', '单据号', 'material-apply-requisitionNo'],
      ['projectId', '项目 ID', 'material-apply-projectId'],
      ['materialId-0', '物料 ID', 'material-apply-item-0-materialId'],
      ['qty-0', '数量', 'material-apply-item-0-qty']
    ]
    for (const [name, labelText, inputId] of requiredFields) {
      const field = wrapper.findAll('.van-field').find((candidate) => candidate.find('label').text() === labelText)
      expect(field, `missing field ${name}`).toBeDefined()
      const input = field!.get('.van-field__control')
      const errorId = `${inputId}-error`
      expect(input.attributes('id')).toBe(inputId)
      expect(field!.get('label').attributes('for')).toBe(inputId)
      expect(input.attributes('aria-invalid')).toBe('true')
      expect(input.attributes('aria-describedby')).toBe(errorId)
      expect(field!.get('.van-field__error-message').attributes('id')).toBe(errorId)
    }

    const materialIdField = wrapper.findAll('.van-field').find((candidate) => candidate.find('label').text() === '物料 ID')!
    const quantityField = wrapper.findAll('.van-field').find((candidate) => candidate.find('label').text() === '数量')!
    const requisitionField = wrapper.findAll('.van-field').find((candidate) => candidate.find('label').text() === '单据号')!
    const projectField = wrapper.findAll('.van-field').find((candidate) => candidate.find('label').text() === '项目 ID')!
    await requisitionField.get('input').setValue('LL-2026-001')
    await projectField.get('input').setValue('20')
    await materialIdField.get('input').setValue('501')
    await quantityField.get('input').setValue('0')
    await flushPromises()

    expect(requisitionField.find('.van-field__error-message').exists()).toBe(false)
    expect(requisitionField.get('input').attributes('aria-invalid')).toBeUndefined()
    expect(requisitionField.get('input').attributes('aria-describedby')).toBeUndefined()
    expect(projectField.find('.van-field__error-message').exists()).toBe(false)
    expect(projectField.get('input').attributes('aria-invalid')).toBeUndefined()
    expect(projectField.get('input').attributes('aria-describedby')).toBeUndefined()
    expect(materialIdField.get('input').attributes('aria-invalid')).toBeUndefined()
    expect(materialIdField.get('input').attributes('aria-describedby')).toBeUndefined()
    expect(materialIdField.find('.van-field__error-message').exists()).toBe(false)
    expect(quantityField.get('input').attributes('aria-invalid')).toBe('true')

    await quantityField.get('input').setValue('3')
    await flushPromises()

    expect(quantityField.get('input').attributes('aria-invalid')).toBeUndefined()
    expect(quantityField.get('input').attributes('aria-describedby')).toBeUndefined()
    expect(quantityField.find('.van-field__error-message').exists()).toBe(false)
  })

  it('reindexes material field errors and accessibility after removing detail rows', async () => {
    const wrapper = mount(MaterialApplyFormPage, {
      global: { plugins: [Vant] }
    })

    const findField = (row: ReturnType<typeof wrapper.find>, labelText: string) =>
      row.findAll('.van-field').find((candidate) => candidate.find('label').text() === labelText)!
    const addButton = () => wrapper.findAll('.van-button').find((candidate) => candidate.text() === '新增明细')!

    await wrapper.findAll('.van-field').find((candidate) => candidate.find('label').text() === '单据号')!.get('input').setValue('LL-2026-002')
    await wrapper.findAll('.van-field').find((candidate) => candidate.find('label').text() === '项目 ID')!.get('input').setValue('20')
    await addButton().trigger('click')
    await addButton().trigger('click')
    await addButton().trigger('click')

    let rows = wrapper.findAll('article.line-item')
    await findField(rows[0], '数量').get('input').setValue('0')
    await findField(rows[1], '物料 ID').get('input').setValue('501')
    await findField(rows[1], '数量').get('input').setValue('0')
    await findField(rows[2], '物料 ID').get('input').setValue('0')
    await findField(rows[2], '数量').get('input').setValue('2')
    await findField(rows[3], '物料 ID').get('input').setValue('503')
    await findField(rows[3], '数量').get('input').setValue('4')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    rows = wrapper.findAll('article.line-item')
    expect(rows).toHaveLength(4)
    expect(findField(rows[0], '物料 ID').get('input').attributes('aria-invalid')).toBe('true')
    expect(findField(rows[0], '数量').get('.van-field__error-message').text()).toContain('有效数量')
    expect(findField(rows[1], '物料 ID').get('input').attributes('aria-invalid')).toBeUndefined()
    expect(findField(rows[1], '数量').get('.van-field__error-message').text()).toContain('有效数量')
    expect(findField(rows[2], '物料 ID').get('.van-field__error-message').text()).toContain('有效物料')
    expect(findField(rows[2], '数量').get('input').attributes('aria-invalid')).toBeUndefined()

    await rows[0].find('.remove-button').trigger('click')
    await flushPromises()

    rows = wrapper.findAll('article.line-item')
    expect(rows).toHaveLength(3)
    const remainingAfterFirstRemove = [
      { materialId: 'material-apply-item-0-materialId', qty: 'material-apply-item-0-qty', materialError: undefined, qtyError: '请输入有效数量' },
      { materialId: 'material-apply-item-1-materialId', qty: 'material-apply-item-1-qty', materialError: '请填写有效物料', qtyError: undefined },
      { materialId: 'material-apply-item-2-materialId', qty: 'material-apply-item-2-qty', materialError: undefined, qtyError: undefined }
    ]
    remainingAfterFirstRemove.forEach(({ materialId, qty, materialError, qtyError }, index) => {
      const materialField = findField(rows[index], '物料 ID')
      const quantityField = findField(rows[index], '数量')
      expect(materialField.get('input').attributes('id')).toBe(materialId)
      expect(materialField.get('label').attributes('for')).toBe(materialId)
      expect(quantityField.get('input').attributes('id')).toBe(qty)
      expect(quantityField.get('label').attributes('for')).toBe(qty)
      if (materialError) {
        expect(materialField.get('.van-field__error-message').text()).toContain(materialError)
        expect(materialField.get('input').attributes('aria-invalid')).toBe('true')
        expect(materialField.get('input').attributes('aria-describedby')).toBe(`${materialId}-error`)
      } else {
        expect(materialField.find('.van-field__error-message').exists()).toBe(false)
        expect(materialField.get('input').attributes('aria-invalid')).toBeUndefined()
        expect(materialField.get('input').attributes('aria-describedby')).toBeUndefined()
      }
      if (qtyError) {
        expect(quantityField.get('.van-field__error-message').text()).toContain(qtyError)
        expect(quantityField.get('input').attributes('aria-invalid')).toBe('true')
        expect(quantityField.get('input').attributes('aria-describedby')).toBe(`${qty}-error`)
      } else {
        expect(quantityField.find('.van-field__error-message').exists()).toBe(false)
        expect(quantityField.get('input').attributes('aria-invalid')).toBeUndefined()
        expect(quantityField.get('input').attributes('aria-describedby')).toBeUndefined()
      }
    })

    await findField(rows[0], '数量').get('input').setValue('3')
    await flushPromises()
    expect(findField(rows[0], '数量').find('.van-field__error-message').exists()).toBe(false)
    expect(findField(rows[1], '物料 ID').get('input').attributes('aria-invalid')).toBe('true')

    await rows[1].find('.remove-button').trigger('click')
    await flushPromises()
    rows = wrapper.findAll('article.line-item')
    expect(rows).toHaveLength(2)
    expect(findField(rows[0], '数量').get('input').attributes('id')).toBe('material-apply-item-0-qty')
    expect(findField(rows[0], '数量').find('.van-field__error-message').exists()).toBe(false)
    expect(findField(rows[1], '物料 ID').get('input').attributes('id')).toBe('material-apply-item-1-materialId')
    expect(findField(rows[1], '物料 ID').get('label').attributes('for')).toBe('material-apply-item-1-materialId')
    expect(findField(rows[1], '物料 ID').find('.van-field__error-message').exists()).toBe(false)
    expect(findField(rows[1], '物料 ID').get('input').attributes('aria-invalid')).toBeUndefined()
    expect(findField(rows[1], '物料 ID').get('input').attributes('aria-describedby')).toBeUndefined()
  })

  it('associates real Vant cost fields with their labels and current errors', async () => {
    const wrapper = mount(CostApplyFormPage, {
      global: { plugins: [Vant] }
    })

    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const requiredFields = [
      ['applyNo', '单据号'],
      ['projectId', '项目 ID'],
      ['costType', '费用类型'],
      ['amount', '金额'],
      ['occurDate', '发生日期']
    ]
    for (const [name, labelText] of requiredFields) {
      const field = wrapper.findAll('.van-field').find((candidate) => candidate.find('label').text() === labelText)
      expect(field, `missing field ${name}`).toBeDefined()
      const input = field!.get('.van-field__control')
      const inputId = `cost-apply-${name}`
      const errorId = `${inputId}-error`
      expect(input.attributes('id')).toBe(inputId)
      expect(field!.get('label').attributes('for')).toBe(inputId)
      expect(input.attributes('aria-invalid')).toBe('true')
      expect(input.attributes('aria-describedby')).toBe(errorId)
      expect(field!.get('.van-field__error-message').attributes('id')).toBe(errorId)
    }

    const projectField = wrapper.findAll('.van-field').find((candidate) => candidate.find('label').text() === '项目 ID')!
    await projectField.get('input').setValue('20')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(projectField.get('input').attributes('aria-invalid')).toBeUndefined()
    expect(projectField.get('input').attributes('aria-describedby')).toBeUndefined()
    expect(projectField.find('.van-field__error-message').exists()).toBe(false)
  })

  it('provides a keyboard skip link to the unique routed main content landmark', () => {
    const RoutedPage = { template: '<main class="routed-page">当前页面</main>' }
    const RouterViewStub = {
      setup(_: unknown, context: { slots: { default?: (props: { Component: unknown }) => unknown } }) {
        return () => context.slots.default?.({ Component: RoutedPage })
      }
    }
    const wrapper = mount(App, {
      global: { stubs: { RouterView: RouterViewStub } }
    })

    const skipLink = wrapper.get('a.skip-link')
    const mainContent = wrapper.get('#main-content')
    expect(skipLink.attributes('href')).toBe('#main-content')
    expect(mainContent.element.tagName).toBe('MAIN')
    expect(mainContent.attributes('role')).toBe('main')
    expect(wrapper.findAll('#main-content')).toHaveLength(1)
    expect(mainContent.attributes('id')).toBe('main-content')
  })

  it('exposes the bottom tabs as navigation with the current page marked', () => {
    const wrapper = mount(BottomTabs, {
      props: { active: 'apply' },
      global: { stubs }
    })

    const navigation = wrapper.get('nav')
    expect(navigation.attributes('role')).toBe('navigation')
    expect(navigation.attributes('aria-label')).toBe('移动端主导航')
    expect(navigation.find('[data-name="apply"]').attributes('aria-current')).toBe('page')
    expect(navigation.find('[data-name="home"]').attributes('aria-current')).toBeUndefined()
    expect(navigation.findAll('a')).toHaveLength(5)
  })

  it('keeps the shared bottom navigation fixed above the viewport safe area', () => {
    const source = readFileSync(resolve(mobileH5Root, 'src/views/components/BottomTabs.vue'), 'utf8')
    const bottomTabsRule = source.match(/\.bottom-tabs\s*\{([\s\S]*?)\}/)?.[1] || ''

    expect(bottomTabsRule).toContain('position: fixed')
    expect(bottomTabsRule).toContain('bottom: 0')
    expect(bottomTabsRule).toMatch(/z-index:\s*\d+/)
  })

  it('defines keyboard-visible focus and reduced-motion CSS contracts', () => {
    injectedStyle = document.createElement('style')
    injectedStyle.textContent = readFileSync(resolve(mobileH5Root, 'src/styles/theme.css'), 'utf8')
    document.head.appendChild(injectedStyle)

    const rules = Array.from(injectedStyle.sheet?.cssRules || [])
    const focusRule = rules.find((rule) => rule.cssText.includes(':focus-visible'))
    const skipRule = rules.find((rule) => rule.cssText.startsWith('.skip-link'))
    const skipFocusRule = rules.find((rule) => rule.cssText.includes('.skip-link:focus-visible'))
    const reducedMotionRule = rules.find(
      (rule) => rule.type === CSSRule.MEDIA_RULE && rule.cssText.includes('prefers-reduced-motion')
    ) as CSSMediaRule | undefined

    expect(focusRule?.cssText).toContain('outline')
    expect(focusRule?.cssText).toContain(':where(')
    expect(skipRule?.cssText).toContain('transform: translateY(-150%)')
    expect(skipFocusRule?.cssText).toContain('transform: translateY(0)')
    expect(reducedMotionRule).toBeDefined()
    expect(reducedMotionRule?.cssText).toContain('transition-duration: 0.01ms')
    expect(reducedMotionRule?.cssText).toContain('animation-duration: 0.01ms')
    expect(reducedMotionRule?.cssText).toContain('scroll-behavior: auto')
  })
})
