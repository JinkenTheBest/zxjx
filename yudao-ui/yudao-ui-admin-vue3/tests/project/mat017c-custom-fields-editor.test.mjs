import assert from 'node:assert/strict'
import { after, before, test } from 'node:test'
import { readFile } from 'node:fs/promises'
import { createRequire } from 'node:module'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createServer } from 'vite'

const appRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const componentFile = path.join(appRoot, 'src/components/CustomFieldsEditor/index.vue')
const modelFile = path.join(appRoot, 'src/components/CustomFieldsEditor/model.ts')
const require = createRequire(import.meta.url)
const compiler = createRequire(require.resolve('@vitejs/plugin-vue'))('@vue/compiler-sfc')

const readOptional = async (file) => {
  try {
    return await readFile(file, 'utf8')
  } catch (error) {
    if (error?.code === 'ENOENT') return ''
    throw error
  }
}

let componentSource = ''
let model
let server

before(async () => {
  componentSource = await readOptional(componentFile)
  const modelSource = await readOptional(modelFile)
  if (!modelSource) return

  server = await createServer({
    appType: 'custom',
    configFile: false,
    root: appRoot,
    server: { middlewareMode: true },
    optimizeDeps: { noDiscovery: true }
  })
  model = await server.ssrLoadModule('/src/components/CustomFieldsEditor/model.ts')
})

after(async () => {
  await server?.close()
})

test('component exposes the approved plain-language v-model interface and compiles', () => {
  assert.ok(componentSource, 'CustomFieldsEditor component must exist')
  for (const label of ['字段名称', '字段内容', '新增字段', '删除']) {
    assert.ok(componentSource.includes(label), `missing user-facing label: ${label}`)
  }
  assert.match(componentSource, /defineModel<Record<string, unknown>>/)
  assert.doesNotMatch(componentSource, /JSON\.parse|JSON\.stringify|请输入\s*JSON/i)

  const descriptor = compiler.parse(componentSource, { filename: componentFile }).descriptor
  const script = compiler.compileScript(descriptor, {
    id: 'mat017c-custom-fields-editor',
    genDefaultAs: '__sfc_main'
  })
  const template = compiler.compileTemplate({
    source: descriptor.template.content,
    filename: componentFile,
    id: 'mat017c-custom-fields-editor',
    compilerOptions: { bindingMetadata: script.bindings }
  })
  assert.deepEqual(template.errors, [])
})

test('existing simple values round-trip without coercion until the user edits them', () => {
  assert.ok(model, 'CustomFieldsEditor model helpers must exist')
  const original = {
    text: 'A-01',
    count: 2,
    enabled: false,
    empty: null
  }
  const rows = model.createCustomFieldRows(original)

  assert.deepEqual(
    rows.map((row) => [row.name, row.valueText]),
    [
      ['text', 'A-01'],
      ['count', '2'],
      ['enabled', 'false'],
      ['empty', '']
    ]
  )
  assert.deepEqual(model.buildCustomFieldsValue(rows).value, original)

  const countRow = rows.find((row) => row.name === 'count')
  countRow.valueText = '3'
  countRow.valueTouched = true
  assert.deepEqual(model.buildCustomFieldsValue(rows).value, {
    text: 'A-01',
    count: '3',
    enabled: false,
    empty: null
  })
})

test('new values are strings and blank or duplicate names are rejected', () => {
  assert.ok(model, 'CustomFieldsEditor model helpers must exist')
  const rows = model.createCustomFieldRows({ existing: '保留' })
  rows.push(model.createEmptyCustomFieldRow())

  let result = model.buildCustomFieldsValue(rows)
  assert.equal(result.value, undefined)
  assert.equal(result.errors[rows[1].id], '请输入字段名称')

  rows[1].name = ' existing '
  result = model.buildCustomFieldsValue(rows)
  assert.equal(result.value, undefined)
  assert.equal(result.errors[rows[0].id], '字段名称不能重复')
  assert.equal(result.errors[rows[1].id], '字段名称不能重复')

  rows[1].name = '批次'
  rows[1].valueText = 'A-02'
  rows[1].valueTouched = true
  assert.deepEqual(model.buildCustomFieldsValue(rows), {
    value: { existing: '保留', 批次: 'A-02' },
    errors: {}
  })
})

test('complex legacy values are masked, retained and removed only by an explicit row delete', () => {
  assert.ok(model, 'CustomFieldsEditor model helpers must exist')
  const complexObject = { internal: ['x', 'y'] }
  const complexArray = [{ code: 1 }]
  const rows = model.createCustomFieldRows({ note: '可编辑', object: complexObject, list: complexArray })
  const objectRow = rows.find((row) => row.name === 'object')
  const listRow = rows.find((row) => row.name === 'list')

  assert.equal(objectRow.valueText, model.COMPLEX_VALUE_LABEL)
  assert.equal(listRow.valueText, model.COMPLEX_VALUE_LABEL)
  assert.equal(objectRow.complex, true)
  assert.equal(listRow.complex, true)
  assert.doesNotMatch(rows.map((row) => row.valueText).join(' '), /internal|"code"|\[\{|\{"/)

  const retained = model.buildCustomFieldsValue(rows).value
  assert.strictEqual(retained.object, complexObject)
  assert.strictEqual(retained.list, complexArray)

  const withoutObject = rows.filter((row) => row.id !== objectRow.id)
  assert.deepEqual(model.buildCustomFieldsValue(withoutObject).value, {
    note: '可编辑',
    list: complexArray
  })
})
