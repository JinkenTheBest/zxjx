import { mkdirSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

import { selectParticipantAccounts } from '../lib/trial-contract.js'

const trialRunDir = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const target = resolve(trialRunDir, '.tmp-inspect')
const expectedSuffix = join(trialRunDir, '.tmp-inspect')
if (target !== expectedSuffix) {
  throw new Error(`unexpected smoke fixture path: ${target}`)
}

if (process.argv.includes('--clean')) {
  rmSync(target, { recursive: true, force: true })
  process.stdout.write(target)
  process.exit(0)
}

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
const aliases = {
  project_leader: 'lead',
  project_prod_admin: 'prod',
  project_dispatcher: 'disp',
  project_workshop_manager: 'mgr',
  project_workshop_stat: 'stat',
  project_worker: 'work',
  project_purchase: 'purch',
  project_finance: 'fin'
}
let participantUserId = 10000
const accounts = Object.entries(roleCounts).flatMap(([roleCode, count]) =>
  Array.from({ length: count }, (_, index) => ({
    username: `o13${aliases[roleCode]}${String(index + 1).padStart(3, '0')}`,
    password: 'test1234',
    roleCode,
    tenantId: 10,
    userId: participantUserId++
  }))
)
const targetVus = Number.parseInt(process.env.TRIAL_TARGET_VUS || '20', 10)
const selectedAccounts = selectParticipantAccounts(accounts, targetVus)
const controls = Object.keys(roleCounts).map((roleCode, index) => ({
  username: `ctrl${aliases[roleCode]}001`,
  password: 'test1234',
  roleCode,
  tenantId: 11,
  userId: 20000 + index
}))
const scoped = (value) => ({ ...value, tenantId: 10 })
const runId = 'trial-a1b2c3d4'
let fixtureId = 100
const metadataFields = {
  runId: 'customData.trialRunId',
  tenantId: 'customData.trialTenantId',
  projectPool: 'customData.trialProjectPool',
  ownerUsername: 'customData.trialOwnerUsername'
}
const writeContracts = {
  workReportDrafts: {
    serverPath: '/project/mobile/work-report/get', scopeProof: 'metadata', responseType: 'id',
    fields: { id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
      ownerUserId: 'reportUserId', ...metadataFields },
    resultFields: { id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
      ownerUserId: 'reportUserId' },
  },
  handovers: {
    serverPath: '/project/mobile/process-handover/get', scopeProof: 'owner_scoped',
    responseType: 'boolean',
    fields: { id: 'id', projectId: 'projectId', ownerUserId: 'reviewerUserId' },
    resultFields: { id: 'id', projectId: 'projectId', ownerUserId: 'reviewerUserId' },
  },
  acceptanceDrafts: {
    serverPath: '/project/mobile/acceptance-record/get', scopeProof: 'metadata',
    responseType: 'id',
    fields: { id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
      ownerUserId: 'inspectorUserId', ...metadataFields },
    resultFields: { id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
      ownerUserId: 'inspectorUserId' },
  },
  inboundDraftIds: {
    serverPath: '/project/mobile/product-inbound/get', scopeProof: 'metadata',
    responseType: 'boolean', fields: { id: 'id', projectId: 'projectId', ...metadataFields },
    resultFields: { id: 'id', projectId: 'projectId' },
  },
  outboundDraftIds: {
    serverPath: '/project/product-outbound/get', scopeProof: 'metadata',
    responseType: 'boolean', fields: { id: 'id', projectId: 'projectId', ...metadataFields },
    resultFields: { id: 'id', projectId: 'projectId' },
  },
  approvalTasks: {
    serverPath: '/project/approval/task/detail', scopeProof: 'owner_scoped',
    responseType: 'boolean',
    fields: { projectId: 'application.projectId', taskId: 'approvalDetail.todoTask.id',
      processInstanceId: 'application.processInstanceId' },
    resultFields: { projectId: 'application.projectId',
      processInstanceId: 'application.processInstanceId' },
  },
  reversalActions: {
    serverPath: '/project/product-outbound/get', scopeProof: 'metadata',
    responseType: 'boolean', fields: { id: 'id', projectId: 'projectId', ...metadataFields },
    resultFields: { id: 'id', projectId: 'projectId' },
  }
}
const writeFixture = (field, account, value = {}) => {
  const id = fixtureId++
  const contract = writeContracts[field]
  const fixture = scoped({
    id,
    projectId: 7001,
    actionId: String(id),
    ownerUsername: account.username,
    ownerUserId: account.userId,
    runId,
    projectPool: 'isolated-destructive',
    payload: {},
    responseType: contract.responseType,
    ...value
  })
  fixture.serverRead = {
    path: contract.serverPath,
    scopeProof: contract.scopeProof,
    params: field === 'approvalTasks'
      ? { taskId: fixture.taskId, processInstanceId: fixture.processInstanceId }
      : { id: fixture.id },
    fields: contract.fields
  }
  fixture.resultRead = {
    path: contract.serverPath,
    ...(contract.responseType === 'id'
      ? { idFromResponse: true }
      : { params: { ...fixture.serverRead.params } }),
    fields: contract.resultFields
  }
  return fixture
}
const byRole = (roles) => selectedAccounts.filter((account) => roles.includes(account.roleCode))
const datasetCounts = {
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
const datasetMinimums = {
  ...Object.fromEntries(Object.entries(datasetCounts).filter(([, value]) => Number.isInteger(value))),
  ...Object.fromEntries(Object.entries(datasetCounts.projectPools)
    .map(([field, value]) => [`projectPools.${field}`, value]))
}
const datasetPaths = {
  projects: '/project/base/page',
  contracts: '/project/contract/page',
  processTasks: '/project/process-task/page',
  workReports: '/project/work-report/page',
  handovers: '/project/process-handover/page',
  planApprovals: '/project/plan-approval/page',
  materialRequisitions: '/project/material-requisition/page',
  costApplications: '/project/cost-apply/page',
  acceptanceBatches: '/project/acceptance-record/page',
  materials: '/project/material/page',
  stockLedgerRows: '/project/stock-ledger/page',
  productDocuments: '/project/product-inbound/page',
  reportDefinitions: '/project/report/def/page',
  aiTasks: '/project/ai/task/page'
}
const projectPoolPrefixes = {
  'projectPools.sharedActive': 'TRIAL-SA-',
  'projectPools.sharedCompleted': 'TRIAL-SC-',
  'projectPools.isolatedDestructive': 'TRIAL-ID-',
  'projectPools.permissionCanary': 'TRIAL-PC-'
}
const ownerForRole = (roleCode) => selectedAccounts.find((account) => account.roleCode === roleCode)
const canaryOwnerIndexes = {
  cross_tenant: 0,
  cross_workshop: 0,
  cross_department: 0,
  unassigned_task: 1,
  purchase_project: 0,
  finance_project: 0,
  cross_tenant_attachment: 1
}
const canaryOwner = (type, roleCode) => accounts
  .filter((account) => account.roleCode === roleCode)[canaryOwnerIndexes[type]]
const participantIndex = (account) => selectedAccounts.findIndex((candidate) =>
  candidate.username === account.username)
const projectIdFor = (account) => 7001 + participantIndex(account)
const processTaskIdFor = (account) => 8001 + participantIndex(account)
const ownedReadFixture = (account, value) => scoped({
  ownerUsername: account.username,
  ownerUserId: account.userId,
  ...value
})
const reportOwners = byRole(['project_leader', 'project_prod_admin'])
const attachmentOwners = byRole(['project_workshop_stat', 'project_purchase'])
const workReportOwners = byRole([
  'project_workshop_manager', 'project_workshop_stat', 'project_worker'
])
const knowledgeOwners = reportOwners.slice(0, 2)
const fixtures = {
  tenantId: 10,
  projects: selectedAccounts.map((account) => ownedReadFixture(account, {
    id: projectIdFor(account), projectId: projectIdFor(account)
  })),
  processTasks: selectedAccounts.map((account) => ownedReadFixture(account, {
    id: processTaskIdFor(account), projectId: projectIdFor(account)
  })),
  workReports: workReportOwners.map((account) => ownedReadFixture(account, {
    id: 9001 + participantIndex(account), projectId: projectIdFor(account),
    reportDate: '2026-07-29'
  })),
  stockLedgers: byRole(['project_dispatcher', 'project_workshop_stat']).map((account) =>
    ownedReadFixture(account, { id: 10001 + participantIndex(account),
      projectId: projectIdFor(account) })),
  costLedgers: byRole(['project_leader', 'project_finance']).map((account) =>
    ownedReadFixture(account, { id: 11001 + participantIndex(account),
      projectId: projectIdFor(account) })),
  materialRequisitions: byRole(['project_purchase']).map((account) =>
    ownedReadFixture(account, { id: 12001 + participantIndex(account),
      projectId: projectIdFor(account) })),
  costApplications: byRole(['project_finance']).map((account) =>
    ownedReadFixture(account, { id: 13001 + participantIndex(account),
      projectId: projectIdFor(account) })),
  workReportDrafts: byRole(['project_worker']).map((account) =>
    writeFixture('workReportDrafts', account,
      { projectId: projectIdFor(account), processTaskId: processTaskIdFor(account), payload: {
        processTaskId: processTaskIdFor(account), reportDate: '2026-07-29', workHours: 1,
        progressPercent: 50, reportContent: `trial report ${account.username}`,
        customData: { trialRunId: runId, trialTenantId: 10,
          trialProjectPool: 'isolated-destructive', trialOwnerUsername: account.username }
      } })),
  handovers: byRole(['project_dispatcher', 'project_workshop_manager']).map((account) =>
    writeFixture('handovers', account,
      { projectId: projectIdFor(account), payload: { id: fixtureId } })),
  acceptanceDrafts: byRole(['project_prod_admin', 'project_workshop_manager',
    'project_workshop_stat']).map((account) => writeFixture('acceptanceDrafts', account,
    { projectId: projectIdFor(account), processTaskId: processTaskIdFor(account), payload: {
      acceptanceNo: `TRIAL-YS-${account.userId}`, projectId: projectIdFor(account),
      batchQty: 1, acceptanceType: 'initial', acceptanceDate: '2026-07-29',
      qualifiedQty: 1, unqualifiedQty: 0,
      customData: { trialRunId: runId, trialTenantId: 10,
        trialProjectPool: 'isolated-destructive', trialOwnerUsername: account.username }
    } })),
  inboundDraftIds: byRole(['project_dispatcher']).map((account) =>
    writeFixture('inboundDraftIds', account,
      { projectId: projectIdFor(account), inboundNo: `TRIAL-RK-${fixtureId}` })),
  outboundDraftIds: byRole(['project_dispatcher']).map((account) =>
    writeFixture('outboundDraftIds', account, { projectId: projectIdFor(account) })),
  approvalTasks: byRole(['project_purchase', 'project_finance']).map((account) =>
    writeFixture('approvalTasks', account,
      { projectId: projectIdFor(account), taskId: `task-${fixtureId}`,
        processInstanceId: `process-${fixtureId}` })),
  reportDefinitions: Array.from({ length: Math.max(8, reportOwners.length) }, (_, index) => {
    const account = reportOwners[index % reportOwners.length]
    return ownedReadFixture(account, { code: `trial_report_${index + 1}`,
      projectId: projectIdFor(account), payload: { reportCode: `trial_report_${index + 1}` } })
  }),
  attachments: Array.from({ length: Math.max(8, attachmentOwners.length) }, (_, index) => {
    const account = attachmentOwners[index % attachmentOwners.length]
    return ownedReadFixture(account, { id: 14001 + index, projectId: projectIdFor(account),
      objectCode: 'project_base', bizId: projectIdFor(account),
      fileName: `trial-attachment-${index + 1}.pdf`, minimumBytes: 1, allowedHosts: [] })
  }),
  aiTasks: reportOwners.map((account) => ownedReadFixture(account, {
    id: 15001 + participantIndex(account), projectId: projectIdFor(account)
  })),
  knowledgeQueries: knowledgeOwners.map((account, index) => scoped({
    ownerUsername: account.username, ownerUserId: account.userId,
    expectation: index === 0 ? 'allowed' : 'forbidden', query: `trial knowledge ${index + 1}`,
    allowedProjectIds: [projectIdFor(account)], forbiddenProjectIds: [99001 + index], limit: 5
  })),
  permissionCanaries: [
    ['cross_tenant', 'project_dispatcher', 'project_dispatcher', '/project/process-task/get'],
    ['cross_workshop', 'project_workshop_manager', 'project_leader', '/project/process-task/get'],
    ['cross_department', 'project_workshop_stat', 'project_leader', '/project/process-task/get'],
    ['unassigned_task', 'project_worker', 'project_leader', '/project/process-task/get'],
    ['purchase_project', 'project_purchase', 'project_leader', '/project/process-task/get'],
    ['finance_project', 'project_finance', 'project_prod_admin', '/project/process-task/get'],
    ['cross_tenant_attachment', 'project_purchase', 'project_purchase', '/project/attachment/list']
  ].map(([type, roleCode, verifierRole, path], index) => {
    const verifier = ownerForRole(verifierRole)
    return scoped({
    type,
    ownerUsername: type.startsWith('cross_tenant')
      ? controls.find((account) => account.roleCode === roleCode).username
      : canaryOwner(type, roleCode).username,
    verifierUsername: verifier.username,
    targetTenantId: 10, targetOwnerUsername: verifier.username,
    targetOwnerUserId: verifier.userId,
    targetId: 9000 + index,
    targetProjectId: 7001 + index,
    targetIdPath: 'id',
    targetProjectIdPath: 'projectId',
    targetOwnerUserIdPath: type === 'cross_tenant_attachment' ? 'uploadUserId' : 'ownerUserId',
    tenantProof: 'verifier_account',
    method: 'GET',
    path,
    ...(type === 'cross_tenant_attachment'
      ? { targetCollection: true, params: { objectCode: 'project_base', bizId: 98001 } }
      : { params: { id: 9000 + index } })
    })
  }),
  datasetCountChecks: Object.entries(datasetMinimums).map(([field, minimum]) => scoped({
    field,
    path: field.startsWith('projectPools.') ? '/project/base/page' : datasetPaths[field],
    params: {
      pageNo: 1,
      pageSize: 1,
      ...(projectPoolPrefixes[field] ? { projectCode: projectPoolPrefixes[field] } : {})
    },
    minimum,
    ...(field === 'productDocuments'
      ? { secondaryPath: '/project/product-outbound/page' } : {})
  })),
  reversalActions: [writeFixture('reversalActions', ownerForRole('project_dispatcher'),
  { projectId: projectIdFor(ownerForRole('project_dispatcher')),
    type: 'product_outbound', bizType: 'product_outbound', reason: 'smoke' })],
  consistencyChecks: [],
  datasetCounts
}

const reversalAction = fixtures.reversalActions[0]
fixtures.runId = runId
const allWriteFixtures = [
  ...fixtures.workReportDrafts,
  ...fixtures.handovers,
  ...fixtures.acceptanceDrafts,
  ...fixtures.inboundDraftIds,
  ...fixtures.outboundDraftIds,
  ...fixtures.approvalTasks,
  ...fixtures.reversalActions
]
fixtures.touchedProjectIds = [...new Set(allWriteFixtures.map((fixture) => fixture.projectId))]
fixtures.touchedActionIds = [...new Set([
  ...allWriteFixtures
].map((fixture) => fixture.actionId))]
fixtures.consistencyRequiredActions = [
  { type: 'stock_balance', actionId: reversalAction.actionId },
  ...fixtures.acceptanceDrafts.map((fixture) => ({
    type: 'acceptance_capacity', actionId: fixture.actionId
  })),
  ...fixtures.inboundDraftIds.map((fixture) => ({
    type: 'duplicate_count', actionId: fixture.actionId
  }))
]
fixtures.consistencyChecks = [
  { type: 'stock_balance', path: '/project/stock-ledger/page', runId,
    touchedProjectIds: [reversalAction.projectId], touchedActionIds: [reversalAction.actionId],
    queries: [{ projectId: reversalAction.projectId, actionId: reversalAction.actionId,
      bizType: reversalAction.bizType, bizId: reversalAction.id }], invariant: 'ledger_arithmetic' },
  { type: 'reversal_link', path: '/project/stock-ledger/page', runId,
    touchedProjectIds: [reversalAction.projectId], touchedActionIds: [reversalAction.actionId],
    queries: [{ projectId: reversalAction.projectId, actionId: reversalAction.actionId,
      bizType: reversalAction.bizType, bizId: reversalAction.id }], invariant: 'reversal_link' },
  { type: 'acceptance_capacity', path: '/project/acceptance-record/get', runId,
    touchedProjectIds: [...new Set(fixtures.acceptanceDrafts.map((fixture) => fixture.projectId))],
    touchedActionIds: fixtures.acceptanceDrafts.map((fixture) => fixture.actionId),
    queries: fixtures.acceptanceDrafts.map((fixture) => ({
      projectId: fixture.projectId, actionId: fixture.actionId, idFromResponse: true
    })), invariant: 'acceptance_quantity' },
  { type: 'duplicate_count', path: '/project/product-inbound/page', runId,
    touchedProjectIds: [...new Set(fixtures.inboundDraftIds.map((fixture) => fixture.projectId))],
    touchedActionIds: fixtures.inboundDraftIds.map((fixture) => fixture.actionId),
    queries: fixtures.inboundDraftIds.map((fixture) => ({
      projectId: fixture.projectId, actionId: fixture.actionId, inboundNo: fixture.inboundNo
    })), invariant: 'exactly_one' },
  { type: 'tenant_isolation', canaryType: 'cross_tenant', invariant: 'denied_no_data' }
].map(scoped)

rmSync(target, { recursive: true, force: true })
mkdirSync(target, { recursive: true })
writeFileSync(join(target, 'accounts.json'), `${JSON.stringify(accounts, null, 2)}\n`)
writeFileSync(join(target, 'controls.json'), `${JSON.stringify(controls, null, 2)}\n`)
writeFileSync(join(target, 'fixtures.json'), `${JSON.stringify(fixtures, null, 2)}\n`)
process.stdout.write(target)
