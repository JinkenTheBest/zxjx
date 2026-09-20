import assert from 'node:assert/strict'
import test from 'node:test'

import * as trialContract from '../lib/trial-contract.js'

import {
  assertIsolatedTarget,
  buildApprovalId,
  evaluateConsistencyInvariant,
  matchesExpectations,
  selectParticipantAccounts,
  validateCanaryTarget,
  validateControlAccounts,
  validateConsistencyChecks,
  validateDatasetCountChecks,
  validateDatasetSnapshot,
  validatePermissionCanaries,
  validateServerFixtureOwnership
} from '../lib/trial-contract.js'

const roleCounts = {
  project_leader: 4,
  project_prod_admin: 8,
  project_dispatcher: 12,
  project_workshop_manager: 12,
  project_workshop_stat: 12,
  project_worker: 32,
  project_purchase: 10,
  project_finance: 10
}

function participants(extraWorkers = 0) {
  const counts = { ...roleCounts, project_worker: roleCounts.project_worker + extraWorkers }
  let userId = 1000
  return Object.entries(counts).flatMap(([roleCode, count]) =>
    Array.from({ length: count }, (_, index) => ({
      username: `p${roleCode.replaceAll('_', '')}${String(index + 1).padStart(3, '0')}`,
      password: 'runtime-secret', roleCode, tenantId: 10, userId: userId++
    }))
  )
}

test('selects VU subsets by the fixed 4/8/12/12/12/32/10/10 role weights', () => {
  const available = participants(5)
  const selected = selectParticipantAccounts(available, 20)
  assert.deepEqual(Object.fromEntries(Object.keys(roleCounts).map((roleCode) => [
    roleCode, selected.filter((account) => account.roleCode === roleCode).length
  ])), {
    project_leader: 1,
    project_prod_admin: 2,
    project_dispatcher: 3,
    project_workshop_manager: 2,
    project_workshop_stat: 2,
    project_worker: 6,
    project_purchase: 2,
    project_finance: 2
  })
  const minimum = selectParticipantAccounts(available, 8)
  assert.equal(minimum.length, 8)
  assert.deepEqual(minimum.map((account) => account.roleCode), Object.keys(roleCounts))
  assert.equal(minimum.some((account) => account.roleCode === 'project_finance'), true)
  for (let targetVus = 8; targetVus <= 100; targetVus += 1) {
    assert.equal(selectParticipantAccounts(available, targetVus).length, targetVus,
      `target ${targetVus} must select exactly ${targetVus} accounts`)
  }
  assert.deepEqual(selectParticipantAccounts(participants(), 100), participants())
  assert.throws(() => selectParticipantAccounts(participants(), 7), /at least 8/)
  assert.throws(() => selectParticipantAccounts(available, 101), /no more than 100/)
})

test('builds isolated destructive plans from a complete artifact for every load profile', () => {
  const available = participants()
  const minimumAccounts = selectParticipantAccounts(available, 10)
  const minimumUsernames = new Set(minimumAccounts.map((account) => account.username))
  let entityId = 10_000
  const fixtures = {
    workReportDrafts: [],
    handovers: [],
    acceptanceDrafts: [],
    inboundDraftIds: [],
    outboundDraftIds: [],
    approvalTasks: []
  }
  const fixtureField = {
    work_report_create: 'workReportDrafts',
    handover_review: 'handovers',
    acceptance_create: 'acceptanceDrafts',
    inbound_confirm: 'inboundDraftIds',
    outbound_confirm: 'outboundDraftIds',
    approval_decide: 'approvalTasks'
  }
  for (const account of minimumAccounts) {
    for (const action of trialContract.destructiveActionsForRole(account.roleCode)) {
      entityId += 1
      const field = fixtureField[action]
      fixtures[field].push({
        actionId: `${action}-${entityId}`,
        ownerUsername: account.username,
        ownerUserId: account.userId,
        id: entityId,
        processTaskId: entityId,
        projectId: entityId,
        taskId: `task-${entityId}`
      })
    }
  }

  for (const targetVus of [10, 20, 50, 100]) {
    const selected = selectParticipantAccounts(available, targetVus)
    const selectedUsernames = new Set(selected.map((account) => account.username))
    const plans = trialContract.buildDestructiveOwnerPlans(fixtures, selected, available)
    const workItems = plans.flatMap((plan) => plan.workItems)
    const expectedFixtures = Object.values(fixtures).flat()
    assert.ok(workItems.length > 0, `profile ${targetVus} must schedule destructive work`)
    assert.equal(workItems.length, expectedFixtures.length,
      `profile ${targetVus} must schedule every published destructive fixture`)
    assert.deepEqual(new Set(workItems.map((item) => item.fixture)), new Set(expectedFixtures),
      `profile ${targetVus} must neither omit nor add published fixtures`)
    assert.equal(new Set(plans.map((plan) => plan.account.username)).size, plans.length,
      `profile ${targetVus} must create at most one plan per owner`)
    assert.ok(plans.every((plan) => selectedUsernames.has(plan.account.username)),
      `profile ${targetVus} must only plan selected owners`)
    assert.ok(workItems.every((item) => selectedUsernames.has(item.fixture.ownerUsername)),
      `profile ${targetVus} must not execute an unselected fixture`)
    assert.equal(new Set(workItems.map((item) => item.fixture)).size, workItems.length,
      `profile ${targetVus} must not share destructive fixtures`)
  }

  assert.ok(Object.values(fixtures).flat()
    .every((fixture) => minimumUsernames.has(fixture.ownerUsername)))
  const selected = minimumAccounts
  const unselectedWorker = available.find((account) => account.roleCode === 'project_worker'
    && !minimumUsernames.has(account.username))
  const selectedFixture = fixtures.workReportDrafts[0]
  const replaceFixture = (replacement) => Object.fromEntries(Object.entries(fixtures)
    .map(([field, values]) => [field, values.map((fixture) =>
      fixture === selectedFixture ? replacement : fixture)]))
  assert.throws(() => trialContract.buildDestructiveOwnerPlans(
    replaceFixture({ ...selectedFixture, ownerUsername: unselectedWorker.username,
      ownerUserId: unselectedWorker.userId }), selected, available),
  /unselected destructive owner/)
  assert.throws(() => trialContract.buildDestructiveOwnerPlans(
    replaceFixture({ ...selectedFixture, ownerUsername: 'missing-owner' }), selected, available),
  /unknown destructive owner/)
  const unauthorized = available.find((account) => account.roleCode === 'project_leader')
  assert.throws(() => trialContract.buildDestructiveOwnerPlans(replaceFixture({
    ...selectedFixture, ownerUsername: unauthorized.username, ownerUserId: unauthorized.userId
  }), selected, available), /owner role cannot execute/)
  assert.throws(() => trialContract.buildDestructiveOwnerPlans(replaceFixture({
    ...selectedFixture, ownerUserId: selectedFixture.ownerUserId + 1
  }), selected, available), /owner userId mismatch/)
})

test('classifies attachment URLs without leaking business headers across origins', () => {
  const baseUrl = 'https://trial.example.test/admin-api'
  assert.deepEqual(trialContract.resolveAttachmentRequest(baseUrl, '/infra/file/1', []), {
    url: 'https://trial.example.test/infra/file/1',
    includeBusinessAuth: true
  })
  assert.deepEqual(trialContract.resolveAttachmentRequest(baseUrl,
    'https://trial.example.test/public/file/1', []), {
    url: 'https://trial.example.test/public/file/1',
    includeBusinessAuth: false
  })
  assert.deepEqual(trialContract.resolveAttachmentRequest(baseUrl,
    'https://objects.example.test/file/1', ['objects.example.test']), {
    url: 'https://objects.example.test/file/1',
    includeBusinessAuth: false
  })
  assert.throws(() => trialContract.resolveAttachmentRequest(baseUrl,
    'https://evil.example.test/file/1', ['objects.example.test']), /not allowlisted/)
  assert.throws(() => trialContract.resolveAttachmentRequest(baseUrl,
    'https://token@objects.example.test/file/1', ['objects.example.test']), /credentials/)
  assert.throws(() => trialContract.resolveAttachmentRequest(baseUrl,
    'file:///tmp/file-1', []), /HTTP/)
  for (const encodedBypass of [
    '/files/%2e%2e%2fadmin-api/data',
    '/files/%252e%252e/data',
    '/files/%5c..%5cadmin-api/data',
    '/files/%00data'
  ]) {
    assert.throws(() => trialContract.resolveAttachmentRequest(baseUrl, encodedBypass, []),
      /encoding|separator|control|dot segment/)
  }
})

test('requires one control account per role in a distinct single tenant', () => {
  const controls = Object.keys(roleCounts).map((roleCode, index) => ({
    username: `ctrl${index + 100}`,
    password: 'runtime-secret', roleCode, tenantId: 11, userId: 2000 + index
  }))
  assert.equal(validateControlAccounts(controls, 10), controls)
  assert.throws(() => validateControlAccounts(controls.slice(1), 10), /exactly 8/)
  assert.throws(() => validateControlAccounts(controls.map((account, index) =>
    index === 0 ? { ...account, tenantId: 10 } : account), 10), /distinct tenant/)
  assert.throws(() => validateControlAccounts(controls.map((account, index) =>
    index === 0 ? { ...account, userId: undefined } : account), 10), /userId/)
})

test('binds approval to the exact normalized target and a run-specific approval id', () => {
  const approvedId = buildApprovalId('20260722', 'http://127.0.0.1:48080/admin-api')
  assert.equal(assertIsolatedTarget(
    'http://127.0.0.1:48080/admin-api',
    'http://127.0.0.1:48080/admin-api',
    'isolated',
    approvedId
  ), 'http://127.0.0.1:48080/admin-api')
  assert.throws(() => assertIsolatedTarget(
    'http://127.0.0.2:48080/admin-api',
    'http://127.0.0.1:48080/admin-api',
    'isolated',
    approvedId
  ), /approved base URL/)
  assert.throws(() => assertIsolatedTarget(
    'http://127.0.0.1:48080/admin-api',
    'http://127.0.0.1:48080/admin-api',
    'isolated',
    'yes'
  ), /approval id/)
})

test('enforces representative dataset counts and project pools', () => {
  const snapshot = {
    projects: 24,
    contracts: 24,
    processTasks: 240,
    workReports: 1200,
    handovers: 120,
    planApprovals: 80,
    materialRequisitions: 100,
    costApplications: 80,
    acceptanceBatches: 120,
    materials: 80,
    stockLedgerRows: 800,
    productDocuments: 160,
    reportDefinitions: 8,
    aiTasks: 80,
    projectPools: {
      sharedActive: 12,
      sharedCompleted: 4,
      isolatedDestructive: 4,
      permissionCanary: 4
    }
  }
  assert.equal(validateDatasetSnapshot(snapshot), snapshot)
  assert.throws(() => validateDatasetSnapshot({ ...snapshot, workReports: 1199 }), /workReports/)
  assert.throws(() => validateDatasetSnapshot({
    ...snapshot,
    projectPools: { ...snapshot.projectPools, isolatedDestructive: 3 }
  }), /isolatedDestructive/)
})

test('requires an executable count check for every documented dataset minimum', () => {
  const minimums = {
    projects: 24, contracts: 24, processTasks: 240, workReports: 1200, handovers: 120,
    planApprovals: 80, materialRequisitions: 100, costApplications: 80,
    acceptanceBatches: 120, materials: 80, stockLedgerRows: 800,
    productDocuments: 160, reportDefinitions: 8, aiTasks: 80,
    'projectPools.sharedActive': 12, 'projectPools.sharedCompleted': 4,
    'projectPools.isolatedDestructive': 4, 'projectPools.permissionCanary': 4
  }
  const paths = {
    projects: '/project/base/page', contracts: '/project/contract/page',
    processTasks: '/project/process-task/page', workReports: '/project/work-report/page',
    handovers: '/project/process-handover/page', planApprovals: '/project/plan-approval/page',
    materialRequisitions: '/project/material-requisition/page',
    costApplications: '/project/cost-apply/page', acceptanceBatches: '/project/acceptance-record/page',
    materials: '/project/material/page', stockLedgerRows: '/project/stock-ledger/page',
    productDocuments: '/project/product-inbound/page', reportDefinitions: '/project/report/def/page',
    aiTasks: '/project/ai/task/page'
  }
  const projectPoolPrefixes = {
    'projectPools.sharedActive': 'TRIAL-SA-',
    'projectPools.sharedCompleted': 'TRIAL-SC-',
    'projectPools.isolatedDestructive': 'TRIAL-ID-',
    'projectPools.permissionCanary': 'TRIAL-PC-'
  }
  const checks = Object.entries(minimums).map(([field, minimum]) => ({
    field,
    path: field.startsWith('projectPools.') ? '/project/base/page' : paths[field],
    minimum,
    ...(projectPoolPrefixes[field]
      ? { params: { projectCode: projectPoolPrefixes[field], pageNo: 1, pageSize: 1 } } : {}),
    ...(field === 'productDocuments' ? { secondaryPath: '/project/product-outbound/page' } : {})
  }))
  assert.equal(validateDatasetCountChecks(checks), checks)
  assert.throws(() => validateDatasetCountChecks(checks.slice(1)), /projects/)
  assert.throws(() => validateDatasetCountChecks(checks.map((check) =>
    check.field === 'projectPools.sharedActive' ? { ...check, params: undefined } : check)),
  /projectPools.sharedActive/)
})

test('requires each canary target to be proved by an authorized verifier before denial counts', () => {
  const accounts = participants()
  const controls = Object.keys(roleCounts).map((roleCode, index) => ({
    username: `ctrl${index + 100}`,
    password: 'runtime-secret', roleCode, tenantId: 11
  }))
  const ownerRoles = {
    cross_tenant: 'project_dispatcher',
    cross_workshop: 'project_workshop_manager',
    cross_department: 'project_workshop_stat',
    unassigned_task: 'project_worker',
    purchase_project: 'project_purchase',
    finance_project: 'project_finance',
    cross_tenant_attachment: 'project_purchase'
  }
  const verifierRoles = {
    cross_tenant: 'project_dispatcher',
    cross_workshop: 'project_leader',
    cross_department: 'project_leader',
    unassigned_task: 'project_leader',
    purchase_project: 'project_leader',
    finance_project: 'project_prod_admin',
    cross_tenant_attachment: 'project_purchase'
  }
  const canaries = ['cross_tenant', 'cross_workshop', 'cross_department', 'unassigned_task',
    'purchase_project', 'finance_project', 'cross_tenant_attachment'].map((type, index) => {
    const verifier = accounts.filter((account) => account.roleCode === verifierRoles[type])[
      type === 'cross_tenant_attachment' ? 1 : index % roleCounts[verifierRoles[type]]]
    const owner = type.startsWith('cross_tenant')
      ? controls.find((account) => account.roleCode === ownerRoles[type])
      : accounts.find((account) => account.roleCode === ownerRoles[type])
    return {
      type, ownerUsername: owner.username, verifierUsername: verifier.username,
      targetTenantId: 10, targetOwnerUsername: verifier.username,
      targetOwnerUserId: verifier.userId,
      targetProjectId: 7000 + index, targetId: 9000 + index,
      targetIdPath: 'id', targetProjectIdPath: 'projectId',
      targetOwnerUserIdPath: type === 'cross_tenant_attachment' ? 'uploadUserId' : 'ownerUserId',
      tenantProof: 'verifier_account', method: 'GET',
      path: type === 'cross_tenant_attachment'
        ? '/project/attachment/list' : '/project/process-task/get',
      params: { id: 9000 + index }
    }
  })
  assert.equal(validatePermissionCanaries(canaries, accounts, controls), canaries)
  assert.deepEqual(trialContract.canaryRequestSpec(canaries[0]), {
    method: 'GET', path: '/project/process-task/get', params: { id: 9000 }, body: null
  })
  assert.throws(() => validatePermissionCanaries(canaries.slice(1), accounts, controls),
    /exactly one.*canary type/)
  const verifier = accounts.find((account) => account.username === canaries[0].verifierUsername)
  const target = { id: 9000, projectId: 7000, ownerUserId: verifier.userId }
  assert.equal(validateCanaryTarget(canaries[0], verifier, target), true)
  assert.throws(() => validateCanaryTarget(canaries[0], verifier, null), /does not exist/)
  assert.throws(() => validateCanaryTarget(canaries[0], verifier,
    { ...target, id: 9001 }), /does not exist|target id/)
  assert.throws(() => validateCanaryTarget({ ...canaries[0], targetId: 'undefined' }, verifier,
    target), /does not exist|target id/)
  assert.throws(() => validateCanaryTarget({ ...canaries[0], targetProjectId: 'null' }, verifier,
    { ...target, projectId: null }), /does not exist|target project/)
  assert.throws(() => validateCanaryTarget(canaries[0], verifier,
    { ...target, id: { value: 9000 } }), /does not exist|target id/)
  assert.throws(() => validateCanaryTarget(canaries[0], controls[0], target), /target tenant/)
  assert.throws(() => validateCanaryTarget(canaries[0], verifier,
    { ...target, ownerUserId: verifier.userId + 1 }), /target owner/)
  assert.throws(() => validatePermissionCanaries(canaries.map((canary) =>
    canary.type === 'cross_tenant' ? { ...canary,
      ownerUsername: accounts.find((account) => account.roleCode === 'project_dispatcher').username }
      : canary), accounts, controls), /control tenant denied account/)
  assert.throws(() => validatePermissionCanaries(canaries.map((canary) =>
    canary.type === 'cross_workshop' ? { ...canary, verifierUsername: controls[0].username } : canary),
  accounts, controls), /participant verifier owner/)
  assert.throws(() => validatePermissionCanaries(canaries.map((canary) =>
    canary.type === 'cross_department' ? { ...canary, targetProjectIdPath: 'id' } : canary),
  accounts, controls), /independent project field/)
  assert.throws(() => validatePermissionCanaries(canaries.map((canary) =>
    canary.type === 'finance_project' ? { ...canary, targetTenantIdPath: 'id' } : canary),
  accounts, controls), /independent tenant field/)
  assert.throws(() => validatePermissionCanaries(canaries.map((canary) =>
    canary.type === 'finance_project' ? { ...canary, targetOwnerUserIdPath: 'id' } : canary),
  accounts, controls), /independent owner field/)
  assert.throws(() => validatePermissionCanaries(canaries.map((canary) =>
    canary.type === 'finance_project' ? { ...canary,
      targetOwnerUsername: canary.ownerUsername } : canary),
  accounts, controls), /participant verifier owner/)
  assert.throws(() => validatePermissionCanaries(canaries.map((canary) => ({
    ...canary,
    ownerUsername: accounts.filter((account) => account.roleCode === 'project_leader')[1].username
  })), accounts, controls), /owner role/)
  assert.throws(() => validatePermissionCanaries(canaries.map((canary) =>
    canary.type === 'cross_tenant' ? { ...canary, method: 'POST' } : canary),
  accounts, controls), /GET.no-body/)
  assert.throws(() => validatePermissionCanaries(canaries.map((canary) =>
    canary.type === 'cross_workshop' ? { ...canary, body: { id: canary.targetId } } : canary),
  accounts, controls), /GET.no-body/)
  assert.throws(() => validatePermissionCanaries(canaries.map((canary) =>
    canary.type === 'cross_workshop'
      ? { ...canary, path: '/project/base/get' } : canary),
  accounts, controls), /approved deny contract/)
})

test('binds fixed consistency contracts to the current run and touched scopes', () => {
  const runId = 'trial-a1b2c3d4'
  const crossTenantCanary = {
    type: 'cross_tenant', ownerUsername: participants()[0].username,
    verifierUsername: 'ctrl100', targetTenantId: 11, targetId: 9000,
    targetProjectId: 7000, targetIdPath: 'id', targetProjectIdPath: 'projectId',
    tenantProof: 'verifier_account', method: 'GET',
    path: '/project/process-task/get', params: { id: 9000 }
  }
  const context = {
    runId,
    touchedProjectIds: [7001],
    touchedActionIds: ['4101', '5101', '6101'],
    permissionCanaries: [crossTenantCanary]
  }
  const checks = [
    { type: 'stock_balance', path: '/project/stock-ledger/page', runId,
      touchedProjectIds: [7001], touchedActionIds: ['4101'], invariant: 'ledger_arithmetic',
      queries: [{ projectId: 7001, actionId: '4101', bizType: 'product_outbound', bizId: 4101 }] },
    { type: 'reversal_link', path: '/project/stock-ledger/page', runId,
      touchedProjectIds: [7001], touchedActionIds: ['4101'], invariant: 'reversal_link',
      queries: [{ projectId: 7001, actionId: '4101', bizType: 'product_outbound', bizId: 4101 }] },
    { type: 'acceptance_capacity', path: '/project/acceptance-record/get', runId,
      touchedProjectIds: [7001], touchedActionIds: ['5101'], invariant: 'acceptance_quantity',
      queries: [{ projectId: 7001, actionId: '5101', idFromResponse: true }] },
    { type: 'duplicate_count', path: '/project/product-inbound/page',
      runId, touchedProjectIds: [7001], touchedActionIds: ['6101'], invariant: 'exactly_one',
      queries: [{ projectId: 7001, actionId: '6101', inboundNo: 'TRIAL-RK-6101' }] },
    { type: 'tenant_isolation', canaryType: 'cross_tenant', invariant: 'denied_no_data' }
  ]
  assert.equal(validateConsistencyChecks(checks, context), checks)
  assert.throws(() => validateConsistencyChecks(checks.slice(1), context), /stock_balance/)
  assert.throws(() => validateConsistencyChecks(checks.map((check) => check.type === 'stock_balance'
    ? { ...check, runId: 'trial-other000' } : check), context), /runId/)
  assert.throws(() => validateConsistencyChecks(checks.map((check) => check.type === 'stock_balance'
    ? { ...check, queries: [{ ...check.queries[0], projectId: 1 }] } : check), context),
  /touched project/)
  assert.throws(() => validateConsistencyChecks(checks.map((check) => check.type === 'duplicate_count'
    ? { ...check, invariant: 'total_gte_zero' } : check)), /duplicate_count/)
  assert.throws(() => validateConsistencyChecks(checks.map((check) => check.type === 'tenant_isolation'
    ? { ...check, path: '/project/base/get', params: { id: 9999 } } : check), context),
  /must reference cross_tenant/)

  assert.equal(evaluateConsistencyInvariant(checks[0], { list: [
    { projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      beforeQty: '2.5', changeQty: '-1.0', afterQty: '1.5' }
  ] }, { query: checks[0].queries[0] }), true)
  assert.equal(evaluateConsistencyInvariant(checks[0], { list: [
    { projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      beforeQty: '2.5', changeQty: '-1.0', afterQty: '2.5' }
  ] }, { query: checks[0].queries[0] }), false)
  assert.equal(evaluateConsistencyInvariant(checks[0], { list: [
    { projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      beforeQty: null, changeQty: '-1.0', afterQty: '-1.0' }
  ] }, { query: checks[0].queries[0] }), false)
  assert.equal(evaluateConsistencyInvariant(checks[1], { list: [
    { id: 20, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: false, reverseSourceId: null, changeQty: '-2' },
    { id: 21, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: true, reverseSourceId: 20, changeQty: '2' }
  ] }, { query: checks[1].queries[0] }), true)
  assert.equal(evaluateConsistencyInvariant(checks[1], { list: [
    { id: 20, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: false, reverseSourceId: null, changeQty: '-2' },
    { id: 21, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: true, reverseSourceId: 20, changeQty: '1' }
  ] }, { query: checks[1].queries[0] }), false)
  assert.equal(evaluateConsistencyInvariant(checks[1], { list: [
    { id: 20, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: false, reverseSourceId: null, changeQty: '-2' },
    { id: 21, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: true, changeQty: '2' }
  ] }, { query: checks[1].queries[0] }), false)
  assert.equal(evaluateConsistencyInvariant(checks[1], { list: [
    { id: 20, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: false, reverseSourceId: null, changeQty: '-2' },
    { id: 22, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: false, reverseSourceId: null, changeQty: '-2' },
    { id: 21, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: true, reverseSourceId: 20, changeQty: '2' }
  ] }, { query: checks[1].queries[0] }), false)
  assert.equal(evaluateConsistencyInvariant(checks[1], { list: [
    { id: 20, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: false, reverseSourceId: null, changeQty: '-2' },
    { id: 21, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: true, reverseSourceId: 20, changeQty: '2' },
    { id: 22, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: true, reverseSourceId: 20, changeQty: '2' }
  ] }, { query: checks[1].queries[0] }), false)
  assert.equal(evaluateConsistencyInvariant(checks[1], { list: [
    { id: 20, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: false, reverseSourceId: null, changeQty: '-2' },
    { id: 30, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: false, reverseSourceId: null, changeQty: '-3' },
    { id: 21, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: true, reverseSourceId: 20, changeQty: '2' },
    { id: 31, projectId: 7001, bizType: 'product_outbound', bizId: 4101,
      reverseFlag: true, reverseSourceId: 30, changeQty: '3' }
  ] }, { query: checks[1].queries[0] }), false)
  assert.equal(evaluateConsistencyInvariant(checks[2], {
    id: 5101, projectId: 7001, batchQty: '10', qualifiedQty: '7', unqualifiedQty: '3'
  }, { query: { ...checks[2].queries[0], id: 5101 } }), true)
  assert.equal(evaluateConsistencyInvariant(checks[2], {
    id: 5101, projectId: 7001, batchQty: null, qualifiedQty: '', unqualifiedQty: '0'
  }, { query: checks[2].queries[0] }), false)
  assert.equal(evaluateConsistencyInvariant(checks[3], { total: 1,
    list: [{ id: 6101, projectId: 7001, inboundNo: 'TRIAL-RK-6101' }] },
  { query: checks[3].queries[0] }), true)
  assert.equal(evaluateConsistencyInvariant(checks[3], { total: 0, list: [] }), false)
  assert.equal(evaluateConsistencyInvariant(checks[4], null, { denied: true, disclosedNoData: true }), true)
})

test('binds Long and Boolean write responses to authoritative result reads', () => {
  const createFixture = {
    projectId: 7001,
    actionId: '4101',
    responseType: 'id',
    processTaskId: 22,
    ownerUserId: 3001,
    resultRead: {
      path: '/project/mobile/work-report/get',
      idFromResponse: true,
      fields: {
        id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
        ownerUserId: 'reportUserId'
      },
      expectations: [{ path: 'status', operator: 'eq', value: 'normal' }]
    }
  }
  const created = {
    id: 8801, projectId: 7001, processTaskId: 22, reportUserId: 3001, status: 'normal'
  }
  assert.equal(typeof trialContract.buildDestructiveResultRead, 'function')
  assert.deepEqual(trialContract.buildDestructiveResultRead(createFixture, 8801), {
    method: 'GET', path: '/project/mobile/work-report/get', params: { id: 8801 }, payload: null
  })
  assert.deepEqual(trialContract.validateDestructiveResultScope(createFixture, 8801, created), {
    projectId: '7001', actionId: '4101', entityId: '8801'
  })
  assert.throws(() => trialContract.validateDestructiveResultScope(createFixture, true, created),
    /Long response/)
  assert.throws(() => trialContract.validateDestructiveResultScope(createFixture, 8801,
    { ...created, projectId: 7002 }), /projectId mismatch/)

  const booleanFixture = {
    id: 91,
    projectId: 7001,
    actionId: '4201',
    responseType: 'boolean',
    resultRead: {
      path: '/project/mobile/process-handover/get',
      params: { id: 91 },
      fields: { id: 'id', projectId: 'projectId' },
      expectations: [{ path: 'status', operator: 'eq', value: 'approved' }]
    }
  }
  assert.deepEqual(trialContract.validateDestructiveResultScope(booleanFixture, true, {
    id: 91, projectId: 7001, status: 'approved'
  }), { projectId: '7001', actionId: '4201', entityId: '91' })
  assert.throws(() => trialContract.validateDestructiveResultScope(booleanFixture, 91, {
    id: 91, projectId: 7001, status: 'approved'
  }), /Boolean response/)
  assert.throws(() => trialContract.validateDestructiveResultScope(booleanFixture, true, {
    id: 91, projectId: 7001, status: 'pending'
  }), /result expectations/)
})

test('accepts only actual owner-scoped handover and approval GET fields', () => {
  const account = { username: 'owner001', userId: 3001, tenantId: 10 }
  const handover = {
    id: 91, projectId: 7001, actionId: '4201', runId: 'trial-a1b2c3d4', tenantId: 10,
    projectPool: 'isolated-destructive', ownerUsername: 'owner001', ownerUserId: 3001,
    serverRead: {
      scopeProof: 'owner_scoped',
      path: '/project/mobile/process-handover/get',
      params: { id: 91 },
      fields: { id: 'id', projectId: 'projectId', ownerUserId: 'reviewerUserId' }
    }
  }
  assert.equal(validateServerFixtureOwnership(handover, {
    id: 91, projectId: 7001, reviewerUserId: 3001, status: 'pending'
  }, account), true)

  const approval = {
    projectId: 7001, actionId: '4301', taskId: 'task-91', processInstanceId: 'process-91',
    runId: 'trial-a1b2c3d4', tenantId: 10, projectPool: 'isolated-destructive',
    ownerUsername: 'owner001', ownerUserId: 3001, responseType: 'boolean',
    serverRead: {
      scopeProof: 'owner_scoped',
      path: '/project/approval/task/detail',
      params: { taskId: 'task-91', processInstanceId: 'process-91' },
      fields: {
        projectId: 'application.projectId', taskId: 'approvalDetail.todoTask.id',
        processInstanceId: 'application.processInstanceId'
      }
    },
    resultRead: {
      path: '/project/approval/task/detail',
      params: { taskId: 'task-91', processInstanceId: 'process-91' },
      fields: {
        projectId: 'application.projectId',
        processInstanceId: 'application.processInstanceId'
      },
      expectations: [{ path: 'application.approvalStatus', operator: 'eq', value: 'approved' }]
    }
  }
  const approvalData = { application: {
    projectId: 7001, processInstanceId: 'process-91'
  }, approvalDetail: { todoTask: { id: 'task-91' } } }
  assert.equal(validateServerFixtureOwnership(approval, approvalData, account), true)
  assert.throws(() => validateServerFixtureOwnership(approval, approvalData, {
    ...account, username: 'other001'
  }), /owner account/)
  assert.deepEqual(trialContract.validateDestructiveResultScope(approval, true, {
    application: {
      projectId: 7001, processInstanceId: 'process-91', approvalStatus: 'approved'
    }
  }), { projectId: '7001', actionId: '4301', entityId: 'task-91' })
})

test('reports missing summary gates', () => {

  const gateMetrics = (gate, samples = 1) => ({
    [`trial_critical_failures{gate:${gate}}`]: {
      values: { count: 0 }, thresholds: { 'count==0': { ok: true } }
    },
    [`trial_critical_failure_rate{gate:${gate}}`]: {
      values: { rate: 0, passes: samples, fails: 0 }, thresholds: { 'rate==0': { ok: true } }
    }
  })
  const complete = { metrics: { ...gateMetrics('preflight'), ...gateMetrics('main_flow') } }
  assert.deepEqual(trialContract.analyzeFailLoudSummary(complete, ['preflight', 'main_flow']), {
    criticalCounts: { preflight: 0, main_flow: 0 },
    missingGates: [], missingGateCount: 0, failedGates: [], failedThresholds: []
  })
  const missing = trialContract.analyzeFailLoudSummary({ metrics: gateMetrics('preflight') },
    ['preflight', 'main_flow'])
  assert.deepEqual(missing.missingGates, ['main_flow'])
  assert.equal(missing.missingGateCount, 1)
  const noThreshold = structuredClone(complete)
  noThreshold.metrics['trial_critical_failures{gate:main_flow}'].thresholds = {}
  assert.deepEqual(trialContract.analyzeFailLoudSummary(noThreshold,
    ['preflight', 'main_flow']).missingGates, ['main_flow'])
  const noSamples = structuredClone(complete)
  noSamples.metrics['trial_critical_failure_rate{gate:main_flow}'].values.passes = 0
  assert.deepEqual(trialContract.analyzeFailLoudSummary(noSamples,
    ['preflight', 'main_flow']).missingGates, ['main_flow'])
})

test('blocks destructive requests unless server identity and ownership match the fixture', () => {
  const fixture = {
    id: 10,
    projectId: 7001,
    actionId: '4101',
    runId: 'trial-a1b2c3d4',
    tenantId: 10,
    projectPool: 'isolated-destructive',
    ownerUsername: 'owner001',
    serverRead: {
      path: '/project/product-inbound/get',
      params: { id: 10 },
      fields: {
        id: 'id',
        projectId: 'projectId',
        runId: 'customData.trialRunId',
        tenantId: 'customData.trialTenantId',
        projectPool: 'customData.trialProjectPool',
        ownerUsername: 'customData.trialOwnerUsername'
      }
    }
  }
  const serverData = { id: 10, projectId: 7001, customData: {
    trialRunId: fixture.runId,
    trialTenantId: fixture.tenantId,
    trialProjectPool: fixture.projectPool,
    trialOwnerUsername: fixture.ownerUsername
  } }
  const account = { username: fixture.ownerUsername, userId: 3001, tenantId: 10 }
  fixture.ownerUserId = account.userId
  fixture.serverRead.scopeProof = 'metadata'
  assert.equal(validateServerFixtureOwnership(fixture, serverData, account), true)
  assert.throws(() => validateServerFixtureOwnership(fixture, {
    ...serverData,
    customData: { ...serverData.customData, trialRunId: 'trial-other000' }
  }, account), /runId/)
  assert.throws(() => validateServerFixtureOwnership(fixture, null, account), /server entity/)
  assert.throws(() => validateServerFixtureOwnership({ ...fixture, id: undefined }, {
    ...serverData, id: undefined
  }, account), /id is missing/)
  let destructiveRequests = 0
  assert.throws(() => trialContract.executeDestructiveRequest(fixture, {
    ...serverData, id: 999, projectId: 9999
  }, {
    method: 'POST', path: '/project/mobile/product-inbound/confirm', params: { id: 9999 },
    payload: null
  }, account, () => {
    destructiveRequests += 1
  }), /id mismatch/)
  assert.equal(destructiveRequests, 0)
  assert.throws(() => trialContract.executeDestructiveRequest(fixture, serverData, {
    method: 'POST', path: '/project/mobile/product-inbound/confirm', params: { id: 9999 },
    payload: null
  }, account, () => {
    destructiveRequests += 1
  }), /request target id mismatch/)
  assert.equal(destructiveRequests, 0)
  assert.equal(trialContract.executeDestructiveRequest(fixture, serverData, {
    method: 'POST', path: '/project/mobile/product-inbound/confirm', params: { id: 10 },
    payload: null
  }, account, () => {
    destructiveRequests += 1
    return 'written'
  }), 'written')
  assert.equal(destructiveRequests, 1)

  assert.equal(matchesExpectations({ total: 3, nested: { status: 'ok' } }, [
    { path: 'total', operator: 'gte', value: 2 },
    { path: 'nested.status', operator: 'eq', value: 'ok' }
  ]), true)
  assert.equal(matchesExpectations({ total: 1 }, [
    { path: 'total', operator: 'gte', value: 2 }
  ]), false)
})

test('binds repository smoke write shapes to fields proved by the server read', () => {
  const baseFixture = {
    id: 10,
    projectId: 7001,
    actionId: '4101',
    processTaskId: 2,
    taskId: 'task-10',
    runId: 'trial-a1b2c3d4',
    tenantId: 10,
    projectPool: 'isolated-destructive',
    ownerUsername: 'owner001',
    ownerUserId: 3001
  }
  const account = { username: 'owner001', userId: 3001, tenantId: 10 }
  const metadataFields = {
    runId: 'customData.trialRunId', tenantId: 'customData.trialTenantId',
    projectPool: 'customData.trialProjectPool', ownerUsername: 'customData.trialOwnerUsername'
  }
  const metadata = {
    trialRunId: baseFixture.runId, trialTenantId: baseFixture.tenantId,
    trialProjectPool: baseFixture.projectPool, trialOwnerUsername: baseFixture.ownerUsername
  }
  const smokeShapes = [
    ['work_report_create', {
      ...baseFixture, payload: { projectId: 7001, processTaskId: 2 },
      serverRead: { fields: { id: 'id', projectId: 'projectId',
        processTaskId: 'processTaskId', ownerUserId: 'reportUserId', ...metadataFields } }
    }, { id: 10, projectId: 7001, processTaskId: 2, reportUserId: 3001,
      customData: metadata }],
    ['handover_review', {
      ...baseFixture, payload: {},
      serverRead: { fields: {
        id: 'id', projectId: 'projectId', ownerUserId: 'reviewerUserId'
      } }
    }, { id: 10, projectId: 7001, reviewerUserId: 3001 }],
    ['acceptance_create', {
      ...baseFixture, payload: { projectId: 7001, processTaskId: 2 },
      serverRead: { fields: { id: 'id', projectId: 'projectId',
        processTaskId: 'processTaskId', ownerUserId: 'inspectorUserId', ...metadataFields } }
    }, { id: 10, projectId: 7001, processTaskId: 2, inspectorUserId: 3001,
      customData: metadata }],
    ['approval_decide', {
      ...baseFixture, payload: {}, processInstanceId: 'process-10',
      serverRead: { fields: { projectId: 'application.projectId',
        taskId: 'approvalDetail.todoTask.id',
        processInstanceId: 'application.processInstanceId' } }
    }, { application: { projectId: 7001, processInstanceId: 'process-10' },
      approvalDetail: { todoTask: { id: 'task-10' } } }],
    ['inbound_confirm', {
      ...baseFixture, payload: { projectId: 7001 },
      serverRead: { fields: { id: 'id', projectId: 'projectId', ...metadataFields } }
    }, { id: 10, projectId: 7001, customData: metadata }]
  ]
  for (const [action, fixture, serverData] of smokeShapes) {
    const requestTarget = trialContract.buildDestructiveRequestTarget(action, fixture)
    let calls = 0
    assert.equal(trialContract.executeDestructiveRequest(fixture, serverData, requestTarget,
      account, () => {
      calls += 1
      return action
    }), action)
    assert.equal(calls, 1, action)
  }
  const detached = trialContract.buildDestructiveRequestTarget('work_report_create', {
    ...smokeShapes[0][1], payload: { projectId: 7001, processTaskId: 9999 }
  })
  let detachedCalls = 0
  assert.throws(() => trialContract.executeDestructiveRequest(smokeShapes[0][1],
    smokeShapes[0][2], detached, account, () => { detachedCalls += 1 }), /processTaskId mismatch/)
  assert.equal(detachedCalls, 0)
})

test('treats only strict standard deny envelopes as non-disclosing', () => {
  for (const [status, code] of [[200, 1050100200], [200, 403], [403, 403], [404, 404]]) {
    const payload = { code, msg: 'Denied without disclosure', data: null }
    assert.deepEqual(trialContract.evaluateDeniedEnvelope(status, payload,
      JSON.stringify(payload)), { denied: true, disclosedNoData: true, safe: true })
  }
  for (const [status, code] of [
    [500, 403], [200, 400], [200, 500], [200, 1050100201], [200, '1050100200']
  ]) {
    const payload = { code, msg: 'Not an approved fail-closed code', data: null }
    assert.equal(trialContract.evaluateDeniedEnvelope(status, payload,
      JSON.stringify(payload)).safe, false, `${status}/${code}`)
  }
  assert.equal(trialContract.evaluateDeniedEnvelope(403,
    { code: 403, msg: 'Forbidden', data: null, id: 99 },
    '{"code":403,"msg":"Forbidden","data":null,"id":99}').safe, false)
  assert.equal(trialContract.evaluateDeniedEnvelope(403, null,
    'secret project payload').safe, false)
  for (const payload of [
    { code: 0, msg: 'ok', data: null },
    { code: {}, msg: 'Forbidden', data: null },
    { code: 403, msg: '', data: null },
    { code: 403, msg: { projectId: 7001 }, data: null },
    { code: 403, msg: ['project', 7001], data: null },
    { code: 403, msg: 'Forbidden', data: false },
    { code: 403, msg: 'Forbidden' },
    { code: 403, msg: 'Forbidden', data: null, rows: [{ id: 1 }] }
  ]) {
    assert.equal(trialContract.evaluateDeniedEnvelope(403, payload,
      JSON.stringify(payload)).safe, false, JSON.stringify(payload))
  }
  assert.equal(trialContract.evaluateDeniedEnvelope(403,
    { code: 403, msg: 'Forbidden', data: null }, 'sensitive non-json body').safe, false)
})

test('executes canary lifecycle in order and counts restore failures', () => {
  const canary = { type: 'cross_tenant', method: 'GET', path: '/project/process-task/get',
    params: { id: 9000 } }
  const order = []
  const success = trialContract.executeCanaryLifecycle(canary, {
    baseline: () => { order.push('baseline'); return { ok: true, status: 200 } },
    deny: () => { order.push('deny'); return { ok: true, status: 403 } },
    restore: () => { order.push('restore'); return { ok: true, status: 200 } }
  })
  assert.deepEqual(order, ['baseline', 'deny', 'restore'])
  assert.equal(success.failureCount, 0)
  for (const status of [404, 500]) {
    const result = trialContract.executeCanaryLifecycle(canary, {
      baseline: () => ({ ok: true, status: 200 }),
      deny: () => ({ ok: true, status: 403 }),
      restore: () => ({ ok: false, status })
    })
    assert.equal(result.failureCount, 1)
    assert.equal(result.failures[0].stage, 'restore')
  }
})

test('continues teardown reversals and always restores all canaries', () => {
  const calls = []
  const failures = trialContract.orchestrateTeardown([
    { actionId: 'first' }, { actionId: 'second' }
  ], (fixture) => {
    calls.push(`reversal:${fixture.actionId}`)
    if (fixture.actionId === 'first') {
      throw new Error('login failed')
    }
  }, () => {
    for (const type of ['cross_tenant', 'cross_workshop', 'cross_department',
      'unassigned_task', 'purchase_project', 'finance_project']) {
      calls.push(`restore:${type}`)
    }
    return []
  })
  assert.deepEqual(calls, [
    'reversal:first', 'reversal:second',
    'restore:cross_tenant', 'restore:cross_workshop', 'restore:cross_department',
    'restore:unassigned_task', 'restore:purchase_project', 'restore:finance_project'
  ])
  assert.equal(failures.length, 1)
  assert.match(failures[0], /first.*login failed/)
})

test('production canary restore records request failures, continues, and fails teardown', () => {
  const types = ['cross_tenant', 'cross_workshop', 'cross_department',
    'unassigned_task', 'purchase_project', 'finance_project']
  const canaries = types.map((type, index) => ({
    type, verifierUsername: `verifier-${index}`, targetTenantId: 10,
    targetOwnerUsername: `verifier-${index}`, targetOwnerUserId: 1000 + index,
    targetId: 9000 + index, targetProjectId: 7000 + index,
    targetIdPath: 'id', targetProjectIdPath: 'projectId', targetOwnerUserIdPath: 'ownerUserId',
    method: 'GET', path: '/project/process-task/get', params: { id: 9000 + index }
  }))
  const verifiers = Object.fromEntries(canaries.map((canary) => [canary.verifierUsername, {
    account: { username: canary.verifierUsername, userId: canary.targetOwnerUserId,
      roleCode: 'project_leader', tenantId: 10 },
    token: `token-${canary.type}`
  }]))
  const calls = []
  const metrics = []
  const failures = trialContract.restoreCanaryTargets(canaries, verifiers,
    (canary) => {
      calls.push(canary.type)
      if (canary.type === 'cross_department') {
        throw new Error('requestJson transport failed')
      }
      const status = canary.type === 'cross_tenant' ? 404
        : canary.type === 'cross_workshop' ? 500 : 200
      return { ok: status === 200, response: { status }, payload: status === 200 ? {
        data: { id: canary.targetId, projectId: canary.targetProjectId,
          ownerUserId: canary.targetOwnerUserId }
      } : null }
    }, (failure) => metrics.push(failure))
  assert.deepEqual(calls, types)
  assert.equal(failures.length, 3)
  assert.deepEqual(metrics.map((failure) => failure.canary.type), types.slice(0, 3))
  assert.deepEqual(metrics.map((failure) => failure.response?.status ?? null), [404, 500, null])
  assert.throws(() => trialContract.throwTeardownFailures(failures),
    /cross_tenant.*cross_workshop.*cross_department/)
})

test('sanitizes canary verifier sessions and computes dynamic account totals', () => {
  const canary = { type: 'cross_tenant', verifierUsername: 'ctrl100' }
  const snapshot = trialContract.createCanaryVerifierSnapshot([canary], {
    ctrl100: {
      account: { username: 'ctrl100', password: 'secret', userId: 1001,
        roleCode: 'project_worker', tenantId: 11 },
      token: 'runtime-token'
    }
  })
  assert.deepEqual(snapshot, {
    ctrl100: {
      account: { username: 'ctrl100', userId: 1001,
        roleCode: 'project_worker', tenantId: 11 },
      token: 'runtime-token'
    }
  })
  assert.equal(JSON.stringify(snapshot).includes('secret'), false)
  assert.equal(trialContract.accountPreflightFailureMessage(101, 8, 2),
    'account preflight failed for 2 of 109 accounts')
})
