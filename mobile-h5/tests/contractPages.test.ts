import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, expectTypeOf, it, vi } from 'vitest'

import ContractDetailPage from '@/views/ContractDetailPage.vue'
import ContractListPage from '@/views/ContractListPage.vue'
import type { Contract, ContractLongId } from '@/api/mobileContract'

const mocks = vi.hoisted(() => ({
  create: vi.fn(),
  get: vi.fn(),
  getPage: vi.fn(),
  uploadAttachment: vi.fn(),
  route: { query: {} as Record<string, string> },
  router: { back: vi.fn(), push: vi.fn(), replace: vi.fn() },
  showConfirmDialog: vi.fn(),
  showFailToast: vi.fn(),
  showSuccessToast: vi.fn(),
  transfer: vi.fn(),
  unbind: vi.fn(),
  voidContract: vi.fn(),
  update: vi.fn(),
  bind: vi.fn()
}))

vi.mock('@/api/mobileContract', () => ({
  createContract: mocks.create,
  getContract: mocks.get,
  getContractPage: mocks.getPage,
  uploadContractAttachment: mocks.uploadAttachment,
  updateContract: mocks.update,
  bindOrderToContract: mocks.bind,
  transferOrderContract: mocks.transfer,
  unbindOrderFromContract: mocks.unbind,
  voidContract: mocks.voidContract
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
      this.$emit('update:modelValue', this.type === 'number' ? Number(value) : value)
    }
  },
  template: '<label><span>{{ label }}</span><input :aria-label="label" :type="type || \'text\'" :value="modelValue" @input="emitValue" /></label>'
}

const contractListStub = {
  name: 'VanList',
  emits: ['load', 'update:loading'],
  props: ['finished', 'loading'],
  methods: {
    triggerLoad(this: any) {
      this.$emit('update:loading', true)
      this.$emit('load')
    }
  },
  template: '<div data-test="contract-list"><button data-test="list-load" type="button" @click="triggerLoad">load</button><slot /></div>'
}

const commonStubs = {
  VanButton: {
    emits: ['click'], props: ['loading', 'nativeType'],
    template: '<button :type="nativeType || \'button\'" :disabled="loading" @click="$emit(\'click\')"><slot /></button>'
  },
  VanEmpty: { template: '<div />' },
  VanField: fieldStub,
  VanForm: { emits: ['submit'], template: '<form @submit.prevent="$emit(\'submit\')"><slot /></form>' },
  VanList: contractListStub,
  VanLoading: { template: '<div><slot /></div>' },
  VanNavBar: { template: '<nav />' },
  VanTag: { template: '<span><slot /></span>' },
  VanUploader: { template: '<div />' }
}

const selectFile = async (wrapper: ReturnType<typeof mount>, file: File) => {
  const input = wrapper.find('[data-test="contract-attachment-input"]')
  expect(input.exists()).toBe(true)
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
}

describe('contract pages', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.get.mockReset()
    mocks.getPage.mockReset()
    mocks.route.query = {}
    mocks.getPage.mockResolvedValue({
      list: [
        {
          id: 31,
          contractNo: 'HT-2026-001',
          attachmentUrls: ['contract.pdf'],
          status: 'active',
          remark: '框架合同',
          projectIds: [10, 11],
          createTime: '2026-07-14T08:00:00',
          updateTime: '2026-07-14T08:00:00'
        }
      ],
      total: 1
    })
    mocks.get.mockResolvedValue({
      id: 31,
      contractNo: 'HT-2026-001',
      attachmentUrls: ['contract.pdf'],
      status: 'active',
      remark: '框架合同',
      projectIds: [10, 11],
      createTime: '2026-07-14T08:00:00',
      updateTime: '2026-07-14T08:00:00'
    })
    mocks.create.mockResolvedValue(31)
    mocks.uploadAttachment.mockResolvedValue('https://files.example/contracts/contract.pdf')
    mocks.unbind.mockResolvedValue(true)
    mocks.transfer.mockResolvedValue(true)
    mocks.voidContract.mockResolvedValue(true)
    mocks.update.mockResolvedValue(true)
    mocks.bind.mockResolvedValue(true)
    mocks.showConfirmDialog.mockResolvedValue(true)
  })

  it('requires a manual contract number and allows attachments to remain empty', async () => {
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()

    expect(wrapper.text()).toContain('HT-2026-001')
    expect(wrapper.text()).toContain('关联订单 2')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(mocks.showFailToast).toHaveBeenCalledWith('请输入合同编号')
    expect(mocks.create).not.toHaveBeenCalled()

    await wrapper.find('input[aria-label="合同编号"]').setValue('HT-2026-002')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.create).toHaveBeenCalledWith({
      contractNo: 'HT-2026-002',
      attachmentUrls: [],
      remark: ''
    })
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('合同已创建')
  })

  it('presents the contract registry as a structured workspace', async () => {
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()

    expect(wrapper.get('main[data-motion="page-enter"]')).toBeTruthy()
    expect(wrapper.get('[data-test="contract-workspace-hero"]').text()).toContain('合同与订单归集')
    expect(wrapper.get('[data-test="contract-filter-summary"]').text()).toContain('合同筛选')
    expect(wrapper.get('[data-test="contract-list-summary"]').text()).toContain('合同列表')
  })

  it('uploads a selected contract attachment and exposes its file metadata and preview', async () => {
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()
    const file = new File(['contract'], 'contract.pdf', { type: 'application/pdf' })

    await selectFile(wrapper, file)
    await flushPromises()

    expect(mocks.uploadAttachment).toHaveBeenCalledWith(file, expect.any(Function))
    expect(wrapper.get('[data-test="contract-attachment-name"]').text()).toContain('contract.pdf')
    expect(wrapper.get('[data-test="contract-attachment-type"]').text()).toContain('application/pdf')
    expect(wrapper.get('[data-test="contract-attachment-size"]').text()).toContain('8 B')
    expect(wrapper.get('[data-test="contract-attachment-url"]').text())
      .toContain('https://files.example/contracts/contract.pdf')
    await flushPromises()
    expect(wrapper.get('[data-test="contract-attachment-preview"]').attributes('href'))
      .toBe('https://files.example/contracts/contract.pdf')
    expect(wrapper.find('[data-test="contract-attachment-remove"]').exists()).toBe(true)
    await wrapper.get('[data-test="contract-attachment-remove"]').trigger('click')
    expect(wrapper.find('[data-test="contract-attachment-name"]').exists()).toBe(false)
  })

  it('keeps the replacement attachment when the previous upload resolves later', async () => {
    let resolveOldUpload!: (url: string) => void
    let resolveNewUpload!: (url: string) => void
    mocks.uploadAttachment
      .mockImplementationOnce(() => new Promise<string>((resolve) => { resolveOldUpload = resolve }))
      .mockImplementationOnce(() => new Promise<string>((resolve) => { resolveNewUpload = resolve }))
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()
    const oldFile = new File(['old'], 'old.pdf', { type: 'application/pdf' })
    const newFile = new File(['new'], 'new.pdf', { type: 'application/pdf' })

    await selectFile(wrapper, oldFile)
    await selectFile(wrapper, newFile)
    expect(wrapper.get('[data-test="contract-attachment-name"]').text()).toContain('new.pdf')

    resolveOldUpload('https://files.example/contracts/old.pdf')
    await flushPromises()
    expect(wrapper.get('[data-test="contract-attachment-name"]').text()).toContain('new.pdf')
    expect(wrapper.get('[data-test="contract-attachment-progress"]').text()).toContain('上传中')
    expect(wrapper.find('[data-test="contract-attachment-url"]').exists()).toBe(false)

    resolveNewUpload('https://files.example/contracts/new.pdf')
    await flushPromises()
    expect(wrapper.get('[data-test="contract-attachment-url"]').text())
      .toContain('https://files.example/contracts/new.pdf')
    expect(wrapper.get('[data-test="contract-attachment-preview"]').attributes('href'))
      .toBe('https://files.example/contracts/new.pdf')
  })

  it('marks every attachment action with a 44px touch target', async () => {
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()
    await selectFile(wrapper, new File(['contract'], 'contract.pdf', { type: 'application/pdf' }))
    await flushPromises()

    for (const selector of [
      '[data-test="contract-attachment-replace"]',
      '[data-test="contract-attachment-preview"]',
      '[data-test="contract-attachment-remove"]'
    ]) {
      expect(wrapper.get(selector).attributes('data-min-touch-target')).toBe('44')
    }

    mocks.uploadAttachment.mockRejectedValueOnce(new Error('upload unavailable'))
    await wrapper.get('[data-test="contract-attachment-replace"]').trigger('click')
    await selectFile(wrapper, new File(['replacement'], 'replacement.pdf', { type: 'application/pdf' }))
    await flushPromises()
    expect(wrapper.get('[data-test="contract-attachment-retry"]').attributes('data-min-touch-target')).toBe('44')
  })


  it('shows upload progress, exposes a retry action, and does not submit a failed attachment', async () => {
    let resolveUpload!: (url: string) => void
    mocks.uploadAttachment.mockImplementationOnce((_file: File, onProgress: (value: number) => void) => {
      onProgress(45)
      return new Promise<string>((resolve) => { resolveUpload = resolve })
    })
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()
    const file = new File(['contract'], 'contract.pdf', { type: 'application/pdf' })

    await selectFile(wrapper, file)
    await flushPromises()
    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(wrapper.get('[data-test="contract-attachment-progress"]').text()).toContain('45%')

    resolveUpload('https://files.example/contracts/contract.pdf')
    await flushPromises()
    await wrapper.find('input[aria-label="合同编号"]').setValue('HT-2026-003')
    mocks.create.mockRejectedValueOnce(new Error('contract save unavailable'))
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.create).toHaveBeenCalledWith(expect.objectContaining({
      attachmentUrls: ['https://files.example/contracts/contract.pdf']
    }))
    expect(wrapper.get('[data-test="contract-attachment-name"]').text()).toContain('contract.pdf')

    mocks.uploadAttachment.mockRejectedValueOnce(new Error('upload unavailable'))
    await wrapper.find('[data-test="contract-attachment-replace"]').trigger('click')
    await selectFile(wrapper, file)
    await flushPromises()
    expect(wrapper.get('[data-test="contract-attachment-error"]').text()).toContain('upload unavailable')
    expect(wrapper.find('[data-test="contract-attachment-retry"]').exists()).toBe(true)

    mocks.uploadAttachment.mockResolvedValueOnce('https://files.example/contracts/contract-retry.pdf')
    await wrapper.get('[data-test="contract-attachment-retry"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-test="contract-attachment-preview"]').attributes('href'))
      .toBe('https://files.example/contracts/contract-retry.pdf')
  })

  it('blocks contract creation while the selected attachment is in a failed state', async () => {
    mocks.uploadAttachment.mockRejectedValueOnce(new Error('upload unavailable'))
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()
    await selectFile(wrapper, new File(['contract'], 'contract.pdf', { type: 'application/pdf' }))
    await flushPromises()
    await wrapper.find('input[aria-label="合同编号"]').setValue('HT-2026-004')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.create).not.toHaveBeenCalled()
    expect(wrapper.get('[data-test="create-error"]').text()).toContain('附件上传失败')
    expect(wrapper.find('[data-test="contract-attachment-retry"]').exists()).toBe(true)
  })

  it('loads 51-plus contracts through sequential pages and de-duplicates stable ids', async () => {
    const contract = (id: number | string) => ({
      id,
      contractNo: `HT-${id}`,
      attachmentUrls: [],
      status: 'active',
      remark: '',
      projectIds: []
    })
    mocks.getPage.mockReset()
    mocks.getPage
      .mockResolvedValueOnce({ list: Array.from({ length: 50 }, (_, index) => contract(index + 1)), total: 51 })
      .mockResolvedValueOnce({ list: [contract('50'), contract(51)], total: 51 })

    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()

    expect(mocks.getPage).toHaveBeenNthCalledWith(1, { pageNo: 1, pageSize: 50 })
    expect(wrapper.findAll('.contract-card')).toHaveLength(50)
    expect(wrapper.findComponent(contractListStub).props('finished')).toBe(false)

    await (wrapper.findComponent(contractListStub).vm as any).triggerLoad()
    await flushPromises()

    expect(mocks.getPage).toHaveBeenNthCalledWith(2, { pageNo: 2, pageSize: 50 })
    expect(wrapper.findAll('.contract-card')).toHaveLength(51)
    expect(wrapper.findComponent(contractListStub).props('finished')).toBe(true)
  })

  it('keeps first-page errors separate from empty state and retries the same page', async () => {
    const loadError = new Error('contract page unavailable')
    mocks.getPage.mockReset()
    mocks.getPage.mockRejectedValueOnce(loadError).mockResolvedValueOnce({ list: [], total: 0 })

    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()

    expect(wrapper.get('[data-test="contracts-error"]').text()).toContain('contract page unavailable')
    expect(wrapper.get('[data-test="contracts-retry"]').attributes('data-size')).toBe('44')
    expect(wrapper.find('[data-test="contracts-empty"]').exists()).toBe(false)

    await wrapper.get('[data-test="contracts-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.getPage).toHaveBeenNthCalledWith(2, { pageNo: 1, pageSize: 50 })
    expect(wrapper.find('[data-test="contracts-error"]').exists()).toBe(false)
    expect(wrapper.find('[data-test="contracts-empty"]').exists()).toBe(true)
  })

  it('filters contracts by number and status and resets filters', async () => {
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()

    await wrapper.get('input[aria-label="合同编号筛选"]').setValue('HT-2026')
    await wrapper.get('[data-test="contract-status-filter"]').setValue('voided')
    await wrapper.get('[data-test="contract-search"]').trigger('click')
    await flushPromises()

    expect(mocks.getPage).toHaveBeenLastCalledWith({
      pageNo: 1,
      pageSize: 50,
      contractNo: 'HT-2026',
      status: 'voided'
    })

    await wrapper.get('[data-test="contract-reset"]').trigger('click')
    await flushPromises()

    expect(mocks.getPage).toHaveBeenLastCalledWith({ pageNo: 1, pageSize: 50 })
    expect(wrapper.get('input[aria-label="合同编号筛选"]').element).toHaveProperty('value', '')
    expect(wrapper.get('[data-test="contract-status-filter"]').element).toHaveProperty('value', '')
  })

  it('keeps contract Long IDs as strings and routes an exact ID from the list', async () => {
    const highId = '9007199254740993'
    mocks.getPage.mockResolvedValueOnce({
      list: [{
        id: highId,
        contractNo: 'HT-HIGH',
        attachmentUrls: [],
        status: 'active',
        remark: '',
        projectIds: [highId]
      }],
      total: 1
    })
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '查看合同')!.trigger('click')
    expect(mocks.router.push).toHaveBeenCalledWith({
      path: '/contracts/detail',
      query: { id: highId }
    })
    expectTypeOf<Contract['id']>().toEqualTypeOf<ContractLongId>()
    expectTypeOf<Contract['projectIds'][number]>().toEqualTypeOf<ContractLongId>()
  })

  it('loads an active contract into the edit form and retries a failed update without losing values', async () => {
    const highId = '9007199254740993'
    mocks.getPage.mockResolvedValueOnce({
      list: [{ id: highId, contractNo: 'HT-EDIT', attachmentUrls: [], status: 'active', remark: '原备注', projectIds: [] }],
      total: 1
    })
    mocks.get.mockResolvedValueOnce({
      id: highId,
      contractNo: 'HT-EDIT',
      attachmentUrls: ['existing.pdf'],
      status: 'active',
      remark: '回填备注',
      projectIds: []
    })
    mocks.update.mockRejectedValueOnce(new Error('contract update unavailable')).mockResolvedValueOnce(true)

    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '编辑合同')!.trigger('click')
    await flushPromises()

    expect(mocks.get).toHaveBeenCalledWith(highId)
    expect(wrapper.find('input[aria-label="合同编号"]').element).toHaveProperty('value', 'HT-EDIT')
    expect(wrapper.find('input[aria-label="备注"]').element).toHaveProperty('value', '回填备注')
    expect(wrapper.get('[data-test="contract-existing-attachment"]').text()).toContain('existing.pdf')

    await wrapper.find('input[aria-label="合同编号"]').setValue('HT-EDIT-CHANGED')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(mocks.update).toHaveBeenCalledWith(highId, {
      contractNo: 'HT-EDIT-CHANGED',
      attachmentUrls: ['existing.pdf'],
      remark: '回填备注'
    })
    expect(wrapper.get('[data-test="create-error"]').text()).toContain('contract update unavailable')
    expect(wrapper.find('input[aria-label="合同编号"]').element).toHaveProperty('value', 'HT-EDIT-CHANGED')

    await wrapper.get('[data-test="contract-save-retry"]').trigger('click')
    await flushPromises()
    expect(mocks.update).toHaveBeenCalledTimes(2)
  })

  it('discards a late edit response when a newer contract edit is selected', async () => {
    let resolveFirst!: (contract: unknown) => void
    let resolveSecond!: (contract: unknown) => void
    const firstId = '9007199254740993'
    const secondId = '9007199254740995'
    mocks.getPage.mockResolvedValueOnce({
      list: [
        { id: firstId, contractNo: 'HT-FIRST', attachmentUrls: [], status: 'active', remark: '', projectIds: [] },
        { id: secondId, contractNo: 'HT-SECOND', attachmentUrls: [], status: 'active', remark: '', projectIds: [] }
      ],
      total: 2
    })
    mocks.get.mockImplementation((id: string) => id === firstId
      ? new Promise((resolve) => { resolveFirst = resolve })
      : new Promise((resolve) => { resolveSecond = resolve }))

    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()
    const editButtons = wrapper.findAll('button').filter((button) => button.text() === '编辑合同')
    await editButtons[0].trigger('click')
    await editButtons[1].trigger('click')

    resolveSecond({ id: secondId, contractNo: 'HT-SECOND-LOADED', attachmentUrls: [], status: 'active', remark: '', projectIds: [] })
    await flushPromises()
    resolveFirst({ id: firstId, contractNo: 'HT-FIRST-LATE', attachmentUrls: [], status: 'active', remark: '', projectIds: [] })
    await flushPromises()

    expect(wrapper.find('input[aria-label="合同编号"]').element).toHaveProperty('value', 'HT-SECOND-LOADED')
  })

  it('keeps only one update request while the edit save is pending', async () => {
    let resolveUpdate!: (value: boolean) => void
    mocks.update.mockReturnValue(new Promise<boolean>((resolve) => { resolveUpdate = resolve }))
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '编辑合同')!.trigger('click')
    await flushPromises()

    await wrapper.find('form').trigger('submit')
    await wrapper.find('form').trigger('submit')
    expect(mocks.update).toHaveBeenCalledTimes(1)
    resolveUpdate(true)
    await flushPromises()
  })

  it('does not submit stale A fields while B edit details are loading or failed', async () => {
    const firstId = '9007199254740993'
    const secondId = '9007199254740995'
    let rejectSecond!: (error: Error) => void
    let secondAttempt = 0
    const firstContract = {
      id: firstId,
      contractNo: 'HT-FIRST',
      attachmentUrls: ['first.pdf'],
      status: 'active' as const,
      remark: 'A备注',
      projectIds: []
    }
    const secondContract = {
      id: secondId,
      contractNo: 'HT-SECOND',
      attachmentUrls: ['second.pdf'],
      status: 'active' as const,
      remark: 'B备注',
      projectIds: []
    }
    mocks.getPage.mockResolvedValueOnce({
      list: [firstContract, secondContract],
      total: 2
    })
    mocks.get.mockImplementation((id: string) => {
      if (id === firstId) return Promise.resolve(firstContract)
      secondAttempt += 1
      if (secondAttempt === 1) {
        return new Promise((_, reject) => { rejectSecond = reject })
      }
      return Promise.resolve(secondContract)
    })
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()

    const editButtons = wrapper.findAll('button').filter((button) => button.text() === '编辑合同')
    await editButtons[0].trigger('click')
    await flushPromises()
    expect(wrapper.find('input[aria-label="合同编号"]').element).toHaveProperty('value', 'HT-FIRST')
    expect(wrapper.get('[data-test="contract-existing-attachment"]').text()).toContain('first.pdf')

    await editButtons[1].trigger('click')
    expect(wrapper.find('input[aria-label="合同编号"]').element).toHaveProperty('value', '')
    expect(wrapper.find('[data-test="contract-existing-attachment"]').exists()).toBe(false)
    await wrapper.find('form').trigger('submit')
    expect(mocks.update).not.toHaveBeenCalled()

    rejectSecond(new Error('B contract unavailable'))
    await flushPromises()
    expect(wrapper.get('[data-test="contract-edit-error"]').text()).toContain('B contract unavailable')
    await wrapper.find('form').trigger('submit')
    expect(mocks.update).not.toHaveBeenCalled()

    await wrapper.get('[data-test="contract-edit-retry"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('input[aria-label="合同编号"]').element).toHaveProperty('value', 'HT-SECOND')
    expect(wrapper.get('[data-test="contract-existing-attachment"]').text()).toContain('second.pdf')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(mocks.update).toHaveBeenCalledWith(secondId, {
      contractNo: 'HT-SECOND',
      attachmentUrls: ['second.pdf'],
      remark: 'B备注'
    })
  })

  it('keeps filter actions explicit while the first list request is pending', async () => {
    let resolvePage!: (page: { list: unknown[]; total: number }) => void
    mocks.getPage.mockReset()
    mocks.getPage.mockReturnValue(new Promise((resolve) => { resolvePage = resolve }))

    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()

    expect(mocks.getPage).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[data-test="contract-filter-busy"]').text())
      .toContain('合同列表加载中，请稍候再查询或重置')
    expect(wrapper.get('[data-test="contract-search"]').attributes('disabled')).toBeDefined()
    expect(wrapper.get('[data-test="contract-reset"]').attributes('disabled')).toBeDefined()

    await wrapper.get('[data-test="contract-search"]').trigger('click')
    await wrapper.get('[data-test="contract-reset"]').trigger('click')
    expect(mocks.getPage).toHaveBeenCalledTimes(1)

    resolvePage({ list: [], total: 0 })
    await flushPromises()
    expect(wrapper.find('[data-test="contract-filter-busy"]').exists()).toBe(false)
  })

  it('does not auto-retry a failed page until the user clicks retry', async () => {
    const contract = {
      id: 1,
      contractNo: 'HT-2026-001',
      attachmentUrls: [],
      status: 'active',
      remark: '',
      projectIds: []
    }
    mocks.getPage.mockReset()
    mocks.getPage
      .mockResolvedValueOnce({ list: [contract], total: 51 })
      .mockRejectedValueOnce(new Error('page two unavailable'))
      .mockResolvedValueOnce({ list: [contract], total: 51 })

    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()
    const list = wrapper.findComponent(contractListStub)

    await (list.vm as any).triggerLoad()
    await flushPromises()
    expect(mocks.getPage).toHaveBeenCalledTimes(2)
    expect(wrapper.get('[data-test="contracts-error"]').text()).toContain('page two unavailable')

    await (list.vm as any).triggerLoad()
    await flushPromises()
    expect(mocks.getPage).toHaveBeenCalledTimes(2)

    await wrapper.get('[data-test="contracts-retry"]').trigger('click')
    await flushPromises()
    expect(mocks.getPage).toHaveBeenNthCalledWith(3, { pageNo: 2, pageSize: 50 })
  })

  it('allows only one create request while pending and reloads page one after success', async () => {
    let resolveCreate!: (value: number) => void
    mocks.create.mockReturnValue(new Promise<number>((resolve) => {
      resolveCreate = resolve
    }))
    mocks.getPage.mockResolvedValue({ list: [], total: 0 })
    const wrapper = mount(ContractListPage, { global: { stubs: commonStubs } })
    await flushPromises()
    await wrapper.find('input[aria-label="合同编号"]').setValue('HT-2026-002')

    await wrapper.find('form').trigger('submit')
    await flushPromises()
    await wrapper.find('form').trigger('submit')

    expect(mocks.create).toHaveBeenCalledTimes(1)
    resolveCreate(32)
    await flushPromises()

    expect(mocks.getPage).toHaveBeenLastCalledWith({ pageNo: 1, pageSize: 50 })
    expect(wrapper.find('input[aria-label="合同编号"]').element).toHaveProperty('value', '')
  })

  it('renders metadata and order associations without contract-level financial totals', async () => {
    mocks.route.query = { id: '31' }
    const wrapper = mount(ContractDetailPage, { global: { stubs: commonStubs } })
    await flushPromises()

    expect(mocks.get).toHaveBeenCalledWith('31')
    expect(wrapper.text()).toContain('HT-2026-001')
    expect(wrapper.text()).toContain('订单 #10')
    expect(wrapper.text()).toContain('订单 #11')
    expect(wrapper.text()).not.toMatch(/合同金额|成本合计|收入合计|回款合计|利润率|利润合计/)
  })

  it('presents contract detail with ownership context and a clear action zone', async () => {
    mocks.route.query = { id: '31' }
    const wrapper = mount(ContractDetailPage, { global: { stubs: commonStubs } })
    await flushPromises()

    expect(wrapper.get('main[data-motion="page-enter"]')).toBeTruthy()
    expect(wrapper.get('[data-test="contract-detail-hero"]').text()).toContain('HT-2026-001')
    expect(wrapper.get('[data-test="contract-detail-summary"]').text()).toContain('合同信息')
    expect(wrapper.get('[data-test="contract-action-zone"]').text()).toContain('订单归属变更')
  })

  it('keeps detail load failures visible and retries the same contract explicitly', async () => {
    mocks.route.query = { id: '31' }
    mocks.get.mockReset()
    mocks.get.mockRejectedValueOnce(new Error('contract detail unavailable')).mockResolvedValueOnce({
      id: 31,
      contractNo: 'HT-2026-001',
      attachmentUrls: [],
      status: 'active',
      remark: '框架合同',
      projectIds: [],
      createTime: '2026-07-14T08:00:00',
      updateTime: '2026-07-14T08:00:00'
    })

    const wrapper = mount(ContractDetailPage, { global: { stubs: commonStubs } })
    await flushPromises()

    expect(wrapper.get('[data-test="contract-detail-error"]').text())
      .toContain('contract detail unavailable')
    expect(wrapper.get('[data-test="contract-detail-retry"]').attributes('data-size')).toBe('44')
    expect(wrapper.text()).not.toContain('HT-2026-001')

    await wrapper.get('[data-test="contract-detail-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.get).toHaveBeenCalledTimes(2)
    expect(wrapper.find('[data-test="contract-detail-error"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('HT-2026-001')
  })

  it('keeps the existing detail visible when a refresh fails and recovers on retry', async () => {
    mocks.route.query = { id: '31' }
    mocks.get.mockResolvedValueOnce({
      id: 31,
      contractNo: 'HT-2026-001',
      attachmentUrls: [],
      status: 'active',
      remark: '框架合同',
      projectIds: [10],
      createTime: '2026-07-14T08:00:00',
      updateTime: '2026-07-14T08:00:00'
    }).mockRejectedValueOnce(new Error('contract refresh unavailable')).mockResolvedValueOnce({
      id: 31,
      contractNo: 'HT-2026-001',
      attachmentUrls: [],
      status: 'active',
      remark: '框架合同',
      projectIds: [10],
      createTime: '2026-07-14T08:00:00',
      updateTime: '2026-07-14T08:00:00'
    })

    const wrapper = mount(ContractDetailPage, { global: { stubs: commonStubs } })
    await flushPromises()
    expect(wrapper.text()).toContain('HT-2026-001')

    await wrapper.find('input[aria-label="合同变更原因"]').setValue('同步合同状态')
    await wrapper.findAll('button').find((button) => button.text() === '移出订单 #10')!.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('HT-2026-001')
    expect(wrapper.get('[data-test="contract-detail-error"]').text())
      .toContain('contract refresh unavailable')

    await wrapper.get('[data-test="contract-detail-retry"]').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-test="contract-detail-error"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('HT-2026-001')
  })

  it('binds an exact Long project ID with a visible retry and pending lock', async () => {
    const contractId = '9007199254740993'
    const projectId = '9007199254740995'
    mocks.route.query = { id: contractId }
    mocks.get.mockResolvedValue({
      id: contractId,
      contractNo: 'HT-BIND',
      attachmentUrls: [],
      status: 'active',
      remark: '',
      projectIds: []
    })
    mocks.bind.mockRejectedValueOnce(new Error('contract bind unavailable')).mockResolvedValueOnce(true)

    const wrapper = mount(ContractDetailPage, { global: { stubs: commonStubs } })
    await flushPromises()
    await wrapper.find('input[aria-label="待归集订单 ID"]').setValue(projectId)
    await wrapper.get('[data-test="contract-bind"]').trigger('click')
    await flushPromises()

    expect(mocks.bind).toHaveBeenCalledWith({ contractId, projectId })
    expect(wrapper.get('[data-test="contract-bind-error"]').text()).toContain('contract bind unavailable')
    expect(wrapper.find('input[aria-label="待归集订单 ID"]').element).toHaveProperty('value', projectId)

    await wrapper.get('[data-test="contract-bind-retry"]').trigger('click')
    await flushPromises()
    expect(mocks.bind).toHaveBeenCalledTimes(2)
  })

  it('keeps only one bind request while the bind action is pending', async () => {
    let resolveBind!: (value: boolean) => void
    mocks.route.query = { id: '31' }
    mocks.bind.mockReturnValue(new Promise<boolean>((resolve) => { resolveBind = resolve }))
    const wrapper = mount(ContractDetailPage, { global: { stubs: commonStubs } })
    await flushPromises()
    await wrapper.find('input[aria-label="待归集订单 ID"]').setValue('32')
    await wrapper.get('[data-test="contract-bind"]').trigger('click')
    await wrapper.get('[data-test="contract-bind"]').trigger('click')
    expect(mocks.bind).toHaveBeenCalledTimes(1)
    resolveBind(true)
    await flushPromises()
  })

  it('requires a reason and explicit confirmation before unbinding an order', async () => {
    mocks.route.query = { id: '31' }
    const wrapper = mount(ContractDetailPage, { global: { stubs: commonStubs } })
    await flushPromises()

    await wrapper.findAll('button').find((button) => button.text() === '移出订单 #10')!.trigger('click')
    await flushPromises()
    expect(mocks.showFailToast).toHaveBeenCalledWith('请输入合同变更原因')
    expect(mocks.unbind).not.toHaveBeenCalled()

    await wrapper.find('input[aria-label="合同变更原因"]').setValue('订单独立执行')
    await wrapper.findAll('button').find((button) => button.text() === '移出订单 #10')!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      message: expect.stringContaining('订单将不再归属于当前合同')
    }))
    expect(mocks.unbind).toHaveBeenCalledWith({ projectId: '10', reason: '订单独立执行' })
    expect(mocks.showSuccessToast).toHaveBeenCalledWith('订单已移出合同')
  })

  it('keeps contract action failures visible and retries the same unbind', async () => {
    mocks.route.query = { id: '31' }
    mocks.unbind.mockRejectedValueOnce(new Error('order detach unavailable')).mockResolvedValueOnce(true)
    const wrapper = mount(ContractDetailPage, { global: { stubs: commonStubs } })
    await flushPromises()

    await wrapper.find('input[aria-label="合同变更原因"]').setValue('订单独立执行')
    await wrapper.findAll('button').find((button) => button.text() === '移出订单 #10')!.trigger('click').catch(() => undefined)
    await flushPromises()

    expect(wrapper.get('[data-test="contract-action-error"]').text())
      .toContain('order detach unavailable')
    expect(wrapper.get('[data-test="contract-action-retry"]').attributes('data-size')).toBe('44')

    await wrapper.get('[data-test="contract-action-retry"]').trigger('click')
    await flushPromises()

    expect(mocks.unbind).toHaveBeenCalledTimes(2)
    expect(wrapper.find('[data-test="contract-action-error"]').exists()).toBe(false)
  })

  it('requires target contract and reason before transferring an order', async () => {
    mocks.route.query = { id: '31' }
    const wrapper = mount(ContractDetailPage, { global: { stubs: commonStubs } })
    await flushPromises()

    await wrapper.find('input[aria-label="目标合同 ID"]').setValue('32')
    await wrapper.find('input[aria-label="合同变更原因"]').setValue('合同调整')
    await wrapper.findAll('button').find((button) => button.text() === '转移订单 #10')!.trigger('click')
    await flushPromises()

    expect(mocks.showConfirmDialog).toHaveBeenCalledWith(expect.objectContaining({
      message: expect.stringContaining('转移到合同 #32')
    }))
    expect(mocks.transfer).toHaveBeenCalledWith({
      projectId: '10',
      targetContractId: '32',
      reason: '合同调整'
    })
  })

  it.each(['cancel', 'close'])('does not void the contract when confirmation is dismissed with %s', async (dismissal) => {
    mocks.route.query = { id: '31' }
    const wrapper = mount(ContractDetailPage, { global: { stubs: commonStubs } })
    await flushPromises()
    mocks.showConfirmDialog.mockRejectedValueOnce(dismissal)

    await wrapper.findAll('button').find((button) => button.text() === '作废合同')!.trigger('click')
    await flushPromises()

    expect(mocks.voidContract).not.toHaveBeenCalled()
  })
})
