import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import HomePage from '@/views/HomePage.vue'
import MyProcessPage from '@/views/MyProcessPage.vue'
import WorkReportListPage from '@/views/WorkReportListPage.vue'
import WorkReportFormPage from '@/views/WorkReportFormPage.vue'
import MaterialApplyFormPage from '@/views/MaterialApplyFormPage.vue'
import CostApplyFormPage from '@/views/CostApplyFormPage.vue'

const mocks = vi.hoisted(() => ({
  getApprovalTodoPage: vi.fn(),
  getMyProcessTaskPage: vi.fn(),
  getMyWorkReportPage: vi.fn(),
  route: { query: {} as Record<string, string> },
  router: { back: vi.fn(), push: vi.fn(), replace: vi.fn() }
}))

vi.mock('@/api/mobileApply', () => ({
  createCostApply: vi.fn(),
  createMaterialRequisition: vi.fn(),
  getApprovalTodoPage: mocks.getApprovalTodoPage
}))

vi.mock('@/api/mobileReport', () => ({
  createMyWorkReport: vi.fn(),
  getMyProcessTaskPage: mocks.getMyProcessTaskPage,
  getMyWorkReportPage: mocks.getMyWorkReportPage,
  normalizeLongId: (value: unknown) => {
    const normalized = String(value ?? '').trim()
    return /^\d+$/.test(normalized) ? normalized.replace(/^0+(?=\d)/, '') : null
  },
  uploadWorkReportPhoto: vi.fn()
}))

vi.mock('@/utils/permissions', () => ({
  hasStoredPermission: () => true
}))

vi.mock('vue-router', () => ({
  useRoute: () => mocks.route,
  useRouter: () => mocks.router
}))

const stubs = {
  BottomTabs: { template: '<footer />' },
  VanButton: {
    props: ['disabled', 'loading'],
    emits: ['click'],
    template: '<button :disabled="disabled || loading" @click="$emit(\'click\', $event)"><slot /></button>'
  },
  VanField: {
    props: ['label', 'modelValue', 'type'],
    template: '<label><span>{{ label }}</span><input :type="type || \'text\'" :value="modelValue" /></label>'
  },
  VanForm: { emits: ['submit'], template: '<form @submit.prevent="$emit(\'submit\')"><slot /></form>' },
  VanList: {
    emits: ['load'],
    mounted(this: { $emit: (event: string) => void }) { this.$emit('load') },
    template: '<div><slot /></div>'
  },
  VanNavBar: { template: '<nav />' },
  VanProgress: { template: '<div />' },
  VanPullRefresh: { template: '<div><slot /></div>' },
  VanTag: { template: '<span><slot /></span>' },
  VanUploader: { template: '<div />' },
  VanSlider: { template: '<div />' }
}

const mountPage = (component: unknown) => mount(component as never, { global: { stubs } })

describe('MAT-017-D visual page foundation', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    setActivePinia(createPinia())
    mocks.route.query = {}
    mocks.getApprovalTodoPage.mockResolvedValue({ list: [], total: 0 })
    mocks.getMyProcessTaskPage.mockResolvedValue({
      list: [{ id: '66', processName: '拆检', projectName: '项目', status: 'in_progress', progressPercent: 50 }],
      total: 1
    })
    mocks.getMyWorkReportPage.mockResolvedValue({ list: [], total: 0 })
  })

  it('marks the workbench and process/report pages as motion-aware and uses blue primary actions', async () => {
    const pages = [HomePage, MyProcessPage, WorkReportListPage]
    for (const page of pages) {
      const wrapper = mountPage(page)
      await flushPromises()
      expect(wrapper.get('main').attributes('data-motion')).toBe('page-enter')
      expect(wrapper.find('.primary-action').exists()).toBe(true)
    }
  })

  it('keeps the report and application forms inside the same visual shell', () => {
    for (const page of [WorkReportFormPage, MaterialApplyFormPage, CostApplyFormPage]) {
      const wrapper = mountPage(page)
      expect(wrapper.get('main').attributes('data-motion')).toBe('page-enter')
      expect(wrapper.get('.form-card').classes()).toContain('ui-form-card')
      expect(wrapper.find('.primary-action').exists()).toBe(true)
    }
  })
})
