import { check, sleep } from 'k6'
import { SharedArray } from 'k6/data'
import execution from 'k6/execution'

import {
  accountPreflightFailureMessage,
  assertDestructiveRunAllowed,
  assertIsolatedTarget,
  buildDestructiveOwnerPlans,
  buildKnowledgeOwnerPlans,
  buildTrialScenarioSchedule,
  buildDestructiveResultRead,
  buildDestructiveRequestTarget,
  canaryRequestSpec,
  createCanaryVerifierSnapshot,
  destructiveFixtureEntries,
  evaluateConsistencyInvariant,
  executeCanaryStage,
  executeDestructiveRequest,
  orchestrateTeardown,
  pickAccount,
  readOnlyMainActionsForRole,
  resolveTrialLoadProfile,
  resolveTrialThresholds,
  selectParticipantAccounts,
  validateAccounts,
  validateCanaryDeniedResponse,
  validateCanaryTarget,
  validateControlAccounts,
  validateDestructiveFixtures,
  validateDestructiveResultScope,
  validateFixtureManifest,
  validateKnowledgeEvidenceResponse,
  validatePermissionCanaries,
  validateReadEvidence,
  validateReadFixtures,
  validateServerFixtureOwnership,
  requiredConsistencyTypesForAction,
  restoreCanaryTargets as restorePermissionCanaryTargets,
  throwTeardownFailures
} from './lib/trial-contract.js'
import {
  createFailLoudSummary,
  login,
  pickFixture,
  queryPath,
  recordCriticalResult,
  requestAttachmentContent,
  requestDenied,
  requestKnowledgeDenied,
  requestJson,
  skipped,
  verifyLogin
} from './lib/k6-runtime.js'

const LOGIN_PATH = '/system/auth/login'
const KNOWLEDGE_RETRIEVE_PATH = '/project/ai/knowledge/retrieve'
const accounts = new SharedArray('trial participant accounts', () =>
  validateAccounts(JSON.parse(open(__ENV.TRIAL_ACCOUNTS_FILE || './accounts.json'))))
const controls = new SharedArray('trial control accounts', () =>
  validateControlAccounts(JSON.parse(open(__ENV.TRIAL_CONTROL_ACCOUNTS_FILE || './controls.json')),
    accounts[0].tenantId))
const fixtureRows = new SharedArray('trial fixture manifest', () => [
  validateFixtureManifest(JSON.parse(open(__ENV.TRIAL_FIXTURES_FILE || './fixtures.json')),
    __ENV.TRIAL_RUN_ID)
])
const fixtures = fixtureRows[0]
const baseUrl = assertIsolatedTarget(__ENV.TRIAL_BASE_URL, __ENV.TRIAL_APPROVED_BASE_URL,
  __ENV.TRIAL_ENVIRONMENT, __ENV.TRIAL_APPROVAL_ID)
const loadProfile = resolveTrialLoadProfile(__ENV.TRIAL_LOAD_PROFILE, {
  targetVus: __ENV.TRIAL_TARGET_VUS,
  duration: __ENV.TRIAL_DURATION
})
const trialThresholds = resolveTrialThresholds('main', {
  minCheckRate: __ENV.TRIAL_MIN_CHECK_RATE,
  maxHttpFailureRate: __ENV.TRIAL_MAX_HTTP_FAILURE_RATE,
  maxBusinessFailureRate: __ENV.TRIAL_MAX_BUSINESS_FAILURE_RATE,
  p95Ms: __ENV.TRIAL_P95_MS,
  p99Ms: __ENV.TRIAL_P99_MS
})
const targetVus = loadProfile.targetVus
const selectedAccounts = selectParticipantAccounts(accounts, targetVus)
validateReadFixtures(fixtures, selectedAccounts)
const destructiveRunId = assertDestructiveRunAllowed(__ENV.TRIAL_ALLOW_DESTRUCTIVE,
  __ENV.TRIAL_RUN_ID)
validateDestructiveFixtures(fixtures, selectedAccounts, targetVus, destructiveRunId)
validatePermissionCanaries(fixtures.permissionCanaries, accounts, controls)
const destructiveOwnerPlans = buildDestructiveOwnerPlans(fixtures, selectedAccounts, accounts)
const knowledgeOwnerPlans = buildKnowledgeOwnerPlans(fixtures.knowledgeQueries, selectedAccounts)
const scenarioSchedule = buildTrialScenarioSchedule({
  targetVus,
  mainDuration: loadProfile.duration,
  mainGracefulStop: '30s',
  knowledgeVus: knowledgeOwnerPlans.length,
  knowledgeMaxDuration: __ENV.TRIAL_KNOWLEDGE_MAX_DURATION || '2m',
  destructiveVus: destructiveOwnerPlans.length,
  destructiveMaxDuration: __ENV.TRIAL_DESTRUCTIVE_MAX_DURATION || '10m',
  canaryVus: loadProfile.canaryVus,
  canaryMaxDuration: '2m',
  boundedGracefulStop: '30s'
})

export const options = {
  setupTimeout: __ENV.TRIAL_SETUP_TIMEOUT || '10m',
  teardownTimeout: __ENV.TRIAL_TEARDOWN_TIMEOUT || '5m',
  scenarios: {
    main_flow: {
      executor: 'constant-vus',
      ...scenarioSchedule.main
    },
    knowledge_once: {
      executor: 'per-vu-iterations',
      exec: 'knowledgeOnce',
      ...scenarioSchedule.knowledge,
      iterations: 1
    },
    destructive_once: {
      executor: 'per-vu-iterations',
      exec: 'destructiveOnce',
      ...scenarioSchedule.destructive,
      iterations: 1,
    },
    permission_canary: {
      executor: 'per-vu-iterations',
      exec: 'permissionCanary',
      ...scenarioSchedule.canary,
      iterations: 1,
    }
  },
  thresholds: {
    'checks{scenario:main_flow}': [`rate>=${trialThresholds.minCheckRate}`],
    'http_req_failed{scenario:main_flow}': [
      `rate<=${trialThresholds.maxHttpFailureRate}`],
    'http_req_failed{scenario:knowledge_once}': ['rate==0'],
    'http_req_failed{scenario:destructive_once}': ['rate==0'],
    'http_req_failed{scenario:permission_canary}': ['rate==0'],
    'dropped_iterations{scenario:knowledge_once}': ['count==0'],
    'dropped_iterations{scenario:destructive_once}': ['count==0'],
    'dropped_iterations{scenario:permission_canary}': ['count==0'],
    'http_req_duration{scenario:main_flow}': [
      `p(95)<=${trialThresholds.p95Ms}`,
      `p(99)<=${trialThresholds.p99Ms}`
    ],
    trial_business_failed: [`rate<=${trialThresholds.maxBusinessFailureRate}`],
    trial_skipped: ['count==0'],
    'trial_critical_failures{gate:preflight}': ['count==0'],
    'trial_critical_failures{gate:main_flow}': ['count==0'],
    'trial_critical_failures{gate:knowledge_once}': ['count==0'],
    'trial_critical_failures{gate:destructive_once}': ['count==0'],
    'trial_critical_failures{gate:permission_canary}': ['count==0'],
    'trial_critical_failures{gate:teardown}': ['count==0'],
    'trial_critical_failure_rate{gate:preflight}': ['rate==0'],
    'trial_critical_failure_rate{gate:main_flow}': ['rate==0'],
    'trial_critical_failure_rate{gate:knowledge_once}': ['rate==0'],
    'trial_critical_failure_rate{gate:destructive_once}': ['rate==0'],
    'trial_critical_failure_rate{gate:permission_canary}': ['rate==0'],
    'trial_critical_failure_rate{gate:teardown}': ['rate==0']
  }
}

let session

function currentSession() {
  if (!session) {
    const selectedIndex = Number(execution.vu.idInTest)
    const account = pickAccount(selectedAccounts, selectedIndex)
    session = login(baseUrl, LOGIN_PATH, account, 'main_flow')
  }
  return session
}

function runRead(action, path, body = null, method = 'GET') {
  return requestJson(baseUrl, currentSession(), method, path, body, action, 'main_flow')
}

function runEvidenceRead(action, field, path, body = null, method = 'GET') {
  const activeSession = currentSession()
  const fixture = pickFixture(fixtures, field, activeSession.account, __ITER)
  const result = runRead(action, typeof path === 'function' ? path(fixture) : path,
    typeof body === 'function' ? body(fixture) : body, method)
  try {
    validateReadEvidence(action, fixture, result.payload?.data, activeSession.account)
  } catch (error) {
    recordCriticalResult(false, { action, role: activeSession.account.roleCode,
      gate: 'main_flow' }, error.message, result.response)
    throw error
  }
  return result
}

function validateKnowledgeResult(activeSession, result, requestedProjectIds, limit, gate) {
  try {
    return validateKnowledgeEvidenceResponse(result.payload, requestedProjectIds, limit)
  } catch (error) {
    recordCriticalResult(false, {
      action: 'knowledge_read_evidence', role: activeSession.account.roleCode, gate
    }, error.message, result.response)
    throw error
  }
}

function verifyServerFixture(activeSession, fixture, gate) {
  const result = requestJson(baseUrl, activeSession, 'GET',
    queryPath(fixture.serverRead.path, fixture.serverRead.params), null,
    'destructive_fixture_read', gate)
  if (!result.ok) {
    return false
  }
  try {
    validateServerFixtureOwnership(fixture, result.payload?.data, activeSession.account)
    return result
  } catch (error) {
    recordCriticalResult(false, {
      action: 'destructive_fixture_ownership', role: activeSession.account.roleCode, gate
    }, error.message, result.response)
    return false
  }
}

function verifyDestructiveResult(activeSession, fixture, responseData, gate) {
  let resultRead
  try {
    resultRead = buildDestructiveResultRead(fixture, responseData)
  } catch (error) {
    recordCriticalResult(false, {
      action: 'destructive_result_read', role: activeSession.account.roleCode, gate
    }, error.message)
    throw error
  }
  const result = requestJson(baseUrl, activeSession, resultRead.method,
    queryPath(resultRead.path, resultRead.params), resultRead.payload,
    'destructive_result_read', gate)
  if (!result.ok) {
    throw new Error(`destructive result read failed: ${fixture.actionId}`)
  }
  try {
    return validateDestructiveResultScope(fixture, responseData, result.payload?.data)
  } catch (error) {
    recordCriticalResult(false, {
      action: 'destructive_result_scope', role: activeSession.account.roleCode, gate
    }, error.message, result.response)
    throw error
  }
}

function runDestructive(activeSession, action, field, fixture, targetFactory,
    gate = 'destructive_once') {
  if (!fixture || fixture.ownerUsername !== activeSession.account.username
      || fixture.runId !== destructiveRunId) {
    recordCriticalResult(false, {
      action, role: activeSession.account.roleCode, gate
    }, `missing owned ${field} fixture for ${activeSession.account.username}`)
    throw new Error(`missing owned ${field} fixture for ${activeSession.account.username}`)
  }
  const serverRead = verifyServerFixture(activeSession, fixture, gate)
  if (!serverRead) {
    throw new Error(`destructive fixture ownership failed: ${field}/${fixture.id ?? fixture.taskId}`)
  }
  const requestTarget = targetFactory(fixture)
  const result = executeDestructiveRequest(fixture, serverRead.payload?.data, requestTarget,
    activeSession.account, () =>
    requestJson(baseUrl, activeSession, requestTarget.method,
      queryPath(requestTarget.path, requestTarget.params), requestTarget.payload,
      action, gate))
  if (!result.ok) {
    throw new Error(`destructive request failed: ${field}/${fixture.actionId}`)
  }
  const actualResult = verifyDestructiveResult(activeSession, fixture, result.payload?.data,
    gate)
  const consistencyFailures = verifyConsistencyForResult(activeSession, actualResult, gate)
  if (consistencyFailures.length > 0) {
    throw new Error(consistencyFailures.join('; '))
  }
  return actualResult
}

const actions = {
  project_list() {
    runEvidenceRead('project_list', 'projects', (fixture) => queryPath('/project/base/page', {
      pageNo: 1, pageSize: 100, ownerUserId: fixture.ownerUserId
    }))
  },
  project_detail() {
    runEvidenceRead('project_detail', 'projects', (fixture) =>
      queryPath('/project/base/get', { id: fixture.id }))
  },
  process_list() {
    runEvidenceRead('process_list', 'processTasks', (fixture) =>
      queryPath('/project/process-task/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId }))
  },
  process_detail() {
    runEvidenceRead('process_detail', 'processTasks', (fixture) =>
      queryPath('/project/mobile/process-task/get', { id: fixture.id }))
  },
  report_query() {
    runEvidenceRead('report_query', 'reportDefinitions', '/project/report/query',
      (fixture) => fixture.payload || { reportCode: fixture.code }, 'POST')
  },
  quality_trace() {
    runEvidenceRead('quality_trace', 'projects', '/project/quality-trace/query', (fixture) => ({
      projectId: fixture.projectId,
      pageNo: 1,
      pageSize: 1
    }), 'POST')
  },
  ai_result() {
    runEvidenceRead('ai_result', 'aiTasks', (fixture) =>
      queryPath('/project/ai/task/get', { id: fixture.id }))
  },
  attachment_read() {
    const fixture = pickFixture(fixtures, 'attachments', currentSession().account, __ITER)
    requestAttachmentContent(baseUrl, currentSession(), '/project/attachment/list', fixture,
      'main_flow')
  },
  cost_ledger() {
    runEvidenceRead('cost_ledger', 'costLedgers', (fixture) =>
      queryPath('/project/cost-ledger/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId }))
  },
  work_report_create(activeSession, fixture, gate) {
    runDestructive(activeSession, 'work_report_create', 'workReportDrafts', fixture, (fixture) =>
      buildDestructiveRequestTarget('work_report_create', fixture), gate)
  },
  handover_review(activeSession, fixture, gate) {
    runDestructive(activeSession, 'handover_review', 'handovers', fixture, (fixture) =>
      buildDestructiveRequestTarget('handover_review', fixture), gate)
  },
  acceptance_create(activeSession, fixture, gate) {
    runDestructive(activeSession, 'acceptance_create', 'acceptanceDrafts', fixture, (fixture) =>
      buildDestructiveRequestTarget('acceptance_create', fixture), gate)
  },
  inbound_confirm(activeSession, fixture, gate) {
    runDestructive(activeSession, 'inbound_confirm', 'inboundDraftIds', fixture, (fixture) =>
      buildDestructiveRequestTarget('inbound_confirm', fixture), gate)
  },
  outbound_confirm(activeSession, fixture, gate) {
    runDestructive(activeSession, 'outbound_confirm', 'outboundDraftIds', fixture, (fixture) =>
      buildDestructiveRequestTarget('outbound_confirm', fixture), gate)
  },
  approval_decide(activeSession, fixture, gate) {
    runDestructive(activeSession, 'approval_decide', 'approvalTasks', fixture, (fixture) =>
      buildDestructiveRequestTarget('approval_decide', fixture), gate)
  }
}

export default function () {
  const activeSession = currentSession()
  const roleActions = readOnlyMainActionsForRole(activeSession.account.roleCode)
  const action = roleActions[__ITER % roleActions.length]
  actions[action]()
  sleep(Number(__ENV.TRIAL_THINK_TIME_SECONDS || '0.5'))
}

export function knowledgeOnce() {
  const plan = knowledgeOwnerPlans[Number(execution.scenario.iterationInTest)]
  if (!plan) {
    throw new Error('missing bounded knowledge owner plan')
  }
  const activeSession = login(baseUrl, LOGIN_PATH, plan.account, 'knowledge_once')
  const fixture = plan.fixture
  const projectIds = fixture.expectation === 'allowed'
    ? fixture.allowedProjectIds
    : [...fixture.allowedProjectIds, ...fixture.forbiddenProjectIds]
  const body = { query: fixture.query, projectIds, limit: fixture.limit }
  if (fixture.expectation === 'allowed') {
    const result = requestJson(baseUrl, activeSession, 'POST', KNOWLEDGE_RETRIEVE_PATH,
      body, 'knowledge_positive', 'knowledge_once')
    validateKnowledgeResult(activeSession, result, fixture.allowedProjectIds, fixture.limit,
      'knowledge_once')
    return
  }
  const denied = requestKnowledgeDenied(baseUrl, activeSession, KNOWLEDGE_RETRIEVE_PATH,
    body, 'knowledge_negative', 'knowledge_once')
  if (!denied.ok) {
    throw new Error(`knowledge negative evidence failed: ${plan.account.username}`)
  }
}

export function destructiveOnce() {
  const planIndex = Number(execution.scenario.iterationInTest)
  const plan = destructiveOwnerPlans[planIndex]
  if (!plan) {
    recordCriticalResult(false, {
      action: 'destructive_plan', role: 'unknown', gate: 'destructive_once'
    }, `missing destructive owner plan at index ${planIndex}`)
    throw new Error(`missing destructive owner plan at index ${planIndex}`)
  }
  const activeSession = login(baseUrl, LOGIN_PATH, plan.account, 'destructive_once')
  for (const { action, fixture } of plan.workItems) {
    actions[action](activeSession, fixture, 'destructive_once')
  }
}

export function permissionCanary() {
  const canary = fixtures.permissionCanaries[Number(execution.scenario.iterationInTest)]
  if (!canary) {
    throw new Error('missing permission canary plan')
  }
  const owner = [...accounts, ...controls]
    .find((account) => account.username === canary.ownerUsername)
  const stage = executeCanaryStage(canary, 'deny', (request) =>
    requestDenied(baseUrl, login(baseUrl, LOGIN_PATH, owner, 'permission_canary'),
      queryPath(request.path, request.params), `permission_canary_${canary.type}`,
      'permission_canary'))
  try {
    validateCanaryDeniedResponse(canary, stage.result)
  } catch (error) {
    recordCriticalResult(false, {
      action: `permission_canary_${canary.type}`, role: owner.roleCode, gate: 'permission_canary'
    }, error.message, stage.result?.response)
    throw error
  }
  return stage.result
}

function verifyAllAccounts(accounts, controls) {
  const sessions = {}
  const failedUsernames = []
  for (const account of [...accounts, ...controls]) {
    const verified = verifyLogin(baseUrl, LOGIN_PATH, account, 'preflight')
    if (verified) {
      sessions[account.username] = verified
    } else {
      failedUsernames.push(account.username)
    }
  }
  if (failedUsernames.length > 0) {
    throw new Error(accountPreflightFailureMessage(accounts.length, controls.length,
      failedUsernames.length))
  }
  return sessions
}

function verifyCanaryTargets(sessions) {
  const failures = []
  for (const canary of fixtures.permissionCanaries) {
    const verifierAccount = [...accounts, ...controls]
      .find((account) => account.username === canary.verifierUsername)
    const verifier = sessions[canary.verifierUsername]
    const result = executeCanaryStage(canary, 'baseline', (stageRequest) =>
      requestJson(baseUrl, verifier, stageRequest.method,
        queryPath(stageRequest.path, stageRequest.params), stageRequest.body,
        `canary_target_${canary.type}`, 'preflight')).result
    try {
      if (!result.ok) {
        throw new Error(`permission canary target does not exist: ${canary.type}`)
      }
      validateCanaryTarget(canary, verifierAccount, result.payload?.data)
    } catch (error) {
      failures.push(error.message)
      recordCriticalResult(false, {
        action: `canary_target_${canary.type}`, role: verifierAccount.roleCode, gate: 'preflight'
      }, error.message, result.response)
    }
  }
  if (failures.length > 0) {
    throw new Error(`canary target preflight failed: ${failures.join('; ')}`)
  }
}

function restoreCanaryTargets(canaryVerifiers) {
  return restorePermissionCanaryTargets(fixtures.permissionCanaries, canaryVerifiers,
    (canary, verifier, request) => requestJson(baseUrl, verifier, request.method,
      queryPath(request.path, request.params), request.body,
      `canary_restore_${canary.type}`, 'teardown'),
    ({ canary, verifier, error, response }) => recordCriticalResult(false, {
      action: `canary_restore_${canary.type}`,
      role: verifier?.account?.roleCode || 'unknown', gate: 'teardown'
    }, error.message, response))
}

function consistencyQueryParams(fixture, query) {
  if (fixture.type === 'stock_balance' || fixture.type === 'reversal_link') {
    return { projectId: query.projectId, bizType: query.bizType, bizId: query.bizId,
      pageNo: 1, pageSize: 100 }
  }
  if (fixture.type === 'acceptance_capacity') {
    return { id: query.id }
  }
  if (fixture.type === 'duplicate_count') {
    return { projectId: query.projectId, inboundNo: query.inboundNo, pageNo: 1, pageSize: 2 }
  }
  throw new Error(`unsupported consistency query type: ${fixture.type}`)
}

function verifyConsistencyForResult(activeSession, actualResult, gate, includeReversal = false) {
  const failures = []
  const expectedTypes = requiredConsistencyTypesForAction(fixtures, actualResult.actionId,
    includeReversal)
  const matchedTypes = new Set()
  for (const fixture of fixtures.consistencyChecks) {
    if (fixture.type === 'tenant_isolation'
        || (fixture.type === 'reversal_link' && !includeReversal)) {
      continue
    }
    for (const query of fixture.queries) {
      if (String(query.projectId) !== actualResult.projectId
          || String(query.actionId) !== actualResult.actionId) {
        continue
      }
      matchedTypes.add(fixture.type)
      const effectiveQuery = fixture.type === 'acceptance_capacity'
        ? { ...query, id: actualResult.entityId }
        : query
      const result = requestJson(baseUrl, activeSession, 'GET',
        queryPath(fixture.path, consistencyQueryParams(fixture, effectiveQuery)), null,
        `consistency_${fixture.type}`, gate)
      const consistent = result.ok
        && evaluateConsistencyInvariant(fixture, result.payload?.data, { query: effectiveQuery })
      check(result.response, { [`consistency ${fixture.type}`]: () => consistent })
      if (!consistent) {
        const message = `consistency check failed: ${fixture.type}/${query.actionId}`
        failures.push(message)
        recordCriticalResult(false, {
          action: `consistency_${fixture.type}`, role: activeSession.account.roleCode, gate
        }, message, result.response)
      }
    }
  }
  for (const type of expectedTypes) {
    if (matchedTypes.has(type)) {
      continue
    }
    const message = `consistency query missing: ${type}/${actualResult.actionId}`
    const tags = { action: `consistency_${type}`, role: activeSession.account.roleCode, gate }
    failures.push(message)
    skipped.add(1, tags)
    recordCriticalResult(false, tags, message)
  }
  return failures
}

function verifyDestructiveFixtures(sessions) {
  const failures = []
  for (const { field, fixture } of destructiveFixtureEntries(fixtures)) {
    const owner = sessions[fixture.ownerUsername]
    if (!owner || !verifyServerFixture(owner, fixture, 'preflight')) {
      failures.push(`${field}/${fixture.id ?? fixture.taskId}`)
    }
  }
  if (failures.length > 0) {
    throw new Error(`destructive fixture preflight failed: ${failures.join(',')}`)
  }
}

export function setup() {
  const sessions = verifyAllAccounts(accounts, controls)
  verifyCanaryTargets(sessions)
  verifyDestructiveFixtures(sessions)
  const verifier = sessions[selectedAccounts[0].username]
  const countFailures = []
  for (const fixture of fixtures.datasetCountChecks) {
    const primary = requestJson(baseUrl, verifier, fixture.method || 'GET',
      queryPath(fixture.path, fixture.params), fixture.body, `dataset_count_${fixture.field}`,
      'preflight')
    const secondary = fixture.secondaryPath
      ? requestJson(baseUrl, verifier, fixture.method || 'GET',
        queryPath(fixture.secondaryPath, fixture.secondaryParams || fixture.params), fixture.body,
        `dataset_count_${fixture.field}_secondary`, 'preflight')
      : null
    const actual = Number(primary.payload?.data?.total || 0)
      + Number(secondary?.payload?.data?.total || 0)
    const valid = primary.ok && (!secondary || secondary.ok) && actual >= Number(fixture.minimum)
    check(primary.response, {
      [`dataset ${fixture.field} minimum`]: () => valid
    })
    if (!valid) {
      const message = `dataset minimum not met: ${fixture.field} expected=${fixture.minimum} actual=${actual}`
      countFailures.push(message)
      recordCriticalResult(false, {
        action: `dataset_count_${fixture.field}`, role: verifier.account.roleCode, gate: 'preflight'
      }, message, primary.response)
    }
  }
  if (countFailures.length > 0) {
    throw new Error(countFailures.join('; '))
  }
  return { canaryVerifiers: createCanaryVerifierSnapshot(fixtures.permissionCanaries, sessions) }
}

export function teardown(setupData) {
  const reversalPaths = {
    product_inbound: '/project/product-inbound/reverse',
    product_outbound: '/project/product-outbound/reverse'
  }
  const teardownFailures = orchestrateTeardown(fixtures.reversalActions, (fixture) => {
    const owner = accounts.find((account) => account.username === fixture.ownerUsername)
    if (!owner || !reversalPaths[fixture.type]) {
      const message = `invalid reversal fixture owner/type: ${fixture.ownerUsername}/${fixture.type}`
      recordCriticalResult(false, { action: 'reversal_action', role: 'unknown', gate: 'teardown' },
        message)
      throw new Error(message)
    }
    const ownerSession = login(baseUrl, LOGIN_PATH, owner, 'teardown')
    const serverRead = verifyServerFixture(ownerSession, fixture, 'teardown')
    if (!serverRead) {
      throw new Error(`reversal fixture ownership failed: ${fixture.type}/${fixture.id}`)
    }
    const requestTarget = {
      method: 'POST', path: reversalPaths[fixture.type],
      params: { id: fixture.id, reason: fixture.reason || `trial reversal ${destructiveRunId}` },
      payload: null
    }
    const result = executeDestructiveRequest(fixture, serverRead.payload?.data, requestTarget,
      ownerSession.account, () =>
      requestJson(baseUrl, ownerSession, requestTarget.method,
        queryPath(requestTarget.path, requestTarget.params), requestTarget.payload,
        'reversal_action', 'teardown'))
    if (!result.ok) {
      throw new Error(`reversal action failed: ${fixture.type}/${fixture.id}`)
    }
    const actualResult = verifyDestructiveResult(ownerSession, fixture, result.payload?.data,
      'teardown')
    const consistencyFailures = verifyConsistencyForResult(ownerSession, actualResult,
      'teardown', true)
    if (consistencyFailures.length > 0) {
      throw new Error(consistencyFailures.join('; '))
    }
  }, () => restoreCanaryTargets(setupData?.canaryVerifiers))
  throwTeardownFailures(teardownFailures)
}

export function handleSummary(data) {
  return createFailLoudSummary(data, [
    'preflight', 'main_flow', 'knowledge_once', 'destructive_once', 'permission_canary', 'teardown'
  ])
}
