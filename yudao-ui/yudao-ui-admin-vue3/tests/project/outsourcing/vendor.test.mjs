import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath, pathToFileURL } from 'node:url'

const testRoot = dirname(fileURLToPath(import.meta.url))
const pcRoot = resolve(testRoot, '../../..')
const repoRoot = resolve(pcRoot, '../..')
const readPcFile = (relativePath) => readFile(resolve(pcRoot, relativePath), 'utf8')
const importPcFile = (relativePath) => import(pathToFileURL(resolve(pcRoot, relativePath)).href)

const assertTokens = (source, tokens) => {
  for (const token of tokens) assert.ok(source.includes(token), `missing token: ${token}`)
}

test('vendor API forwards exact methods, endpoints and action payloads', async () => {
  const source = await readPcFile('src/api/project/outsourcing/vendor.ts')

  assertTokens(source, [
    'ProjectOutsourcingVendorPageReqVO extends PageParam',
    'ProjectOutsourcingVendorSaveReqVO',
    'ProjectOutsourcingVendorVO',
    'getVendorPage',
    'getVendor',
    'createVendor',
    'updateVendor',
    'disableVendor',
    'deleteVendor'
  ])
  assert.match(
    source,
    /request\.get<PageResult<ProjectOutsourcingVendorVO\[]>>\(\{\s*url: '\/project\/outsourcing\/vendor\/page',\s*params\s*\}\)/
  )
  assert.match(
    source,
    /request\.get<ProjectOutsourcingVendorVO>\(\{\s*url: '\/project\/outsourcing\/vendor\/get',\s*params: \{ id \}\s*\}\)/
  )
  assert.match(
    source,
    /request\.post<number>\(\{\s*url: '\/project\/outsourcing\/vendor\/create',\s*data\s*\}\)/
  )
  assert.match(
    source,
    /request\.put<boolean>\(\{\s*url: '\/project\/outsourcing\/vendor\/update',\s*data\s*\}\)/
  )
  assert.match(source, /disableVendor: async \(id: number, reason: string, requestId: string\)/)
  assert.match(
    source,
    /request\.post<boolean>\(\{\s*url: '\/project\/outsourcing\/vendor\/disable',\s*params: \{ id \},\s*data: \{ reason, requestId \}\s*\}\)/
  )
  assert.match(source, /deleteVendor: async \(id: number, reason: string, requestId: string\)/)
  assert.match(
    source,
    /request\.delete<boolean>\(\{\s*url: '\/project\/outsourcing\/vendor\/delete',\s*params: \{ id \},\s*data: \{ reason, requestId \}\s*\}\)/
  )
})

test('vendor action helper trims and counts reasons by Unicode code point', async () => {
  const { createVendorActionRequestLifecycle, normalizeVendorReason, submitVendorAction } =
    await importPcFile('src/views/project/outsourcing/vendor/actions.ts')

  assert.equal(normalizeVendorReason('  合作终止  '), '合作终止')
  assert.throws(() => normalizeVendorReason(' \u3000 '), /原因不能为空/)
  assert.equal(normalizeVendorReason('😀'.repeat(500)), '😀'.repeat(500))
  assert.throws(() => normalizeVendorReason('😀'.repeat(501)), /500/)

  const generated = ['vendor-1', 'vendor-2', 'vendor-3', 'vendor-4']
  const lifecycle = createVendorActionRequestLifecycle(() => generated.shift())
  assert.equal(lifecycle.begin(), 'vendor-1')
  const attempts = []
  await assert.rejects(
    lifecycle.run(async (requestId) => {
      attempts.push(requestId)
      throw new Error('network failed')
    }),
    /network failed/
  )
  await lifecycle.run(async (requestId) => attempts.push(requestId))
  assert.deepEqual(attempts, ['vendor-1', 'vendor-1'], 'a failed retry must reuse the intent ID')
  assert.throws(() => lifecycle.current(), /请求 ID/)
  assert.equal(lifecycle.begin(), 'vendor-2', 'success must make the next intent use a new ID')
  lifecycle.finish()
  assert.throws(() => lifecycle.current(), /请求 ID/)
  assert.equal(lifecycle.begin(), 'vendor-3', 'cancel must make the next intent use a new ID')
  assert.equal(lifecycle.begin(), 'vendor-4', 'opening a new intent must replace the prior ID')
  lifecycle.finish()
  assert.throws(() => lifecycle.current(), /请求 ID/)

  const calls = []
  let rejectDisable = true
  const api = {
    disableVendor: async (...args) => {
      calls.push(['disable', ...args])
      if (rejectDisable) throw new Error('network failed')
    },
    deleteVendor: async (...args) => calls.push(['delete', ...args])
  }
  const actionLifecycle = createVendorActionRequestLifecycle(() => 'vendor-action-id')
  actionLifecycle.begin()
  await assert.rejects(
    submitVendorAction(api, actionLifecycle, 'disable', 7, '  停用原因  '),
    /network failed/
  )
  rejectDisable = false
  await submitVendorAction(api, actionLifecycle, 'disable', 7, '  停用原因  ')
  actionLifecycle.begin()
  await submitVendorAction(api, actionLifecycle, 'delete', 8, '  删除原因  ')
  assert.deepEqual(calls, [
    ['disable', 7, '停用原因', 'vendor-action-id'],
    ['disable', 7, '停用原因', 'vendor-action-id'],
    ['delete', 8, '删除原因', 'vendor-action-id']
  ])
})

test('vendor page uses only canonical hyphen permissions with persistent loading and error states', async () => {
  const source = await readPcFile('src/views/project/outsourcing/vendor/index.vue')

  assertTokens(source, [
    "defineOptions({ name: 'ProjectOutsourcingVendor' })",
    'ProjectOutsourcingVendorApi.getVendorPage',
    'ProjectOutsourcingVendorApi.getVendor',
    'ProjectOutsourcingVendorApi.createVendor',
    'ProjectOutsourcingVendorApi.updateVendor',
    'createVendorActionRequestLifecycle',
    'vendorActionRequest.begin()',
    'submitVendorAction(',
    'vendorActionRequest.finish()',
    'v-hasPermi="[\'project:outsourcing-vendor:create\']"',
    'v-hasPermi="[\'project:outsourcing-vendor:update\']"',
    'v-hasPermi="[\'project:outsourcing-vendor:delete\']"',
    'v-loading="loading"',
    'v-if="errorMessage"',
    '@click="getList"',
    ':loading="actionLoading"',
    '<Pagination',
    '@pagination="getList"'
  ])
  assert.doesNotMatch(source, /vendorActionRequest\.current\(\)/)
  assert.doesNotMatch(source, /project:outsourcing:vendor:/)
  assert.doesNotMatch(source, /catch\s*\([^)]*\)\s*\{\s*\}/)
})

test('PC-only outsourcing adds no H5 route', async () => {
  const h5Router = await readFile(resolve(repoRoot, 'mobile-h5/src/router/index.ts'), 'utf8')
  assert.doesNotMatch(h5Router, /outsourcing|外协/i)
})
