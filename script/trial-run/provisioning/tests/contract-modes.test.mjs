import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { mkdtemp, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import test from 'node:test'

import { validateProvisioningContract } from '../contract.mjs'
import { ProvisioningEngine } from '../engine.mjs'
import { buildRepositoryContractReport } from '../repository-contract.mjs'
import { ExternalRunStore } from '../store.mjs'

const RUN_ID = 'trial-20260729abcd'
const WORKSPACE = resolve(import.meta.dirname, '../../../..')
const lookup = { path: '/entity/page', method: 'GET', listPath: 'list', idPath: 'id' }
const verify = { path: '/entity/get', method: 'GET', idPath: 'id',
  evidenceFields: { id: 'id', status: 'status' } }

function mirroredStateDigest(runId, revision, previousDigest, resources) {
  const stable = (value) => {
    if (Array.isArray(value)) return value.map(stable)
    if (!value || typeof value !== 'object') return value
    return Object.fromEntries(Object.keys(value).sort()
      .map((key) => [key, stable(value[key])]))
  }
  return createHash('sha256').update(JSON.stringify(stable({
    version: 1, runId, revision, previousDigest, resources
  }))).digest('hex')
}

async function mutateMirroredResources(store, mutate) {
  const checkpoint = await store.loadCheckpoint()
  const manifest = await store.loadManifest()
  mutate(checkpoint.resources)
  manifest.resources = JSON.parse(JSON.stringify(checkpoint.resources))
  const digest = mirroredStateDigest(checkpoint.runId, checkpoint.revision,
    checkpoint.previousDigest, checkpoint.resources)
  checkpoint.stateDigest = digest
  manifest.stateDigest = digest
  await store.saveCheckpoint(checkpoint)
  await store.saveManifest(manifest)
}

function validateStage(stage) {
  return validateProvisioningContract({ version: 1, stages: { entities: stage } },
    { requiredStages: ['entities'] })
}

function workflowPlan(steps = [{ name: 'approve', taskDefinitionKey: 'node_approve' }]) {
  return { runId: RUN_ID, order: ['entities'], stages: {
    accounts: { items: [
      { key: 'account:owner', username: 'owner', credentialRef: 'OWNER_PASSWORD' },
      { key: 'account:approver', username: 'approver', credentialRef: 'APPROVER_PASSWORD' }
    ] },
    entities: { items: [{ key: 'entity:1', tenantKey: 'tenant:1', ownerKey: 'account:owner',
      expectedStatus: 'confirmed', workflow: { steps } }] }
  } }
}

function workflowContract(steps = [{ name: 'approve', taskDefinitionKey: 'node_approve' }]) {
  return { version: 1, stages: { entities: { mode: 'workflow',
    lookup: { path: '/entity/page', method: 'GET', idPath: 'id' },
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    workflow: {
      processInstancePath: 'processInstanceId', maxObserveAttempts: 10,
      maxActionAttempts: 2, completeWhen: { status: 'confirmed' },
      submit: { name: 'submit', path: '/entity/submit', method: 'POST', actor: 'owner',
        bodyTemplate: { id: '${result.id}' },
        observe: { path: '/entity/get', method: 'GET', queryTemplate: { id: '${result.id}' } },
        startWhen: { status: 'draft' }, completeWhen: { status: 'processing' } },
      taskLookup: { path: '/bpm/task/list-by-process-instance-id', method: 'GET', idPath: 'id',
        matchFields: { processInstanceId: '${workflow.processInstanceId}', status: 1,
          endTime: null, taskDefinitionKey: '${workflow.step.taskDefinitionKey}' } },
      steps: steps.map(({ name, taskDefinitionKey }) => ({ name, taskDefinitionKey,
        action: { path: '/entity/approve', method: 'PUT', actor: 'taskAssignee',
          bodyTemplate: { id: '${workflow.taskId}' } } }))
    },
    verify: { path: '/entity/get', method: 'GET', idPath: 'id',
      evidenceFields: { id: 'id', status: 'status', processInstanceId: 'processInstanceId' },
      evidenceMatches: { status: 'item.expectedStatus' } },
    cleanup: { mode: 'environment' }
  } } }
}

async function seedWorkflowStore(store, { approverStatus = 0, approverTenantId = 44,
  duplicateApprover = false } = {}) {
  const resources = [
    { stage: 'tenants', key: 'tenant:1', id: 44, created: false,
      cleanupMode: 'environment', verification: { id: 44 } },
    { stage: 'accounts', key: 'account:owner', id: 101, created: false, tenantId: 44,
      cleanupMode: 'environment', verification: {
        id: 101, userId: 101, tenantId: 44, status: 0 } },
    { stage: 'accounts', key: 'account:approver', id: 201, created: false, tenantId: 44,
      cleanupMode: 'environment', verification: {
        id: 201, userId: 201, tenantId: approverTenantId, status: approverStatus } }
  ]
  if (duplicateApprover) resources.push({ stage: 'accounts', key: 'account:duplicate',
    id: 202, created: false, tenantId: 44, cleanupMode: 'environment',
    verification: { id: 202, userId: 201, tenantId: 44, status: 0 } })
  await store.saveCheckpoint({ version: 1, runId: RUN_ID, completed: {}, resources })
}

function workflowApi({ loseFirstApprovalResponse = false, loseFirstSubmitResponse = false,
  failSubmitBeforeCommit = false, failApprovalBeforeCommit = false, assigneeUserId = 201,
  finalProcessInstanceId, duplicateActiveTask = false, taskLookupDelay = 0,
  hideCompletedTaskLookups = 0, completionTaskStatus = 2,
  processInstanceId = 'process-92' } = {}) {
  const state = { exists: false, status: undefined, processInstanceId: undefined,
    tasks: [], submitCalls: 0, taskLookupCalls: 0, hiddenCompletedLookups: 0,
    approvalCalls: 0, actors: [] }
  return { state, api: { request: async (operation, context) => {
    if (operation.path === '/entity/page') return state.exists ? [{ id: 92 }] : []
    if (operation.path === '/entity/create') {
      state.exists = true
      state.status = 'draft'
      return { id: 92 }
    }
    if (operation.path === '/entity/get') {
      return { id: 92, status: state.status,
        processInstanceId: state.status === 'confirmed' && finalProcessInstanceId
          ? finalProcessInstanceId : state.processInstanceId }
    }
    if (operation.path === '/entity/submit') {
      state.submitCalls += 1
      if (failSubmitBeforeCommit) throw new Error('submit transport failed before commit')
      state.status = 'processing'
      state.processInstanceId = processInstanceId
      state.tasks = context.item.workflow.steps.map((step, index) => ({
        id: `task-${index + 1}`, processInstanceId,
        taskDefinitionKey: step.taskDefinitionKey, assigneeUser: { id: assigneeUserId },
        status: index === 0 ? 1 : 2, endTime: index === 0 ? null : 'waiting'
      }))
      if (duplicateActiveTask) state.tasks.push({ ...state.tasks[0], id: 'task-duplicate' })
      if (loseFirstSubmitResponse && state.submitCalls === 1) {
        throw new Error('submit response lost after commit')
      }
      return true
    }
    if (operation.path === '/bpm/task/list-by-process-instance-id') {
      state.taskLookupCalls += 1
      if (state.taskLookupCalls <= taskLookupDelay) return []
      if (state.approvalCalls > 0
          && state.hiddenCompletedLookups < hideCompletedTaskLookups) {
        state.hiddenCompletedLookups += 1
        return state.tasks.filter((task) => task.status !== completionTaskStatus)
      }
      return state.tasks
    }
    if (operation.path === '/entity/approve') {
      state.approvalCalls += 1
      state.actors.push(context.taskAssignee?.username)
      if (failApprovalBeforeCommit) throw new Error('approval transport failed before commit')
      const task = state.tasks.find((candidate) => candidate.id === context.workflow.taskId)
      task.status = completionTaskStatus
      task.endTime = '2026-07-29T23:00:00'
      const nextIndex = state.tasks.indexOf(task) + 1
      if (state.tasks[nextIndex]) {
        state.tasks[nextIndex].status = 1
        state.tasks[nextIndex].endTime = null
      } else {
        state.status = 'confirmed'
      }
      if (loseFirstApprovalResponse && state.approvalCalls === 1) {
        throw new Error('approval response lost after commit')
      }
      return true
    }
    throw new Error(`unexpected workflow operation ${operation.path}`)
  } } }
}

test('contract modes express reference, derived, lifecycle, workflow and environment cleanup honestly', () => {
  assert.doesNotThrow(() => validateStage({ mode: 'reference', lookup, verify }))
  assert.doesNotThrow(() => validateStage({ mode: 'derived', lookup, verify }))
  assert.doesNotThrow(() => validateStage({ mode: 'lifecycle', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    transitions: [{ name: 'confirm', path: '/entity/confirm', method: 'POST',
      observe: { path: '/entity/get', method: 'GET' },
      startWhen: { status: 'draft' },
      completeWhen: { status: 'confirmed' } }], verify,
    cleanup: { mode: 'environment' } }))
  const workflow = {
    processInstancePath: 'processInstanceId', maxObserveAttempts: 10, maxActionAttempts: 2,
    completeWhen: { status: 'confirmed' },
    submit: { name: 'submit', path: '/entity/submit', method: 'POST', actor: 'owner',
      bodyTemplate: { id: '${result.id}' },
      observe: { path: '/entity/get', method: 'GET', queryTemplate: { id: '${result.id}' } },
      startWhen: { status: 'draft' }, completeWhen: { status: 'processing' } },
    taskLookup: { path: '/bpm/task/list-by-process-instance-id', method: 'GET',
      idPath: 'id', matchFields: { processInstanceId: '${workflow.processInstanceId}',
        status: 1, endTime: null,
        taskDefinitionKey: '${workflow.step.taskDefinitionKey}' } },
    steps: [{ name: 'approve', taskDefinitionKey: 'node_approve',
      action: { path: '/entity/approve', method: 'PUT', actor: 'taskAssignee',
        bodyTemplate: { id: '${workflow.taskId}' } } }]
  }
  assert.doesNotThrow(() => validateStage({ mode: 'workflow', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    workflow, verify, cleanup: { mode: 'environment' } }))
  assert.throws(() => validateStage({ mode: 'derived', lookup,
    create: { path: '/fake/create', method: 'POST', idPath: 'id' }, verify }),
  /derived.*must not declare create/)
  assert.throws(() => validateStage({ mode: 'lifecycle', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' }, verify,
  cleanup: { mode: 'environment' } }), /lifecycle.*transitions/)
  assert.throws(() => validateStage({ mode: 'workflow', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' }, verify,
    cleanup: { mode: 'environment' } }), /workflow.*configuration/)
  assert.throws(() => validateStage({ mode: 'workflow', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    workflow: { ...workflow, maxActionAttempts: 3 }, verify,
    cleanup: { mode: 'environment' } }), /maxActionAttempts.*2/)
  assert.throws(() => validateStage({ mode: 'workflow', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    workflow: { ...workflow, steps: [{ ...workflow.steps[0],
      taskDefinitionKey: 'node_approve', action: { ...workflow.steps[0].action,
        actor: 'owner' } }] }, verify, cleanup: { mode: 'environment' } }),
  /taskAssignee/)
  assert.throws(() => validateStage({ mode: 'composite', lookup,
    steps: [
      { name: 'upload', path: '/infra/file/upload', method: 'POST',
        evidenceFields: { fileUrl: 'url' },
        recovery: { mode: 'readOnly', maxAttempts: 2 } },
      { name: 'attach', path: '/project/attachment/create', method: 'POST', idPath: 'id',
        evidenceFields: { id: 'id' }, recovery: { mode: 'readOnly', maxAttempts: 2 } }
    ], resultStep: 'attach', resultIdPath: 'id', verify,
    cleanup: [
      { path: '/project/attachment/delete', method: 'DELETE' },
      { path: '/infra/file/delete', method: 'DELETE' }
    ] }), /composite cleanup.*exactly one|multiple cleanup/i)
  assert.doesNotThrow(() => validateStage({ mode: 'probe', lookup,
    probes: [
      { name: 'allowed', path: '/project/ai/knowledge/retrieve', method: 'POST',
        evidenceFields: { code: 'code', evidenceId: 'data.0.id' } },
      { name: 'forbidden', path: '/project/ai/knowledge/retrieve', method: 'POST',
        returnEnvelope: true, acceptBusinessCodes: [1050100000],
        evidenceFields: { code: 'code' } }
    ], verify }))
})

function processExecutionContract() {
  return buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  }).contract.stages.processExecution
}

function validateProcessExecution(stage) {
  return validateProvisioningContract({
    version: 1, stages: { processExecution: stage }
  }, { requiredStages: ['processExecution'] })
}

test('process chain contract rejects a missing latest review round selector', () => {
  const processExecution = processExecutionContract()
  delete processExecution.handoverLookup.selectLatestBy
  assert.throws(() => validateProcessExecution(processExecution),
    /processExecution\.handoverLookup\.selectLatestBy.*reviewRound/)
})

test('process chain contract rejects a drifted latest review round selector', () => {
  const processExecution = processExecutionContract()
  assert.throws(() => validateProcessExecution({ ...processExecution,
    handoverLookup: { ...processExecution.handoverLookup, selectLatestBy: 'id' }
  }), /processExecution\.handoverLookup\.selectLatestBy.*reviewRound/)
})

test('process chain contract accepts the latest review round selector', () => {
  assert.doesNotThrow(() => validateProcessExecution(processExecutionContract()))
})

test('composite and probe evidence fields reject sensitive names and paths', () => {
  const composite = { mode: 'composite', lookup, verify,
    steps: [{ name: 'upload', path: '/file/upload', method: 'POST', idPath: 'id',
      evidenceFields: { accessToken: 'data.token' } }],
    resultStep: 'upload', resultIdPath: 'id',
    cleanup: [{ path: '/file/delete', method: 'DELETE' }] }
  assert.throws(() => validateStage(composite), /sensitive.*evidence|evidence.*sensitive/i)

  const probe = { mode: 'probe', lookup, verify,
    probes: [{ name: 'inspect', path: '/entity/inspect', method: 'GET',
      evidenceFields: { code: 'credentials.accessToken' } }] }
  assert.throws(() => validateStage(probe), /sensitive.*evidence|evidence.*sensitive/i)
})

test('composite evidence matches require declared fields and reconcile recovery uses read-only observation', () => {
  const composite = { mode: 'composite', lookup, verify,
    steps: [{ name: 'rebuild', path: '/knowledge/rebuild', method: 'POST',
      evidenceFields: { failed: 'failed', failures: 'failures' },
      evidenceMatches: { failed: 0, failures: [] },
      recovery: { mode: 'readOnly', maxAttempts: 2 } }],
    resultStep: 'rebuild', resultIdPath: 'id', cleanup: { mode: 'environment' } }
  assert.doesNotThrow(() => validateStage(composite))
  assert.throws(() => validateStage({ ...composite, steps: [{ ...composite.steps[0],
    evidenceMatches: { unknown: 0 } }] }), /evidenceMatches\.unknown.*invalid/)

  const reconcile = { mode: 'managed', existing: true, lookup, verify,
    reconcile: [{ name: 'deploy', path: '/entity/deploy', method: 'POST',
      observe: { path: '/entity/deployment', method: 'GET',
        evidenceFields: { version: 'version' }, allowAbsent: true },
      recoveryObserveAttempts: 2 }],
    cleanup: { mode: 'environment' } }
  assert.doesNotThrow(() => validateStage(reconcile))
  assert.throws(() => validateStage({ ...reconcile, reconcile: [{ ...reconcile.reconcile[0],
    observe: { ...reconcile.reconcile[0].observe, method: 'POST' } }] }),
  /reconcile.*observe.*GET/)
  assert.throws(() => validateStage({ ...reconcile, reconcile: [{ ...reconcile.reconcile[0],
    observe: { ...reconcile.reconcile[0].observe, allowAbsent: false } }] }),
  /reconcile.*observe.*allowAbsent.*true/)
})

test('workflow mode submits and approves each real task with its verified assignee', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const steps = [
    { name: 'department', taskDefinitionKey: 'node_department' },
    { name: 'finance', taskDefinitionKey: 'node_finance' }
  ]
  const { api, state } = workflowApi()

  const result = await new ProvisioningEngine({ api, store,
    contract: workflowContract(steps), plan: workflowPlan(steps) }).run()

  assert.equal(state.approvalCalls, 2)
  assert.deepEqual(state.actors, ['approver', 'approver'])
  const resource = result.resources.find((entry) => entry.key === 'entity:1')
  assert.equal(resource.workflow.completed, true)
  assert.equal(resource.workflow.steps.department.actorResourceKey, 'account:approver')
  assert.equal(resource.workflow.steps.finance.actorResourceKey, 'account:approver')
  assert.equal(resource.workflowPending, undefined)
  assert.equal(resource.verification.status, 'confirmed')
})

test('workflow response loss observes the completed task and never re-approves it', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-response-loss-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const { api, state } = workflowApi({ loseFirstApprovalResponse: true })
  const engine = () => new ProvisioningEngine({ api, store,
    contract: workflowContract(), plan: workflowPlan() })

  await assert.rejects(engine().run(), /approval response lost/)
  const pending = (await store.loadCheckpoint()).resources
    .find((entry) => entry.key === 'entity:1')
  assert.equal(pending.workflowPending, true)
  assert.equal(pending.workflow.intent.stepName, 'approve')
  assert.equal(pending.workflow.intent.taskId, 'task-1')
  assert.equal(pending.workflow.intent.attempt, 1)
  assert.match(pending.workflow.intent.fingerprint, /^[a-f0-9]{64}$/)

  const result = await engine().run()
  assert.equal(state.approvalCalls, 1)
  const resource = result.resources.find((entry) => entry.key === 'entity:1')
  assert.equal(resource.workflow.completed, true)
  assert.equal(resource.workflowPending, undefined)
})

test('workflow response-loss recovery tolerates bounded history projection delay', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-history-delay-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const { api, state } = workflowApi({ loseFirstApprovalResponse: true,
    hideCompletedTaskLookups: 2 })
  const engine = () => new ProvisioningEngine({ api, store,
    contract: workflowContract(), plan: workflowPlan() })

  await assert.rejects(engine().run(), /approval response lost/)
  const result = await engine().run()
  assert.equal(state.approvalCalls, 1)
  assert.equal(state.hiddenCompletedLookups, 2)
  assert.equal(result.resources.find((entry) => entry.key === 'entity:1').workflow.completed, true)
})

test('workflow rejects a non-approved historical task even when the next node is active', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-rejected-history-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const { api } = workflowApi({ completionTaskStatus: 3 })

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: workflowContract(), plan: workflowPlan() }).run(), /without APPROVE status/)
})

test('workflow submit response loss observes processing and never re-submits', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-submit-loss-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const { api, state } = workflowApi({ loseFirstSubmitResponse: true })
  const engine = () => new ProvisioningEngine({ api, store,
    contract: workflowContract(), plan: workflowPlan() })

  await assert.rejects(engine().run(), /submit response lost/)
  const pending = (await store.loadCheckpoint()).resources
    .find((entry) => entry.key === 'entity:1')
  assert.equal(pending.workflowPending, true)
  assert.equal(pending.workflow.intent.stepName, 'submit')
  const result = await engine().run()
  assert.equal(state.submitCalls, 1)
  assert.equal(result.resources.find((entry) => entry.key === 'entity:1').workflow.completed, true)
})

test('workflow action budget rejects a third approval attempt', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-budget-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const { api, state } = workflowApi({ failApprovalBeforeCommit: true })
  const engine = () => new ProvisioningEngine({ api, store,
    contract: workflowContract(), plan: workflowPlan() })

  await assert.rejects(engine().run(), /approval transport failed/)
  await assert.rejects(engine().run(), /approval transport failed/)
  await assert.rejects(engine().run(), /exceeded action attempt budget/)
  assert.equal(state.approvalCalls, 2)
})

test('workflow mirror interruption before dispatch does not consume an action attempt', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-mirror-intent-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const saveManifest = store.saveManifest.bind(store)
  let interruptIntentMirror = true
  store.saveManifest = async (value) => {
    if (interruptIntentMirror && value.resources?.some((entry) =>
      entry.key === 'entity:1' && entry.workflowPending === true)) {
      interruptIntentMirror = false
      throw new Error('intent manifest mirror interrupted before dispatch')
    }
    return saveManifest(value)
  }
  const { api, state } = workflowApi({ failSubmitBeforeCommit: true })
  const engine = () => new ProvisioningEngine({ api, store,
    contract: workflowContract(), plan: workflowPlan() })

  await assert.rejects(engine().run(), /intent manifest mirror interrupted/)
  assert.equal(state.submitCalls, 0)
  await assert.rejects(engine().run(), /submit transport failed/)
  await assert.rejects(engine().run(), /submit transport failed/)
  await assert.rejects(engine().run(), /exceeded action attempt budget/)
  assert.equal(state.submitCalls, 2)
})

test('workflow final verification binds the authoritative process instance', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-process-id-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const { api } = workflowApi({ finalProcessInstanceId: 'wrong-process' })

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: workflowContract(), plan: workflowPlan() }).run(),
  /processInstanceId verification mismatch/)
})

test('workflow rejects sentinel process instance identifiers', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-sentinel-process-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const { api } = workflowApi({ processInstanceId: 'null' })

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: workflowContract(), plan: workflowPlan() }).run(), /did not expose a process instance/)
})

test('workflow observes a delayed active task within the bounded lookup budget', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-task-delay-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const { api, state } = workflowApi({ taskLookupDelay: 2 })

  const result = await new ProvisioningEngine({ api, store,
    contract: workflowContract(), plan: workflowPlan() }).run()
  assert.ok(state.taskLookupCalls >= 3)
  assert.equal(result.resources.find((entry) => entry.key === 'entity:1').workflow.completed, true)
})

test('derived evidence performs bounded read-only observation without create', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-derived-observe-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  let lookups = 0
  const api = { request: async (operation) => {
    assert.equal(operation.method, 'GET')
    lookups += 1
    if (lookups < 3) return []
    return [{ id: 77, status: 'ready', endTime: null }]
  } }
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:1' }] }
  } }
  const nullableVerify = { ...verify,
    evidenceFields: { id: 'id', status: 'status', endTime: 'endTime' },
    allowNullEvidenceFields: ['endTime'] }
  const contract = { version: 1, stages: { entities: { mode: 'derived',
    observeAttempts: 3, lookup, verify: nullableVerify } } }

  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()
  assert.equal(lookups, 4)
  assert.equal(result.resources[0].created, false)
  assert.equal(result.resources[0].verification.endTime, null)
})

test('workflow fails before approval for an unknown task assignee', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-assignee-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await seedWorkflowStore(store)
  const { api, state } = workflowApi({ assigneeUserId: 999 })

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: workflowContract(), plan: workflowPlan() }).run(), /assignee.*verified account/)
  assert.equal(state.approvalCalls, 0)
})

test('workflow fails closed for duplicate tasks and invalid verified assignee scope', async (t) => {
  const cases = [
    { name: 'duplicate active task', seed: {}, api: { duplicateActiveTask: true },
      error: /multiple active tasks|exactly one active task/ },
    { name: 'disabled assignee', seed: { approverStatus: 1 }, api: {},
      error: /enabled verified account/ },
    { name: 'cross tenant assignee', seed: { approverTenantId: 55 }, api: {},
      error: /enabled verified account/ },
    { name: 'duplicate verified user id', seed: { duplicateApprover: true }, api: {},
      error: /exactly one enabled verified account/ }
  ]
  for (const scenario of cases) {
    await t.test(scenario.name, async (t) => {
      const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-workflow-invalid-scope-'))
      t.after(() => rm(rootDir, { recursive: true, force: true }))
      const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
      await seedWorkflowStore(store, scenario.seed)
      const { api, state } = workflowApi(scenario.api)
      await assert.rejects(new ProvisioningEngine({ api, store,
        contract: workflowContract(), plan: workflowPlan() }).run(), scenario.error)
      assert.equal(state.approvalCalls, 0)
    })
  }
})

test('lifecycle transitions require unique names, read-only observers and safe scalar completion rules', () => {
  const transition = (overrides = {}) => ({
    name: 'confirm', path: '/entity/confirm', method: 'POST',
    observe: { path: '/entity/get', method: 'GET' },
    startWhen: { status: 'draft' },
    completeWhen: { status: 'confirmed' },
    ...overrides
  })
  const stage = (transitions) => ({ mode: 'lifecycle', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    transitions, verify, cleanup: { mode: 'environment' } })

  assert.throws(() => validateStage(stage([transition({ name: '' })])), /names must be unique/)
  assert.throws(() => validateStage(stage([transition({ name: ' confirm ' })])), /identifier/)
  assert.throws(() => validateStage(stage([transition({ name: 'confirm.next' })])), /identifier/)
  assert.throws(() => validateStage(stage([transition(), transition()])), /names must be unique/)
  assert.throws(() => validateStage(stage([transition({ name: 'accessToken' })])), /sensitive/)
  assert.throws(() => validateStage(stage([transition({ observe: undefined })])), /observe/)
  assert.throws(() => validateStage(stage([transition({
    observe: { path: '/entity/get', method: 'POST' }
  })])), /observe.*GET/)
  assert.throws(() => validateStage(stage([transition({ completeWhen: {} })])), /completeWhen/)
  assert.throws(() => validateStage(stage([transition({ startWhen: {} })])), /startWhen/)
  assert.throws(() => validateStage(stage([transition({ startWhen: undefined })])), /startWhen/)
  assert.throws(() => validateStage(stage([transition({
    startWhen: { status: { value: 'draft' } }
  })])), /startWhen.*scalar/)
  assert.throws(() => validateStage(stage([transition({
    startWhen: { accessToken: '${result.accessToken}' }
  })])), /sensitive/)
  assert.throws(() => validateStage(stage([transition({
    completeWhen: { status: { value: 'confirmed' } }
  })])), /completeWhen.*scalar/)
  assert.throws(() => validateStage(stage([transition({
    completeWhen: { accessToken: '${result.accessToken}' }
  })])), /sensitive/)
})

test('composite mode records step evidence and the authoritative final entity id', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-composite-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const calls = []
  const api = { request: async (operation) => {
    calls.push(operation.path)
    if (operation.path.endsWith('/page')) return []
    if (operation.path.endsWith('/upload')) return { url: '/files/real.pdf', fileId: 801 }
    if (operation.path.endsWith('/create')) return { id: 901 }
    return { id: 901, status: 'active' }
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'attachment:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'composite', lookup,
    steps: [
      { name: 'upload', path: '/infra/file/upload', method: 'POST',
        evidenceFields: { fileUrl: 'url', fileId: 'fileId' },
        recovery: { mode: 'readOnly', maxAttempts: 2 } },
      { name: 'attach', path: '/project/attachment/create', method: 'POST', idPath: 'id',
        evidenceFields: { id: 'id' }, recovery: { mode: 'readOnly', maxAttempts: 2 } }
    ], resultStep: 'attach', resultIdPath: 'id', verify,
    cleanup: [{ path: '/project/attachment/delete', method: 'DELETE' }] } } }

  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()

  assert.deepEqual(calls, ['/entity/page', '/infra/file/upload',
    '/project/attachment/create', '/entity/get'])
  assert.equal(result.resources[0].id, 901)
  assert.deepEqual(result.resources[0].components.upload,
    { fileUrl: '/files/real.pdf', fileId: 801 })
})

test('composite contract requires checkpoint evidence and an observable or fail-closed recovery', () => {
  const stage = { mode: 'composite', lookup,
    steps: [{ name: 'upload', path: '/infra/file/upload', method: 'POST' }],
    resultStep: 'upload', resultIdPath: 'id', verify,
    cleanup: { mode: 'environment' } }

  assert.throws(() => validateStage(stage), /upload.*evidence/i)

  stage.steps[0].evidenceFields = { id: 'id' }
  assert.throws(() => validateStage(stage), /upload.*recovery/i)

  stage.steps[0].recovery = { mode: 'readOnly', maxAttempts: 2 }
  assert.doesNotThrow(() => validateStage(stage))

  stage.steps[0].recovery = { mode: 'idempotent', maxAttempts: 2 }
  assert.throws(() => validateStage(stage), /idempotent.*not enforced|recovery/i)

  stage.steps[0].recovery = { mode: 'failClosed' }
  assert.doesNotThrow(() => validateStage(stage))
})

test('composite response loss recovers upload and attach from observers without repeating actions',
  async (t) => {
    const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-composite-recovery-'))
    t.after(() => rm(rootDir, { recursive: true, force: true }))
    const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
    const remote = { file: null, attachment: null, uploadCalls: 0, attachCalls: 0,
      verifyCalls: 0 }
    const api = { request: async (operation) => {
      if (operation.path === '/entity/page') {
        return remote.attachment ? [remote.attachment] : []
      }
      if (operation.path === '/infra/file/page') return remote.file ? [remote.file] : []
      if (operation.path === '/project/attachment/list') {
        return remote.attachment ? [remote.attachment] : []
      }
      if (operation.path === '/infra/file/upload') {
        const checkpoint = await store.loadCheckpoint()
        const manifest = await store.loadManifest()
        assert.deepEqual(checkpoint.resources, manifest.resources)
        assert.equal(checkpoint.resources[0].composite.steps.upload.completed, false)
        assert.ok(checkpoint.resources[0].composite.steps.upload.intent)
        remote.uploadCalls += 1
        remote.file = { id: 801, name: 'trial.pdf', url: '/files/trial.pdf',
          type: 'application/pdf', size: 12 }
        throw new Error('upload response lost after commit')
      }
      if (operation.path === '/project/attachment/create') {
        const checkpoint = await store.loadCheckpoint()
        const manifest = await store.loadManifest()
        assert.deepEqual(checkpoint.resources, manifest.resources)
        assert.equal(checkpoint.resources[0].composite.steps.upload.completed, true)
        assert.equal(checkpoint.resources[0].composite.steps.attach.completed, false)
        assert.ok(checkpoint.resources[0].composite.steps.attach.intent)
        remote.attachCalls += 1
        remote.attachment = { id: 901, fileName: 'trial.pdf',
          fileUrl: '/files/trial.pdf', status: 'active' }
        throw new Error('attach response lost after commit')
      }
      if (operation.path === '/entity/get') {
        remote.verifyCalls += 1
        return { id: 901, status: 'active' }
      }
      throw new Error(`unexpected ${operation.path}`)
    } }
    const plan = { runId: RUN_ID, order: ['entities'], stages: {
      entities: { items: [{ key: 'attachment:1', fileName: 'trial.pdf' }] }
    } }
    const contract = { version: 1, stages: { entities: { mode: 'composite', lookup,
      steps: [
        { name: 'upload', path: '/infra/file/upload', method: 'POST',
          evidenceFields: { fileUrl: '$' },
          observe: { path: '/infra/file/page', method: 'GET', idPath: 'id',
            matchFields: { name: 'item.fileName' },
            evidenceFields: { fileUrl: 'url' }, allowAbsent: true },
          recoveryObserveAttempts: 1 },
        { name: 'attach', path: '/project/attachment/create', method: 'POST',
          evidenceFields: { id: '$' },
          bodyTemplate: { fileUrl: '${steps.upload.fileUrl}' },
          observe: { path: '/project/attachment/list', method: 'GET', idPath: 'id',
            matchFields: { fileName: 'item.fileName' },
            evidenceFields: { id: 'id' }, allowAbsent: true },
          recoveryObserveAttempts: 1 }
      ], resultStep: 'attach', resultIdPath: 'id', verify,
      cleanup: [{ path: '/project/attachment/delete', method: 'DELETE' }] } } }
    const engine = () => new ProvisioningEngine({ api, store, contract, plan })

    await assert.rejects(engine().run(), /upload response lost/)
    let checkpoint = await store.loadCheckpoint()
    let manifest = await store.loadManifest()
    assert.deepEqual(checkpoint.resources, manifest.resources)
    assert.equal(checkpoint.resources[0].composite.steps.upload.completed, false)
    assert.ok(checkpoint.resources[0].composite.steps.upload.intent)

    await assert.rejects(engine().run(), /attach response lost/)
    checkpoint = await store.loadCheckpoint()
    manifest = await store.loadManifest()
    assert.deepEqual(checkpoint.resources, manifest.resources)
    assert.deepEqual(checkpoint.resources[0].composite.steps.upload.evidence,
      { fileUrl: '/files/trial.pdf' })
    assert.equal(checkpoint.resources[0].composite.steps.attach.completed, false)

    const result = await engine().run()
    const resource = result.resources.find((entry) => entry.key === 'attachment:1')
    assert.equal(remote.uploadCalls, 1)
    assert.equal(remote.attachCalls, 1)
    assert.equal(remote.verifyCalls, 1)
    assert.equal(resource.id, 901)
    assert.deepEqual(resource.components, {
      upload: { fileUrl: '/files/trial.pdf' }, attach: { id: 901 }
    })

    const resumed = await engine().run()
    const resumedResource = resumed.resources.find((entry) => entry.key === 'attachment:1')
    assert.equal(remote.uploadCalls, 1)
    assert.equal(remote.attachCalls, 1)
    assert.deepEqual(resumedResource.components, resource.components)
    assert.equal(resumedResource.composite.steps.upload.completed, true)
    assert.equal(resumedResource.composite.steps.attach.completed, true)
  })

test('composite step evidence failure stops before the next step and final verification', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-composite-fail-closed-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  let retrieveCalls = 0
  let verifyCalls = 0
  const api = { request: async (operation) => {
    if (operation.path === '/entity/page') return []
    if (operation.path === '/knowledge/rebuild') return { failed: 1 }
    if (operation.path === '/knowledge/retrieve') {
      retrieveCalls += 1
      return [{ id: 702 }]
    }
    if (operation.path === '/entity/get') {
      verifyCalls += 1
      return { id: 702, status: 'indexed' }
    }
    throw new Error(`unexpected ${operation.path}`)
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'knowledge:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'composite', lookup,
    steps: [
      { name: 'rebuild', path: '/knowledge/rebuild', method: 'POST',
        evidenceFields: { failed: 'failed' }, evidenceMatches: { failed: 0 },
        recovery: { mode: 'failClosed' } },
      { name: 'retrieve', path: '/knowledge/retrieve', method: 'POST',
        evidenceFields: { id: '0.id' },
        recovery: { mode: 'readOnly', maxAttempts: 2 } }
    ], resultStep: 'retrieve', resultIdPath: 'id', verify,
    cleanup: { mode: 'environment' } } } }

  await assert.rejects(new ProvisioningEngine({ api, store, contract, plan }).run(),
    /rebuild evidence failed does not match planned value/)
  assert.equal(retrieveCalls, 0)
  assert.equal(verifyCalls, 0)
})

test('completed knowledge composite restart does not repeat rebuild, retrieve or final verify',
  async (t) => {
    const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-knowledge-restart-'))
    t.after(() => rm(rootDir, { recursive: true, force: true }))
    const calls = { lookup: 0, rebuild: 0, retrieve: 0, verify: 0 }
    const api = { request: async (operation) => {
      if (operation.path === '/entity/page') {
        calls.lookup += 1
        return []
      }
      if (operation.name === 'rebuild') {
        calls.rebuild += 1
        return { failed: 0 }
      }
      if (operation.name === 'retrieve') {
        calls.retrieve += 1
        return [{ id: 702, projectId: 301 }]
      }
      if (operation.path === '/knowledge/verify') {
        calls.verify += 1
        return [{ id: 702, projectId: 301 }]
      }
      throw new Error(`unexpected ${operation.path}`)
    } }
    const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
    const plan = { runId: RUN_ID, order: ['entities'], stages: {
      entities: { items: [{ key: 'knowledge:1' }] }
    } }
    const contract = { version: 1, stages: { entities: { mode: 'composite', lookup,
      steps: [
        { name: 'rebuild', path: '/knowledge/rebuild', method: 'POST',
          evidenceFields: { failed: 'failed' }, evidenceMatches: { failed: 0 },
          recovery: { mode: 'failClosed' } },
        { name: 'retrieve', path: '/knowledge/retrieve', method: 'POST',
          evidenceFields: { id: '0.id', projectId: '0.projectId' },
          recovery: { mode: 'readOnly', maxAttempts: 2 } }
      ], resultStep: 'retrieve', resultIdPath: 'id',
      verify: { path: '/knowledge/verify', method: 'POST', idPath: 'id',
        evidenceFields: { id: 'id', projectId: 'projectId' } },
      cleanup: { mode: 'environment' } } } }
    const engine = () => new ProvisioningEngine({ api, store, contract, plan })

    const first = await engine().run()
    const resumed = await engine().run()

    assert.deepEqual(calls, { lookup: 1, rebuild: 1, retrieve: 1, verify: 1 })
    assert.deepEqual(resumed.resources[0].components, first.resources[0].components)
    assert.deepEqual(resumed.resources[0].verification, first.resources[0].verification)
  })

test('knowledge rebuild response loss fails closed without repeating the write', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-knowledge-rebuild-loss-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  let rebuildCalls = 0
  const api = { request: async (operation) => {
    if (operation.path === '/entity/page') return []
    if (operation.name === 'rebuild') {
      rebuildCalls += 1
      throw new Error('rebuild response lost after commit')
    }
    throw new Error(`unexpected ${operation.path}`)
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'knowledge:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'composite', lookup,
    steps: [
      { name: 'rebuild', path: '/knowledge/rebuild', method: 'POST',
        evidenceFields: { failed: 'failed' }, evidenceMatches: { failed: 0 },
        recovery: { mode: 'failClosed' } },
      { name: 'retrieve', path: '/knowledge/retrieve', method: 'POST',
        evidenceFields: { id: '0.id' }, recovery: { mode: 'readOnly', maxAttempts: 2 } }
    ], resultStep: 'retrieve', resultIdPath: 'id', verify,
    cleanup: { mode: 'environment' } } } }
  const engine = () => new ProvisioningEngine({ api, store, contract, plan })

  await assert.rejects(engine().run(), /response lost/)
  await assert.rejects(engine().run(), /outcome is indeterminate/i)
  assert.equal(rebuildCalls, 1)
})

test('knowledge retrieve response loss fails closed without repeating the read', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-knowledge-retrieve-loss-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const calls = { rebuild: 0, retrieve: 0 }
  const api = { request: async (operation) => {
    if (operation.path === '/entity/page') return []
    if (operation.name === 'rebuild') {
      calls.rebuild += 1
      return { failed: 0 }
    }
    if (operation.name === 'retrieve') {
      calls.retrieve += 1
      throw new Error('retrieve response lost after return')
    }
    throw new Error(`unexpected ${operation.path}`)
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'knowledge:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'composite', lookup,
    steps: [
      { name: 'rebuild', path: '/knowledge/rebuild', method: 'POST',
        evidenceFields: { failed: 'failed' }, evidenceMatches: { failed: 0 },
        recovery: { mode: 'failClosed' } },
      { name: 'retrieve', path: '/knowledge/retrieve', method: 'POST',
        evidenceFields: { id: '0.id' }, recovery: { mode: 'readOnly', maxAttempts: 2 } }
    ], resultStep: 'retrieve', resultIdPath: 'id', verify,
    cleanup: { mode: 'environment' } } } }
  const engine = () => new ProvisioningEngine({ api, store, contract, plan })

  await assert.rejects(engine().run(), /response lost/)
  await assert.rejects(engine().run(), /outcome is indeterminate/i)
  assert.deepEqual(calls, { rebuild: 1, retrieve: 1 })
})

test('composite mode validates rebuild evidence before executing the next step', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-composite-evidence-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const calls = []
  const api = { request: async (operation) => {
    calls.push(operation.name || operation.path)
    if (operation.path.endsWith('/page')) return []
    if (operation.name === 'rebuild') {
      return { id: 701, failed: 1, sourceFailed: 0,
        failures: [{ source: 'project', reason: 'embedding failed' }] }
    }
    if (operation.name === 'retrieve') return [{ id: 702 }]
    return { id: 702, status: 'indexed' }
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'knowledge:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'composite', lookup,
    steps: [
      { name: 'rebuild', path: '/knowledge/rebuild', method: 'POST',
        evidenceFields: { failed: 'failed', sourceFailed: 'sourceFailed', failures: 'failures' },
        evidenceMatches: { failed: 0, sourceFailed: 0, failures: [] },
        recovery: { mode: 'readOnly', maxAttempts: 2 } },
      { name: 'retrieve', path: '/knowledge/retrieve', method: 'POST',
        evidenceFields: { id: '0.id' }, recovery: { mode: 'readOnly', maxAttempts: 2 } }
    ], resultStep: 'retrieve', resultIdPath: 'id', verify,
    cleanup: { mode: 'environment' } } } }

  await assert.rejects(new ProvisioningEngine({ api, store, contract, plan }).run(),
    /rebuild evidence failed does not match planned value/)
  assert.deepEqual(calls, ['/entity/page', 'rebuild'])
})

test('managed reconcile accepts an absent deployment baseline only after version evidence appears', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-reconcile-absent-success-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  let version
  let deployCalls = 0
  const api = { request: async (operation) => {
    if (operation.path === '/entity/page') return [{ id: 92 }]
    if (operation.path === '/entity/deployment') return version === undefined ? undefined : { version }
    if (operation.path === '/entity/deploy') {
      deployCalls += 1
      version = 1
      return true
    }
    if (operation.path === '/entity/get') return { id: 92, status: 'active' }
    throw new Error(`unexpected reconcile operation ${operation.path}`)
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'managed', existing: true,
    lookup, reconcile: [{ name: 'deploy', path: '/entity/deploy', method: 'POST',
      observe: { path: '/entity/deployment', method: 'GET', allowAbsent: true,
        evidenceFields: { version: 'version' } }, recoveryObserveAttempts: 2 }],
    verify, cleanup: { mode: 'environment' } } } }

  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()
  const resource = result.resources.find((entry) => entry.key === 'entity:1')
  assert.equal(deployCalls, 1)
  assert.deepEqual(resource.reconcile.deploy.evidence, { version: 1 })
})

test('managed reconcile observes a response-lost deployment and never deploys twice', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-reconcile-response-loss-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  let version
  let deployCalls = 0
  const api = { request: async (operation) => {
    if (operation.path === '/entity/page') return [{ id: 92 }]
    if (operation.path === '/entity/deployment') {
      return version === undefined ? null : { key: 'entity:1', version }
    }
    if (operation.path === '/entity/deploy') {
      deployCalls += 1
      version = 1
      throw new Error('deploy response lost after commit')
    }
    if (operation.path === '/entity/get') return { id: 92, status: 'active' }
    throw new Error(`unexpected reconcile operation ${operation.path}`)
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'managed', existing: true,
    lookup, reconcile: [{ name: 'deploy', path: '/entity/deploy', method: 'POST',
      observe: { path: '/entity/deployment', method: 'GET',
        evidenceFields: { key: 'key', version: 'version' },
        evidenceMatches: { key: 'item.key' }, allowAbsent: true },
      recoveryObserveAttempts: 2 }],
    verify, cleanup: { mode: 'environment' } } } }
  const engine = () => new ProvisioningEngine({ api, store, contract, plan })

  await assert.rejects(engine().run(), /deploy response lost after commit/)
  const checkpoint = await store.loadCheckpoint()
  const manifest = await store.loadManifest()
  const pending = checkpoint.resources.find((resource) => resource.key === 'entity:1')
  assert.deepEqual(checkpoint.resources, manifest.resources)
  assert.equal(pending.reconcile.deploy.completed, false)
  assert.deepEqual(pending.reconcile.deploy.intent.beforeEvidence, { absent: true })

  const result = await engine().run()
  const resource = result.resources.find((entry) => entry.key === 'entity:1')
  assert.equal(deployCalls, 1)
  assert.equal(resource.reconcile.deploy.completed, true)
  assert.equal(resource.reconcile.deploy.recovered, true)
  assert.deepEqual(resource.reconcile.deploy.evidence, { key: 'entity:1', version: 1 })
  assert.equal(resource.reconcile.deploy.intent, undefined)
})

test('managed reconcile fails closed when a pending deployment outcome is not observable', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-reconcile-indeterminate-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  let deployCalls = 0
  const api = { request: async (operation) => {
    if (operation.path === '/entity/page') return [{ id: 92 }]
    if (operation.path === '/entity/deployment') return null
    if (operation.path === '/entity/deploy') {
      deployCalls += 1
      throw new Error('deploy response lost before outcome was known')
    }
    if (operation.path === '/entity/get') return { id: 92, status: 'active' }
    throw new Error(`unexpected reconcile operation ${operation.path}`)
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'managed', existing: true,
    lookup, reconcile: [{ name: 'deploy', path: '/entity/deploy', method: 'POST',
      observe: { path: '/entity/deployment', method: 'GET',
        evidenceFields: { version: 'version' }, allowAbsent: true },
      recoveryObserveAttempts: 2 }],
    verify, cleanup: { mode: 'environment' } } } }
  const engine = () => new ProvisioningEngine({ api, store, contract, plan })

  await assert.rejects(engine().run(), /deploy response lost before outcome was known/)
  await assert.rejects(engine().run(), /deploy outcome is indeterminate/)
  await assert.rejects(engine().run(), /deploy outcome is indeterminate/)
  assert.equal(deployCalls, 1)
})

test('probe mode executes positive and negative evidence probes on every run', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-probe-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const calls = []
  const api = { request: async (operation) => {
    calls.push(operation.name || operation.path)
    if (operation.path.endsWith('/page')) return [{ id: 91 }]
    if (operation.path.endsWith('/get')) return { id: 91, status: 'indexed' }
    return operation.name === 'forbidden'
      ? { code: 1050100000, data: null }
      : { code: 0, data: [{ id: 501 }] }
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'knowledge:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'probe', lookup,
    probes: [
      { name: 'allowed', path: '/project/ai/knowledge/retrieve', method: 'POST',
        evidenceFields: { code: 'code', evidenceId: 'data.0.id' } },
      { name: 'forbidden', path: '/project/ai/knowledge/retrieve', method: 'POST',
        returnEnvelope: true, acceptBusinessCodes: [1050100000],
        evidenceFields: { code: 'code' } }
    ], verify } } }

  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()

  assert.deepEqual(calls, ['/entity/page', 'allowed', 'forbidden', '/entity/get'])
  assert.deepEqual(result.resources[0].probes, {
    allowed: { code: 0, evidenceId: 501 },
    forbidden: { code: 1050100000 }
  })
})

test('reference mode reuses and verifies an existing API entity without creating it', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-reference-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const calls = []
  const api = { request: async (operation) => {
    calls.push(operation.path)
    return operation.path.endsWith('/page') ? [{ id: 91 }] : { id: 91, status: 'active' }
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'reference', lookup, verify } } }

  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()

  assert.deepEqual(calls, ['/entity/page', '/entity/get'])
  assert.equal(result.resources[0].created, false)
  assert.equal((await new ProvisioningEngine({ api, store, contract, plan }).cleanupPlan()).length, 0)
})

test('lifecycle mode runs real transitions before final verification', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-lifecycle-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const calls = []
  let status = 'draft'
  const api = { request: async (operation) => {
    calls.push(operation.path)
    if (operation.path.endsWith('/page')) return []
    if (operation.path.endsWith('/create')) return { id: 92 }
    if (operation.path.endsWith('/confirm')) {
      status = 'confirmed'
      return true
    }
    return { id: 92, status }
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'lifecycle', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    transitions: [{ name: 'confirm', path: '/entity/confirm', method: 'POST',
      observe: { path: '/entity/get', method: 'GET' },
      startWhen: { status: 'draft' },
      completeWhen: { status: 'confirmed' } }], verify,
    cleanup: { mode: 'environment' } } } }

  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()

  assert.deepEqual(calls, ['/entity/page', '/entity/create', '/entity/get',
    '/entity/confirm', '/entity/get', '/entity/get'])
  assert.equal(result.resources[0].cleanupMode, 'environment')
  assert.deepEqual(result.resources[0].transitions, { confirm: { completed: true } })
  assert.equal((await new ProvisioningEngine({ api, store, contract, plan }).cleanupPlan()).length, 0)
})

test('stage range resume retains a completed lifecycle resource outside the selected range', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-lifecycle-stage-range-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  let exists = false
  let status = 'draft'
  const api = { request: async (operation) => {
    if (operation.path === '/entity/page') return exists ? [{ id: 92 }] : []
    if (operation.path === '/entity/create') {
      exists = true
      return { id: 92 }
    }
    if (operation.path === '/entity/confirm') {
      status = 'confirmed'
      return true
    }
    if (operation.path === '/entity/get') return { id: 92, status }
    throw new Error(`unexpected operation ${operation.path}`)
  } }
  const stage = { mode: 'lifecycle', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    transitions: [{ name: 'confirm', path: '/entity/confirm', method: 'POST',
      observe: { path: '/entity/get', method: 'GET' },
      startWhen: { status: 'draft' }, completeWhen: { status: 'confirmed' } }],
    verify, cleanup: { mode: 'environment' } }
  const contract = { version: 1, stages: { entities: stage } }
  const fullPlan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:1' }] }
  } }

  await new ProvisioningEngine({ api, store, contract, plan: fullPlan }).run()
  const result = await new ProvisioningEngine({ api, store, contract,
    plan: { ...fullPlan, order: [] } }).run()

  assert.equal(result.resources[0].id, 92)
  assert.equal(result.resources[0].transitions.confirm.completed, true)

  stage.transitions[0].path = '/entity/confirm-v2'
  await assert.rejects(new ProvisioningEngine({ api, store, contract,
    plan: { ...fullPlan, order: [] } }).run(), /lifecycle fingerprint mismatch/)
})

test('lifecycle create response loss recovers creationPending without recreating', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-lifecycle-create-pending-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:1', password: 'plain-password', token: 'plain-token' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'lifecycle', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    transitions: [{ name: 'confirm', path: '/entity/confirm', method: 'POST',
      observe: { path: '/entity/get', method: 'GET' },
      startWhen: { status: 'draft' }, completeWhen: { status: 'confirmed' } }],
    verify, cleanup: { mode: 'environment' } } } }
  let exists = false
  let status = 'draft'
  let createCalls = 0
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/page')) return exists ? [{ id: 92 }] : []
    if (operation.path.endsWith('/create')) {
      createCalls += 1
      exists = true
      throw new Error('lifecycle create response lost after commit')
    }
    if (operation.path.endsWith('/confirm')) {
      status = 'confirmed'
      return true
    }
    return { id: 92, status }
  } }
  const engine = () => new ProvisioningEngine({ api, store, contract, plan })

  await assert.rejects(engine().run(), /lifecycle create response lost/)
  const pending = (await store.loadManifest()).resources[0]
  assert.equal(pending.creationPending, true)
  assert.equal(pending.created, true)
  assert.equal(pending.id, undefined)
  assert.equal(pending.cleanupMode, 'environment')
  assert.match(pending.contextFingerprint, /^[a-f0-9]{64}$/)
  assert.match(pending.contractFingerprint, /^[a-f0-9]{64}$/)
  assert.doesNotMatch(JSON.stringify(pending), /plain-password|plain-token/)
  assert.deepEqual(await engine().cleanupPlan(), [])

  const result = await engine().run()
  assert.equal(createCalls, 1)
  assert.equal(result.resources[0].id, 92)
  assert.equal(result.resources[0].created, true)
  assert.deepEqual(result.resources[0].transitions, { confirm: { completed: true } })
})

test('lifecycle completion fails closed when an observed response field is missing', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-lifecycle-missing-state-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  let actionCalls = 0
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/page')) return []
    if (operation.path.endsWith('/create')) return { id: 92 }
    if (operation.path.endsWith('/confirm')) {
      actionCalls += 1
      return true
    }
    return { id: 92 }
  } }
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { mode: 'lifecycle', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    transitions: [{ name: 'confirm', path: '/entity/confirm', method: 'POST',
      observe: { path: '/entity/get', method: 'GET' },
      startWhen: { status: 'draft' },
      completeWhen: { status: 'undefined' } }], verify,
    cleanup: { mode: 'environment' } } } }

  await assert.rejects(new ProvisioningEngine({ api, store, contract, plan }).run(),
    /confirm observed state is missing or non-scalar/)
  assert.equal(actionCalls, 0)
})

test('lifecycle transition rejects non-scalar and unknown source states without acting', async (t) => {
  for (const [name, observedStatus, expectedError] of [
    ['non-scalar', { value: 'draft' }, /observed state is missing or non-scalar/],
    ['unknown', 'cancelled', /observed state does not match startWhen or completeWhen/]
  ]) {
    await t.test(name, async (t) => {
      const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-lifecycle-invalid-state-'))
      t.after(() => rm(rootDir, { recursive: true, force: true }))
      let actionCalls = 0
      const api = { request: async (operation) => {
        if (operation.path.endsWith('/page')) return []
        if (operation.path.endsWith('/create')) return { id: 92 }
        if (operation.path.endsWith('/confirm')) {
          actionCalls += 1
          return true
        }
        return { id: 92, status: observedStatus }
      } }
      const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
      const plan = { runId: RUN_ID, order: ['entities'], stages: {
        entities: { items: [{ key: 'entity:1' }] }
      } }
      const contract = { version: 1, stages: { entities: { mode: 'lifecycle', lookup,
        create: { path: '/entity/create', method: 'POST', idPath: 'id' },
        transitions: [{ name: 'confirm', path: '/entity/confirm', method: 'POST',
          observe: { path: '/entity/get', method: 'GET' },
          startWhen: { status: 'draft' }, completeWhen: { status: 'confirmed' } }],
        verify, cleanup: { mode: 'environment' } } } }

      await assert.rejects(new ProvisioningEngine({ api, store, contract, plan }).run(),
        expectedError)
      assert.equal(actionCalls, 0)
    })
  }
})

test('lifecycle resumes a transition whose action succeeded before its response was lost', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-lifecycle-resume-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await store.saveCheckpoint({ version: 1, runId: RUN_ID, completed: {}, resources: [
    { stage: 'tenants', key: 'tenant:1', id: 44, created: false,
      cleanupMode: 'environment', verification: { id: 44 } },
    { stage: 'tenants', key: 'tenant:2', id: 55, created: false,
      cleanupMode: 'environment', verification: { id: 55 } }
  ] })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    actors: { items: [
      { key: 'owner:1', username: 'owner' },
      { key: 'owner:2', username: 'wrong-owner' },
      { key: 'submitter:1', username: 'submitter' },
      { key: 'submitter:2', username: 'wrong-submitter' }
    ] },
    entities: { items: [{ key: 'entity:1', tenantKey: 'tenant:1',
      ownerKey: 'owner:1', submitterKey: 'submitter:1' }] }
  } }
  const transition = (name, start, expected) => ({ name, path: `/entity/${name}`, method: 'POST',
    observe: { path: '/entity/status', method: 'GET',
      queryTemplate: { id: '${result.id}' } },
    startWhen: { status: start },
    completeWhen: { status: expected } })
  const contract = { version: 1, stages: { entities: { mode: 'lifecycle', lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' },
    transitions: [transition('confirm', 'draft', 'confirmed'),
      transition('reverse', 'confirmed', 'reversed')],
    verify, cleanup: { mode: 'environment' } } } }
  let status
  let loseReverseResponse = true
  const calls = []
  const observedActors = []
  const api = { request: async (operation, context) => {
    calls.push(operation.path)
    if (operation.path.endsWith('/page')) return status ? [{ id: 92 }] : []
    if (operation.path.endsWith('/create')) {
      status = 'draft'
      return { id: 92 }
    }
    if (operation.path.endsWith('/confirm')) {
      status = 'confirmed'
      return true
    }
    if (operation.path.endsWith('/reverse')) {
      status = 'reversed'
      if (loseReverseResponse) throw new Error('response lost after reverse committed')
      return true
    }
    if (operation.path.endsWith('/status')) {
      observedActors.push([context.tenantId, context.owner.username, context.submitter.username])
    }
    return { id: 92, status }
  } }
  const engine = new ProvisioningEngine({ api, store, contract, plan })

  await assert.rejects(engine.run(), /response lost after reverse committed/)
  const interruptedCheckpoint = await store.loadCheckpoint()
  const interrupted = interruptedCheckpoint.resources.find((entry) => entry.key === 'entity:1')
  assert.equal(interrupted.created, true)
  assert.equal(interrupted.cleanupMode, 'environment')
  assert.equal(interrupted.tenantId, 44)
  assert.equal(interrupted.ownerKey, 'owner:1')
  assert.equal(interrupted.submitterKey, 'submitter:1')
  assert.deepEqual(interrupted.transitions, { confirm: { completed: true } })
  assert.deepEqual((await store.loadManifest()).resources.find(
    (entry) => entry.key === 'entity:1').transitions, { confirm: { completed: true } })

  loseReverseResponse = false
  contract.stages.entities.cleanup = { path: '/entity/delete', method: 'DELETE' }
  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()
  const resource = result.resources.find((entry) => entry.key === 'entity:1')
  const manifestResource = (await store.loadManifest()).resources.find(
    (entry) => entry.key === 'entity:1')

  assert.equal(calls.filter((path) => path.endsWith('/confirm')).length, 1)
  assert.equal(calls.filter((path) => path.endsWith('/reverse')).length, 1)
  assert.equal(calls.filter((path) => path.endsWith('/page')).length, 1)
  assert.equal(calls.filter((path) => path.endsWith('/create')).length, 1)
  assert.equal(resource.created, true)
  assert.equal(resource.tenantId, 44)
  assert.equal(resource.ownerKey, 'owner:1')
  assert.equal(resource.submitterKey, 'submitter:1')
  assert.equal(resource.cleanupMode, 'environment')
  assert.deepEqual(observedActors.at(-1), [44, 'owner', 'submitter'])
  assert.deepEqual(resource.transitions, {
    confirm: { completed: true }, reverse: { completed: true }
  })
  assert.equal(resource.verification.status, 'reversed')
  assert.deepEqual(manifestResource, resource)
})

test('lifecycle resume rejects same-key context and contract drift before any API call', async (t) => {
  const variants = [
    ['owner username', ({ plan }) => { plan.stages.actors.items[0].username = 'changed-owner' }],
    ['owner credential', ({ plan }) => { plan.stages.actors.items[0].password = 'changed-secret' }],
    ['submitter username', ({ plan }) => {
      plan.stages.actors.items[1].username = 'changed-submitter'
    }],
    ['submitter credential', ({ plan }) => {
      plan.stages.actors.items[1].accessToken = 'changed-token'
    }],
    ['item payload', ({ plan }) => { plan.stages.entities.items[0].amount = 999 }],
    ['transition payload', ({ contract }) => {
      contract.stages.entities.transitions[0].bodyTemplate.reason = 'changed'
    }],
    ['reconcile payload', ({ contract }) => {
      contract.stages.entities.reconcile[0].bodyTemplate.reason = 'changed'
    }],
    ['tenant id', async ({ store }) => {
      await mutateMirroredResources(store, (resources) => {
        const tenant = resources.find((resource) => resource.key === 'tenant:1')
        tenant.id = 72
        tenant.verification.id = 72
      })
    }],
    ['tenant missing', async ({ store }) => {
      await mutateMirroredResources(store, (resources) => {
        resources.splice(resources.findIndex((resource) => resource.key === 'tenant:1'), 1)
      })
    }],
    ['removed item', ({ plan }) => { plan.stages.entities.items = [] }]
  ]
  for (const [name, mutate] of variants) {
    await t.test(name, async (t) => {
      const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-lifecycle-fingerprint-'))
      t.after(() => rm(rootDir, { recursive: true, force: true }))
      const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
      const plan = { runId: RUN_ID, order: ['prefix', 'entities'], stages: {
        prefix: { items: [{ key: 'tenant:1' }] },
        actors: { items: [
          { key: 'owner:1', username: 'owner', password: 'not-persisted' },
          { key: 'submitter:1', username: 'submitter', accessToken: 'not-persisted-either' }
        ] },
        entities: { items: [{ key: 'entity:1', tenantKey: 'tenant:1', ownerKey: 'owner:1',
          submitterKey: 'submitter:1', amount: 100 }] }
      } }
      const contract = { version: 1, stages: {
        prefix: { mode: 'reference',
          lookup: { path: '/prefix/page', method: 'GET', idPath: 'id' },
          verify: { path: '/prefix/get', method: 'GET', idPath: 'id',
            evidenceFields: { id: 'id', status: 'status' } } },
        entities: { mode: 'lifecycle', lookup,
        create: { path: '/entity/create', method: 'POST', idPath: 'id' },
        reconcile: [{ name: 'bind', path: '/entity/reconcile', method: 'PUT',
          bodyTemplate: { id: '${result.id}', reason: 'initial' } }],
        transitions: [{ name: 'confirm', path: '/entity/confirm', method: 'POST',
          bodyTemplate: { id: '${result.id}', reason: 'initial' },
          observe: { path: '/entity/status', method: 'GET' },
          startWhen: { status: 'draft' }, completeWhen: { status: 'confirmed' } }],
        verify, cleanup: { mode: 'environment' } } } }
      let apiCalls = 0
      const api = { request: async (operation) => {
        apiCalls += 1
        if (operation.path === '/prefix/page') return [{ id: 71 }]
        if (operation.path === '/prefix/get') return { id: 71, status: 'active' }
        if (operation.path.endsWith('/page')) return []
        if (operation.path.endsWith('/create')) return { id: 92 }
        if (operation.path.endsWith('/status')) return { id: 92, status: 'draft' }
        throw new Error('response lost before action outcome was known')
      } }

      await assert.rejects(new ProvisioningEngine({ api, store, contract, plan }).run(),
        /response lost/)
      const pending = (await store.loadCheckpoint()).resources.find(
        (resource) => resource.stage === 'entities' && resource.key === 'entity:1')
      assert.match(pending.contextFingerprint, /^[a-f0-9]{64}$/)
      assert.match(pending.lifecycleFingerprint, /^[a-f0-9]{64}$/)
      assert.equal(JSON.stringify(pending).includes('not-persisted'), false)

      await mutate({ plan, contract, store })
      apiCalls = 0
      await assert.rejects(new ProvisioningEngine({ api, store, contract, plan }).run(),
        /pending lifecycle/)
      assert.equal(apiCalls, 0)
    })
  }
})

test('duplicate checkpoint and manifest resources fail closed before run or cleanup API calls', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-duplicate-resource-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const duplicate = { stage: 'entities', key: 'entity:1', id: 92, created: true,
    cleanupMode: 'api' }
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:1' }] }
  } }
  const contract = { version: 1, stages: { entities: { lookup,
    create: { path: '/entity/create', method: 'POST', idPath: 'id' }, verify,
    cleanup: { path: '/entity/delete', method: 'DELETE' } } } }
  let apiCalls = 0
  const api = { request: async () => { apiCalls += 1; return [] } }
  const engine = new ProvisioningEngine({ api, store, contract, plan })

  await store.saveCheckpoint({ version: 1, runId: RUN_ID, completed: {},
    resources: [duplicate, { ...duplicate, id: 93 }] })
  await assert.rejects(engine.run(), /duplicate provisioning resource entities:entity:1/)
  assert.equal(apiCalls, 0)

  await store.saveManifest({ version: 1, runId: RUN_ID,
    resources: [duplicate, { ...duplicate, id: 93 }] })
  await assert.rejects(engine.cleanupPlan(), /duplicate provisioning resource entities:entity:1/)
  await assert.rejects(engine.cleanup(), /duplicate provisioning resource entities:entity:1/)
  assert.equal(apiCalls, 0)
})
