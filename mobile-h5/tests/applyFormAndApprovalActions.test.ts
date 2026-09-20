import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import ApprovalDetailPage from '@/views/ApprovalDetailPage.vue'
import CostApplyFormPage from '@/views/CostApplyFormPage.vue'
import MaterialApplyFormPage from '@/views/MaterialApplyFormPage.vue'
import { clearPermissions, storePermissions } from '@/utils/permissions'

const mocks = vi.hoisted(() => ({
  approveApprovalTask: vi.fn(),
  createCostApply: vi.fn(),
  createMaterialRequisition: vi.fn(),
  getApprovalTaskDetail: vi.fn(),
  rejectApprovalTask: vi.fn(),
  route: {
    query: {} as Record<string, string | undefined>
  },
  router: {
    back: vi.fn(),
    replace: vi.fn()
  },
  showConfirmDialog: vi.fn(),
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn()
}))

vi.mock('@/api/mobileApply', () => ({
  approveApprovalTask: mocks.approveApprovalTask,
  createCostApply: mocks.createCostApply,
  createMaterialRequisition: mocks.createMaterialRequisition,
  getApprovalTaskDetail: mocks.getApprovalTaskDetail,
  rejectApprovalTask: mocks.rejectApprovalTask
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

const buttonStub = {
  emits: ['click'],
  props: ['block', 'icon', 'loading', 'nativeType', 'size'],
  template: '<button :type="nativeType || \'button\'" :disabled="loading" @click="$emit(\'click\', $event)"><slot /></button>'
}

const fieldStub = {
  emits: ['update:modelValue'],
  props: ['label', 'modelValue', 'type', 'errorMessage'],
  methods: {
    emitValue(this: any, event: Event) {
      const value = (event.target as HTMLInputElement | HTMLTextAreaElement).value
      this.$emit('update:modelValue', this.type === 'number' ? Number(value) : value)
    }
  },
  template: `
    <label>
      <span>{{ label }}</span>
      <textarea
        v-if="type === 'textarea'"
        :aria-label="label"
        :value="modelValue"
        @input="emitValue"
      />
      <input
        v-else
        :aria-label="label"
        :type="type || 'text'"
        :value="modelValue"
        @input="emitValue"
      />
      <span v-if="errorMessage" :data-test="'field-error-' + label" role="alert">{{ errorMessage }}</span>
    </label>
  `
}

const formStubs = {
  VanButton: buttonStub,
  VanField: fieldStub,
  VanForm: {
    emits: ['submit'],
    template: '<form @submit.prevent="$emit(\'submit\')"><slot /></form>'
  },
  VanNavBar: { template: '<nav />' }
}

const approvalStubs = {
  VanButton: buttonStub,
  VanCollapse: { template: '<div><slot /></div>' },
  VanCollapseItem: { template: '<div><slot /></div>' },
  VanEmpty: { template: '<div />' },
  VanField: fieldStub,
  VanLoading: { template: '<div><slot /></div>' },
  VanNavBar: { template: '<nav />' },
  VanTag: { template: '<span><slot /></span>' }
}

const approvalDetail = () => ({
  application: {
    applicationType: 'cost_apply',
    applicationId: 101,
    applicationNo: 'FY-2026-001',
    projectId: 20,
    processInstanceId: 'process-1',
    approvalStatus: 'processing',
    amount: 1200
  },
  historyTasks: [],
  versionChain: []
})

const mountCostForm = () =>
  mount(CostApplyFormPage, {
    global: {
      stubs: formStubs
    }
  })

const fillValidCostForm = async (wrapper: any, amount = '1200', occurDate = '2026-07-06') => {
  const inputs = wrapper.findAll('input')
  await inputs[0].setValue('FY-2026-001')
  await inputs[1].setValue('20')
  await inputs[2].setValue('transport')
  await inputs[3].setValue(amount)
  await inputs[4].setValue(occurDate)
}

const fillCostFormWithExactValues = async (
  wrapper: any,
  projectId: string,
  amount: string
) => {
  const inputs = wrapper.findAll('input')
  await inputs[0].setValue('FY-2026-EXACT')
  await inputs[1].setValue(projectId)
  await inputs[2].setValue('transport')
  await inputs[3].setValue(amount)
  await inputs[4].setValue('2026-07-06')
}

const mountMaterialForm = () =>
  mount(MaterialApplyFormPage, {
    global: {
      stubs: formStubs
    }
  })

const mountApprovalDetail = () =>
  mount(ApprovalDetailPage, {
    global: {
      stubs: approvalStubs
    }
  })

describe('apply forms and approval actions', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    storePermissions(['project:cost-apply:create', 'project:material-requisition:create'])
    mocks.route.query = {
      processInstanceId: 'process-1',
      taskId: 'task-1'
    }
    mocks.router.replace.mockResolvedValue(undefined)
    mocks.showConfirmDialog.mockResolvedValue(undefined)
    mocks.createCostApply.mockResolvedValue(101)
    mocks.createMaterialRequisition.mockResolvedValue(201)
    mocks.getApprovalTaskDetail.mockResolvedValue(approvalDetail())
    mocks.approveApprovalTask.mockResolvedValue(true)
    mocks.rejectApprovalTask.mockResolvedValue(true)
  })

  it('blocks cost apply submit when required fields are missing', async () => {
    const wrapper = mountCostForm()

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="field-error-单据号"]').text()).toContain('单据号')
    expect(wrapper.get('[data-test="field-error-项目 ID"]').text()).toContain('项目')
    expect(wrapper.get('[data-test="field-error-费用类型"]').text()).toContain('费用类型')
    expect(wrapper.get('[data-test="field-error-金额"]').text()).toContain('金额')
    expect(wrapper.get('[data-test="field-error-发生日期"]').text()).toContain('发生日期')
    expect(mocks.showFailToast).not.toHaveBeenCalled()
  })

  it('requires a positive integer project id and clears its field error after correction', async () => {
    const wrapper = mountCostForm()
    const inputs = wrapper.findAll('input')

    await inputs[0].setValue('FY-2026-001')
    await inputs[1].setValue('-2')
    await inputs[2].setValue('transport')
    await inputs[3].setValue('1200')
    await inputs[4].setValue('2026-07-06')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="field-error-项目 ID"]').text()).toContain('大于 0 的整数')

    await inputs[1].setValue('20')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[data-test="field-error-项目 ID"]').exists()).toBe(false)
    expect(mocks.createCostApply).toHaveBeenCalledTimes(1)
  })

  it.each(['0', '20.5'])('rejects non-positive or non-integer project id %s without requesting', async (projectId) => {
    const wrapper = mountCostForm()
    const inputs = wrapper.findAll('input')
    await inputs[0].setValue('FY-2026-001')
    await inputs[1].setValue(projectId)
    await inputs[2].setValue('transport')
    await inputs[3].setValue('1200')
    await inputs[4].setValue('2026-07-06')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="field-error-项目 ID"]').text()).toContain('大于 0 的整数')
  })

  it('submits cost apply without applicant identity fields and returns to applies list', async () => {
    const wrapper = mountCostForm()
    const inputs = wrapper.findAll('input')

    await inputs[0].setValue(' FY-2026-001 ')
    await inputs[1].setValue('20')
    await inputs[2].setValue(' transport ')
    await inputs[3].setValue('1200')
    await inputs[4].setValue('2026-07-06')
    await wrapper.find('textarea').setValue('Taxi and meals')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).toHaveBeenCalledTimes(1)
    const payload = mocks.createCostApply.mock.calls[0][0]
    expect(payload).toEqual({
      applyNo: 'FY-2026-001',
      projectId: '20',
      costType: 'transport',
      amount: '1200',
      occurDate: '2026-07-06',
      description: 'Taxi and meals'
    })
    expect(payload).not.toHaveProperty('applicantUserId')
    expect(payload).not.toHaveProperty('applicantDeptId')
    expect(mocks.router.replace).toHaveBeenCalledWith('/applies')
  })

  it('sends custom data entered on the cost form without client identity fields', async () => {
    const wrapper = mountCostForm()
    const inputs = wrapper.findAll('input')

    await fillValidCostForm(wrapper)
    await wrapper.get('[data-test="custom-data-add"]').trigger('click')
    await wrapper.get('[data-test="custom-data-key-1"]').setValue('ticketType')
    await wrapper.get('[data-test="custom-data-value-1"]').setValue('meal')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).toHaveBeenCalledWith(expect.objectContaining({
      customData: { ticketType: 'meal' }
    }))
    expect(mocks.createCostApply.mock.calls[0][0]).not.toHaveProperty('applicantUserId')
    expect(inputs[1].element).toHaveProperty('value', '20')
  })

  it('does not render or submit the cost form without create permission', async () => {
    clearPermissions()
    const wrapper = mountCostForm()

    expect(wrapper.find('form').exists()).toBe(false)
    expect(wrapper.text()).toContain('暂无费用申请创建权限')
    await flushPromises()

    expect(mocks.createCostApply).not.toHaveBeenCalled()
  })

  it('requires an occurrence date and keeps the date field empty initially', async () => {
    const wrapper = mountCostForm()
    expect(wrapper.findAll('input')[4].element).toHaveProperty('value', '')

    await fillValidCostForm(wrapper, '1200', '')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="field-error-发生日期"]').text()).toContain('发生日期')
  })

  it.each(['NaN', 'Infinity', '0', '-1'])('rejects non-positive or non-finite amount %s without requesting', async (amount) => {
    const wrapper = mountCostForm()
    await fillValidCostForm(wrapper, amount)
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="field-error-金额"]').text()).toContain('金额')
  })

  it('submits high project IDs and decimal amounts without numeric conversion', async () => {
    const wrapper = mountCostForm()
    await fillCostFormWithExactValues(wrapper, '0009007199254740993', '0.10')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).toHaveBeenCalledWith(expect.objectContaining({
      projectId: '9007199254740993',
      amount: '0.10'
    }))
  })

  it.each(['0', '-1', '20.5', '1e3', '9223372036854775808'])('rejects invalid project ID %s without requesting', async (projectId) => {
    const wrapper = mountCostForm()
    await fillCostFormWithExactValues(wrapper, projectId, '1.20')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="field-error-项目 ID"]').text()).toContain('项目 ID')
  })

  it.each(['0', '-1', '.10', '1.', '1.001', '1e2', '10000000000000000.00'])('rejects invalid exact amount %s without requesting', async (amount) => {
    const wrapper = mountCostForm()
    await fillCostFormWithExactValues(wrapper, '20', amount)

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="field-error-金额"]').text()).toContain('金额')
  })

  it('sends only one request on a fast double submit', async () => {
    let resolveCreate!: (value: number) => void
    mocks.createCostApply.mockReturnValue(new Promise<number>((resolve) => {
      resolveCreate = resolve
    }))
    const wrapper = mountCostForm()
    await fillValidCostForm(wrapper)

    await wrapper.find('form').trigger('submit')
    await flushPromises()
    await wrapper.find('form').trigger('submit')

    expect(mocks.createCostApply).toHaveBeenCalledTimes(1)
    resolveCreate(101)
    await flushPromises()
  })

  it('does not submit twice when the first fast click already received a business failure', async () => {
    mocks.createCostApply.mockRejectedValueOnce(new Error('项目不存在'))
    const wrapper = mountCostForm()
    await fillValidCostForm(wrapper)

    await wrapper.find('form').trigger('submit')
    await flushPromises()
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createCostApply).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[role="alert"]').text()).toContain('项目不存在')

    await wrapper.get('[data-test="submit-retry"]').trigger('click')
    await flushPromises()
    expect(mocks.createCostApply).toHaveBeenCalledTimes(2)
  })

  it('keeps values and shows a persistent server message after save failure', async () => {
    mocks.createCostApply.mockRejectedValueOnce(new Error('服务端 msg'))
    const wrapper = mountCostForm()
    await fillValidCostForm(wrapper)
    await wrapper.find('textarea').setValue('Taxi and meals')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toContain('服务端 msg')
    expect(wrapper.findAll('input')[0].element).toHaveProperty('value', 'FY-2026-001')
    expect(wrapper.findAll('input')[3].element).toHaveProperty('value', '1200')
    expect(wrapper.find('textarea').element).toHaveProperty('value', 'Taxi and meals')
    expect(mocks.showFailToast).not.toHaveBeenCalled()

    mocks.createCostApply.mockResolvedValueOnce(101)
    await wrapper.get('[data-test="submit-retry"]').trigger('click')
    await flushPromises()
    expect(mocks.createCostApply).toHaveBeenCalledTimes(2)
  })

  it('blocks material requisition submit when the line item is invalid', async () => {
    const wrapper = mountMaterialForm()
    const inputs = wrapper.findAll('input')

    await inputs[0].setValue('LL-2026-001')
    await inputs[1].setValue('20')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createMaterialRequisition).not.toHaveBeenCalled()
    expect(mocks.showFailToast).toHaveBeenCalledTimes(1)
  })

  it('submits material requisition with multiple items and without applicant identity fields', async () => {
    const wrapper = mountMaterialForm()

    await wrapper.findAll('button')[0].trigger('click')
    const inputs = wrapper.findAll('input')

    await inputs[0].setValue('LL-2026-001')
    await inputs[1].setValue('20')
    await wrapper.find('textarea').setValue('Maintenance')
    await inputs[2].setValue('501')
    await inputs[3].setValue('3')
    await inputs[4].setValue('12.5')
    await inputs[5].setValue('Pipe')
    await inputs[6].setValue('502')
    await inputs[7].setValue('4')
    await inputs[8].setValue('7.5')
    await inputs[9].setValue('Bolt')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createMaterialRequisition).toHaveBeenCalledTimes(1)
    const payload = mocks.createMaterialRequisition.mock.calls[0][0]
    expect(payload).toEqual({
      requisitionNo: 'LL-2026-001',
      projectId: '20',
      reason: 'Maintenance',
      items: [
        {
          materialId: '501',
          qty: '3',
          unitPrice: '12.5',
          remark: 'Pipe'
        },
        {
          materialId: '502',
          qty: '4',
          unitPrice: '7.5',
          remark: 'Bolt'
        }
      ]
    })
    expect(payload).not.toHaveProperty('applicantUserId')
    expect(payload).not.toHaveProperty('applicantDeptId')
    expect(payload.items).toHaveLength(2)
    expect(mocks.router.replace).toHaveBeenCalledWith('/applies')
  })

  it('keeps material IDs and decimal values exact and displays the calculated amount', async () => {
    const wrapper = mountMaterialForm()
    const inputs = wrapper.findAll('input')

    await inputs[0].setValue('LL-2026-EXACT')
    await inputs[1].setValue('0009007199254740993')
    await inputs[2].setValue('9007199254740993')
    await inputs[3].setValue('2.0000')
    await inputs[4].setValue('0.10')
    await wrapper.get('[data-test="custom-data-add"]').trigger('click')
    await wrapper.get('[data-test="custom-data-key-1"]').setValue('warehouse')
    await wrapper.get('[data-test="custom-data-value-1"]').setValue('A-01')

    expect(wrapper.get('[data-test="item-amount-0"]').text()).toContain('0.20')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createMaterialRequisition).toHaveBeenCalledWith({
      requisitionNo: 'LL-2026-EXACT',
      projectId: '9007199254740993',
      reason: '',
      customData: { warehouse: 'A-01' },
      items: [{ materialId: '9007199254740993', qty: '2.0000', unitPrice: '0.10', remark: '' }]
    })
    expect(mocks.createMaterialRequisition.mock.calls[0][0].items[0]).not.toHaveProperty('amount')
  })

  it.each(['0', '-1', '20.5', '1e3', '9223372036854775808'])('rejects invalid material project ID %s without requesting', async (projectId) => {
    const wrapper = mountMaterialForm()
    const inputs = wrapper.findAll('input')
    await inputs[0].setValue('LL-2026-INVALID')
    await inputs[1].setValue(projectId)
    await inputs[2].setValue('501')
    await inputs[3].setValue('1')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createMaterialRequisition).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="field-error-项目 ID"]').text()).toContain('项目')
  })

  it.each(['0', '-1', '1.23456', '1e3'])('rejects invalid material quantity %s without requesting', async (quantity) => {
    const wrapper = mountMaterialForm()
    const inputs = wrapper.findAll('input')
    await inputs[0].setValue('LL-2026-INVALID-QTY')
    await inputs[1].setValue('20')
    await inputs[2].setValue('501')
    await inputs[3].setValue(quantity)
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createMaterialRequisition).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="field-error-数量"]').text()).toContain('数量')
  })

  it.each(['-1', '1.001', '1e2'])('rejects invalid material unit price %s without requesting', async (unitPrice) => {
    const wrapper = mountMaterialForm()
    const inputs = wrapper.findAll('input')
    await inputs[0].setValue('LL-2026-INVALID-PRICE')
    await inputs[1].setValue('20')
    await inputs[2].setValue('501')
    await inputs[3].setValue('1')
    await inputs[4].setValue(unitPrice)
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.createMaterialRequisition).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="field-error-单价"]').text()).toContain('单价')
  })

  it('keeps material form values and exposes a retry after a failed save', async () => {
    mocks.createMaterialRequisition.mockRejectedValueOnce(new Error('项目不存在'))
    const wrapper = mountMaterialForm()
    const inputs = wrapper.findAll('input')
    await inputs[0].setValue('LL-2026-RETRY')
    await inputs[1].setValue('20')
    await inputs[2].setValue('501')
    await inputs[3].setValue('2')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toContain('项目不存在')
    expect(wrapper.findAll('input')[0].element).toHaveProperty('value', 'LL-2026-RETRY')
    expect(wrapper.find('[data-test="submit-retry"]').exists()).toBe(true)
    expect(mocks.createMaterialRequisition).toHaveBeenCalledTimes(1)

    mocks.createMaterialRequisition.mockResolvedValueOnce(201)
    await wrapper.get('[data-test="submit-retry"]').trigger('click')
    await flushPromises()
    expect(mocks.createMaterialRequisition).toHaveBeenCalledTimes(2)
  })

  it('does not render or submit the material form without create permission', async () => {
    clearPermissions()
    const wrapper = mountMaterialForm()

    expect(wrapper.find('form').exists()).toBe(false)
    expect(wrapper.text()).toContain('暂无领料申请创建权限')
    expect(mocks.createMaterialRequisition).not.toHaveBeenCalled()
  })

  it('approves the current approval task from the detail page', async () => {
    const wrapper = mountApprovalDetail()
    await flushPromises()

    await wrapper.findAll('button')[1].trigger('click')
    await flushPromises()

    expect(mocks.approveApprovalTask).toHaveBeenCalledWith(
      expect.objectContaining({
        id: 'task-1'
      })
    )
    expect(mocks.rejectApprovalTask).not.toHaveBeenCalled()
    expect(mocks.router.replace).toHaveBeenCalledWith('/approval/tasks')
  })

  it('requires a reject reason before rejecting the current approval task', async () => {
    const wrapper = mountApprovalDetail()
    await flushPromises()

    await wrapper.findAll('button')[0].trigger('click')
    await flushPromises()

    expect(mocks.showFailToast).toHaveBeenCalledTimes(1)
    expect(mocks.rejectApprovalTask).not.toHaveBeenCalled()
    expect(mocks.router.replace).not.toHaveBeenCalled()

    await wrapper.find('textarea').setValue('Need changes')
    await wrapper.findAll('button')[0].trigger('click')
    await flushPromises()

    expect(mocks.rejectApprovalTask).toHaveBeenCalledWith({
      id: 'task-1',
      reason: 'Need changes'
    })
    expect(mocks.router.replace).toHaveBeenCalledWith('/approval/tasks')
  })
})
