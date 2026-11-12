import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import { createRequire } from 'node:module'
import ts from 'typescript'
import * as Vue from 'vue'
import * as confirmAction from '../../src/views/project/shared/confirmProjectAction.mjs'

const read = (file) => readFileSync(new URL(`../../src/${file}`, import.meta.url), 'utf8')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')
const mountLogic = (file, props, dependencies, messages = {}) => {
  const source = read(file).replace(/<script([^>]*)>/, '<script$1>\nimport { useMessage } from "@test/message"')
  const descriptor = compiler.parse(source).descriptor
  const script = compiler.compileScript(descriptor, { id: 'purchase-gate-test' })
  const code = ts.transpileModule(script.content, { compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
  } }).outputText
  const imports = { vue: Vue, '@test/message': { useMessage: () => messages }, ...dependencies }
  const module = { exports: {} }
  new Function('require', 'module', 'exports', code)((id) => {
    assert.ok(id in imports, `Unexpected import: ${id}`)
    return imports[id]
  }, module, module.exports)
  const component = module.exports.default
  component.render = () => null
  const renderer = Vue.createRenderer({
    createComment: () => ({}), insert() {}, remove() {}, parentNode() {}, nextSibling() {}
  })
  const app = renderer.createApp(component, props)
  const vm = app.mount({})
  return { state: vm.$.setupState, instance: vm.$, app }
}

test('purchase process settings explains permission-based nodes only for the purchase binding', () => {
  const source = read('views/project/shared/ApprovalProcessSettings.vue')
  assert.match(source, /v-if="props\.objectCode === 'project_plan_approval'"[\s\S]*?采购节点按节点办理人员的采购权限识别/)
  assert.match(source, /缺少采购权限节点的流程不允许保存/)
})

test('purchase binding rejection preserves the dialog and selected process without saved or success', async () => {
  const writes = [], successes = []
  const config = { id: 1, objectCode: 'project_plan_approval', defaultProcessKey: 'old' }
  const reason = '采购流程设置失败：缺少具备采购权限的节点，请配置采购人员'
  const view = mountLogic('views/project/shared/ApprovalProcessSettings.vue', {
    objectCode: 'project_plan_approval', objectName: '计划审批'
  }, {
    '@/api/bpm/definition': { getSimpleProcessDefinitionList: async () => [{ key: 'old' }, { key: 'new' }] },
    '@/api/project/applicationProcess': {
      getApplicationProcessConfig: async () => config,
      saveApplicationProcessConfig: async (value) => { writes.push(value); throw new Error(reason) }
    },
    '@/utils/permission': { checkPermi: () => true }
  }, { success: (text) => successes.push(text) })
  await view.state.open()
  view.state.selectedKey = 'new'
  await view.state.save()
  assert.equal(writes[0].defaultProcessKey, 'new')
  assert.equal(view.state.visible, true)
  assert.equal(view.state.selectedKey, 'new')
  assert.equal(view.state.errorMessage, reason)
  assert.equal(view.state.saving, false)
  assert.deepEqual(successes, [])
  assert.equal(view.instance.emitted?.saved, undefined)
  view.app.unmount()
})

test('purchase approval rejection is handled and preserves current task and opinion', async () => {
  const successes = [], logs = [], writes = []
  const originalError = console.error
  console.error = (...args) => logs.push(args)
  const error = new Error('采购节点审批失败：第1行未填写采购单价，不允许通过')
  const task = { id: 'purchase-task', name: '采购办理' }
  let reads = 0
  const view = mountLogic('views/project/shared/ProjectApplicationApprovalActions.vue', {
    processInstanceId: 'purchase-process', applicationNo: 'CG-027'
  }, {
    '@/api/project/approval': {
      ProjectApprovalApi: { getDetail: async () => { reads += 1; return { approvalDetail: { todoTask: task } } } },
      approveApprovalTask: async (value) => { writes.push(value); throw error },
      rejectApprovalTask: async () => true
    },
    '@/views/project/shared/confirmProjectAction.mjs': confirmAction
  }, { confirm: async () => {}, success: (text) => successes.push(text) })
  try {
    await Promise.resolve()
    view.state.reason = '请核对采购价格'
    await view.state.runAction('approve')
    assert.deepEqual(writes, [{ id: task.id, reason: '请核对采购价格' }])
    assert.equal(view.state.currentTask.id, task.id)
    assert.equal(view.state.reason, '请核对采购价格')
    assert.equal(reads, 1)
    assert.equal(view.state.submitting, false)
    assert.match(view.state.actionError, /当前审批节点通过失败/)
    assert.deepEqual(successes, [])
    assert.equal(view.instance.emitted?.completed, undefined)
    assert.equal(logs[0][1], error)
  } finally {
    console.error = originalError
    view.app.unmount()
  }
})

test('shared approval process settings accepts business object metadata', () => {
  const source = read('views/project/shared/ApprovalProcessSettings.vue')
  assert.match(source, /defineProps<\{[\s\S]*objectCode:\s*string[\s\S]*objectName:\s*string/)
  assert.match(source, /getApplicationProcessConfig\(props\.objectCode\)/)
  assert.match(source, /objectCode:\s*props\.objectCode/)
  assert.match(source, /objectName:\s*props\.objectName/)
  assert.doesNotMatch(source, /project_material_requisition/)
})

test('material, cost and plan approval pages expose the same process binding entry', () => {
  const pages = [
    ['materialRequisition/index.vue', 'project_material_requisition', '领料申请'],
    ['costApply/index.vue', 'project_cost_apply', '费用申请']
  ]
  for (const [page, objectCode, objectName] of pages) {
    const source = read(`views/project/${page}`)
    assert.match(source, /import ApprovalProcessSettings from '@\/views\/project\/shared\/ApprovalProcessSettings\.vue'/)
    assert.ok(source.includes(`object-code="${objectCode}"`), page)
    assert.ok(source.includes(`object-name="${objectName}"`), page)
    assert.match(source, /v-if="canConfigureProcess"/)
    assert.match(source, /project:object-def:create/)
    assert.match(source, /project:object-def:update/)
  }
})

test('计划与采购分别使用流程设置绑定', () => {
  const source = read('views/project/planApproval/index.vue')
  assert.ok(source.includes(":object-code=\"purchase ? 'project_plan_approval' : 'project_general_plan_approval'\""))
})
