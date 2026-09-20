import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'
import path from 'node:path'

const testDir = path.dirname(fileURLToPath(import.meta.url))
const pcRoot = path.resolve(testDir, '../..')
const projectRoot = path.resolve(pcRoot, '../..')

const readPcFile = (relativePath) => readFile(path.join(pcRoot, relativePath), 'utf8')
const readProjectFile = (relativePath) => readFile(path.join(projectRoot, relativePath), 'utf8')

const assertTokens = (source, tokens) => {
  for (const token of tokens) {
    assert.ok(source.includes(token), `missing token: ${token}`)
  }
}

const createDeferred = () => {
  let resolvePromise
  let rejectPromise
  const promise = new Promise((resolve, reject) => {
    resolvePromise = resolve
    rejectPromise = reject
  })
  return { promise, resolve: resolvePromise, reject: rejectPromise }
}

const importReportActions = () => {
  const helperUrl = pathToFileURL(
    path.join(pcRoot, 'src/views/project/report/reportActions.mjs')
  ).href
  return import(`${helperUrl}?test=${Date.now()}`)
}

test('seed grants dispatcher the report menu, definition query, query and export permissions', async () => {
  const seed = await readProjectFile('db/seed.sql')
  const dispatcherPermissions = [...seed.matchAll(/SELECT 'project_dispatcher', '([^']+)'/g)].map(
    (match) => match[1]
  )

  assert.match(
    seed,
    /\(7830, '项目报表', 'project:report:export',[^\r\n]*'project\/report\/index'/
  )
  assert.ok(seed.includes("'project:report-def:query'"))
  assert.ok(dispatcherPermissions.includes('project:report:query'))
  assert.ok(dispatcherPermissions.includes('project:report:export'))
  assert.ok(dispatcherPermissions.includes('project:report-def:query'))
})

test('report API uses typed definition, query and POST blob export contracts', async () => {
  const source = await readPcFile('src/api/project/report/index.ts')

  assertTokens(source, [
    'ProjectReportDefPageReqVO extends PageParam',
    'ProjectReportDefVO',
    'ProjectReportQueryReqVO',
    'ProjectReportQueryRespVO',
    'ProjectReportColumnVO',
    "url: '/project/report/def/page'",
    "url: '/project/report/query'",
    "url: '/project/report/export'"
  ])
  assert.match(
    source,
    /getReportDefPage:[\s\S]*?request\.get<PageResult<ProjectReportDefVO\[\]>>\(\{\s*url: '\/project\/report\/def\/page',\s*params\s*\}\)/
  )
  assert.match(
    source,
    /queryReport:[\s\S]*?request\.post<ProjectReportQueryRespVO>\(\{\s*url: '\/project\/report\/query',\s*data\s*\}\)/
  )
  assert.match(
    source,
    /exportReport:[\s\S]*?request\.download<Blob>\(\{\s*url: '\/project\/report\/export',\s*method: 'POST',\s*data\s*\}\)/
  )
  assert.doesNotMatch(source, /asOfDate/)
})

test('query request builder emits only complete server-supported conditions', async () => {
  const helperUrl = pathToFileURL(
    path.join(pcRoot, 'src/views/project/report/reportRequest.mjs')
  ).href
  const { buildReportQueryRequest } = await import(`${helperUrl}?test=${Date.now()}`)

  const request = buildReportQueryRequest({
    reportCode: ' project-rank ',
    filters: [
      { fieldCode: 'project_name', operator: 'contains', value: '液压' },
      { fieldCode: 'biz_date', operator: 'between', value: '2026-07-01, 2026-07-31' },
      { fieldCode: '', operator: 'eq', value: 'ignored' },
      { fieldCode: 'remark', operator: 'contains', value: '   ' }
    ],
    groupBy: ['dimension', 'dimension', '', 'project_code'],
    sorts: [
      { fieldCode: 'metric_value', order: 'desc' },
      { fieldCode: '', order: 'asc' }
    ]
  })

  assert.deepEqual(request, {
    reportCode: 'project-rank',
    filters: [
      { fieldCode: 'project_name', operator: 'contains', value: '液压' },
      {
        fieldCode: 'biz_date',
        operator: 'between',
        value: ['2026-07-01', '2026-07-31']
      }
    ],
    groupBy: ['dimension', 'project_code'],
    sorts: [{ fieldCode: 'metric_value', order: 'desc' }]
  })
  assert.equal('aiAnalyze' in request, false)
})

test('query request builder fails loudly for missing codes and malformed between values', async () => {
  const helperUrl = pathToFileURL(
    path.join(pcRoot, 'src/views/project/report/reportRequest.mjs')
  ).href
  const { buildReportQueryRequest } = await import(`${helperUrl}?test=${Date.now()}`)

  assert.throws(() => buildReportQueryRequest({ reportCode: ' ' }), /请选择报表/)
  assert.throws(
    () =>
      buildReportQueryRequest({
        reportCode: 'project-rank',
        filters: [{ fieldCode: 'biz_date', operator: 'between', value: '2026-07-01' }]
      }),
    /区间条件/
  )
})

test('query request helper exposes typed array inputs and a ProjectReportQueryReqVO result', async () => {
  const source = await readPcFile('src/views/project/report/reportRequest.mjs')

  assertTokens(source, [
    "@typedef {import('../../../api/project/report').ProjectReportQueryReqVO} ProjectReportQueryReqVO",
    "@typedef {import('../../../api/project/report').ProjectReportFilterReqVO} ProjectReportFilterReqVO",
    "@typedef {import('../../../api/project/report').ProjectReportSortReqVO} ProjectReportSortReqVO",
    '@param {ProjectReportQueryReqVO}',
    '@returns {ProjectReportQueryReqVO}',
    '.filter((filter) => filter !== undefined)',
    '.filter((sort) => sort !== undefined)'
  ])
})

test('report query runner keeps the latest definition result during rapid switching', async () => {
  const { createReportQueryRunner } = await importReportActions()
  const runQuery = createReportQueryRunner()
  const older = createDeferred()
  const latest = createDeferred()
  const state = { loading: false, error: '', result: undefined }
  const callbacks = {
    onStart: () => {
      state.loading = true
      state.error = ''
      state.result = undefined
    },
    onSuccess: (data) => {
      state.result = data
    },
    onError: () => {
      state.error = '查询失败'
    },
    onFinish: () => {
      state.loading = false
    }
  }

  const olderRun = runQuery({
    request: () => older.promise,
    requestData: { reportCode: 'project-rank' },
    ...callbacks
  })
  const latestRun = runQuery({
    request: () => latest.promise,
    requestData: { reportCode: 'profit-rank' },
    ...callbacks
  })
  older.resolve({ reportCode: 'project-rank', rows: [{ id: 1 }] })
  await olderRun
  assert.deepEqual(state, { loading: true, error: '', result: undefined })

  const latestResult = { reportCode: 'profit-rank', rows: [{ id: 2 }] }
  latest.resolve(latestResult)
  await latestRun
  assert.deepEqual(state, { loading: false, error: '', result: latestResult })
})

test('report exporter blocks duplicates and never downloads a failed response', async () => {
  const { createReportExporter } = await importReportActions()
  const runExport = createReportExporter()
  const firstRequest = createDeferred()
  const state = { loading: false, error: '', requestCount: 0, downloads: [] }
  const options = {
    request: async (requestData) => {
      state.requestCount += 1
      assert.deepEqual(requestData, { reportCode: 'project-rank' })
      return firstRequest.promise
    },
    requestData: { reportCode: 'project-rank' },
    fileName: '项目排行报表.xlsx',
    download: (data, fileName) => state.downloads.push({ data, fileName }),
    onStart: () => {
      state.loading = true
      state.error = ''
    },
    onError: (error) => {
      state.error = error.message
    },
    onFinish: () => {
      state.loading = false
    }
  }

  const firstRun = runExport(options)
  assert.equal(await runExport(options), false)
  assert.equal(state.requestCount, 1)
  firstRequest.reject(new Error('export failed'))
  assert.equal(await firstRun, false)
  assert.deepEqual(state.downloads, [])
  assert.deepEqual(
    { loading: state.loading, error: state.error },
    { loading: false, error: 'export failed' }
  )

  const exportedBlob = new Blob(['xlsx-data'], {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
  })
  const retryResult = await runExport({
    ...options,
    request: async () => exportedBlob
  })
  assert.equal(retryResult, true)
  assert.equal(state.downloads.length, 1)
  assert.equal(state.downloads[0].data, exportedBlob)
  assert.ok(state.downloads[0].data instanceof Blob)
  assert.equal(state.downloads[0].fileName, '项目排行报表.xlsx')
})

test('export permission guard reports denial without invoking the protected request', async () => {
  const { runPermittedAction } = await importReportActions()
  let queryCount = 0
  let deniedPermission = ''

  const result = await runPermittedAction({
    checkPermission: () => false,
    permission: 'project:report:export',
    onDenied: (permission) => {
      deniedPermission = permission
    },
    action: async () => {
      queryCount += 1
    }
  })

  assert.equal(result, false)
  assert.equal(queryCount, 0)
  assert.equal(deniedPermission, 'project:report:export')
})

test('report page selects definitions, queries dynamic rows and exports without false success', async () => {
  const source = await readPcFile('src/views/project/report/index.vue')

  assertTokens(source, [
    "defineOptions({ name: 'ProjectReport' })",
    'ProjectReportApi.getReportDefPage',
    'ProjectReportApi.queryReport',
    'ProjectReportApi.exportReport',
    'buildReportQueryRequest',
    'createReportQueryRunner',
    'createReportExporter',
    'runPermittedAction',
    "import { checkPermi } from '@/utils/permission'",
    "const REPORT_EXPORT_PERMISSION = 'project:report:export'",
    'const runReportQueryRequest = createReportQueryRunner()',
    'const runReportExport = createReportExporter()',
    'await runReportQueryRequest({',
    'request: ProjectReportApi.queryReport',
    'await runReportExport({',
    "v-hasPermi=\"['project:report:export']\"",
    'v-model="selectedReportCode"',
    'filterDrafts',
    'groupBy',
    'sortDrafts',
    'v-for="column in reportResult.columns"',
    ':prop="column.fieldCode"',
    ':data="reportResult.rows"',
    'reportResult.total',
    'definitionErrorMessage',
    '@click="loadDefinitions"',
    'queryErrorMessage',
    '@click="runReportQuery"',
    'exportErrorMessage',
    ':loading="queryLoading"',
    ':loading="exportLoading"',
    'const exportReportCode = selectedReportCode.value',
    'reportCode: exportReportCode',
    'const exportFileName = `${exportReportName || exportReportCode}.xlsx`',
    'download: download.excel'
  ])

  assert.ok(
    (source.match(/checkPermission: checkPermi/g) ?? []).length === 1,
    'only report export keeps an operation permission check'
  )
  assertTokens(source, [
    'permission: REPORT_EXPORT_PERMISSION',
    'if (selectedReportCode.value) await runReportQuery()',
    'void executeReportQuery(true)',
    '@keyup.enter="runReportQuery"',
    'onMounted(loadDefinitions)'
  ])

  assert.doesNotMatch(source, /aiAnalyze|ProjectAi|\/project\/ai/)
  assert.doesNotMatch(source, /project:(?:report|report-def):query/)
  assert.doesNotMatch(source, /asOfDate/)
  assert.doesNotMatch(source, /message\.success\([^)]*导出/)
})
