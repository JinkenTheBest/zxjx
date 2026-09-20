import assert from 'node:assert/strict'
import test from 'node:test'

import * as trialContract from '../lib/trial-contract.js'

import {
  ROLE_CODES,
  actionsForRole,
  assertDestructiveRunAllowed,
  assertIsolatedTarget,
  buildApprovalId,
  destructiveFixtureEntries,
  pickAccount,
  validateAccounts,
  validateDestructiveFixtures,
  validateFixtureManifest
} from '../lib/trial-contract.js'

function createAccounts() {
  const counts = {
    project_leader: 4,
    project_prod_admin: 8,
    project_dispatcher: 12,
    project_workshop_manager: 12,
    project_workshop_stat: 12,
    project_worker: 32,
    project_purchase: 10,
    project_finance: 10
  }
  let userId = 1000
  return Object.entries(counts).flatMap(([roleCode, count]) =>
    Array.from({ length: count }, (_, index) => ({
      username: `trial${roleCode.replaceAll('_', '')}${String(index + 1).padStart(3, '0')}`,
      password: 'runtime-secret',
      roleCode,
      tenantId: 10,
      userId: userId++
    }))
  )
}

test('validates and assigns exactly 100 unique participant accounts', () => {
  const accounts = createAccounts()

  assert.equal(validateAccounts(accounts), accounts)
  assert.equal(new Set(accounts.map((account) => account.roleCode)).size, ROLE_CODES.length)
  assert.equal(pickAccount(accounts, 1).username, accounts[0].username)
  assert.equal(pickAccount(accounts, 100).username, accounts[99].username)
  assert.throws(() => pickAccount(accounts, 101), /exceeds account count/)
})

test('rejects duplicate, unknown-role, incomplete and secretless accounts', () => {
  const accounts = createAccounts()
  assert.throws(() => validateAccounts(accounts.slice(0, 99)), /at least 100/)
  assert.throws(() => validateAccounts([...accounts.slice(0, 99), accounts[0]]), /duplicate username/)
  assert.throws(() => validateAccounts(accounts.map((account, index) =>
    index === 0 ? { ...account, roleCode: 'administrator' } : account)), /unsupported role/)
  assert.throws(() => validateAccounts(accounts.map((account, index) =>
    index === 0 ? { ...account, password: '' } : account)), /missing credentials/)
  assert.throws(() => validateAccounts(accounts.map((account, index) =>
    index === 0 ? { ...account, username: 'trial_worker_001' } : account)), /invalid username/)
  assert.throws(() => validateAccounts(accounts.map((account, index) =>
    index === 0 ? { ...account, tenantId: 11 } : account)), /share one tenant/)
  assert.throws(() => validateAccounts(accounts.map((account, index) =>
    index === 0 ? { ...account, userId: undefined } : account)), /userId/)
})

test('routes every confirmed role to at least one main and read action', () => {
  for (const roleCode of ROLE_CODES) {
    const actions = actionsForRole(roleCode)
    assert.ok(actions.main.length > 0, `${roleCode} main actions`)
    assert.ok(actions.read.length > 0, `${roleCode} read actions`)
  }
  assert.throws(() => actionsForRole('administrator'), /unsupported role/)
})

test('keeps bounded knowledge reads outside continuous role traffic', () => {
  for (const roleCode of ROLE_CODES) {
    assert.equal(actionsForRole(roleCode).main.includes('knowledge_read'), false)
    assert.equal(actionsForRole(roleCode).read.includes('knowledge_read'), false)
  }
})

test('routes worker process and report reads only through mobile owner endpoints', () => {
  const worker = actionsForRole('project_worker').read

  assert.deepEqual(worker, [
    'my_process_list', 'my_process_detail', 'my_work_report_list', 'daily_report_list'
  ])
  assert.equal(worker.includes('process_list'), false)
  assert.equal(worker.includes('process_detail'), false)
  assert.equal(worker.includes('work_report_list'), false)
})

test('workshop statistics traffic excludes acceptance APIs absent from its seed role', () => {
  const workshopStat = actionsForRole('project_workshop_stat')

  assert.equal(workshopStat.main.includes('acceptance_create'), false)
  assert.equal(workshopStat.read.includes('acceptance_list'), false)
})

test('separates continuous read actions from one-shot destructive owner plans', () => {
  assert.equal(typeof trialContract.readOnlyMainActionsForRole, 'function')
  assert.equal(typeof trialContract.destructiveActionsForRole, 'function')
  assert.equal(typeof trialContract.buildDestructiveOwnerPlans, 'function')

  const destructiveActions = new Set([
    'work_report_create', 'handover_review', 'acceptance_create',
    'inbound_confirm', 'outbound_confirm', 'approval_decide'
  ])
  for (const roleCode of ROLE_CODES) {
    const reads = trialContract.readOnlyMainActionsForRole(roleCode)
    assert.ok(reads.length > 0, `${roleCode} requires a continuous read action`)
    assert.equal(reads.some((action) => destructiveActions.has(action)), false)
  }
  assert.deepEqual(trialContract.readOnlyMainActionsForRole('project_dispatcher'), ['project_list'])
  assert.deepEqual(trialContract.readOnlyMainActionsForRole('project_workshop_manager'),
    ['process_list'])
  assert.deepEqual(trialContract.destructiveActionsForRole('project_dispatcher'),
    ['handover_review', 'inbound_confirm', 'outbound_confirm'])

  const dispatcher = { username: 'disp001', roleCode: 'project_dispatcher' }
  const worker = { username: 'work001', roleCode: 'project_worker' }
  const fixtures = {
    workReportDrafts: [{ actionId: 'w1', ownerUsername: worker.username }],
    handovers: [{ actionId: 'h1', ownerUsername: dispatcher.username }],
    acceptanceDrafts: [],
    inboundDraftIds: [{ actionId: 'i1', ownerUsername: dispatcher.username }],
    outboundDraftIds: [{ actionId: 'o1', ownerUsername: dispatcher.username }],
    approvalTasks: []
  }
  const plans = trialContract.buildDestructiveOwnerPlans(fixtures, [dispatcher, worker])
  assert.deepEqual(plans.map((plan) => ({
    ownerUsername: plan.account.username,
    workItems: plan.workItems.map(({ action, field, fixture }) =>
      `${action}:${field}:${fixture.actionId}`)
  })), [{
    ownerUsername: 'disp001',
    workItems: [
      'handover_review:handovers:h1',
      'inbound_confirm:inboundDraftIds:i1',
      'outbound_confirm:outboundDraftIds:o1'
    ]
  }, {
    ownerUsername: 'work001',
    workItems: ['work_report_create:workReportDrafts:w1']
  }])
  assert.equal(new Set(plans.flatMap((plan) => plan.workItems.map((item) => item.fixture))).size,
    plans.flatMap((plan) => plan.workItems).length)
  assert.throws(() => trialContract.buildDestructiveOwnerPlans({
    ...fixtures,
    handovers: [fixtures.handovers[0], { ...fixtures.handovers[0] }]
  }, [dispatcher, worker]), /duplicate destructive fixture/)
})

test('requires an explicitly approved isolated non-production target', () => {
  const baseUrl = 'http://localhost:48080/admin-api'
  const approvalId = buildApprovalId('20260722', baseUrl)
  assert.equal(assertIsolatedTarget(baseUrl, baseUrl, 'isolated',
    approvalId), baseUrl)
  assert.throws(() => assertIsolatedTarget('https://erp-prod.example.com/admin-api',
    'https://erp-prod.example.com/admin-api', 'isolated',
    buildApprovalId('20260722', 'https://erp-prod.example.com/admin-api')), /production-like host/)
  assert.throws(() => assertIsolatedTarget(baseUrl, baseUrl, 'development',
    approvalId), /TRIAL_ENVIRONMENT/)
  assert.throws(() => assertIsolatedTarget(baseUrl, baseUrl, 'isolated', 'yes'), /approval id/)
})

test('requires both destructive flag and a run-scoped identifier', () => {
  assert.equal(assertDestructiveRunAllowed('true', 'trial-a1b2c3d4'), 'trial-a1b2c3d4')
  assert.throws(() => assertDestructiveRunAllowed('false', 'trial-a1b2c3d4'),
    /TRIAL_ALLOW_DESTRUCTIVE/)
  assert.throws(() => assertDestructiveRunAllowed('true', 'shared-data'), /TRIAL_RUN_ID/)
})

test('validates fixture arrays and refuses cross-tenant destructive records', () => {
  const resultContracts = {
    workReportDrafts: { responseType: 'id', path: '/project/mobile/work-report/get',
      fields: { id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
        ownerUserId: 'reportUserId' }, status: 'normal' },
    handovers: { responseType: 'boolean', path: '/project/mobile/process-handover/get',
      fields: { id: 'id', projectId: 'projectId', ownerUserId: 'reviewerUserId' },
      status: 'approved' },
    acceptanceDrafts: { responseType: 'id', path: '/project/mobile/acceptance-record/get',
      fields: { id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
        ownerUserId: 'inspectorUserId' }, status: 'qualified' },
    inboundDraftIds: { responseType: 'boolean', path: '/project/mobile/product-inbound/get',
      fields: { id: 'id', projectId: 'projectId' }, status: 'confirmed' },
    outboundDraftIds: { responseType: 'boolean', path: '/project/product-outbound/get',
      fields: { id: 'id', projectId: 'projectId' }, status: 'confirmed' },
    approvalTasks: { responseType: 'boolean', path: '/project/approval/task/detail',
      fields: { projectId: 'application.projectId',
        processInstanceId: 'application.processInstanceId' }, status: 'approved' },
    reversalActions: { responseType: 'boolean', path: '/project/product-outbound/get',
      fields: { id: 'id', projectId: 'projectId' }, status: 'reversed' }
  }
  const destructive = (field, actionId, value = {}) => {
    const contract = resultContracts[field]
    const fixture = {
      projectId: 7001, actionId: String(actionId), runId: 'trial-a1b2c3d4', tenantId: 10,
      ownerUserId: 3001, responseType: contract.responseType, ...value
    }
    fixture.resultRead = {
      path: contract.path,
      ...(contract.responseType === 'id'
        ? { idFromResponse: true } : { params: field === 'approvalTasks'
          ? { taskId: fixture.taskId, processInstanceId: fixture.processInstanceId }
          : { id: fixture.id } }),
      fields: contract.fields,
    }
    return fixture
  }
  const countPaths = {
    projects: '/project/base/page', contracts: '/project/contract/page',
    processTasks: '/project/process-task/page', workReports: '/project/work-report/page',
    handovers: '/project/process-handover/page', planApprovals: '/project/plan-approval/page',
    materialRequisitions: '/project/material-requisition/page',
    costApplications: '/project/cost-apply/page',
    acceptanceBatches: '/project/acceptance-record/page', materials: '/project/material/page',
    stockLedgerRows: '/project/stock-ledger/page',
    productDocuments: '/project/product-inbound/page', reportDefinitions: '/project/report/def/page',
    aiTasks: '/project/ai/task/page'
  }
  const projectPoolPrefixes = {
    'projectPools.sharedActive': 'TRIAL-SA-',
    'projectPools.sharedCompleted': 'TRIAL-SC-',
    'projectPools.isolatedDestructive': 'TRIAL-ID-',
    'projectPools.permissionCanary': 'TRIAL-PC-'
  }
  const fixtures = {
    tenantId: 10,
    runId: 'trial-a1b2c3d4',
    touchedProjectIds: [7001],
    touchedActionIds: ['4101', '5101', '6101'],
    projects: [{ id: 7001, tenantId: 10 }],
    processTasks: [{ id: 2, projectId: 7001, tenantId: 10 }],
    workReportDrafts: [destructive('workReportDrafts', 4101, { processTaskId: 2 })],
    handovers: [destructive('handovers', 4101, { id: 3 })],
    acceptanceDrafts: [destructive('acceptanceDrafts', 5101, { processTaskId: 2 })],
    inboundDraftIds: [destructive('inboundDraftIds', 6101, { id: 4 })],
    outboundDraftIds: [destructive('outboundDraftIds', 4101, { id: 5 })],
    approvalTasks: [destructive('approvalTasks', 4101,
      { taskId: 'task-1', processInstanceId: 'process-1' })],
    reportDefinitions: [{ code: 'project_overview', tenantId: 10 }],
    attachments: [{ objectCode: 'project_contract', bizId: 6, fileName: 'contract.pdf',
      minimumBytes: 1, allowedHosts: [], tenantId: 10 }],
    aiTasks: [{ id: 7, tenantId: 10 }],
    knowledgeQueries: [
      { ownerUsername: 'lead001', ownerUserId: 3001, expectation: 'allowed',
        query: 'quality', allowedProjectIds: [7001], forbiddenProjectIds: [9001],
        limit: 5, tenantId: 10 },
      { ownerUsername: 'prod001', ownerUserId: 3002, expectation: 'forbidden',
        query: 'cost', allowedProjectIds: [7001], forbiddenProjectIds: [9002],
        limit: 5, tenantId: 10 }
    ],
    permissionCanaries: [{ type: 'cross_tenant', path: '/project/process-task/get',
      params: { id: 9000 }, tenantId: 10 }],
    datasetCountChecks: Object.entries({
      projects: 24, contracts: 24, processTasks: 240, workReports: 1200,
      handovers: 120, planApprovals: 80, materialRequisitions: 100,
      costApplications: 80, acceptanceBatches: 120, materials: 80,
      stockLedgerRows: 800, productDocuments: 160, reportDefinitions: 8, aiTasks: 80,
      'projectPools.sharedActive': 12, 'projectPools.sharedCompleted': 4,
      'projectPools.isolatedDestructive': 4, 'projectPools.permissionCanary': 4
    }).map(([field, minimum]) => ({
      field,
      path: field.startsWith('projectPools.') ? '/project/base/page' : countPaths[field],
      minimum,
      tenantId: 10,
      ...(projectPoolPrefixes[field]
        ? { params: { projectCode: projectPoolPrefixes[field], pageNo: 1, pageSize: 1 } } : {}),
      ...(field === 'productDocuments'
        ? { secondaryPath: '/project/product-outbound/page' } : {})
    })),
    reversalActions: [destructive('reversalActions', 4101, { id: 8,
      type: 'product_outbound', ownerUsername: 'o13disp001',
      projectPool: 'isolated-destructive' })],
    consistencyRequiredActions: [
      { type: 'stock_balance', actionId: '4101' },
      { type: 'acceptance_capacity', actionId: '5101' },
      { type: 'duplicate_count', actionId: '6101' }
    ],
    consistencyChecks: [
      { type: 'stock_balance', path: '/project/stock-ledger/page',
        runId: 'trial-a1b2c3d4', touchedProjectIds: [7001], touchedActionIds: ['4101'],
        queries: [{ projectId: 7001, actionId: '4101', bizType: 'product_outbound', bizId: 4101 }],
        invariant: 'ledger_arithmetic' },
      { type: 'reversal_link', path: '/project/stock-ledger/page',
        runId: 'trial-a1b2c3d4', touchedProjectIds: [7001], touchedActionIds: ['4101'],
        queries: [{ projectId: 7001, actionId: '4101', bizType: 'product_outbound', bizId: 4101 }],
        invariant: 'reversal_link' },
      { type: 'acceptance_capacity', path: '/project/acceptance-record/get',
        runId: 'trial-a1b2c3d4', touchedProjectIds: [7001], touchedActionIds: ['5101'],
        queries: [{ projectId: 7001, actionId: '5101', idFromResponse: true }],
        invariant: 'acceptance_quantity' },
      { type: 'duplicate_count', path: '/project/product-inbound/page',
        runId: 'trial-a1b2c3d4', touchedProjectIds: [7001], touchedActionIds: ['6101'],
        queries: [{ projectId: 7001, actionId: '6101', inboundNo: 'TRIAL-RK-6101' }],
        invariant: 'exactly_one' },
      { type: 'tenant_isolation', canaryType: 'cross_tenant', invariant: 'denied_no_data' }
    ].map((check) => ({ ...check, tenantId: 10 })),
    datasetCounts: {
      projects: 24, contracts: 24, processTasks: 240, workReports: 1200,
      handovers: 120, planApprovals: 80, materialRequisitions: 100,
      costApplications: 80, acceptanceBatches: 120, materials: 80,
      stockLedgerRows: 800, productDocuments: 160, reportDefinitions: 8, aiTasks: 80,
      projectPools: { sharedActive: 12, sharedCompleted: 4, isolatedDestructive: 4,
        permissionCanary: 4 }
    }
  }

  assert.equal(validateFixtureManifest(fixtures), fixtures)
  assert.throws(() => validateFixtureManifest({
    ...fixtures,
    consistencyChecks: fixtures.consistencyChecks.map((check) => check.type === 'reversal_link'
      ? { ...check, touchedActionIds: ['5101'],
        queries: [{ ...check.queries[0], actionId: '5101', bizId: 5101 }] }
      : check)
  }), /reversalActions.*4101.*exactly once/)
  assert.throws(() => validateFixtureManifest({
    ...fixtures,
    consistencyChecks: fixtures.consistencyChecks.map((check) => check.type === 'reversal_link'
      ? { ...check, queries: [check.queries[0], { ...check.queries[0] }] }
      : check)
  }), /reversalActions.*4101.*exactly once/)
  assert.throws(() => validateFixtureManifest({
    ...fixtures,
    consistencyRequiredActions: [
      ...fixtures.consistencyRequiredActions,
      { type: 'acceptance_capacity', actionId: '4101' }
    ]
  }), /consistencyRequiredActions.*4101.*exactly once/)
  assert.throws(() => validateFixtureManifest({
    ...fixtures,
    touchedActionIds: [...fixtures.touchedActionIds, '5201'],
    acceptanceDrafts: [...fixtures.acceptanceDrafts,
      destructive('acceptanceDrafts', 5201, { processTaskId: 2 })]
  }), /acceptanceDrafts.*5201.*exactly once/)
  assert.throws(() => validateFixtureManifest(fixtures, 'trial-other000'),
    /must equal TRIAL_RUN_ID/)
  assert.throws(() => validateFixtureManifest({ ...fixtures, runId: undefined }),
    /fixture manifest runId/)
  assert.throws(() => validateFixtureManifest({ ...fixtures, touchedProjectIds: [] }),
    /touchedProjectIds/)
  assert.throws(() => validateFixtureManifest({ ...fixtures, touchedActionIds: [] }),
    /touchedActionIds/)
  assert.throws(() => validateFixtureManifest({ ...fixtures, outboundDraftIds: [] }),
    /outboundDraftIds/)
  assert.throws(() => validateFixtureManifest({
    ...fixtures,
    projects: [{ id: 1, tenantId: 11 }]
  }), /cross-tenant fixture/)
  for (const knowledgeQuery of [
    { ...fixtures.knowledgeQueries[0], query: ' ' },
    { ...fixtures.knowledgeQueries[0], expectation: 'unknown' },
    { ...fixtures.knowledgeQueries[0], ownerUsername: null },
    { ...fixtures.knowledgeQueries[0], allowedProjectIds: [] },
    { ...fixtures.knowledgeQueries[0], allowedProjectIds: ['7001'] },
    { ...fixtures.knowledgeQueries[0], forbiddenProjectIds: [7001] },
    { ...fixtures.knowledgeQueries[0], limit: 0 },
    { ...fixtures.knowledgeQueries[0], limit: 51 }
  ]) {
    assert.throws(() => validateFixtureManifest({
      ...fixtures,
      knowledgeQueries: [knowledgeQuery, fixtures.knowledgeQueries[1]]
    }), /knowledgeQueries/)
  }
})

test('requires knowledge retrieval evidence to be a CommonResult data list', () => {
  const evidence = [{
    id: 1, projectId: 7001, content: 'quality evidence', similarity: 0.87
  }]

  assert.equal(typeof trialContract.validateKnowledgeEvidenceResponse, 'function')
  assert.equal(trialContract.validateKnowledgeEvidenceResponse({ code: 0, data: evidence },
    [7001], 5), evidence)
  assert.throws(() => trialContract.validateKnowledgeEvidenceResponse({ code: 0, data: [] },
    [7001], 5), /non-empty evidence list/)
  assert.throws(() => trialContract.validateKnowledgeEvidenceResponse({ code: 0, data: {} },
    [7001], 5),
    /evidence list/)
  assert.throws(() => trialContract.validateKnowledgeEvidenceResponse({
    code: 500, data: evidence
  }, [7001], 5),
    /successful CommonResult/)
  for (const invalid of [
    { ...evidence[0], projectId: 7002 },
    { ...evidence[0], id: null },
    { ...evidence[0], content: ' ' },
    { ...evidence[0], similarity: '0.87' },
    { ...evidence[0], similarity: 2 }
  ]) {
    assert.throws(() => trialContract.validateKnowledgeEvidenceResponse({
      code: 0, data: [invalid]
    }, [7001], 5), /knowledge retrieval evidence/)
  }
})

test('keeps knowledge queries outside destructive fixture enumeration', () => {
  const destructive = {
    workReportDrafts: [{}],
    handovers: [{}],
    acceptanceDrafts: [{}, { destructiveEnabled: false, actionId: 'read-only' }],
    inboundDraftIds: [{}],
    outboundDraftIds: [{}],
    approvalTasks: [{}],
    reversalActions: [{}],
    knowledgeQueries: [{
      method: 'POST', path: '/project/ai/knowledge/retrieve',
      body: { query: 'quality', projectIds: [7001] }
    }]
  }

  assert.equal(destructiveFixtureEntries(destructive).length, 7)
  assert.equal(destructiveFixtureEntries(destructive)
    .some(({ field }) => field === 'knowledgeQueries'), false)
  assert.deepEqual(trialContract.requiredConsistencyTypesForAction({
    consistencyRequiredActions: [], reversalActions: [], inboundDraftIds: [],
    acceptanceDrafts: [{ actionId: 'read-only', destructiveEnabled: false }]
  }, 'read-only'), [])
})

test('fails before load when a destructive VU lacks an owned run-scoped fixture', () => {
  const account = {
    username: 'o13disp001', password: 'runtime-secret',
    roleCode: 'project_dispatcher', tenantId: 10, userId: 3001
  }
  const fixture = (field, id) => {
    const handover = field === 'handovers'
    const path = handover
      ? '/project/mobile/process-handover/get' : field === 'inboundDraftIds'
        ? '/project/mobile/product-inbound/get' : '/project/product-outbound/get'
    return {
      id, projectId: 7001, actionId: String(id), tenantId: 10,
      ownerUsername: account.username, ownerUserId: account.userId,
      runId: 'trial-a1b2c3d4', projectPool: 'isolated-destructive', responseType: 'boolean',
      serverRead: {
        path, scopeProof: handover ? 'owner_scoped' : 'metadata', params: { id },
        fields: handover
          ? { id: 'id', projectId: 'projectId', ownerUserId: 'reviewerUserId' }
          : {
              id: 'id', projectId: 'projectId', runId: 'customData.trialRunId',
              tenantId: 'customData.trialTenantId',
              projectPool: 'customData.trialProjectPool',
              ownerUsername: 'customData.trialOwnerUsername'
            }
      },
      resultRead: {
        path, params: { id },
        fields: handover
          ? { id: 'id', projectId: 'projectId', ownerUserId: 'reviewerUserId' }
          : { id: 'id', projectId: 'projectId' },
      }
    }
  }
  const fixtures = {
    tenantId: 10,
    runId: 'trial-a1b2c3d4',
    touchedProjectIds: [7001],
    touchedActionIds: ['1', '2', '3', '4'],
    handovers: [fixture('handovers', 1)],
    inboundDraftIds: [fixture('inboundDraftIds', 2)],
    outboundDraftIds: [fixture('outboundDraftIds', 3)],
    reversalActions: [{ ...fixture('reversalActions', 4),
      type: 'product_outbound' }]
  }

  assert.equal(validateDestructiveFixtures(fixtures, [account], 1, 'trial-a1b2c3d4'), fixtures)
  assert.throws(() => validateDestructiveFixtures({ ...fixtures, runId: 'trial-other000' },
    [account], 1, 'trial-a1b2c3d4'), /manifest runId/)
  assert.throws(() => validateDestructiveFixtures({ ...fixtures, touchedProjectIds: [7002] },
    [account], 1, 'trial-a1b2c3d4'), /touchedProjectIds/)
  assert.throws(() => validateDestructiveFixtures({ ...fixtures, touchedActionIds: ['2', '3', '4'] },
    [account], 1, 'trial-a1b2c3d4'), /touchedActionIds/)
  assert.throws(() => validateDestructiveFixtures({
    ...fixtures,
    handovers: [{ ...fixtures.handovers[0], serverRead: {
      ...fixtures.handovers[0].serverRead, method: 'POST', body: { id: 1 }
    } }]
  }, [account], 1, 'trial-a1b2c3d4'), /read-only GET without a body/)
  assert.throws(() => validateDestructiveFixtures({ ...fixtures, outboundDraftIds: [] },
    [account], 1, 'trial-a1b2c3d4'), /missing owned destructive fixture/)
  assert.throws(() => validateDestructiveFixtures({ ...fixtures, tenantId: 11 },
    [account], 1, 'trial-a1b2c3d4'), /fixture tenant/)
  assert.throws(() => validateDestructiveFixtures({
    ...fixtures,
    handovers: [...fixtures.handovers, {
      ...fixture('handovers', 5), runId: 'trial-other000'
    }]
  }, [account], 1, 'trial-a1b2c3d4'), /handovers runId/)
})
