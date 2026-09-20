import { check, sleep } from 'k6'
import { SharedArray } from 'k6/data'
import execution from 'k6/execution'

import {
  accountPreflightFailureMessage,
  actionsForRole,
  assertIsolatedTarget,
  buildKnowledgeOwnerPlans,
  buildTrialScenarioSchedule,
  canaryRequestSpec,
  createCanaryVerifierSnapshot,
  executeCanaryStage,
  pickAccount,
  resolveTrialLoadProfile,
  resolveTrialThresholds,
  selectParticipantAccounts,
  validateAccounts,
  validateCanaryDeniedResponse,
  validateCanaryTarget,
  validateControlAccounts,
  validateFixtureManifest,
  validateKnowledgeEvidenceResponse,
  validatePermissionCanaries,
  validateReadEvidence,
  validateReadFixtures,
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
const trialThresholds = resolveTrialThresholds('read-heavy', {
  minCheckRate: __ENV.TRIAL_MIN_CHECK_RATE,
  maxHttpFailureRate: __ENV.TRIAL_MAX_HTTP_FAILURE_RATE,
  maxBusinessFailureRate: __ENV.TRIAL_MAX_BUSINESS_FAILURE_RATE,
  p95Ms: __ENV.TRIAL_P95_MS,
  p99Ms: __ENV.TRIAL_P99_MS
})
const targetVus = loadProfile.targetVus
const selectedAccounts = selectParticipantAccounts(accounts, targetVus)
validateReadFixtures(fixtures, selectedAccounts)
validatePermissionCanaries(fixtures.permissionCanaries, accounts, controls)
const knowledgeOwnerPlans = buildKnowledgeOwnerPlans(fixtures.knowledgeQueries, selectedAccounts)
const scenarioSchedule = buildTrialScenarioSchedule({
  targetVus,
  mainDuration: loadProfile.duration,
  mainGracefulStop: '30s',
  knowledgeVus: knowledgeOwnerPlans.length,
  knowledgeMaxDuration: __ENV.TRIAL_KNOWLEDGE_MAX_DURATION || '2m',
  destructiveVus: 0,
  destructiveMaxDuration: '0s',
  canaryVus: loadProfile.canaryVus,
  canaryMaxDuration: '2m',
  boundedGracefulStop: '30s'
})

export const options = {
  setupTimeout: __ENV.TRIAL_SETUP_TIMEOUT || '10m',
  teardownTimeout: __ENV.TRIAL_TEARDOWN_TIMEOUT || '5m',
  scenarios: {
    read_heavy: {
      executor: 'constant-vus',
      ...scenarioSchedule.main
    },
    knowledge_once: {
      executor: 'per-vu-iterations',
      exec: 'knowledgeOnce',
      ...scenarioSchedule.knowledge,
      iterations: 1
    },
    permission_canary: {
      executor: 'per-vu-iterations',
      exec: 'permissionCanary',
      ...scenarioSchedule.canary,
      iterations: 1,
    }
  },
  thresholds: {
    'checks{scenario:read_heavy}': [`rate>=${trialThresholds.minCheckRate}`],
    'http_req_failed{scenario:read_heavy}': [
      `rate<=${trialThresholds.maxHttpFailureRate}`],
    'http_req_failed{scenario:knowledge_once}': ['rate==0'],
    'http_req_failed{scenario:permission_canary}': ['rate==0'],
    'dropped_iterations{scenario:knowledge_once}': ['count==0'],
    'dropped_iterations{scenario:permission_canary}': ['count==0'],
    'http_req_duration{scenario:read_heavy}': [
      `p(95)<=${trialThresholds.p95Ms}`,
      `p(99)<=${trialThresholds.p99Ms}`
    ],
    trial_business_failed: [`rate<=${trialThresholds.maxBusinessFailureRate}`],
    trial_skipped: ['count==0'],
    'trial_critical_failures{gate:preflight}': ['count==0'],
    'trial_critical_failures{gate:read_heavy}': ['count==0'],
    'trial_critical_failures{gate:knowledge_once}': ['count==0'],
    'trial_critical_failures{gate:permission_canary}': ['count==0'],
    'trial_critical_failures{gate:teardown}': ['count==0'],
    'trial_critical_failure_rate{gate:preflight}': ['rate==0'],
    'trial_critical_failure_rate{gate:read_heavy}': ['rate==0'],
    'trial_critical_failure_rate{gate:knowledge_once}': ['rate==0'],
    'trial_critical_failure_rate{gate:permission_canary}': ['rate==0'],
    'trial_critical_failure_rate{gate:teardown}': ['rate==0']
  }
}

let session

function currentSession() {
  if (!session) {
    const selectedIndex = Number(execution.vu.idInTest)
    session = login(baseUrl, LOGIN_PATH, pickAccount(selectedAccounts, selectedIndex), 'read_heavy')
  }
  return session
}

function read(action, path, body = null, method = 'GET') {
  return requestJson(baseUrl, currentSession(), method, path, body, action, 'read_heavy')
}

function readEvidence(action, field, path, body = null, method = 'GET') {
  const activeSession = currentSession()
  const fixture = pickFixture(fixtures, field, activeSession.account, __ITER)
  const result = read(action, typeof path === 'function' ? path(fixture) : path,
    typeof body === 'function' ? body(fixture) : body, method)
  try {
    validateReadEvidence(action, fixture, result.payload?.data, activeSession.account)
  } catch (error) {
    recordCriticalResult(false, { action, role: activeSession.account.roleCode,
      gate: 'read_heavy' }, error.message, result.response)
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

const actions = {
  project_list() {
    readEvidence('project_list', 'projects', (fixture) => queryPath('/project/base/page', {
      pageNo: 1, pageSize: 100, ownerUserId: fixture.ownerUserId
    }))
  },
  process_list() {
    readEvidence('process_list', 'processTasks', (fixture) =>
      queryPath('/project/process-task/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId }))
  },
  process_detail() {
    readEvidence('process_detail', 'processTasks', (fixture) =>
      queryPath('/project/process-task/get', { id: fixture.id }))
  },
  my_process_list() {
    readEvidence('my_process_list', 'processTasks', (fixture) =>
      queryPath('/project/mobile/process-task/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId }))
  },
  my_process_detail() {
    readEvidence('my_process_detail', 'processTasks', (fixture) =>
      queryPath('/project/mobile/process-task/get', { id: fixture.id }))
  },
  work_report_list() {
    readEvidence('work_report_list', 'workReports', (fixture) =>
      queryPath('/project/work-report/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId, reportUserId: fixture.ownerUserId }))
  },
  my_work_report_list() {
    readEvidence('my_work_report_list', 'workReports', (fixture) =>
      queryPath('/project/mobile/work-report/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId, reportUserId: fixture.ownerUserId }))
  },
  daily_report_list() {
    readEvidence('daily_report_list', 'workReports', (fixture) =>
      queryPath('/project/mobile/work-report/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId, reportUserId: fixture.ownerUserId,
        reportDateBegin: fixture.reportDate, reportDateEnd: fixture.reportDate }))
  },
  handover_list() {
    readEvidence('handover_list', 'handovers', (fixture) =>
      queryPath('/project/process-handover/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId }))
  },
  acceptance_list() {
    readEvidence('acceptance_list', 'acceptanceDrafts', (fixture) =>
      queryPath('/project/acceptance-record/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId }))
  },
  approval_list() {
    readEvidence('approval_list', 'approvalTasks',
      '/project/approval/task/todo-page?pageNo=1&pageSize=100')
  },
  approval_read() {
    readEvidence('approval_read', 'approvalTasks', (fixture) =>
      queryPath('/project/approval/task/detail', {
      processInstanceId: fixture.processInstanceId,
      taskId: fixture.taskId
      }))
  },
  requisition_list() {
    readEvidence('requisition_list', 'materialRequisitions', (fixture) =>
      queryPath('/project/material-requisition/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId }))
  },
  cost_apply_list() {
    readEvidence('cost_apply_list', 'costApplications', (fixture) =>
      queryPath('/project/cost-apply/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId }))
  },
  cost_ledger() {
    readEvidence('cost_ledger', 'costLedgers', (fixture) =>
      queryPath('/project/cost-ledger/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId }))
  },
  stock_ledger() {
    readEvidence('stock_ledger', 'stockLedgers', (fixture) =>
      queryPath('/project/stock-ledger/page', { pageNo: 1, pageSize: 100,
        projectId: fixture.projectId }))
  },
  report_query() {
    readEvidence('report_query', 'reportDefinitions', '/project/report/query',
      (fixture) => fixture.payload || { reportCode: fixture.code }, 'POST')
  },
  quality_trace() {
    readEvidence('quality_trace', 'projects', '/project/quality-trace/query', (fixture) => ({
      projectId: fixture.projectId, pageNo: 1, pageSize: 1
    }), 'POST')
  },
  attachment_read() {
    const fixture = pickFixture(fixtures, 'attachments', currentSession().account, __ITER)
    requestAttachmentContent(baseUrl, currentSession(), '/project/attachment/list', fixture,
      'read_heavy')
  },
  ai_result() {
    readEvidence('ai_result', 'aiTasks', (fixture) =>
      queryPath('/project/ai/task/get', { id: fixture.id }))
  },
}

export default function () {
  const activeSession = currentSession()
  const roleActions = actionsForRole(activeSession.account.roleCode).read
  const action = roleActions[__ITER % roleActions.length]
  actions[action]()
  sleep(Number(__ENV.TRIAL_THINK_TIME_SECONDS || '0.2'))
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
    const result = executeCanaryStage(canary, 'baseline', (request) =>
      requestJson(baseUrl, sessions[canary.verifierUsername], request.method,
        queryPath(request.path, request.params), request.body,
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

export function setup() {
  const sessions = verifyAllAccounts(accounts, controls)
  verifyCanaryTargets(sessions)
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
  const teardownFailures = restoreCanaryTargets(setupData?.canaryVerifiers)
  throwTeardownFailures(teardownFailures)
}

export function handleSummary(data) {
  return createFailLoudSummary(data, [
    'preflight', 'read_heavy', 'knowledge_once', 'permission_canary', 'teardown'
  ])
}
