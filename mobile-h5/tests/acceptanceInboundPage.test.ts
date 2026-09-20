import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, expectTypeOf, it, vi } from 'vitest'

import AcceptanceInboundPage from '@/views/AcceptanceInboundPage.vue'
import type {
  AcceptanceBatchReq,
  AcceptanceCapacity,
  AcceptanceInboundCapacity,
  AcceptanceRecordQuery,
  ProductInbound,
  ProductInboundItemReq,
  ProductInboundReq
} from '@/api/mobileAcceptance'
import type { LongId } from '@/api/mobileReport'

const mocks = vi.hoisted(() => ({
  confirmInbound: vi.fn(),
  createInbound: vi.fn(),
  getCapacity: vi.fn(),
  getInbound: vi.fn(),
  route: { query: { projectId: '10', projectName: '空压机订单' } },
  router: { back: vi.fn(), replace: vi.fn() },
  showConfirmDialog: vi.fn(),
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn()
}))

vi.mock('@/api/mobileAcceptance', () => ({
  confirmProductInbound: mocks.confirmInbound,
  createProductInbound: mocks.createInbound,
  getAcceptanceInboundCapacity: mocks.getCapacity,
  getProductInbound: mocks.getInbound
}))

vi.mock('vue-router', () => ({
  useRoute: () => mocks.route,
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

const fieldStub = {
  emits: ['update:modelValue'],
  props: ['label', 'modelValue', 'type'],
  methods: {
    emitValue(this: any, event: Event) {
      const value = (event.target as HTMLInputElement).value
      this.$emit('update:modelValue', value)
    }
  },
  template: '<label><span>{{ label }}</span><input :aria-label="label" :type="type || \'text\'" :value="modelValue" @input="emitValue" /></label>'
}

const mountPage = () => mount(AcceptanceInboundPage, {
  global: {
    stubs: {
      VanButton: {
        emits: ['click'], props: ['loading', 'nativeType'],
        template: '<button :type="nativeType || \'button\'" :disabled="loading" @click="$emit(\'click\')"><slot /></button>'
      },
      VanEmpty: { template: '<div />' },
      VanField: fieldStub,
      VanForm: { emits: ['submit'], template: '<form @submit.prevent="$emit(\'submit\')"><slot /></form>' },
      VanLoading: { template: '<div><slot /></div>' },
      VanNavBar: { template: '<nav />' },
      VanTag: { template: '<span><slot /></span>' }
    }
  }
})

describe('AcceptanceInboundPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.route.query = { projectId: '10', projectName: '空压机订单' }
    mocks.getCapacity.mockResolvedValue([
      {
        acceptanceRecordId: 101,
        acceptanceNo: 'YS-2026-001',
        acceptanceType: 'initial',
        acceptanceDate: '2026-07-14',
        status: 'mixed',
        result: 'mixed',
        qualifiedQty: '40',
        inboundQty: '15',
        availableQty: '25'
      }
    ])
    mocks.createInbound.mockResolvedValue(201)
    mocks.confirmInbound.mockResolvedValue(true)
    mocks.getInbound.mockReset().mockResolvedValue({
      id: '201', inboundNo: 'RK-SERVER-001', projectId: '10', projectName: '空压机订单',
      inboundDate: '2026-07-14', status: 'confirmed', confirmUserId: '502',
      confirmUserName: '仓管员', confirmTime: [2026, 8, 31, 10, 11, 12], items: []
    })
    mocks.router.replace.mockReset().mockResolvedValue(undefined)
    mocks.showConfirmDialog.mockResolvedValue(true)
  })

  it('declares every acceptance and inbound Long boundary as LongId', () => {
    expectTypeOf<AcceptanceCapacity['projectId']>().toEqualTypeOf<LongId>()
    expectTypeOf<AcceptanceInboundCapacity['acceptanceRecordId']>().toEqualTypeOf<LongId>()
    expectTypeOf<AcceptanceRecordQuery['projectId']>().toEqualTypeOf<LongId | undefined>()
    expectTypeOf<AcceptanceRecordQuery['processTaskId']>().toEqualTypeOf<LongId | undefined>()
    expectTypeOf<AcceptanceBatchReq['projectId']>().toEqualTypeOf<LongId>()
    expectTypeOf<AcceptanceBatchReq['sourceAcceptanceId']>().toEqualTypeOf<LongId | undefined>()
    expectTypeOf<ProductInboundReq['projectId']>().toEqualTypeOf<LongId>()
    expectTypeOf<ProductInboundItemReq['acceptanceRecordId']>().toEqualTypeOf<LongId>()
    expectTypeOf<ProductInboundItemReq['materialId']>().toEqualTypeOf<LongId>()
    expectTypeOf<ProductInbound['id']>().toEqualTypeOf<LongId>()
  })

  it('shows qualified, inbound and available quantities for each acceptance batch', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.getCapacity).toHaveBeenCalledWith('10')
    expect(wrapper.text()).toContain('YS-2026-001')
    expect(wrapper.text()).toContain('合格数量 40')
    expect(wrapper.text()).toContain('已入库 15')
    expect(wrapper.text()).toContain('可入库 25')
  })

  it('keeps Decimal strings intact in capacity cards', async () => {
    mocks.getCapacity.mockResolvedValueOnce([{
      acceptanceRecordId: '101',
      acceptanceNo: 'YS-DECIMAL',
      acceptanceType: 'initial',
      qualifiedQty: '40.1000',
      inboundQty: '15.1000',
      availableQty: '25.0000'
    }])

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.get('[data-testid="inbound-capacity-summary"]').text()).toContain('25.0000')
  })

  it('keeps high project, acceptance and material IDs exact in the inbound request', async () => {
    const highProjectId = '9007199254740993'
    const highAcceptanceId = '2087123349853548553'
    const highMaterialId = '9007199254740995'
    mocks.route.query = { projectId: highProjectId, projectName: '高位订单' }
    mocks.getCapacity.mockResolvedValue([{
      acceptanceRecordId: highAcceptanceId,
      acceptanceNo: 'YS-HIGH-ID',
      acceptanceType: 'initial',
      qualifiedQty: '40',
      inboundQty: '15',
      availableQty: '25'
    }])

    const wrapper = mountPage()
    await flushPromises()

    expect(mocks.getCapacity).toHaveBeenCalledWith(highProjectId)
    await wrapper.find('input[aria-label="入库单号"]').setValue('RK-HIGH-ID')
    await wrapper.find('input[aria-label="物料 ID"]').setValue(highMaterialId)
    await wrapper.find('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.find('input[aria-label="入库数量"]').setValue('20')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createInbound).toHaveBeenCalledWith(expect.objectContaining({
      projectId: highProjectId,
      items: [expect.objectContaining({
        acceptanceRecordId: highAcceptanceId,
        materialId: highMaterialId
      })]
    }))
  })

  it('presents inbound capacity and the irreversible action as a clear workspace', async () => {
    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.get('main[data-motion="page-enter"]')).toBeTruthy()
    expect(wrapper.get('[data-testid="inbound-hero"]').text()).toContain('Acceptance inbound')
    expect(wrapper.get('[data-testid="inbound-capacity-summary"]').text()).toContain('可入库 25')
    expect(wrapper.get('[data-testid="inbound-consequence"]').text()).toContain('提交后将立即确认入库')
    expect(wrapper.get('.submit-button').classes()).toContain('touch-target')
  })

  it('keeps capacity failures visible and retries the capacity request', async () => {
    mocks.getCapacity
      .mockRejectedValueOnce(new Error('入库容量服务暂不可用'))
      .mockResolvedValueOnce([{
        acceptanceRecordId: 101,
        acceptanceNo: 'YS-2026-001',
        acceptanceType: 'initial',
        acceptanceDate: '2026-07-14',
        status: 'mixed',
        result: 'mixed',
        qualifiedQty: '40',
        inboundQty: '15',
        availableQty: '25'
      }])

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.get('[data-testid="inbound-capacity-error"]').text()).toContain('入库批次加载失败，请重试')
    const retry = wrapper.get('button[aria-label="重试读取入库批次"]')
    await retry.trigger('click')
    await flushPromises()

    expect(mocks.getCapacity).toHaveBeenCalledTimes(2)
    expect(wrapper.find('[data-testid="inbound-capacity-error"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="inbound-capacity-summary"]')).toBeTruthy()
  })

  it('gives the empty capacity state a visible page-level status', async () => {
    mocks.getCapacity.mockResolvedValue([])

    const wrapper = mountPage()
    await flushPromises()

    expect(wrapper.get('[data-testid="inbound-empty-state"]').text()).toContain('暂无可入库的验收批次')
  })

  it('blocks quantities above the selected acceptance remaining capacity', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('input[aria-label="入库数量"]').setValue('26')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.showFailToast).toHaveBeenCalledWith('入库数量不能超过该验收批次可入库数量')
    expect(mocks.createInbound).not.toHaveBeenCalled()
    expect(mocks.confirmInbound).not.toHaveBeenCalled()
  })

  it('confirms the consequence then creates and confirms an acceptance-backed inbound', async () => {
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('input[aria-label="入库单号"]').setValue('RK-2026-001')
    await wrapper.find('input[aria-label="入库日期"]').setValue('2026-07-14')
    await wrapper.find('input[aria-label="物料 ID"]').setValue('501')
    await wrapper.find('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.find('input[aria-label="入库数量"]').setValue('20')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      message: expect.stringContaining('确认后将增加库存')
    }))
    expect(mocks.createInbound).toHaveBeenCalledWith({
      inboundNo: 'RK-2026-001',
      projectId: '10',
      inboundDate: '2026-07-14',
      deliveryUnit: '',
      warehouseCode: '',
      warehouseName: '',
      remark: '',
      items: [
        {
          acceptanceRecordId: '101',
          materialId: '501',
          productName: '成品轴',
          specModel: '',
          unit: '',
          qty: '20'
        }
      ]
    })
    expect(mocks.confirmInbound).toHaveBeenCalledWith('201')
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('成品已确认入库')
    expect(mocks.getInbound).toHaveBeenCalledWith('201')
    expect(mocks.router.replace).not.toHaveBeenCalled()
    expect(wrapper.find('form').exists()).toBe(false)
    const summary = wrapper.get('[data-testid="inbound-confirmation-summary"]')
    for (const value of ['RK-SERVER-001', '已确认', '确认入库', '仓管员', '2026-08-31 10:11:12', '未提供确认意见']) {
      expect(summary.text()).toContain(value)
    }
    expect(summary.text()).not.toMatch(/RK-2026-001|502/)
    await wrapper.get('[data-testid="inbound-return-home"]').trigger('click')
    await flushPromises()
    expect(mocks.router.replace).toHaveBeenCalledWith('/home')
  })

  it('does not create or confirm an inbound when confirmation is cancelled', async () => {
    const wrapper = mountPage()
    await flushPromises()
    await wrapper.find('input[aria-label="入库单号"]').setValue('RK-2026-001')
    await wrapper.find('input[aria-label="入库日期"]').setValue('2026-07-14')
    await wrapper.find('input[aria-label="物料 ID"]').setValue('501')
    await wrapper.find('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.find('input[aria-label="入库数量"]').setValue('20')
    mocks.showConfirmDialog.mockRejectedValueOnce('cancel')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createInbound).not.toHaveBeenCalled()
    expect(mocks.confirmInbound).not.toHaveBeenCalled()
    expect(mocks.router.replace).not.toHaveBeenCalled()
  })

  it('allows only one confirmed inbound submission while the request is pending', async () => {
    let resolveCreate!: (value: number) => void
    mocks.createInbound.mockReturnValueOnce(new Promise<number>((resolve) => {
      resolveCreate = resolve
    }))
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('input[aria-label="入库单号"]').setValue('RK-2026-SINGLE')
    await wrapper.find('input[aria-label="物料 ID"]').setValue('501')
    await wrapper.find('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.find('input[aria-label="入库数量"]').setValue('20')
    const firstSubmit = wrapper.find('form').trigger('submit')
    const secondSubmit = wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createInbound).toHaveBeenCalledTimes(1)
    expect(wrapper.get('.submit-button').attributes('disabled')).toBeDefined()

    resolveCreate(201)
    await Promise.all([firstSubmit, secondSubmit])
    await flushPromises()
  })

  it('keeps inbound input visible after a failed submission and retries explicitly', async () => {
    mocks.createInbound.mockRejectedValueOnce(new Error('入库保存失败')).mockResolvedValueOnce(201)
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('input[aria-label="入库单号"]').setValue('RK-2026-RETRY')
    await wrapper.find('input[aria-label="物料 ID"]').setValue('501')
    await wrapper.find('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.find('input[aria-label="入库数量"]').setValue('20')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="inbound-submit-error"]').text()).toContain('入库保存失败')
    expect((wrapper.find('input[aria-label="入库单号"]').element as HTMLInputElement).value).toBe('RK-2026-RETRY')

    await wrapper.get('[data-testid="inbound-submit-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.createInbound).toHaveBeenCalledTimes(2)
    expect(wrapper.find('[data-testid="inbound-submit-error"]').exists()).toBe(false)
  })

  it('retries only confirmation after creation succeeds but confirmation fails', async () => {
    mocks.confirmInbound.mockRejectedValueOnce(new Error('入库确认失败')).mockResolvedValueOnce(true)
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('input[aria-label="入库单号"]').setValue('RK-2026-CONFIRM-RETRY')
    await wrapper.find('input[aria-label="物料 ID"]').setValue('501')
    await wrapper.find('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.find('input[aria-label="入库数量"]').setValue('20')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="inbound-submit-error"]').text()).toContain('入库确认失败')
    await wrapper.get('[data-testid="inbound-submit-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.createInbound).toHaveBeenCalledTimes(1)
    expect(mocks.confirmInbound).toHaveBeenCalledTimes(2)
    expect(mocks.confirmInbound).toHaveBeenNthCalledWith(2, '201')
    expect(mocks.getInbound).toHaveBeenCalledWith('201')
    expect(wrapper.find('form').exists()).toBe(false)
    expect(mocks.router.replace).not.toHaveBeenCalled()
  })

  it('does not create a second inbound when the form is submitted after confirmation failure', async () => {
    mocks.confirmInbound.mockRejectedValueOnce(new Error('入库确认失败')).mockResolvedValueOnce(true)
    const wrapper = mountPage()
    await flushPromises()

    await wrapper.find('input[aria-label="入库单号"]').setValue('RK-2026-CONFIRM-FORM-RETRY')
    await wrapper.find('input[aria-label="物料 ID"]').setValue('501')
    await wrapper.find('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.find('input[aria-label="入库数量"]').setValue('20')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="inbound-submit-error"]').text()).toContain('入库确认失败')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createInbound).toHaveBeenCalledTimes(1)
    expect(mocks.confirmInbound).toHaveBeenCalledTimes(2)
    expect(mocks.getInbound).toHaveBeenCalledWith('201')
    expect(wrapper.find('form').exists()).toBe(false)
    expect(mocks.router.replace).not.toHaveBeenCalled()
  })

  it('retries only the read when the confirmation succeeded but the summary request failed', async () => {
    mocks.getInbound.mockRejectedValueOnce(new Error('无权读取入库单'))
    const wrapper = mountPage()
    await flushPromises()
    await wrapper.get('input[aria-label="入库单号"]').setValue('RK-READ-RETRY')
    await wrapper.get('input[aria-label="物料 ID"]').setValue('501')
    await wrapper.get('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.get('input[aria-label="入库数量"]').setValue('20')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="inbound-confirmation-error"]').text()).toContain('入库已确认，记录加载失败')
    expect(wrapper.get('[data-testid="inbound-confirmation-error"]').text()).toContain('无权读取入库单')
    expect(wrapper.find('[data-testid="inbound-submit-error"]').exists()).toBe(false)
    expect(wrapper.find('form').exists()).toBe(false)
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('成品已确认入库')
    await wrapper.get('[data-testid="inbound-confirmation-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.getInbound).toHaveBeenCalledTimes(2)
    expect(mocks.getInbound).toHaveBeenNthCalledWith(2, '201')
    expect(mocks.createInbound).toHaveBeenCalledTimes(1)
    expect(mocks.confirmInbound).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[data-testid="inbound-confirmation-summary"]').text()).toContain('RK-SERVER-001')
    expect(wrapper.find('[data-testid="inbound-confirmation-error"]').exists()).toBe(false)
    expect(mocks.router.replace).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('shows the actual returned state and missing facts without substituting the form remark', async () => {
    mocks.getInbound.mockResolvedValueOnce({
      id: '201', inboundNo: 'RK-HISTORY', projectId: '10', inboundDate: '2026-07-14',
      status: 'reversed', remark: '登记备注不能冒充确认意见', items: []
    })
    const wrapper = mountPage()
    await flushPromises()
    await wrapper.get('input[aria-label="入库单号"]').setValue('RK-HISTORY')
    await wrapper.get('input[aria-label="物料 ID"]').setValue('501')
    await wrapper.get('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.get('input[aria-label="入库数量"]').setValue('20')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    const summary = wrapper.get('[data-testid="inbound-confirmation-summary"]')
    const facts = Object.fromEntries(summary.findAll('dl > div').map(fact => [fact.get('dt').text(), fact.get('dd').text()]))
    expect(facts['单据状态']).toBe('已冲销')
    expect(facts['确认人']).toBe('未记录')
    expect(facts['确认时间']).toBe('未记录')
    expect(facts['确认意见']).toBe('未提供确认意见')
    expect(summary.text()).not.toContain('登记备注不能冒充确认意见')
    wrapper.unmount()
  })

  it.each([null, { id: '202', inboundNo: '其他入库单', status: 'confirmed' }])('does not display an absent or mismatched confirmation record', async (record) => {
    mocks.getInbound.mockResolvedValueOnce(record)
    const wrapper = mountPage()
    await flushPromises()
    await wrapper.get('input[aria-label="入库单号"]').setValue('RK-READ-ONLY')
    await wrapper.get('input[aria-label="物料 ID"]').setValue('501')
    await wrapper.get('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.get('input[aria-label="入库数量"]').setValue('20')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="inbound-confirmation-error"]').text()).toContain('未返回本次入库记录')
    expect(wrapper.find('[data-testid="inbound-confirmation-summary"]').exists()).toBe(false)
    expect(wrapper.find('form').exists()).toBe(false)
    await wrapper.get('[data-testid="inbound-return-home"]').trigger('click')
    await flushPromises()
    expect(mocks.router.replace).toHaveBeenCalledWith('/home')
    expect(mocks.getInbound).toHaveBeenCalledTimes(1)
    expect(mocks.createInbound).toHaveBeenCalledTimes(1)
    expect(mocks.confirmInbound).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('keeps successful confirmation separate from a failed return-home navigation', async () => {
    mocks.router.replace.mockRejectedValueOnce(new Error('导航失败'))
    const wrapper = mountPage()
    await flushPromises()
    await wrapper.get('input[aria-label="入库单号"]').setValue('RK-NAV-RETRY')
    await wrapper.get('input[aria-label="物料 ID"]').setValue('501')
    await wrapper.get('input[aria-label="成品名称"]').setValue('成品轴')
    await wrapper.get('input[aria-label="入库数量"]').setValue('20')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    await wrapper.get('[data-testid="inbound-return-home"]').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('入库已确认，返回首页失败，请重试')
    expect(wrapper.find('form').exists()).toBe(false)
    await wrapper.get('[data-testid="inbound-return-home"]').trigger('click')
    await flushPromises()
    expect(mocks.router.replace).toHaveBeenCalledTimes(2)
    expect(mocks.router.replace).toHaveBeenLastCalledWith('/home')
    expect(mocks.getInbound).toHaveBeenCalledTimes(1)
    expect(mocks.createInbound).toHaveBeenCalledTimes(1)
    expect(mocks.confirmInbound).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })
})
