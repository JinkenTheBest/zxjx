import { flushPromises, mount } from '@vue/test-utils'
import { defineComponent } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Vant from 'vant'
import WorkReportListPage from '@/views/WorkReportListPage.vue'
import MyProcessPage from '@/views/MyProcessPage.vue'
import ProcessDetailPage from '@/views/ProcessDetailPage.vue'
import ReworkPage from '@/views/ReworkPage.vue'
import ContractListPage from '@/views/ContractListPage.vue'
import ContractDetailPage from '@/views/ContractDetailPage.vue'
import AiInsightsPage from '@/views/AiInsightsPage.vue'
import { PERMISSIONS_KEY } from '@/utils/permissions'

const api = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn() }))
const navigation = vi.hoisted(() => ({ push: vi.fn(), back: vi.fn(), query: { id: '9007199254740993' } }))
vi.mock('@/utils/request', () => ({ request: api }))
vi.mock('vue-router', () => ({ useRouter: () => navigation, useRoute: () => ({ query: navigation.query }) }))

const global = {
  plugins: [Vant],
  stubs: {
    BottomTabs: true, ProjectSelectField: true, FileUploadField: true, CustomFieldsEditor: true,
    VanNavBar: true, VanCircle: { template: '<div><slot /></div>' },
    VanList: defineComponent({ emits: ['load'], mounted() { this.$emit('load') }, template: '<div><slot /></div>' }),
    VanPullRefresh: { template: '<div><slot /></div>' },
    VanCollapse: { template: '<div><slot /></div>' },
    VanCollapseItem: { template: '<div><slot /></div>' }
  }
}

const task = {
  id: '9007199254740993', projectId: '9007199254740994', projectName: '维修项目', projectCode: 'XM-001',
  processCode: 'GX-001', processName: '拆检', ownerUserId: '9007199254740995', ownerUserName: '王师傅',
  ownerDeptId: '9007199254740996', ownerDeptName: '维修部', progressPercent: '50', weightPercent: '20',
  status: 'pending_review', planStartDate: [2026, 8, 30], planFinishDate: '2026/08/31',
  startTime: [2026, 8, 31, 9, 8, 7], finishTime: 'invalid-time'
}

const contract = {
  id: '9007199254740993', contractNo: 'HT-001', status: 'active', projectIds: ['9007199254740994'],
  projectNames: { '9007199254740994': '维修项目' }, attachmentUrls: [], remark: 'Keep this English note',
  createTime: [2026, 8, 30, 10, 11, 12], updateTime: '2026/08/31 12:13:14'
}

describe('MAT-039/044 U other business readonly display', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    localStorage.setItem(PERMISSIONS_KEY, JSON.stringify(['project:work-report:update']))
  })

  it('shows report process and employee names, keeps the original edit IDs and reports bad dates', async () => {
    const report = {
      id: '9007199254740997', projectId: task.projectId, projectName: task.projectName,
      processTaskId: task.id, processName: task.processName, reportUserId: task.ownerUserId,
      reportUserName: task.ownerUserName, reportDeptId: task.ownerDeptId, reportDeptName: task.ownerDeptName,
      reportDate: [2026, 8, 31], workHours: '2.50', progressPercent: '50', reportContent: 'English work note', status: 'normal'
    }
    api.get.mockImplementation(({ url }) => Promise.resolve(url.includes('my-led-simple-list') ? [] : {
      list: [report, { ...report, id: '9007199254740998', processName: '', reportUserName: '', reportDeptName: '', reportDate: 'invalid-date', status: 'future_status' }], total: 2
    }))
    const wrapper = mount(WorkReportListPage, { global })
    await flushPromises()
    const text = wrapper.get('.report-card').text()
    for (const value of ['拆检', '王师傅', '维修部', '2026-08-31', '2.50', 'English work note']) expect(text).toContain(value)
    expect(wrapper.text()).not.toContain('900719925474099')
    expect(wrapper.text()).not.toContain('future_status')
    expect(wrapper.text()).toContain('名称不可用')
    expect(wrapper.text()).toContain('日期异常')
    await wrapper.get('[data-testid="work-report-edit-9007199254740997"]').trigger('click')
    expect(navigation.push).toHaveBeenCalledWith({ path: '/work-report/create', query: {
      reportId: report.id, processTaskId: task.id, progressPercent: '50'
    } })
  })

  it('formats process list dates and keeps IDs out of accessible action labels', async () => {
    api.get.mockResolvedValue({ list: [task, { ...task, id: '9007199254740997', status: 'future_status', planFinishDate: '2026/02/30' }], total: 2 })
    const wrapper = mount(MyProcessPage, { global })
    await flushPromises()
    expect(wrapper.text()).toContain('2026-08-31')
    expect(wrapper.text()).toContain('日期异常')
    expect(wrapper.text()).toContain('未知状态')
    expect(wrapper.text()).not.toContain('future_status')
    expect(wrapper.findAll('[aria-label]').map(node => node.attributes('aria-label')).join(' ')).not.toContain(task.id)
    await wrapper.get('.process-card').trigger('click')
    expect(navigation.push).toHaveBeenCalledWith({ path: '/processes/detail', query: { id: task.id } })
  })

  it('shows pending review and date-time precision on process details without fake valid dates', async () => {
    api.get.mockResolvedValue(task)
    const wrapper = mount(ProcessDetailPage, { global })
    await flushPromises()
    for (const value of ['待交接审核', '2026-08-30', '2026-08-31', '2026-08-31 09:08:07', '日期异常']) expect(wrapper.text()).toContain(value)
    expect(wrapper.text()).not.toContain('pending_review')
    expect(wrapper.text()).not.toContain(task.id)
  })

  it('retains rework acceptance relationships by business number and exact reinspection query IDs', async () => {
    const record = {
      id: task.id, projectId: task.projectId, projectName: task.projectName, reworkNo: 'FG-001',
      acceptanceId: '9007199254740998', acceptanceNo: 'YS-001', verifyAcceptanceId: '9007199254740999', verifyAcceptanceNo: 'YS-002',
      roundNo: 1, status: 'pending_recheck', reason: '自由文本 reason', requirement: '整改',
      startTime: [2026, 8, 31, 9, 8, 7], finishTime: 'invalid-time'
    }
    api.get.mockResolvedValue({ list: [record], total: 1 })
    const wrapper = mount(ReworkPage, { global })
    await flushPromises()
    for (const value of ['YS-001', 'YS-002', '2026-08-31 09:08:07', '日期异常', '自由文本 reason']) expect(wrapper.text()).toContain(value)
    expect(wrapper.text()).not.toContain('900719925474099')
    await wrapper.get('[aria-label="进入复验FG-001"]').trigger('click')
    expect(navigation.push).toHaveBeenCalledWith({ path: '/acceptance/batch', query: {
      projectId: record.projectId, sourceAcceptanceId: record.acceptanceId, reworkId: record.id, acceptanceType: 'reinspection'
    } })
  })

  it('hides contract primary keys and does not label an unknown status as voided', async () => {
    api.get.mockResolvedValue({ list: [{ ...contract, status: 'future_status' }], total: 1 })
    const wrapper = mount(ContractListPage, { global })
    await flushPromises()
    expect(wrapper.get('.contract-card').text()).toContain('HT-001')
    expect(wrapper.get('.contract-card').text()).toContain('未知状态')
    expect(wrapper.get('.contract-card').text()).not.toContain(contract.id)
    expect(wrapper.get('.contract-card').text()).not.toContain('future_status')
  })

  it.each(['future_status', ''])('renders unknown rework status %j with a valid visual tone', async (status) => {
    api.get.mockResolvedValue({ list: [{ id: task.id, projectId: task.projectId, projectName: task.projectName,
      reworkNo: 'FG-UNKNOWN', acceptanceId: '9007199254740998', acceptanceNo: 'YS-001',
      roundNo: 1, status, reason: '原因', requirement: '整改要求' }], total: 1 })
    const wrapper = mount(ReworkPage, { global })
    await flushPromises()
    expect(wrapper.get('.status-pill').text()).toBe('未知状态')
    expect(wrapper.get('.status-pill').attributes('data-tone')).toBe('warning')
    expect(wrapper.find('.rework-actions').exists()).toBe(false)
    expect(api.post).not.toHaveBeenCalled()
  })

  it('keeps contract names and remarks while formatting creation and update times', async () => {
    api.get.mockResolvedValue(contract)
    const wrapper = mount(ContractDetailPage, { global })
    await flushPromises()
    for (const value of ['HT-001', '维修项目', 'Keep this English note', '2026-08-30 10:11:12', '2026-08-31 12:13:14']) expect(wrapper.text()).toContain(value)
    expect(wrapper.text()).not.toContain(contract.id)
    expect(wrapper.text()).not.toContain(task.projectId)
  })

  it('renders AI names and known enums/dates without leaking nested IDs or changing free text or feedback IDs', async () => {
    api.get.mockResolvedValue({ latestAnalysisTime: [2026, 8, 31, 9, 8, 7], insightList: [{
      resultId: task.id, taskId: 'task-private', bizType: 'cost_apply', bizId: 'biz-private', riskLevel: 'future_risk',
      summary: 'English summary', analysisTime: 'bad-date', resultJson: { riskLevel: 'high', suggestions: ['keep English'],
        findings: [{ type: 'future_type', riskLevel: 'high' }],
        appliedRules: [{ ruleName: '成本阈值', ruleType: 'threshold', applied: false, reason: 'unsupportedRuleType' }] },
      evidenceJson: { projectId: 'project-private', projectName: '12345', costType: 'labor', approvalStatus: 'future_status',
        sources: [{ sourceType: 'work_report', costType: 'labor', sourceId: 'source-private' }],
        expenseApplications: [{ costApplyId: 'missing-private' }], remark: 'work_report is free text' }
    }] })
    const wrapper = mount(AiInsightsPage, { global })
    await flushPromises()
    for (const value of ['费用申请', 'English summary', 'keep English', '12345', '报工', '人工', '2026-08-31 09:08:07', '日期异常', 'work_report is free text', '名称不可用', '阈值规则', '不支持的规则类型', '未知类型', '未知状态']) expect(wrapper.text()).toContain(value)
    expect(wrapper.text()).not.toContain('private')
    expect(wrapper.text()).not.toContain('future_risk')
    expect(wrapper.text()).not.toContain('future_type')
    expect(wrapper.text()).not.toContain('future_status')
    expect(wrapper.text()).not.toContain('2026,8,31')
    await wrapper.get('.feedback-button--primary').trigger('click')
    expect(api.post).toHaveBeenCalledWith({ url: '/project/ai/feedback', data: { resultId: task.id, feedbackType: 'adopt', feedbackContent: 'mobile-h5' } })
  })

  it('translates only defined AI paths while preserving same-named fields in free nested objects', async () => {
    const free = { type: 'inventory_shortage', bizType: 'PRODUCT_OUTBOUND', sourceType: 'work_report',
      status: 'producing', approvalStatus: 'approved', riskLevel: 'high', ruleType: 'threshold',
      reportCode: 'cost_structure', costType: 'labor', bizDate: '2026/08/31', createTime: 'not-a-date',
      reason: 'unsupportedRuleType' }
    api.get.mockResolvedValue({ insightList: [{ resultId: task.id, bizType: 'project', summary: '自由字段',
      resultJson: { custom: { ...free, appliedRules: [free], findings: [free] } },
      evidenceJson: { free: { ...free, sources: [free], rows: [free] },
        items: [{ materialId: 'material-private', materialName: '螺栓' }],
        status: 'producing', planFinishDate: '2026/08/31' } }] })
    const wrapper = mount(AiInsightsPage, { global })
    await flushPromises()
    const values = wrapper.findAll('.readable-fields strong').map(node => node.text())
    for (const value of Object.values(free)) expect(values).toContain(value)
    expect(values).toContain('生产中')
    expect(values).toContain('2026-08-31')
    expect(values).toContain('螺栓')
    expect(wrapper.text()).not.toContain('material-private')
  })

  it.each([
    ['inventory_shortage', '库存缺货'], ['inventory_backlog', '库存积压'],
    ['inventory_low_stock', '库存低于安全库存'], ['inventory_frequent_outbound', '近期频繁出库'],
    ['project_cost_rate_medium', '项目成本率需关注'], ['material_cost_rate_high', '材料成本率偏高'],
    ['material_cost_rate_medium', '材料成本率需关注'], ['expense_amount_high', '费用金额偏高'],
    ['expense_amount_medium', '费用金额需关注']
  ])('renders actual analyzer finding %s as %s', async (type, label) => {
    api.get.mockResolvedValue({ insightList: [{ resultId: task.id, bizType: 'inventory', summary: '分析',
      resultJson: { findings: [{ type, title: 'Keep English title', description: 'Keep English description' }] } }] })
    const wrapper = mount(AiInsightsPage, { global })
    await flushPromises()
    expect(wrapper.get('.readable-fields').text()).toContain(label)
    expect(wrapper.get('.readable-fields').text()).not.toContain(type)
    expect(wrapper.text()).toContain('Keep English title')
    expect(wrapper.text()).toContain('Keep English description')
  })

  it('formats known legacy inventory and report evidence paths without exposing technical IDs', async () => {
    api.get.mockResolvedValue({ insightList: [{ resultId: task.id, bizType: 'report', summary: '依据',
      resultJson: { metrics: { reportCode: 'cost_structure', reportBizId: 'report-private' },
        findings: [{ type: 'report_summary_generated', evidence: { reportCode: 'cost_structure' } },
          { type: 'inventory_backlog', evidence: { latestOutboundTime: [2026, 8, 31, 9, 8, 7] } }] },
      evidenceJson: { recentOutboundLedgers: [{ ledgerId: 'ledger-private', bizType: 'PRODUCT_OUTBOUND',
        bizId: 'biz-private', createTime: 'bad-date' }], rows: [{ bizDate: '2026/08/31' }] } }] })
    const wrapper = mount(AiInsightsPage, { global })
    await flushPromises()
    for (const value of ['成本结构报表', '成品出库', '2026-08-31 09:08:07', '2026-08-31', '日期异常']) expect(wrapper.text()).toContain(value)
    expect(wrapper.text()).not.toContain('private')
    expect(wrapper.text()).not.toContain('cost_structure')
    expect(wrapper.text()).not.toContain('PRODUCT_OUTBOUND')
  })

  it.each([
    ['PRODUCT_INBOUND', '成品入库'], ['PRODUCT_OUTBOUND', '成品出库'], ['MATERIAL_REQUISITION', '领料申请'],
    ['OUTSOURCING_ISSUE', '外协发料'], ['OUTSOURCING_RECEIPT', '外协收货'], ['OUTSOURCING_RECONCILIATION', '外协对账'],
    ['product_outbound', '成品出库'], ['outsourcing_issue', '外协发料'], ['future_source', '未知类型']
  ])('renders persisted inventory business type %s as %s', async (bizType, label) => {
    api.get.mockResolvedValue({ insightList: [{ resultId: task.id, bizType: 'inventory', summary: '库存核对',
      evidenceJson: { sources: [{ bizType, bizId: 'private-source' }] } }] })
    const wrapper = mount(AiInsightsPage, { global })
    await flushPromises()
    expect(wrapper.get('.readable-fields').text()).toContain(label)
    expect(wrapper.get('.readable-fields').text()).not.toContain(bizType)
    expect(wrapper.text()).not.toContain('private-source')
  })

  it.each(['cost_structure', 'expense'])('renders the real composite snapshot report %s paths', async (reportCode) => {
    const sources = [{ sourceType: 'work_report', sourceId: 'private-work-report', costType: 'labor', amount: '0', workHours: '8' },
      { sourceType: 'outsourcing_reconciliation', sourceId: 'private-reconciliation', costType: 'outsourcing_service', amount: '100', workHours: '0' }]
    api.get.mockResolvedValue({ insightList: [{ resultId: task.id, bizType: 'report', summary: '复合快照',
      resultJson: { reports: { [reportCode]: { summary: 'Keep English snapshot summary', metrics: { visibleProjectCount: 1 },
        findings: [{ type: 'expense_amount_high', riskLevel: 'high', title: 'Keep English title',
          description: 'Keep English description', evidence: { costApplyId: 'private-apply', applyNo: 'FY-001', costType: 'expense' } }],
        sources, appliedRules: [] } } }, evidenceJson: { reports: { [reportCode]: { rows: sources } } } }] })
    const wrapper = mount(AiInsightsPage, { global })
    await flushPromises()
    const panels = wrapper.findAll('.readable-fields')
    for (const panel of panels) {
      for (const label of ['报工', '人工', '外协对账', '外协服务费']) expect(panel.text()).toContain(label)
      for (const code of ['work_report', 'labor', 'outsourcing_reconciliation', 'outsourcing_service', 'private-']) expect(panel.text()).not.toContain(code)
    }
    for (const label of ['费用金额偏高', '高风险', 'FY-001', 'Keep English title', 'Keep English description', 'Keep English snapshot summary']) expect(panels[0].text()).toContain(label)
    expect(panels[0].text()).not.toContain('expense_amount_high')
    expect(api.post).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('renders project snapshot row statuses using the project status dictionary', async () => {
    api.get.mockResolvedValue({ insightList: [{ resultId: task.id, bizType: 'report', summary: '项目汇总',
      evidenceJson: { reports: { project_progress: { rows: [
        { projectId: 'private-project', projectName: '维修项目', status: 'producing', progressPercent: '50', workHours: '8' },
        { projectId: 'private-future', projectName: '待核实项目', status: 'future_status', progressPercent: '0', workHours: '0' }
      ] } } } }] })
    const wrapper = mount(AiInsightsPage, { global })
    await flushPromises()
    for (const text of ['维修项目', '生产中', '未知状态']) expect(wrapper.text()).toContain(text)
    for (const text of ['producing', 'future_status', 'private-']) expect(wrapper.text()).not.toContain(text)
    wrapper.unmount()
  })

  it.each([
    ['SUCCESS', '生成成功', null, null],
    ['DEGRADED', '建议暂不可用', 'AI_MANAGEMENT_SUGGESTION_UNAVAILABLE', '管理建议暂不可用'],
    ['future_status', '未知状态', 'future_failure', '未知异常']
  ])('renders the management snapshot status %s using its own status domain', async (status, label, failureCode, failureLabel) => {
    api.get.mockResolvedValue({ insightList: [{ resultId: task.id, bizType: 'report', summary: '管理建议',
      resultJson: { reports: { 'management-advice': { status, failureCode, suggestions: [] } } } }] })
    const wrapper = mount(AiInsightsPage, { global })
    await flushPromises()
    const values = wrapper.findAll('.readable-fields strong').map(node => node.text())
    expect(values).toContain(label)
    expect(values).not.toContain(status)
    if (failureCode) {
      expect(values).toContain(failureLabel)
      expect(values).not.toContain(failureCode)
    }
    wrapper.unmount()
  })

  it('translates fixed management actions while keeping priority and advice free text', async () => {
      api.get.mockResolvedValue({ insightList: [{ resultId: task.id, bizType: 'report', summary: '管理建议',
        resultJson: { reports: { 'management-advice': { status: 'SUCCESS', failureCode: null,
          suggestions: ['REVIEW_PROGRESS', 'REVIEW_COST', 'REVIEW_MATERIAL', 'REVIEW_INVENTORY', 'REVIEW_REPORT', 'future_action'].map(actionCode =>
            ({ actionCode, priority: 'high priority free text', text: 'REVIEW_COST is user-facing advice text' })) } } } }] })
      const wrapper = mount(AiInsightsPage, { global })
      await flushPromises()
      const values = wrapper.findAll('.readable-fields strong').map(node => node.text())
      for (const expected of ['生成成功', '复核进度', '复核成本', '复核物料', '复核库存', '复核报表', '未知建议类型',
        'high priority free text', 'REVIEW_COST is user-facing advice text']) expect(values).toContain(expected)
      for (const code of ['REVIEW_PROGRESS', 'REVIEW_COST', 'future_action']) expect(values).not.toContain(code)
      wrapper.unmount()
  })

  it('does not interpret custom reports or arbitrary same-named descendants as snapshot schema', async () => {
    const freeSource = { sourceType: 'work_report', costType: 'labor', type: 'expense_amount_high', riskLevel: 'high' }
    const freeManagement = { status: 'SUCCESS', failureCode: 'AI_MANAGEMENT_SUGGESTION_UNAVAILABLE', actionCode: 'REVIEW_COST' }
    api.get.mockResolvedValue({ insightList: [{ resultId: task.id, bizType: 'report', summary: '自由对象',
      resultJson: { custom: { reports: { cost_structure: { sources: [freeSource] }, 'management-advice': freeManagement } },
        reports: { custom_report: { sources: [freeSource], findings: [freeSource] },
          cost_structure: { custom: { sources: [freeSource], findings: [freeSource] } },
          'management-advice': { custom: freeManagement } } },
      evidenceJson: { custom: { reports: { expense: { rows: [freeSource] } } },
        reports: { expense: { custom: { rows: [freeSource] } }, project_progress: { custom: { rows: [{ status: 'producing' }] } } } } }] })
    const wrapper = mount(AiInsightsPage, { global })
    await flushPromises()
    const values = wrapper.findAll('.readable-fields strong').map(node => node.text())
    for (const value of [...Object.values(freeSource), ...Object.values(freeManagement), 'producing']) expect(values).toContain(value)
    for (const translated of ['报工', '人工', '费用金额偏高', '高风险', '生成成功', '管理建议暂不可用', '复核成本', '生产中']) expect(values).not.toContain(translated)
    wrapper.unmount()
  })

  it.each([
    ['project-progress', '项目进度报表'], ['project-status', '项目状态报表'], ['project-rank', '项目排行报表'],
    ['profit-rank', '利润排行报表'], ['work-hours', '工时报表'], ['material', '领料统计报表'], ['expense', '费用统计报表'],
    ['cost_structure', '成本结构报表'], ['cost-structure', '成本结构报表'], ['receipt-trend', '回款趋势报表'],
    ['overdue-projects', '逾期项目报表'], ['warning-list', '库存预警报表'], ['rework-stats', '返工统计报表'],
    ['capacity-stats', '产能统计报表'], ['customer-trend', '客户趋势报表'], ['monthly-cutoff', '月度25日快照'],
    ['future-report', '未知报表']
  ])('renders report catalog code %s as %s without translating free text', async (reportCode, label) => {
    api.get.mockResolvedValue({ insightList: [{ resultId: task.id, bizType: 'report', summary: 'cost_structure remains free text',
      evidenceJson: { reportCode } }] })
    const wrapper = mount(AiInsightsPage, { global })
    await flushPromises()
    expect(wrapper.get('.readable-fields').text()).toContain(label)
    expect(wrapper.get('.readable-fields').text()).not.toContain(reportCode)
    expect(wrapper.get('.insight-head h3').text()).toBe('cost_structure remains free text')
  })
})
