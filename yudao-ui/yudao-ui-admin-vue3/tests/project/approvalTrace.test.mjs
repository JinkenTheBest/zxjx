import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import test from 'node:test'
import ts from 'typescript'
import * as Vue from 'vue'
import * as latestRequest from '../../src/views/project/foundation/latestRequest.mjs'
import * as costApplyActions from '../../src/views/project/costApply/costApplyActions.mjs'
import * as requisitionRules from '../../src/views/project/materialRequisition/materialRequisitionRules.mjs'
import * as confirmAction from '../../src/views/project/shared/confirmProjectAction.mjs'
import * as planActions from '../../src/views/project/planApproval/planApprovalActions.mjs'

const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const read = (file) => readFileSync(new URL(`../../src/${file}`, import.meta.url), 'utf8')
const evaluate = (source, imports) => {
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const module = { exports: {} }
  new Function('require', 'module', 'exports', code)((id) => {
    if (!(id in imports)) throw new Error(`Unexpected import: ${id}`)
    return imports[id]
  }, module, module.exports)
  return module.exports
}
const dateDisplay = evaluate(read('utils/dateDisplay.ts'), {})
const descriptor = compiler.parse(read('views/project/shared/ProjectApprovalTracePanel.vue')).descriptor
const script = compiler.compileScript(descriptor, { id: 'approval-trace-test', inlineTemplate: true })
const loadPanel = (getTrace) => evaluate(script.content, {
  vue: Vue,
  '@/api/project/approvalTrace': { ProjectApprovalTraceApi: { getTrace } },
  '@/components/SimpleProcessDesignerV2/src/consts': { NodeType: { END_EVENT_NODE: 1, START_USER_NODE: 10, USER_TASK_NODE: 11, COPY_TASK_NODE: 12, TRANSACTOR_NODE: 13, DELAY_TIMER_NODE: 14, TRIGGER_NODE: 15, CHILD_PROCESS_NODE: 20, CONDITION_NODE: 50, CONDITION_BRANCH_NODE: 51, PARALLEL_BRANCH_NODE: 52, INCLUSIVE_BRANCH_NODE: 53, ROUTER_BRANCH_NODE: 54 } },
  '@/utils/dateDisplay': dateDisplay
}).default

const host = {
  patchProp: (node, key, _old, value) => { node.props[key] = value },
  insert(node, parent, anchor) {
    if (node.parent) host.remove(node)
    node.parent = parent
    const index = anchor ? parent.children.indexOf(anchor) : -1
    if (index < 0) parent.children.push(node)
    else parent.children.splice(index, 0, node)
  },
  remove(node) {
    if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1)
    node.parent = null
  },
  createElement: (type) => ({ type, props: {}, children: [], text: '' }),
  createText: (text) => ({ type: '#text', text, children: [] }),
  createComment: () => ({ type: '#comment', text: '', children: [] }),
  setText: (node, text) => { node.text = text },
  setElementText: (node, text) => { node.text = text; node.children = [] },
  parentNode: (node) => node.parent,
  nextSibling: (node) => node.parent?.children[node.parent.children.indexOf(node) + 1],
  setScopeId() {},
  insertStaticContent() { throw new Error('Unexpected static host operation') }
}
const renderer = Vue.createRenderer(host)
const textOf = (node) => [node.text || '', ...(node.children || []).map(textOf)].join(' ')
const find = (node, predicate) => [ ...(predicate(node) ? [node] : []), ...(node.children || []).flatMap((child) => find(child, predicate)) ]
const flush = async () => { await Promise.resolve(); await Vue.nextTick(); await Promise.resolve(); await Vue.nextTick() }
const deferred = () => {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
const trace = (nodes = [], overrides = {}) => ({ started: true, sourceType: 'cost_apply', sourceNo: 'FY-01', status: 1, activityNodes: nodes, ...overrides })
const node = (name, status = 1, overrides = {}) => ({ id: name, name, nodeType: 11, status, tasks: [], candidateUsers: [], ...overrides })
const mount = (getTrace, initial = {}) => {
  const props = Vue.reactive({ businessType: 'cost-apply', businessId: '9007199254740993', ...initial })
  const component = loadPanel(getTrace)
  const root = { type: 'root', props: {}, children: [] }
  const app = renderer.createApp({ setup: () => () => Vue.h(component, props) })
  app.component('ElButton', { setup: (_, { attrs, slots }) => () => Vue.h('button', attrs, slots.default?.()) })
  app.mount(root)
  return { root, props, app }
}

test('approval API maps four business types and preserves string IDs', async () => {
  const calls = []
  const api = evaluate(read('api/project/approvalTrace/index.ts'), {
    '@/config/axios': { default: { get: async (config) => { calls.push(config); return trace() } } }
  }).ProjectApprovalTraceApi
  for (const type of ['cost-apply', 'material-requisition', 'plan-approval', 'outsourcing-order']) {
    await api.getTrace(type, '9007199254740993')
  }
  assert.deepEqual(calls.map(({ url, params }) => [url, params]), [
    ['/project/approval/trace/cost-apply', { id: '9007199254740993' }],
    ['/project/approval/trace/material-requisition', { id: '9007199254740993' }],
    ['/project/approval/trace/plan-approval', { id: '9007199254740993' }],
    ['/project/approval/trace/outsourcing-order', { id: '9007199254740993' }]
  ])
})

test('renders server node order, all current nodes, task identities, reasons and dates', async () => {
  const view = mount(async () => trace([
    node('部门会签', 1, { startTime: [2026, 8, 31, 9, 5, 2], candidateUsers: [{ id: 'pending-user', nickname: '会签候选' }], tasks: [
      { id: 'task-a', status: 2, assigneeUser: { id: 'user-a', nickname: '张三' }, reason: '同意采购' },
      { id: 'task-b', status: 1, ownerUser: { id: 'user-b', nickname: '李四' }, assigneeUser: { id: 'user-c', nickname: '王五' }, reason: '核对中' }
    ] }),
    node('财务并行审核', 1, { candidateUsers: [{ id: 'candidate-a', nickname: '赵六' }] }),
    node('预计总经理审核', -1)
  ]))
  await flush()
  const text = textOf(view.root)
  assert.ok(text.indexOf('部门会签') < text.indexOf('财务并行审核'))
  for (const label of ['张三', '李四', '王五', '同意采购', '核对中', '候选人', '会签候选', '赵六', '未开始（预计）', '处理人待确定', '2026-08-31 09:05:02']) assert.ok(text.includes(label), label)
  assert.equal(find(view.root, (n) => n.props?.['data-current'] === true).length, 2)
  assert.doesNotMatch(text, /task-a|user-a|candidate-a|9007199254740993/)
  view.app.unmount()
})

test('all BPM statuses remain distinct and unknown status is not approved', async () => {
  const statuses = [-2, -1, 0, 1, 2, 3, 4, 5, 7, 99]
  const view = mount(async () => trace(statuses.map((status) => node(`节点${status}`, status))))
  await flush()
  const text = textOf(view.root)
  for (const label of ['已跳过', '未开始（预计）', '待审批', '审批中', '已通过', '不通过', '已取消', '已退回', '通过中', '未知状态']) assert.ok(text.includes(label), label)
  view.app.unmount()
})

test('loading, not-started and started-without-nodes are separate states', async () => {
  const pending = deferred()
  const view = mount(() => pending.promise)
  assert.match(textOf(view.root), /正在加载审批轨迹/)
  pending.resolve(trace([], { started: false, status: null }))
  await flush()
  assert.match(textOf(view.root), /尚未发起审批流程/)
  assert.doesNotMatch(textOf(view.root), /暂无审批节点记录/)
  view.app.unmount()
  const started = mount(async () => trace([]))
  await flush()
  assert.match(textOf(started.root), /暂无审批节点记录/)
  assert.doesNotMatch(textOf(started.root), /尚未发起审批流程/)
  started.app.unmount()
})

test('failure is visible and retry recovers without pretending the process is absent', async () => {
  let attempts = 0
  const view = mount(async () => {
    if (++attempts === 1) throw new Error('offline')
    return trace([node('重试后节点', 2)])
  })
  await flush()
  assert.match(textOf(view.root), /审批轨迹加载失败/)
  assert.doesNotMatch(textOf(view.root), /尚未发起审批流程/)
  find(view.root, (n) => n.type === 'button' && textOf(n).includes('重试'))[0].props.onClick()
  await flush()
  assert.match(textOf(view.root), /重试后节点/)
  assert.equal(attempts, 2)
  view.app.unmount()
})

test('record switches and empty IDs cannot receive stale traces or stale errors', async () => {
  const first = deferred(), second = deferred(), third = deferred()
  const calls = []
  const view = mount((type, id) => { calls.push([type, id]); return id === '9007199254740993' ? first.promise : id === 'B' ? second.promise : third.promise })
  view.props.businessId = 'B'
  await flush()
  second.resolve(trace([node('B版本节点')]))
  await flush()
  first.reject(new Error('A迟到失败'))
  await flush()
  assert.match(textOf(view.root), /B版本节点/)
  assert.doesNotMatch(textOf(view.root), /加载失败/)
  view.props.businessId = 'C'
  await flush()
  view.props.businessId = ''
  await flush()
  third.resolve(trace([node('C迟到节点')]))
  await flush()
  assert.doesNotMatch(textOf(view.root), /B版本节点|C迟到节点/)
  assert.equal(calls.length, 3)
  view.app.unmount()
})

test('outsourcing source is labelled as linked plan and invalid dates are explicit', async () => {
  const view = mount(async () => trace([node('计划审核', 2, { startTime: 'bad-date', endTime: null })], { sourceType: 'plan_approval', sourceNo: 'JH-26' }), { businessType: 'outsourcing-order' })
  await flush()
  const text = textOf(view.root)
  assert.match(text, /关联计划审批/)
  assert.match(text, /JH-26/)
  assert.match(text, /时间异常/)
  assert.doesNotMatch(text, /plan_approval/)
  view.app.unmount()
})

test('owner identity is not presented as a missing assignee or candidate', async () => {
  const view = mount(async () => trace([node('待分配任务', 0, { tasks: [
    { id: 'unassigned-task', status: 0, ownerUser: { id: 'owner', nickname: '任务负责人' } },
    { id: 'missing-name', status: 1, assigneeUser: { id: 'actor' }, ownerUser: { id: 'owner', nickname: '任务负责人' } }
  ] })]))
  await flush()
  const text = textOf(view.root)
  assert.match(text, /办理人：处理人待确定/)
  assert.match(text, /办理人：名称不可用/)
  assert.match(text, /任务归属人：任务负责人/)
  assert.doesNotMatch(text, /办理人：任务负责人|候选人：任务负责人/)
  view.app.unmount()
})

test('old successful response cannot overwrite a newer business type on the same ID', async () => {
  const first = deferred(), second = deferred()
  const view = mount((type) => type === 'cost-apply' ? first.promise : second.promise)
  view.props.businessType = 'plan-approval'
  await flush()
  second.resolve(trace([node('计划节点')]))
  await flush()
  first.resolve(trace([node('旧费用节点')]))
  await flush()
  assert.match(textOf(view.root), /计划节点/)
  assert.doesNotMatch(textOf(view.root), /旧费用节点/)
  view.app.unmount()
})

test('PC pages connect traces to selected records and no longer display technical keys', () => {
  for (const [page, type] of [['costApply/index.vue', 'cost-apply'], ['materialRequisition/index.vue', 'material-requisition'], ['planApproval/PlanApprovalDetailDialog.vue', 'plan-approval']]) {
    const source = read(`views/project/${page}`)
    assert.ok(source.includes(`business-type="${type}"`))
    assert.match(source, /:business-id="detail\.id"/)
    assert.doesNotMatch(source, /<dt>(?:根版本 ID|父版本 ID|流程实例 ID|费用申请 ID|领料申请 ID)<\/dt>/)
    assert.ok(source.includes('applicantUserName'))
    assert.ok(source.includes('applicantDeptName'))
  }
})

test('same-record explicit refresh replaces the not-started trace without changing its ID', async () => {
  const calls = []
  const view = mount(async (type, id) => {
    calls.push([type, id])
    return calls.length === 1 ? trace([], { started: false }) : trace([node('已提交后审批')])
  })
  await flush()
  assert.match(textOf(view.root), /尚未发起审批流程/)
  find(view.root, (n) => n.type === 'button' && textOf(n).includes('刷新轨迹'))[0].props.onClick()
  await flush()
  assert.match(textOf(view.root), /已提交后审批/)
  assert.doesNotMatch(textOf(view.root), /尚未发起审批流程/)
  assert.deepEqual(calls, [['cost-apply', '9007199254740993'], ['cost-apply', '9007199254740993']])
  view.app.unmount()
})

test('end events need no human handler and preserve process-end reasons', async () => {
  for (const tasks of [[], [{ id: 'end-reason', status: 2, reason: '流程正常结束', assigneeUser: null }]]) {
    const view = mount(async () => trace([node('结束', 2, { nodeType: 1, tasks })], { status: 2 }))
    await flush()
    const text = textOf(view.root)
    assert.match(text, /不适用（结束节点，无需人工办理）/)
    assert.doesNotMatch(text, /处理人待确定/)
    if (tasks.length) assert.match(text, /流程正常结束/)
    view.app.unmount()
  }
})

const mountPageLogic = (page, dependencies) => {
  const source = read(`views/project/${page}/index.vue`).replace('<script lang="ts" setup>', '<script lang="ts" setup>\nimport { ref, computed, reactive, onMounted, watch } from "vue"\nimport { useMessage } from "@test/message"')
  const parsed = compiler.parse(source, { filename: `${page}.vue` }).descriptor
  const pageScript = compiler.compileScript(parsed, { id: `${page}-logic` })
  const component = evaluate(pageScript.content, {
    vue: Vue,
    '@test/message': { useMessage: () => ({ confirm: async () => {}, success: () => {}, warning: () => {}, error: () => {} }) },
    '@/utils/dateDisplay': dateDisplay,
    '@/utils/permission': { checkPermi: () => false },
    '@/views/project/foundation/latestRequest.mjs': latestRequest,
    '@/views/project/shared/confirmProjectAction.mjs': confirmAction,
    '@/views/project/shared/businessDisplay': evaluate(read('views/project/shared/businessDisplay.ts'), {}),
    '@/views/project/shared/ProjectAttachmentPanel.vue': { default: {} },
    '@/views/project/shared/ProjectOperationLogPanel.vue': { default: {} },
    '@/views/project/shared/ProjectApprovalTracePanel.vue': { default: {} },
    './costApplyActions.mjs': costApplyActions,
    './materialRequisitionRules.mjs': requisitionRules,
    './planApprovalActions.mjs': planActions,
    './planApprovalTypes': evaluate(read('views/project/planApproval/planApprovalTypes.ts'), {}),
    './CostApplyForm.vue': { default: {} },
    './MaterialRequisitionForm.vue': { default: {} },
    './ApprovalProcessSettings.vue': { default: {} },
    './PlanApprovalForm.vue': { default: {} },
    './PlanApprovalDetailDialog.vue': { default: {} },
    ...dependencies
  }).default
  component.render = () => null
  const app = renderer.createApp(component)
  const vm = app.mount({ type: 'root', props: {}, children: [] })
  return { state: vm.$.setupState, app }
}

test('cost drawer submit reloads the same detail/version and does not retry writes after refresh failure', async () => {
  for (const failRefresh of [false, true]) {
    const id = '9007199254740993'
    let submitted = false, submitCount = 0, detailReads = 0, versionReads = 0
    const view = mountPageLogic('costApply', { '@/api/project/costApply': { ProjectCostApplyApi: {
      getCostApplyPage: async () => ({ list: [], total: 0 }),
      getCostApply: async (received) => {
        assert.equal(received, id)
        detailReads += 1
        if (submitted && failRefresh) throw new Error('detail offline')
        return { id, applyNo: 'FY01', projectId: 'P', amount: '10', approvalStatus: submitted ? 'processing' : 'draft', processInstanceId: submitted ? 'instance' : undefined }
      },
      getCostApplyVersionChain: async () => { versionReads += 1; return [] },
      submitCostApply: async (params) => { assert.deepEqual(params, { id }); submitCount += 1; submitted = true; return true }
    } } })
    await view.state.openDetail(id)
    await view.state.executeCostAction(view.state.detail, 'submit')
    assert.equal(submitCount, 1)
    assert.equal(detailReads, 3)
    assert.equal(versionReads, 2)
    assert.equal(view.state.lastAction, undefined)
    if (failRefresh) {
      assert.equal(view.state.detail, undefined)
      assert.match(view.state.detailErrorMessage, /详情.*重试/)
      view.state.retryAction()
      await flush()
      assert.equal(submitCount, 1)
    } else {
      assert.equal(view.state.detail.approvalStatus, 'processing')
      assert.equal(view.state.detail.id, id)
    }
    view.app.unmount()
  }
})

test('requisition submit reloads the open original record and form changes keep its version', async () => {
  const id = '9007199254740993'
  let submitted = false, submitCount = 0, reads = 0
  const view = mountPageLogic('materialRequisition', { '@/api/project/materialRequisition': { ProjectMaterialRequisitionApi: {
    getRequisitionPage: async () => ({ list: [], total: 0 }),
    getRequisition: async (received) => { assert.equal(received, id); reads += 1; return { id, requisitionNo: 'LL01', approvalStatus: submitted ? 'processing' : 'draft', latestFlag: true, processInstanceId: submitted ? 'instance' : undefined } },
    getVersionChain: async () => [],
    submitRequisition: async (params) => { assert.deepEqual(params, { id }); submitCount += 1; submitted = true; return true }
  } } })
  await view.state.openDetail(id)
  await view.state.executeAction(view.state.detail, 'submit')
  assert.equal(submitCount, 1)
  assert.equal(reads, 3)
  assert.equal(view.state.detail.approvalStatus, 'processing')
  await view.state.handleFormSuccess()
  assert.equal(reads, 4)
  assert.equal(view.state.detail.id, id)
  assert.equal(submitCount, 1)
  view.app.unmount()
})

test('plan submit refreshes any open detail with the original record ID', async () => {
  const id = '9007199254740993'
  const writes = [], refreshed = []
  const view = mountPageLogic('planApproval', { '@/api/project/planApproval': { ProjectPlanApprovalApi: {
    getPlanPage: async () => ({ list: [], total: 0 }),
    submitPlan: async (params) => { writes.push(params); return true }
  } } })
  view.state.detailRef = { reloadIfOpen: async (received) => { refreshed.push(received) } }
  await view.state.handleSubmit({ id, planNo: 'JH01', status: 'draft' })
  assert.deepEqual(writes, [{ id }])
  assert.deepEqual(refreshed, [id])
  view.app.unmount()
})
