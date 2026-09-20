import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Vant from 'vant'
import { defineComponent, h } from 'vue'

import ReworkPage from '@/views/ReworkPage.vue'

const mocks = vi.hoisted(() => ({
  finish: vi.fn(),
  getPage: vi.fn(),
  router: { back: vi.fn(), push: vi.fn() },
  showConfirmDialog: vi.fn(),
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn()
}))

vi.mock('@/api/mobileRework', () => ({
  finishRework: mocks.finish,
  getReworkRecordPage: mocks.getPage
}))

vi.mock('vue-router', () => ({
  useRouter: () => mocks.router
}))

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')
  return {
    ...actual,
    showConfirmDialog: mocks.showConfirmDialog,
    showFailToast: mocks.showFailToast,
    showSuccessToast: mocks.showSuccessToast
  }
})

const buttonStub = {
  emits: ['click'],
  props: ['loading'],
  template: '<button :disabled="loading" @click="$emit(\'click\')"><slot /></button>'
}

const fieldStub = {
  emits: ['update:modelValue'],
  props: ['label', 'modelValue', 'type'],
  methods: {
    updateValue(this: any, event: Event) {
      const value = (event.target as HTMLInputElement).value
      this.$emit('update:modelValue', this.type === 'number' ? Number(value) : value)
    }
  },
  template: '<label><span>{{ label }}</span><input :aria-label="label" :value="modelValue" @input="updateValue" /></label>'
}

const listStub = {
  name: 'VanList',
  emits: ['load', 'update:loading'],
  props: ['finished', 'loading'],
  methods: {
    requestLoad(this: any) {
      if (this.finished || this.loading) return
      this.$emit('update:loading', true)
      this.$emit('load')
    }
  },
  mounted(this: any) {
    this.requestLoad()
  },
  template: '<div data-test="rework-list"><slot /></div>'
}

const fileUploadStub = defineComponent({
  name: 'FileUploadField',
  setup(_, { expose }) {
    expose({ busy: false, valid: true })
    return () => h('div')
  }
})

const customFieldsStub = defineComponent({
  name: 'CustomFieldsEditor',
  setup(_, { expose }) {
    expose({ isValid: true, validate: () => true })
    return () => h('div')
  }
})

const mountPage = () => mount(ReworkPage, {
  global: {
    stubs: {
      VanButton: buttonStub,
      VanEmpty: { template: '<div />' },
      VanField: fieldStub,
      VanList: listStub,
      VanLoading: { template: '<div><slot /></div>' },
      VanNavBar: { template: '<nav />' },
      VanTag: { template: '<span><slot /></span>' },
      FileUploadField: fileUploadStub,
      CustomFieldsEditor: customFieldsStub
    }
  }
})

describe('ReworkPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.getPage.mockResolvedValue({
      list: [
        {
          id: 7,
          reworkNo: 'FX-001',
          projectId: 10,
          acceptanceId: 101,
          roundNo: 1,
          status: 'pending_rectification',
          reason: '尺寸超差',
          requirement: '重新加工后复验'
        },
        {
          id: 8,
          reworkNo: 'FX-002',
          projectId: 11,
          acceptanceId: 102,
          roundNo: 2,
          status: 'rectifying',
          reason: '表面划伤',
          requirement: '返修表面'
        },
        {
          id: 9,
          reworkNo: 'FX-003',
          projectId: 12,
          acceptanceId: 103,
          roundNo: 1,
          status: 'pending_recheck',
          reason: '尺寸超差',
          requirement: '完成后复验'
        }
      ],
      total: 3
    })
    mocks.finish.mockResolvedValue(true)
    mocks.showConfirmDialog.mockResolvedValue(undefined)
  })

  it('shows finish for active rectification and reinspection only for pending recheck', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.getPage).toHaveBeenCalledWith({ pageNo: 1, pageSize: 20 })
    expect(wrapper.text()).toContain('尺寸超差')
    expect(wrapper.text()).toContain('重新加工后复验')
    expect(wrapper.findAll('button').filter((button) => button.text() === '完成返工')).toHaveLength(2)
    expect(wrapper.findAll('button').filter((button) => button.text() === '进入复验')).toHaveLength(1)
  })

  it('gives each rework action a unique accessible name and targets the second record', async () => {
    const wrapper = mount(ReworkPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanEmpty: { template: '<div />' },
          VanField: fieldStub,
          VanList: listStub,
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' },
          FileUploadField: fileUploadStub,
          CustomFieldsEditor: customFieldsStub
        }
      }
    })
    await flushPromises()

    const firstFinish = wrapper.get('[aria-label="完成返工FX-001"]')
    const secondFinish = wrapper.get('[aria-label="完成返工FX-002"]')
    const reinspection = wrapper.get('[aria-label="进入复验FX-003"]')
    expect(firstFinish.text().trim()).toBe('完成返工')
    expect(secondFinish.text().trim()).toBe('完成返工')
    expect(reinspection.text().trim()).toBe('进入复验')

    await secondFinish.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)
    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      message: expect.stringMatching(/FX-002/)
    }))
    expect(mocks.finish).toHaveBeenCalledWith('8', {
      costAmount: undefined,
      attachmentUrls: [],
      customData: {},
      remark: ''
    })
  })

  it('loads a reachable second page and de-duplicates records by id', async () => {
    mocks.getPage.mockImplementation(({ pageNo }: { pageNo: number }) => Promise.resolve(pageNo === 1
      ? { list: [reworkRecord(7, 'FX-001'), reworkRecord(8, 'FX-002')], total: 3 }
      : { list: [reworkRecord(8, 'FX-002'), reworkRecord(9, 'FX-003', 'pending_recheck')], total: 3 }))
    const wrapper = mountPage()
    await flushPromises()

    await (wrapper.vm as any).$?.setupState.loadRecords()
    await flushPromises()

    expect(mocks.getPage.mock.calls.map(([query]) => query.pageNo)).toEqual([1, 2])
    expect(wrapper.findAll('.rework-card')).toHaveLength(3)
    expect(wrapper.findAll('.rework-card').filter((card) => card.text().includes('FX-002'))).toHaveLength(1)
    expect((wrapper.vm as any).$?.setupState.finished).toBe(true)
  })

  it('shows a visible error and stops automatic loading when a page fails', async () => {
    const wrapper = mountPage()
    await flushPromises()
    mocks.getPage.mockRejectedValueOnce(new Error('page failed'))

    await (wrapper.vm as any).$?.setupState.loadRecords()
    await flushPromises()

    expect(mocks.showFailToast).toHaveBeenCalledWith('返工记录加载失败，请重试')
    expect(wrapper.find('[role="alert"]').text()).toContain('返工记录加载失败，请重试')
    expect((wrapper.vm as any).$?.setupState.loading).toBe(false)
    expect((wrapper.vm as any).$?.setupState.finished).toBe(true)
  })

  it('finishes pending rectification with normalized details and refreshes', async () => {
    const wrapper = mountPage()
    await flushPromises()

    const firstCard = wrapper.findAll('.rework-card')[0]
    await firstCard.find('input[aria-label="返工成本"]').setValue('88.5')
    await firstCard.find('input[aria-label="完成备注"]').setValue(' 返工完成 ')
    await firstCard.findAll('button').find((button) => button.text() === '完成返工')!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      title: '确认完成返工',
      message: expect.stringMatching(/FX-001.*待复验/)
    }))
    expect(mocks.finish).toHaveBeenCalledWith('7', {
      costAmount: '88.5',
      attachmentUrls: [],
      customData: {},
      remark: '返工完成'
    })
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('返工已完成，等待复验')
    expect(mocks.getPage).toHaveBeenCalledTimes(2)
  })

  it('enters reinspection with the complete source chain', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '进入复验')!.trigger('click')

    expect(mocks.router.push).toHaveBeenCalledWith({
      path: '/acceptance/batch',
      query: {
        projectId: '12',
        sourceAcceptanceId: '103',
        reworkId: '9',
        acceptanceType: 'reinspection'
      }
    })
  })
})

const reworkRecord = (
  id: number,
  reworkNo: string,
  status: 'pending_rectification' | 'pending_recheck' = 'pending_rectification'
) => ({
  id,
  reworkNo,
  projectId: 10 + id,
  acceptanceId: 100 + id,
  roundNo: 1,
  status,
  reason: '尺寸超差',
  requirement: '重新加工后复验'
})
