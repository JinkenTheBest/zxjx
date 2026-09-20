import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const mainPath = new URL('../k6-main-flow.js', import.meta.url)
const readPath = new URL('../k6-read-heavy.js', import.meta.url)
const runtimePath = new URL('../lib/k6-runtime.js', import.meta.url)
const contractPath = new URL('../lib/trial-contract.js', import.meta.url)
const readmePath = new URL('../README.md', import.meta.url)
const evidencePath = new URL('../../../docs/trial-run/evidence-index.md', import.meta.url)
const acceptancePath = new URL('../../../docs/trial-run/acceptance-report.md', import.meta.url)
const performancePath = new URL('../../../docs/trial-run/performance-error-report.md', import.meta.url)
const roleMatrixPath = new URL('../../../docs/trial-run/role-matrix.md', import.meta.url)

test('permission canaries fail loudly on disclosure or unauthorized success', async () => {
  const source = await readFile(runtimePath, 'utf8')
  assert.ok(source.includes('permission canary failed'))
  assert.ok(source.includes("new Counter('trial_critical_failures')"))
  assert.ok(source.includes("new Rate('trial_critical_failure_rate')"))
  assert.ok(source.includes('recordCriticalResult'))
  assert.ok(source.includes('MAX_ERROR_SAMPLES'))
  assert.ok(source.includes('__VU <= MAX_ERROR_SAMPLES'))
  assert.ok(source.includes('createFailLoudSummary'))
  assert.ok(source.includes('resolveAttachmentRequest'))
  assert.ok(source.includes('attachmentRequest.includeBusinessAuth'))
  assert.ok(source.includes('redirects: 0'))
})

test('main flow covers the required authenticated business paths', async () => {
  const source = await readFile(mainPath, 'utf8')
  const contractSource = await readFile(contractPath, 'utf8')
  const requiredFragments = [
    '/system/auth/login',
    '/project/base/page',
    '/project/base/get',
    '/project/mobile/work-report/create',
    '/project/mobile/process-handover/approve',
    '/project/mobile/acceptance-record/create',
    '/project/mobile/product-inbound/confirm',
    '/project/product-outbound/confirm',
    '/project/approval/task/approve',
    '/project/report/query',
    '/project/attachment/list',
    '/project/ai/task/get',
    '/project/ai/knowledge/retrieve',
    'knowledgeQueries',
    'permissionCanaries',
    'datasetCountChecks',
    '/project/product-inbound/reverse',
    '/project/product-outbound/reverse',
    'consistencyChecks'
  ]
  for (const fragment of requiredFragments) {
    assert.ok(`${source}\n${contractSource}`.includes(fragment), `missing main-flow path ${fragment}`)
  }
  assert.ok(source.includes('assertIsolatedTarget'))
  assert.ok(source.includes('assertDestructiveRunAllowed'))
  assert.ok(source.includes('TRIAL_ALLOW_DESTRUCTIVE'))
  assert.ok(source.includes('validatePermissionCanaries'))
  assert.ok(source.includes('verifyCanaryTargets'))
  assert.ok(source.includes('restoreCanaryTargets'))
  assert.ok(source.includes('canaryRequestSpec'))
  assert.ok(source.includes('createCanaryVerifierSnapshot'))
  assert.ok(source.includes('return { canaryVerifiers'))
  assert.ok(source.includes('teardown(setupData)'))
  assert.ok(source.includes('verifyAllAccounts'))
  assert.ok(source.includes('accounts, controls'))
  assert.ok(source.includes('verifyDestructiveFixtures'))
  assert.ok(source.includes('validateDestructiveResultScope'))
  assert.ok(source.includes('buildDestructiveResultRead'))
  assert.ok(source.includes('destructive_result_read'))
  assert.ok(source.includes('verifyConsistencyForResult'))
  assert.ok(source.includes('consistency query missing'))
  assert.ok(source.includes('orchestrateTeardown'))
  assert.ok(source.includes('restoreCanaryTargets'))
  assert.ok(source.includes('throwTeardownFailures'))
  assert.ok(source.includes('executeCanaryStage'))
  assert.ok(source.includes('restoreCanaryTargets'))
  assert.ok(source.includes('throwTeardownFailures'))
  assert.ok(source.includes('actualResult'))
  assert.ok(source.includes('fixture.secondaryPath'))
  assert.ok(source.includes('dataset minimum not met'))
  assert.ok(source.includes('reversal action failed'))
  assert.ok(source.includes('consistency check failed'))
  assert.ok(source.includes('requestAttachmentContent'))
  assert.ok(source.includes('export function knowledgeOnce()'))
  assert.ok(source.includes("requestJson(baseUrl, activeSession, 'POST', KNOWLEDGE_RETRIEVE_PATH"))
  assert.ok(source.includes('validateKnowledgeEvidenceResponse'))
  assert.ok(source.includes("action: 'knowledge_read_evidence'"))
  assert.ok(source.includes('fixture.allowedProjectIds'))
  assert.ok(source.includes('fixture.limit'))
  assert.ok(source.includes('handleSummary'))
  assert.ok(source.includes('fixture.queries'))
  assert.ok(source.includes('canary_restore_'))
  assert.equal(source.includes("canary.method || 'GET'"), false)
  assert.equal(source.includes('canary.body'), false)
  assert.equal(source.includes('of 108 accounts'), false)
  assert.ok(source.includes('validateFixtureManifest(JSON.parse(open('))
  assert.ok(source.includes('__ENV.TRIAL_RUN_ID'))
  assert.ok(source.includes("setupTimeout: __ENV.TRIAL_SETUP_TIMEOUT || '10m'"))
  assert.ok(source.includes("teardownTimeout: __ENV.TRIAL_TEARDOWN_TIMEOUT || '5m'"))
  assert.equal(source.includes('trial_reversal_link'), false)
  assert.ok(source.includes("executor: 'per-vu-iterations'"))
  assert.ok(source.includes("exec: 'destructiveOnce'"))
  assert.ok(source.includes('destructiveOwnerPlans.length'))
  assert.ok(source.includes('iterations: 1'))
  assert.ok(source.includes('readOnlyMainActionsForRole'))
  assert.ok(source.includes('execution.scenario.iterationInTest'))
  assert.ok(source.includes('export function destructiveOnce()'))
  assert.equal(source.includes('actionsForRole(activeSession.account.roleCode).main'), false)
  for (const gate of [
    'preflight', 'main_flow', 'knowledge_once', 'destructive_once', 'permission_canary', 'teardown'
  ]) {
    assert.ok(source.includes(`trial_critical_failures{gate:${gate}}`), `missing ${gate} threshold`)
  }
})

test('read-heavy flow remains read-only and includes reports, attachments, AI and knowledge reads', async () => {
  const source = await readFile(readPath, 'utf8')
  const requiredFragments = [
    '/system/auth/login',
    '/project/base/page',
    '/project/process-task/page',
    '/project/work-report/page',
    '/project/report/query',
    '/project/attachment/list',
    '/project/ai/task/get',
    '/project/ai/knowledge/retrieve',
    'knowledgeQueries',
    'permissionCanaries',
    'datasetCountChecks'
  ]
  for (const fragment of requiredFragments) {
    assert.ok(source.includes(fragment), `missing read-heavy path ${fragment}`)
  }
  for (const forbiddenFragment of [
    '/work-report/create',
    '/process-handover/approve',
    '/acceptance-record/create',
    '/product-inbound/confirm',
    '/product-outbound/confirm',
    '/approval/task/approve'
  ]) {
    assert.equal(source.includes(forbiddenFragment), false,
      `read-heavy script contains write path ${forbiddenFragment}`)
  }
  assert.ok(source.includes('assertIsolatedTarget'))
  assert.ok(source.includes('validatePermissionCanaries'))
  assert.ok(source.includes('verifyCanaryTargets'))
  assert.ok(source.includes('restoreCanaryTargets'))
  assert.ok(source.includes('canaryRequestSpec'))
  assert.ok(source.includes('createCanaryVerifierSnapshot'))
  assert.ok(source.includes('executeCanaryStage'))
  assert.ok(source.includes('return { canaryVerifiers'))
  assert.ok(source.includes('teardown(setupData)'))
  assert.ok(source.includes('verifyAllAccounts'))
  assert.ok(source.includes('accounts, controls'))
  assert.ok(source.includes('fixture.secondaryPath'))
  assert.ok(source.includes('dataset minimum not met'))
  assert.ok(source.includes('requestAttachmentContent'))
  for (const mobileRead of [
    '/project/mobile/process-task/page',
    '/project/mobile/process-task/get',
    '/project/mobile/work-report/page'
  ]) {
    assert.ok(source.includes(mobileRead), `missing worker mobile read ${mobileRead}`)
  }
  assert.ok(source.includes('export function knowledgeOnce()'))
  assert.ok(source.includes("requestJson(baseUrl, activeSession, 'POST', KNOWLEDGE_RETRIEVE_PATH"))
  assert.ok(source.includes('validateKnowledgeEvidenceResponse'))
  assert.ok(source.includes("action: 'knowledge_read_evidence'"))
  assert.ok(source.includes('fixture.allowedProjectIds'))
  assert.ok(source.includes('fixture.limit'))
  assert.ok(source.includes('return requestJson(baseUrl, currentSession(), method, path, body'))
  assert.ok(source.includes('handleSummary'))
  assert.equal(source.includes('for (const query of fixture.queries)'), false)
  assert.ok(source.includes('canary_restore_'))
  assert.equal(source.includes("canary.method || 'GET'"), false)
  assert.equal(source.includes('canary.body'), false)
  assert.equal(source.includes('of 108 accounts'), false)
  assert.ok(source.includes('__ENV.TRIAL_RUN_ID'))
  assert.ok(source.includes("setupTimeout: __ENV.TRIAL_SETUP_TIMEOUT || '10m'"))
  assert.ok(source.includes("teardownTimeout: __ENV.TRIAL_TEARDOWN_TIMEOUT || '5m'"))
  assert.equal(source.includes('trial_reversal_link'), false)
  for (const gate of ['preflight', 'read_heavy', 'knowledge_once', 'permission_canary', 'teardown']) {
    assert.ok(source.includes(`trial_critical_failures{gate:${gate}}`), `missing ${gate} threshold`)
  }
})

test('trial documentation records real destructive and MC-11 contracts with truthful run state', async () => {
  const [readme, evidence, acceptance, performance, roleMatrix] = await Promise.all([
    readFile(readmePath, 'utf8'),
    readFile(evidencePath, 'utf8'),
    readFile(acceptancePath, 'utf8'),
    readFile(performancePath, 'utf8'),
    readFile(roleMatrixPath, 'utf8')
  ])
  for (const document of [readme, evidence, acceptance, performance]) {
    assert.match(document, /POST `?\/project\/ai\/knowledge\/retrieve`?/)
    assert.match(document, /project:ai:query/)
    assert.match(document, /non-empty evidence list/)
    assert.match(document, /projectId.*requested.*project(?:Ids| IDs)/s)
    assert.match(document, /id.*content.*similarity/s)
    assert.match(document, /200.*403.*404/s)
    assert.match(document, /1050100200/)
    assert.match(document, /code.*msg.*data/s)
    assert.match(document, /destructive_once/)
    assert.doesNotMatch(document, /MC-11.*waiting/s)
  }
  assert.match(readme, /responseType.*`id`.*`boolean`/s)
  assert.match(readme, /resultRead.*authoritative GET/s)
  assert.match(readme, /owner_scoped/)
  assert.match(readme, /`\/project\/mobile\/work-report\/get`/)
  assert.match(readme, /`\/project\/mobile\/process-handover\/get`/)
  assert.doesNotMatch(readme, /resultFields\.projectId\/actionId/)
  assert.match(evidence, /Long\/Boolean.*authoritative GET/s)
  assert.match(acceptance, /Long\/Boolean.*authoritative GET/s)
  assert.match(performance, /Long\/Boolean.*authoritative GET/s)
  assert.match(roleMatrix, /`\/project\/mobile\/process-task\/(page|get)`/)
  assert.match(roleMatrix, /`\/project\/mobile\/work-report\/(page|get)`/)
  assert.match(readme, /destructive_once.*per-vu-iterations/s)
  assert.match(readme, /owner.*fixture.*once/s)
  assert.match(readme, /main_flow.*read-only/s)
  assert.match(roleMatrix, /destructive_once.*owner.*fixture.*once/s)
  assert.match(evidence, /MC-11.*passed for provisioning/s)
  assert.match(acceptance, /MC-11.*passed for provisioning/s)
  assert.match(performance, /Status: `cancelled_by_user_not_run`/)
  for (const document of [evidence, acceptance, performance]) {
    assert.match(document, /cancelled.*not evaluated/s)
  }
  assert.match(readme, /TOCTOU/)
  assert.match(readme, /server-side state lock.*idempotency.*conditional update/s)
  assert.match(readme, /verifier GET response.*entity `id`.*`projectId`/s)
  assert.equal(readme.includes('neither may self-certify through `id`'), false)
})
