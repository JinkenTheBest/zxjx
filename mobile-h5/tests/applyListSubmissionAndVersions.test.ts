import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ApplyListPage from '@/views/ApplyListPage.vue'
import type { CostApply } from '@/api/mobileApply'
import { PERMISSIONS_KEY } from '@/utils/permissions'

const mocks = vi.hoisted(() => ({
  getCostApplyPage: vi.fn(),
  getCostApplyVersionChain: vi.fn(),
  getMaterialRequisitionPage: vi.fn(),
  getMaterialRequisitionVersionChain: vi.fn(),
  router: {
    push: vi.fn()
  },
  showConfirmDialog: vi.fn(),
  showDialog: vi.fn(),
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn(),
  submitCostApply: vi.fn(),
  submitMaterialRequisition: vi.fn()
}))

vi.mock('@/api/mobileApply', () => ({
  getCostApplyPage: mocks.getCostApplyPage,
  getCostApplyVersionChain: mocks.getCostApplyVersionChain,
  getMaterialRequisitionPage: mocks.getMaterialRequisitionPage,
  getMaterialRequisitionVersionChain: mocks.getMaterialRequisitionVersionChain,
  submitCostApply: mocks.submitCostApply,
  submitMaterialRequisition: mocks.submitMaterialRequisition
}))

vi.mock('vue-router', () => ({
  useRouter: () => mocks.router
}))

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')
  return {
    ...actual,
    showConfirmDialog: mocks.showConfirmDialog,
    showDialog: mocks.showDialog,
    showFailToast: mocks.showFailToast,
    showSuccessToast: mocks.showSuccessToast
  }
})

const buttonStub = {
  emits: ['click'],
  props: ['block', 'disabled', 'icon', 'size'],
  template: '<button :disabled="disabled" @click="$emit(\'click\', $event)"><slot /></button>'
}

const deferred = <T>() => {
  let resolve!: (value: T | PromiseLike<T>) => void
  const promise = new Promise<T>((promiseResolve) => {
    resolve = promiseResolve
  })
  return { promise, resolve }
}

const stubs = {
  BottomTabs: { template: '<footer />' },
  VanButton: buttonStub,
  VanList: {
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
    watch: {
      finished(this: any, value: boolean, previousValue: boolean) {
        if (previousValue && !value) this.requestLoad()
      }
    },
    template: '<div data-test="application-list" :data-loading="String(loading)"><slot /></div>'
  },
  VanNavBar: { template: '<nav />' },
  VanPullRefresh: { template: '<div><slot /></div>' },
  VanTab: {
    props: ['name', 'title'],
    template: '<div><slot /></div>'
  },
  VanTabs: {
    emits: ['update:active', 'change'],
    props: ['active'],
    methods: {
      select(this: any, value: string) {
        this.$emit('update:active', value)
        this.$emit('change', value)
      }
    },
    template: `
      <div>
        <button data-test="cost-tab" @click="select('cost')">cost</button>
        <button data-test="material-tab" @click="select('material')">material</button>
        <slot />
      </div>
    `
  },
  VanTag: { template: '<span><slot /></span>' }
}

const pageErrors: unknown[] = []

const mountApplyList = () =>
  mount(ApplyListPage, {
    global: {
      config: {
        errorHandler: (error: unknown) => pageErrors.push(error)
      },
      stubs
    }
  })

const cardActionButtons = (wrapper: ReturnType<typeof mountApplyList>) => wrapper.findAll('.card-actions button')

describe('ApplyListPage submit and versions', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    window.localStorage.setItem(PERMISSIONS_KEY, JSON.stringify(['*:*:*']))
    pageErrors.length = 0
    mocks.showConfirmDialog.mockResolvedValue(undefined)
    mocks.showDialog.mockResolvedValue(undefined)
    mocks.submitCostApply.mockResolvedValue(true)
    mocks.submitMaterialRequisition.mockResolvedValue(true)
    mocks.getCostApplyPage.mockResolvedValue({ list: [], total: 0 })
    mocks.getMaterialRequisitionPage.mockResolvedValue({ list: [], total: 0 })
    mocks.getCostApplyVersionChain.mockResolvedValue([])
    mocks.getMaterialRequisitionVersionChain.mockResolvedValue([])
  })

  it('confirms and submits a draft cost application, then reloads the list', async () => {
    mocks.getCostApplyPage
      .mockResolvedValueOnce({
        list: [
          {
            id: 101,
            applyNo: 'FY-2026-001',
            projectId: 20,
            costType: 'transport',
            amount: 1200,
            approvalStatus: 'draft',
            versionNo: 1
          }
        ],
        total: 1
      })
      .mockResolvedValueOnce({ list: [], total: 0 })

    const wrapper = mountApplyList()
    await flushPromises()

    const submitButton = cardActionButtons(wrapper)[1]
    expect(submitButton.exists()).toBe(true)

    await submitButton.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)
    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(
      expect.objectContaining({
        message: expect.stringContaining('FY-2026-001')
      })
    )
    const message = String(mocks.showConfirmDialog.mock.calls[0][0].message)
    expect(message).toContain('\u8fdb\u5165\u5ba1\u6279\u6d41\u7a0b')
    expect(message).toContain('\u51bb\u7ed3\u5f53\u524d\u7248\u672c')
    expect(mocks.submitCostApply).toHaveBeenCalledWith(101)
    expect(mocks.showConfirmDialog.mock.invocationCallOrder[0]).toBeLessThan(
      mocks.submitCostApply.mock.invocationCallOrder[0]
    )
    expect(mocks.submitMaterialRequisition).not.toHaveBeenCalled()
    expect(mocks.showSuccessToast).toHaveBeenCalledTimes(1)
    expect(mocks.getCostApplyPage).toHaveBeenCalledTimes(2)
    expect(mocks.getCostApplyPage.mock.calls.map(([query]) => query.pageNo)).toEqual([1, 1])
    expect((wrapper.vm as any).$?.setupState.pageNo).toBe(2)
  })

  it('submits a draft material requisition from the material tab', async () => {
    mocks.getMaterialRequisitionPage.mockResolvedValueOnce({
      list: [
        {
          id: 201,
          requisitionNo: 'LL-2026-001',
          projectId: 20,
          reason: 'Maintenance',
          items: [{ materialId: 501, qty: 3 }],
          approvalStatus: 'draft',
          versionNo: 1
        }
      ],
      total: 1
    })

    const wrapper = mountApplyList()
    await flushPromises()

    await wrapper.find('[data-test="material-tab"]').trigger('click')
    await flushPromises()

    const submitButton = cardActionButtons(wrapper)[1]
    expect(submitButton.exists()).toBe(true)

    await submitButton.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)
    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(
      expect.objectContaining({
        message: expect.stringContaining('LL-2026-001')
      })
    )
    const message = String(mocks.showConfirmDialog.mock.calls[0][0].message)
    expect(message).toContain('\u8fdb\u5165\u5ba1\u6279\u6d41\u7a0b')
    expect(message).toContain('\u51bb\u7ed3\u5f53\u524d\u7248\u672c')
    expect(mocks.submitMaterialRequisition).toHaveBeenCalledWith(201)
    expect(mocks.showConfirmDialog.mock.invocationCallOrder[0]).toBeLessThan(
      mocks.submitMaterialRequisition.mock.invocationCallOrder[0]
    )
    expect(mocks.submitCostApply).not.toHaveBeenCalled()
    expect(mocks.showSuccessToast).toHaveBeenCalledTimes(1)
  })

  it('loads only page one after switching tabs and advances to page two', async () => {
    const materialPage = deferred<{ list: []; total: number }>()
    mocks.getMaterialRequisitionPage.mockReturnValueOnce(materialPage.promise)

    const wrapper = mountApplyList()
    await flushPromises()

    await wrapper.find('[data-test="material-tab"]').trigger('click')

    expect(mocks.getMaterialRequisitionPage).toHaveBeenCalledTimes(1)
    expect(mocks.getMaterialRequisitionPage).toHaveBeenCalledWith({ pageNo: 1, pageSize: 10 })

    materialPage.resolve({ list: [], total: 0 })
    await flushPromises()

    expect((wrapper.vm as any).$?.setupState.pageNo).toBe(2)
  })

  it('discards an older cost page response after switching to the material tab', async () => {
    const costPage = deferred<{ list: CostApply[]; total: number }>()
    mocks.getCostApplyPage.mockReturnValueOnce(costPage.promise)
    mocks.getMaterialRequisitionPage.mockResolvedValueOnce({
      list: [
        {
          id: 201,
          requisitionNo: 'LL-2026-LATEST',
          projectId: 20,
          reason: 'Latest material request',
          items: [],
          approvalStatus: 'processing',
          versionNo: 1
        }
      ],
      total: 1
    })

    const wrapper = mountApplyList()
    await flushPromises()

    await wrapper.find('[data-test="material-tab"]').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('LL-2026-LATEST')

    costPage.resolve({
      list: [
        {
          id: 101,
          applyNo: 'FY-2026-STALE',
          projectId: 20,
          costType: 'transport',
          amount: '1200',
          occurDate: '2026-07-01',
          approvalStatus: 'processing',
          versionNo: 1
        }
      ],
      total: 1
    })
    await flushPromises()

    expect(wrapper.text()).toContain('LL-2026-LATEST')
    expect(wrapper.text()).not.toContain('FY-2026-STALE')
  })

  it('submits by the record type when the tab changes while confirmation is open', async () => {
    const confirmation = deferred<void>()
    mocks.showConfirmDialog.mockReturnValueOnce(confirmation.promise)
    mocks.getCostApplyPage.mockResolvedValueOnce({
      list: [
        {
          id: 101,
          applyNo: 'FY-2026-001',
          projectId: 20,
          costType: 'transport',
          amount: 1200,
          approvalStatus: 'draft',
          versionNo: 1
        }
      ],
      total: 1
    })

    const wrapper = mountApplyList()
    await flushPromises()

    await cardActionButtons(wrapper)[1].trigger('click')
    await wrapper.find('[data-test="material-tab"]').trigger('click')
    await flushPromises()

    confirmation.resolve()
    await flushPromises()

    expect(mocks.submitCostApply).toHaveBeenCalledWith(101)
    expect(mocks.submitMaterialRequisition).not.toHaveBeenCalled()
  })

  it('does not show a stale version chain after switching tabs', async () => {
    const versionChain = deferred<CostApply[]>()
    mocks.getCostApplyPage.mockResolvedValueOnce({
      list: [
        {
          id: 101,
          applyNo: 'FY-2026-001',
          projectId: 20,
          costType: 'transport',
          amount: 1200,
          approvalStatus: 'approved',
          versionNo: 1
        }
      ],
      total: 1
    })
    mocks.getCostApplyVersionChain.mockReturnValueOnce(versionChain.promise)

    const wrapper = mountApplyList()
    await flushPromises()

    await cardActionButtons(wrapper)[0].trigger('click')
    await wrapper.find('[data-test="material-tab"]').trigger('click')
    await flushPromises()

    versionChain.resolve([
      {
        id: 101,
        applyNo: 'FY-2026-001',
        projectId: 20,
        costType: 'transport',
        amount: '1200',
        occurDate: '2026-07-01',
        approvalStatus: 'approved',
        versionNo: 1
      }
    ])
    await flushPromises()

    expect(mocks.showDialog).not.toHaveBeenCalled()
  })

  it('clears loading state and keeps a page failure visible with retry', async () => {
    const loadError = new Error('application page unavailable')
    const wrapper = mountApplyList()
    await flushPromises()
    const setupState = (wrapper.vm as any).$?.setupState
    setupState.loading = true
    setupState.refreshing = true
    mocks.getCostApplyPage.mockRejectedValueOnce(loadError)

    await setupState.loadList()

    expect(setupState.loading).toBe(false)
    expect(setupState.refreshing).toBe(false)
    expect(wrapper.text()).toContain('application page unavailable')
    expect(wrapper.get('[data-testid="apply-retry"]').element).toBeTruthy()
  })

  it('returns the list-loading promise from reload', async () => {
    const wrapper = mountApplyList()
    await flushPromises()
    const setupState = (wrapper.vm as any).$?.setupState

    const reloadResult = setupState.reload()

    expect(reloadResult).toBeInstanceOf(Promise)
    await reloadResult
  })

  it.each(['cancel', 'close'])(
    'does not submit a draft when the confirmation is dismissed with %s',
    async (dismissal) => {
      mocks.getCostApplyPage.mockResolvedValueOnce({
        list: [
          {
            id: 101,
            applyNo: 'FY-2026-001',
            projectId: 20,
            costType: 'transport',
            amount: 1200,
            approvalStatus: 'draft',
            versionNo: 1
          }
        ],
        total: 1
      })
      mocks.showConfirmDialog.mockRejectedValueOnce(dismissal)

      const wrapper = mountApplyList()
      await flushPromises()

      const submitButton = cardActionButtons(wrapper)[1]
      await submitButton.trigger('click')
      await flushPromises()

      expect(mocks.submitCostApply).not.toHaveBeenCalled()
      expect(mocks.submitMaterialRequisition).not.toHaveBeenCalled()
      expect(mocks.showSuccessToast).not.toHaveBeenCalled()
      expect(pageErrors).toEqual([])
    }
  )

  it('keeps a non-dismissal confirmation failure visible', async () => {
    const confirmationError = new Error('confirmation service unavailable')
    mocks.getCostApplyPage.mockResolvedValueOnce({
      list: [
        {
          id: 101,
          applyNo: 'FY-2026-001',
          projectId: 20,
          costType: 'transport',
          amount: 1200,
          approvalStatus: 'draft',
          versionNo: 1
        }
      ],
      total: 1
    })
    mocks.showConfirmDialog.mockRejectedValueOnce(confirmationError)

    const wrapper = mountApplyList()
    await flushPromises()

    await cardActionButtons(wrapper)[1].trigger('click')
    await flushPromises()

    expect(mocks.submitCostApply).not.toHaveBeenCalled()
    expect(mocks.submitMaterialRequisition).not.toHaveBeenCalled()
    expect(wrapper.get('[data-testid="apply-submit-error"]').text()).toContain('confirmation service unavailable')
    expect(pageErrors).toEqual([])
  })

  it('keeps a submit API failure visible and retries the same action', async () => {
    const submitError = new Error('\u7533\u8bf7\u63d0\u4ea4\u5931\u8d25')
    mocks.getCostApplyPage.mockResolvedValueOnce({
      list: [
        {
          id: 101,
          applyNo: 'FY-2026-001',
          projectId: 20,
          costType: 'transport',
          amount: 1200,
          approvalStatus: 'draft',
          versionNo: 1
        }
      ],
      total: 1
    })
    mocks.submitCostApply.mockImplementationOnce(async () => {
      mocks.showFailToast(submitError.message)
      throw submitError
    })

    const wrapper = mountApplyList()
    await flushPromises()

    const submitButton = cardActionButtons(wrapper)[1]
    await submitButton.trigger('click')
    await flushPromises()

    expect(mocks.showFailToast).toHaveBeenCalledWith('\u7533\u8bf7\u63d0\u4ea4\u5931\u8d25')
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(mocks.getCostApplyPage).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[data-testid="apply-submit-error"]').text()).toContain('\u7533\u8bf7\u63d0\u4ea4\u5931\u8d25')
    expect(wrapper.get('[data-testid="apply-submit-retry"]').text()).toBe('\u91cd\u8bd5\u63d0\u4ea4')
    expect(pageErrors).toEqual([])

    await wrapper.get('[data-testid="apply-submit-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.submitCostApply).toHaveBeenCalledTimes(2)
    expect(mocks.submitCostApply).toHaveBeenNthCalledWith(2, 101)
    expect(mocks.showSuccessToast).toHaveBeenCalledTimes(1)
    expect(mocks.getCostApplyPage).toHaveBeenCalledTimes(2)
    expect(wrapper.find('[data-testid="apply-submit-error"]').exists()).toBe(false)
    expect(pageErrors).toEqual([])
  })

  it('loads cost versions and shows them in a dialog', async () => {
    mocks.getCostApplyPage.mockResolvedValueOnce({
      list: [
        {
          id: 101,
          applyNo: 'FY-2026-001',
          projectId: 20,
          costType: 'transport',
          amount: 1200,
          approvalStatus: 'approved',
          versionNo: 2
        }
      ],
      total: 1
    })
    mocks.getCostApplyVersionChain.mockResolvedValueOnce([
      {
        id: 100,
        applyNo: 'FY-2026-000',
        projectId: 20,
        costType: 'transport',
        amount: 900,
        approvalStatus: 'superseded',
        versionNo: 1
      },
      {
        id: 101,
        applyNo: 'FY-2026-001',
        projectId: 20,
        costType: 'transport',
        amount: 1200,
        approvalStatus: 'approved',
        versionNo: 2
      }
    ])

    const wrapper = mountApplyList()
    await flushPromises()

    const versionButton = cardActionButtons(wrapper)[0]
    expect(versionButton.exists()).toBe(true)

    await versionButton.trigger('click')
    await flushPromises()

    expect(mocks.getCostApplyVersionChain).toHaveBeenCalledWith(101)
    expect(mocks.getMaterialRequisitionVersionChain).not.toHaveBeenCalled()
    expect(mocks.showDialog).toHaveBeenCalledWith(
      expect.objectContaining({
        message: expect.stringContaining('V2')
      })
    )
    expect(mocks.showDialog.mock.calls[0][0].message).toContain('FY-2026-001')
  })

  it('loads material requisition versions and shows them in a dialog', async () => {
    mocks.getMaterialRequisitionPage.mockResolvedValueOnce({
      list: [
        {
          id: 201,
          requisitionNo: 'LL-2026-001',
          projectId: 20,
          reason: 'Maintenance',
          items: [{ materialId: 501, qty: 3 }],
          approvalStatus: 'processing',
          versionNo: 2
        }
      ],
      total: 1
    })
    mocks.getMaterialRequisitionVersionChain.mockResolvedValueOnce([
      {
        id: 200,
        requisitionNo: 'LL-2026-000',
        projectId: 20,
        reason: 'Maintenance',
        items: [{ materialId: 501, qty: 2 }],
        approvalStatus: 'superseded',
        versionNo: 1
      },
      {
        id: 201,
        requisitionNo: 'LL-2026-001',
        projectId: 20,
        reason: 'Maintenance',
        items: [{ materialId: 501, qty: 3 }],
        approvalStatus: 'processing',
        versionNo: 2
      }
    ])

    const wrapper = mountApplyList()
    await flushPromises()

    await wrapper.find('[data-test="material-tab"]').trigger('click')
    await flushPromises()

    const versionButton = cardActionButtons(wrapper)[0]
    expect(versionButton.exists()).toBe(true)

    await versionButton.trigger('click')
    await flushPromises()

    expect(mocks.getMaterialRequisitionVersionChain).toHaveBeenCalledWith(201)
    expect(mocks.getCostApplyVersionChain).not.toHaveBeenCalled()
    expect(mocks.showDialog).toHaveBeenCalledWith(
      expect.objectContaining({
        message: expect.stringContaining('V2')
      })
    )
    expect(mocks.showDialog.mock.calls[0][0].message).toContain('LL-2026-001')
  })

  it('keeps a version-chain failure visible and retries the same record', async () => {
    const versionError = new Error('版本链暂时不可用')
    mocks.getCostApplyPage.mockResolvedValueOnce({
      list: [
        {
          id: 301,
          applyNo: 'FY-2026-RETRY',
          projectId: 20,
          costType: 'transport',
          amount: '120.00',
          approvalStatus: 'approved',
          versionNo: 1
        }
      ],
      total: 1
    })
    mocks.getCostApplyVersionChain
      .mockRejectedValueOnce(versionError)
      .mockResolvedValueOnce([])

    const wrapper = mountApplyList()
    await flushPromises()

    const versionButton = wrapper.get('[aria-label="查看FY-2026-RETRY版本"]')
    await versionButton.trigger('click')
    await flushPromises()

    expect(mocks.getCostApplyVersionChain).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[data-testid="apply-version-error"]').text()).toContain('版本链暂时不可用')
    expect(pageErrors).toEqual([])

    await wrapper.get('[data-testid="apply-version-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.getCostApplyVersionChain).toHaveBeenCalledTimes(2)
    expect(mocks.getCostApplyVersionChain).toHaveBeenNthCalledWith(2, 301)
    expect(wrapper.find('[data-testid="apply-version-error"]').exists()).toBe(false)
    expect(mocks.showDialog).toHaveBeenCalledTimes(1)
  })

  it('allows only one version-chain request while the same action is pending', async () => {
    const versionChain = deferred<CostApply[]>()
    mocks.getCostApplyPage.mockResolvedValueOnce({
      list: [
        {
          id: 302,
          applyNo: 'FY-2026-SINGLE-FLIGHT',
          projectId: 20,
          costType: 'transport',
          amount: '120.00',
          approvalStatus: 'approved',
          versionNo: 1
        }
      ],
      total: 1
    })
    mocks.getCostApplyVersionChain.mockReturnValueOnce(versionChain.promise)

    const wrapper = mountApplyList()
    await flushPromises()

    const versionButton = wrapper.get('[aria-label="查看FY-2026-SINGLE-FLIGHT版本"]')
    const firstClick = versionButton.trigger('click')
    const secondClick = versionButton.trigger('click')
    await Promise.resolve()

    expect(mocks.getCostApplyVersionChain).toHaveBeenCalledTimes(1)
    expect(versionButton.attributes('disabled')).toBeDefined()

    versionChain.resolve([])
    await Promise.all([firstClick, secondClick])
    await flushPromises()

    expect(mocks.showDialog).toHaveBeenCalledTimes(1)
    expect(pageErrors).toEqual([])
  })
})
