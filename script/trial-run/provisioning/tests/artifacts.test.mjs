import assert from 'node:assert/strict'
import { execFile } from 'node:child_process'
import { createHash } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { mkdir, mkdtemp, readFile, rm, stat, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import test from 'node:test'
import { promisify } from 'node:util'

import {
  buildDestructiveOwnerPlans, selectParticipantAccounts, validateAccounts,
  validateControlAccounts, validateDestructiveFixtures, validateFixtureManifest,
  validateCanaryTarget, validatePermissionCanaries, validateReadFixtures
} from '../../lib/trial-contract.js'
import { resolveTemplate } from '../api-client.mjs'
import { buildK6Artifacts } from '../artifacts.mjs'
import { publishCompletedRun } from '../cli.mjs'
import { buildProvisioningPlan } from '../plan.mjs'
import { buildRepositoryContractReport } from '../repository-contract.mjs'
import { resolveMenuAncestorClosure } from '../menu-closure.mjs'
import { parseSeedMenuCatalog } from '../seed-role-matrix.mjs'
import { ExternalRunStore } from '../store.mjs'

const RUN_ID = 'trial-20260729abcd'
const WORKSPACE = resolve(import.meta.dirname, '../../../..')
const execFileAsync = promisify(execFile)
const SEED_MENU_ROWS = Object.values(parseSeedMenuCatalog(readFileSync(
  new URL('../../../../db/seed.sql', import.meta.url), 'utf8')))

function stableValue(value) {
  if (Array.isArray(value)) return value.map(stableValue)
  if (!value || typeof value !== 'object') return value
  return Object.fromEntries(Object.keys(value).sort()
    .map((key) => [key, stableValue(value[key])]))
}

async function persistCompletedState(store, plan, resources) {
  const revision = 1
  const previousDigest = null
  const stateDigest = createHash('sha256').update(JSON.stringify(stableValue({
    version: 1, runId: plan.runId, revision, previousDigest, resources
  }))).digest('hex')
  const completed = Object.fromEntries(resources.map((resource) =>
    [`${resource.stage}:${resource.key}`, { id: resource.id, created: resource.created }]))
  await store.saveCheckpoint({ version: 1, runId: plan.runId, revision, previousDigest,
    stateDigest, completed, resources })
  await store.saveManifest({ version: 1, runId: plan.runId, revision, previousDigest,
    stateDigest, resources })
}

function verifiedResources(plan, { bindCompletionFacts = true } = {}) {
  let id = 10_000
  const ids = new Map()
  const resources = []
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  const accountVerify = report.contract.stages.accounts.verify
  const evidenceFromContract = (operation, response, context) => {
    const valueAt = (source, path) => String(path).split('.')
      .reduce((value, part) => value?.[part], source)
    return {
      ...Object.fromEntries(Object.entries(operation.evidenceFields || {})
        .map(([name, path]) => [name, valueAt(response, path)])),
      ...Object.fromEntries(Object.entries(operation.evidenceContext || {})
        .map(([name, template]) => [name, resolveTemplate(template, context, {})]))
    }
  }
  const approvalAccountKeys = plan.stages.accounts.items
    .filter((item) => !item.control
      && ['project_purchase', 'project_finance'].includes(item.roleCode))
    .map((item) => item.key)
  const costWorkflowActors = {
    departmentApproval: plan.stages.accounts.items.find((item) => !item.control
      && item.roleCode === 'project_workshop_manager').key,
    productionApproval: plan.stages.accounts.items.find((item) => !item.control
      && item.roleCode === 'project_prod_admin').key,
    financeApproval: plan.stages.accounts.items.find((item) => !item.control
      && item.roleCode === 'project_finance').key
  }
  let bpmTodoIndex = 0
  for (const stageName of plan.order) {
    for (const item of plan.stages[stageName].items) {
      id += 1
      ids.set(item.key, id)
      let verification = { id }
      let reconcile
      if (stageName === 'roles') {
        verification.name = item.name
        verification.code = item.code
        verification.sort = 10
        verification.status = 0
        verification.dataScope = item.dataScope
        verification.dataScopeDeptIds = [...item.dataScopeDeptIds]
        const menuIds = resolveMenuAncestorClosure(SEED_MENU_ROWS,
          item.permissionMenuIds, `roles:${item.code}:fixture`)
        reconcile = {
          assignRoleMenu: { completed: true, resolved: { menuIds } },
          verifyRoleMenu: { completed: true, evidence: { menuIds } },
          assignRoleDataScope: { completed: true },
          verifyRoleDataScope: { completed: true, evidence: {
            dataScope: item.dataScope, dataScopeDeptIds: [...item.dataScopeDeptIds]
          } }
        }
      }
      if (stageName === 'accounts') {
        const tenantId = ids.get(item.tenantKey)
        verification = evidenceFromContract(accountVerify, {
          id, username: item.username, nickname: item.name,
          deptId: ids.get(item.departmentKey), mobile: item.mobile, status: 0
        }, { item, tenantId, resolved: {} })
      }
      if (item.projectKey) verification.projectId = ids.get(item.projectKey)
      if (item.processTaskKey) verification.processTaskId = ids.get(item.processTaskKey)
      if (item.contractKey) verification.contractId = ids.get(item.contractKey)
      if (item.planApprovalKey) verification.planApprovalId = ids.get(item.planApprovalKey)
      if (item.materialKey) verification.materialId = ids.get(item.materialKey)
      if (item.costApplicationKey) verification.costApplicationId = ids.get(item.costApplicationKey)
      if (item.sourceDocumentKey) verification.sourceDocumentId = ids.get(item.sourceDocumentKey)
      if (item.ownerKey) verification.ownerUserId = ids.get(item.ownerKey)
      if (stageName === 'projects') {
        verification.projectCode = item.code
        verification.projectName = item.name
        verification.ownerDeptId = ids.get(item.ownerDeptKey)
        verification.status = item.desiredStatus
      }
      if (stageName === 'contracts') {
        verification.contractNo = item.contractNo
        verification.status = 'active'
        verification.remark = `O13 ${plan.runId}`
        verification.projectIds = [ids.get(item.projectKey)]
      }
      if (stageName === 'deliverySignoffs') {
        verification.signoffNo = item.signoffNo
        verification.outboundId = ids.get(item.outboundKey)
      }
      if (item.expectedStatus !== undefined) verification.status = item.expectedStatus
      if (stageName === 'workReports') {
        verification.requestId = item.requestId
        verification.status = 'normal'
      }
      if (stageName === 'projectCompletion') verification.status = item.expectedStatus
      if (stageName === 'projectCompletion') {
        const project = resources.find((entry) => entry.key === item.projectKey)
        verification.ownerDeptId = project.verification.ownerDeptId
      }
      if (stageName === 'bpmTodos') {
        verification.taskId = id
        verification.processInstanceId = `pi-${ids.get(item.planApprovalKey)}`
        verification.taskDefinitionKey = item.expectedTaskDefinitionKey
        verification.assigneeUserId = ids.get(
          approvalAccountKeys[bpmTodoIndex % approvalAccountKeys.length])
        verification.startUserId = ids.get(item.submitterKey)
        verification.status = 1
        verification.endTime = null
        bpmTodoIndex += 1
      }
      if (stageName === 'planApprovals') {
        verification.planNo = item.planNo
        verification.status = item.expectedStatus
        verification.processInstanceId = `pi-${id}`
        verification.applicantUserId = ids.get(item.submitterKey)
        const submitter = plan.stages.accounts.items
          .find((account) => account.key === item.submitterKey)
        verification.applicantDeptId = ids.get(submitter.departmentKey)
      }
      let workflow
      if (stageName === 'costApplications') {
        verification.applyNo = item.applyNo
        verification.applicantUserId = ids.get(item.ownerKey)
        verification.applicantDeptId = ids.get(item.applicantDeptKey)
        verification.costType = item.costType
        verification.amount = item.amount
        verification.occurDate = item.occurDate
        verification.description = item.description
        verification.approvalStatus = item.expectedStatus
        verification.processInstanceId = item.workflow ? `cost-pi-${id}` : null
        if (item.workflow) {
          workflow = { completed: true, processInstanceId: verification.processInstanceId,
            submitted: true, steps: Object.fromEntries(item.workflow.steps.map((step, index) => {
              const actorResourceKey = costWorkflowActors[step.name]
              return [step.name, { completed: true, taskId: `cost-task-${id}-${index + 1}`,
                taskDefinitionKey: step.taskDefinitionKey,
                assigneeUserId: ids.get(actorResourceKey), actorResourceKey }]
            })) }
        }
      }
      if (stageName === 'costLedgers') {
        verification.sourceId = ids.get(item.costApplicationKey)
        verification.sourceType = item.sourceType
        verification.costType = item.costType
        verification.amount = item.amount
        verification.occurDate = item.occurDate
        verification.remark = item.remark
      }
      if (stageName === 'attachments') {
        verification.fileName = item.fileName
        verification.fileUrl = `/admin-api/project/attachment/download/${id}`
        verification.minimumBytes = 1
      }
      if (stageName === 'reportDefinitions') verification.reportCode = item.code
      if (stageName === 'knowledgeQueries') {
        verification.query = item.query
        verification.expectation = item.expectation
        verification.allowedProjectId = ids.get(item.projectKey)
        verification.forbiddenProjectId = ids.get(item.forbiddenProjectKey)
        verification.ownerUserId = ids.get(item.ownerKey)
      }
      const verifyContract = report.contract.stages[stageName]?.verify
      if (item.tenantKey
          && Object.hasOwn(verifyContract?.evidenceContext || {}, 'tenantId')) {
        verification.tenantId = ids.get(item.tenantKey)
      }
      const contractEvidence = new Set([
        'id', ...Object.keys(verifyContract?.evidenceFields || {}),
        ...Object.keys(verifyContract?.setEvidenceFields || {}),
        ...Object.keys(verifyContract?.evidenceContext || {})
      ])
      verification = Object.fromEntries(Object.entries(verification)
        .filter(([name]) => contractEvidence.has(name)))
      resources.push({ stage: stageName, key: item.key, id, created: true, verification,
        ...(item.tenantKey ? { tenantId: ids.get(item.tenantKey) } : {}),
        ...(item.ownerKey ? { ownerKey: item.ownerKey } : {}),
        ...(reconcile ? { reconcile } : {}),
        ...(stageName === 'projectCompletion'
          ? { transitions: { complete: { completed: true } } } : {}),
        ...(workflow ? { workflow } : {}) })
    }
  }
  if (bindCompletionFacts) {
    for (const completion of plan.stages.projectCompletion.items) {
      completion.blockers = []
      completion.runnable = true
    }
  }
  return resources
}

test('project, contract, role and completion artifacts reject forged approved-decision evidence', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const env = { TRIAL_PARTICIPANT_PASSWORD: 'participant1',
    TRIAL_CONTROL_PASSWORD: 'control123' }
  const cases = [{
    stage: 'projects', mutate: (entry) => { entry.verification.ownerDeptId = 999_999 },
    error: /projects:.*ownerDeptId mismatch/
  }, {
    stage: 'contracts', mutate: (entry) => { entry.verification.projectIds = [] },
    error: /contracts:.*projectIds/
  }, {
    stage: 'roles', mutate: (entry) => { entry.reconcile.verifyRoleMenu.evidence.menuIds = [] },
    error: /roles:.*menuIds/
  }, {
    stage: 'projectCompletion', mutate: (entry) => { entry.verification.status = 'warranty' },
    error: /projectCompletion:.*status/
  }, {
    stage: 'projectCompletion', mutate: (entry) => { entry.verification.ownerDeptId = 999_999 },
    error: /projectCompletion:.*ownerDeptId/
  }, {
    stage: 'projectCompletion', mutate: (entry) => { delete entry.transitions.complete },
    error: /projectCompletion:.*complete transition/
  }]

  for (const scenario of cases) {
    const resources = verifiedResources(plan)
    scenario.mutate(resources.find((entry) => entry.stage === scenario.stage))
    assert.throws(() => buildK6Artifacts({ plan, resources, env }), scenario.error)
  }
})

test('artifact construction accepts a project already advanced beyond its desired opened state', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  for (const project of resources.filter((entry) => entry.stage === 'projects')) {
    project.verification.status = 'warranty'
  }

  assert.doesNotThrow(() => buildK6Artifacts({ plan, resources, env: {
    TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123'
  } }))
})

test('artifact construction accepts Spring LocalDate array evidence', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  for (const stageName of ['costApplications', 'costLedgers']) {
    const resource = resources.find((entry) => entry.stage === stageName)
    resource.verification.occurDate = resource.verification.occurDate
      .split('-').map(Number)
  }

  assert.doesNotThrow(() => buildK6Artifacts({ plan, resources, env: {
    TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123'
  } }))
})

test('artifact construction compares monetary evidence by numeric value', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  for (const stageName of ['costApplications', 'costLedgers']) {
    const resource = resources.find((entry) => entry.stage === stageName)
    resource.verification.amount = Number(resource.verification.amount)
  }

  assert.doesNotThrow(() => buildK6Artifacts({ plan, resources, env: {
    TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123'
  } }))
})

test('role artifact fixtures use the exact seed menu parent closure', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  for (const item of plan.stages.roles.items) {
    const resource = resources.find((entry) => entry.stage === 'roles'
      && entry.key === item.key)
    const expected = resolveMenuAncestorClosure(SEED_MENU_ROWS,
      item.permissionMenuIds, `roles:${item.code}:expected`)
    assert.deepEqual(resource.reconcile.assignRoleMenu.resolved.menuIds, expected)
    assert.deepEqual(resource.reconcile.verifyRoleMenu.evidence.menuIds, expected)
  }
})

test('artifact construction refuses a blocked completion plan without same-project fact closure', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  plan.stages.projectCompletion.items[0].runnable = false
  plan.stages.projectCompletion.items[0].blockers = [{
    reason: 'same-project facts are incomplete'
  }]
  const resources = verifiedResources(plan, { bindCompletionFacts: false })
  assert.throws(() => buildK6Artifacts({ plan, resources, env: {
    TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123'
  } }), /projectCompletion:.*blocked.*same-project/)
})

test('artifact construction rejects a completion fact that references another project', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  const completion = plan.stages.projectCompletion.items[0]
  const processFact = completion.requiredFacts.find((fact) => fact.name === 'processTasks')
  processFact.keys[0] = plan.stages.processTasks.items.find((item) =>
    item.projectKey !== completion.projectKey).key
  assert.throws(() => buildK6Artifacts({ plan, resources, env: {
    TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123'
  } }), /projectCompletion:.*processTasks.*same-project|must reference the same project/)
})

test('artifact completion tenant context must match its persisted source project tenant', () => {
  for (const mutate of [
    (completion) => { completion.tenantId += 1 },
    (_completion, project) => { project.tenantId += 1 }
  ]) {
    const plan = buildProvisioningPlan({ runId: RUN_ID })
    const resources = verifiedResources(plan)
    const completionItem = plan.stages.projectCompletion.items[0]
    const completion = resources.find((entry) => entry.stage === 'projectCompletion'
      && entry.key === completionItem.key)
    const project = resources.find((entry) => entry.stage === 'projects'
      && entry.key === completionItem.projectKey)
    assert.equal('tenantId' in completion.verification, false)
    mutate(completion, project)
    assert.throws(() => buildK6Artifacts({ plan, resources, env: {
      TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123'
    } }), /projectCompletion:.*source project tenant context mismatch/)
  }
})

function projectStageVerification(resources, report, stageName) {
  const verify = report.contract.stages[stageName].verify
  const allowed = new Set([
    'id', ...Object.keys(verify.evidenceFields || {}),
    ...Object.keys(verify.evidenceContext || {})
  ])
  return resources.map((entry) => entry.stage === stageName ? {
    ...entry,
    verification: Object.fromEntries(Object.entries(entry.verification)
      .filter(([name]) => allowed.has(name)))
  } : entry)
}

function assertCompleteArtifacts(plan, resources, env) {
  const artifacts = buildK6Artifacts({ plan, resources, env })
  validateFixtureManifest(artifacts.fixtures, RUN_ID)
  validateReadFixtures(artifacts.fixtures, artifacts.accounts)
  validateDestructiveFixtures(artifacts.fixtures, artifacts.accounts, 100, RUN_ID)
  const minimumAccounts = selectParticipantAccounts(artifacts.accounts, 10)
  const minimumUsernames = new Set(minimumAccounts.map((account) => account.username))
  const executableFixtures = [
    'workReportDrafts', 'handovers', 'acceptanceDrafts',
    'inboundDraftIds', 'outboundDraftIds', 'approvalTasks'
  ].flatMap((field) => artifacts.fixtures[field])
    .filter((fixture) => fixture.destructiveEnabled !== false)
  assert.ok(executableFixtures.every((fixture) => minimumUsernames.has(fixture.ownerUsername)),
    'every executable destructive fixture owner must be selected by normal-10')
  for (const targetVus of [10, 20, 50, 100]) {
    const selected = selectParticipantAccounts(artifacts.accounts, targetVus)
    validateDestructiveFixtures(artifacts.fixtures, selected, targetVus, RUN_ID)
    const plans = buildDestructiveOwnerPlans(artifacts.fixtures, selected, artifacts.accounts)
    const workItems = plans.flatMap((plan) => plan.workItems)
    assert.equal(workItems.length, executableFixtures.length,
      `${targetVus} VU profile must consume every executable destructive fixture`)
    assert.deepEqual(new Set(workItems.map((item) => item.fixture)),
      new Set(executableFixtures))
    assert.equal(new Set(workItems.map((item) => item.fixture)).size, workItems.length,
      `${targetVus} VU fixtures must not be shared`)
  }
}

test('verified API resources produce k6-consumable accounts, controls and fixtures', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const artifacts = buildK6Artifacts({
    plan,
    resources: verifiedResources(plan),
    env: { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' }
  })

  assert.equal(artifacts.accounts.length, 100)
  assert.equal(artifacts.controls.length, 8)
  validateAccounts(artifacts.accounts)
  validateControlAccounts(artifacts.controls, artifacts.accounts[0].tenantId)
  validateFixtureManifest(artifacts.fixtures, RUN_ID)
  validateReadFixtures(artifacts.fixtures, artifacts.accounts)
  validatePermissionCanaries(artifacts.fixtures.permissionCanaries,
    artifacts.accounts, artifacts.controls)
  for (const canary of artifacts.fixtures.permissionCanaries) {
    const verifier = artifacts.accounts.find((account) =>
      account.username === canary.verifierUsername)
    const denied = [...artifacts.accounts, ...artifacts.controls].find((account) =>
      account.username === canary.ownerUsername)
    assert.ok(verifier, `${canary.type} verifier must be a participant`)
    assert.ok(denied, `${canary.type} denied account must exist`)
    assert.notEqual(denied.username, verifier.username)
    assert.equal(canary.targetOwnerUsername, verifier.username)
    assert.equal(canary.targetOwnerUserId, verifier.userId)
    assert.equal(canary.targetTenantId, artifacts.fixtures.tenantId)
    assert.equal(canary.targetOwnerUserIdPath,
      canary.type === 'cross_tenant_attachment' ? 'uploadUserId' : 'ownerUserId')
    assert.equal(validateCanaryTarget(canary, verifier, canary.targetCollection ? [{
      id: canary.targetId, projectId: canary.targetProjectId,
      uploadUserId: verifier.userId
    }] : {
      id: canary.targetId, projectId: canary.targetProjectId,
      ownerUserId: verifier.userId
    }), true)
  }
  validateDestructiveFixtures(artifacts.fixtures, artifacts.accounts, 100, RUN_ID)
  assert.ok(artifacts.fixtures.reportDefinitions.length >= 8)
  assert.equal(new Set(artifacts.fixtures.reportDefinitions.map((value) => value.code)).size, 8)
  assert.ok(artifacts.fixtures.attachments.length >= 8)
  assert.ok(artifacts.fixtures.attachments.every((value) => value.id >= 10_000))
  assert.equal(artifacts.fixtures.datasetCounts.costLedgers, 40)
  assert.ok(artifacts.fixtures.datasetCountChecks.some((check) =>
    check.field === 'costLedgers' && check.minimum === 40
      && check.path === '/project/cost-ledger/page'))
})

test('artifact construction rejects missing stages, unverified IDs and absent runtime credentials', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  const env = { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' }

  assert.throws(() => buildK6Artifacts({ plan, resources: resources.filter((entry) =>
    entry.stage !== 'contracts'), env }), /contracts.*incomplete/)
  assert.throws(() => buildK6Artifacts({ plan, resources: resources.map((entry, index) =>
    index === 0 ? { ...entry, verification: { id: entry.id + 1 } } : entry), env }),
  /verification.*id mismatch/)
  assert.throws(() => buildK6Artifacts({ plan, resources: resources.map((entry) =>
    entry.stage === 'processTasks' && entry.key.endsWith('0001')
      ? { ...entry, verification: { ...entry.verification,
        projectId: entry.verification.projectId + 1 } } : entry), env }),
  /verification projectId mismatch/)
  assert.throws(() => buildK6Artifacts({ plan, resources: resources.map((entry) =>
    entry.stage === 'reportDefinitions' && entry.key.endsWith('project-progress')
      ? { ...entry, verification: { ...entry.verification, reportCode: 'fabricated-report' } }
      : entry), env }), /reportDefinitions.*reportCode mismatch/)
  assert.throws(() => buildK6Artifacts({ plan, resources, env: {} }),
    /TRIAL_PARTICIPANT_PASSWORD/)
})

test('inventory contract evidence is sufficient for complete k6 artifacts', async (t) => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  const env = { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' }
  const resources = verifiedResources(plan)

  for (const stageName of ['inbounds', 'outbounds', 'stockLedgers']) {
    await t.test(stageName, () => {
      assertCompleteArtifacts(plan,
        projectStageVerification(resources, report, stageName), env)
    })
  }
})

test('inventory artifact evidence fails loudly without owner or source identity', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  const env = { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' }

  assert.throws(() => buildK6Artifacts({ plan, resources: resources.map((entry) =>
    entry.stage === 'inbounds' && entry.key.endsWith('0001')
      ? { ...entry, verification: { ...entry.verification, ownerUserId: undefined } }
      : entry), env }), /inbounds:.*verification ownerUserId mismatch/)
  assert.throws(() => buildK6Artifacts({ plan, resources: resources.map((entry) =>
    entry.stage === 'stockLedgers' && entry.key.endsWith('0001')
      ? { ...entry, verification: { ...entry.verification, sourceDocumentId: undefined } }
      : entry), env }), /stockLedgers:.*verification sourceDocumentId mismatch/)
})

test('cost workflow and derived ledger artifacts require authoritative completion evidence', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  const env = { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' }

  assertCompleteArtifacts(plan, resources, env)
  assert.throws(() => buildK6Artifacts({ plan, resources: resources.map((entry) =>
    entry.stage === 'costApplications' && entry.key.endsWith('0001')
      ? { ...entry, workflow: { ...entry.workflow, completed: false } } : entry), env }),
  /costApplications:.*workflow evidence is incomplete/)
  assert.throws(() => buildK6Artifacts({ plan, resources: resources.map((entry) =>
    entry.stage === 'costApplications' && entry.key.endsWith('0001')
      ? { ...entry, verification: { ...entry.verification, processInstanceId: 'wrong' } }
      : entry), env }), /costApplications:.*workflow evidence is incomplete/)
  assert.throws(() => buildK6Artifacts({ plan, resources: resources.map((entry) =>
    entry.stage === 'costLedgers' && entry.key.endsWith('0001')
      ? { ...entry, verification: { ...entry.verification, amount: '999.00' } } : entry), env }),
  /costLedgers:.*derived ledger/)
})

test('artifact construction preserves authoritative string BPM task IDs', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  let replaced = false
  const resources = verifiedResources(plan).map((entry) => {
    if (!replaced && entry.stage === 'bpmTodos') {
      replaced = true
      return { ...entry, id: 'real-task-701', verification: {
        ...entry.verification, id: 'real-task-701', taskId: 'real-task-701'
      } }
    }
    return entry
  })
  const artifacts = buildK6Artifacts({ plan, resources,
    env: { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' } })

  assert.ok(artifacts.fixtures.approvalTasks
    .some((fixture) => fixture.taskId === 'real-task-701'))
})

test('approval fixtures are owned by the verified BPM assignee, not a planned owner', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  const accounts = resources.filter((entry) => entry.stage === 'accounts')
  const eligible = plan.stages.accounts.items
    .filter((item) => !item.control
      && ['project_purchase', 'project_finance'].includes(item.roleCode))
  const reassignedItem = eligible.find((item) => item.roleCode === 'project_finance')
  const reassigned = accounts.find((entry) => entry.key === reassignedItem.key)
  const firstTodo = resources.find((entry) => entry.stage === 'bpmTodos')
  firstTodo.verification.assigneeUserId = reassigned.id

  const artifacts = buildK6Artifacts({ plan, resources,
    env: { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' } })
  const fixture = artifacts.fixtures.approvalTasks
    .find((entry) => entry.taskId === firstTodo.verification.taskId)

  assert.equal(fixture.ownerUserId, reassigned.id)
  assert.equal(fixture.ownerUsername, reassignedItem.username)
})

test('approval artifact construction fails closed for missing or unknown BPM assignees', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const env = { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' }
  const mutateFirstTodo = (assigneeUserId) => verifiedResources(plan).map((entry) =>
    entry.stage === 'bpmTodos' && entry.key.endsWith('0001')
      ? { ...entry, verification: { ...entry.verification, assigneeUserId } } : entry)

  assert.throws(() => buildK6Artifacts({ plan,
    resources: mutateFirstTodo(undefined), env }), /bpmTodos:.*assigneeUserId.*missing/)
  assert.throws(() => buildK6Artifacts({ plan,
    resources: mutateFirstTodo(9_999_999), env }), /bpmTodos:.*assigneeUserId.*account/)
})

test('approval artifacts reject completed status and the wrong BPMN task node', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const env = { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' }
  const mutateFirstTodo = (patch) => verifiedResources(plan).map((entry) =>
    entry.stage === 'bpmTodos' && entry.key.endsWith('0001')
      ? { ...entry, verification: { ...entry.verification, ...patch } } : entry)

  assert.throws(() => buildK6Artifacts({ plan,
    resources: mutateFirstTodo({ status: 2 }), env }), /bpmTodos:.*status.*RUNNING/)
  assert.throws(() => buildK6Artifacts({ plan,
    resources: mutateFirstTodo({ endTime: '2026-07-29T10:00:00' }), env }),
  /bpmTodos:.*endTime.*null/)
  assert.throws(() => buildK6Artifacts({ plan,
    resources: mutateFirstTodo({ taskDefinitionKey: 'plan_finance' }), env }),
  /bpmTodos:.*taskDefinitionKey.*planned/)
})

test('approval artifacts honestly omit accounts with no actual BPM task', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  const eligible = plan.stages.accounts.items.filter((item) => !item.control
    && ['project_purchase', 'project_finance'].includes(item.roleCode))
  const firstEligibleKey = eligible[0].key
  const firstEligibleId = resources.find((entry) => entry.stage === 'accounts'
    && entry.key === firstEligibleKey).id
  const collapsed = resources.map((entry) => entry.stage === 'bpmTodos'
    ? { ...entry, verification: { ...entry.verification, assigneeUserId: firstEligibleId } }
    : entry)

  const artifacts = buildK6Artifacts({ plan, resources: collapsed,
    env: { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' } })

  assert.equal(artifacts.fixtures.approvalTasks.length, plan.counts.bpmTodos)
  assert.ok(artifacts.fixtures.approvalTasks
    .every((fixture) => fixture.ownerUserId === firstEligibleId))
  assert.equal(artifacts.fixtures.approvalTasks
    .some((fixture) => fixture.ownerUsername === eligible[1].username), false)
})

test('responsible BPM tasks assigned to prod admin do not become unauthorized fixtures', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan)
  const prodAdmin = plan.stages.accounts.items
    .find((item) => !item.control && item.roleCode === 'project_prod_admin')
  const prodAdminResource = resources.find((entry) => entry.stage === 'accounts'
    && entry.key === prodAdmin.key)
  const responsibleItem = plan.stages.planApprovals.items
    .find((item) => item.planType === 'responsible')
  const responsibleTodo = plan.stages.bpmTodos.items
    .find((item) => item.planApprovalKey === responsibleItem.key)
  const reassigned = resources.map((entry) => entry.stage === 'bpmTodos'
    && entry.key === responsibleTodo.key
    ? { ...entry, verification: {
      ...entry.verification, assigneeUserId: prodAdminResource.id
    } } : entry)

  const artifacts = buildK6Artifacts({ plan, resources: reassigned,
    env: { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' } })

  assert.ok(reassigned.some((entry) => entry.stage === 'bpmTodos'
    && entry.key === responsibleTodo.key
    && entry.verification.assigneeUserId === prodAdminResource.id))
  assert.equal(artifacts.fixtures.approvalTasks
    .some((fixture) => fixture.taskId === resources.find((entry) =>
      entry.stage === 'bpmTodos' && entry.key === responsibleTodo.key).verification.taskId), false)
  const allowedUserIds = new Set(plan.stages.accounts.items
    .filter((item) => !item.control
      && ['project_purchase', 'project_finance'].includes(item.roleCode))
    .map((item) => resources.find((entry) => entry.stage === 'accounts'
      && entry.key === item.key).id))
  assert.ok(artifacts.fixtures.approvalTasks
    .some((fixture) => allowedUserIds.has(fixture.ownerUserId)))
})

test('knowledge fixtures consume verified API evidence rather than plan-only values', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const resources = verifiedResources(plan).map((entry) => entry.stage === 'knowledgeQueries'
    && entry.key.endsWith('0001') ? { ...entry, verification: {
      ...entry.verification, query: 'verified knowledge query'
    } } : entry)
  const artifacts = buildK6Artifacts({ plan, resources,
    env: { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' } })

  assert.equal(artifacts.fixtures.knowledgeQueries[0].query, 'verified knowledge query')
})

async function assertPrivatePublication(paths) {
  if (process.platform !== 'win32') {
    for (const path of paths) {
      const metadata = await stat(path)
      assert.equal(metadata.mode & 0o777, metadata.isDirectory() ? 0o700 : 0o600,
        `private permissions for ${path}`)
    }
    return
  }
  const script = [
    '$current = [System.Security.Principal.WindowsIdentity]::GetCurrent().User.Value',
    '$paths = ConvertFrom-Json $env:O13_ACL_PATHS',
    '$results = foreach ($path in $paths) {',
    '  $item = Get-Item -LiteralPath $path',
    '  if ($item.PSIsContainer) {',
    '    $acl = [System.IO.FileSystemAclExtensions]::GetAccessControl([System.IO.DirectoryInfo]::new($path))',
    '  } else {',
    '    $acl = [System.IO.FileSystemAclExtensions]::GetAccessControl([System.IO.FileInfo]::new($path))',
    '  }',
    '  $rules = @($acl.GetAccessRules($true, $true, [System.Security.Principal.SecurityIdentifier]) | ForEach-Object {',
    '    [pscustomobject]@{ sid = $_.IdentityReference.Value; type = $_.AccessControlType.ToString(); inherited = $_.IsInherited; rights = $_.FileSystemRights.ToString() }',
    '  })',
    '  [pscustomobject]@{ path = $path; protected = $acl.AreAccessRulesProtected; rules = $rules }',
    '}',
    '[pscustomobject]@{ current = $current; results = @($results) } | ConvertTo-Json -Depth 5 -Compress'
  ].join('; ')
  const { stdout } = await execFileAsync('pwsh.exe', [
    '-NoProfile', '-NonInteractive', '-Command', script
  ], { env: { ...process.env, O13_ACL_PATHS: JSON.stringify(paths) } })
  const acl = JSON.parse(stdout)
  assert.equal(acl.results.length, paths.length)
  for (const result of acl.results) {
    assert.equal(result.protected, true, `protected ACL for ${result.path}`)
    assert.equal(result.rules.length, 1, `single ACL rule for ${result.path}`)
    assert.equal(result.rules[0].sid, acl.current, `current-user ACL for ${result.path}`)
    assert.equal(result.rules[0].type, 'Allow', `allow ACL for ${result.path}`)
    assert.equal(result.rules[0].inherited, false, `explicit ACL for ${result.path}`)
    assert.match(result.rules[0].rights, /FullControl/, `full-control ACL for ${result.path}`)
  }
}

test('external store atomically publishes k6 artifacts outside the repository', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-artifacts-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const artifacts = buildK6Artifacts({
    plan,
    resources: verifiedResources(plan),
    env: { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' }
  })

  const published = await store.publishK6Artifacts(artifacts)

  assert.equal(published.files.length, 3)
  assert.ok(published.files.every((file) => file.startsWith('artifacts/')))
  assert.equal(JSON.parse(await readFile(join(rootDir, RUN_ID, published.files[0]), 'utf8')).length, 100)
  assert.equal(JSON.parse(await readFile(join(rootDir, RUN_ID, published.files[1]), 'utf8')).length, 8)
  assert.equal(JSON.parse(await readFile(join(rootDir, RUN_ID, published.files[2]), 'utf8')).runId,
    RUN_ID)
  const pointer = JSON.parse(await readFile(join(rootDir, RUN_ID, 'artifacts-current.json'), 'utf8'))
  assert.deepEqual(pointer.files, published.files)
  const artifactRoot = join(rootDir, RUN_ID, 'artifacts')
  const publicationDir = join(artifactRoot, published.publicationId)
  await assertPrivatePublication([
    artifactRoot,
    publicationDir,
    ...published.files.map((file) => join(rootDir, RUN_ID, file)),
    join(rootDir, RUN_ID, 'artifacts-current.json')
  ])
  await assert.rejects(readFile(join(rootDir, RUN_ID, 'accounts.json'), 'utf8'),
    (error) => error.code === 'ENOENT')
})

test('external store public digest cannot validate password guesses offline', async (t) => {
  const firstRoot = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-digest-first-'))
  const secondRoot = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-digest-second-'))
  t.after(() => Promise.all([firstRoot, secondRoot]
    .map((root) => rm(root, { recursive: true, force: true }))))
  const firstStore = new ExternalRunStore({
    rootDir: firstRoot, workspaceRoot: WORKSPACE, runId: RUN_ID
  })
  const secondStore = new ExternalRunStore({
    rootDir: secondRoot, workspaceRoot: WORKSPACE, runId: RUN_ID
  })
  const firstArtifacts = {
    accounts: [{ username: 'participant', password: 'participant1' }],
    controls: [{ username: 'control', password: 'control123' }],
    fixtures: { runId: RUN_ID }
  }
  const guessedArtifacts = {
    accounts: [{ username: 'participant', password: 'wrong-guess' }],
    controls: [{ username: 'control', password: 'other-guess' }],
    fixtures: { runId: RUN_ID }
  }

  const first = await firstStore.publishK6Artifacts(firstArtifacts)
  const guessed = await secondStore.publishK6Artifacts(guessedArtifacts)

  assert.match(first.digest, /^[a-f0-9]{64}$/)
  assert.equal(first.digest, guessed.digest)
  assert.equal(first.publicationId, guessed.publicationId)
  const pointerPath = join(firstRoot, RUN_ID, 'artifacts-current.json')
  const previousPointer = await readFile(pointerPath, 'utf8')
  await assert.rejects(firstStore.publishK6Artifacts(guessedArtifacts),
    /cannot publish k6 artifact set:.*content mismatch/i)
  assert.equal(await readFile(pointerPath, 'utf8'), previousPointer)
})

function publicationPayloads(artifacts) {
  return {
    'accounts.json': `${JSON.stringify(artifacts.accounts, null, 2)}\n`,
    'controls.json': `${JSON.stringify(artifacts.controls, null, 2)}\n`,
    'fixtures.json': `${JSON.stringify(artifacts.fixtures, null, 2)}\n`
  }
}

function publicationDigest(artifacts) {
  return createHash('sha256')
    .update(Object.values(publicationPayloads(artifacts)).join('\u0000')).digest('hex')
}

async function writePublicationDirectory(rootDir, artifacts, mutate = async () => {}) {
  const digest = publicationDigest(artifacts)
  const publicationDir = join(rootDir, RUN_ID, 'artifacts', digest.slice(0, 20))
  await mkdir(publicationDir, { recursive: true })
  await Promise.all(Object.entries(publicationPayloads(artifacts)).map(([name, payload]) =>
    writeFile(join(publicationDir, name), payload, 'utf8')))
  await mutate(publicationDir)
  return { digest, publicationDir }
}

test('external store validates an existing complete publication before moving current', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-publication-recovery-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const previous = { accounts: [{ id: 1 }], controls: [], fixtures: { runId: RUN_ID } }
  const recovered = { accounts: [{ id: 2 }], controls: [], fixtures: { runId: RUN_ID } }
  await store.publishK6Artifacts(previous)
  const expected = await writePublicationDirectory(rootDir, recovered)

  const result = await store.publishK6Artifacts(recovered)
  const pointer = JSON.parse(await readFile(
    join(rootDir, RUN_ID, 'artifacts-current.json'), 'utf8'))

  assert.equal(result.digest, expected.digest)
  assert.equal(pointer.digest, expected.digest)
})

test('external store fails closed for corrupt existing publication sets', async (t) => {
  const cases = [
    ['tampered content', async (directory) =>
      writeFile(join(directory, 'accounts.json'), '[{"id":999}]\n', 'utf8')],
    ['missing file', async (directory) =>
      rm(join(directory, 'controls.json'))],
    ['unexpected file', async (directory) =>
      writeFile(join(directory, 'unexpected.json'), '{}\n', 'utf8')],
    ['digest mismatch', async (directory) => Promise.all(Object.entries(publicationPayloads({
      accounts: [{ id: 3 }], controls: [], fixtures: { runId: RUN_ID }
    })).map(([name, payload]) => writeFile(join(directory, name), payload, 'utf8')))]
  ]

  for (const [name, mutate] of cases) {
    await t.test(name, async (t) => {
      const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-publication-corrupt-'))
      t.after(() => rm(rootDir, { recursive: true, force: true }))
      const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
      const previous = { accounts: [{ id: 1 }], controls: [], fixtures: { runId: RUN_ID } }
      const candidate = { accounts: [{ id: 2 }], controls: [], fixtures: { runId: RUN_ID } }
      await store.publishK6Artifacts(previous)
      const pointerPath = join(rootDir, RUN_ID, 'artifacts-current.json')
      const previousPointer = await readFile(pointerPath, 'utf8')
      await writePublicationDirectory(rootDir, candidate, mutate)

      await assert.rejects(store.publishK6Artifacts(candidate),
        /cannot publish k6 artifact set:.*(file set|digest)/i)
      assert.equal(await readFile(pointerPath, 'utf8'), previousPointer)
    })
  }
})

test('completed-run publisher refuses partial plans and publishes a full verified run', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-complete-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const fullPlan = buildProvisioningPlan({ runId: RUN_ID })
  const env = { TRIAL_PARTICIPANT_PASSWORD: 'participant1', TRIAL_CONTROL_PASSWORD: 'control123' }

  await assert.rejects(publishCompletedRun({ fullPlan,
    selectedPlan: { ...fullPlan, order: fullPlan.order.slice(0, -1) },
    resources: verifiedResources(fullPlan), store, env }), /final provisioning stage/)
  const resources = verifiedResources(fullPlan)
  await assert.rejects(publishCompletedRun({ fullPlan, selectedPlan: fullPlan,
    resources, store, env }), /persisted checkpoint\/manifest evidence/)
  await persistCompletedState(store, fullPlan, resources)
  const [checkpoint, manifest] = await Promise.all([
    store.loadCheckpoint(), store.loadManifest()
  ])
  const persistedResources = JSON.parse(JSON.stringify(resources))
  assert.deepEqual(checkpoint.resources, persistedResources)
  assert.deepEqual(manifest.resources, persistedResources)
  assert.equal(checkpoint.stateDigest, manifest.stateDigest)
  const result = await publishCompletedRun({ fullPlan, selectedPlan: fullPlan,
    resources, store, env })

  assert.equal(result.files.length, 3)
  assert.ok(result.files.every((file) => file.startsWith('artifacts/')))

  await store.saveManifest({ ...manifest, cleanup: {
    completed: { 'projects:project:sharedActive:01': { id: 10_001 } }
  } })
  await assert.rejects(publishCompletedRun({ fullPlan, selectedPlan: fullPlan,
    resources, store, env }), /cleanup has started/)
})
