import { flushPromises, mount } from '@vue/test-utils'
import { readFile } from 'node:fs/promises'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Vant from 'vant'

import ApplyListPage from '@/views/ApplyListPage.vue'
import { PERMISSIONS_KEY } from '@/utils/permissions'

const apiMocks = vi.hoisted(() => ({
  getCostApplyPage: vi.fn(),
  getCostApply: vi.fn(),
  getCostApplyVersionChain: vi.fn(),
  getMaterialRequisitionPage: vi.fn(),
  getMaterialRequisition: vi.fn(),
  getMaterialRequisitionVersionChain: vi.fn(),
  submitCostApply: vi.fn(),
  submitMaterialRequisition: vi.fn(),
  getMyApprovalTrace: vi.fn(),
  showFailToast: vi.fn()
}))

vi.mock('@/api/mobileApply', () => apiMocks)
vi.mock('@/api/approvalTrace', () => ({ getMyApprovalTrace: apiMocks.getMyApprovalTrace }))

vi.mock('vue-router', () => ({
  useRouter: () => ({
    push: vi.fn()
  })
}))

vi.mock('vant', async () => {
  const actual = await vi.importActual<typeof import('vant')>('vant')
  return {
    ...actual,
    showConfirmDialog: vi.fn(() => Promise.resolve()),
    showDialog: vi.fn(() => Promise.resolve()),
    showSuccessToast: vi.fn(),
    showFailToast: apiMocks.showFailToast
  }
})

describe('ApplyListPage', () => {
  beforeEach(() => {
    window.localStorage.setItem(PERMISSIONS_KEY, JSON.stringify(['*:*:*']))
    vi.clearAllMocks()
    apiMocks.getMyApprovalTrace.mockResolvedValue({ started: false, activityNodes: [] })
  })

  it('renders cost and material details inside a viewport popup', async () => {
    const source = await readFile(new URL('../src/views/ApplyListPage.vue', import.meta.url), 'utf8')
    expect(source).toContain('<van-popup')
    expect(source).toContain('data-testid="application-detail-popup"')
    expect(source).toContain('v-model:show="detailPopupVisible"')
    expect(source).toContain("position=\"bottom\"")
    expect(source).toContain('@close="closeDetailPopup"')
    expect(source).toContain('detailPopupType === \'cost\'')
    expect(source).toContain('detailPopupType === \'material\'')
  })

  it('gives each application action a unique accessible name and preserves its action target', async () => {
    apiMocks.getCostApplyPage.mockResolvedValue({
      list: [
        {
          id: 21,
          applyNo: 'FY-2026-DRAFT',
          projectId: 20,
          costType: 'transport',
          amount: '0.10',
          approvalStatus: 'draft',
          versionNo: 1
        },
        {
          id: 22,
          applyNo: 'FY-2026-APPROVED',
          projectId: 20,
          costType: 'transport',
          amount: '9.99',
          approvalStatus: 'approved',
          versionNo: 1
        }
      ],
      total: 2
    })
    apiMocks.getCostApplyVersionChain.mockResolvedValue([])
    apiMocks.submitCostApply.mockResolvedValue(undefined)

    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: {
            emits: ['load'],
            mounted() {
              this.$emit('load')
            },
            template: '<div><slot /></div>'
          },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    const draftVersion = wrapper.get('[aria-label="查看FY-2026-DRAFT版本"]')
    const draftSubmit = wrapper.get('[aria-label="提交FY-2026-DRAFT审批"]')
    const approvedVersion = wrapper.get('[aria-label="查看FY-2026-APPROVED版本"]')
    const approvedFlow = wrapper.get('[aria-label="已流转FY-2026-APPROVED"]')

    expect(draftVersion.text()).toBe('版本')
    expect(draftSubmit.text()).toBe('提交')
    expect(approvedVersion.text()).toBe('版本')
    expect(approvedFlow.text()).toBe('已流转')
    expect((approvedFlow.element as HTMLButtonElement).disabled).toBe(true)

    await draftVersion.trigger('click')
    await flushPromises()
    expect(apiMocks.getCostApplyVersionChain).toHaveBeenCalledWith(21)

    await approvedVersion.trigger('click')
    await flushPromises()
    expect(apiMocks.getCostApplyVersionChain).toHaveBeenCalledWith(22)

    await draftSubmit.trigger('click')
    await flushPromises()
    expect(apiMocks.submitCostApply).toHaveBeenCalledTimes(1)
    expect(apiMocks.submitCostApply).toHaveBeenCalledWith(21)
    expect(apiMocks.submitMaterialRequisition).not.toHaveBeenCalled()
  })

  it('does not expose standalone confirmation action for approved applications', async () => {
    apiMocks.getCostApplyPage.mockResolvedValue({
      list: [
        {
          id: 11,
          applyNo: 'FY-2026-001',
          projectId: 20,
          costType: 'transport',
          amount: '0.10',
          approvalStatus: 'approved',
          versionNo: 1
        },
        {
          id: 12,
          applyNo: 'FY-2026-002',
          projectId: 20,
          costType: 'transport',
          amount: '9999999999999999.99',
          approvalStatus: 'approved',
          versionNo: 1
        }
      ],
      total: 1
    })

    const wrapper = mount(ApplyListPage, {
      global: {
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanButton: {
            props: ['disabled'],
            template: '<button :disabled="disabled" @click="$emit(\'click\')"><slot /></button>'
          },
          VanList: {
            emits: ['load'],
            mounted() {
              this.$emit('load')
            },
            template: '<div><slot /></div>'
          },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    const buttonTexts = wrapper.findAll('button').map((button) => button.text().trim())
    expect(buttonTexts).not.toContain('确认')
    expect(wrapper.text()).toContain('采购/财务确认已纳入审批流')
    expect(wrapper.text()).toContain('0.10 元')
    expect(wrapper.text()).toContain('9999999999999999.99 元')
  })

  it('uses the shared visual shell and blue action hierarchy without changing application actions', async () => {
    apiMocks.getCostApplyPage.mockResolvedValue({ list: [], total: 0 })

    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('main').attributes('data-motion')).toBe('page-enter')
    const costButton = wrapper.findAll('button').find((button) => button.text().includes('费用申请'))
    const materialButton = wrapper.findAll('button').find((button) => button.text().includes('领料申请'))
    expect(costButton).toBeTruthy()
    expect(materialButton).toBeTruthy()
    expect(costButton!.classes()).toContain('primary-action')
    expect(materialButton!.classes()).toContain('secondary-action')
  })

  it('organizes application records and inline details as a focused workspace', async () => {
    apiMocks.getCostApplyPage.mockResolvedValue({
      list: [{
        id: '9007199254740993',
        applyNo: 'FY-2026-WORKSPACE',
        projectId: '2087123349853548553',
        costType: 'transport',
        amount: '0.10',
        approvalStatus: 'approved',
        versionNo: 1
      }],
      total: 1
    })
    apiMocks.getCostApply.mockResolvedValue({
      id: '9007199254740993',
      applyNo: 'FY-2026-WORKSPACE',
      projectId: '2087123349853548553',
      costType: 'transport',
      amount: '0.10',
      approvalStatus: 'approved',
      versionNo: 1
    })

    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.get('[data-testid="apply-workspace-hero"]').text()).toContain('申请单中心')
    expect(wrapper.get('[data-testid="apply-filter-summary"]').text()).toContain('申请筛选')
    expect(wrapper.get('[data-testid="apply-results-summary"]').text()).toContain('费用申请')

    await wrapper.get('[aria-label="查看FY-2026-WORKSPACE详情"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="apply-detail-header"]').text()).toContain('费用申请详情')
    expect(wrapper.get('[data-testid="cost-detail"]').text()).toContain('0.10 元')
  })

  it('filters applications by project and approval status, resets, and keeps actions available', async () => {
    apiMocks.getCostApplyPage.mockReset()
    apiMocks.getCostApplyPage.mockResolvedValue({ list: [], total: 0 })

    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    await wrapper.get('[data-testid="apply-filter-projectId"]').setValue('0009007199254740993')
    await wrapper.get('[data-testid="apply-filter-approvalStatus"]').setValue('draft')
    await wrapper.get('[data-testid="apply-filter-applyNo"]').setValue('FY-2026-SEARCH')
    await wrapper.get('[data-testid="apply-filter-costType"]').setValue('transport')
    await wrapper.get('[data-testid="apply-search"]').trigger('click')
    await flushPromises()

    expect(apiMocks.getCostApplyPage).toHaveBeenLastCalledWith({
      pageNo: 1,
      pageSize: 10,
      projectId: '9007199254740993',
      approvalStatus: 'draft',
      applyNo: 'FY-2026-SEARCH',
      costType: 'transport'
    })
    await wrapper.get('[data-testid="apply-reset"]').trigger('click')
    await flushPromises()
    expect(apiMocks.getCostApplyPage).toHaveBeenLastCalledWith({ pageNo: 1, pageSize: 10 })
    expect(wrapper.text()).toContain('费用申请')
    expect(wrapper.text()).toContain('领料申请')
  })

  it('loads read-only cost details with exact IDs and amounts and ignores stale responses', async () => {
    apiMocks.getCostApplyPage.mockReset()
    apiMocks.getCostApply.mockReset()
    apiMocks.getCostApplyPage.mockResolvedValue({
      list: [
        {
          id: '9007199254740993',
          applyNo: 'FY-2026-DETAIL-1',
          projectId: '2087123349853548553',
          costType: 'transport',
          amount: '9999999999999999.99',
          approvalStatus: 'approved',
          versionNo: 1
        },
        {
          id: '9007199254740994',
          applyNo: 'FY-2026-DETAIL-2',
          projectId: '2087123349853548554',
          costType: 'labor',
          amount: '0.10',
          approvalStatus: 'draft',
          versionNo: 1
        }
      ],
      total: 2
    })
    let resolveFirst: ((value: unknown) => void) | undefined
    const firstDetail = new Promise((resolve) => { resolveFirst = resolve })
    apiMocks.getCostApply
      .mockImplementationOnce((id: string) => {
        expect(id).toBe('9007199254740993')
        return firstDetail
      })
      .mockImplementationOnce((id: string) => {
        expect(id).toBe('9007199254740994')
        return Promise.resolve({
          id: '9007199254740994',
          applyNo: 'FY-2026-DETAIL-2',
          projectId: '2087123349853548554',
          planApprovalId: '9007199254740995',
          applicantUserId: '9007199254740996',
          applicantDeptId: '9007199254740997',
          costType: 'labor',
          amount: '0.10',
          occurDate: '2026-08-24',
          description: 'second detail',
          approvalStatus: 'draft',
          customData: { source: 'field' },
          versionNo: 1
        })
      })

    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    await wrapper.get('[aria-label="查看FY-2026-DETAIL-1详情"]').trigger('click')
    await wrapper.get('[aria-label="查看FY-2026-DETAIL-2详情"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="cost-detail"]').text()).toContain('FY-2026-DETAIL-2')
    expect(wrapper.get('[data-testid="cost-detail"]').text()).toContain('0.10 元')
    expect(wrapper.get('[data-testid="cost-detail"]').text()).toContain('source')
    expect(wrapper.get('[data-testid="cost-detail"]').text()).toContain('field')
    expect(wrapper.get('[data-testid="cost-detail"]').text()).not.toContain('{"source"')
    expect(wrapper.get('[data-testid="cost-detail"]').text()).not.toContain('[object Object]')

    resolveFirst?.({
      id: '9007199254740993',
      applyNo: 'FY-2026-DETAIL-1',
      projectId: '2087123349853548553',
      costType: 'transport',
      amount: '9999999999999999.99',
      occurDate: '2026-08-23',
      description: 'stale detail',
      approvalStatus: 'approved',
      customData: { source: 'stale' },
      versionNo: 1
    })
    await flushPromises()
    expect(wrapper.get('[data-testid="cost-detail"]').text()).toContain('FY-2026-DETAIL-2')
    expect(wrapper.get('[data-testid="cost-detail"]').text()).not.toContain('stale detail')
  })

  it('keeps cost detail errors visible and retries the same record', async () => {
    apiMocks.getCostApplyPage.mockReset()
    apiMocks.getCostApply.mockReset()
    apiMocks.getCostApplyPage.mockResolvedValue({
      list: [{
        id: '9007199254740993',
        applyNo: 'FY-2026-DETAIL-RETRY',
        projectId: '20',
        costType: 'transport',
        amount: '0.10',
        approvalStatus: 'approved',
        versionNo: 1
      }],
      total: 1
    })
    apiMocks.getCostApply.mockRejectedValueOnce(new Error('detail load failed'))

    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    await wrapper.get('[aria-label="查看FY-2026-DETAIL-RETRY详情"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="cost-detail-error"]').text()).toContain('detail load failed')

    apiMocks.getCostApply.mockResolvedValueOnce({
      id: '9007199254740993',
      applyNo: 'FY-2026-DETAIL-RETRY',
      projectId: '20',
      costType: 'transport',
      amount: '0.10',
      occurDate: '2026-08-24',
      approvalStatus: 'approved',
      versionNo: 1
    })
    await wrapper.get('[data-testid="cost-detail-retry"]').trigger('click')
    await flushPromises()
    expect(wrapper.get('[data-testid="cost-detail"]').text()).toContain('FY-2026-DETAIL-RETRY')
    expect(apiMocks.getCostApply).toHaveBeenCalledTimes(2)
    expect(apiMocks.getCostApply).toHaveBeenLastCalledWith('9007199254740993')
  })

  it('loads material details with exact IDs and decimals, blocks duplicate requests, and ignores stale responses', async () => {
    apiMocks.getCostApplyPage.mockResolvedValue({ list: [], total: 0 })
    apiMocks.getMaterialRequisitionPage.mockResolvedValue({
      list: [{
        id: '9007199254740993',
        requisitionNo: 'LL-2026-DETAIL',
        projectId: '2087123349853548553',
        approvalStatus: 'approved',
        versionNo: 1
      }],
      total: 1
    })
    let resolveDetail!: (value: unknown) => void
    apiMocks.getMaterialRequisition.mockReturnValueOnce(new Promise((resolve) => { resolveDetail = resolve }))

    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: {
            emits: ['update:active', 'change'],
            template: '<div><button data-test="cost-tab" @click="$emit(\'update:active\', \'cost\'); $emit(\'change\', \'cost\')">cost</button><button data-test="material-tab" @click="$emit(\'update:active\', \'material\'); $emit(\'change\', \'material\')">material</button><slot /></div>'
          },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()
    await wrapper.get('[data-test="material-tab"]').trigger('click')
    await flushPromises()

    const detailButton = wrapper.get('[aria-label="查看LL-2026-DETAIL详情"]')
    await detailButton.trigger('click')
    await detailButton.trigger('click')
    expect(apiMocks.getMaterialRequisition).toHaveBeenCalledTimes(1)
    expect(apiMocks.getMaterialRequisition).toHaveBeenCalledWith('9007199254740993')

    await wrapper.get('[data-test="cost-tab"]').trigger('click')
    await flushPromises()
    resolveDetail({
      id: '9007199254740993',
      requisitionNo: 'LL-2026-DETAIL',
      projectId: '2087123349853548553',
      planApprovalId: '9007199254740994',
      applicantUserId: '9007199254740995',
      applicantDeptId: '9007199254740996',
      reason: '维修使用',
      processInstanceId: 'process-1',
      approvalStatus: 'approved',
      customData: { warehouse: 'A-01' },
      items: [{
        materialId: '9007199254740997',
        qty: '2.0000',
        unitPrice: '0.10',
        amount: '0.20',
        remark: 'Pipe'
      }],
      versionNo: 1
    })
    await flushPromises()
    expect(wrapper.find('[data-testid="material-detail"]').exists()).toBe(false)
  })

  it('keeps material detail errors visible and retries the same record', async () => {
    apiMocks.getCostApplyPage.mockResolvedValue({ list: [], total: 0 })
    apiMocks.getMaterialRequisitionPage.mockResolvedValue({
      list: [{ id: '9007199254740993', requisitionNo: 'LL-2026-RETRY', projectId: '20', approvalStatus: 'approved' }],
      total: 1
    })
    apiMocks.getMaterialRequisition
      .mockRejectedValueOnce(new Error('material detail unavailable'))
      .mockResolvedValueOnce({
        id: '9007199254740993',
        requisitionNo: 'LL-2026-RETRY',
        projectId: '2087123349853548553',
        projectName: '主机维修项目',
        planApprovalId: '9007199254740994',
        planApprovalNo: 'JH-2026-RETRY',
        applicantUserId: '9007199254740995',
        applicantUserName: '王师傅',
        applicantDeptId: '9007199254740996',
        applicantDeptName: '维修车间',
        reason: '维修使用',
        processInstanceId: 'process-1',
        approvalStatus: 'approved',
        customData: { source: 'field' },
        items: [{ materialId: '9007199254740997', materialName: '管材', qty: '1.0000', unitPrice: '0.10', amount: '0.10', remark: 'Pipe' }]
      })

    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: {
            emits: ['update:active', 'change'],
            template: '<div><button data-test="cost-tab" @click="$emit(\'update:active\', \'cost\'); $emit(\'change\', \'cost\')">cost</button><button data-test="material-tab" @click="$emit(\'update:active\', \'material\'); $emit(\'change\', \'material\')">material</button><slot /></div>'
          },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()
    await wrapper.get('[data-test="material-tab"]').trigger('click')
    await flushPromises()
    await wrapper.get('[aria-label="查看LL-2026-RETRY详情"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="material-detail-error"]').text()).toContain('material detail unavailable')
    await wrapper.get('[data-testid="material-detail-retry"]').trigger('click')
    await flushPromises()
    expect(apiMocks.getMaterialRequisition).toHaveBeenCalledTimes(2)
    expect(apiMocks.getMaterialRequisition).toHaveBeenLastCalledWith('9007199254740993')
    const detailText = wrapper.get('[data-testid="material-detail"]').text()
    expect(detailText).toContain('LL-2026-RETRY')
    expect(detailText).toContain('主机维修项目')
    expect(detailText).toContain('JH-2026-RETRY')
    expect(detailText).toContain('王师傅')
    expect(detailText).toContain('维修车间')
    for (const id of ['2087123349853548553', '9007199254740993', '9007199254740994', '9007199254740995', '9007199254740996', '9007199254740997', 'process-1']) {
      expect(detailText).not.toContain(id)
    }
    expect(detailText).toContain('维修使用')
    expect(apiMocks.getMyApprovalTrace).toHaveBeenLastCalledWith('material-requisition', '9007199254740993')
    expect(detailText).toContain('source')
    expect(detailText).toContain('field')
    expect(detailText).not.toContain('{"source"')
    expect(detailText).toContain('管材')
    expect(detailText).toContain('1.0000')
    expect(detailText).toContain('0.10')
    expect(detailText).toContain('Pipe')
    expect(detailText).not.toContain('[object Object]')
  })

  it('rejects an invalid application project ID without requesting', async () => {
    apiMocks.getCostApplyPage.mockReset()
    apiMocks.getCostApplyPage.mockResolvedValue({ list: [], total: 0 })
    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    const callsBeforeInvalid = apiMocks.getCostApplyPage.mock.calls.length
    await wrapper.get('[data-testid="apply-filter-projectId"]').setValue('20.5')
    await wrapper.get('[data-testid="apply-search"]').trigger('click')
    await flushPromises()
    expect(apiMocks.getCostApplyPage).toHaveBeenCalledTimes(callsBeforeInvalid)
    expect(apiMocks.showFailToast).toHaveBeenCalledWith('项目 ID 无效')
  })

  it('keeps application load errors visible and retries the same page', async () => {
    apiMocks.getCostApplyPage.mockReset()
    apiMocks.getCostApplyPage.mockRejectedValueOnce(new Error('application load failed'))
    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.text()).toContain('application load failed')
    expect(wrapper.get('[data-testid="apply-retry"]').element).toBeTruthy()
    apiMocks.getCostApplyPage.mockResolvedValueOnce({ list: [], total: 0 })
    await wrapper.get('[data-testid="apply-retry"]').trigger('click')
    await flushPromises()
    expect(apiMocks.getCostApplyPage).toHaveBeenCalledTimes(2)
    expect(wrapper.text()).not.toContain('application load failed')
  })

  it('does not request cost applications or expose cost actions without matching permissions', async () => {
    window.localStorage.setItem(PERMISSIONS_KEY, JSON.stringify(['project:material-requisition:query']))
    apiMocks.getCostApplyPage.mockResolvedValue({ list: [], total: 0 })

    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(apiMocks.getCostApplyPage).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('无权查看费用申请')
    expect(wrapper.find('[aria-label="查看FY-2026-DRAFT版本"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="apply-cost-create"]').exists()).toBe(false)
  })

  it('does not request material applications or expose material details without query permission', async () => {
    window.localStorage.setItem(PERMISSIONS_KEY, JSON.stringify([]))
    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: {
            emits: ['update:active', 'change'],
            template: '<div><button data-test="cost-tab" @click="$emit(\'update:active\', \'cost\'); $emit(\'change\', \'cost\')">cost</button><button data-test="material-tab" @click="$emit(\'update:active\', \'material\'); $emit(\'change\', \'material\')">material</button><slot /></div>'
          },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()
    await wrapper.get('[data-test="material-tab"]').trigger('click')
    await flushPromises()

    expect(apiMocks.getCostApplyPage).not.toHaveBeenCalled()
    expect(apiMocks.getMaterialRequisitionPage).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('无权查看领料申请')
    expect(wrapper.find('[aria-label="查看LL-2026-DETAIL详情"]').exists()).toBe(false)
  })

  it('keeps cost read access while hiding create and submit actions without write permissions', async () => {
    window.localStorage.setItem(PERMISSIONS_KEY, JSON.stringify(['project:cost-apply:query']))
    apiMocks.getCostApplyPage.mockResolvedValue({
      list: [{
        id: '9007199254740993',
        applyNo: 'FY-2026-PERMISSION',
        projectId: '20',
        costType: 'transport',
        amount: '0.10',
        approvalStatus: 'draft',
        versionNo: 1
      }],
      total: 1
    })

    const wrapper = mount(ApplyListPage, {
      global: {
        plugins: [Vant],
        stubs: {
          BottomTabs: { template: '<footer />' },
          VanList: { emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' },
          VanNavBar: { template: '<nav />' },
          VanPullRefresh: { template: '<div><slot /></div>' },
          VanTab: { template: '<div><slot /></div>' },
          VanTabs: { template: '<div><slot /></div>' },
          VanTag: { template: '<span><slot /></span>' }
        }
      }
    })
    await flushPromises()

    expect(wrapper.text()).toContain('FY-2026-PERMISSION')
    expect(wrapper.find('[data-testid="apply-cost-create"]').exists()).toBe(false)
    expect(wrapper.find('[aria-label="提交FY-2026-PERMISSION审批"]').exists()).toBe(false)
    expect(wrapper.find('[aria-label="查看FY-2026-PERMISSION版本"]').exists()).toBe(true)
  })
})
