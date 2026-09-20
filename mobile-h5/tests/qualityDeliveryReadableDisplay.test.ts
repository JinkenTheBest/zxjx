import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Component } from 'vue'
import ProcessHandoverReviewPage from '@/views/ProcessHandoverReviewPage.vue'
import AcceptanceApplicationPage from '@/views/AcceptanceApplicationPage.vue'
import AcceptanceInboundPage from '@/views/AcceptanceInboundPage.vue'
import ProductOutboundPage from '@/views/ProductOutboundPage.vue'
import DeliverySignoffPage from '@/views/DeliverySignoffPage.vue'
import BatchAcceptancePage from '@/views/BatchAcceptancePage.vue'
import { storePermissions } from '@/utils/permissions'

const mocks = vi.hoisted(() => ({
  handovers: vi.fn(), applications: vi.fn(), capacities: vi.fn(), acceptance: vi.fn(), rework: vi.fn(),
  outbounds: vi.fn(), outbound: vi.fn(), signoffs: vi.fn(), signoff: vi.fn(),
  route: { query: {} as Record<string, string> },
  router: { back: vi.fn(), push: vi.fn(), replace: vi.fn() }
}))

vi.mock('vue-router', () => ({ useRoute: () => mocks.route, useRouter: () => mocks.router }))
vi.mock('@/api/mobileProcess', async () => ({
  ...await vi.importActual<typeof import('@/api/mobileProcess')>('@/api/mobileProcess'),
  getProcessHandoverPage: mocks.handovers
}))
vi.mock('@/api/mobileAcceptance', async () => ({
  ...await vi.importActual<typeof import('@/api/mobileAcceptance')>('@/api/mobileAcceptance'),
  getAcceptanceApplicationPage: mocks.applications,
  getAcceptanceInboundCapacity: mocks.capacities,
  getAcceptanceRecord: mocks.acceptance
}))
vi.mock('@/api/mobileRework', async () => ({
  ...await vi.importActual<typeof import('@/api/mobileRework')>('@/api/mobileRework'),
  getReworkRecord: mocks.rework
}))
vi.mock('@/api/mobileOutbound', async () => ({
  ...await vi.importActual<typeof import('@/api/mobileOutbound')>('@/api/mobileOutbound'),
  getProductOutboundPage: mocks.outbounds, getProductOutbound: mocks.outbound,
  getDeliverySignoffPage: mocks.signoffs, getDeliverySignoff: mocks.signoff
}))

const slotStub = { template: '<div><slot /></div>' }
const mountPage = (page: Component) => mount(page, { global: { stubs: {
  VanButton: { template: '<button><slot /></button>' },
  VanNavBar: true, VanIcon: true, VanLoading: slotStub, VanEmpty: true,
  VanTag: slotStub, VanList: slotStub, VanForm: slotStub, VanField: true,
  CustomFieldsEditor: true, FileUploadField: true, ProjectSelectField: true
} } })

describe('MAT-039/044/045 H5 quality and delivery read-only display', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    window.localStorage.clear()
    mocks.route.query = {}
    mocks.handovers.mockResolvedValue({ list: [], total: 0 })
    mocks.applications.mockResolvedValue({ list: [], total: 0 })
    mocks.capacities.mockResolvedValue([])
    mocks.outbounds.mockResolvedValue({ list: [], total: 0 })
    mocks.signoffs.mockResolvedValue({ list: [], total: 0 })
  })

  it('keeps both handover rounds and renders actual people, tasks, times and opinions without IDs', async () => {
    mocks.handovers.mockResolvedValue({ total: 2, list: [
      { id: '91001', projectId: '92001', projectName: '检修项目', previousTaskId: '93001',
        previousTaskName: '拆解', nextTaskId: '93002', nextTaskName: '检测', reviewRound: 1,
        status: 'rejected', submittedBy: '94001', submittedByName: '王工',
        submittedAt: [2026, 8, 30, 9, 5, 6], reviewerUserId: '94002', reviewerUserName: '李工',
        reviewedAt: [2026, 8, 30, 10, 6, 7], rejectReason: '补充检查照片' },
      { id: '91002', projectId: '92001', projectName: '检修项目', previousTaskId: '93001',
        previousTaskName: '拆解', nextTaskId: '93002', nextTaskName: '检测', reviewRound: 2,
        status: 'approved', submittedBy: '94001', submittedByName: '王工',
        submittedAt: '2026/08/31 08:09:10', reviewerUserId: '94002', reviewerUserName: '李工',
        reviewedAt: '2026-08-31T09:10:11', reviewRemark: '检查通过' }
    ] })
    const page = mountPage(ProcessHandoverReviewPage)
    await flushPromises()
    expect(page.findAll('.review-card')).toHaveLength(2)
    for (const value of ['第 1 轮', '第 2 轮', '拆解', '检测', '王工', '李工', '已驳回', '已通过',
      '2026-08-30 10:06:07', '2026-08-31 09:10:11', '补充检查照片', '检查通过']) {
      expect(page.text()).toContain(value)
    }
    expect(page.text()).not.toMatch(/91001|93001|94001|94002/)
    page.unmount()
  })

  it('shows unavailable names and invalid dates explicitly instead of IDs or internal states', async () => {
    mocks.handovers.mockResolvedValue({ total: 1, list: [{
      id: '91001', projectId: '92001', previousTaskId: '93001', nextTaskId: '93002',
      reviewRound: 1, status: 'future_state', reviewerUserId: '94002', submittedAt: 'invalid'
    }] })
    const page = mountPage(ProcessHandoverReviewPage)
    await flushPromises()
    expect(page.text()).toContain('名称不可用')
    expect(page.text()).toContain('日期异常')
    expect(page.text()).toContain('未知状态')
    expect(page.get('.status-pill').attributes('data-tone')).toBe('warning')
    expect(page.text()).not.toMatch(/93001|94002|future_state|invalid/)
    page.unmount()
  })

  it.each(['approved', 'rejected'])('keeps missing reviewer, time and opinion visible for %s handovers', async (status) => {
    mocks.handovers.mockResolvedValue({ total: 1, list: [{
      id: '91001', projectId: '92001', projectName: '检修项目', previousTaskId: '93001',
      previousTaskName: '拆解', nextTaskId: '93002', nextTaskName: '检测', reviewRound: 1,
      status, submittedByName: '王工', submittedAt: '2026-08-31T08:09:10'
    }] })
    const page = mountPage(ProcessHandoverReviewPage)
    await flushPromises()
    const facts = Object.fromEntries(page.findAll('.review-facts > div').map(fact => [fact.get('dt').text(), fact.get('dd').text()]))
    expect(facts['审核人']).toBe('未记录')
    expect(facts['审核时间']).toBe('未记录')
    expect(page.get('.result-note').text()).toContain(status === 'rejected' ? '驳回原因' : '审核意见')
    expect(page.get('.result-note p').text()).toBe('未记录')
    expect(page.find('.review-actions').exists()).toBe(false)
    page.unmount()
  })

  it('identifies the pending reviewer without fabricating an audit time or opinion', async () => {
    mocks.handovers.mockResolvedValue({ total: 1, list: [{
      id: '91001', projectId: '92001', projectName: '检修项目', previousTaskId: '93001',
      previousTaskName: '拆解', nextTaskId: '93002', nextTaskName: '检测', reviewRound: 1,
      status: 'pending', reviewerUserId: '94002', reviewerUserName: '李工', submittedAt: '2026-08-31T08:09:10'
    }] })
    const page = mountPage(ProcessHandoverReviewPage)
    await flushPromises()
    const facts = Object.fromEntries(page.findAll('.review-facts > div').map(fact => [fact.get('dt').text(), fact.get('dd').text()]))
    expect(facts['待审核人']).toBe('李工')
    expect(facts).not.toHaveProperty('审核时间')
    expect(page.find('.result-note').exists()).toBe(false)
    expect(page.find('.review-actions').exists()).toBe(true)
    page.unmount()
  })

  it('renders acceptance application facts from persistence without claiming a BPM process', async () => {
    storePermissions(['project:acceptance-application:query'])
    mocks.applications.mockResolvedValue({ total: 1, list: [{
      id: '91001', acceptanceNo: 'YS-SQ-08', processTaskId: '93001', processName: '总装',
      status: 'wait_inbound', acceptanceType: 'reinspection', batchQty: '5', roundNo: 2,
      sourceAcceptanceId: '95001', sourceAcceptanceNo: 'YS-01', reworkId: '96001', reworkNo: 'FG-01',
      acceptanceRecordId: '95002', acceptanceRecordNo: 'YS-02', applicantUserId: '94001',
      applicantUserName: '申请员工', applyTime: [2026, 8, 30, 8, 9, 10], inspectorUserId: '94002',
      inspectorUserName: '验收员工', inspectTime: [2026, 8, 31, 10, 11, 12], result: 'qualified',
      problemDesc: '尺寸已复核', remark: '二轮验收'
    }] })
    const page = mountPage(AcceptanceApplicationPage)
    await flushPromises()
    for (const value of ['总装', 'YS-SQ-08', 'YS-01', 'FG-01', 'YS-02', '申请员工', '验收员工',
      '2026-08-30 08:09:10', '2026-08-31 10:11:12', '合格', '尺寸已复核']) {
      expect(page.text()).toContain(value)
    }
    expect(page.text()).not.toMatch(/93001|94001|94002|95001|96001|审批流程已发起/)
    page.unmount()
  })

  it('formats inbound batch dates without changing the selected acceptance ID', async () => {
    mocks.route.query = { projectId: '92001' }
    mocks.capacities.mockResolvedValue([{ projectName: '检修项目', acceptanceRecordId: '95001',
      acceptanceNo: 'YS-01', acceptanceDate: [2026, 8, 31], acceptanceType: 'initial',
      qualifiedQty: '5', inboundQty: '1', availableQty: '4' }])
    const page = mountPage(AcceptanceInboundPage)
    await flushPromises()
    expect(page.get('.capacity-card').text()).toContain('2026-08-31')
    expect(page.get('.capacity-card').attributes('aria-pressed')).toBe('true')
    expect(mocks.capacities).toHaveBeenCalledWith('92001')
    page.unmount()
  })

  it('shows outbound material names and real confirmation facts', async () => {
    const record = { id: '97001', outboundNo: 'CK-01', projectId: '92001', projectName: '检修项目',
      outboundDate: [2026, 8, 31], status: 'confirmed', confirmUserId: '94001', confirmUserName: '仓管员',
      confirmTime: [2026, 8, 31, 8, 9, 10], createTime: '2026/08/30 07:08:09', items: [
        { id: '97101', materialId: '98001', productName: '', materialName: '成品轴', qty: '1' }
      ] }
    mocks.outbounds.mockResolvedValue({ list: [record], total: 1 })
    mocks.outbound.mockResolvedValue(record)
    const page = mountPage(ProductOutboundPage)
    await flushPromises()
    await page.get('button[aria-label="查看CK-01详情"]').trigger('click')
    await flushPromises()
    const detail = page.get('[aria-label="出库详情"]').text()
    for (const value of ['成品轴', '仓管员', '2026-08-31 08:09:10', '2026-08-30 07:08:09']) {
      expect(detail).toContain(value)
    }
    expect(detail).not.toMatch(/98001|94001/)
    page.unmount()
  })

  it.each([
    ['confirmed', '已确认'], ['delivered', '已送达'], ['signed', '已签收'], ['reversed', '已冲销']
  ])('keeps missing confirmation facts explicit for %s outbounds', async (status, label) => {
    const record = { id: '97001', outboundNo: 'CK-01', projectId: '92001',
      outboundDate: '2026-08-31', status, items: [] }
    mocks.outbounds.mockResolvedValue({ list: [record], total: 1 })
    mocks.outbound.mockResolvedValue(record)
    const page = mountPage(ProductOutboundPage)
    await flushPromises()
    await page.get('button[aria-label="查看CK-01详情"]').trigger('click')
    await flushPromises()
    const section = page.get('[aria-label="出库确认记录"]')
    const facts = Object.fromEntries(section.findAll('dl > div').map(fact => [fact.get('dt').text(), fact.get('dd').text()]))
    expect(facts['单据状态']).toBe(label)
    expect(facts['确认人']).toBe('未记录')
    expect(facts['确认时间']).toBe('未记录')
    expect(facts['确认意见']).toBe('未提供确认意见')
    expect(section.text()).not.toContain('暂无')
    page.unmount()
  })

  it('does not fabricate confirmation history for an unconfirmed draft', async () => {
    const record = { id: '97001', outboundNo: 'CK-01', projectId: '92001',
      outboundDate: '2026-08-31', status: 'draft', items: [] }
    mocks.outbounds.mockResolvedValue({ list: [record], total: 1 })
    mocks.outbound.mockResolvedValue(record)
    const page = mountPage(ProductOutboundPage)
    await flushPromises()
    await page.get('button[aria-label="查看CK-01详情"]').trigger('click')
    await flushPromises()
    const section = page.get('[aria-label="出库确认记录"]')
    expect(section.text()).toContain('尚未确认出库')
    expect(section.find('dl').exists()).toBe(false)
    page.unmount()
  })

  it('formats signoff dates and displays the outbound number without treating the customer as an operator', async () => {
    const record = { id: '99001', signoffNo: 'QS-01', projectId: '92001', outboundId: '97001',
      outboundNo: 'CK-01', signoffUser: '客户张先生', signoffDate: [2026, 8, 31], status: 'signed',
      warrantyStartDate: '2026/08/31', warrantyEndDate: 'bad-date' }
    mocks.signoffs.mockResolvedValue({ list: [record], total: 1 })
    mocks.signoff.mockResolvedValue(record)
    const page = mountPage(DeliverySignoffPage)
    await flushPromises()
    await page.get('button[aria-label="查看QS-01签收详情"]').trigger('click')
    await flushPromises()
    const detail = page.get('[aria-label="签收详情"]').text()
    expect(detail).toContain('CK-01')
    expect(detail).toContain('2026-08-31')
    expect(detail).toContain('日期异常')
    expect(detail).toContain('暂无系统确认记录')
    expect(detail).not.toContain('97001')
    page.unmount()
  })

  it('resolves reinspection references using existing readable APIs with the original IDs', async () => {
    storePermissions(['project:acceptance-record:query', 'project:rework-record:query'])
    mocks.route.query = { projectId: '92001', acceptanceType: 'reinspection', sourceAcceptanceId: '95001', reworkId: '96001' }
    mocks.acceptance.mockResolvedValue({ id: '95001', acceptanceNo: 'YS-01', projectId: '92001', projectName: '检修项目' })
    mocks.rework.mockResolvedValue({ id: '96001', reworkNo: 'FG-01', projectId: '92001' })
    const page = mountPage(BatchAcceptancePage)
    await flushPromises()
    expect(mocks.acceptance).toHaveBeenCalledWith('95001')
    expect(mocks.rework).toHaveBeenCalledWith('96001')
    expect(page.get('.source-facts').text()).toContain('YS-01')
    expect(page.get('.source-facts').text()).toContain('FG-01')
    expect(page.get('.source-facts').text()).not.toMatch(/95001|96001/)
    page.unmount()
  })

  it('preserves each signoff log status, operator and reason rather than copying the current document status', async () => {
    const record = { id: '99001', signoffNo: 'QS-01', projectId: '92001', outboundId: '97001',
      outboundNo: 'CK-01', signoffUser: '客户张先生', signoffDate: '2026-08-31', status: 'signed',
      reviewRecords: [
        { actionName: '登记签收', status: 'pending', operatorUserName: '登记员工', operateTime: [2026, 8, 30, 8, 9, 10], reason: '等待客户核验' },
        { actionName: '确认签收', status: 'signed', operatorUserName: '确认员工', operateTime: [2026, 8, 31, 9, 10, 11], reason: '附件已核对' }
      ] }
    mocks.signoffs.mockResolvedValue({ list: [record], total: 1 })
    mocks.signoff.mockResolvedValue(record)
    const page = mountPage(DeliverySignoffPage)
    await flushPromises()
    await page.get('button[aria-label="查看QS-01签收详情"]').trigger('click')
    await flushPromises()
    const records = page.findAll('[data-testid="signoff-review-record"]')
    expect(records).toHaveLength(2)
    expect(records[0].text()).toContain('待签收')
    expect(records[0].text()).toContain('登记员工')
    expect(records[1].text()).toContain('确认员工')
    expect(records[1].text()).toContain('2026-08-31 09:10:11')
    expect(records[1].text()).toContain('附件已核对')
    expect(records[1].text()).not.toContain('客户张先生')
    page.unmount()
  })

  it('keeps missing query permissions explicit and offers retry after a source read failure', async () => {
    mocks.route.query = { projectId: '92001', acceptanceType: 'reinspection', sourceAcceptanceId: '95001', reworkId: '96001' }
    const restricted = mountPage(BatchAcceptancePage)
    await flushPromises()
    expect(mocks.acceptance).not.toHaveBeenCalled()
    expect(restricted.get('.source-facts').text()).toContain('名称不可用')
    restricted.unmount()

    storePermissions(['project:acceptance-record:query', 'project:rework-record:query'])
    mocks.acceptance.mockRejectedValueOnce(new Error('来源读取失败')).mockResolvedValue({ id: '95001', acceptanceNo: 'YS-01', projectId: '92001' })
    mocks.rework.mockResolvedValue({ id: '96001', reworkNo: 'FG-01', projectId: '92001' })
    const page = mountPage(BatchAcceptancePage)
    await flushPromises()
    expect(page.get('[data-testid="batch-source-error"]').text()).toContain('来源读取失败')
    await page.get('[data-testid="batch-source-error"] button').trigger('click')
    await flushPromises()
    expect(page.find('[data-testid="batch-source-error"]').exists()).toBe(false)
    expect(page.get('.source-facts').text()).toContain('YS-01')
    page.unmount()
  })
})
