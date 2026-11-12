import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { webcrypto } from 'node:crypto'
import test from 'node:test'
import ts from 'typescript'
import { parse, compileScript } from 'vue/compiler-sfc'
import * as Vue from 'vue'
import * as numberDisplay from '../../src/utils/numberDisplay.mjs'

// Mount the real SFCs and composable; controls model contracts, not Element Plus or browser layout.
const read = (file) => {
  const url = new URL(`../../src/${file}`, import.meta.url)
  assert.ok(existsSync(url), `PH2-041 挂载所需源码尚未实现：${file}`)
  return readFileSync(url, 'utf8')
}
const evaluate = (source, imports, messages) => {
  const code = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  const module = { exports: {} }
  new Function('require', 'module', 'exports', 'useMessage', 'crypto', code)(
    (id) => {
      assert.ok(id in imports, `未声明的挂载依赖：${id}`)
      return imports[id]
    }, module, module.exports, () => ({ success: (message) => messages.push(message) }), webcrypto
  )
  return module.exports
}
const component = (file, imports, messages) => {
  const { descriptor } = parse(read(`views/project/monthlyExpense/${file}.vue`))
  const script = compileScript(descriptor, {
    id: file,
    inlineTemplate: true,
    templateOptions: { compilerOptions: { hoistStatic: false } }
  })
  return evaluate(script.content, imports, messages).default
}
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
  createText: (text) => ({ type: '#text', props: {}, text, children: [] }),
  createComment: () => ({ type: '#comment', props: {}, text: '', children: [] }),
  setText: (node, text) => { node.text = text },
  setElementText: (node, text) => { node.text = text; node.children = [] },
  parentNode: (node) => node.parent,
  nextSibling: (node) => node.parent?.children[node.parent.children.indexOf(node) + 1],
  setScopeId() {},
  insertStaticContent() { throw new Error('挂载测试不支持静态宿主节点') }
}
const renderer = Vue.createRenderer(host)
const textOf = (node) => [node.text || '', ...(node.children || []).map(textOf)].join(' ')
const find = (node, predicate) => [...(predicate(node) ? [node] : []), ...(node.children || []).flatMap(child => find(child, predicate))]
const byTest = (root, name) => find(root, node => node.props['data-test'] === `monthly-expense-${name}`)[0]
const byButton = (root, label) => find(root, node => node.type === 'button' && textOf(node).trim() === label)[0]
const flush = async () => { for (let i = 0; i < 8; i++) { await Promise.resolve(); await Vue.nextTick() } }
const click = async (node) => { assert.ok(node, '需要存在可操作按钮'); await node.props.onClick(); await flush() }
const setControl = async (root, placeholder, value) => {
  const control = find(root, node => node.props.placeholder === placeholder && ['input', 'select'].includes(node.type))[0]
  assert.ok(control, `需要存在控件：${placeholder}`)
  control.props['onUpdate:modelValue'](value)
  await flush()
}
const deferred = () => {
  let resolve
  const promise = new Promise(done => { resolve = done })
  return { promise, resolve }
}
const record = {
  id: '9223372036854775806', groupId: '9223372036854775805', expenseMonth: '2026-10',
  expenseType: 'manufacturing', totalAmount: '1000.00', status: 'pending', creatorName: '财务甲',
  createTime: '2026-10-21 09:30:00', confirmUserName: '财务乙', confirmTime: undefined,
  monthlyTotalAmount: '4500.00', allocationVersion: '7'
}

function mount({ page = true, detail = false, permissions = ['query', 'create', 'update', 'confirm'] } = {}) {
  const state = {
    permissions: new Set(permissions.map(action => `project:monthly-expense:${action}`)),
    calls: { page: [], get: [], create: [], update: [], confirm: [], 'history-page': [] },
    queue: { page: [], get: [], create: [], update: [], confirm: [], 'history-page': [] },
    record: { ...record }, monthly: null, history: [], messages: [], warnings: [], events: []
  }
  const request = async ({ url, params, data }) => {
    const action = url.split('/').at(-1)
    assert.ok(action in state.calls, `未声明的月费接口：${url}`)
    state.calls[action].push(structuredClone(params || data))
    const defaults = {
      page: () => ({ list: [{ ...state.record }], total: 1 }),
      get: () => ({ record: { ...state.record }, monthly: structuredClone(state.monthly) }),
      create: () => record.id, update: () => true, confirm: () => true,
      'history-page': () => ({ list: structuredClone(state.history), total: state.history.length })
    }
    const result = state.queue[action].length ? state.queue[action].shift() : defaults[action]()
    if (result instanceof Error) throw result
    return await result
  }
  const api = evaluate(read('api/project/monthlyExpense/index.ts'), {
    '@/config/axios': { __esModule: true, default: { get: request, post: request, put: request } }
  }, state.messages)
  const imports = {
    vue: Vue,
    '@/api/project/monthlyExpense': api,
    '@/utils/permission': { checkPermi: permissions => permissions.some(permission => state.permissions.has(permission)) },
    '@/utils/dateDisplay': evaluate(read('utils/dateDisplay.ts'), {}, state.messages),
    '@/utils/numberDisplay': numberDisplay,
    '@/utils/numberDisplay.mjs': numberDisplay
  }
  const actualUse = evaluate(read('views/project/monthlyExpense/useMonthlyExpenseForm.ts'), imports, state.messages).useMonthlyExpenseForm
  let formState, dialogProps
  imports['./useMonthlyExpenseForm'] = {
    useMonthlyExpenseForm: (...args) => { formState = actualUse(...args); return formState }
  }
  const Form = component('MonthlyExpenseForm', imports, state.messages)
  imports['./MonthlyExpenseForm.vue'] = { __esModule: true, default: Form }
  let Detail
  if (detail || existsSync(new URL('../../src/views/project/monthlyExpense/MonthlyExpenseDetail.vue', import.meta.url))) {
    Detail = component('MonthlyExpenseDetail', imports, state.messages)
    imports['./MonthlyExpenseDetail.vue'] = { __esModule: true, default: Detail }
  }
  const app = renderer.createApp(detail ? Detail : page ? component('index', imports, state.messages) : Form, {
    onEdit: id => state.events.push(['edit', id]), onConfirm: id => state.events.push(['confirm', id])
  })
  const Generic = { inheritAttrs: false, setup: (_, { attrs, slots }) => () => Vue.h('div', attrs, slots.default?.()) }
  const control = (tag) => ({
    inheritAttrs: false, props: ['modelValue'], emits: ['update:modelValue'],
    setup: (props, { attrs, slots, emit }) => () => Vue.h(tag, {
      ...attrs, value: props.modelValue, 'onUpdate:modelValue': value => emit('update:modelValue', value)
    }, [slots.default?.(), slots.append?.()])
  })
  for (const name of ['ContentWrap', 'ElForm', 'ElTag', 'ElDescriptions']) app.component(name, Generic)
  app.component('Icon', { render: () => null })
  app.component('ElFormItem', {
    props: ['label'], setup: (props, { slots }) => () => Vue.h('label', { 'data-label': props.label }, [props.label, slots.default?.()])
  })
  app.component('ElDescriptionsItem', {
    props: ['label'], setup: (props, { slots }) => () => Vue.h('description', { 'data-label': props.label }, [props.label, slots.default?.()])
  })
  app.component('ElInput', control('input'))
  app.component('ElDatePicker', control('input'))
  app.component('ElSelect', control('select'))
  app.component('ElOption', { props: ['label', 'value'], setup: props => () => Vue.h('option', { value: props.value }, props.label) })
  app.component('ElButton', {
    inheritAttrs: false, props: ['disabled', 'loading'],
    setup: (props, { attrs, slots }) => () => Vue.h('button', { ...attrs, disabled: props.disabled, loading: props.loading }, slots.default?.())
  })
  app.component('ElAlert', { props: ['title'], setup: props => () => Vue.h('div', { role: 'alert' }, props.title) })
  app.component('Pagination', { setup: (_, { attrs }) => () => Vue.h('pagination', attrs) })
  app.component('ElTable', {
    props: ['data', 'emptyText'], setup(props, { slots }) {
      Vue.provide('monthlyRows', Vue.computed(() => props.data || []))
      return () => Vue.h('table', [slots.default?.(), !props.data?.length ? props.emptyText : undefined])
    }
  })
  app.component('ElTableColumn', {
    props: ['prop', 'label'], setup(props, { slots }) {
      const rows = Vue.inject('monthlyRows')
      return () => Vue.h('column', { 'data-column': props.label }, [props.label,
        ...rows.value.map((row, $index) => Vue.h('cell', slots.default?.({ row, $index }) || String(row[props.prop] ?? '')))
      ])
    }
  })
  app.component('Dialog', {
    props: ['modelValue', 'title', 'beforeClose', 'closeOnPressEscape'],
    emits: ['update:modelValue', 'closed'],
    setup(props, { slots, emit }) {
      dialogProps = props
      const close = () => {
        const done = () => { emit('update:modelValue', false); emit('closed') }
        if (props.beforeClose) props.beforeClose(done)
        else done()
      }
      return () => props.modelValue ? Vue.h('dialog', { 'data-dialog': props.title, onRequestClose: close }, [slots.default?.(), slots.footer?.()]) : null
    }
  })
  app.directive('loading', {})
  app.config.errorHandler = error => { throw error }
  app.config.warnHandler = message => { state.warnings.push(message) }
  const root = { type: 'root', props: {}, children: [] }
  const vm = app.mount(root)
  return {
    root, vm, state, get form() { return formState }, get dialog() { return dialogProps },
    unmount() { app.unmount(); assert.deepEqual(state.warnings, [], '挂载不应有未解析组件或Vue警告') }
  }
}

test('PH2-041 真实列表显示中文单笔/月额与审计字段，隐藏内部ID和未授权操作', async () => {
  const view = mount({ permissions: ['query'] })
  try {
    await flush()
    const text = textOf(view.root)
    for (const expected of ['月度费用', '费用月份', '费用类型', '制造费用', '待确认', '录入人', '财务甲', '2026-10-21 09:30:00']) assert.ok(text.includes(expected), expected)
    const one = find(view.root, node => node.props['data-column'] === '本笔金额（元）')[0]
    const monthly = find(view.root, node => node.props['data-column'] === '当月同类型已确认总额（元）')[0]
    assert.match(textOf(one), /1000\.00/)
    assert.doesNotMatch(textOf(one), /4500\.00/)
    assert.match(textOf(monthly), /4500\.00/)
    assert.doesNotMatch(text, /922337203685477580|manufacturing|pending|allocationVersion|groupId/)
    assert.equal(byTest(view.root, 'create'), undefined)
    assert.equal(byButton(view.root, '修改金额'), undefined)
    assert.equal(byButton(view.root, '确认费用'), undefined)
    assert.equal(view.state.calls.page.length, 1)
  } finally { view.unmount() }
})

test('PH2-041 真实筛选搜索与重置重新加载，查询失败明确提示且可重试', async () => {
  const view = mount()
  try {
    await flush()
    await setControl(view.root, '全部月份', '2026-09')
    await setControl(view.root, '全部类型', 'social_insurance')
    await setControl(view.root, '全部状态', 'confirmed')
    await click(byTest(view.root, 'search'))
    assert.deepEqual(view.state.calls.page.at(-1), { pageNo: 1, pageSize: 10, expenseMonth: '2026-09', expenseType: 'social_insurance', status: 'confirmed' })
    view.state.queue.page.push(new Error('SQL network stack'))
    await click(byTest(view.root, 'reset'))
    assert.deepEqual(view.state.calls.page.at(-1), { pageNo: 1, pageSize: 10, expenseMonth: undefined, expenseType: undefined, status: undefined })
    assert.match(textOf(view.root), /月度费用列表查询失败/)
    assert.doesNotMatch(textOf(view.root), /SQL|stack/)
    assert.equal(find(view.root, node => node.type === 'table').length, 0)
    await click(byTest(view.root, 'retry'))
    assert.equal(view.state.calls.page.length, 4)
    assert.equal(byTest(view.root, 'retry'), undefined)
    assert.equal(find(view.root, node => node.type === 'table').length, 1)
  } finally { view.unmount() }
})

test('PH2-041 真实新增表单绑定月份/两类费用/精确金额，保存后刷新列表', async () => {
  const view = mount()
  try {
    await flush()
    await click(byTest(view.root, 'create'))
    const form = byTest(view.root, 'form')
    for (const expected of ['费用月份', '费用类型', '本笔金额', '制造费用', '五险一金']) assert.ok(textOf(form).includes(expected), expected)
    await setControl(form, '请选择费用月份', '2026-10')
    await setControl(form, '请选择费用类型', 'social_insurance')
    await setControl(form, '请输入本笔费用金额', '9999999999999999.99')
    await click(byTest(view.root, 'save'))
    const payload = view.state.calls.create[0]
    assert.deepEqual({ ...payload, requestId: 'generated' }, { expenseMonth: '2026-10', expenseType: 'social_insurance', totalAmount: '9999999999999999.99', requestId: 'generated' })
    assert.match(payload.requestId, /^[\da-f-]{36}$/i)
    assert.equal(view.state.calls.page.length, 2)
    assert.equal(view.form.visible.value, false)
    assert.deepEqual(view.state.messages, ['月度费用录入成功，待确认'])
  } finally { view.unmount() }
})

test('PH2-041 修改失败和非true响应保留草稿/基线，仅严格成功后关闭并刷新', async () => {
  const view = mount()
  try {
    await flush()
    await click(byButton(view.root, '修改金额'))
    await setControl(view.root, '请输入本笔费用金额', '1200.00')
    view.state.queue.update.push(new Error('network SQL stack'), { success: true }, true)
    for (let attempt = 0; attempt < 2; attempt++) {
      await click(byTest(view.root, 'save'))
      assert.equal(view.form.visible.value, true)
      assert.equal(view.form.form.totalAmount, '1200.00')
      assert.match(textOf(view.root), /月度费用修改失败/)
      assert.doesNotMatch(textOf(view.root), /SQL|stack/)
      assert.ok(byTest(view.root, 'restart'))
      assert.equal(view.state.calls.page.length, 1)
      assert.equal(view.state.messages.length, 0)
    }
    assert.deepEqual(view.state.calls.update[0], view.state.calls.update[1])
    assert.equal(view.state.calls.update[0].id, record.id)
    assert.equal(view.state.calls.update[0].expectedTotalAmount, '1000.00')
    await click(byTest(view.root, 'save'))
    assert.equal(view.state.calls.update.length, 3)
    assert.equal(view.state.calls.page.length, 2)
    assert.equal(view.form.visible.value, false)
    assert.deepEqual(view.state.messages, ['月度费用修改成功'])
  } finally { view.unmount() }
})

test('PH2-041 真实Form向Dialog传递读取/保存期间禁止关闭的beforeClose契约', async () => {
  const view = mount({ page: false })
  try {
    const reading = deferred()
    view.state.queue.get.push(reading.promise)
    const opening = view.vm.open('update', record.id)
    await flush()
    let closed = 0
    const done = () => { closed++ }
    view.dialog.beforeClose(done)
    assert.equal(closed, 0)
    assert.equal(view.form.visible.value, true)
    assert.equal(view.dialog.closeOnPressEscape, false)
    reading.resolve({ record: { ...record }, monthly: null })
    await opening
    await flush()
    assert.equal(view.dialog.closeOnPressEscape, true)
    await setControl(view.root, '请输入本笔费用金额', '1200.00')
    const writing = deferred()
    view.state.queue.update.push(writing.promise)
    const saving = byTest(view.root, 'save').props.onClick()
    await flush()
    view.dialog.beforeClose(done)
    await click(byTest(view.root, 'cancel'))
    assert.equal(closed, 0)
    assert.equal(view.form.visible.value, true)
    assert.equal(view.dialog.closeOnPressEscape, false)
    assert.equal(byTest(view.root, 'cancel').props.disabled, true)
    assert.equal(byTest(view.root, 'save').props.loading, true)
    writing.resolve(true)
    await saving
    await view.vm.open('create')
    await flush()
    view.dialog.beforeClose(done)
    assert.equal(closed, 1)
    assert.equal(view.form.visible.value, false)
  } finally { view.unmount() }
})

const monthly = {
  groupId: record.groupId, expenseMonth: record.expenseMonth, expenseType: record.expenseType,
  version: '7', confirmedTotalAmount: '10000.00', totalBasis: '12000.00', projectAmount: '10000.00',
  companyAmount: '0.00', allocatedTotal: '10000.00', tailProjectId: '9223372036854775803', tailProjectCode: 'XM002',
  allocations: [
    { projectId: '9223372036854775804', projectCode: 'XM001', projectName: '加工项目甲', basis: '4000.00', ratio: '0.333333333333333333', unroundedAmount: '3333.333333333333333333', roundedAmount: '3333.33', tailAdjustment: '0.00', amount: '3333.33' },
    { projectId: '9223372036854775803', projectCode: 'XM002', projectName: '维修项目乙', basis: '8000.00', ratio: '0.666666666666666667', unroundedAmount: '6666.666666666666666667', roundedAmount: '6666.67', tailAdjustment: '0.00', amount: '6666.67' }
  ]
}

test('PH2-045 真实详情显示当前月度分摊及财务字段，单笔金额和内部ID不混入月额', async () => {
  const view = mount({ detail: true, permissions: ['query'] })
  try {
    view.state.monthly = structuredClone(monthly)
    await view.vm.open(record.id)
    await flush()
    const text = textOf(view.root)
    for (const label of ['当月已确认总额', '当月工费总基数', '项目分摊合计', '公司成本转入', '分摊合计', '项目编号', '项目名称', '当月工费基数（元）', '分摊比例', '舍入前金额（元）', '四舍五入金额（元）', '实际尾差调整（元）', '最终分摊金额（元）']) assert.ok(text.includes(label), label)
    for (const value of ['1000.00', '10000.00', '12000.00', 'XM001', 'XM002', '加工项目甲', '维修项目乙', '3333.33', '6666.67', '33.33%', '66.66%', '尾差首选项目']) assert.ok(text.includes(value), value)
    assert.doesNotMatch(text, /922337203685477580|groupId|allocationVersion/)
    assert.deepEqual(view.state.calls.get, [{ id: record.id }])
    assert.equal(byButton(view.root, '修改金额'), undefined)
    assert.equal(byButton(view.root, '确认费用'), undefined)
    assert.match(textOf(byTest(view.root, 'record')), /1000\.00/)
    const current = byTest(view.root, 'snapshot-current')
    assert.equal(fieldText(current, 'confirmedTotalAmount'), '10000.00')
    assert.doesNotMatch(textOf(current), /本笔金额/)
  } finally { view.unmount() }
})

const fieldText = (root, field) => {
  const node = find(root, node => node.props['data-field'] === field)[0]
  assert.ok(node, `需要展示财务字段：${field}`)
  const text = textOf(node).trim()
  assert.match(text, /^-?\d+(?:\.\d+)?\s*元$/, `财务金额应含单位：${field}`)
  return text.replace(/\s*元$/, '')
}
const dialogWith = (root, testName) => find(root, node => node.type === 'dialog' && byTest(node, testName))[0]

test('PH2-045 未确认分摊保持明确空态，无项目结果只显示公司去向', async () => {
  const view = mount({ detail: true })
  try {
    await view.vm.open(record.id)
    await flush()
    assert.match(textOf(view.root), /尚无已确认费用的有效分摊/)
    assert.equal(find(view.root, node => node.props['data-field'] === 'allocatedTotal').length, 0)
    view.state.monthly = {
      ...structuredClone(monthly), totalBasis: '0.00', projectAmount: '0.00', companyAmount: '10000.00',
      tailProjectId: undefined, tailProjectCode: undefined, allocations: []
    }
    await view.vm.refresh()
    await flush()
    const current = byTest(view.root, 'snapshot-current')
    assert.equal(fieldText(current, 'projectAmount'), '0.00')
    assert.equal(fieldText(current, 'companyAmount'), '10000.00')
    assert.equal(fieldText(current, 'allocatedTotal'), '10000.00')
    assert.doesNotMatch(textOf(current), /XM00|加工项目甲|维修项目乙|伪项目|尚无已确认费用/)
    assert.match(textOf(current), /公司成本/)
    assert.equal(find(current, node => node.type === 'cell').length, 0)
  } finally { view.unmount() }
})

test('PH2-045 多行负尾差按API逐行展示，最终金额非负且不误称全归首选项目', async () => {
  const view = mount({ detail: true })
  try {
    view.state.monthly = {
      ...structuredClone(monthly), confirmedTotalAmount: '0.03', totalBasis: '50.00',
      projectAmount: '0.03', companyAmount: '0.00', allocatedTotal: '0.03', tailProjectId: '9223372036854775710', tailProjectCode: 'WC001',
      allocations: Array.from({ length: 5 }, (_, index) => ({
        projectId: `92233720368547757${index + 10}`, projectCode: `WC00${index + 1}`, projectName: `尾差项目${index + 1}`,
        basis: '10.00', ratio: '0.2', unroundedAmount: '0.006', roundedAmount: '0.01',
        tailAdjustment: index < 2 ? '-0.01' : '0.00', amount: index < 2 ? '0.00' : '0.01'
      }))
    }
    await view.vm.open(record.id)
    await flush()
    const current = byTest(view.root, 'snapshot-current')
    const adjustments = find(current, node => node.props['data-column'] === '实际尾差调整（元）')[0]
    const amounts = find(current, node => node.props['data-column'] === '最终分摊金额（元）')[0]
    assert.equal(find(adjustments, node => node.type === 'cell' && textOf(node).includes('-0.01')).length, 2)
    assert.equal(find(amounts, node => node.type === 'cell').length, 5)
    assert.doesNotMatch(textOf(amounts), /-0\.01/)
    assert.equal(fieldText(current, 'allocatedTotal'), '0.03')
    assert.match(textOf(current), /尾差首选项目/)
    assert.doesNotMatch(textOf(current), /全部.{0,8}(WC001|首选项目)/)
  } finally { view.unmount() }
})

test('PH2-045 历史按需分页并分别显示前后快照，返回当前不累计历史且支持无record重算快照', async () => {
  const view = mount({ detail: true })
  try {
    view.state.monthly = structuredClone(monthly)
    const beforeMonthly = {
      ...structuredClone(monthly), confirmedTotalAmount: '9800.00', projectAmount: '9800.00', allocatedTotal: '9800.00',
      allocations: [
        { ...monthly.allocations[0], unroundedAmount: '3266.666666666666666667', roundedAmount: '3266.67', amount: '3266.67' },
        { ...monthly.allocations[1], unroundedAmount: '6533.333333333333333333', roundedAmount: '6533.33', amount: '6533.33' }
      ]
    }
    const changed = {
      id: '9223372036854775799', actionType: 'monthly_expense_update', actionName: '修改月度费用',
      recordId: record.id, operatorName: '财务丙', operateTime: '2026-10-21 11:15:00', reason: '调整本笔金额',
      beforeSnapshot: { record: { ...record, status: 'confirmed', totalAmount: '800.00' }, monthly: beforeMonthly },
      afterSnapshot: { record: { ...record, status: 'confirmed' }, monthly: structuredClone(monthly) }
    }
    const recalculated = {
      ...changed, id: '9223372036854775798', actionType: 'monthly_expense_recalculate', actionName: '工费变更自动重算',
      beforeSnapshot: { record: null, monthly: structuredClone(monthly) },
      afterSnapshot: { monthly: {
        ...structuredClone(monthly), totalBasis: '20000.00', allocations: [
          { ...monthly.allocations[0], ratio: '0.2', unroundedAmount: '2000.00', roundedAmount: '2000.00', amount: '2000.00' },
          { ...monthly.allocations[1], basis: '16000.00', ratio: '0.8', unroundedAmount: '8000.00', roundedAmount: '8000.00', amount: '8000.00' }
        ]
      } }
    }
    view.state.queue['history-page'].push({ list: [changed], total: 20 }, { list: [recalculated], total: 20 })
    await view.vm.open(record.id)
    await flush()
    assert.equal(view.state.calls['history-page'].length, 0)
    await click(byTest(view.root, 'history'))
    assert.deepEqual(view.state.calls['history-page'][0], { groupId: record.groupId, pageNo: 1, pageSize: 10 })
    await click(byTest(view.root, 'history-select'))
    const before = byTest(view.root, 'snapshot-before'), after = byTest(view.root, 'snapshot-after')
    assert.equal(fieldText(before, 'confirmedTotalAmount'), '9800.00')
    assert.equal(fieldText(after, 'confirmedTotalAmount'), '10000.00')
    assert.match(textOf(before), /800\.00/)
    assert.match(textOf(after), /1000\.00/)
    assert.match(textOf(view.root), /财务丙/)
    assert.doesNotMatch(textOf(view.root), /92233720368547757|monthly_expense_update/)
    await click(byTest(view.root, 'current'))
    assert.equal(fieldText(byTest(view.root, 'snapshot-current'), 'confirmedTotalAmount'), '10000.00')
    assert.equal(byTest(view.root, 'snapshot-before'), undefined)
    assert.equal(byTest(view.root, 'snapshot-after'), undefined)
    await click(byTest(view.root, 'history'))
    assert.equal(view.state.calls['history-page'].length, 1)
    const pagination = find(view.root, node => node.type === 'pagination')[0]
    pagination.props['onUpdate:page'](2)
    await pagination.props.onPagination()
    await flush()
    assert.deepEqual(view.state.calls['history-page'][1], { groupId: record.groupId, pageNo: 2, pageSize: 10 })
    await click(byTest(view.root, 'history-select'))
    assert.equal(fieldText(byTest(view.root, 'snapshot-before'), 'confirmedTotalAmount'), '10000.00')
    assert.equal(fieldText(byTest(view.root, 'snapshot-after'), 'confirmedTotalAmount'), '10000.00')
    assert.equal(fieldText(byTest(view.root, 'snapshot-before'), 'totalBasis'), '12000.00')
    assert.equal(fieldText(byTest(view.root, 'snapshot-after'), 'totalBasis'), '20000.00')
    assert.match(textOf(view.root), /重算月度费用/)
    assert.doesNotMatch(textOf(byTest(view.root, 'snapshot-before')), /本笔金额/)
  } finally { view.unmount() }
})

test('PH2-045 当前及历史读取失败显性重试，不以空表或零金额掩盖失败', async () => {
  const view = mount({ detail: true })
  try {
    view.state.monthly = structuredClone(monthly)
    view.state.queue.get.push(new Error('database SQL stack'))
    await view.vm.open(record.id)
    await flush()
    assert.ok(byTest(view.root, 'detail-retry'))
    assert.match(textOf(view.root), /月度费用.*失败/)
    assert.doesNotMatch(textOf(view.root), /SQL|stack/)
    assert.equal(byTest(view.root, 'snapshot-current'), undefined)
    await click(byTest(view.root, 'detail-retry'))
    assert.equal(view.state.calls.get.length, 2)
    assert.ok(byTest(view.root, 'snapshot-current'))
    view.state.queue['history-page'].push(new Error('history SQL stack'))
    await click(byTest(view.root, 'history'))
    assert.ok(byTest(view.root, 'history-retry'))
    assert.match(textOf(view.root), /月度费用.*失败/)
    assert.doesNotMatch(textOf(view.root), /暂无操作历史|SQL|stack/)
    assert.equal(find(view.root, node => node.type === 'table').length, 0)
    assert.equal(byTest(view.root, 'snapshot-before'), undefined)
    assert.equal(byTest(view.root, 'snapshot-after'), undefined)
    await click(byTest(view.root, 'history-retry'))
    assert.equal(view.state.calls['history-page'].length, 2)
    assert.match(textOf(view.root), /暂无操作历史/)
  } finally { view.unmount() }
})

test('PH2-045 快速切换、关闭和卸载均拒绝迟到详情覆盖最新界面', async () => {
  const view = mount({ detail: true })
  let mounted = true
  try {
    const first = deferred(), second = deferred()
    const laterRecord = { ...record, id: '9223372036854775801', expenseMonth: '2026-11', totalAmount: '2222.00' }
    view.state.queue.get.push(first.promise, second.promise)
    const firstOpen = view.vm.open(record.id)
    await flush()
    const secondOpen = view.vm.open(laterRecord.id)
    await flush()
    second.resolve({ record: laterRecord, monthly: null })
    await secondOpen
    first.resolve({ record: { ...record }, monthly: structuredClone(monthly) })
    await firstOpen
    await flush()
    assert.match(textOf(byTest(view.root, 'record')), /2222\.00/)
    assert.doesNotMatch(textOf(byTest(view.root, 'record')), /1000\.00/)
    const closedRequest = deferred()
    view.state.queue.get.push(closedRequest.promise)
    const closingRefresh = view.vm.refresh()
    await flush()
    find(view.root, node => node.type === 'dialog')[0].props.onRequestClose()
    await flush()
    closedRequest.resolve({ record: { ...laterRecord, totalAmount: '7777.00' }, monthly: null })
    await closingRefresh
    await flush()
    assert.equal(find(view.root, node => node.type === 'dialog').length, 0)
    view.state.record = laterRecord
    await view.vm.open(laterRecord.id)
    const unmountedRequest = deferred()
    view.state.queue.get.push(unmountedRequest.promise)
    const unmountedRefresh = view.vm.refresh()
    await flush()
    view.unmount(); mounted = false
    unmountedRequest.resolve({ record: { ...laterRecord, totalAmount: '8888.00' }, monthly: null })
    await unmountedRefresh
    await flush()
    assert.equal(view.root.children.length, 0)
    assert.deepEqual(view.state.calls.get.slice(0, 2), [{ id: record.id }, { id: laterRecord.id }])
  } finally { if (mounted) view.unmount() }
})

test('PH2-045 列表详情动作接真实表单，修改及确认成功同时刷新列表和已开详情', async () => {
  const view = mount()
  try {
    await flush()
    view.state.monthly = structuredClone(monthly)
    await click(byTest(view.root, 'detail'))
    const detailDialog = dialogWith(view.root, 'record')
    assert.ok(detailDialog)
    await click(byButton(detailDialog, '修改金额'))
    assert.equal(view.form.mode.value, 'update')
    await setControl(view.root, '请输入本笔费用金额', '1200.00')
    view.state.record.totalAmount = '1200.00'
    await click(byTest(view.root, 'save'))
    assert.equal(view.state.calls.page.length, 2)
    assert.equal(view.state.calls.get.length, 3)
    assert.match(textOf(byTest(view.root, 'record')), /1200\.00/)
    assert.equal(fieldText(byTest(view.root, 'snapshot-current'), 'confirmedTotalAmount'), '10000.00')
    await click(byButton(dialogWith(view.root, 'record'), '确认费用'))
    assert.equal(view.form.mode.value, 'confirm')
    view.state.record.status = 'confirmed'
    view.state.record.confirmTime = '2026-10-21 12:00:00'
    view.state.record.monthlyTotalAmount = '11200.00'
    view.state.monthly = {
      ...view.state.monthly, confirmedTotalAmount: '11200.00', projectAmount: '11200.00', allocatedTotal: '11200.00',
      allocations: [
        { ...monthly.allocations[0], unroundedAmount: '3733.333333333333333333', roundedAmount: '3733.33', amount: '3733.33' },
        { ...monthly.allocations[1], unroundedAmount: '7466.666666666666666667', roundedAmount: '7466.67', amount: '7466.67' }
      ]
    }
    await click(byTest(view.root, 'save'))
    assert.equal(view.state.calls.page.length, 3)
    assert.equal(view.state.calls.get.length, 5)
    assert.equal(view.state.calls.confirm[0].id, record.id)
    assert.equal(view.state.calls.confirm[0].expectedTotalAmount, '1200.00')
    assert.equal(byButton(dialogWith(view.root, 'record'), '确认费用'), undefined)
    assert.match(textOf(byTest(view.root, 'record')), /已确认/)
    assert.equal(fieldText(byTest(view.root, 'snapshot-current'), 'confirmedTotalAmount'), '11200.00')
  } finally { view.unmount() }
})
