import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'
import axios, { AxiosError } from 'axios'

const pc = new URL('../../src/views/project/base/index.vue', import.meta.url)
const h5 = new URL('../../../../mobile-h5/src/views/projectBusiness/ProjectsPage.vue', import.meta.url)
function pageFunctions(path, names, bindings) {
  const source = readFileSync(path, 'utf8')
  const script = source.match(/<script[^>]*>([\s\S]*?)<\/script>/)?.[1] ?? source
  const file = ts.createSourceFile('page.ts', script, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
  const selected = file.statements.filter(statement =>
    (ts.isVariableStatement(statement) && statement.declarationList.declarations.some(declaration => names.includes(declaration.name.getText(file))))
    || (ts.isFunctionDeclaration(statement) && names.includes(statement.name?.getText(file))))
  assert.equal(selected.length, names.length)
  const code = ts.transpileModule(selected.map(statement => statement.getText(file)).join('\n')
    + `\nexport { ${names.join(',')} }`, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}
const { formatDisplayDate } = pageFunctions(new URL('../../src/utils/dateDisplay.ts', import.meta.url), ['formatDisplayDate'], {})

test('PC: customer loading network failure shows a Chinese business message', async () => {
  const error = { value: '' }
  const { loadCustomers } = pageFunctions(pc, ['loadCustomers'], {
    axios, customerOptions: { value: [] }, customersLoading: { value: false }, createErrorMessage: error,
    ProjectCustomerApi: { getCustomerSimpleList: async () => { throw new AxiosError('Network Error', 'ERR_NETWORK') } }
  })
  await loadCustomers()
  assert.match(error.value, /项目客户选择加载失败：网络异常/)
  assert.doesNotMatch(error.value, /Network Error/)
})

test('PC: editing restores the selected customer and the saved dates', async () => {
  const form = {}
  const { openEditDialog } = pageFunctions(pc, ['openEditDialog'], {
    processQuantityLocked: { value: false },
    createForm: form, formMode: { value: 'create' }, resetCreateForm() {}, createDialogVisible: { value: false },
    createSaving: { value: false }, createErrorMessage: { value: '' }, derivedFields: {}, loadCustomers: async () => {},
    formatDisplayDate, toFormString: value => String(value ?? ''), ProjectBaseApi: { getProject: async () => ({
      id: '9', customerId: '123456789012345678', customerName: '旧自由文本', projectType: 'REPAIR', productQty: '1',
      startDate: [2026, 11, 1], planFinishDate: [2026, 11, 13], returnToFactoryDate: [2026, 11, 2]
    }) }
  })
  await openEditDialog('9')
  assert.equal(form.customerId, '123456789012345678')
  assert.equal(Object.hasOwn(form, 'customerName'), false)
  assert.equal(form.startDate, '2026-11-01')
  assert.equal(form.planFinishDate, '2026-11-13')
  assert.equal(form.returnToFactoryDate, '2026-11-02')
})

test('PC: editing uses the server quantity lock and clears it for an unlocked project', async () => {
  const lock = { value: false }, form = {}
  let locked = true
  const { openEditDialog } = pageFunctions(pc, ['openEditDialog'], {
    processQuantityLocked: lock, createForm: form, formMode: { value: 'create' }, resetCreateForm() {},
    createDialogVisible: { value: false }, createSaving: { value: false }, createErrorMessage: { value: '' },
    derivedFields: {}, loadCustomers: async () => {}, formatDisplayDate, toFormString: value => String(value ?? ''),
    ProjectBaseApi: { getProject: async () => ({ id: '9', productQty: '100', processQuantityLocked: locked }) }
  })
  await openEditDialog('9'); assert.equal(lock.value, true); assert.equal(form.productQty, '100')
  locked = false
  await openEditDialog('9'); assert.equal(lock.value, false)
})

for (const platform of ['PC', 'H5']) {
  function setup(customerId, updating = false) {
    const calls = []
    const form = { id: updating ? '9' : undefined, projectName: '测试项目', projectType: 'REPAIR', customerId,
      customerName: '不应提交的自由文本', productName: '', specModel: '', productQty: '1', productUnit: '台',
      contractAmount: '', customData: {}, remark: '' }
    const api = { createProject: async data => { calls.push(data); return '9' },
      updateProject: async data => { calls.push(data); return true } }
    const error = { value: '' }
    let submit
    if (platform === 'PC') {
      submit = pageFunctions(pc, ['isPositiveDecimal', 'validateForm', 'submitForm'], {
        createForm: form, fieldErrors: {}, customFieldsValid: { value: true }, toFormString: value => String(value ?? ''),
        createSaving: { value: false }, formMode: { value: updating ? 'update' : 'create' }, createErrorMessage: error,
        ProjectBaseApi: api, message: { success() {} }, createDialogVisible: { value: true }, queryParams: {}, getList() {}
      }).submitForm
    } else {
      submit = pageFunctions(h5, ['save'], { form: { value: form }, saving: { value: false }, can: () => true,
        formError: error, ProjectBaseApi: api, showSuccessToast() {}, statusRefresh: { value: 0 }, formVisible: { value: true }, load() {}
      }).save
    }
    return { submit, calls }
  }
  test(`${platform}: missing customer prevents project submission`, async () => {
    const { submit, calls } = setup(undefined)
    await submit()
    assert.equal(calls.length, 0)
  })
  for (const updating of [false, true]) {
    test(`${platform}: ${updating ? 'reassignment' : 'creation'} sends stable customer ID, never free text`, async () => {
      const { submit, calls } = setup('123456789012345678', updating)
      await submit()
      assert.equal(calls.length, 1)
      assert.equal(calls[0].customerId, '123456789012345678')
      assert.equal(Object.hasOwn(calls[0], 'customerName'), false)
      if (updating) assert.equal(calls[0].id, '9')
    })
  }
}
