import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ApprovalTracePanel from '@/components/ApprovalTracePanel.vue'
import type { ApprovalTrace } from '@/api/approvalTrace'

const api = vi.hoisted(() => ({ get: vi.fn() }))
vi.mock('@/utils/request', () => ({ request: api }))

const trace = (name = '部门审批'): ApprovalTrace => ({
  started: true, sourceType: 'cost_apply', sourceNo: 'FY-001', status: 1,
  activityNodes: [{
    id: 'node-private', name, nodeType: 11, status: 1, startTime: [2026, 8, 31, 9, 5, 2],
    candidateUsers: [{ id: 'candidate-private', nickname: '候选王工' }],
    tasks: [
      { id: 'task-private', status: 2, assigneeUser: { nickname: '李工' }, reason: '材料齐全', attachments: ['/files/review.pdf'] },
      { id: 'task-private-2', status: 1, ownerUser: { nickname: '张工' }, assigneeUser: { nickname: '赵工' } }
    ]
  }, { name: '财务会签', nodeType: 11, status: 1, tasks: [{ status: 1 }] },
  { name: '后续确认', nodeType: 11, status: -1, candidateUsers: [{ nickname: '陈工' }] }]
})

const mountPanel = (props: Record<string, unknown> = {}) => mount(ApprovalTracePanel, {
  props: { businessType: 'cost-apply', businessId: '9007199254740993', ...props },
  global: { stubs: { FileUploadField: { props: ['modelValue'], template: '<div data-test="attachments">{{ modelValue.join("、") }}</div>' } } }
})

describe('MAT-045 H5 approval trace', () => {
  beforeEach(() => vi.clearAllMocks())

  it('uses the applicant endpoint and renders real parallel tasks, candidates, predicted nodes and attachments', async () => {
    api.get.mockResolvedValue(trace())
    const wrapper = mountPanel()
    await flushPromises()
    expect(api.get).toHaveBeenCalledWith({ url: '/project/approval/trace/my-cost-apply', params: { id: '9007199254740993' } })
    expect(wrapper.findAll('[data-current="true"]')).toHaveLength(2)
    for (const text of ['部门审批', '李工', '张工', '赵工', '候选人：候选王工', '预计', '陈工', '材料齐全', '2026-08-31 09:05:02']) expect(wrapper.text()).toContain(text)
    expect(wrapper.get('[data-test="attachments"]').text()).toContain('/files/review.pdf')
    expect(wrapper.text()).not.toContain('private')
  })

  it('distinguishes not started, empty history and failed reads; retry retains the original record id', async () => {
    api.get.mockRejectedValueOnce(new Error('轨迹暂不可用')).mockResolvedValueOnce({ started: false, activityNodes: [] })
    const wrapper = mountPanel({ businessType: 'material-requisition' })
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('轨迹暂不可用')
    expect(wrapper.text()).not.toContain('尚未发起')
    await wrapper.get('[data-testid="approval-trace-retry"]').trigger('click')
    await flushPromises()
    expect(api.get).toHaveBeenLastCalledWith({ url: '/project/approval/trace/my-material-requisition', params: { id: '9007199254740993' } })
    expect(wrapper.text()).toContain('尚未发起审批')
    await wrapper.setProps({ trace: { started: true, activityNodes: [] } })
    expect(wrapper.text()).toContain('暂无审批节点记录')
  })

  it('does not allow an old record response to replace the selected version', async () => {
    let resolveOld!: (value: ApprovalTrace) => void
    api.get.mockReturnValueOnce(new Promise((resolve) => { resolveOld = resolve })).mockResolvedValueOnce(trace('新版本审批'))
    const wrapper = mountPanel()
    await wrapper.setProps({ businessId: '9007199254740994' })
    await flushPromises()
    resolveOld(trace('旧版本审批'))
    await flushPromises()
    expect(wrapper.text()).toContain('新版本审批')
    expect(wrapper.text()).not.toContain('旧版本审批')
    await wrapper.setProps({ businessId: '' })
    expect(wrapper.text()).not.toContain('新版本审批')
    expect(api.get).toHaveBeenCalledTimes(2)
  })

  it('ignores a stale failure after changing applications and rejects malformed responses explicitly', async () => {
    let rejectOld!: (error: Error) => void
    api.get.mockReturnValueOnce(new Promise((_, reject) => { rejectOld = reject })).mockResolvedValueOnce(trace('当前审批'))
    const wrapper = mountPanel()
    await wrapper.setProps({ businessId: '9007199254740994' })
    await flushPromises()
    rejectOld(new Error('旧申请加载错误'))
    await flushPromises()
    expect(wrapper.text()).toContain('当前审批')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    api.get.mockResolvedValueOnce({})
    await wrapper.setProps({ businessId: '9007199254740995' })
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('数据格式异常')
    expect(wrapper.text()).not.toContain('尚未发起审批')
  })

  it('renders supplied approval data without requesting and marks missing names/status/time explicitly', async () => {
    const wrapper = mountPanel({ trace: { started: true, status: 999, activityNodes: [{ name: '复核', nodeType: 11, status: 999, startTime: 'invalid', tasks: [{ status: 999, assigneeUser: { id: 'secret-id' } }] }] } })
    await flushPromises()
    expect(api.get).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('状态未知')
    expect(wrapper.text()).toContain('名称不可用')
    expect(wrapper.text()).toContain('时间异常')
    expect(wrapper.text()).not.toContain('secret-id')
    expect(wrapper.text()).not.toContain('999')
  })

  it('does not label waiting nodes current or claim historical users were never assigned', () => {
    const wrapper = mountPanel({ trace: { started: true, status: 1, activityNodes: [
      { name: '等待加签', nodeType: 11, status: 0, tasks: [{ status: 0 }] },
      { name: '历史审批', nodeType: 11, status: 2, tasks: [{ status: 2, reason: '已同意' }] }
    ] } })
    expect(wrapper.findAll('[data-current="true"]')).toHaveLength(0)
    expect(wrapper.text()).toContain('办理人：未提供')
    expect(wrapper.text()).not.toContain('未分配')
  })

  it('does not imply an unassigned person for a real completed end event', () => {
    const wrapper = mountPanel({ trace: { started: true, status: 2, activityNodes: [
      { id: 'end-private', name: '结束', nodeType: 1, status: 2, endTime: [2026, 8, 31, 10, 20, 30], tasks: [], candidateUsers: [] }
    ] } })
    expect(wrapper.text()).toContain('结束节点，无需人工办理')
    expect(wrapper.text()).toContain('已通过')
    expect(wrapper.text()).toContain('2026-08-31 10:20:30')
    expect(wrapper.text()).not.toContain('处理人待确定')
    expect(wrapper.text()).not.toContain('办理人：未提供')
    expect(wrapper.text()).not.toContain('end-private')
  })

  it('preserves an end reason task without requiring an assignee', () => {
    const wrapper = mountPanel({ trace: { started: true, status: 4, activityNodes: [
      { name: '结束', nodeType: 1, status: 4, tasks: [{ status: 4, reason: '申请人已撤回', attachments: ['/files/end.pdf'] }] }
    ] } })
    expect(wrapper.text()).toContain('结束节点，无需人工办理')
    expect(wrapper.text()).toContain('已取消')
    expect(wrapper.text()).toContain('意见：申请人已撤回')
    expect(wrapper.get('[data-test="attachments"]').text()).toContain('/files/end.pdf')
    expect(wrapper.text()).not.toContain('处理人待确定')
    expect(wrapper.text()).not.toContain('办理人：未提供')
  })

  it('keeps real people for any node and limits waiting placeholders to human nodes', () => {
    const wrapper = mountPanel({ trace: { started: true, status: 1, activityNodes: [
      { name: '审批', nodeType: 11, status: -1 },
      { name: '延迟器', nodeType: 14, status: 1 },
      { name: '结束', nodeType: 1, status: 2, candidateUsers: [{ nickname: '真实候选人' }], tasks: [{ status: 2, ownerUser: { nickname: '真实所属人' }, assigneeUser: { nickname: '真实办理人' } }] }
    ] } })
    const nodes = wrapper.findAll('.trace-nodes > li')
    expect(nodes[0].text()).toContain('处理人待确定')
    expect(nodes[1].text()).toContain('自动节点，无需人工办理')
    expect(nodes[1].text()).not.toContain('处理人待确定')
    expect(nodes[2].text()).toContain('候选人：真实候选人')
    expect(nodes[2].text()).toContain('任务所属人：真实所属人')
    expect(nodes[2].text()).toContain('办理人：真实办理人')
  })
})
