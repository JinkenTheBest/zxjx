import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Vant from 'vant'

import DeliverySignoffPage from '@/views/DeliverySignoffPage.vue'
import ProductOutboundPage from '@/views/ProductOutboundPage.vue'
import { fulfillmentRoutes } from '@/router/fulfillmentRoutes'
import { storePermissions } from '@/utils/permissions'

const mocks = vi.hoisted(() => ({
  confirmOutbound: vi.fn(),
  createOutbound: vi.fn(),
  createSignoff: vi.fn(),
  updateSignoff: vi.fn(),
  confirmSignoff: vi.fn(),
  cancelSignoff: vi.fn(),
  getOutbound: vi.fn(),
  getOutboundPage: vi.fn(),
  getSignoff: vi.fn(),
  getSignoffPage: vi.fn(),
  uploadSignoffAttachment: vi.fn(),
  reverseOutbound: vi.fn(),
  updateOutbound: vi.fn(),
  route: { query: {} as Record<string, string> },
  router: { back: vi.fn(), push: vi.fn(), replace: vi.fn() },
  showConfirmDialog: vi.fn(),
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn()
}))

vi.mock('@/api/mobileOutbound', () => ({
  confirmProductOutbound: mocks.confirmOutbound,
  createProductOutbound: mocks.createOutbound,
  createDeliverySignoff: mocks.createSignoff,
  updateDeliverySignoff: mocks.updateSignoff,
  confirmDeliverySignoff: mocks.confirmSignoff,
  cancelDeliverySignoff: mocks.cancelSignoff,
  getDeliverySignoff: mocks.getSignoff,
  getDeliverySignoffPage: mocks.getSignoffPage,
  uploadDeliverySignoffAttachment: mocks.uploadSignoffAttachment,
  getProductOutbound: mocks.getOutbound,
  getProductOutboundPage: mocks.getOutboundPage,
  reverseProductOutbound: mocks.reverseOutbound,
  updateProductOutbound: mocks.updateOutbound
}))

vi.mock('vue-router', async () => {
  const actual = await vi.importActual<typeof import('vue-router')>('vue-router')
  return {
    ...actual,
    useRoute: () => mocks.route,
    useRouter: () => mocks.router
  }
})

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')
  return {
    ...actual,
    showConfirmDialog: mocks.showConfirmDialog,
    showFailToast: mocks.showFailToast,
    showSuccessToast: mocks.showSuccessToast
  }
})

const fieldStub = {
  emits: ['update:modelValue'],
  props: ['label', 'modelValue', 'type'],
  methods: {
    emitValue(this: any, event: Event) {
      this.$emit('update:modelValue', (event.target as HTMLInputElement).value)
    }
  },
  template: '<label><span>{{ label }}</span><textarea v-if="type === \'textarea\'" :aria-label="label" :value="modelValue" @input="emitValue" /><input v-else :aria-label="label" :type="type || \'text\'" :value="modelValue" @input="emitValue" /></label>'
}

const projectSelectStub = {
  ...fieldStub,
  props: ['label', 'modelValue', 'ariaLabel'],
  template: '<label><span>{{ label }}</span><input :aria-label="ariaLabel || label" :value="modelValue" @input="emitValue" /></label>'
}

const signoffUploaderStub = {
  name: 'SignoffUploaderStub',
  props: ['modelValue', 'afterRead'],
  emits: ['afterRead', 'update:modelValue'],
  methods: {
    chooseFile(this: any, event: Event) {
      const file = (event.target as HTMLInputElement).files?.[0]
      if (!file) return
      const item = { file }
      this.$emit('update:modelValue', [item])
      void this.afterRead(item, { name: 0, index: 0 })
    }
  },
  template: '<div data-testid="signoff-uploader"><input type="file" @change="chooseFile" /><slot /></div>'
}

const commonStubs = {
  ProjectSelectField: projectSelectStub,
  VanButton: {
    emits: ['click'],
    props: ['block', 'disabled', 'loading', 'nativeType'],
    template: '<button :type="nativeType || \'button\'" :disabled="loading || disabled" @click="$emit(\'click\')"><slot /></button>'
  },
  VanEmpty: { props: ['description'], template: '<div>{{ description }}</div>' },
  VanField: fieldStub,
  VanForm: { emits: ['submit'], template: '<form @submit.prevent="$emit(\'submit\')"><slot /></form>' },
  VanLoading: { template: '<div><slot /></div>' },
  VanNavBar: { template: '<nav />' },
  VanTag: { template: '<span><slot /></span>' },
  VanUploader: signoffUploaderStub
}

const outbound = (status = 'draft') => ({
  id: 9,
  outboundNo: 'CK-2026-001',
  projectId: 10,
  projectName: '检修项目',
  warehouseName: '成品仓',
  customerName: '华东客户',
  outboundDate: '2026-07-22',
  vehicleNo: '沪A12345',
  status,
  remark: '第一批送货',
  items: [
    {
      id: 91,
      outboundId: 9,
      materialId: 501,
      materialName: '成品轴',
      productName: '成品轴',
      specModel: 'ZX-1',
      unit: '件',
      qty: 2,
      unitPrice: 100,
      amount: 200,
      remark: ''
    }
  ],
  createTime: '2026-07-22T08:00:00'
})

const signoff = () => ({
  id: 18,
  signoffNo: 'QS-2026-001',
  projectId: 10,
  projectName: '检修项目',
  outboundId: 9,
  outboundNo: 'CK-2026-001',
  customerName: '华东客户',
  signoffUser: '张三',
  signoffDate: '2026-07-22',
  status: 'signed',
  warrantyStartDate: '2026-07-22',
  warrantyEndDate: '2027-07-21',
  attachmentUrls: ['https://files.example/signoff.pdf'],
  customData: { 客户确认: true },
  remark: '客户现场签收'
})

const deferred = <T>() => {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, reject, resolve }
}

const mountOutbound = () => mount(ProductOutboundPage, { global: { stubs: commonStubs } })
const mountSignoff = () => mount(DeliverySignoffPage, { global: { stubs: commonStubs } })

const uploadSignoffFile = async (wrapper: ReturnType<typeof mount>, file: File) => {
  const uploader = wrapper.findComponent(signoffUploaderStub)
  const input = uploader.get('input[type="file"]')
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
  await flushPromises()
}

describe('O7 fulfillment routes', () => {
  it('binds the outbound and signoff paths to their real page components', () => {
    const outboundRoute = fulfillmentRoutes.find((route) => route.path === '/outbounds')
    const signoffRoute = fulfillmentRoutes.find((route) => route.path === '/delivery-signoff')

    expect(outboundRoute?.component).toBe(ProductOutboundPage)
    expect(signoffRoute?.component).toBe(DeliverySignoffPage)
  })
})

describe('ProductOutboundPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.route.query = {}
    mocks.getOutboundPage.mockResolvedValue({ list: [outbound()], total: 1 })
    mocks.getOutbound.mockResolvedValue(outbound())
    mocks.confirmOutbound.mockResolvedValue(true)
    mocks.createOutbound.mockResolvedValue('11')
    mocks.reverseOutbound.mockResolvedValue(true)
    mocks.updateOutbound.mockResolvedValue(true)
    mocks.getSignoffPage.mockResolvedValue({ list: [], total: 0 })
    mocks.getSignoff.mockResolvedValue(signoff())
    mocks.createSignoff.mockResolvedValue(18)
    mocks.updateSignoff.mockResolvedValue(true)
    mocks.confirmSignoff.mockResolvedValue(true)
    mocks.cancelSignoff.mockResolvedValue(true)
    mocks.uploadSignoffAttachment.mockResolvedValue('https://files.example/signoff/receipt.pdf')
    mocks.showConfirmDialog.mockResolvedValue(undefined)
    storePermissions([
      'project:product-outbound:query',
      'project:product-outbound:update',
      'project:delivery-signoff:query',
      'project:delivery-signoff:create'
    ])
  })

  it('gives each outbound detail action a unique accessible name', async () => {
    const firstOutbound = outbound()
    const secondOutbound = {
      ...outbound('confirmed'),
      id: 10,
      outboundNo: 'CK-2026-002'
    }
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [firstOutbound, secondOutbound], total: 2 })
    mocks.getOutbound.mockClear()

    const wrapper = mount(ProductOutboundPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanEmpty: { props: ['description'], template: '<div>{{ description }}</div>' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    const firstDetail = wrapper.get('[aria-label="查看CK-2026-001详情"]')
    const secondDetail = wrapper.get('[aria-label="查看CK-2026-002详情"]')
    expect(firstDetail.text().trim()).toBe('查看详情')
    expect(secondDetail.text().trim()).toBe('查看详情')

    await firstDetail.trigger('click')
    await secondDetail.trigger('click')
    await flushPromises()

    expect(mocks.getOutbound).toHaveBeenNthCalledWith(1, '9')
    expect(mocks.getOutbound).toHaveBeenNthCalledWith(2, '10')
  })

  it('uses the brand-blue primary action for outbound search', async () => {
    const wrapper = mount(ProductOutboundPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanEmpty: { props: ['description'], template: '<div>{{ description }}</div>' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('[data-testid="outbound-search"]').classes()).toContain('primary-action')
  })

  it('keeps outbound and signoff actions at 48px touch targets', async () => {
    const outboundWrapper = mount(ProductOutboundPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanEmpty: { props: ['description'], template: '<div>{{ description }}</div>' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    const signoffWrapper = mount(DeliverySignoffPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanEmpty: { props: ['description'], template: '<div>{{ description }}</div>' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(outboundWrapper.get('[data-testid="outbound-search"]').classes()).toContain('touch-target-48')
    expect(signoffWrapper.get('[data-testid="signoff-search"]').classes()).toContain('touch-target-48')
  })

  it('renders a structured outbound workspace shell for the visual list/detail flow', async () => {
    const wrapper = mount(ProductOutboundPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanEmpty: { props: ['description'], template: '<div>{{ description }}</div>' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('main[data-motion="page-enter"]')).toBeTruthy()
    expect(wrapper.get('[data-testid="outbound-workspace-hero"]').text()).toContain('出库确认')
    expect(wrapper.get('[data-testid="outbound-filter-summary"]').text()).toContain('出库筛选')
    expect(wrapper.get('[data-testid="outbound-list-summary"]').text()).toContain('出库单')
  })

  it.each([
    ['array response', [2026, 8, 21], '2026-08-21'],
    ['ISO response', '2026-08-21', '2026-08-21'],
    ['slash response', '2026/08/21', '2026-08-21']
  ])('normalizes %s outbound dates for list and detail display', async (_label, outboundDate, expectedDate) => {
    mocks.getOutboundPage.mockResolvedValueOnce({
      list: [{ ...outbound(), outboundDate }],
      total: 1
    })
    mocks.getOutbound.mockResolvedValueOnce({ ...outbound(), outboundDate })
    const wrapper = mountOutbound()
    await flushPromises()

    expect(wrapper.text()).toContain(expectedDate)
    expect(wrapper.text()).not.toContain('2026/08/21')
    await wrapper.get('[aria-label="查看CK-2026-001详情"]').trigger('click')
    await flushPromises()
    expect(mocks.getOutbound).toHaveBeenCalledWith('9')
    expect(wrapper.get('[aria-label="出库详情"]').text()).toContain(expectedDate)
  })

  it.each([
    ['short array', [2026, 8]],
    ['invalid month', [2026, 13, 1]],
    ['invalid string', 'bad-date']
  ])('shows a visible error for %s outbound dates', async (_label, outboundDate) => {
    mocks.getOutboundPage.mockResolvedValueOnce({
      list: [{ ...outbound(), outboundDate }],
      total: 1
    })
    const wrapper = mountOutbound()
    await flushPromises()

    expect(wrapper.text()).toContain('日期异常')
    expect(wrapper.text()).toContain('CK-2026-001')
  })

  it('uses the normalized date in detail and draft edit fields', async () => {
    const arrayDateOutbound = { ...outbound(), outboundDate: [2026, 8, 21] }
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [arrayDateOutbound], total: 1 })
    mocks.getOutbound.mockResolvedValue(arrayDateOutbound)
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.get('[aria-label="查看CK-2026-001详情"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[aria-label="出库详情"]').text()).toContain('2026-08-21')

    await wrapper.get('[data-testid="outbound-edit-9"]').trigger('click')
    await flushPromises()
    expect((wrapper.get('input[aria-label="出库日期"]').element as HTMLInputElement).value)
      .toBe('2026-08-21')
  })

  it('searches by the supported filters, resets to the first page, and restores defaults', async () => {
    mocks.getOutboundPage.mockResolvedValue({ list: [outbound()], total: 1 })
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.get('input[aria-label="出库单号筛选"]').setValue(' CK-2026-001 ')
    await wrapper.get('input[aria-label="项目筛选"]').setValue('0009007199254740993')
    await wrapper.get('input[aria-label="客户名称筛选"]').setValue('华东客户')
    await wrapper.get('select[aria-label="状态筛选"]').setValue('draft')
    await wrapper.get('[data-testid="outbound-search"]').trigger('click')
    await flushPromises()

    expect(mocks.getOutboundPage).toHaveBeenLastCalledWith({
      pageNo: 1,
      pageSize: 10,
      outboundNo: 'CK-2026-001',
      projectId: '9007199254740993',
      customerName: '华东客户',
      status: 'draft'
    })
    await wrapper.get('[data-testid="outbound-reset"]').trigger('click')
    await flushPromises()

    expect(mocks.getOutboundPage).toHaveBeenLastCalledWith({ pageNo: 1, pageSize: 10 })
    expect((wrapper.get('input[aria-label="出库单号筛选"]').element as HTMLInputElement).value).toBe('')
  })

  it('rejects an invalid project filter without sending another page request', async () => {
    const wrapper = mountOutbound()
    await flushPromises()
    const initialRequestCount = mocks.getOutboundPage.mock.calls.length

    await wrapper.get('input[aria-label="项目筛选"]').setValue('20.5')
    await wrapper.get('[data-testid="outbound-search"]').trigger('click')
    await flushPromises()

    expect(mocks.getOutboundPage).toHaveBeenCalledTimes(initialRequestCount)
    expect(wrapper.get('[data-testid="outbound-project-filter-error"]').text())
      .toContain('所选项目无效，请重新选择')
  })

  it('shows a create form for the create permission and submits exact string IDs and decimals', async () => {
    storePermissions([
      'project:product-outbound:query',
      'project:product-outbound:create'
    ])
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.get('[data-testid="outbound-create"]').trigger('click')
    await wrapper.get('input[aria-label="出库单号"]').setValue('CK-HIGH-001')
    await wrapper.get('input[aria-label="项目"]').setValue('0009007199254740993')
    await wrapper.get('input[aria-label="出库日期"]').setValue('2026-08-21')
    await wrapper.get('input[aria-label="物料 ID 1"]').setValue('0009007199254740993')
    await wrapper.get('input[aria-label="产品名称 1"]').setValue('成品轴')
    await wrapper.get('input[aria-label="数量 1"]').setValue('2.0000')
    await wrapper.get('input[aria-label="单价 1"]').setValue('0.10')
    await wrapper.get('[data-testid="custom-data-add"]').trigger('click')
    await wrapper.get('input[aria-label="自定义字段名称1"]').setValue('批次')
    await wrapper.get('input[aria-label="自定义字段值1"]').setValue('A-01')

    await wrapper.get('[data-testid="outbound-draft-form"]').trigger('submit')
    await flushPromises()

    expect(mocks.createOutbound).toHaveBeenCalledWith({
      outboundNo: 'CK-HIGH-001',
      projectId: '9007199254740993',
      outboundDate: '2026-08-21',
      customData: { 批次: 'A-01' },
      items: [{
        materialId: '9007199254740993',
        productName: '成品轴',
        qty: '2.0000',
        unitPrice: '0.10',
      }]
    })
  })

  it('exposes draft edit and confirmed reverse actions only with update permission', async () => {
    const confirmed = { ...outbound('confirmed'), id: 10, outboundNo: 'CK-2026-002' }
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [outbound(), confirmed], total: 2 })
    const wrapper = mountOutbound()
    await flushPromises()

    expect(wrapper.get('[data-testid="outbound-edit-9"]')).toBeTruthy()
    expect(wrapper.get('[data-testid="outbound-reverse-10"]')).toBeTruthy()

    await wrapper.get('[data-testid="outbound-reverse-10"]').trigger('click')
    await wrapper.get('textarea[aria-label="冲销原因"]').setValue('客户取消发货')
    await wrapper.get('[data-testid="outbound-reverse-submit"]').trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      message: expect.stringMatching(/CK-2026-002.*冲销/)
    }))
    expect(mocks.reverseOutbound).toHaveBeenCalledWith('10', '客户取消发货')
  })

  it('gives outbound confirmation and reverse actions labeled 44px targets', async () => {
    const confirmed = { ...outbound('confirmed'), id: 10, outboundNo: 'CK-2026-002' }
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [outbound(), confirmed], total: 2 })
    const wrapper = mountOutbound()
    await flushPromises()

    const confirmButton = wrapper.get('[data-testid="outbound-confirm-9"]')
    const reverseButton = wrapper.get('[data-testid="outbound-reverse-10"]')
    expect(confirmButton.attributes('aria-label')).toBe('确认CK-2026-001出库')
    expect(reverseButton.attributes('aria-label')).toBe('冲销CK-2026-002')
    expect(confirmButton.classes()).toContain('primary-action')
    expect(reverseButton.classes()).toContain('ghost-button')
  })

  it('confirms a reverse once after a nonblank reason and final confirmation', async () => {
    const confirmation = deferred<void>()
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [outbound('confirmed')], total: 1 })
    mocks.showConfirmDialog.mockReturnValueOnce(confirmation.promise)
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.get('[data-testid="outbound-reverse-9"]').trigger('click')
    await wrapper.get('textarea[aria-label="冲销原因"]').setValue('客户取消发货')
    const submit = wrapper.get('[data-testid="outbound-reverse-submit"]')
    await submit.trigger('click')
    await submit.trigger('click')

    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)
    expect(mocks.reverseOutbound).not.toHaveBeenCalled()

    confirmation.resolve()
    await flushPromises()

    expect(mocks.reverseOutbound).toHaveBeenCalledTimes(1)
    expect(mocks.reverseOutbound).toHaveBeenCalledWith('9', '客户取消发货')
  })

  it.each(['cancel', 'close'])('does not reverse when the final confirmation is %s', async (dismissal) => {
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [outbound('confirmed')], total: 1 })
    mocks.showConfirmDialog.mockRejectedValueOnce(dismissal)
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.get('[data-testid="outbound-reverse-9"]').trigger('click')
    await wrapper.get('textarea[aria-label="冲销原因"]').setValue('客户取消发货')
    await wrapper.get('[data-testid="outbound-reverse-submit"]').trigger('click')
    await flushPromises()

    expect(mocks.reverseOutbound).not.toHaveBeenCalled()
  })

  it('does not reverse with a blank reason', async () => {
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [outbound('confirmed')], total: 1 })
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.get('[data-testid="outbound-reverse-9"]').trigger('click')
    await wrapper.get('[data-testid="outbound-reverse-submit"]').trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).not.toHaveBeenCalled()
    expect(mocks.reverseOutbound).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('请输入冲销原因')
  })

  it('loads a draft for editing and sends the existing fields back as exact strings', async () => {
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.get('[data-testid="outbound-edit-9"]').trigger('click')
    await flushPromises()
    await wrapper.get('[data-testid="outbound-draft-form"]').trigger('submit')
    await flushPromises()

    expect(mocks.getOutbound).toHaveBeenCalledWith('9')
    expect(mocks.updateOutbound).toHaveBeenCalledWith(expect.objectContaining({
      id: '9',
      projectId: '10',
      items: [expect.objectContaining({
        id: '91',
        materialId: '501',
        qty: '2',
        unitPrice: '100'
      })]
    }))
  })

  it('round-trips custom fields in edit mode and renders nested values safely in detail', async () => {
    const customOutbound = {
      ...outbound(),
      customData: { 批次: 'A-01', 属性: { 易碎: true } }
    }
    mocks.getOutbound.mockResolvedValue(customOutbound)
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.find('[aria-label="查看CK-2026-001详情"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[aria-label="出库详情"]').text()).toContain('批次')
    expect(wrapper.get('[aria-label="出库详情"]').text()).toContain('A-01')
    expect(wrapper.get('[aria-label="出库详情"]').text()).toContain('属性')
    expect(wrapper.get('[aria-label="出库详情"]').text()).toContain('易碎：是')
    expect(wrapper.get('[aria-label="出库详情"]').text()).not.toContain('{"易碎"')
    expect(wrapper.get('[aria-label="出库详情"]').text()).not.toContain('[object Object]')

    await wrapper.get('[data-testid="outbound-edit-9"]').trigger('click')
    await flushPromises()
    expect((wrapper.get('input[aria-label="自定义字段名称1"]').element as HTMLInputElement).value).toBe('批次')
    expect((wrapper.get('input[aria-label="自定义字段值2"]').element as HTMLInputElement).value).toBe('易碎：是')

    await wrapper.get('[data-testid="outbound-draft-form"]').trigger('submit')
    await flushPromises()
    expect(mocks.updateOutbound).toHaveBeenLastCalledWith(expect.objectContaining({
      customData: { 批次: 'A-01', 属性: { 易碎: true } }
    }))
  })

  it('shows loading, empty, and explicit pagination state', async () => {
    const request = deferred<{ list: unknown[]; total: number }>()
    mocks.getOutboundPage.mockReturnValueOnce(request.promise)
    const wrapper = mountOutbound()

    expect(wrapper.text()).toContain('读取出库单')
    request.resolve({ list: [], total: 0 })
    await flushPromises()

    expect(mocks.getOutboundPage).toHaveBeenCalledWith({ pageNo: 1, pageSize: 10 })
    expect(wrapper.text()).toContain('暂无出库单')
    expect(wrapper.text()).toContain('第 1 页')
  })

  it('keeps load failure distinct from empty and retries it', async () => {
    mocks.getOutboundPage.mockRejectedValueOnce(new Error('outbound unavailable'))
    const wrapper = mountOutbound()
    await flushPromises()

    expect(wrapper.text()).toContain('出库单加载失败，请重试')
    expect(wrapper.text()).not.toContain('暂无出库单')

    mocks.getOutboundPage.mockResolvedValueOnce({ list: [outbound()], total: 1 })
    await wrapper.get('[data-testid="outbound-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.getOutboundPage).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('CK-2026-001')
  })

  it('loads the selected detail and pages forward when more rows exist', async () => {
    mocks.getOutboundPage.mockResolvedValue({ list: [outbound()], total: 11 })
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '查看详情')!.trigger('click')
    await flushPromises()
    expect(mocks.getOutbound).toHaveBeenCalledWith('9')
    expect(wrapper.text()).toContain('成品轴')
    expect(wrapper.text()).toContain('2 件')
    expect(wrapper.get('[aria-label="出库详情"]').text()).toContain('检修项目')
    expect(wrapper.get('[aria-label="出库详情"]').text()).toContain('成品仓')
    expect(wrapper.get('[aria-label="出库详情"]').text()).not.toContain('501')

    await wrapper.findAll('button').find((button) => button.text() === '下一页')!.trigger('click')
    await flushPromises()
    expect(mocks.getOutboundPage).toHaveBeenLastCalledWith({ pageNo: 2, pageSize: 10 })
  })

  it('keeps the newest outbound detail and its actions when an older request resolves last', async () => {
    const oldDetail = deferred<ReturnType<typeof outbound>>()
    const newDetail = deferred<ReturnType<typeof outbound>>()
    const oldOutbound = {
      ...outbound('draft'),
      id: 9,
      outboundNo: 'CK-OLD',
      items: [{ ...outbound().items[0], productName: '旧物料' }]
    }
    const newOutbound = {
      ...outbound('signed'),
      id: 10,
      outboundNo: 'CK-NEW',
      items: [{ ...outbound().items[0], id: 101, outboundId: 10, productName: '新物料' }]
    }
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [oldOutbound, newOutbound], total: 2 })
    mocks.getOutbound
      .mockReturnValueOnce(oldDetail.promise)
      .mockReturnValueOnce(newDetail.promise)
    const wrapper = mountOutbound()
    await flushPromises()
    const detailButtons = wrapper.findAll('button').filter((button) => button.text() === '查看详情')

    await detailButtons[0].trigger('click')
    await detailButtons[1].trigger('click')
    newDetail.resolve(newOutbound)
    await flushPromises()

    expect(wrapper.get('[aria-label="出库详情"]').text()).toContain('新物料')
    expect(wrapper.get('[aria-label="出库详情"]').findAll('button').some((button) => button.text() === '确认出库')).toBe(false)

    oldDetail.resolve(oldOutbound)
    await flushPromises()

    expect(wrapper.get('[aria-label="出库详情"]').text()).toContain('新物料')
    expect(wrapper.get('[aria-label="出库详情"]').text()).not.toContain('旧物料')
    expect(wrapper.get('[aria-label="出库详情"]').findAll('button').some((button) => button.text() === '确认出库')).toBe(false)
  })

  it('confirms only a draft with the stock and immutable-ledger consequence', async () => {
    const wrapper = mountOutbound()
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '查看详情')!.trigger('click')
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '确认出库')!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      message: expect.stringMatching(/CK-2026-001.*扣减库存.*不可变库存流水/)
    }))
    expect(mocks.confirmOutbound).toHaveBeenCalledWith('9')
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('出库单已确认')
    expect(mocks.getOutboundPage).toHaveBeenCalledTimes(2)
    expect(mocks.getOutboundPage).toHaveBeenLastCalledWith({ pageNo: 1, pageSize: 10 })
    expect(mocks.getOutbound).toHaveBeenCalledTimes(2)
    expect(mocks.getOutbound).toHaveBeenLastCalledWith('9')
  })

  it('keeps the dangerous confirmation hidden for a query-only role', async () => {
    storePermissions(['project:product-outbound:query'])
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [outbound('confirmed')], total: 1 })
    mocks.getOutbound.mockResolvedValueOnce(outbound('confirmed'))
    const wrapper = mountOutbound()
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '查看详情')!.trigger('click')
    await flushPromises()

    expect(wrapper.findAll('button').some((button) => button.text() === '确认出库')).toBe(false)
    expect(wrapper.findAll('button').some((button) => button.text() === '去签收')).toBe(false)
    expect(wrapper.find('[data-testid="outbound-create"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('确认后库存扣减立即生效')
  })

  it('keeps signoff navigation hidden when create exists without signoff query', async () => {
    storePermissions(['project:product-outbound:query', 'project:delivery-signoff:create'])
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [outbound('confirmed')], total: 1 })
    const wrapper = mountOutbound()
    await flushPromises()

    expect(wrapper.findAll('button').some((button) => button.text() === '去签收')).toBe(false)
  })

  it.each(['cancel', 'close'])('does not confirm after %s dismisses the dialog', async (dismissal) => {
    const wrapper = mountOutbound()
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '查看详情')!.trigger('click')
    await flushPromises()
    mocks.showConfirmDialog.mockRejectedValueOnce(dismissal)

    await wrapper.findAll('button').find((button) => button.text() === '确认出库')!.trigger('click')
    await flushPromises()

    expect(mocks.confirmOutbound).not.toHaveBeenCalled()
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
  })

  it('prevents duplicate confirmation while the dialog is pending', async () => {
    const confirmation = deferred<void>()
    const wrapper = mountOutbound()
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '查看详情')!.trigger('click')
    await flushPromises()
    mocks.showConfirmDialog.mockReturnValueOnce(confirmation.promise)
    const button = wrapper.findAll('button').find((item) => item.text() === '确认出库')!

    await button.trigger('click')
    await button.trigger('click')
    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)

    confirmation.resolve()
    await flushPromises()
    expect(mocks.confirmOutbound).toHaveBeenCalledTimes(1)
  })

  it.each(['confirmed', 'delivered'])('opens signoff for a %s outbound', async (status) => {
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [outbound(status)], total: 1 })
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '去签收')!.trigger('click')

    expect(mocks.router.push).toHaveBeenCalledWith({
      path: '/delivery-signoff',
      query: { outboundId: '9' }
    })
  })

  it('shows action failure without a success message', async () => {
    mocks.confirmOutbound.mockRejectedValueOnce(new Error('stock insufficient'))
    const wrapper = mountOutbound()
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '查看详情')!.trigger('click')
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '确认出库')!.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('出库确认失败，请重试')
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
  })

  it('keeps outbound confirmation failure visible and retries the same action', async () => {
    mocks.confirmOutbound.mockRejectedValueOnce(new Error('stock insufficient')).mockResolvedValueOnce(true)
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.get('[data-testid="outbound-confirm-9"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="outbound-confirm-retry"]').text()).toContain('重试确认出库')
    expect(wrapper.get('[data-testid="outbound-confirm-retry"]').attributes('data-size')).toBe('44')

    await wrapper.get('[data-testid="outbound-confirm-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.confirmOutbound).toHaveBeenCalledTimes(2)
    expect(wrapper.find('[data-testid="outbound-confirm-retry"]').exists()).toBe(false)
  })

  it('keeps outbound reverse failure visible and retries the same action', async () => {
    mocks.getOutboundPage.mockResolvedValueOnce({ list: [outbound('confirmed')], total: 1 })
    mocks.reverseOutbound.mockRejectedValueOnce(new Error('reverse unavailable')).mockResolvedValueOnce(true)
    const wrapper = mountOutbound()
    await flushPromises()

    await wrapper.get('[data-testid="outbound-reverse-9"]').trigger('click')
    await wrapper.get('textarea[aria-label="冲销原因"]').setValue('客户取消发货')
    await wrapper.get('[data-testid="outbound-reverse-submit"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="outbound-reverse-retry"]').text()).toContain('重试冲销')
    expect(wrapper.get('[data-testid="outbound-reverse-retry"]').attributes('data-size')).toBe('44')

    await wrapper.get('[data-testid="outbound-reverse-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.reverseOutbound).toHaveBeenCalledTimes(2)
    expect(wrapper.find('[data-testid="outbound-reverse-retry"]').exists()).toBe(false)
  })

  it('keeps one outbound confirmation request while the API is pending', async () => {
    const request = deferred<boolean>()
    mocks.confirmOutbound.mockReturnValueOnce(request.promise)
    const wrapper = mountOutbound()
    await flushPromises()
    const button = wrapper.get('[data-testid="outbound-confirm-9"]')

    const firstClick = button.trigger('click')
    await flushPromises()
    const secondClick = button.trigger('click')
    await flushPromises()

    expect(mocks.confirmOutbound).toHaveBeenCalledTimes(1)
    request.resolve(true)
    await Promise.all([firstClick, secondClick])
    await flushPromises()
  })
})

describe('DeliverySignoffPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.route.query = { outboundId: '9', projectId: '999', customerName: '伪造客户' }
    mocks.getOutboundPage.mockResolvedValue({ list: [outbound('confirmed')], total: 1 })
    mocks.getOutbound.mockResolvedValue(outbound('confirmed'))
    mocks.getSignoffPage.mockResolvedValue({ list: [], total: 0 })
    mocks.getSignoff.mockResolvedValue(signoff())
    mocks.createSignoff.mockResolvedValue(18)
    mocks.showConfirmDialog.mockResolvedValue(undefined)
    storePermissions([
      'project:delivery-signoff:query',
      'project:delivery-signoff:create',
      'project:delivery-signoff:update'
    ])
  })

  it('uses the brand-blue primary action for signoff submission', async () => {
    const wrapper = mount(DeliverySignoffPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanEmpty: { props: ['description'], template: '<div>{{ description }}</div>' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('.submit-button').classes()).toContain('primary-action')
  })

  it('renders a structured signoff workspace shell for the visual list/detail flow', async () => {
    const wrapper = mount(DeliverySignoffPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanEmpty: { props: ['description'], template: '<div>{{ description }}</div>' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('main[data-motion="page-enter"]')).toBeTruthy()
    expect(wrapper.get('[data-testid="signoff-workspace-hero"]').text()).toContain('CK-2026-001')
    expect(wrapper.get('[data-testid="signoff-filter-summary"]').text()).toContain('签收记录筛选')
    expect(wrapper.get('[data-testid="signoff-list-summary"]').text()).toContain('签收记录')
  })

  it('filters signoff history through the server contract and resets the filters', async () => {
    mocks.route.query = {}
    const wrapper = mountSignoff()
    await flushPromises()

    await wrapper.find('input[aria-label="签收单号筛选"]').setValue('QS-2026-')
    await wrapper.find('input[aria-label="项目筛选"]').setValue('0009007199254740993')
    await wrapper.find('select[aria-label="签收状态筛选"]').setValue('signed')
    await wrapper.get('[data-testid="signoff-search"]').trigger('click')
    await flushPromises()

    expect(mocks.getSignoffPage).toHaveBeenNthCalledWith(2, {
      pageNo: 1,
      pageSize: 10,
      signoffNo: 'QS-2026-',
      projectId: '9007199254740993',
      status: 'signed'
    })

    await wrapper.get('[data-testid="signoff-reset"]').trigger('click')
    await flushPromises()

    expect(mocks.getSignoffPage).toHaveBeenNthCalledWith(3, { pageNo: 1, pageSize: 10 })
    expect((wrapper.find('input[aria-label="签收单号筛选"]').element as HTMLInputElement).value).toBe('')
    expect((wrapper.find('input[aria-label="项目筛选"]').element as HTMLInputElement).value).toBe('')
    expect((wrapper.find('select[aria-label="签收状态筛选"]').element as HTMLSelectElement).value).toBe('')
  })

  it.each(['0', '-1', '20.5', '1e3', '9223372036854775808'])('rejects an invalid signoff project filter %s without sending a page request', async (projectId) => {
    mocks.route.query = {}
    const wrapper = mountSignoff()
    await flushPromises()
    const initialCalls = mocks.getSignoffPage.mock.calls.length

    await wrapper.find('input[aria-label="项目筛选"]').setValue(projectId)
    await wrapper.get('[data-testid="signoff-search"]').trigger('click')
    await flushPromises()

    expect(mocks.getSignoffPage).toHaveBeenCalledTimes(initialCalls)
    expect(wrapper.text()).toContain('所选项目无效，请重新选择')
  })

  it('does not let a late signoff page response replace a newer filter result', async () => {
    const late = deferred<{ list: ReturnType<typeof signoff>[]; total: number }>()
    const fresh = { ...signoff(), id: 19, signoffNo: 'QS-FRESH' }
    const stale = { ...signoff(), id: 18, signoffNo: 'QS-STALE' }
    mocks.route.query = {}
    mocks.getSignoffPage.mockReset()
    mocks.getSignoffPage
      .mockReturnValueOnce(late.promise)
      .mockResolvedValueOnce({ list: [fresh], total: 1 })
    const wrapper = mountSignoff()
    await Promise.resolve()

    await wrapper.find('input[aria-label="签收单号筛选"]').setValue('QS-FRESH')
    await wrapper.get('[data-testid="signoff-search"]').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('QS-FRESH')

    late.resolve({ list: [stale], total: 1 })
    await flushPromises()

    expect(wrapper.text()).toContain('QS-FRESH')
    expect(wrapper.text()).not.toContain('QS-STALE')
  })

  it('does not let a late signoff page failure clear a newer filter result', async () => {
    const late = deferred<{ list: ReturnType<typeof signoff>[]; total: number }>()
    const fresh = { ...signoff(), id: 19, signoffNo: 'QS-FRESH' }
    mocks.route.query = {}
    mocks.getSignoffPage.mockReset()
    mocks.getSignoffPage
      .mockReturnValueOnce(late.promise)
      .mockResolvedValueOnce({ list: [fresh], total: 1 })
    const wrapper = mountSignoff()
    await Promise.resolve()

    await wrapper.find('input[aria-label="签收单号筛选"]').setValue('QS-FRESH')
    await wrapper.get('[data-testid="signoff-search"]').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('QS-FRESH')

    late.reject(new Error('stale request failed'))
    await flushPromises()

    expect(wrapper.text()).toContain('QS-FRESH')
    expect(wrapper.text()).not.toContain('签收记录加载失败，请重试')
  })

  it.each(['abc', '0'])('shows a persistent error and skips requests for invalid outboundId %s', async (outboundId) => {
    mocks.route.query = { outboundId }
    const wrapper = mountSignoff()
    await flushPromises()

    expect(wrapper.text()).toContain('出库单参数无效')
    expect(mocks.getOutbound).not.toHaveBeenCalled()
    expect(mocks.getSignoffPage).not.toHaveBeenCalled()
  })

  it('reloads the outbound from its route id and retries an explicit failure', async () => {
    mocks.getOutbound.mockRejectedValueOnce(new Error('outbound unavailable'))
    const wrapper = mountSignoff()
    await flushPromises()

    expect(mocks.getOutbound).toHaveBeenCalledWith('9')
    expect(wrapper.text()).toContain('出库单加载失败，请重试')
    expect(wrapper.find('form').exists()).toBe(false)

    mocks.getOutbound.mockResolvedValueOnce(outbound('confirmed'))
    await wrapper.get('[data-testid="signoff-outbound-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.getOutbound).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).toContain('CK-2026-001')
    expect(wrapper.find('form').exists()).toBe(true)
  })

  it('keeps high outbound and project Long IDs exact in route, query, and create payload', async () => {
    const highOutboundId = '2087123349853548553'
    const highProjectId = '9007199254740993'
    mocks.route.query = { outboundId: highOutboundId }
    mocks.getOutbound.mockResolvedValueOnce({
      ...outbound('confirmed'),
      id: highOutboundId,
      projectId: highProjectId
    })
    const wrapper = mountSignoff()
    await flushPromises()

    expect(mocks.getOutbound).toHaveBeenCalledWith(highOutboundId)
    expect(mocks.getSignoffPage).toHaveBeenCalledWith({
      pageNo: 1,
      pageSize: 10,
      outboundId: highOutboundId
    })

    await wrapper.find('input[aria-label="签收单号"]').setValue('QS-HIGH-ID')
    await wrapper.find('input[aria-label="签收日期"]').setValue('2026-07-22')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createSignoff).toHaveBeenCalledWith(expect.objectContaining({
      projectId: highProjectId,
      outboundId: highOutboundId
    }))
  })

  it('derives project, customer and the default six-month warranty from the fresh outbound', async () => {
    const wrapper = mountSignoff()
    await flushPromises()

    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(mocks.showFailToast).toHaveBeenCalledWith('请输入签收单号')
    expect(mocks.createSignoff).not.toHaveBeenCalled()

    await wrapper.find('input[aria-label="签收单号"]').setValue('QS-2026-001')
    await wrapper.find('input[aria-label="签收人"]').setValue('张三')
    await wrapper.find('input[aria-label="签收日期"]').setValue('2026-07-22')
    const attachmentFile = new File(['receipt'], 'receipt.pdf', { type: 'application/pdf' })
    await uploadSignoffFile(wrapper, attachmentFile)
    await flushPromises()
    await wrapper.find('[aria-label="备注"]').setValue('客户现场签收')
    expect((wrapper.find('input[aria-label="质保开始日期"]').element as HTMLInputElement).value).toBe('2026-07-22')
    expect((wrapper.find('input[aria-label="质保结束日期"]').element as HTMLInputElement).value).toBe('2027-01-21')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      message: expect.stringMatching(/CK-2026-001.*进入质保阶段/)
    }))
    expect(mocks.createSignoff).toHaveBeenCalledWith({
      signoffNo: 'QS-2026-001',
      projectId: '10',
      outboundId: '9',
      customerName: '华东客户',
      signoffUser: '张三',
      signoffDate: '2026-07-22',
      warrantyStartDate: '2026-07-22',
      warrantyEndDate: '2027-01-21',
      attachmentUrls: ['https://files.example/signoff/receipt.pdf'],
      remark: '客户现场签收'
    })
    expect(JSON.stringify(mocks.createSignoff.mock.calls)).not.toMatch(/operator|userId/i)
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('客户签收已登记')
    expect(mocks.router.replace).toHaveBeenCalledWith('/outbounds')
  })

  it('uploads a selected attachment through the formal uploader and submits custom data', async () => {
    mocks.uploadSignoffAttachment.mockResolvedValueOnce('https://files.example/signoff/receipt.pdf')
    const wrapper = mount(DeliverySignoffPage, {
      global: {
        stubs: {
          ...commonStubs,
          VanUploader: signoffUploaderStub
        }
      }
    })
    await flushPromises()

    const file = new File(['receipt'], 'receipt.pdf', { type: 'application/pdf' })
    await wrapper.find('input[aria-label="签收单号"]').setValue('QS-2026-UPLOAD')
    await wrapper.find('input[aria-label="签收日期"]').setValue('2026-07-22')
    await wrapper.get('[data-testid="custom-data-add"]').trigger('click')
    await wrapper.find('input[aria-label="自定义字段名称1"]').setValue('批次')
    await wrapper.find('input[aria-label="自定义字段值1"]').setValue('A-01')
    expect(wrapper.find('[aria-label="附件地址"]').exists()).toBe(false)

    const uploader = wrapper.findComponent(signoffUploaderStub)
    expect(uploader.exists()).toBe(true)
    await uploadSignoffFile(wrapper, file)
    await flushPromises()
    expect(wrapper.get('[data-testid="signoff-attachment-name-1"]').text()).toContain('receipt.pdf')
    expect(wrapper.get('[data-testid="signoff-attachment-block"]').text()).toContain('application/pdf')
    expect(wrapper.get('[data-testid="signoff-attachment-preview-1"]').attributes('href'))
      .toBe('https://files.example/signoff/receipt.pdf')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.uploadSignoffAttachment).toHaveBeenCalledWith(file, expect.any(Function))
    expect(mocks.createSignoff).toHaveBeenCalledWith(expect.objectContaining({
      attachmentUrls: ['https://files.example/signoff/receipt.pdf'],
      customData: { 批次: 'A-01' }
    }))
  })

  it('exposes upload failure, blocks submit, and retries the official upload', async () => {
    mocks.uploadSignoffAttachment.mockRejectedValueOnce(new Error('upload unavailable'))
    const wrapper = mountSignoff()
    await flushPromises()
    await wrapper.find('input[aria-label="签收单号"]').setValue('QS-2026-RETRY')
    await wrapper.find('input[aria-label="签收日期"]').setValue('2026-07-22')
    await uploadSignoffFile(wrapper, new File(['retry'], 'retry.pdf', { type: 'application/pdf' }))
    await flushPromises()

    expect(wrapper.get('[data-testid="signoff-attachment-block"]').text()).toContain('上传失败')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(mocks.createSignoff).not.toHaveBeenCalled()
    expect(mocks.showFailToast).toHaveBeenCalledWith('附件上传失败，请重试')

    mocks.uploadSignoffAttachment.mockResolvedValueOnce('https://files.example/signoff/retry.pdf')
    await wrapper.get('[data-testid="signoff-attachment-retry-1"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="signoff-attachment-preview-1"]').attributes('href'))
      .toBe('https://files.example/signoff/retry.pdf')
  })

  it('keeps the signoff form hidden for a query-only role', async () => {
    storePermissions(['project:delivery-signoff:query'])
    const wrapper = mountSignoff()
    await flushPromises()

    expect(wrapper.find('form').exists()).toBe(false)
    expect(wrapper.findAll('button').some((button) => button.text() === '确认客户签收')).toBe(false)
    expect(wrapper.text()).toContain('无签收创建权限')
    expect(mocks.getSignoffPage).toHaveBeenCalled()
  })

  it('preserves the form and exposes failure without navigating or showing success', async () => {
    mocks.createSignoff.mockRejectedValueOnce(new Error('signoff rejected'))
    const wrapper = mountSignoff()
    await flushPromises()
    await wrapper.find('input[aria-label="签收单号"]').setValue('QS-FAIL-001')
    await wrapper.find('input[aria-label="签收日期"]').setValue('2026-07-22')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('客户签收提交失败，请核对后重试')
    expect((wrapper.find('input[aria-label="签收单号"]').element as HTMLInputElement).value).toBe('QS-FAIL-001')
    expect(mocks.showSuccessToast).not.toHaveBeenCalled()
    expect(mocks.router.replace).not.toHaveBeenCalled()
  })

  it('prevents duplicate form submission while confirmation is pending', async () => {
    const confirmation = deferred<void>()
    mocks.showConfirmDialog.mockReturnValueOnce(confirmation.promise)
    const wrapper = mountSignoff()
    await flushPromises()
    await wrapper.find('input[aria-label="签收单号"]').setValue('QS-2026-001')
    await wrapper.find('input[aria-label="签收日期"]').setValue('2026-07-22')

    await wrapper.find('form').trigger('submit')
    await wrapper.find('form').trigger('submit')
    expect(mocks.showConfirmDialog).toHaveBeenCalledTimes(1)

    confirmation.resolve()
    await flushPromises()
    expect(mocks.createSignoff).toHaveBeenCalledTimes(1)
  })

  it('loads and shows a signoff detail from the signoff page result', async () => {
    mocks.route.query = {}
    mocks.getSignoffPage.mockResolvedValueOnce({ list: [signoff()], total: 1 })
    const wrapper = mountSignoff()
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '查看签收详情')!.trigger('click')
    await flushPromises()

    expect(mocks.getSignoff).toHaveBeenCalledWith('18')
    const outboundFact = wrapper.findAll('[aria-label="签收详情"] .detail-facts > div')
      .find((fact) => fact.get('dt').text() === '出库单')
    expect(outboundFact?.get('dd').text()).toBe('CK-2026-001')
    expect(wrapper.text()).toContain('质保期 2026-07-22 至 2027-07-21')
    expect(wrapper.get('[aria-label="自定义字段"]').text()).toContain('客户确认: true')
    expect(wrapper.get('[aria-label="签收附件"]').text()).toContain('附件 1')
  })

  it('gives each signoff detail action a unique accessible name', async () => {
    const firstSignoff = signoff()
    const secondSignoff = {
      ...signoff(),
      id: 19,
      signoffNo: 'QS-2026-002'
    }
    mocks.route.query = {}
    mocks.getSignoffPage.mockResolvedValueOnce({ list: [firstSignoff, secondSignoff], total: 2 })
    mocks.getSignoff.mockClear()

    const wrapper = mount(DeliverySignoffPage, {
      global: {
        plugins: [Vant],
        stubs: {
          VanEmpty: { props: ['description'], template: '<div>{{ description }}</div>' },
          VanLoading: { template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    const firstDetail = wrapper.get('[aria-label="查看QS-2026-001签收详情"]')
    const secondDetail = wrapper.get('[aria-label="查看QS-2026-002签收详情"]')
    expect(firstDetail.text().trim()).toBe('查看签收详情')
    expect(secondDetail.text().trim()).toBe('查看签收详情')

    await firstDetail.trigger('click')
    await secondDetail.trigger('click')
    await flushPromises()

    expect(mocks.getSignoff).toHaveBeenNthCalledWith(1, '18')
    expect(mocks.getSignoff).toHaveBeenNthCalledWith(2, '19')
  })

  it('keeps the newest signoff detail when an older request resolves last', async () => {
    const oldDetail = deferred<ReturnType<typeof signoff>>()
    const newDetail = deferred<ReturnType<typeof signoff>>()
    const oldSignoff = {
      ...signoff(),
      id: 18,
      signoffNo: 'QS-OLD',
      remark: '旧签收详情'
    }
    const newSignoff = {
      ...signoff(),
      id: 19,
      signoffNo: 'QS-NEW',
      remark: '新签收详情'
    }
    mocks.route.query = {}
    mocks.getSignoffPage.mockResolvedValueOnce({ list: [oldSignoff, newSignoff], total: 2 })
    mocks.getSignoff
      .mockReturnValueOnce(oldDetail.promise)
      .mockReturnValueOnce(newDetail.promise)
    const wrapper = mountSignoff()
    await flushPromises()
    const detailButtons = wrapper.findAll('button').filter((button) => button.text() === '查看签收详情')

    await detailButtons[0].trigger('click')
    await detailButtons[1].trigger('click')
    newDetail.resolve(newSignoff)
    await flushPromises()
    expect(wrapper.get('[aria-label="签收详情"]').text()).toContain('新签收详情')

    oldDetail.resolve(oldSignoff)
    await flushPromises()
    expect(wrapper.get('[aria-label="签收详情"]').text()).toContain('新签收详情')
    expect(wrapper.get('[aria-label="签收详情"]').text()).not.toContain('旧签收详情')
  })

  it('keeps signoff detail failure visible and retries the same detail id', async () => {
    mocks.route.query = {}
    mocks.getSignoffPage.mockResolvedValueOnce({ list: [signoff()], total: 1 })
    mocks.getSignoff.mockRejectedValueOnce(new Error('signoff detail unavailable'))
    const wrapper = mountSignoff()
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '查看签收详情')!.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('签收详情加载失败，请重试')
    expect(mocks.getSignoff).toHaveBeenCalledWith('18')

    mocks.getSignoff.mockResolvedValueOnce(signoff())
    await wrapper.get('[data-testid="signoff-detail-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.getSignoff).toHaveBeenCalledTimes(2)
    expect(mocks.getSignoff).toHaveBeenLastCalledWith('18')
    expect(wrapper.text()).toContain('质保期 2026-07-22 至 2027-07-21')
  })

  it('offers edit only for pending signoffs and sends the loaded record with its Long ID', async () => {
    const pending = {
      ...signoff(),
      id: '9007199254740993',
      status: 'pending',
      signoffNo: 'QS-PENDING'
    }
    const signed = { ...signoff(), id: '19', status: 'signed', signoffNo: 'QS-SIGNED' }
    mocks.route.query = {}
    mocks.getSignoffPage.mockResolvedValueOnce({ list: [pending, signed], total: 2 })
    mocks.getSignoff.mockResolvedValueOnce(pending)
    mocks.showConfirmDialog.mockResolvedValue(true)

    const wrapper = mountSignoff()
    await flushPromises()

    expect(wrapper.get('[data-testid="signoff-edit-9007199254740993"]')).toBeTruthy()
    expect(wrapper.get('[data-testid="signoff-confirm-9007199254740993"]')).toBeTruthy()
    expect(wrapper.get('[data-testid="signoff-cancel-9007199254740993"]')).toBeTruthy()
    expect(wrapper.find('[data-testid="signoff-edit-19"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="signoff-confirm-19"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="signoff-cancel-19"]').exists()).toBe(false)

    await wrapper.get('[data-testid="signoff-edit-9007199254740993"]').trigger('click')
    await flushPromises()
    expect(mocks.getSignoff).toHaveBeenCalledWith('9007199254740993')
    expect(wrapper.find('form').exists()).toBe(true)

    await wrapper.find('input[aria-label="签收单号"]').setValue('QS-EDITED')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.updateSignoff).toHaveBeenCalledWith(expect.objectContaining({
      id: '9007199254740993',
      signoffNo: 'QS-EDITED'
    }))
  })

  it('confirms a pending signoff at most once and retries a failed action explicitly', async () => {
    const pending = { ...signoff(), id: '18', status: 'pending', signoffNo: 'QS-CONFIRM' }
    mocks.route.query = {}
    mocks.getSignoffPage.mockResolvedValueOnce({ list: [pending], total: 1 })
    mocks.confirmSignoff.mockRejectedValueOnce(new Error('confirm unavailable'))
    const wrapper = mountSignoff()
    await flushPromises()

    const confirmButton = wrapper.get('[data-testid="signoff-confirm-18"]')
    const firstClick = confirmButton.trigger('click')
    const secondClick = confirmButton.trigger('click')
    await Promise.all([firstClick, secondClick])
    await flushPromises()

    expect(mocks.confirmSignoff).toHaveBeenCalledTimes(1)
    expect(mocks.confirmSignoff).toHaveBeenCalledWith('18')
    expect(wrapper.get('[data-testid="signoff-action-error"]').text()).toContain('签收确认失败')

    mocks.confirmSignoff.mockResolvedValueOnce(true)
    await wrapper.get('[data-testid="signoff-action-retry"]').trigger('click')
    await flushPromises()
    expect(mocks.confirmSignoff).toHaveBeenCalledTimes(2)
    expect(mocks.confirmSignoff).toHaveBeenLastCalledWith('18')
  })

  it('requires a cancel reason and sends only one confirmed cancel request', async () => {
    const pending = { ...signoff(), id: '18', status: 'pending', signoffNo: 'QS-CANCEL' }
    mocks.route.query = {}
    mocks.getSignoffPage.mockResolvedValueOnce({ list: [pending], total: 1 })
    mocks.showConfirmDialog.mockResolvedValue(true)
    const wrapper = mountSignoff()
    await flushPromises()

    await wrapper.get('[data-testid="signoff-cancel-18"]').trigger('click')
    await wrapper.get('[data-testid="signoff-cancel-reason-18"] input').setValue('客户取消签收')
    const cancelButton = wrapper.get('[data-testid="signoff-cancel-confirm-18"]')
    const firstClick = cancelButton.trigger('click')
    const secondClick = cancelButton.trigger('click')
    await Promise.all([firstClick, secondClick])
    await flushPromises()

    expect(mocks.cancelSignoff).toHaveBeenCalledTimes(1)
    expect(mocks.cancelSignoff).toHaveBeenCalledWith('18', '客户取消签收')
  })

  it('keeps edited values after an update failure and exposes an explicit retry', async () => {
    const pending = { ...signoff(), id: '18', status: 'pending', signoffNo: 'QS-EDIT-FAIL' }
    mocks.route.query = {}
    mocks.getSignoffPage.mockResolvedValueOnce({ list: [pending], total: 1 })
    mocks.getSignoff.mockResolvedValueOnce(pending)
    mocks.updateSignoff.mockRejectedValueOnce(new Error('update unavailable'))
    mocks.updateSignoff.mockResolvedValueOnce(true)
    mocks.showConfirmDialog.mockResolvedValue(true)
    const wrapper = mountSignoff()
    await flushPromises()

    await wrapper.get('[data-testid="signoff-edit-18"]').trigger('click')
    await flushPromises()
    await wrapper.find('input[aria-label="签收单号"]').setValue('QS-EDIT-RETRY')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.updateSignoff).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('客户签收提交失败，请核对后重试')
    expect(wrapper.get('[data-testid="signoff-submit-retry"]')).toBeTruthy()

    await wrapper.get('[data-testid="signoff-submit-retry"]').trigger('click')
    await flushPromises()
    expect(mocks.updateSignoff).toHaveBeenCalledTimes(2)
  })

  it('keeps edit loading failures visible and retries into the pending form', async () => {
    const pending = { ...signoff(), id: '18', status: 'pending', signoffNo: 'QS-EDIT-LOAD' }
    mocks.route.query = {}
    mocks.getSignoffPage.mockResolvedValueOnce({ list: [pending], total: 1 })
    mocks.getSignoff.mockRejectedValueOnce(new Error('detail unavailable'))
    mocks.getSignoff.mockResolvedValueOnce(pending)
    const wrapper = mountSignoff()
    await flushPromises()

    await wrapper.get('[data-testid="signoff-edit-18"]').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('签收详情加载失败，请重试')
    expect(wrapper.find('form').exists()).toBe(false)

    await wrapper.get('[data-testid="signoff-detail-retry"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('form').exists()).toBe(true)
    expect(wrapper.find('input[aria-label="签收单号"]').element).toHaveProperty('value', 'QS-EDIT-LOAD')
  })
})
