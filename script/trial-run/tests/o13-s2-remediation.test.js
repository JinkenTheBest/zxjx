import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

import * as contract from '../lib/trial-contract.js'

const mainPath = new URL('../k6-main-flow.js', import.meta.url)
const readHeavyPath = new URL('../k6-read-heavy.js', import.meta.url)
const runtimePath = new URL('../lib/k6-runtime.js', import.meta.url)
const contractPath = new URL('../lib/trial-contract.js', import.meta.url)
const smokePath = new URL('./create-smoke-fixtures.js', import.meta.url)

test('parses isolated targets with URL and accepts only the exact admin-api endpoint', () => {
  const target = 'http://127.0.0.1:49080/admin-api'
  const approvalId = contract.buildApprovalId('20260729', target)

  assert.equal(contract.assertIsolatedTarget(target, target, 'isolated', approvalId), target)
  for (const invalid of [
    'http://user@127.0.0.1:49080/admin-api',
    'http://127.0.0.1:49080/admin-api?tenant=1',
    'http://127.0.0.1:49080/admin-api#approved',
    'http://127.0.0.1:49080/admin-api/',
    'http://127.0.0.1:49080/x/admin-api',
    'http://prod.internal.example:49080/admin-api',
    'http://production-internal.example:49080/admin-api',
    'http://productioninternal.example:49080/admin-api',
    'http://live.example:49080/admin-api'
  ]) {
    assert.throws(() => contract.assertIsolatedTarget(
      invalid, invalid, 'isolated', contract.buildApprovalId('20260729', invalid)
    ), /TRIAL_BASE_URL|userinfo|query|fragment|admin-api|production-like/)
  }
  const equivalent = 'HTTP://LOCALHOST:80/admin-api'
  const canonical = 'http://localhost/admin-api'
  assert.equal(contract.buildApprovalId('20260729', equivalent),
    contract.buildApprovalId('20260729', canonical))
  assert.equal(contract.assertIsolatedTarget(equivalent, canonical, 'isolated',
    contract.buildApprovalId('20260729', canonical)), canonical)
})

test('keeps the shared contract compatible with k6 runtimes without the URL global', async () => {
  const source = await readFile(contractPath, 'utf8')
  assert.doesNotMatch(source, /\bnew URL\s*\(/)
})

test('maps every write fixture to exactly one selected owner and rejects shared entities', () => {
  const dispatcher = { username: 'disp001', userId: 1, tenantId: 10,
    roleCode: 'project_dispatcher' }
  const worker = { username: 'work001', userId: 2, tenantId: 10,
    roleCode: 'project_worker' }
  const manager = { username: 'manager001', userId: 3, tenantId: 10,
    roleCode: 'project_workshop_manager' }
  const fixture = (owner, actionId, values) => ({
    ownerUsername: owner.username,
    ownerUserId: owner.userId,
    tenantId: owner.tenantId,
    actionId,
    ...values
  })
  const fixtures = {
    workReportDrafts: [fixture(worker, 'work-1', { processTaskId: 501 })],
    handovers: [fixture(dispatcher, 'handover-1', { id: 601 })],
    acceptanceDrafts: [],
    inboundDraftIds: [fixture(dispatcher, 'inbound-1', { id: 701 })],
    outboundDraftIds: [fixture(dispatcher, 'outbound-1', { id: 801 })],
    approvalTasks: []
  }

  const plans = contract.buildDestructiveOwnerPlans(fixtures, [dispatcher, worker, manager])
  assert.equal(plans.flatMap((plan) => plan.workItems).length, 4)
  assert.deepEqual(new Set(plans.flatMap((plan) => plan.workItems.map((item) => item.fixture))),
    new Set(Object.values(fixtures).flat()))

  const allAccounts = [dispatcher, worker, manager]
  assert.throws(() => contract.buildDestructiveOwnerPlans(fixtures, [dispatcher], allAccounts),
    /unselected destructive owner: work001/)
  assert.throws(() => contract.buildDestructiveOwnerPlans({
    ...fixtures,
    handovers: [
      fixtures.handovers[0],
      fixture(manager, 'handover-2', { id: 601 })
    ]
  }, [dispatcher, worker, manager]), /destructive entity.*multiple owners/)
  assert.throws(() => contract.buildDestructiveOwnerPlans({
    ...fixtures,
    handovers: [
      fixtures.handovers[0],
      fixture(manager, 'handover-2', { id: 601 })
    ]
  }, [dispatcher, worker], allAccounts), /destructive entity.*multiple owners/)
})

test('builds non-overlapping bounded stages whose peak never exceeds target VUs', () => {
  assert.equal(typeof contract.buildTrialScenarioSchedule, 'function')
  const schedule = contract.buildTrialScenarioSchedule({
    targetVus: 100,
    mainDuration: '10m',
    mainGracefulStop: '30s',
    knowledgeVus: 12,
    knowledgeMaxDuration: '2m',
    destructiveVus: 96,
    destructiveMaxDuration: '10m',
    canaryVus: 7,
    canaryMaxDuration: '2m',
    boundedGracefulStop: '30s'
  })

  assert.deepEqual(schedule, {
    main: { startTime: '0s', vus: 100, duration: '10m', gracefulStop: '30s' },
    knowledge: { startTime: '630s', vus: 12, maxDuration: '2m', gracefulStop: '30s' },
    destructive: { startTime: '780s', vus: 96, maxDuration: '10m', gracefulStop: '30s' },
    canary: { startTime: '1410s', vus: 7, maxDuration: '2m', gracefulStop: '30s' }
  })
  assert.throws(() => contract.buildTrialScenarioSchedule({
    targetVus: 100, mainDuration: '1m', mainGracefulStop: '0s', knowledgeVus: 101,
    knowledgeMaxDuration: '1m', destructiveVus: 1, destructiveMaxDuration: '1m',
    canaryVus: 1, canaryMaxDuration: '1m'
  }), /exceeds TRIAL_TARGET_VUS/)
  assert.throws(() => contract.buildTrialScenarioSchedule({
    targetVus: 101, mainDuration: '1m', mainGracefulStop: '0s', knowledgeVus: 1,
    knowledgeMaxDuration: '1m', destructiveVus: 1, destructiveMaxDuration: '1m',
    canaryVus: 1, canaryMaxDuration: '1m'
  }), /no more than 100/)
})

test('requires one unique canary owner for every required canary type', () => {
  const participant = (username, userId, roleCode) => ({
    username, userId, roleCode, tenantId: 10
  })
  const participants = [
    participant('lead001', 1, 'project_leader'),
    participant('worker001', 2, 'project_worker'),
    participant('worker002', 3, 'project_worker'),
    participant('manager001', 4, 'project_workshop_manager'),
    participant('stat001', 5, 'project_workshop_stat'),
    participant('purchase001', 6, 'project_purchase'),
    participant('purchase002', 7, 'project_purchase'),
    participant('finance001', 8, 'project_finance'),
    participant('dispatcher001', 9, 'project_dispatcher')
  ]
  const controls = [
    { username: 'controldispatcher', tenantId: 11, roleCode: 'project_dispatcher' },
    { username: 'controlpurchase', tenantId: 11, roleCode: 'project_purchase' }
  ]
  const definitions = [
    ['cross_tenant', 'controldispatcher', 'dispatcher001', '/project/process-task/get'],
    ['cross_workshop', 'manager001', 'lead001', '/project/process-task/get'],
    ['cross_department', 'stat001', 'lead001', '/project/process-task/get'],
    ['unassigned_task', 'worker001', 'lead001', '/project/process-task/get'],
    ['purchase_project', 'purchase001', 'lead001', '/project/process-task/get'],
    ['finance_project', 'finance001', 'lead001', '/project/process-task/get'],
    ['cross_tenant_attachment', 'controlpurchase', 'purchase002', '/project/attachment/list']
  ]
  const canaries = definitions.map(([type, ownerUsername, verifierUsername, path], index) => ({
    type, ownerUsername, verifierUsername, path, method: 'GET', params: { id: 9000 + index },
    targetId: 9000 + index, targetProjectId: 7000 + index,
    targetTenantId: 10, targetOwnerUsername: verifierUsername,
    targetOwnerUserId: participants.find((account) => account.username === verifierUsername).userId,
    targetIdPath: 'id', targetProjectIdPath: 'projectId',
    targetOwnerUserIdPath: type === 'cross_tenant_attachment' ? 'uploadUserId' : 'ownerUserId',
    tenantProof: 'verifier_account'
  }))

  assert.equal(contract.validatePermissionCanaries(canaries, participants, controls), canaries)
  assert.throws(() => contract.validatePermissionCanaries([
    ...canaries,
    { ...canaries[0] }
  ], participants, controls), /exactly one.*canary type/)
  assert.throws(() => contract.validatePermissionCanaries(canaries.map((canary) =>
    canary.type === 'unassigned_task' ? { ...canary, ownerUsername: 'manager001' } : canary
  ), participants, controls), /owner role|unique owner/)
})

test('validates permission denial business codes against the requested interface', () => {
  const response = (code) => ({
    status: 200,
    payload: { code, msg: 'not found', data: null },
    response: { body: JSON.stringify({ code, msg: 'not found', data: null }) }
  })
  const processCanary = { path: '/project/process-task/get' }
  const attachmentCanary = { path: '/project/attachment/list' }

  assert.equal(contract.validateCanaryDeniedResponse(
    processCanary, response(1_050_100_200)), true)
  assert.equal(contract.validateCanaryDeniedResponse(
    attachmentCanary, response(1_050_100_000)), true)
  assert.throws(() => contract.validateCanaryDeniedResponse(
    processCanary, response(1_050_100_000)), /deny code/)
  assert.throws(() => contract.validateCanaryDeniedResponse(
    attachmentCanary, response(1_050_100_200)), /deny code/)
})

test('bounds knowledge to one explicit positive or negative fixture per authorized owner', () => {
  assert.equal(typeof contract.buildKnowledgeOwnerPlans, 'function')
  const accounts = [
    { username: 'lead001', userId: 1, tenantId: 10, roleCode: 'project_leader' },
    { username: 'prod001', userId: 2, tenantId: 10, roleCode: 'project_prod_admin' }
  ]
  const queries = [
    { ownerUsername: 'lead001', ownerUserId: 1, tenantId: 10, expectation: 'allowed',
      query: 'quality', allowedProjectIds: [7001], forbiddenProjectIds: [9001], limit: 5 },
    { ownerUsername: 'prod001', ownerUserId: 2, tenantId: 10, expectation: 'forbidden',
      query: 'cost', allowedProjectIds: [7002], forbiddenProjectIds: [9002], limit: 5 }
  ]

  const plans = contract.buildKnowledgeOwnerPlans(queries, accounts)
  assert.deepEqual(plans.map((plan) => plan.fixture.expectation), ['allowed', 'forbidden'])
  assert.equal(new Set(plans.map((plan) => plan.account.username)).size, plans.length)
  assert.throws(() => contract.buildKnowledgeOwnerPlans([...queries, { ...queries[0] }], accounts),
    /at most one knowledge fixture/)
  assert.throws(() => contract.buildKnowledgeOwnerPlans([{
    ...queries[0], ownerUsername: 'missing001', ownerUserId: 99
  }], accounts), /unselected knowledge owner/)
})

test('selects only owner fixtures and validates fixed non-empty read evidence', () => {
  assert.equal(typeof contract.pickOwnerFixture, 'function')
  assert.equal(typeof contract.validateReadEvidence, 'function')
  const account = { username: 'work001', userId: 42, tenantId: 10,
    roleCode: 'project_worker' }
  const fixture = { id: 501, projectId: 7001, ownerUsername: account.username,
    ownerUserId: account.userId, tenantId: account.tenantId, reportDate: '2026-07-29' }

  assert.equal(contract.pickOwnerFixture({ workReports: [fixture] }, 'workReports', account, 0),
    fixture)
  assert.throws(() => contract.pickOwnerFixture({ workReports: [{
    ...fixture, ownerUsername: 'other001', ownerUserId: 43
  }] }, 'workReports', account, 0), /missing owner fixture/)
  assert.equal(contract.validateReadEvidence('daily_report_list', fixture, {
    list: [{ id: 501, projectId: 7001, reportUserId: 42, reportDate: '2026-07-29' }],
    total: 1
  }, account), true)
  assert.throws(() => contract.validateReadEvidence('daily_report_list', fixture, {
    list: [], total: 0
  }, account), /non-empty/)
  assert.throws(() => contract.validateReadEvidence('daily_report_list', fixture, {
    list: [{ id: 501, projectId: 7002, reportUserId: 42, reportDate: '2026-07-29' }],
    total: 1
  }, account), /projectId/)
  assert.equal(contract.validateReadEvidence('cost_ledger', fixture, {
    list: [{ id: 501, projectId: 7001 }], total: 1
  }, account), true)
  assert.throws(() => contract.validateReadEvidence('cost_ledger', fixture, {
    list: [{ id: 501, projectId: 7001 }], total: 1
  }, { ...account, tenantId: 11 }), /tenant/)
  assert.throws(() => contract.validateReadEvidence('cost_ledger', fixture, {
    list: [{ id: 501, projectId: 7001 }], total: 1
  }, { ...account, userId: 43 }), /owner/)
  assert.equal(contract.validateReadEvidence('quality_trace', fixture, {
    list: [{ projectId: 7001, events: [{ type: 'acceptance' }] }], total: 1
  }, account), true)
  assert.throws(() => contract.validateReadEvidence('quality_trace', fixture, {
    list: [{ projectId: 7001, events: [] }], total: 1
  }, account), /events/)
})

test('bounds knowledge fixtures and evidence to the server limit contract', () => {
  const fixtures = {
    tenantId: 10,
    knowledgeQueries: [{
      ownerUsername: 'lead001', ownerUserId: 1, tenantId: 10,
      expectation: 'allowed', query: 'quality', allowedProjectIds: [7001],
      forbiddenProjectIds: [9001], limit: 51
    }]
  }
  assert.throws(() => contract.validateKnowledgeQueries(fixtures.knowledgeQueries),
    /limit.*50/)
  const payload = {
    code: 0,
    data: Array.from({ length: 3 }, (_, index) => ({
      id: index + 1, projectId: 7001, content: `evidence-${index + 1}`, similarity: 0.9
    }))
  }
  assert.equal(contract.validateKnowledgeEvidenceResponse(payload, [7001], 3).length, 3)
  assert.throws(() => contract.validateKnowledgeEvidenceResponse(payload, [7001], 2),
    /exceeds.*limit/)
})

test('uses fixed result state contracts instead of fixture-defined expectations', () => {
  assert.equal(typeof contract.fixedResultStateContract, 'function')
  assert.deepEqual(contract.fixedResultStateContract('workReportDrafts'),
    [{ path: 'status', operator: 'eq', value: 'normal' }])
  assert.deepEqual(contract.fixedResultStateContract('approvalTasks'),
    [{ path: 'application.approvalStatus', operator: 'eq', value: 'approved' }])
  assert.throws(() => contract.fixedResultStateContract('unknown'), /unsupported result state/)
})

test('keeps knowledge out of continuous traffic and isolates scenario thresholds', async () => {
  const [main, readHeavy, runtime] = await Promise.all([
    readFile(mainPath, 'utf8'),
    readFile(readHeavyPath, 'utf8'),
    readFile(runtimePath, 'utf8')
  ])
  for (const source of [main, readHeavy]) {
    assert.doesNotMatch(source, /knowledge_read\(\)\s*{/)
    assert.match(source, /exec:\s*'knowledgeOnce'/)
    assert.match(source, /buildTrialScenarioSchedule/)
    assert.match(source, /http_req_failed\{scenario:/)
    assert.doesNotMatch(source, /^\s*http_req_failed:\s*\[/m)
    assert.doesNotMatch(source, /\b__VU\b/)
    assert.match(source, /execution\.vu\.idInTest/)
    assert.match(source, /execution\.scenario\.iterationInTest/)
    assert.match(source, /dropped_iterations\{scenario:knowledge_once\}/)
    assert.match(source,
      /handleSummary[\s\S]*createFailLoudSummary\(data,\s*\[[\s\S]*'knowledge_once'/)
  }
  assert.match(runtime, /http\.expectedStatuses\(200, 403, 404\)/)
})

test('smoke manifests follow selected owners and real payload contracts', async () => {
  const source = await readFile(smokePath, 'utf8')
  assert.match(source, /selectParticipantAccounts/)
  assert.match(source, /TRIAL_TARGET_VUS/)
  assert.doesNotMatch(source, /acceptanceDrafts[\s\S]*payload:\s*\{\s*projectId:\s*7001,\s*processTaskId:/)
  for (const field of [
    'reportDate', 'workHours', 'progressPercent', 'reportContent',
    'acceptanceNo', 'batchQty', 'acceptanceType', 'qualifiedQty', 'unqualifiedQty'
  ]) {
    assert.match(source, new RegExp(field))
  }
  assert.match(source, /reportDefinitions:\s*Array\.from\(\{ length: Math\.max\(8,/)
  assert.match(source, /attachments:\s*Array\.from\(\{ length: Math\.max\(8,/)
  assert.match(source, /cross_tenant_attachment/)
})
