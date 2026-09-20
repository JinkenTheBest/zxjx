import { check } from 'k6'
import http from 'k6/http'
import { Counter, Rate, Trend } from 'k6/metrics'

import {
  analyzeFailLoudSummary,
  evaluateDeniedEnvelope,
  pickOwnerFixture,
  resolveAttachmentRequest,
  validateCanaryDeniedResponse,
  validateKnowledgeDeniedResponse
} from './trial-contract.js'

export const requested = new Counter('trial_requested')
export const succeeded = new Counter('trial_succeeded')
export const failed = new Counter('trial_failed')
export const skipped = new Counter('trial_skipped')
export const businessFailureRate = new Rate('trial_business_failed')
export const businessDuration = new Trend('trial_business_duration', true)
export const criticalFailures = new Counter('trial_critical_failures')
export const criticalFailureRate = new Rate('trial_critical_failure_rate')

const MAX_ERROR_SAMPLES = 3
const errorSampleCounts = {}

function responseData(response) {
  try {
    return response.json()
  } catch {
    return null
  }
}

function responseSample(response) {
  const payload = responseData(response)
  return {
    status: response?.status ?? null,
    businessCode: payload?.code ?? null,
    requestId: response?.headers?.['X-Request-Id'] || response?.headers?.['x-request-id'] || null
  }
}

function normalizeMediaType(value) {
  return typeof value === 'string' ? value.split(';', 1)[0].trim().toLowerCase() : ''
}

export function recordCriticalResult(ok, tags, message, response = null) {
  criticalFailureRate.add(!ok, tags)
  criticalFailures.add(ok ? 0 : 1, tags)
  if (ok) {
    return
  }
  const gate = tags.gate || 'unknown'
  errorSampleCounts[gate] = (errorSampleCounts[gate] || 0) + 1
  const vuCanSample = typeof __VU !== 'number' || __VU <= MAX_ERROR_SAMPLES
  if (vuCanSample && errorSampleCounts[gate] === 1) {
    console.error(JSON.stringify({
      trialFailure: message,
      gate,
      action: tags.action || 'unknown',
      role: tags.role || 'unknown',
      ...responseSample(response)
    }))
  }
}

function performLogin(baseUrl, loginPath, account, gate) {
  const tags = { action: 'login', role: account.roleCode, gate }
  const response = http.post(`${baseUrl}${loginPath}`, JSON.stringify({
    username: account.username,
    password: account.password
  }), {
    headers: {
      'Content-Type': 'application/json',
      'tenant-id': String(account.tenantId)
    },
    tags
  })
  const body = responseData(response)
  const ok = response.status === 200 && body && body.code === 0 && body.data?.accessToken
    && Number.isInteger(body.data.userId) && body.data.userId > 0
    && body.data.userId === account.userId
  check(response, {
    'login HTTP 200': (value) => value.status === 200,
    'login business success': () => Boolean(ok)
  }, tags)
  requested.add(1, tags)
  businessDuration.add(response.timings.duration, tags)
  businessFailureRate.add(!ok, tags)
  recordCriticalResult(Boolean(ok), tags, `login failed for ${account.username}`, response)
  if (ok) {
    succeeded.add(1, tags)
    return { account, token: body.data.accessToken }
  }
  failed.add(1, tags)
  return null
}

export function verifyLogin(baseUrl, loginPath, account, gate = 'preflight') {
  return performLogin(baseUrl, loginPath, account, gate)
}

export function login(baseUrl, loginPath, account, gate = 'scenario') {
  const session = performLogin(baseUrl, loginPath, account, gate)
  if (!session) {
    throw new Error(`login failed for ${account.username}`)
  }
  return session
}

export function requestJson(baseUrl, session, method, path, body, action, gate = 'scenario') {
  const tags = { action, role: session.account.roleCode, gate }
  const response = http.request(method, `${baseUrl}${path}`,
    body == null ? null : JSON.stringify(body), {
      headers: {
        Authorization: `Bearer ${session.token}`,
        'Content-Type': 'application/json',
        'tenant-id': String(session.account.tenantId)
      },
      tags
    })
  const payload = responseData(response)
  const ok = response.status === 200 && payload && payload.code === 0
  check(response, {
    [`${action} HTTP 200`]: (value) => value.status === 200,
    [`${action} business success`]: () => Boolean(ok)
  }, tags)
  requested.add(1, tags)
  businessDuration.add(response.timings.duration, tags)
  businessFailureRate.add(!ok, tags)
  recordCriticalResult(Boolean(ok), tags, `${action} request failed`, response)
  if (ok) {
    succeeded.add(1, tags)
  } else {
    failed.add(1, tags)
  }
  return { ok: Boolean(ok), payload, response }
}

export function requestDenied(baseUrl, session, path, action, gate = 'permission_canary') {
  const tags = { action, role: session.account.roleCode, gate }
  const response = http.get(`${baseUrl}${path}`, {
    headers: {
      Authorization: `Bearer ${session.token}`,
      'tenant-id': String(session.account.tenantId)
    },
    tags,
    responseCallback: http.expectedStatuses(200, 403, 404)
  })
  const payload = responseData(response)
  const { denied, disclosedNoData, safe } = evaluateDeniedEnvelope(response.status, payload,
    response.body)
  let endpointSafe = false
  try {
    endpointSafe = safe && validateCanaryDeniedResponse({ path: path.split('?', 1)[0] }, {
      status: response.status,
      payload,
      response
    })
  } catch {
    endpointSafe = false
  }
  check(response, {
    [`${action} denied`]: () => Boolean(denied),
    [`${action} disclosed no data`]: () => disclosedNoData,
    [`${action} endpoint denial`]: () => endpointSafe
  }, tags)
  requested.add(1, tags)
  businessDuration.add(response.timings.duration, tags)
  businessFailureRate.add(!endpointSafe, tags)
  recordCriticalResult(endpointSafe, tags, `permission canary failed: ${action}`, response)
  if (endpointSafe) {
    succeeded.add(1, tags)
  } else {
    failed.add(1, tags)
  }
  return { ok: endpointSafe, denied, disclosedNoData, payload, response }
}

export function requestKnowledgeDenied(baseUrl, session, path, body, action,
    gate = 'knowledge_once') {
  const tags = { action, role: session.account.roleCode, gate }
  const response = http.post(`${baseUrl}${path}`, JSON.stringify(body), {
    headers: {
      Authorization: `Bearer ${session.token}`,
      'Content-Type': 'application/json',
      'tenant-id': String(session.account.tenantId)
    },
    tags,
    responseCallback: http.expectedStatuses(200, 403, 404)
  })
  const payload = responseData(response)
  let ok = false
  try {
    ok = validateKnowledgeDeniedResponse(response.status, payload)
  } catch {
    ok = false
  }
  check(response, { [`${action} generic denial`]: () => ok }, tags)
  requested.add(1, tags)
  businessDuration.add(response.timings.duration, tags)
  businessFailureRate.add(!ok, tags)
  recordCriticalResult(ok, tags, 'knowledge negative evidence failed', response)
  if (ok) succeeded.add(1, tags)
  else failed.add(1, tags)
  return { ok, payload, response }
}

export function requestAttachmentContent(baseUrl, session, listPath, fixture, gate) {
  const listResult = requestJson(baseUrl, session, 'GET', queryPath(listPath, {
    objectCode: fixture.objectCode,
    bizId: fixture.bizId
  }), null, 'attachment_list', gate)
  const records = listResult.payload?.data
  const record = Array.isArray(records) && records.find((candidate) =>
    (fixture.recordId == null || String(candidate.id) === String(fixture.recordId))
      && (fixture.fileName == null || candidate.fileName === fixture.fileName))
  const tags = { action: 'attachment_content', role: session.account.roleCode, gate }
  if (!listResult.ok || !record?.fileUrl) {
    recordCriticalResult(false, tags, 'attachment metadata did not resolve content')
    failed.add(1, tags)
    return { ok: false }
  }
  let attachmentRequest
  try {
    attachmentRequest = resolveAttachmentRequest(baseUrl, record.fileUrl, fixture.allowedHosts)
  } catch (error) {
    recordCriticalResult(false, tags, error.message)
    failed.add(1, tags)
    return { ok: false }
  }
  const headers = attachmentRequest.includeBusinessAuth ? {
    Authorization: `Bearer ${session.token}`,
    'tenant-id': String(session.account.tenantId)
  } : {}
  const response = http.get(attachmentRequest.url, {
    headers,
    redirects: 0,
    tags
  })
  const size = typeof response.body === 'string' ? response.body.length : 0
  const expectedMediaType = normalizeMediaType(record.fileType)
  const actualMediaType = normalizeMediaType(
    response.headers?.['Content-Type'] || response.headers?.['content-type'])
  const mediaTypeMatches = expectedMediaType !== '' && actualMediaType === expectedMediaType
  const ok = response.status === 200 && size >= fixture.minimumBytes && mediaTypeMatches
  check(response, {
    'attachment content HTTP 200': (value) => value.status === 200,
    'attachment content minimum bytes': () => size >= fixture.minimumBytes,
    'attachment content media type': () => mediaTypeMatches
  }, tags)
  requested.add(1, tags)
  businessDuration.add(response.timings.duration, tags)
  businessFailureRate.add(!ok, tags)
  recordCriticalResult(ok, tags, 'attachment content read failed', response)
  if (ok) {
    succeeded.add(1, tags)
  } else {
    failed.add(1, tags)
  }
  return { ok, response }
}

export function recordSkip(roleCode, action, reason) {
  skipped.add(1, { role: roleCode, action, reason })
}

export function queryPath(path, params = {}) {
  const pairs = Object.entries(params)
    .filter(([, value]) => value !== undefined && value !== null && value !== '')
    .map(([key, value]) => `${encodeURIComponent(key)}=${encodeURIComponent(String(value))}`)
  return pairs.length === 0 ? path : `${path}?${pairs.join('&')}`
}

export function pickFixture(fixtures, field, account, iteration) {
  return pickOwnerFixture(fixtures, field, account, iteration)
}

export function pickOwnedFixture(fixtures, field, account, iteration, runId) {
  const values = (fixtures[field] || []).filter((value) => value && typeof value === 'object'
    && value.ownerUsername === account.username && value.runId === runId
    && value.projectPool === 'isolated-destructive'
    && value.tenantId === fixtures.tenantId)
  return values.length === 0 ? null : values[iteration % values.length]
}

export function createFailLoudSummary(data, expectedGates) {
  const metrics = data.metrics || {}
  const gateSummary = analyzeFailLoudSummary(data, expectedGates)
  if (gateSummary.missingGateCount > 0 || gateSummary.failedGates.length > 0
      || gateSummary.failedThresholds.length > 0) {
    throw new Error(`k6 summary failed loudly: missing_gates=${gateSummary.missingGates.join(',') || 'none'}; missing_gate_count=${gateSummary.missingGateCount}; gates=${gateSummary.failedGates.join(',') || 'none'}; thresholds=${gateSummary.failedThresholds.join(',') || 'none'}`)
  }
  return {
    stdout: `${JSON.stringify({ ...gateSummary, metrics }, null, 2)}\n`
  }
}
