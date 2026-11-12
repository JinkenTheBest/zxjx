import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'
import ts from 'typescript'
import * as vue from 'vue'
import { parse, compileScript, compileTemplate } from 'vue/compiler-sfc'
import { renderToString } from 'vue/server-renderer'

const projectRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../../..')
const pcRoot = resolve(projectRoot, 'yudao-ui/yudao-ui-admin-vue3')

const readProjectFile = (relativePath) => readFile(resolve(projectRoot, relativePath), 'utf8')
const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')

const assertTokens = (source, tokens) => {
  for (const token of tokens) {
    assert.ok(source.includes(token), `missing token: ${token}`)
  }
}

const readBlock = (source, startToken, endToken) => {
  const start = source.indexOf(startToken)
  assert.notEqual(start, -1, `missing block start: ${startToken}`)
  const end = source.indexOf(endToken, start)
  assert.notEqual(end, -1, `missing block end: ${endToken}`)
  return source.slice(start, end)
}

const importDeleteMaterial = () =>
  import(
    pathToFileURL(resolve(pcRoot, 'src/views/project/material/deleteMaterialWithReason.mjs')).href
  )

const createDeferred = () => {
  let resolvePromise
  const promise = new Promise((resolve) => {
    resolvePromise = resolve
  })
  return { promise, resolve: resolvePromise }
}

test('seed and typed material API use the canonical route and real backend contracts', async () => {
  const [seed, apiSource] = await Promise.all([
    readProjectFile('db/seed.sql'),
    readPcFile('src/api/project/material/index.ts')
  ])

  assert.ok(seed.includes("'project/material/index'"), 'missing canonical material menu component')
  assertTokens(apiSource, [
    'ProjectMaterialPageReqVO extends PageParam',
    'ProjectMaterialSaveReqVO',
    'ProjectMaterialVO',
    'materialCode',
    'materialName',
    'specModel',
    'warningLevel',
    'status',
    'safeStock?: string',
    'maxStock?: string',
    'currentStock?: string',
    'availableStock?: string',
    'referencePrice?: string'
  ])
  assert.match(
    apiSource,
    /getMaterialPage:[\s\S]*?request\.get<PageResult<ProjectMaterialVO\[\]>>\(\{ url: '\/project\/material\/page', params \}\)/
  )
  assert.match(
    apiSource,
    /getMaterial:[\s\S]*?request\.get<ProjectMaterialVO>\(\{ url: '\/project\/material\/get', params: \{ id \} \}\)/
  )
  assert.match(
    apiSource,
    /createMaterial:[\s\S]*?request\.post<string>\(\{ url: '\/project\/material\/create', data \}\)/
  )
  assert.match(
    apiSource,
    /updateMaterial:[\s\S]*?request\.put<boolean>\(\{ url: '\/project\/material\/update', data \}\)/
  )
  assert.match(
    apiSource,
    /deleteMaterial:[\s\S]*?request\.delete<boolean>\(\{[\s\S]*?url: '\/project\/material\/delete',[\s\S]*?params: \{ id, reason \}[\s\S]*?\}\)/
  )
})

test('material response serializes every DECIMAL field as an exact JSON string', async () => {
  const source = await readProjectFile(
    'yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/material/vo/ProjectMaterialRespVO.java'
  )

  assertTokens(source, [
    'import com.fasterxml.jackson.databind.annotation.JsonSerialize;',
    'import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;'
  ])
  for (const field of [
    'safeStock',
    'maxStock',
    'currentStock',
    'availableStock',
    'referencePrice'
  ]) {
    assert.match(
      source,
      new RegExp(
        `@JsonSerialize\\(using = ToStringSerializer\\.class\\)\\s+private BigDecimal ${field};`
      ),
      `${field} must serialize as a JSON string`
    )
  }
})

test('material page provides filters, pagination, persistent recovery, detail and permission-gated actions', async () => {
  const source = await readPcFile('src/views/project/material/index.vue')

  assertTokens(source, [
    "defineOptions({ name: 'ProjectMaterial' })",
    'queryParams.materialCode',
    'queryParams.materialName',
    'queryParams.specModel',
    'queryParams.warningLevel',
    'queryParams.status',
    'ProjectMaterialApi.getMaterialPage',
    'onSuccess: (data: PageResult<MaterialRow[]>)',
    'ProjectMaterialApi.getMaterial',
    'createLatestRequest',
    'const runLatestListRequest = createLatestRequest()',
    'const runLatestDetailRequest = createLatestRequest()',
    '<Pagination',
    '@pagination="getList"',
    'v-if="errorMessage"',
    '@click="getList"',
    'detailErrorMessage',
    '@click="retryDetail"',
    '<MaterialForm',
    "v-hasPermi=\"['project:material:create']\"",
    "v-hasPermi=\"['project:material:update']\"",
    "v-hasPermi=\"['project:material:delete']\"",
    'deleteMaterialWithReason'
  ])

  const listBlock = readBlock(source, 'const getList = async () => {', '\nconst handleQuery')
  assertTokens(listBlock, [
    'await runLatestListRequest({',
    'await ProjectMaterialApi.getMaterialPage(params)',
    'args: [queryParams]',
    'onStart: () =>',
    'onSuccess:',
    'list.value = data.list',
    'total.value = data.total',
    'onError: () =>',
    'errorMessage.value =',
    'onFinish: () =>'
  ])

  const detailBlock = readBlock(source, 'const loadDetail = async (id: string) => {', '\nconst openDetail')
  assertTokens(detailBlock, [
    'await runLatestDetailRequest({',
    'await ProjectMaterialApi.getMaterial(materialId)',
    'args: [id]',
    'onStart: () =>',
    'onSuccess:',
    'detail.value = data',
    'onError: () =>',
    'detailErrorMessage.value =',
    'onFinish: () =>'
  ])
})

test('material form loads edits, validates backend fields and cannot double-submit', async () => {
  const source = await readPcFile('src/views/project/material/MaterialForm.vue')

  assertTokens(source, [
    'ProjectMaterialApi.getMaterial',
    'ProjectMaterialApi.createMaterial',
    'ProjectMaterialApi.updateMaterial',
    'formData.materialCode',
    'formData.materialName',
    'formData.specModel',
    'formData.unit',
    'formData.safeStock',
    'formData.maxStock',
    'formData.currentStock',
    'formData.availableStock',
    'formData.referencePrice',
    'formData.warningLevel',
    'formData.status',
    ':maxlength="64"',
    ':maxlength="200"',
    ':maxlength="32"',
    'inputmode="decimal"',
    'validateMaterialDecimal',
    '物料编码不能为空',
    '物料名称不能为空',
    '计量单位不能为空',
    '状态不能为空',
    'v-loading="detailLoading"',
    ':loading="submitLoading"',
    ':disabled="detailLoading || submitLoading || !!formLoadErrorMessage"',
    'if (detailLoading.value || submitLoading.value) return',
    'const detailLoading = ref(false)',
    'const submitLoading = ref(false)',
    'isBusy: () => submitLoading.value',
    'createMaterialSubmitLock',
    'buildMaterialSavePayload',
    'createMaterialFormAccessGuard',
    ':before-close="handleBeforeClose"',
    '@click="requestClose"',
    'createMaterialFormSession',
    'runMaterialSaveForSession',
    'const openSessionId = formSession.startSession()',
    'const submitSessionId = formSession.currentSession()',
    'formSession.isCurrent(sessionId)',
    'formSession.isCurrent(submitSessionId)'
  ])

  const submitBlock = readBlock(source, 'const submitForm = async () => {', '\n</script>')
  assertTokens(submitBlock, [
    'await formRef.value?.validate()',
    'submitLoading.value = true',
    'materialSubmitLock.run',
    'await ProjectMaterialApi.createMaterial(data)',
    'await ProjectMaterialApi.updateMaterial(data)',
    'message.success(',
    'closeDialog()',
    "emit('success')",
    'finally',
    'submitLoading.value = false'
  ])
  assert.ok(
    submitBlock.indexOf('submitLoading.value = true') <
      submitBlock.indexOf('await formRef.value?.validate()'),
    'the submit UI lock must be occupied before validation starts'
  )
  assertTokens(submitBlock, ['catch (error)', 'formSubmitErrorMessage.value =', '物料档案保存失败，当前输入已保留。'])
  assert.doesNotMatch(source, /<el-input-number/, 'decimal fields must not coerce values to Number')
  assert.doesNotMatch(source, /\b(?:Number|parseFloat|parseInt)\s*\(/)
  assert.doesNotMatch(source, /formLoading/, 'detail loading and submission must not share a lock')
})

test('material decimal validation preserves exact DECIMAL boundaries as strings', async () => {
  const { validateMaterialDecimal } = await importDeleteMaterial()

  for (const [value, scale] of [
    ['99999999999999.9999', 4],
    ['-99999999999999.9999', 4],
    ['9999999999999999.99', 2],
    ['-9999999999999999.99', 2],
    ['0.0000', 4],
    ['0.00', 2]
  ]) {
    assert.equal(validateMaterialDecimal(value, scale), true, `${value} must be valid`)
  }

  for (const [value, scale] of [
    ['100000000000000.0000', 4],
    ['99999999999999.99999', 4],
    ['10000000000000000.00', 2],
    ['9999999999999999.999', 2],
    [' 1.00 ', 2],
    [9999999999999999, 2]
  ]) {
    assert.equal(validateMaterialDecimal(value, scale), false, `${value} must be rejected`)
  }
})

test('material save payload excludes stock balances while preserving writable decimal strings', async () => {
  const { buildMaterialSavePayload } = await importDeleteMaterial()
  const formData = {
    id: 9,
    materialCode: ' MAT-009 ',
    materialName: ' 精密轴承 ',
    specModel: ' P4 ',
    unit: ' 件 ',
    safeStock: '99999999999999.9999',
    maxStock: '99999999999999.9999',
    currentStock: '99999999999999.9999',
    availableStock: '99999999999999.9999',
    referencePrice: '9999999999999999.99',
    status: 0
  }

  const payload = buildMaterialSavePayload(formData)

  assert.notStrictEqual(payload, formData)
  assert.equal(payload.materialCode, 'MAT-009')
  assert.equal(payload.materialName, '精密轴承')
  assert.equal(payload.specModel, 'P4')
  assert.equal(payload.unit, '件')
  for (const field of ['safeStock', 'maxStock', 'referencePrice']) {
    assert.equal(payload[field], formData[field])
    assert.equal(typeof payload[field], 'string')
  }
  assert.equal(Object.hasOwn(payload, 'currentStock'), false)
  assert.equal(Object.hasOwn(payload, 'availableStock'), false)
  assert.equal(formData.currentStock, '99999999999999.9999')
  assert.equal(formData.availableStock, '99999999999999.9999')
})

test('material submit lock is occupied synchronously and permits only one deferred request', async () => {
  const { createMaterialSubmitLock } = await importDeleteMaterial()
  const submitLock = createMaterialSubmitLock()
  const request = createDeferred()
  let requestCount = 0

  const submit = () =>
    submitLock.run(async () => {
      requestCount += 1
      await request.promise
    })

  const firstSubmit = submit()
  const duplicateSubmit = submit()
  assert.equal(requestCount, 1)
  assert.equal(await duplicateSubmit, false)

  request.resolve(true)
  assert.equal(await firstSubmit, true)

  const nextSubmit = submitLock.run(async () => {
    requestCount += 1
  })
  assert.equal(await nextSubmit, true)
  assert.equal(requestCount, 2)
})

test('a hanging material save blocks every close entry and a new session with an explicit warning', async () => {
  const { createMaterialFormAccessGuard, createMaterialSubmitLock } =
    await importDeleteMaterial()
  const request = createDeferred()
  const submitLock = createMaterialSubmitLock()
  const events = []
  let saving = false

  const accessGuard = createMaterialFormAccessGuard({
    isBusy: () => saving,
    onBlocked: () => events.push('blocked')
  })
  const hangingSubmit = submitLock.run(async () => {
    saving = true
    try {
      await request.promise
    } finally {
      saving = false
    }
  })

  for (const entry of ['cancel', 'close-icon', 'escape', 'backdrop']) {
    assert.equal(
      accessGuard.requestClose(() => events.push(`closed:${entry}`)),
      false,
      `${entry} must be blocked while saving`
    )
  }
  assert.equal(accessGuard.ensureIdle(), false, 'opening a new session must be blocked')
  assert.deepEqual(events, ['blocked', 'blocked', 'blocked', 'blocked', 'blocked'])

  request.resolve(true)
  assert.equal(await hangingSubmit, true)
  assert.equal(accessGuard.requestClose(() => events.push('closed')), true)
  assert.equal(accessGuard.ensureIdle(), true)

  const nextSubmit = submitLock.run(async () => events.push('submitted-again'))
  assert.equal(await nextSubmit, true)
  assert.deepEqual(events.slice(-2), ['closed', 'submitted-again'])
})

test('a hanging material detail load can close and switch while its stale result stays isolated', async () => {
  const { createMaterialFormAccessGuard, createMaterialFormSession } =
    await importDeleteMaterial()
  const older = createDeferred()
  const latest = createDeferred()
  const formSession = createMaterialFormSession()
  let detailLoading = false
  let submitLoading = false
  let formValue
  let closed = false

  const accessGuard = createMaterialFormAccessGuard({
    isBusy: () => submitLoading,
    onBlocked: () => assert.fail('detail loading must not block close or switch')
  })
  const loadForSession = async (sessionId, request) => {
    detailLoading = true
    const value = await request.promise
    if (!formSession.isCurrent(sessionId)) return
    formValue = value
    detailLoading = false
  }

  const olderSessionId = formSession.startSession()
  const olderLoad = loadForSession(olderSessionId, older)
  assert.equal(accessGuard.requestClose(() => (closed = true)), true)
  assert.equal(closed, true)
  assert.equal(accessGuard.ensureIdle(), true)

  const latestSessionId = formSession.startSession()
  const latestLoad = loadForSession(latestSessionId, latest)
  older.resolve({ id: 1, materialCode: 'STALE' })
  await olderLoad
  assert.equal(formValue, undefined)
  assert.equal(detailLoading, true)

  latest.resolve({ id: 2, materialCode: 'LATEST' })
  await latestLoad
  assert.deepEqual(formValue, { id: 2, materialCode: 'LATEST' })
  assert.equal(detailLoading, false)
})

test('material form sessions keep older edit and save completions from mutating a newer form', async () => {
  const { createMaterialFormSession } = await importDeleteMaterial()
  const formSession = createMaterialFormSession()
  const older = createDeferred()
  const latest = createDeferred()
  let formValue
  let loading = false

  const loadForSession = async (sessionId, deferred) => {
    loading = true
    const value = await deferred.promise
    if (!formSession.isCurrent(sessionId)) return
    formValue = value
    loading = false
  }

  const olderSessionId = formSession.startSession()
  const olderLoad = loadForSession(olderSessionId, older)
  const latestSessionId = formSession.startSession()
  const latestLoad = loadForSession(latestSessionId, latest)

  older.resolve({ id: 1, materialCode: 'OLD' })
  await olderLoad
  assert.equal(formValue, undefined)
  assert.equal(loading, true)

  latest.resolve({ id: 2, materialCode: 'LATEST' })
  await latestLoad
  assert.deepEqual(formValue, { id: 2, materialCode: 'LATEST' })
  assert.equal(loading, false)
  assert.equal(formSession.isCurrent(olderSessionId), false)
  assert.equal(formSession.currentSession(), latestSessionId)
})

test('an older material save cannot report success, refresh or close a newer form session', async () => {
  const { createMaterialFormSession, runMaterialSaveForSession } = await importDeleteMaterial()
  const formSession = createMaterialFormSession()
  const olderSave = createDeferred()
  const events = []

  const olderSessionId = formSession.startSession()
  const olderRun = runMaterialSaveForSession({
    formSession,
    sessionId: olderSessionId,
    save: () => olderSave.promise,
    onCurrentSuccess: async () => {
      events.push('success')
      events.push('refresh')
      events.push('close')
    }
  })

  formSession.startSession()
  olderSave.resolve(true)

  assert.equal(await olderRun, false)
  assert.deepEqual(events, [])
})

test('reasoned deletion names the material, trims the reason and reports success only after the API', async () => {
  const { deleteMaterialWithReason } = await importDeleteMaterial()
  const material = { id: 7, materialCode: 'MAT-007', materialName: '液压油' }
  const events = []
  let promptContent = ''

  const result = await deleteMaterialWithReason({
    material,
    promptReason: async (content) => {
      promptContent = content
      return { value: '  库存档案重复  ' }
    },
    deleteMaterial: async (id, reason) => events.push(['delete', id, reason]),
    onInvalidReason: (message) => events.push(['invalid', message]),
    onDeleted: async () => events.push(['success'])
  })

  assert.equal(result, true)
  assert.match(promptContent, /MAT-007/)
  assert.match(promptContent, /液压油/)
  assert.match(promptContent, /删除后/)
  assert.deepEqual(events, [
    ['delete', 7, '库存档案重复'],
    ['success']
  ])
})

test('reasoned deletion treats only cancel and close as no-op', async (t) => {
  const { deleteMaterialWithReason } = await importDeleteMaterial()
  const material = { id: 8, materialCode: 'MAT-008', materialName: '轴承' }

  for (const cancellation of ['cancel', 'close']) {
    await t.test(cancellation, async () => {
      let apiCalled = false
      const result = await deleteMaterialWithReason({
        material,
        promptReason: async () => {
          throw cancellation
        },
        deleteMaterial: async () => {
          apiCalled = true
        },
        onInvalidReason: () => {},
        onDeleted: async () => {}
      })
      assert.equal(result, false)
      assert.equal(apiCalled, false)
    })
  }

  const promptFailure = new Error('dialog unavailable')
  await assert.rejects(
    deleteMaterialWithReason({
      material,
      promptReason: async () => {
        throw promptFailure
      },
      deleteMaterial: async () => {},
      onInvalidReason: () => {},
      onDeleted: async () => {}
    }),
    promptFailure
  )
})

test('reasoned deletion blocks blank reasons and propagates API failures without fake success', async (t) => {
  const { deleteMaterialWithReason } = await importDeleteMaterial()
  const material = { id: 9, materialCode: 'MAT-009', materialName: '密封圈' }

  await t.test('blank reason', async () => {
    const events = []
    const result = await deleteMaterialWithReason({
      material,
      promptReason: async () => ({ value: ' \t　 ' }),
      deleteMaterial: async () => events.push('delete'),
      onInvalidReason: (message) => events.push(message),
      onDeleted: async () => events.push('success')
    })
    assert.equal(result, false)
    assert.deepEqual(events, ['删除原因不能为空'])
  })

  await t.test('API failure', async () => {
    const requestFailure = new Error('delete rejected')
    let successCalled = false
    await assert.rejects(
      deleteMaterialWithReason({
        material,
        promptReason: async () => ({ value: '物料已停用' }),
        deleteMaterial: async () => {
          throw requestFailure
        },
        onInvalidReason: () => {},
        onDeleted: async () => {
          successCalled = true
        }
      }),
      requestFailure
    )
    assert.equal(successCalled, false)
  })
})


const evaluateMaterialModule = (source, bindings) => {
  const stripped = source.replace(/^import[\s\S]*?from\s+['"][^'"]+['"];?\s*$/gm, '')
  const code = ts.transpileModule(stripped, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', ...Object.keys(bindings), code)(module, module.exports, ...Object.values(bindings))
  return module.exports
}

const compileMaterialForm = async (api) => {
  const source = await readPcFile('src/views/project/material/MaterialForm.vue')
  const { descriptor } = parse(source)
  const script = compileScript(descriptor, { id: 'material-stock-readonly' })
  const template = compileTemplate({ source: descriptor.template.content, filename: 'MaterialForm.vue', id: 'material-stock-readonly', compilerOptions: { bindingMetadata: script.bindings } })
  assert.deepEqual(template.errors, [])
  const successes = [], events = []
  const component = evaluateMaterialModule(script.content, {
    ...Object.fromEntries(Object.entries(vue).filter(([key]) => /^[A-Za-z_$][\w$]*$/.test(key) && key !== 'default')),
    _defineComponent: vue.defineComponent,
    ...await importDeleteMaterial(),
    ProjectMaterialApi: api,
    useMessage: () => ({ success: value => successes.push(value), warning: () => {} })
  }).default
  const state = component.setup({}, { expose() {}, emit: (...args) => events.push(args) })
  state.formRef.value = { validate: async () => true, resetFields() {} }
  const templateModule = { exports: {} }
  const renderCode = ts.transpileModule(template.code, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  new Function('module', 'exports', 'require', renderCode)(templateModule, templateModule.exports, () => vue)
  const render = async () => {
    const app = vue.createSSRApp({ setup: () => state, render: templateModule.exports.render })
    const passthrough = vue.defineComponent({ setup: (_, ctx) => () => vue.h('section', ctx.slots.default?.()) })
    for (const name of ['ElForm', 'ElRow', 'ElCol', 'ElSelect', 'ElOption', 'ElRadioGroup', 'ElRadio', 'ElButton']) app.component(name, passthrough)
    app.component('Dialog', passthrough)
    app.component('ElFormItem', vue.defineComponent({ props: ['label'], setup: (props, ctx) => () => vue.h('label', { 'data-label': props.label }, ctx.slots.default?.()) }))
    app.component('ElInput', vue.defineComponent({ props: ['modelValue', 'readonly'], setup: props => () => vue.h('input', { value: props.modelValue, readonly: props.readonly === '' || props.readonly === true }) }))
    for (const name of ['Icon', 'CustomFieldsEditor']) app.component(name, vue.defineComponent({ setup: () => () => null }))
    app.directive('loading', {})
    return renderToString(app)
  }
  return { state, successes, events, render }
}

const materialRecord = {
  id: '9223372036854775806', materialCode: 'MAT-035', materialName: '物料档案', specModel: 'P4', unit: '件',
  safeStock: '10.0000', maxStock: '100.0000', currentStock: '25.1234', availableStock: '20.0001',
  referencePrice: '12.34', warningLevel: 'high', status: 0, customData: { 品牌: '甲' }
}

const withoutStock = ({ currentStock, availableStock, ...data }) => data

test('PH2-035真实物料表单展示库存只读，安全库存和最大库存仍可维护', async () => {
  const view = await compileMaterialForm({ getMaterial: async () => materialRecord })
  await view.state.open('update', materialRecord.id)
  const html = await view.render()
  for (const [label, value] of [['当前库存', '25.1234'], ['可用库存', '20.0001']]) {
    const field = html.match(new RegExp(`<label data-label="${label}"[^>]*>([\\s\\S]*?)<\\/label>`))?.[1]
    assert.ok(field, `${label}需要展示`)
    assert.match(field, new RegExp(`value="${value}"`))
    assert.match(field, /readonly/)
  }
  for (const label of ['安全库存', '最大库存']) {
    const field = html.match(new RegExp(`<label data-label="${label}"[^>]*>([\\s\\S]*?)<\\/label>`))?.[1]
    assert.doesNotMatch(field, /readonly/)
  }
})

test('PH2-035真实物料表单新增编辑及停用均不提交库存，普通字段和长ID保留', async () => {
  for (const [type, status] of [['create', 0], ['update', 0], ['update', 1]]) {
    const calls = []
    const view = await compileMaterialForm({
      getMaterial: async () => ({ ...materialRecord }),
      createMaterial: async data => { calls.push(data); return materialRecord.id },
      updateMaterial: async data => { calls.push(data); return true }
    })
    await view.state.open(type, type === 'update' ? materialRecord.id : undefined)
    Object.assign(view.state.formData.value, materialRecord, { id: type === 'update' ? materialRecord.id : undefined, status, currentStock: '999.0000', availableStock: '888.0000' })
    await view.state.submitForm()
    assert.deepEqual(calls, [{ ...withoutStock(materialRecord), id: type === 'update' ? materialRecord.id : undefined, status }])
    assert.equal(view.state.dialogVisible.value, false)
    assert.deepEqual(view.events, [['success']])
    assert.equal(view.successes.length, 1)
  }
})

test('物料表单保存失败保留输入并中文显示错误，不关闭或发出成功', async () => {
  const view = await compileMaterialForm({ createMaterial: async () => { throw new Error('物料档案保存失败：名称重复') } })
  await view.state.open('create')
  Object.assign(view.state.formData.value, withoutStock(materialRecord), { id: undefined })
  await view.state.submitForm()
  assert.match(view.state.formSubmitErrorMessage.value, /物料档案保存失败.*名称重复/)
  assert.match(await view.render(), /物料档案未保存.*物料档案保存失败/s)
  assert.equal(view.state.formData.value.materialName, materialRecord.materialName)
  assert.equal(view.state.dialogVisible.value, true)
  assert.deepEqual(view.successes, [])
  assert.deepEqual(view.events, [])
})
