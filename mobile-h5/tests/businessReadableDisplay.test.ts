import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent } from 'vue'
import Vant from 'vant'
import ApplyListPage from '@/views/ApplyListPage.vue'
import ApprovalDetailPage from '@/views/ApprovalDetailPage.vue'
import ApprovalTaskListPage from '@/views/ApprovalTaskListPage.vue'
import { PERMISSIONS_KEY } from '@/utils/permissions'

const api = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn() }))
const router = vi.hoisted(() => ({ push: vi.fn(), back: vi.fn(), replace: vi.fn() }))
vi.mock('@/utils/request', () => ({ request: api }))
vi.mock('vue-router', () => ({ useRouter: () => router, useRoute: () => ({ query: { processInstanceId: 'private-process', taskId: 'private-task' } }) }))

const application = {
  id: '9007199254740993', applicationId: '9007199254740993', applyNo: 'FY-001', applicationNo: 'FY-001',
  applicationType: 'cost_apply', projectId: 'project-private', projectName: '维修工程',
  applicantUserId: 'user-private', applicantUserName: '李师傅', applicantDeptId: 'dept-private', applicantDeptName: '维修部',
  planApprovalId: 'plan-private', planApprovalNo: 'JH-001', processInstanceId: 'private-process', taskId: 'private-task',
  costType: '用户填写的费用类型', amount: '10.00', occurDate: [2026, 8, 31], createTime: [2026, 8, 31, 8, 9, 10],
  approvalStatus: 'processing'
}

const global = {
  plugins: [Vant],
  stubs: {
    BottomTabs: true, ProjectSelectField: true, VanNavBar: true,
    VanList: defineComponent({ emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' }),
    VanPullRefresh: { template: '<div><slot /></div>' },
    VanTabs: { emits: ['update:active', 'change'], template: '<div><button data-test="material-tab" @click="$emit(\'update:active\', \'material\'); $emit(\'change\')">领料</button><slot /></div>' },
    VanTab: { template: '<div><slot /></div>' }
  }
}

describe('MAT-039/044 H5 readable application display', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.setItem(PERMISSIONS_KEY, JSON.stringify(['project:cost-apply:query', 'project:material-requisition:query']))
  })

  it('renders cost names and normalized dates without exposing IDs; applicant trace needs no approval permission', async () => {
    api.get.mockImplementation(({ url }) => Promise.resolve(url.includes('/trace/') ? { started: false, activityNodes: [] } : url.endsWith('/page') ? { list: [application], total: 1 } : application))
    const wrapper = mount(ApplyListPage, { global })
    await flushPromises()
    await wrapper.get('[aria-label="查看FY-001详情"]').trigger('click')
    await flushPromises()
    const text = wrapper.get('[data-testid="cost-detail"]').text()
    for (const value of ['维修工程', '李师傅', '维修部', 'JH-001', '2026-08-31', '用户填写的费用类型']) expect(text).toContain(value)
    expect(text).not.toContain('private')
    expect(text).not.toContain('9007199254740993')
    expect(api.get).toHaveBeenCalledWith({ url: '/project/approval/trace/my-cost-apply', params: { id: application.id } })
  })

  it('renders material names and makes unavailable associations explicit', async () => {
    const material: Record<string, unknown> = { ...application, requisitionNo: 'LL-001', items: [{ materialId: 'material-private', materialName: '钢板', qty: '2.0000' }, { materialId: 'missing-private', qty: '1.0000' }] }
    delete material.applyNo
    api.get.mockImplementation(({ url }) => Promise.resolve(url.includes('/trace/') ? { started: false, activityNodes: [] } : url.endsWith('/page') ? { list: [material], total: 1 } : material))
    const wrapper = mount(ApplyListPage, { global })
    await flushPromises()
    await wrapper.get('[data-test="material-tab"]').trigger('click')
    await flushPromises()
    await wrapper.get('[aria-label="查看LL-001详情"]').trigger('click')
    await flushPromises()
    const text = wrapper.get('[data-testid="material-detail"]').text()
    expect(text).toContain('钢板')
    expect(text).toContain('名称不可用')
    expect(text).toContain('2.0000')
    expect(text).not.toContain('private')
  })

  it('preserves approval navigation IDs while displaying applicant names and unknown enum labels', async () => {
    api.get.mockResolvedValue({ list: [{ ...application, approvalStatus: 'future_code', aiRiskLevel: 'future_risk' }], total: 1 })
    const wrapper = mount(ApprovalTaskListPage, { global })
    await flushPromises()
    expect(wrapper.text()).toContain('李师傅')
    expect(wrapper.text()).toContain('状态未知')
    expect(wrapper.text()).not.toContain('future_')
    expect(wrapper.text()).not.toContain('private')
    await wrapper.get('[data-test="approval-open-detail"]').trigger('click')
    expect(router.push).toHaveBeenCalledWith({ path: '/approval/detail', query: { processInstanceId: 'private-process', taskId: 'private-task', mode: 'todo' } })
  })

  it('limits dynamic business fields to readable names, values and dates while retaining approval actions', async () => {
    api.get.mockResolvedValue({ application, approvalDetail: { activityNodes: [], processInstance: {
      formVariables: { ...application, tenantId: 'tenant-private', rootApplyId: 'root-private', unknownObject: { id: 'nested-private' }, items: [{ materialId: 'material-private', materialName: '螺栓', qty: '2' }] },
      summary: [{ key: 'projectId', value: 'project-private' }, { key: '项目名称', value: '维修工程' }]
    } }, versionChain: [{ ...application, versionNo: 1 }] })
    const wrapper = mount(ApprovalDetailPage, { global })
    await flushPromises()
    expect(wrapper.text()).toContain('李师傅')
    expect(wrapper.text()).toContain('维修部')
    expect(wrapper.text()).toContain('2026-08-31')
    expect(wrapper.text()).toContain('螺栓')
    expect(wrapper.text()).not.toContain('private')
    expect(wrapper.text()).not.toContain('9007199254740993')
    expect(wrapper.text()).not.toContain('unknownObject')
    expect(wrapper.text()).not.toContain('2026,8,31')
    expect(wrapper.get('[data-testid="approval-action-bar"]').text()).toContain('通过')
    expect(wrapper.get('[data-testid="approval-action-bar"]').text()).toContain('驳回')
  })

  it('identifies existing plan approvals in the task list without changing navigation parameters', async () => {
    api.get.mockResolvedValue({ list: [{ ...application, applicationType: 'plan_approval', applicationNo: 'JH-002' }], total: 1 })
    const wrapper = mount(ApprovalTaskListPage, { global })
    await flushPromises()
    expect(wrapper.get('[data-testid="approval-card-type"]').text()).toBe('计划审批')
    await wrapper.get('[data-test="approval-open-detail"]').trigger('click')
    expect(router.push).toHaveBeenCalledWith({ path: '/approval/detail', query: { processInstanceId: 'private-process', taskId: 'private-task', mode: 'todo' } })
  })

  it.each([['expense', '费用'], ['material', '领料'], ['outsourcing', '外协'], ['临时抢修计划', '临时抢修计划'], ['cost', 'cost']])(
    'preserves real plan fields and renders plan type %s as %s', async (planType, label) => {
      api.get.mockResolvedValue({
        application: { ...application, applicationType: 'plan_approval', applicationNo: 'JH-002' },
        approvalDetail: { status: 1, activityNodes: [], processInstance: { formVariables: {
          planApprovalId: application.applicationId, planNo: 'JH-002', projectId: application.projectId,
          sourceId: 'source-private', planType, supplier: '华东维修供应商', amount: '123.45', budget: '200.00',
          reason: '计划采购备件', attachmentUrls: ['/files/plan.pdf'],
          applicantUserId: application.applicantUserId, applicantDeptId: application.applicantDeptId
        } } }
      })
      const wrapper = mount(ApprovalDetailPage, { global })
      await flushPromises()
      expect(wrapper.get('[data-testid="approval-detail-summary"]').text()).toContain('计划审批')
      const business = wrapper.findAll('section.detail-panel').find(panel => panel.text().includes('流程业务信息'))!
      for (const text of ['计划单号', 'JH-002', '计划类型', label, '供应商', '华东维修供应商', '预算金额', '200.00', '123.45', '计划采购备件']) expect(business.text()).toContain(text)
      expect(business.text()).not.toContain('private')
      expect(business.text()).not.toContain(application.applicationId)
      expect(business.text()).not.toContain('计划来源')
      expect(business.find('[aria-label="业务附件"]').exists()).toBe(true)
      expect(wrapper.get('[data-testid="approval-action-bar"]').text()).toContain('通过')
    }
  )

  it.each([['approved', '已通过'], ['processing', '审批中'], ['future_approval_status', '状态未知']])(
    'translates the controlled AI approval status %s without rewriting free descriptions', async (approvalStatus, label) => {
      api.get.mockResolvedValue({ application, aiResult: { summary: '辅助复核', evidenceJson: { approvalStatus, remark: '保留 approved 原始备注', nested: { approvalStatus } } } })
      const wrapper = mount(ApprovalDetailPage, { global: { ...global, stubs: { ...global.stubs,
        VanCollapse: { template: '<div><slot /></div>' }, VanCollapseItem: { template: '<div><slot /></div>' }
      } } })
      await flushPromises()
      const evidence = wrapper.get('.ai-evidence')
      expect(evidence.text()).toContain('审批状态')
      expect(evidence.text()).toContain(label)
      expect(evidence.text()).toContain('保留 approved 原始备注')
      expect(evidence.text()).not.toContain('approvalStatus')
      expect(evidence.text()).not.toContain('future_approval_status')
      if (approvalStatus === 'processing') expect(evidence.text()).not.toContain('processing')
    }
  )
})
