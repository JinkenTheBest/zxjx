import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'
import vm from 'node:vm'

const runtimePath = new URL('../lib/k6-runtime.js', import.meta.url)

class Metric {
  constructor(name) {
    this.name = name
    this.values = []
  }

  add(value, tags) {
    this.values.push({ value, tags })
  }
}

function response(status, body, headers = {}) {
  return {
    status,
    body: typeof body === 'string' ? body : JSON.stringify(body),
    headers,
    timings: { duration: 1 },
    json() {
      return typeof body === 'string' ? JSON.parse(body) : body
    }
  }
}

async function loadRuntime({ responses, validateCanaryDeniedResponse = () => true }) {
  const source = await readFile(runtimePath, 'utf8')
  const runtimeBody = source.slice(source.indexOf('export const requested'))
    .replaceAll('export ', '')
  const http = {
    request() {
      return responses.shift()
    },
    get() {
      return responses.shift()
    },
    post() {
      return responses.shift()
    },
    expectedStatuses() {
      return () => true
    }
  }
  const context = vm.createContext({
    analyzeFailLoudSummary: () => ({}),
    check: () => true,
    console: { error() {} },
    Counter: Metric,
    evaluateDeniedEnvelope: () => ({ denied: true, disclosedNoData: true, safe: true }),
    http,
    pickOwnerFixture: () => null,
    Rate: Metric,
    resolveAttachmentRequest: (_baseUrl, fileUrl) => ({
      url: fileUrl,
      includeBusinessAuth: true
    }),
    Trend: Metric,
    validateCanaryDeniedResponse,
    validateKnowledgeDeniedResponse: () => true
  })
  vm.runInContext(`${runtimeBody}\n;globalThis.runtime = {
    failed, requestAttachmentContent, requestDenied, succeeded
  }`, context)
  return context.runtime
}

const session = {
  account: { roleCode: 'project_purchase', tenantId: 10 },
  token: 'token'
}

test('attachment content rejects a successful HTML response with enough bytes', async () => {
  const runtime = await loadRuntime({
    responses: [
      response(200, { code: 0, data: [{
        id: 1,
        fileName: 'evidence.pdf',
        fileType: 'application/pdf',
        fileUrl: 'http://127.0.0.1/evidence.pdf'
      }] }),
      response(200, '<html>not an attachment</html>', { 'Content-Type': 'text/html; charset=utf-8' })
    ]
  })

  const result = runtime.requestAttachmentContent('http://127.0.0.1', session,
    '/project/attachment/list', {
      objectCode: 'project_base',
      bizId: 1,
      fileName: 'evidence.pdf',
      minimumBytes: 4,
      allowedHosts: []
    }, 'read_heavy')

  assert.equal(result.ok, false)
  assert.equal(runtime.succeeded.values.length, 1, 'only the metadata request may succeed')
  assert.equal(runtime.failed.values.length, 1)
})

test('attachment content accepts the recorded media type with enough bytes', async () => {
  const runtime = await loadRuntime({
    responses: [
      response(200, { code: 0, data: [{
        id: 1,
        fileName: 'evidence.pdf',
        fileType: 'application/pdf',
        fileUrl: 'http://127.0.0.1/evidence.pdf'
      }] }),
      response(200, '%PDF-1.7 evidence', { 'content-type': 'application/pdf' })
    ]
  })

  const result = runtime.requestAttachmentContent('http://127.0.0.1', session,
    '/project/attachment/list', {
      objectCode: 'project_base',
      bizId: 1,
      fileName: 'evidence.pdf',
      minimumBytes: 4,
      allowedHosts: []
    }, 'read_heavy')

  assert.equal(result.ok, true)
  assert.equal(runtime.succeeded.values.length, 2)
  assert.equal(runtime.failed.values.length, 0)
})

test('permission denial records success only after the endpoint-specific gate passes', async () => {
  const runtime = await loadRuntime({
    responses: [response(200, { code: 1_050_100_200, msg: 'not found', data: null })],
    validateCanaryDeniedResponse(canary) {
      assert.equal(canary.path, '/project/attachment/list')
      throw new Error('deny code does not match interface')
    }
  })

  const result = runtime.requestDenied('http://127.0.0.1', session,
    '/project/attachment/list?objectCode=project_base&bizId=1',
    'permission_canary_cross_tenant_attachment')

  assert.equal(result.ok, false)
  assert.equal(runtime.succeeded.values.length, 0)
  assert.equal(runtime.failed.values.length, 1)
})

test('permission denial records one success when the endpoint-specific gate passes', async () => {
  const runtime = await loadRuntime({
    responses: [response(200, { code: 1_050_100_000, msg: 'not found', data: null })],
    validateCanaryDeniedResponse: () => true
  })

  const result = runtime.requestDenied('http://127.0.0.1', session,
    '/project/attachment/list?objectCode=project_base&bizId=1',
    'permission_canary_cross_tenant_attachment')

  assert.equal(result.ok, true)
  assert.equal(runtime.succeeded.values.length, 1)
  assert.equal(runtime.failed.values.length, 0)
})
