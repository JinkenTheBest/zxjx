import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'

const apiRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../../src/api/project')

const readApi = (relativePath) => readFile(resolve(apiRoot, relativePath), 'utf8')

const assertRequest = (source, method, url) => {
  assert.match(
    source,
    new RegExp(`request\\.${method}\\(\\{\\s*url:\\s*['\"]${url.replaceAll('/', '\\/')}['\"]`),
    `expected ${method.toUpperCase()} ${url}`
  )
}

test('process handover API uses the sole finish command and explicit review routes', async () => {
  const source = await readApi('process/handover.ts')

  assertRequest(source, 'post', '/project/process-task/finish')
  assertRequest(source, 'get', '/project/process-handover/page')
  assertRequest(source, 'get', '/project/process-handover/get')
  assertRequest(source, 'post', '/project/process-handover/approve')
  assertRequest(source, 'post', '/project/process-handover/reject')
  assert.doesNotMatch(source, /process-handover\/submit/)
})

test('acceptance API is read-only and reuses frozen capacity queries', async () => {
  const source = await readApi('quality/acceptance.ts')

  assertRequest(source, 'get', '/project/acceptance-record/page')
  assertRequest(source, 'get', '/project/acceptance-record/get')
  assert.doesNotMatch(source, /\/project\/acceptance-record\/create/)
  assertRequest(source, 'get', '/project/mobile/acceptance-record/capacity')
  assertRequest(source, 'get', '/project/mobile/acceptance-record/inbound-capacity')
  for (const field of ['productQty', 'acceptedQty', 'remainingQty', 'availableQty']) {
    assert.match(source, new RegExp(`${field}\\??:\\s*number`), `missing ${field}`)
  }
  assert.match(source, /acceptanceStatus:\s*'pending'\s*\|\s*'partial'\s*\|\s*'completed'/)
})

test('inbound API preserves acceptance source and uses the current admin routes', async () => {
  const source = await readApi('material/inbound.ts')

  assert.match(source, /acceptanceRecordId:\s*number/)
  assertRequest(source, 'get', '/project/product-inbound/page')
  assertRequest(source, 'get', '/project/product-inbound/get')
  assertRequest(source, 'post', '/project/product-inbound/create')
  assertRequest(source, 'put', '/project/product-inbound/update')
  assertRequest(source, 'delete', '/project/product-inbound/delete')
  assertRequest(source, 'post', '/project/product-inbound/confirm')
  assertRequest(source, 'post', '/project/product-inbound/reverse')
})

test('contract API models metadata and order bindings without financial totals', async () => {
  const source = await readApi('contract/index.ts')

  for (const field of [
    'contractNo',
    'attachmentUrls',
    'status',
    'remark',
    'customData',
    'projectIds'
  ]) {
    assert.match(source, new RegExp(`${field}\\??:`), `missing ${field}`)
  }
  assert.doesNotMatch(
    source,
    /contractAmount|costAmount|revenue|receiptAmount|profitRate|\bprofit\b/i
  )
  assertRequest(source, 'get', '/project/contract/page')
  assertRequest(source, 'get', '/project/contract/get')
  assertRequest(source, 'post', '/project/contract/create')
  assertRequest(source, 'put', '/project/contract/update')
  assertRequest(source, 'put', '/project/contract/void')
  assertRequest(source, 'put', '/project/contract/bind')
  assertRequest(source, 'put', '/project/contract/unbind')
  assertRequest(source, 'put', '/project/contract/transfer')
  assert.match(source, /unbindContract[\s\S]*params:\s*\{\s*projectId,\s*reason\s*\}/)
})
