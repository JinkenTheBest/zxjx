import {
  destructiveActionsForRole,
  selectParticipantAccounts
} from '../lib/trial-contract.js'
import { dateMatchValue, numericMatchValue } from './engine.mjs'
import { PROJECT_FORWARD_STATUSES } from './repository-contract.mjs'

const DATASET_PATHS = Object.freeze({
  projects: '/project/base/page',
  contracts: '/project/contract/page',
  processTasks: '/project/process-task/page',
  workReports: '/project/work-report/page',
  handovers: '/project/process-handover/page',
  planApprovals: '/project/plan-approval/page',
  materialRequisitions: '/project/material-requisition/page',
  costApplications: '/project/cost-apply/page',
  costLedgers: '/project/cost-ledger/page',
  acceptanceBatches: '/project/acceptance-record/page',
  materials: '/project/material/page',
  stockLedgerRows: '/project/stock-ledger/page',
  productDocuments: '/project/product-inbound/page',
  reportDefinitions: '/project/report/def/page',
  aiTasks: '/project/ai/task/page'
})

const POOL_PREFIXES = Object.freeze({
  sharedActive: 'TRIAL-SA-',
  sharedCompleted: 'TRIAL-SC-',
  isolatedDestructive: 'TRIAL-ID-',
  permissionCanary: 'TRIAL-PC-'
})

function requireSecret(env, name) {
  const value = env?.[name]
  if (typeof value !== 'string' || value.length < 4 || value.length > 16) {
    throw new Error(`${name} must contain a 4-16 character runtime credential`)
  }
  return value
}

function positiveInteger(value, label) {
  if (!Number.isInteger(value) || value <= 0) throw new Error(`${label} must be a positive integer`)
  return value
}

function authoritativeIdentifier(value, label) {
  if (typeof value === 'number' && Number.isSafeInteger(value) && value > 0) return value
  if (typeof value === 'string' && value.trim() === value && value.length > 0
      && !['null', 'undefined', 'nan'].includes(value.toLowerCase())) return value
  throw new Error(`${label} must be an authoritative identifier`)
}

function exactScalarSet(value, expected, label) {
  if (!Array.isArray(value) || !Array.isArray(expected)) {
    throw new Error(`${label} must be an array`)
  }
  const normalize = (items) => {
    const values = items.map((item) => {
      if (!['string', 'number', 'boolean'].includes(typeof item)) {
        throw new Error(`${label} must contain scalar values`)
      }
      return String(item)
    }).sort()
    if (new Set(values).size !== values.length) {
      throw new Error(`${label} must not contain duplicates`)
    }
    return values
  }
  if (JSON.stringify(normalize(value)) !== JSON.stringify(normalize(expected))) {
    throw new Error(`${label} mismatch`)
  }
}

function projectStatusSatisfies(actual, desired) {
  const actualIndex = PROJECT_FORWARD_STATUSES.indexOf(actual)
  const desiredIndex = PROJECT_FORWARD_STATUSES.indexOf(desired)
  return actualIndex >= 0 && desiredIndex >= 0 && actualIndex >= desiredIndex
}

function buildResourceIndex(plan, resources) {
  if (!Array.isArray(resources)) throw new Error('verified provisioning resources are required')
  if (plan.order.at(-1) !== 'projectCompletion') {
    throw new Error('projectCompletion must be the final provisioning stage')
  }
  const index = new Map()
  for (const resource of resources) {
    const identity = `${resource?.stage}:${resource?.key}`
    if (index.has(identity)) throw new Error(`duplicate provisioning resource ${identity}`)
    if (String(resource?.verification?.id) !== String(resource?.id)) {
      throw new Error(`${identity} verification id mismatch`)
    }
    authoritativeIdentifier(resource.id, `${identity} id`)
    index.set(identity, resource)
  }
  const supplementalFacts = new Set((plan.stages.projectCompletion?.items || [])
    .flatMap((item) => (item.requiredFacts || []).flatMap((fact) =>
      (fact.keys || []).map((key) => `${fact.stage}:${key}`))))
  for (const stageName of plan.order) {
    const expected = plan.stages[stageName]?.items || []
    const expectedKeys = new Set(expected.map((item) => item.key))
    const actual = resources.filter((entry) =>
      entry.stage === stageName && expectedKeys.has(entry.key))
    if (actual.length !== expected.length) {
      throw new Error(`${stageName} stage is incomplete: expected ${expected.length}, found ${actual.length}`)
    }
    for (const item of expected) {
      if (!index.has(`${stageName}:${item.key}`)) {
        throw new Error(`${stageName} stage is incomplete: missing ${item.key}`)
      }
    }
  }
  const plannedResources = new Set(plan.order.flatMap((stageName) =>
    (plan.stages[stageName]?.items || []).map((item) => `${stageName}:${item.key}`)))
  const unexpected = resources.find((resource) => {
    const identity = `${resource.stage}:${resource.key}`
    return !plannedResources.has(identity) && !supplementalFacts.has(identity)
  })
  if (unexpected) {
    throw new Error(`${unexpected.stage}:${unexpected.key} is not planned or a completion fact`)
  }
  const resourcesByKey = new Map(resources.map((resource) => [resource.key, resource]))
  for (const item of plan.stages.projectCompletion?.items || []) {
    const completion = resourcesByKey.get(item.key)
    const project = resourcesByKey.get(item.projectKey)
    if (!completion || !project || completion.tenantId == null || project.tenantId == null
        || String(completion.tenantId) !== String(project.tenantId)) {
      throw new Error(`projectCompletion:${item.key} source project tenant context mismatch`)
    }
  }
  const ownerUserEvidenceStages = new Set([
    'projects', 'processTasks', 'costApplications', 'costLedgers', 'inbounds', 'outbounds',
    'stockLedgers', 'attachments', 'aiTasks', 'knowledgeQueries', 'projectCompletion'
  ])
  const referenceEvidence = {
    projectKey: 'projectId', contractKey: 'contractId',
    processTaskKey: 'processTaskId', planApprovalKey: 'planApprovalId',
    materialKey: 'materialId', costApplicationKey: 'sourceId',
    sourceDocumentKey: 'sourceDocumentId'
  }
  for (const stageName of plan.order) {
    for (const item of plan.stages[stageName].items) {
      const resource = index.get(`${stageName}:${item.key}`)
      if (item.tenantKey != null) {
        const tenant = resourcesByKey.get(item.tenantKey)
        if (!tenant || String(resource.tenantId) !== String(tenant.id)) {
          throw new Error(`${stageName}:${item.key} tenant context mismatch`)
        }
      }
      if (item.ownerKey != null) {
        const owner = resourcesByKey.get(item.ownerKey)
        if (!owner || owner.stage !== 'accounts' || resource.ownerKey !== item.ownerKey) {
          throw new Error(`${stageName}:${item.key} owner context mismatch`)
        }
        if (ownerUserEvidenceStages.has(stageName)
            && resource.verification.ownerUserId === undefined) {
          throw new Error(`${stageName}:${item.key} verification ownerUserId mismatch`)
        }
        if (resource.verification.ownerUserId !== undefined
            && String(resource.verification.ownerUserId) !== String(owner.id)) {
          throw new Error(`${stageName}:${item.key} verification ownerUserId mismatch`)
        }
      }
      for (const [referenceField, evidenceField] of Object.entries(referenceEvidence)) {
        if (item[referenceField] == null) continue
        if (resource.verification[evidenceField] === undefined) {
          if (stageName === 'stockLedgers' && referenceField === 'sourceDocumentKey') {
            throw new Error(`${stageName}:${item.key} verification ${evidenceField} mismatch`)
          }
          continue
        }
        const referenced = resourcesByKey.get(item[referenceField])
        if (!referenced || String(resource.verification[evidenceField]) !== String(referenced.id)) {
          throw new Error(`${stageName}:${item.key} verification ${evidenceField} mismatch`)
        }
      }
      if (stageName === 'reportDefinitions'
          && resource.verification.reportCode !== item.code) {
        throw new Error(`${stageName}:${item.key} verification reportCode mismatch`)
      }
      if (stageName === 'roles') {
        const assigned = resource.reconcile?.assignRoleMenu?.resolved?.menuIds
        const verified = resource.reconcile?.verifyRoleMenu?.evidence?.menuIds
        if (!Array.isArray(assigned) || assigned.length === 0) {
          throw new Error(`${stageName}:${item.key} menuIds are missing`)
        }
        exactScalarSet(verified, assigned, `${stageName}:${item.key} menuIds`)
        if (String(resource.verification.dataScope) !== String(item.dataScope)) {
          throw new Error(`${stageName}:${item.key} dataScope mismatch`)
        }
        exactScalarSet(resource.verification.dataScopeDeptIds, item.dataScopeDeptIds,
          `${stageName}:${item.key} dataScopeDeptIds`)
        const scopeEvidence = resource.reconcile?.verifyRoleDataScope?.evidence
        if (String(scopeEvidence?.dataScope) !== String(item.dataScope)) {
          throw new Error(`${stageName}:${item.key} reconciled dataScope mismatch`)
        }
        exactScalarSet(scopeEvidence?.dataScopeDeptIds, item.dataScopeDeptIds,
          `${stageName}:${item.key} reconciled dataScopeDeptIds`)
      }
      if (stageName === 'projects') {
        const owner = resourcesByKey.get(item.ownerKey)
        const department = resourcesByKey.get(item.ownerDeptKey)
        if (!owner || owner.stage !== 'accounts'
            || !department || department.stage !== 'departments'
            || String(resource.verification.ownerUserId) !== String(owner.id)) {
          throw new Error(`${stageName}:${item.key} ownerUserId mismatch`)
        }
        if (String(resource.verification.ownerDeptId) !== String(department.id)) {
          throw new Error(`${stageName}:${item.key} ownerDeptId mismatch`)
        }
        if (!projectStatusSatisfies(resource.verification.status, item.desiredStatus)) {
          throw new Error(`${stageName}:${item.key} status mismatch`)
        }
      }
      if (stageName === 'contracts') {
        const project = resourcesByKey.get(item.projectKey)
        if (resource.verification.contractNo !== item.contractNo
            || resource.verification.status !== 'active') {
          throw new Error(`${stageName}:${item.key} contract evidence mismatch`)
        }
        exactScalarSet(resource.verification.projectIds, [project.id],
          `${stageName}:${item.key} projectIds`)
      }
      if (stageName === 'projectCompletion') {
        const project = resourcesByKey.get(item.projectKey)
        if (!project || String(resource.verification.projectId) !== String(project.id)) {
          throw new Error(`${stageName}:${item.key} projectId mismatch`)
        }
        if (String(resource.verification.ownerUserId)
              !== String(project.verification.ownerUserId)) {
          throw new Error(`${stageName}:${item.key} ownerUserId mismatch`)
        }
        if (String(resource.verification.ownerDeptId)
              !== String(project.verification.ownerDeptId)) {
          throw new Error(`${stageName}:${item.key} ownerDeptId mismatch`)
        }
        if (resource.verification.status !== item.expectedStatus) {
          throw new Error(`${stageName}:${item.key} status mismatch`)
        }
        if (resource.transitions?.complete?.completed !== true) {
          throw new Error(`${stageName}:${item.key} complete transition evidence is missing`)
        }
        if (item.runnable !== true) {
          const reason = (item.blockers || []).map((blocker) => blocker.reason).join('; ')
          throw new Error(`${stageName}:${item.key} is blocked: ${reason || 'same-project facts are incomplete'}`)
        }
        const expectedFacts = [
          'technicalPreparation', 'processTasks', 'handovers', 'workReports',
          'acceptance', 'inbound', 'outbound', 'stockLedgers', 'delivery', 'warranty'
        ]
        if (!Array.isArray(item.requiredFacts)
            || JSON.stringify(item.requiredFacts.map((fact) => fact.name))
              !== JSON.stringify(expectedFacts)
            || !Array.isArray(item.requiredProjectStatusPath)
            || item.requiredProjectStatusPath[0] !== 'opened'
            || item.requiredProjectStatusPath.at(-1) !== 'warranty') {
          throw new Error(`${stageName}:${item.key} fact declaration is invalid`)
        }
        const usedFacts = new Set()
        for (const fact of item.requiredFacts) {
          if (!Number.isSafeInteger(fact.minimum) || fact.minimum <= 0
              || fact.projectKey !== item.projectKey
              || !Array.isArray(fact.keys) || fact.keys.length < fact.minimum) {
            throw new Error(`${stageName}:${item.key} ${fact.name} same-project facts are incomplete`)
          }
          for (const key of fact.keys) {
            if (usedFacts.has(key)) {
              throw new Error(`${stageName}:${item.key} fact ${key} is reused`)
            }
            usedFacts.add(key)
            const factResource = resourcesByKey.get(key)
            if (!factResource || factResource.stage !== fact.stage
                || String(factResource.verification?.id) !== String(factResource.id)
                || String(factResource.verification?.projectId) !== String(project.id)) {
              throw new Error(`${stageName}:${item.key} ${fact.name} fact ${key} must reference the same project`)
            }
            if (fact.acceptedStatuses !== undefined
                && (!Array.isArray(fact.acceptedStatuses)
                  || !fact.acceptedStatuses.map(String)
                    .includes(String(factResource.verification.status)))) {
              throw new Error(`${stageName}:${item.key} ${fact.name} fact ${key} status is not accepted`)
            }
          }
        }
      }
      if (stageName === 'costApplications') {
        const verification = resource.verification
        if (String(verification.approvalStatus) !== item.expectedStatus
            || String(verification.costType) !== item.costType
            || numericMatchValue(verification.amount,
              `${stageName}:${item.key} verification amount`)
              !== numericMatchValue(item.amount, `${stageName}:${item.key} planned amount`)
            || dateMatchValue(verification.occurDate,
              `${stageName}:${item.key} verification occurDate`) !== item.occurDate
            || String(verification.description) !== item.description) {
          throw new Error(`${stageName}:${item.key} verification does not match the cost plan`)
        }
        if (item.workflow) {
          if (resource.workflow?.completed !== true
              || String(verification.processInstanceId)
                !== String(resource.workflow.processInstanceId)) {
            throw new Error(`${stageName}:${item.key} workflow evidence is incomplete`)
          }
          for (const step of item.workflow.steps) {
            const evidence = resource.workflow.steps?.[step.name]
            const actorResource = resourcesByKey.get(evidence?.actorResourceKey)
            if (evidence?.completed !== true
                || evidence.taskDefinitionKey !== step.taskDefinitionKey
                || !actorResource || actorResource.stage !== 'accounts'
                || String(actorResource.verification?.userId)
                  !== String(evidence.assigneeUserId)) {
              throw new Error(`${stageName}:${item.key} workflow step ${step.name} is invalid`)
            }
          }
        } else if (resource.workflow !== undefined || verification.processInstanceId !== null) {
          throw new Error(`${stageName}:${item.key} draft application must not carry workflow evidence`)
        }
      }
      if (stageName === 'costLedgers') {
        const verification = resource.verification
        if (String(verification.sourceType) !== item.sourceType
            || String(verification.costType) !== item.costType
            || numericMatchValue(verification.amount,
              `${stageName}:${item.key} verification amount`)
              !== numericMatchValue(item.amount, `${stageName}:${item.key} planned amount`)
            || dateMatchValue(verification.occurDate,
              `${stageName}:${item.key} verification occurDate`) !== item.occurDate
            || String(verification.remark) !== item.remark) {
          throw new Error(`${stageName}:${item.key} verification does not match the derived ledger`)
        }
      }
    }
  }
  return index
}

function itemIndex(plan) {
  return new Map(plan.order.flatMap((stageName) =>
    plan.stages[stageName].items.map((item) => [item.key, { stageName, item }])))
}

function serverResource(resources, items, key) {
  const descriptor = items.get(key)
  if (!descriptor) throw new Error(`plan reference is missing: ${key}`)
  const resource = resources.get(`${descriptor.stageName}:${key}`)
  if (!resource) throw new Error(`verified server reference is missing: ${key}`)
  return resource
}

function owned(account, tenantId, value) {
  return { ...value, ownerUsername: account.username, ownerUserId: account.userId, tenantId }
}

function firstForOwner(plan, resources, stageName, ownerKey) {
  const item = plan.stages[stageName].items.find((candidate) => candidate.ownerKey === ownerKey)
  if (!item) throw new Error(`${stageName} has no verified fixture for ${ownerKey}`)
  return { item, resource: resources.get(`${stageName}:${item.key}`) }
}

function writeContract(field) {
  return {
    workReportDrafts: {
      path: '/project/mobile/work-report/get', scopeProof: 'metadata', responseType: 'id',
      fields: { id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
        ownerUserId: 'reportUserId', runId: 'customData.trialRunId',
        tenantId: 'customData.trialTenantId', projectPool: 'customData.trialProjectPool',
        ownerUsername: 'customData.trialOwnerUsername' },
      resultFields: { id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
        ownerUserId: 'reportUserId' }
    },
    handovers: {
      path: '/project/mobile/process-handover/get', scopeProof: 'owner_scoped', responseType: 'boolean',
      fields: { id: 'id', projectId: 'projectId', ownerUserId: 'reviewerUserId' },
      resultFields: { id: 'id', projectId: 'projectId', ownerUserId: 'reviewerUserId' }
    },
    acceptanceDrafts: {
      path: '/project/mobile/acceptance-record/get', scopeProof: 'metadata', responseType: 'id',
      fields: { id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
        ownerUserId: 'inspectorUserId', runId: 'customData.trialRunId',
        tenantId: 'customData.trialTenantId', projectPool: 'customData.trialProjectPool',
        ownerUsername: 'customData.trialOwnerUsername' },
      resultFields: { id: 'id', projectId: 'projectId', processTaskId: 'processTaskId',
        ownerUserId: 'inspectorUserId' }
    },
    inboundDraftIds: {
      path: '/project/mobile/product-inbound/get', scopeProof: 'metadata', responseType: 'boolean',
      fields: { id: 'id', projectId: 'projectId', runId: 'customData.trialRunId',
        tenantId: 'customData.trialTenantId', projectPool: 'customData.trialProjectPool',
        ownerUsername: 'customData.trialOwnerUsername' },
      resultFields: { id: 'id', projectId: 'projectId' }
    },
    outboundDraftIds: {
      path: '/project/product-outbound/get', scopeProof: 'metadata', responseType: 'boolean',
      fields: { id: 'id', projectId: 'projectId', runId: 'customData.trialRunId',
        tenantId: 'customData.trialTenantId', projectPool: 'customData.trialProjectPool',
        ownerUsername: 'customData.trialOwnerUsername' },
      resultFields: { id: 'id', projectId: 'projectId' }
    },
    approvalTasks: {
      path: '/project/approval/task/detail', scopeProof: 'owner_scoped', responseType: 'boolean',
      fields: { projectId: 'application.projectId', taskId: 'approvalDetail.todoTask.id',
        processInstanceId: 'application.processInstanceId' },
      resultFields: { projectId: 'application.projectId',
        processInstanceId: 'application.processInstanceId' }
    }
  }[field]
}

function destructiveFixture({ field, account, tenantId, runId, id, projectId,
  processTaskId, processInstanceId, actionId = id, payload = {}, extra = {} }) {
  const contract = writeContract(field)
  const fixture = owned(account, tenantId, {
    id, projectId, processTaskId, processInstanceId, actionId: String(actionId),
    runId, projectPool: 'isolated-destructive', payload,
    responseType: contract.responseType, ...extra
  })
  fixture.serverRead = {
    path: contract.path, scopeProof: contract.scopeProof,
    params: field === 'approvalTasks'
      ? { taskId: fixture.taskId, processInstanceId: fixture.processInstanceId }
      : { id: fixture.id },
    fields: contract.fields
  }
  fixture.resultRead = {
    path: contract.path,
    ...(contract.responseType === 'id' ? { idFromResponse: true }
      : { params: { ...fixture.serverRead.params } }),
    fields: contract.resultFields
  }
  return fixture
}

function datasetCounts(plan) {
  return {
    projects: plan.counts.projects,
    contracts: plan.counts.contracts,
    processTasks: plan.counts.processTasks,
    workReports: plan.counts.workReports,
    handovers: plan.counts.handovers,
    planApprovals: plan.counts.planApprovals,
    materialRequisitions: plan.counts.materialRequisitions,
    costApplications: plan.counts.costApplications,
    costLedgers: plan.counts.costLedgers,
    acceptanceBatches: plan.counts.acceptances,
    materials: plan.counts.materials,
    stockLedgerRows: plan.counts.stockLedgers,
    productDocuments: plan.counts.productDocuments,
    reportDefinitions: plan.counts.reportDefinitions,
    aiTasks: plan.counts.aiTasks,
    projectPools: { ...plan.counts.projectPools }
  }
}

function datasetChecks(counts, tenantId) {
  const flat = {
    ...Object.fromEntries(Object.entries(counts).filter(([, value]) => Number.isInteger(value))),
    ...Object.fromEntries(Object.entries(counts.projectPools)
      .map(([name, value]) => [`projectPools.${name}`, value]))
  }
  return Object.entries(flat).map(([field, minimum]) => ({
    tenantId, field,
    path: field.startsWith('projectPools.') ? '/project/base/page' : DATASET_PATHS[field],
    params: { pageNo: 1, pageSize: 1,
      ...(field.startsWith('projectPools.')
        ? { projectCode: POOL_PREFIXES[field.split('.')[1]] } : {}) },
    minimum,
    ...(field === 'productDocuments' ? { secondaryPath: '/project/product-outbound/page' } : {})
  }))
}

export function buildK6Artifacts({ plan, resources: resourceList, env = process.env }) {
  const resources = buildResourceIndex(plan, resourceList)
  const items = itemIndex(plan)
  const participantPassword = requireSecret(env, 'TRIAL_PARTICIPANT_PASSWORD')
  const controlPassword = requireSecret(env, 'TRIAL_CONTROL_PASSWORD')
  const accountPairs = plan.stages.accounts.items.map((item) => ({
    item, resource: resources.get(`accounts:${item.key}`)
  }))
  const participantTenantId = serverResource(resources, items, 'tenant:participant').id
  const controlTenantId = serverResource(resources, items, 'tenant:control').id
  const toAccount = ({ item, resource }, password, tenantId) => {
    const verified = resource.verification
    if (String(verified.username) !== item.username
        || String(verified.tenantId) !== String(tenantId)
        || String(verified.userId) !== String(resource.id)) {
      throw new Error(`accounts:${item.key} verification does not match the account plan`)
    }
    return { username: item.username, password, roleCode: item.roleCode,
      tenantId: positiveInteger(tenantId, 'account tenantId'), userId: resource.id }
  }
  const accounts = accountPairs.filter(({ item }) => !item.control)
    .map((pair) => toAccount(pair, participantPassword, participantTenantId))
  const controls = accountPairs.filter(({ item }) => item.control)
    .map((pair) => toAccount(pair, controlPassword, controlTenantId))
  const accountByKey = new Map(accountPairs.map(({ item, resource }) => [item.key,
    { ...toAccount({ item, resource }, item.control ? controlPassword : participantPassword,
      item.control ? controlTenantId : participantTenantId), key: item.key }]))
  const accountByUserId = new Map([...accountByKey.values()]
    .filter((account) => account.tenantId === participantTenantId)
    .map((account) => [String(account.userId), account]))
  const participantItems = plan.stages.accounts.items.filter((item) => !item.control)
  const destructiveOwnerUsernames = new Set(selectParticipantAccounts(accounts, 10)
    .map((account) => account.username))
  const projectForAccount = (item) => {
    const task = firstForOwner(plan, resources, 'processTasks', item.key)
    return { task, project: serverResource(resources, items, task.item.projectKey) }
  }
  const readFixture = (accountItem, stageName, extra = () => ({})) => {
    const account = accountByKey.get(accountItem.key)
    const { item, resource } = firstForOwner(plan, resources, stageName, accountItem.key)
    const projectId = item.projectKey ? serverResource(resources, items, item.projectKey).id
      : resource.verification.projectId
    return owned(account, participantTenantId, { id: resource.id, projectId, ...extra(item, resource) })
  }
  const projects = participantItems.map((item) => {
    const account = accountByKey.get(item.key)
    const { project } = projectForAccount(item)
    return owned(account, participantTenantId, { id: project.id, projectId: project.id })
  })
  const processTasks = participantItems.map((item) => {
    const account = accountByKey.get(item.key)
    const { task, project } = projectForAccount(item)
    return owned(account, participantTenantId, { id: task.resource.id, projectId: project.id })
  })
  const byRoles = (roles) => participantItems.filter((item) => roles.includes(item.roleCode))
  const destructiveByRoles = (roles) => byRoles(roles)
    .filter((item) => destructiveOwnerUsernames.has(item.username))
  const workReports = byRoles(['project_workshop_manager', 'project_workshop_stat', 'project_worker'])
    .map((item) => readFixture(item, 'workReports', () => ({ reportDate: '2026-07-29' })))
  const stockLedgers = byRoles(['project_dispatcher', 'project_workshop_stat'])
    .map((item) => readFixture(item, 'stockLedgers'))
  const costLedgers = byRoles(['project_leader', 'project_finance'])
    .map((item) => readFixture(item, 'costLedgers'))
  const materialRequisitions = byRoles(['project_purchase'])
    .map((item) => readFixture(item, 'materialRequisitions'))
  const costApplications = byRoles(['project_finance'])
    .map((item) => readFixture(item, 'costApplications'))
  const workReportDrafts = destructiveByRoles(['project_worker']).map((accountItem) => {
    const account = accountByKey.get(accountItem.key)
    const { item, resource } = firstForOwner(plan, resources, 'workReports', accountItem.key)
    const projectId = serverResource(resources, items, item.projectKey).id
    const processTaskId = serverResource(resources, items, item.processTaskKey).id
    return destructiveFixture({ field: 'workReportDrafts', account, tenantId: participantTenantId,
      runId: plan.runId, id: resource.id, projectId, processTaskId,
      payload: { processTaskId, reportDate: '2026-07-29', workHours: 1,
        progressPercent: 50, reportContent: `trial report ${account.username}`,
        customData: { trialRunId: plan.runId, trialTenantId: participantTenantId,
          trialProjectPool: 'isolated-destructive', trialOwnerUsername: account.username } } })
  })
  const handovers = byRoles(['project_dispatcher', 'project_workshop_manager'])
    .map((accountItem) => {
      const account = accountByKey.get(accountItem.key)
      const { item, resource } = firstForOwner(plan, resources, 'handovers', accountItem.key)
      return destructiveFixture({ field: 'handovers', account, tenantId: participantTenantId,
        runId: plan.runId, id: resource.id,
        projectId: serverResource(resources, items, item.projectKey).id,
        extra: { destructiveEnabled: destructiveOwnerUsernames.has(account.username) },
        payload: { id: resource.id } })
    })
  const acceptanceAccountItem = destructiveByRoles(['project_prod_admin'])[0]
  const acceptanceProjects = new Set()
  const destructiveAcceptanceKeys = new Set(plan.stages.acceptances.items.filter((item) => {
    if (item.ownerKey !== acceptanceAccountItem.key || acceptanceProjects.has(item.projectKey)) {
      return false
    }
    acceptanceProjects.add(item.projectKey)
    return true
  }).map((item) => item.key))
  const acceptanceDrafts = byRoles(['project_prod_admin', 'project_workshop_manager'])
    .map((accountItem) => {
    const account = accountByKey.get(accountItem.key)
    const { item, resource } = firstForOwner(plan, resources, 'acceptances', accountItem.key)
    const projectId = serverResource(resources, items, item.projectKey).id
    const processTaskId = serverResource(resources, items, item.processTaskKey).id
    return destructiveFixture({ field: 'acceptanceDrafts', account,
      tenantId: participantTenantId, runId: plan.runId, id: resource.id, projectId,
      processTaskId, extra: { destructiveEnabled: destructiveAcceptanceKeys.has(item.key) },
      payload: { acceptanceNo: `${plan.runId}-YS-${resource.id}`, projectId,
        batchQty: 1, acceptanceType: 'initial', acceptanceDate: '2026-07-29',
        qualifiedQty: 1, unqualifiedQty: 0,
        customData: { trialRunId: plan.runId, trialTenantId: participantTenantId,
          trialProjectPool: 'isolated-destructive', trialOwnerUsername: account.username } } })
  })
  const inventoryFixtures = (stageName, field) => destructiveByRoles(['project_dispatcher'])
    .map((accountItem) => {
      const account = accountByKey.get(accountItem.key)
      const { item, resource } = firstForOwner(plan, resources, stageName, accountItem.key)
      return destructiveFixture({ field, account, tenantId: participantTenantId,
        runId: plan.runId, id: resource.id,
        projectId: serverResource(resources, items, item.projectKey).id,
        extra: item.inboundNo ? { inboundNo: item.inboundNo } : {} })
    })
  const inboundDraftIds = inventoryFixtures('inbounds', 'inboundDraftIds')
  const outboundDraftIds = inventoryFixtures('outbounds', 'outboundDraftIds')
  const approvalTasks = plan.stages.bpmTodos.items.map((item) => {
    const resource = resources.get(`bpmTodos:${item.key}`)
    const evidence = resource.verification
    if (evidence.assigneeUserId === undefined || evidence.assigneeUserId === null) {
      throw new Error(`bpmTodos:${item.key} verification assigneeUserId is missing`)
    }
    const assigneeUserId = positiveInteger(evidence.assigneeUserId,
      `bpmTodos:${item.key} verification assigneeUserId`)
    const account = accountByUserId.get(String(assigneeUserId))
    if (!account) {
      throw new Error(`bpmTodos:${item.key} verification assigneeUserId has no verified account`)
    }
    const submitter = accountByKey.get(item.submitterKey)
    if (!submitter || String(evidence.startUserId) !== String(submitter.userId)) {
      throw new Error(`bpmTodos:${item.key} verification startUserId does not match submitter`)
    }
    const planApproval = serverResource(resources, items, item.planApprovalKey)
    if (String(evidence.processInstanceId)
        !== String(planApproval.verification.processInstanceId)) {
      throw new Error(`bpmTodos:${item.key} verification processInstanceId mismatch`)
    }
    if (evidence.status !== item.expectedStatus || evidence.status !== 1) {
      throw new Error(`bpmTodos:${item.key} verification status must be RUNNING (1)`)
    }
    if (evidence.endTime !== item.expectedEndTime || evidence.endTime !== null) {
      throw new Error(`bpmTodos:${item.key} verification endTime must be null`)
    }
    if (evidence.taskDefinitionKey !== item.expectedTaskDefinitionKey) {
      throw new Error(`bpmTodos:${item.key} verification taskDefinitionKey does not match planned node`)
    }
    const taskId = authoritativeIdentifier(evidence.taskId,
      `bpmTodos:${item.key} verification taskId`)
    if (String(taskId) !== String(resource.id)) {
      throw new Error(`bpmTodos:${item.key} verification taskId mismatch`)
    }
    if (!destructiveActionsForRole(account.roleCode).includes('approval_decide')) return null
    const projectId = serverResource(resources, items, item.projectKey).id
    return destructiveFixture({ field: 'approvalTasks', account, tenantId: participantTenantId,
      runId: plan.runId, id: taskId, actionId: taskId, projectId,
      processInstanceId: evidence.processInstanceId,
      extra: { taskId, destructiveEnabled: destructiveOwnerUsernames.has(account.username) },
      payload: { id: taskId } })
  }).filter(Boolean)
  const reportDefinitions = byRoles(['project_leader', 'project_prod_admin'])
    .map((accountItem, index) => {
      const account = accountByKey.get(accountItem.key)
      const { project } = projectForAccount(accountItem)
      const planItem = plan.stages.reportDefinitions.items[
        index % plan.stages.reportDefinitions.items.length]
      const resource = serverResource(resources, items, planItem.key)
      return owned(account, participantTenantId, {
        id: resource.id, projectId: project.id, code: planItem.code,
        payload: { reportCode: planItem.code }
      })
    })
  const attachments = byRoles(['project_workshop_stat', 'project_purchase'])
    .map((accountItem) => {
      const account = accountByKey.get(accountItem.key)
      const item = plan.stages.attachments.items.find((candidate) =>
        candidate.ownerKey === accountItem.key)
        || plan.stages.attachments.items.find((candidate) =>
          plan.stages.projects.items.find((project) => project.key === candidate.projectKey)
            ?.ownerDeptKey === accountItem.departmentKey)
      if (!item) {
        throw new Error(`attachments has no project-scoped fixture for ${accountItem.key}`)
      }
      const resource = resources.get(`attachments:${item.key}`)
      const projectId = serverResource(resources, items, item.projectKey).id
      if (!resource || String(resource.verification.projectId) !== String(projectId)) {
        throw new Error(`attachments:${item.key} project evidence mismatch`)
      }
      return owned(account, participantTenantId, {
        id: resource.id, projectId,
        objectCode: 'project_base', bizId: projectId,
        fileName: resource.verification.fileName, fileUrl: resource.verification.fileUrl,
        minimumBytes: positiveInteger(resource.verification.minimumBytes,
          'attachment minimumBytes'),
        allowedHosts: []
      })
    })
  const aiTasks = byRoles(['project_leader', 'project_prod_admin'])
    .map((item) => readFixture(item, 'aiTasks'))
  const knowledgeQueries = plan.stages.knowledgeQueries.items.map((item) => {
    const account = accountByKey.get(item.ownerKey)
    const resource = resources.get(`knowledgeQueries:${item.key}`)
    const evidence = resource.verification
    const allowedProjectId = serverResource(resources, items, item.projectKey).id
    const forbiddenProjectId = serverResource(resources, items, item.forbiddenProjectKey).id
    if (!['allowed', 'forbidden'].includes(evidence.expectation)
        || String(evidence.allowedProjectId) !== String(allowedProjectId)
        || String(evidence.forbiddenProjectId) !== String(forbiddenProjectId)
        || String(evidence.ownerUserId) !== String(account.userId)
        || typeof evidence.query !== 'string' || evidence.query.trim() === '') {
      throw new Error(`knowledgeQueries:${item.key} verification evidence mismatch`)
    }
    return owned(account, participantTenantId, {
      expectation: evidence.expectation, query: evidence.query,
      allowedProjectIds: [allowedProjectId], forbiddenProjectIds: [forbiddenProjectId], limit: 5
    })
  })
  const canarySpecs = [
    ['cross_tenant', 'project_dispatcher', 'project_dispatcher', 0,
      '/project/process-task/get'],
    ['cross_workshop', 'project_workshop_manager', 'project_leader', 0,
      '/project/process-task/get'],
    ['cross_department', 'project_workshop_stat', 'project_leader', 1,
      '/project/process-task/get'],
    ['unassigned_task', 'project_worker', 'project_leader', 2,
      '/project/process-task/get'],
    ['purchase_project', 'project_purchase', 'project_leader', 3,
      '/project/process-task/get'],
    ['finance_project', 'project_finance', 'project_prod_admin', 0,
      '/project/process-task/get'],
    ['cross_tenant_attachment', 'project_purchase', 'project_purchase', 1,
      '/project/attachment/list']
  ]
  const roleAccounts = (role) => accounts.filter((account) => account.roleCode === role)
  const permissionCanaries = canarySpecs.map((
    [type, deniedRole, verifierRole, verifierIndex, path]) => {
    const owner = type.startsWith('cross_tenant')
      ? controls.find((account) => account.roleCode === deniedRole)
      : roleAccounts(deniedRole)[0]
    const verifier = roleAccounts(verifierRole)[verifierIndex]
    const verifierItem = participantItems.find((item) => item.username === verifier.username)
    const target = type === 'cross_tenant_attachment'
      ? firstForOwner(plan, resources, 'attachments', verifierItem.key)
      : projectForAccount(verifierItem).task
    const projectId = target.item.projectKey
      ? serverResource(resources, items, target.item.projectKey).id : target.resource.verification.projectId
    if (target.item.ownerKey !== verifierItem.key
        || String(target.resource.verification.ownerUserId) !== String(verifier.userId)) {
      throw new Error(`permission canary target is not owned by verifier: ${type}`)
    }
    return {
      type, tenantId: participantTenantId, ownerUsername: owner.username,
      verifierUsername: verifier.username,
      targetTenantId: participantTenantId,
      targetOwnerUsername: verifier.username, targetOwnerUserId: verifier.userId,
      targetId: target.resource.id, targetProjectId: projectId,
      targetIdPath: 'id', targetProjectIdPath: 'projectId',
      targetOwnerUserIdPath: type === 'cross_tenant_attachment' ? 'uploadUserId' : 'ownerUserId',
      tenantProof: 'verifier_account',
      method: 'GET', path,
      ...(type === 'cross_tenant_attachment'
        ? { targetCollection: true, params: { objectCode: 'project_base', bizId: projectId } }
        : { params: { id: target.resource.id } })
    }
  })
  const reversalSource = outboundDraftIds[0]
  const reversalActions = [{ ...reversalSource, type: 'product_outbound',
    bizType: 'product_outbound', reason: `trial ${plan.runId}`,
    resultRead: { path: '/project/product-outbound/get', params: { id: reversalSource.id },
      fields: { id: 'id', projectId: 'projectId' } } }]
  const destructiveAcceptanceDrafts = acceptanceDrafts.filter((fixture) =>
    fixture.destructiveEnabled !== false)
  const allWrites = [...workReportDrafts, ...handovers, ...destructiveAcceptanceDrafts,
    ...inboundDraftIds, ...outboundDraftIds, ...approvalTasks]
    .filter((fixture) => fixture.destructiveEnabled !== false)
    .concat(reversalActions)
  const touchedProjectIds = [...new Set(allWrites.map((fixture) => fixture.projectId))]
  const touchedActionIds = [...new Set(allWrites.map((fixture) => fixture.actionId))]
  const consistencyRequiredActions = [
    { type: 'stock_balance', actionId: reversalSource.actionId },
    ...destructiveAcceptanceDrafts.map((fixture) =>
      ({ type: 'acceptance_capacity', actionId: fixture.actionId })),
    ...inboundDraftIds.map((fixture) => ({ type: 'duplicate_count', actionId: fixture.actionId }))
  ]
  const scopedCheck = (value) => ({ ...value, tenantId: participantTenantId })
  const consistencyChecks = [
    { type: 'stock_balance', path: '/project/stock-ledger/page', runId: plan.runId,
      touchedProjectIds: [reversalSource.projectId], touchedActionIds: [reversalSource.actionId],
      queries: [{ projectId: reversalSource.projectId, actionId: reversalSource.actionId,
        bizType: 'product_outbound', bizId: reversalSource.actionId }], invariant: 'ledger_arithmetic' },
    { type: 'reversal_link', path: '/project/stock-ledger/page', runId: plan.runId,
      touchedProjectIds: [reversalSource.projectId], touchedActionIds: [reversalSource.actionId],
      queries: [{ projectId: reversalSource.projectId, actionId: reversalSource.actionId,
        bizType: 'product_outbound', bizId: reversalSource.actionId }], invariant: 'reversal_link' },
    { type: 'acceptance_capacity', path: '/project/acceptance-record/get', runId: plan.runId,
      touchedProjectIds: [...new Set(destructiveAcceptanceDrafts.map((value) => value.projectId))],
      touchedActionIds: destructiveAcceptanceDrafts.map((value) => value.actionId),
      queries: destructiveAcceptanceDrafts.map((value) => ({ projectId: value.projectId,
        actionId: value.actionId, idFromResponse: true })), invariant: 'acceptance_quantity' },
    { type: 'duplicate_count', path: '/project/product-inbound/page', runId: plan.runId,
      touchedProjectIds: [...new Set(inboundDraftIds.map((value) => value.projectId))],
      touchedActionIds: inboundDraftIds.map((value) => value.actionId),
      queries: inboundDraftIds.map((value) => ({ projectId: value.projectId,
        actionId: value.actionId, inboundNo: value.inboundNo })), invariant: 'exactly_one' },
    { type: 'tenant_isolation', canaryType: 'cross_tenant', invariant: 'denied_no_data' }
  ].map(scopedCheck)
  const counts = datasetCounts(plan)
  return {
    accounts,
    controls,
    fixtures: {
      runId: plan.runId, tenantId: participantTenantId, projects, processTasks, workReports,
      stockLedgers, costLedgers, materialRequisitions, costApplications,
      workReportDrafts, handovers, acceptanceDrafts, inboundDraftIds, outboundDraftIds,
      approvalTasks, reportDefinitions, attachments, aiTasks, knowledgeQueries,
      permissionCanaries, reversalActions, consistencyChecks, consistencyRequiredActions,
      touchedProjectIds, touchedActionIds, datasetCounts: counts,
      datasetCountChecks: datasetChecks(counts, participantTenantId)
    }
  }
}
