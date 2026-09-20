import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import test from 'node:test'
import ts from 'typescript'
import * as Vue from 'vue'
import * as dashboardState from '../../src/views/project/ai/dashboardState.mjs'
import * as dashboardFormat from '../../src/views/project/dashboard/dashboardFormat.mjs'

const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const read = (file) => readFileSync(new URL(`../../src/${file}`, import.meta.url), 'utf8')
const evaluate = (source, imports, router = { push() {} }) => {
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const module = { exports: {} }
  new Function('require', 'module', 'exports', ...Object.keys(Vue), 'useMessage', 'useRouter', code)(
    (id) => {
      if (!(id in imports)) throw new Error(`Unexpected import: ${id}`)
      return imports[id]
    }, module, module.exports, ...Object.values(Vue), () => ({ success() {}, warning() {}, error() {} }), () => router
  )
  return module.exports
}
const dateDisplay = evaluate(read('utils/dateDisplay.ts'), {})
const businessDisplay = evaluate(read('views/project/shared/businessDisplay.ts'), {})
const chartOptions = evaluate(read('views/project/dashboard/chartOptions.ts'), {
  './dashboardFormat.mjs': dashboardFormat, '@/utils/dateDisplay': dateDisplay
})
const vendorActions = evaluate(read('views/project/outsourcing/vendor/actions.ts'), {})
const host = {
  patchProp: (node, key, _old, value) => { node.props[key] = value },
  insert(node, parent, anchor) {
    if (node.parent) host.remove(node)
    node.parent = parent
    const index = anchor ? parent.children.indexOf(anchor) : -1
    if (index < 0) parent.children.push(node)
    else parent.children.splice(index, 0, node)
  },
  remove(node) { if (node.parent) node.parent.children.splice(node.parent.children.indexOf(node), 1); node.parent = null },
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
const find = (node, predicate) => [...(predicate(node) ? [node] : []), ...(node.children || []).flatMap((child) => find(child, predicate))]
const flush = async () => { for (let i = 0; i < 8; i++) { await Promise.resolve(); await Vue.nextTick() } }
const Generic = { setup: (_, { attrs, slots }) => () => Vue.h('div', attrs, [slots.header?.(), slots.default?.(), slots.extra?.(), slots.footer?.()]) }
const Empty = { render: () => null }
const mount = (file, imports, props = {}, router) => {
  const descriptor = compiler.parse(read(`views/project/${file}.vue`)).descriptor
  const script = compiler.compileScript(descriptor, { id: file, inlineTemplate: true, templateOptions: { compilerOptions: { hoistStatic: false } } })
  const component = evaluate(script.content, {
    vue: Vue,
    '@/utils/dateDisplay': dateDisplay,
    '@/views/project/shared/businessDisplay': businessDisplay,
    '@/utils/permission': { checkPermi: () => true },
    '@/config/axios/businessError.mjs': { getBusinessErrorMessage: (error) => error.message },
    '@element-plus/icons-vue': { Loading: Empty },
    './dashboardState.mjs': dashboardState,
    './dashboardFormat.mjs': dashboardFormat,
    '../dashboard/dashboardFormat.mjs': dashboardFormat,
    './chartOptions': chartOptions,
    './actions': vendorActions,
    './components/AiSourceDrawer.vue': { default: Empty },
    './components/DashboardPanel.vue': { default: Generic },
    './components/MetricCard.vue': { default: Empty },
    '@/views/project/shared/InventoryWarningRuleHint.vue': { default: Empty },
    ...imports
  }, router).default
  const reactiveProps = Vue.reactive(props)
  const app = renderer.createApp({ setup: () => () => Vue.h(component, reactiveProps) })
  for (const name of ['ContentWrap', 'ElTag', 'ElIcon', 'ElForm', 'ElFormItem', 'ElRow', 'ElCol']) app.component(name, Generic)
  for (const name of ['Icon', 'ElSkeleton', 'ElEmpty', 'ElInput', 'ElSelect', 'ElOption', 'ElPagination', 'Pagination', 'Echart']) app.component(name, Empty)
  app.component('ElButton', { setup: (_, { attrs, slots }) => () => Vue.h('button', attrs, slots.default?.()) })
  for (const name of ['ElDrawer', 'ElDialog', 'Dialog']) app.component(name, { props: ['modelValue'], setup: (p, { slots }) => () => p.modelValue ? Vue.h('aside', [slots.header?.(), slots.default?.(), slots.footer?.()]) : null })
  app.component('ElAlert', { props: ['title'], setup: (p, { slots }) => () => Vue.h('div', [p.title, slots.default?.()]) })
  app.component('ElTable', { props: ['data'], setup(p, { slots }) { Vue.provide('rows', Vue.computed(() => p.data || [])); return () => Vue.h('div', slots.default?.()) } })
  app.component('ElTableColumn', {
    props: ['prop', 'label', 'formatter'],
    setup(p, { slots }) {
      const rows = Vue.inject('rows')
      return () => Vue.h('div', [p.label, ...rows.value.map((row, $index) => Vue.h('div', slots.default?.({ row, $index }) || String(p.formatter ? p.formatter(row) : row[p.prop] ?? '')))])
    }
  })
  app.directive('loading', {})
  app.directive('hasPermi', {})
  app.config.errorHandler = (error) => { throw error }
  const root = { type: 'root', props: {}, children: [] }
  app.mount(root)
  return { root, props: reactiveProps, app }
}

test('source drawer hides technical context IDs, formats dates and retains exact query IDs', async () => {
  const calls = []
  const view = mount('ai/components/AiSourceDrawer', {
    '@/api/project/ai/dashboard': { ProjectAiDashboardApi: { getSources: async (params) => {
      calls.push(params)
      return { total: 2, list: [
        { id: 'hidden-source', label: 'User English item', projectId: 'hidden-project', projectName: '123456', sourceType: 'material', capturedAt: [2026, 8, 31, 9, 5, 2] },
        { id: 'hidden-source-2', label: '记录', projectId: 'hidden-project-2', sourceType: 'unmapped_source', capturedAt: 'bad-date' }
      ] }
    } } }
  }, { modelValue: false, runId: '9007199254740993', findingId: 'material:9007199254740994', sectionKey: 'inventory-warning', sectionTitle: '库存预警分析' })
  view.props.modelValue = true
  await flush()
  const text = textOf(view.root)
  for (const value of ['User English item', '123456', '物料', '2026-08-31 09:05:02', '日期异常', '名称不可用', '未知来源']) assert.ok(text.includes(value), value)
  assert.doesNotMatch(text, /900719925474099|hidden-|unmapped_source|bad-date|2026,8/)
  assert.equal(calls[0].runId, '9007199254740993')
  assert.equal(calls[0].findingId, 'material:9007199254740994')
  view.app.unmount()
})

test('AI snapshot keeps prose and version values but formats time and unknown controlled levels', async () => {
  const view = mount('ai/dashboard', {
    '@/api/project/ai/dashboard': { ProjectAiDashboardApi: { getLatest: async () => ({
      runId: 'hidden-run', status: 'success', generatedAt: '2026/8/31 9:5:2', ruleVersions: { INTERNAL_RULE: '3' },
      sections: [
        { key: 'cost-risk', status: 'unmapped_status', sourceCount: 1, summary: 'User English summary', metrics: [{ label: '成本结构 · totalCostAmount', value: '100.50' }, { label: '成本结构 · reportBizId', value: 'hidden-biz' }, { label: '成本结构 · reportCode', value: 'cost_structure' }], findings: [{ id: 'hidden-finding', title: 'User English title', detail: 'User English detail', level: 'unmapped_level', sourceCount: 1 }] },
        { key: 'management-advice', status: 'success', findings: [{ id: 'hidden-management', title: 'REVIEW_COST', detail: 'Keep English action text', level: 'high' }] }
      ]
    }) } }
  })
  await flush()
  const text = textOf(view.root)
  for (const value of ['2026-08-31 09:05:02', 'User English summary', 'User English title', 'User English detail', '未知状态', '未知风险', '累计成本', '100.50', '复核成本', 'Keep English action text']) assert.ok(text.includes(value), value)
  assert.match(text, /3/)
  assert.doesNotMatch(text, /INTERNAL_RULE|hidden-|unmapped_|2026\/8|reportBizId|reportCode|totalCostAmount|cost_structure|REVIEW_COST/)
  view.app.unmount()
})

test('credential display formats both update fields and leaves credential operations untouched', async () => {
  const view = mount('ai/index', {
    '@/api/project/ai': { ProjectAiQwenCredentialApi: { getCredential: async () => ({ configured: true, status: 0, version: '2', fingerprint: 'safe-fingerprint', updateTime: [2026, 8, 31, 10, 6, 3] }) } }
  })
  await flush()
  assert.equal(textOf(view.root).match(/2026-08-31 10:06:03/g)?.length, 2)
  assert.match(textOf(view.root), /safe-fingerprint/)
  view.app.unmount()
})

test('AI management degradation shows the known failure code as Chinese without changing partial status', async () => {
  const failureCode = 'AI_MANAGEMENT_SUGGESTION_UNAVAILABLE'
  const snapshot = {
    runId: 'hidden-degraded-run', status: 'partial', generatedAt: '2026-08-31 10:06:03', errorMessage: failureCode,
    sections: [
      { key: 'project-summary', status: 'success', summary: '项目经营事实仍可查看', sourceCount: 1 },
      { key: 'management-advice', status: 'partial', summary: failureCode, findings: [{ id: 'management-advice:0', title: 'REVIEW_COST', level: 'high', detail: '请复核当前成本', sourceCount: 1 }] }
    ]
  }
  const original = structuredClone(snapshot)
  const view = mount('ai/dashboard', {
    '@/api/project/ai/dashboard': { ProjectAiDashboardApi: { getLatest: async () => snapshot } }
  })
  await flush()
  const text = textOf(view.root)
  assert.equal(text.match(/管理建议暂不可用，请稍后重新分析/g)?.length, 2)
  for (const value of ['部分完成', '项目经营事实仍可查看', '请复核当前成本', '重新分析', '查看 1 条依据']) assert.ok(text.includes(value), value)
  assert.doesNotMatch(text, /AI_MANAGEMENT_SUGGESTION_UNAVAILABLE|hidden-degraded-run/)
  assert.deepEqual(snapshot, original)
  view.app.unmount()
})

test('AI messages replace only the exact known code and retain arbitrary error and summary prose', async () => {
  for (const message of ['User English explanation', '记录 AI_MANAGEMENT_SUGGESTION_UNAVAILABLE 后继续人工复核', 'AI_MANAGEMENT_SUGGESTION_UNAVAILABLE_OTHER']) {
    const view = mount('ai/dashboard', {
      '@/api/project/ai/dashboard': { ProjectAiDashboardApi: { getLatest: async () => ({
        runId: 'run', status: 'partial', errorMessage: message,
        sections: [{ key: 'management-advice', status: 'partial', summary: message }]
      }) } }
    })
    await flush()
    const text = textOf(view.root)
    assert.equal(text.split(message).length - 1, 2)
    assert.doesNotMatch(text, /管理建议暂不可用，请稍后重新分析/)
    view.app.unmount()
  }
})

test('vendor detail preserves business codes and names with explicit unknown state and dates', async () => {
  const calls = []
  const vendor = { id: '9007199254740993', vendorCode: 'VENDOR-001', vendorName: 'English vendor', status: 'unmapped_status', createTime: 'bad-date', updateTime: '2026/8/31 10:6:3', remark: 'English remark' }
  const view = mount('outsourcing/vendor/index', {
    '@/api/project/outsourcing/vendor': { ProjectOutsourcingVendorApi: { getVendorPage: async () => ({ list: [vendor], total: 1 }), getVendor: async (id) => { calls.push(id); return vendor } } }
  })
  await flush()
  find(view.root, (node) => node.type === 'button' && textOf(node).trim() === '详情')[0].props.onClick()
  await flush()
  const text = textOf(view.root)
  for (const value of ['VENDOR-001', 'English vendor', 'English remark', '2026-08-31 10:06:03', '日期异常', '未知状态']) assert.ok(text.includes(value), value)
  assert.doesNotMatch(text, /9007199254740993|unmapped_status|bad-date|2026\/8/)
  assert.deepEqual(calls, ['9007199254740993'])
  view.app.unmount()
})

test('cockpit preserves names and navigation while formatting plan dates and current update time', async () => {
  const routes = []
  const view = mount('dashboard/index', {
    '@/store/modules/user': { useUserStore: () => ({ getRoles: [], getPermissions: new Set(['project:base:query']) }) },
    '@/api/project/dashboard': { ProjectDashboardApi: {
      getSummary: async () => ({}), getProjectStatus: async () => ({}), getReceiptTrend: async () => ({}), getCostStructure: async () => ({}), getWarningList: async () => ({}), getOverdueProjects: async () => ({}),
      getProjectRank: async () => ({ rankList: [{ projectId: '9007199254740993', projectName: '123456', projectCode: 'PRJ-001', status: 'opened', progressPercent: 10, planFinishDate: [2026, 8, 31] }] })
    } }
  }, {}, { push: (route) => routes.push(route) })
  await flush()
  const text = textOf(view.root)
  for (const value of ['123456', 'PRJ-001', '已开单', '2026-08-31']) assert.ok(text.includes(value), value)
  assert.match(text, /最近更新 \d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}/)
  assert.doesNotMatch(text, /9007199254740993|2026,8/)
  find(view.root, (node) => node.type === 'button' && node.props.class === 'progress-item')[0].props.onClick()
  assert.equal(routes[0].query.projectId, '9007199254740993')
  view.app.unmount()
})

test('receipt chart dates accept arrays, slashes and timestamps without changing amounts', () => {
  const trendList = [[2026, 8, 31], '2026/8/31', new Date(2026, 7, 31).getTime(), 'bad-date', null].map((receiptDate, index) => ({ receiptDate, receiptAmount: 100 + index, receiptCount: index }))
  const original = structuredClone(trendList)
  const chart = chartOptions.createReceiptOptions({ trendList })
  assert.deepEqual(chart.xAxis.data, ['2026-08-31', '2026-08-31', '2026-08-31', '日期异常', '-'])
  assert.deepEqual(chart.series[0].data, [100, 101, 102, 103, 104])
  assert.deepEqual(trendList, original)
})

test('dashboard controlled labels never disguise unknown values as a real state', () => {
  assert.equal(dashboardFormat.getStatusLabel('technical_preparing'), '技术准备中')
  assert.equal(dashboardFormat.getStatusLabel('unmapped'), '未知状态')
  assert.equal(dashboardFormat.getStructureLabel('labor'), '人工')
  assert.equal(dashboardFormat.getStructureLabel('User custom expense'), 'User custom expense')
  assert.equal(dashboardFormat.getStructureLabel('unknown'), '未知类型')
  assert.equal(dashboardFormat.getWarningLabel('unmapped'), '未知风险')
})
