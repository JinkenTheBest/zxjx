import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'
import ts from 'typescript'

const pcSelector = new URL('../../src/components/ProjectSelect/index.vue', import.meta.url)
const h5Selector = new URL('../../../../mobile-h5/src/components/ProjectSelectField.vue', import.meta.url)
const pcPage = new URL('../../src/views/project/processTask/index.vue', import.meta.url)
const h5Page = new URL('../../../../mobile-h5/src/views/projectBusiness/ProcessTasksPage.vue', import.meta.url)
const longId = '9223372036854775806'
function functions(path, names, bindings) {
  const source = readFileSync(path, 'utf8').match(/<script[^>]*>([\s\S]*?)<\/script>/)[1]
  const file = ts.createSourceFile('component.ts', source, ts.ScriptTarget.Latest, true)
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

for (const [platform, selector, page] of [['PC', pcSelector, pcPage], ['H5', h5Selector, h5Page]]) {
  test(`${platform}: restricted selector excludes repair and unknown types, preserving full IDs`, () => {
    const { mergeProjects } = functions(selector, ['mergeProjects'], { props: { projectType: 'PROCESS' } })
    assert.deepEqual(mergeProjects([[{ id: longId, projectType: 'PROCESS' }, { id: '2', projectType: 'REPAIR' }],
      [{ id: '3' }]]), [{ id: longId, projectType: 'PROCESS' }])
  })
  test(`${platform}: default selector still supports all projects`, () => {
    const { mergeProjects } = functions(selector, ['mergeProjects'], { props: {} })
    assert.equal(mergeProjects([[{ id: '1', projectType: 'REPAIR' }, { id: '2' }]]).length, 2)
  })
  test(`${platform}: page query sends project type without losing long ID`, async () => {
    let params
    const get = async query => { params = query; return { list: [] } }
    const { getPage } = functions(selector, ['getPage'], {
      props: { projectType: 'PROCESS', scope: 'data' },
      ProjectBaseApi: { getProjectPage: get }, getProjectOptions: get
    })
    await getPage({ id: longId })
    assert.equal(params.projectType, 'PROCESS')
    assert.equal(params.id, longId)
  })
  test(`${platform}: filtered selector cannot select during loading or after a failed request`, () => {
    for (const [loading, error] of [[true, false], [false, true], [false, false]]) {
      const { isOptionDisabled } = functions(selector, ['isOptionDisabled'], {
        props: { projectType: 'PROCESS' }, loading: { value: loading }, loadError: { value: error },
        disabledIds: { value: new Set() }
      })
      assert.equal(isOptionDisabled({ id: longId, projectType: 'PROCESS' }), loading || error)
      assert.equal(isOptionDisabled({ id: '2', projectType: 'REPAIR' }), true)
    }
  })
  test(`${platform}: generation validates project type before posting and rejects failed reads`, async () => {
    for (const projectType of ['REPAIR', undefined, 'PROCESS', 'FAIL']) {
      const calls = []
      const projectApi = { getProject: async () => {
        if (projectType === 'FAIL') throw new Error('读取失败')
        return { id: longId, projectType }
      } }
      const api = { generateFromTemplate: async value => { calls.push(value); return true } }
      const bindings = {
        generateLoading: { value: false }, saving: { value: false }, can: () => true,
        canCreate: { value: true }, generateForm: { projectId: longId, templateId: '7' },
        generateProjectId: { value: longId }, templateId: { value: '7' }, normalizePositiveLong: value => value,
        generateErrorMessage: { value: '' }, generateOptionErrorMessage: { value: '' }, formError: { value: '' },
        ProjectBaseApi: projectApi, getProjectOption: projectApi.getProject, ProjectProcessTaskApi: api, api,
        message: { success() {}, error() {} }, showSuccessToast() {}, closeGenerateDialog() {},
        generateVisible: { value: true }, statusRefreshKey: { value: 0 }, load() {}, getList() {}
      }
      const name = platform === 'PC' ? 'submitGenerate' : 'generate'
      await functions(page, [name], bindings)[name]()
      assert.equal(calls.length, projectType === 'PROCESS' ? 1 : 0, String(projectType))
      if (calls.length) assert.equal(calls[0].projectId, longId)
    }
  })
}

test('PC: repair or unknown type cannot be dispatched; processing statuses remain unchanged', () => {
  const { canAssign, canWithdraw } = functions(pcPage, ['canAssign', 'canWithdraw'], {
    loading: { value: false }, errorMessage: { value: '' }
  })
  for (const projectType of ['REPAIR', undefined, 'PROCESS']) {
    const row = { projectType, status: 'pending', ownerDeptId: '1', ownerUserId: '2' }
    assert.equal(canAssign(row), projectType === 'PROCESS')
    assert.equal(canWithdraw(row), projectType === 'PROCESS')
    assert.equal(canAssign({ ...row, status: 'finished' }), false)
  }
})

test('H5: generation posts the same project and template validated before awaiting the request', async () => {
  const project = { value: longId }, template = { value: '7' }, calls = []
  const { generate } = functions(h5Page, ['generate'], {
    saving: { value: false }, can: () => true, generateProjectId: project, templateId: template,
    formError: { value: '' }, getProjectOption: async () => {
      project.value = '88'
      template.value = '99'
      return { id: longId, projectType: 'PROCESS' }
    }, api: { generateFromTemplate: async params => calls.push(params) }, showSuccessToast() {},
    generateVisible: { value: true }, statusRefreshKey: { value: 0 }, load() {}
  })
  await generate()
  assert.deepEqual(calls, [{ projectId: longId, templateId: '7' }])
})
