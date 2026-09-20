import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises'
import { hostname, tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import test from 'node:test'

import { ApiClient, ApiError, resolveTemplate } from '../api-client.mjs'
import { validateProvisioningContract } from '../contract.mjs'
import { assertBootstrapIdentity, parseCliArgs, runCli } from '../cli.mjs'
import { STAGE_ORDER } from '../constants.mjs'
import { ProvisioningEngine } from '../engine.mjs'
import { buildProvisioningPlan, renderDryRun, selectPlanStages } from '../plan.mjs'
import { ExternalRunStore, renameWithTransientRetry } from '../store.mjs'

const RUN_ID = 'trial-20260729abcd'
const WORKSPACE = resolve(import.meta.dirname, '../../../..')

test('atomic state publication retries transient Windows rename failures within budget', async () => {
  let attempts = 0
  const waits = []
  await renameWithTransientRetry('candidate.json', 'checkpoint.json', {
    renameFile: async () => {
      attempts += 1
      if (attempts < 3) throw Object.assign(new Error('temporarily locked'), { code: 'EPERM' })
    },
    wait: async (milliseconds) => waits.push(milliseconds)
  })

  assert.equal(attempts, 3)
  assert.deepEqual(waits, [25, 50])
})

function testStateDigest(runId, revision, previousDigest, resources) {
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

function operation(path, method = 'POST') {
  return { path, method, idPath: 'data', bodyTemplate: { name: '${item.name}' } }
}

function minimalContract() {
  const stage = (name) => ({
    lookup: { path: `/trial/${name}/find`, method: 'GET', listPath: 'data.list',
      idPath: 'id', queryTemplate: { key: '${item.key}' } },
    create: operation(`/trial/${name}/create`),
    verify: { path: `/trial/${name}/get`, method: 'GET', idPath: 'id',
      queryTemplate: { id: '${result.id}' }, evidenceFields: { id: 'id' } },
    cleanup: { path: `/trial/${name}/delete`, method: 'DELETE',
      bodyTemplate: { id: '${result.id}' } }
  })
  return {
    version: 1,
    baseUrl: 'http://127.0.0.1:49080/admin-api',
    bootstrapTenantId: 1,
    stages: Object.fromEntries(STAGE_ORDER.map((name) => [name, stage(name)]))
  }
}

test('deterministic full plan has the approved population and four project pools', () => {
  const first = buildProvisioningPlan({ runId: RUN_ID })
  const second = buildProvisioningPlan({ runId: RUN_ID })

  assert.deepEqual(first, second)
  assert.equal(first.counts.accounts, 108)
  assert.equal(first.counts.participantAccounts, 100)
  assert.equal(first.counts.controlAccounts, 8)
  assert.equal(first.counts.roles, 16)
  assert.equal(first.counts.roleTypes, 8)
  assert.equal(first.counts.tenants, 2)
  assert.equal(first.counts.projects, 24)
  assert.equal(first.counts.processTasks, 372)
  assert.equal(first.counts.handovers, 240)
  assert.equal(first.counts.processExecution, 20)
  assert.equal(first.counts.planApprovals, 80)
  assert.equal(first.counts.bpmTodos, 80)
  assert.deepEqual(first.counts.projectPools, {
    sharedActive: 12, sharedCompleted: 4, isolatedDestructive: 4, permissionCanary: 4
  })
  assert.equal(new Set(first.stages.accounts.items.map((item) => item.username)).size, 108)
})

test('dry-run is a redacted plan and does not expose credentials', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const output = JSON.stringify(renderDryRun(plan, {
    password: 'super-secret', accessToken: 'token-value', apiKey: 'key-value'
  }))

  assert.match(output, /"mode":"dry-run"/)
  assert.doesNotMatch(output, /super-secret|token-value|key-value/)
  assert.doesNotMatch(output, /"password"|"accessToken"|"apiKey"/)
})

test('phase selection preserves order and rejects invalid ranges', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const selected = selectPlanStages(plan, { fromStage: 'projects', throughStage: 'bpmTodos' })
  assert.deepEqual(selected.order,
    ['projects', 'contracts', 'technicalPrepares', 'processExecution',
      'processTasks', 'handovers', 'planApprovals', 'bpmTodos'])
  assert.throws(() => selectPlanStages(plan, { fromStage: 'missing' }), /unknown from-stage/)
  assert.throws(() => selectPlanStages(plan,
    { fromStage: 'bpmTodos', throughStage: 'projects' }), /invalid stage range/)
})

test('CLI parser requires explicit values and rejects conflicting modes', () => {
  assert.deepEqual(parseCliArgs([
    '--contract', 'contract.json', '--run-id', RUN_ID, '--dry-run',
    '--from-stage', 'projects', '--through-stage', 'bpmTodos'
  ]), {
    contractPath: 'contract.json', runId: RUN_ID, dryRun: true, cleanup: false,
    fromStage: 'projects', throughStage: 'bpmTodos'
  })
  assert.throws(() => parseCliArgs(['--dry-run', '--cleanup']), /cannot be combined/)
  assert.throws(() => parseCliArgs(['--contract']), /requires a value/)
})

test('CLI dry-run validates the full contract and performs no network or state writes', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-cli-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const contract = minimalContract()
  contract.stages.bpmTodos.start = operation('/bpm/process-instance/create')
  contract.stages.bpmTodos.todoLookup = {
    path: '/bpm/task/todo-page', method: 'GET', listPath: 'data.list'
  }
  const contractPath = join(rootDir, 'contract.json')
  await writeFile(contractPath, JSON.stringify(contract), 'utf8')
  let networkCalls = 0
  const output = []

  const result = await runCli([
    '--contract', contractPath, '--run-id', RUN_ID, '--dry-run'
  ], {
    workspaceRoot: WORKSPACE,
    fetchImpl: async () => { networkCalls += 1 },
    stdout: { write: (value) => output.push(value) },
    env: {}
  })

  assert.equal(result.mode, 'dry-run')
  assert.equal(networkCalls, 0)
  assert.match(output.join(''), /"accounts": 108/)
})

test('CLI rejects provisioning contracts outside the approved isolated endpoint', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-cli-base-url-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const contract = minimalContract()
  contract.baseUrl = 'https://production.example.test/admin-api'
  contract.stages.bpmTodos.start = operation('/bpm/process-instance/create')
  contract.stages.bpmTodos.todoLookup = {
    path: '/bpm/task/todo-page', method: 'GET', listPath: 'data.list'
  }
  const contractPath = join(rootDir, 'contract.json')
  await writeFile(contractPath, JSON.stringify(contract), 'utf8')

  await assert.rejects(runCli([
    '--contract', contractPath, '--run-id', RUN_ID, '--dry-run'
  ], { workspaceRoot: WORKSPACE, stdout: { write: () => {} }, env: {} }),
  /approved isolated base URL/)
})

test('CLI rejects a provisioning contract outside the approved bootstrap tenant', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-cli-tenant-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  for (const bootstrapTenantId of [undefined, 2]) {
    const contract = minimalContract()
    if (bootstrapTenantId === undefined) delete contract.bootstrapTenantId
    else contract.bootstrapTenantId = bootstrapTenantId
    contract.stages.bpmTodos.start = operation('/bpm/process-instance/create')
    contract.stages.bpmTodos.todoLookup = {
      path: '/bpm/task/todo-page', method: 'GET', listPath: 'data.list'
    }
    const contractPath = join(rootDir, `contract-${bootstrapTenantId ?? 'missing'}.json`)
    await writeFile(contractPath, JSON.stringify(contract), 'utf8')

    await assert.rejects(runCli([
      '--contract', contractPath, '--run-id', RUN_ID, '--dry-run'
    ], { workspaceRoot: WORKSPACE, stdout: { write: () => {} }, env: {} }),
    /approved bootstrap tenant 1/)
  }
})

test('CLI binds the bootstrap token to the approved runtime user id', async () => {
  const api = { request: async (operation) => {
    assert.deepEqual(operation, {
      path: '/system/user/profile/get', method: 'GET', auth: 'bootstrap'
    })
    return { id: 42 }
  } }

  await assert.doesNotReject(assertBootstrapIdentity(api, {
    TRIAL_ADMIN_USER_ID: '42'
  }))
  await assert.rejects(assertBootstrapIdentity(api, {
    TRIAL_ADMIN_USER_ID: '41'
  }), /does not match TRIAL_ADMIN_USER_ID/)
  await assert.rejects(assertBootstrapIdentity(api, {}),
    /TRIAL_ADMIN_USER_ID must be a positive integer/)
})

test('templates resolve recorded server IDs and runtime-only secret references', () => {
  const context = {
    item: { projectKey: 'project:one', credentialRef: 'TRIAL_PASSWORD', parentId: 0 },
    resolved: { 'project:one': { id: 991 } }
  }
  const result = resolveTemplate({
    projectId: '${ref:projectKey}', password: '${secretRef:item.credentialRef}',
    rootParentId: '${refOr:item.parentKey:item.parentId}',
    linkedParentId: '${refOr:item.projectKey:item.parentId}'
  }, context, { TRIAL_PASSWORD: 'runtime-only' })
  assert.deepEqual(result, {
    projectId: 991, password: 'runtime-only', rootParentId: 0, linkedParentId: 991
  })
  context.item.bpmnXml = '<role>${ref:projectKey}</role>'
  assert.equal(resolveTemplate('${nested:item.bpmnXml}', context, {}), '<role>991</role>')
  context.item.bpmnXml = "<flow>${planType == 'purchase'}:${ref:projectKey}</flow>"
  assert.equal(resolveTemplate('${nested:item.bpmnXml}', context, {}),
    "<flow>${planType == 'purchase'}:991</flow>")
  assert.throws(() => resolveTemplate('${ref:missingKey}', context, {}), /reference.*missingKey/)
  assert.throws(() => resolveTemplate('${refOr:item.parentKey:item.missingParentId}', context, {}),
    /reference or fallback.*missing/)
})

test('contract validation fails loudly for missing stages and unsafe database shortcuts', () => {
  const missing = minimalContract()
  delete missing.stages.bpmTodos
  assert.throws(() => validateProvisioningContract(missing), /missing stage bpmTodos/)

  const unsafe = minimalContract()
  unsafe.stages.bpmTodos.create.path = 'ACT_RU_TASK'
  assert.throws(() => validateProvisioningContract(unsafe), /database table access is forbidden/)
})

test('BPM contract requires a process start API and an authoritative todo lookup', () => {
  const contract = minimalContract()
  assert.throws(() => validateProvisioningContract(contract), /bpmTodos.*start/)

  contract.stages.bpmTodos.start = operation('/bpm/process-instance/create')
  contract.stages.bpmTodos.todoLookup = {
    path: '/bpm/task/todo-page', method: 'GET', listPath: 'data.list',
    queryTemplate: { processInstanceId: '${result.processInstanceId}' }
  }
  assert.doesNotThrow(() => validateProvisioningContract(contract))
})

test('contract validation rejects templates that omit declared required fields', () => {
  const contract = minimalContract()
  contract.stages.bpmTodos.start = operation('/bpm/process-instance/create')
  contract.stages.bpmTodos.todoLookup = {
    path: '/bpm/task/todo-page', method: 'GET', listPath: 'data.list'
  }
  contract.stages.projects.create.requiredFields = ['name', 'projectCode']
  assert.throws(() => validateProvisioningContract(contract), /projects.*projectCode/)
})

test('API client unwraps CommonResult and fails loudly on transport and business errors', async () => {
  const responses = [
    new Response(JSON.stringify({ code: 0, data: 42, msg: '' }), { status: 200 }),
    new Response(JSON.stringify({ code: 400, data: null, msg: 'invalid' }), { status: 200 }),
    new Response('unavailable', { status: 503 })
  ]
  const client = new ApiClient({ baseUrl: 'http://127.0.0.1:49080/admin-api',
    fetchImpl: async () => responses.shift(), maxAttempts: 1 })

  assert.equal(await client.request({ path: '/ok', method: 'GET' }), 42)
  await assert.rejects(client.request({ path: '/business', method: 'POST' }),
    (error) => error instanceof ApiError && error.kind === 'business')
  await assert.rejects(client.request({ path: '/http', method: 'POST' }),
    (error) => error instanceof ApiError && error.kind === 'http')
})

test('API client uses tenant visit headers for bootstrap cross-tenant requests', async () => {
  const tenantHeaders = []
  const client = new ApiClient({ baseUrl: 'http://127.0.0.1:49080/admin-api', tenantId: 1,
    fetchImpl: async (_url, options) => {
      tenantHeaders.push([options.headers['tenant-id'], options.headers['visit-tenant-id']])
      return new Response(JSON.stringify({ code: 0, data: true, msg: '' }), { status: 200 })
    }, maxAttempts: 1 })

  await client.request({ path: '/tenant-scoped', method: 'GET' }, { tenantId: 22 })
  await client.request({ path: '/bootstrap', method: 'GET' })

  assert.deepEqual(tenantHeaders, [['1', '22'], ['1', undefined]])
})

test('API client logs in each owner from runtime credentials and switches token and tenant per call', async () => {
  const calls = []
  const client = new ApiClient({ baseUrl: 'http://127.0.0.1:49080/admin-api',
    token: 'bootstrap-token', tenantId: 1,
    env: { ALICE_PASSWORD: 'alice-runtime', BOB_PASSWORD: 'bob-runtime' },
    fetchImpl: async (url, options) => {
      const body = options.body instanceof FormData ? options.body : JSON.parse(options.body || '{}')
      calls.push({ path: new URL(url).pathname, headers: options.headers, body })
      if (new URL(url).pathname.endsWith('/system/auth/login')) {
        return new Response(JSON.stringify({ code: 0, data: {
          accessToken: `token-${body.username}`, refreshToken: 'must-not-persist'
        }, msg: '' }), { status: 200 })
      }
      return new Response(JSON.stringify({ code: 0, data: true, msg: '' }), { status: 200 })
    }, maxAttempts: 1 })
  const alice = { username: 'alice1', credentialRef: 'ALICE_PASSWORD' }
  const bob = { username: 'bob01', credentialRef: 'BOB_PASSWORD' }

  await client.request({ path: '/owned', method: 'POST', bodyTemplate: { ok: true } },
    { owner: alice, tenantId: 11 })
  await client.request({ path: '/owned', method: 'POST', bodyTemplate: { ok: true } },
    { owner: bob, tenantId: 22 })
  await client.request({ path: '/owned', method: 'POST', bodyTemplate: { ok: true } },
    { owner: alice, tenantId: 11 })

  const logins = calls.filter((call) => call.path.endsWith('/system/auth/login'))
  const owned = calls.filter((call) => call.path.endsWith('/owned'))
  assert.deepEqual(logins.map((call) => [call.body.username, call.body.password,
    call.headers['tenant-id']]), [
    ['alice1', 'alice-runtime', '11'], ['bob01', 'bob-runtime', '22']
  ])
  assert.deepEqual(owned.map((call) => [call.headers.Authorization, call.headers['tenant-id']]), [
    ['Bearer token-alice1', '11'], ['Bearer token-bob01', '22'], ['Bearer token-alice1', '11']
  ])
  assert.equal(JSON.stringify(client).includes('alice-runtime'), false)
  assert.equal(JSON.stringify(client).includes('token-alice1'), false)
  await assert.rejects(client.request({ path: '/owned', method: 'GET',
    actor: 'misspelledActor' }), /actor misspelledActor is missing/)
})

test('API client uploads a real multipart file without overriding the boundary header', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-multipart-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const filePath = join(rootDir, 'attachment.pdf')
  await writeFile(filePath, 'real attachment bytes', 'utf8')
  let request
  const client = new ApiClient({ baseUrl: 'http://127.0.0.1:49080/admin-api',
    token: 'bootstrap-token', env: { TRIAL_ATTACHMENT_TEMPLATE: filePath },
    fetchImpl: async (_url, options) => {
      request = options
      return new Response(JSON.stringify({ code: 0, data: 'https://files.test/real.pdf', msg: '' }),
        { status: 200 })
    }, maxAttempts: 1 })

  const result = await client.request({ path: '/infra/file/upload', method: 'POST',
    multipartTemplate: {
      fields: { directory: 'trial/${runId}' },
      files: { file: { path: '${secret:TRIAL_ATTACHMENT_TEMPLATE}',
        name: '${item.fileName}', type: 'application/pdf' } }
    }
  }, { runId: RUN_ID, item: { fileName: 'evidence.pdf' } })

  assert.equal(result, 'https://files.test/real.pdf')
  assert.ok(request.body instanceof FormData)
  assert.equal(request.headers['Content-Type'], undefined)
  assert.equal(request.body.get('directory'), `trial/${RUN_ID}`)
  const file = request.body.get('file')
  assert.equal(file.name, 'evidence.pdf')
  assert.equal(file.type, 'application/pdf')
  assert.equal(await file.text(), 'real attachment bytes')
})

test('API client returns explicitly accepted business envelopes for negative probes', async () => {
  const client = new ApiClient({ baseUrl: 'http://127.0.0.1:49080/admin-api',
    fetchImpl: async () => new Response(JSON.stringify({
      code: 1050100000, data: null, msg: 'not found'
    }), { status: 200 }), maxAttempts: 1 })

  const result = await client.request({ path: '/project/ai/knowledge/retrieve', method: 'POST',
    returnEnvelope: true, acceptBusinessCodes: [1050100000] })

  assert.deepEqual(result, { code: 1050100000, data: null, msg: 'not found' })
})

test('external store refuses to write manifests or checkpoints inside the repository', async () => {
  assert.throws(() => new ExternalRunStore({ rootDir: join(WORKSPACE, '.trial-state'),
    workspaceRoot: WORKSPACE, runId: RUN_ID }), /outside the repository/)
})

test('external store writes atomic redacted checkpoints and manifests', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })

  await store.saveCheckpoint({ stage: 'accounts', completed: { a: { id: 1 } },
    accessToken: 'hidden', password: 'hidden-too' })
  await store.saveManifest({ runId: RUN_ID, resources: [{ id: 1 }], apiKey: 'hidden-key' })

  const checkpoint = await readFile(join(rootDir, RUN_ID, 'checkpoint.json'), 'utf8')
  const manifest = await readFile(join(rootDir, RUN_ID, 'manifest.json'), 'utf8')
  assert.doesNotMatch(checkpoint + manifest, /hidden|password|accessToken|apiKey/)
  assert.equal(JSON.parse(checkpoint).stage, 'accounts')
})

test('engine resumes completed work, looks up before create, and records only server IDs', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['tenants'], stages: { tenants: { items: [
    { key: 'tenant-a', name: 'A' }, { key: 'tenant-b', name: 'B' }
  ] } } }
  const calls = []
  let tenantBExists = false
  const api = {
    request: async (operation, context) => {
      calls.push([operation.path, context.item.key])
      if (operation.path.endsWith('/find')) {
        return context.item.key === 'tenant-a' || tenantBExists
          ? [{ id: context.item.key === 'tenant-a' ? 701 : 702 }] : []
      }
      if (operation.path.endsWith('/get')) return { id: context.item.key === 'tenant-a' ? 701 : 702 }
      tenantBExists = true
      return 702
    }
  }
  const contract = { version: 1, baseUrl: 'http://example.test', stages: {
    tenants: minimalContract().stages.tenants
  } }
  const engine = new ProvisioningEngine({ api, store, contract, plan })

  const result = await engine.run()
  assert.deepEqual(result.resources.map((entry) => entry.id), [701, 702])
  assert.deepEqual(calls, [
    ['/trial/tenants/find', 'tenant-a'],
    ['/trial/tenants/get', 'tenant-a'],
    ['/trial/tenants/find', 'tenant-b'],
    ['/trial/tenants/create', 'tenant-b'],
    ['/trial/tenants/get', 'tenant-b']
  ])

  calls.length = 0
  await engine.run()
  assert.deepEqual(calls, [
    ['/trial/tenants/find', 'tenant-a'],
    ['/trial/tenants/get', 'tenant-a'],
    ['/trial/tenants/find', 'tenant-b'],
    ['/trial/tenants/get', 'tenant-b']
  ])
})

test('managed create response loss persists and safely recovers creationPending intent', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-managed-create-pending-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    actors: { items: [
      { key: 'owner:1', username: 'owner', password: 'owner-plain-secret' },
      { key: 'submitter:1', username: 'submitter', accessToken: 'token-plain-secret' }
    ] },
    entities: { items: [{ key: 'entity:1', name: 'Managed', qty: '2.0000', ownerKey: 'owner:1',
      submitterKey: 'submitter:1' }] }
  } }
  const stage = minimalContract().stages.tenants
  stage.verify.evidenceFields.qty = 'qty'
  stage.verify.evidenceMatches = { qty: 'item.qty' }
  let exists = false
  let createCalls = 0
  let apiCalls = 0
  let loseCreateResponse = true
  const api = { request: async (operation) => {
    apiCalls += 1
    if (operation.path.endsWith('/find')) return exists ? [{ id: 701, name: 'Managed' }] : []
    if (operation.path.endsWith('/create')) {
      createCalls += 1
      exists = true
      if (loseCreateResponse) throw new Error('create response lost after commit')
      return { id: 701 }
    }
    return { id: 701, name: 'Managed', qty: 2 }
  } }
  const contract = { version: 1, stages: { entities: stage } }
  const engine = () => new ProvisioningEngine({ api, store, contract, plan })

  await assert.rejects(engine().run(), /create response lost/)
  const checkpointPending = (await store.loadCheckpoint()).resources[0]
  const manifestPending = (await store.loadManifest()).resources[0]
  assert.deepEqual(checkpointPending, manifestPending)
  assert.equal(checkpointPending.creationPending, true)
  assert.equal(checkpointPending.created, true)
  assert.equal(checkpointPending.id, undefined)
  assert.equal(checkpointPending.cleanupMode, 'api')
  assert.equal(checkpointPending.ownerKey, 'owner:1')
  assert.equal(checkpointPending.submitterKey, 'submitter:1')
  assert.match(checkpointPending.contextFingerprint, /^[a-f0-9]{64}$/)
  assert.match(checkpointPending.contractFingerprint, /^[a-f0-9]{64}$/)
  assert.doesNotMatch(JSON.stringify(checkpointPending), /owner-plain-secret|token-plain-secret/)
  await assert.rejects(engine().cleanupPlan(), /recover.*before API cleanup/)

  const originalName = plan.stages.entities.items[0].name
  plan.stages.entities.items[0].name = 'Hijacked'
  apiCalls = 0
  await assert.rejects(engine().run(), /creationPending fingerprint mismatch/)
  assert.equal(apiCalls, 0)
  plan.stages.entities.items[0].name = originalName

  delete stage.verify.evidenceMatches.qty
  stage.verify.numericEvidenceMatches = { qty: 'item.qty' }
  plan.stages.actors.items[0].mobile = '19900000001'

  exists = false
  await assert.rejects(engine().run(), /creationPending lookup returned no match/)
  assert.equal(createCalls, 1)

  exists = true
  loseCreateResponse = false
  const result = await engine().run()
  assert.equal(createCalls, 1)
  assert.equal(result.resources[0].id, 701)
  assert.equal(result.resources[0].created, true)
  assert.equal(result.resources[0].creationPending, undefined)
  assert.equal((await engine().cleanupPlan()).length, 1)
})

test('same runId concurrent engines fail closed before the second API call', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-run-lock-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const firstStore = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const secondStore = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant-a', name: 'A' }] }
  } }
  const contract = { version: 1, stages: { tenants: minimalContract().stages.tenants } }
  let releaseFirst
  let firstLookupStarted
  const firstStarted = new Promise((resolveStarted) => { firstLookupStarted = resolveStarted })
  const firstGate = new Promise((resolveGate) => { releaseFirst = resolveGate })
  let firstCalls = 0
  let secondCalls = 0
  const firstApi = { request: async (operation) => {
    firstCalls += 1
    if (operation.path.endsWith('/find')) {
      firstLookupStarted()
      await firstGate
      return [{ id: 701 }]
    }
    return { id: 701 }
  } }
  const secondApi = { request: async () => {
    secondCalls += 1
    return []
  } }

  const firstRun = new ProvisioningEngine({ api: firstApi, store: firstStore,
    contract, plan }).run()
  await firstStarted
  await assert.rejects(new ProvisioningEngine({ api: secondApi, store: secondStore,
    contract, plan }).run(), /run.*lock|already.*active/i)
  assert.equal(secondCalls, 0)
  await assert.rejects(new ProvisioningEngine({ api: secondApi, store: secondStore,
    contract, plan }).cleanup(), /run.*lock|already.*active/i)
  assert.equal(secondCalls, 0)
  releaseFirst()
  await firstRun
  assert.equal(firstCalls, 2)
})

test('run lock releases after failure and reclaims only a proven stale local owner', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-run-lock-lifecycle-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  let now = Date.parse('2026-07-29T00:00:00Z')
  const liveStore = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID,
    lockStaleMs: 1000, now: () => now, isProcessAlive: () => true })

  await assert.rejects(liveStore.withRunLock(async () => {
    throw new Error('operation failed')
  }), /operation failed/)
  assert.equal(await liveStore.withRunLock(async () => 'released'), 'released')

  const abandonedRelease = await liveStore.acquireRunLock()
  now += 2000
  const conservativeStore = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE,
    runId: RUN_ID, lockStaleMs: 1000, now: () => now, isProcessAlive: () => true })
  await assert.rejects(conservativeStore.acquireRunLock(), /run.*lock|already.*active/i)

  const recoveryStore = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE,
    runId: RUN_ID, lockStaleMs: 1000, now: () => now, isProcessAlive: () => false })
  const recoveredRelease = await recoveryStore.acquireRunLock()
  await recoveredRelease()
  await assert.rejects(abandonedRelease(), /ownership changed/)
})

for (const scenario of [
  { name: 'dead local', ownerHost: hostname(), alive: false, succeeds: true },
  { name: 'live local', ownerHost: hostname(), alive: true, succeeds: false },
  { name: 'dead remote', ownerHost: 'remote-host.invalid', alive: false, succeeds: false }
]) {
  test(`${scenario.name} orphan reclaim guard is handled conservatively`, async (t) => {
    const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-orphan-reclaim-'))
    t.after(() => rm(rootDir, { recursive: true, force: true }))
    const now = Date.parse('2026-07-29T00:00:10Z')
    const reclaimDir = join(rootDir, '.locks', `${RUN_ID}.reclaim`)
    await mkdir(reclaimDir, { recursive: true })
    await writeFile(join(reclaimDir, 'owner.json'), JSON.stringify({
      version: 1, token: 'orphan-reclaim-token', pid: 424242,
      hostname: scenario.ownerHost, acquiredAt: now - 5000
    }), 'utf8')
    const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID,
      lockStaleMs: 1000, now: () => now, isProcessAlive: () => scenario.alive })

    if (scenario.succeeds) {
      const release = await store.acquireRunLock()
      await release()
    } else {
      await assert.rejects(store.acquireRunLock(), /run.*lock|reclaim.*active/i)
    }
  })
}

test('run rejects checkpoint and manifest identity divergence before API calls', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-state-divergence-run-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const base = { version: 1, runId: RUN_ID, revision: 1, previousDigest: null,
    resources: [{ stage: 'tenants', key: 'tenant-a', id: 701, created: true,
      cleanupMode: 'api' }] }
  await store.saveCheckpoint({ ...base,
    stateDigest: testStateDigest(RUN_ID, 1, null, base.resources), completed: {
    'tenants:tenant-a': { id: 701, created: true }
  } })
  const divergentResources = [{ ...base.resources[0], id: 999 }]
  await store.saveManifest({ ...base, resources: divergentResources,
    stateDigest: testStateDigest(RUN_ID, 1, null, divergentResources) })
  let apiCalls = 0
  const engine = new ProvisioningEngine({ api: { request: async () => {
    apiCalls += 1
    return []
  } }, store, contract: { version: 1, stages: {
    tenants: minimalContract().stages.tenants
  } }, plan: { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant-a', name: 'A' }] }
  } } })

  await assert.rejects(engine.run(), /checkpoint.*manifest|state.*diverg/i)
  assert.equal(apiCalls, 0)
})

test('cleanup rejects checkpoint and manifest identity divergence before delete', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-state-divergence-cleanup-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const resource = { stage: 'tenants', key: 'tenant-a', id: 701, created: true,
    cleanupMode: 'api' }
  const divergentResources = [{ ...resource, id: 999 }]
  await store.saveCheckpoint({ version: 1, runId: RUN_ID, revision: 2,
    previousDigest: 'a'.repeat(64), completed: {}, resources: [resource],
    stateDigest: testStateDigest(RUN_ID, 2, 'a'.repeat(64), [resource]) })
  await store.saveManifest({ version: 1, runId: RUN_ID, revision: 2,
    previousDigest: 'a'.repeat(64), resources: divergentResources,
    stateDigest: testStateDigest(RUN_ID, 2, 'a'.repeat(64), divergentResources) })
  let deleteCalls = 0
  const engine = new ProvisioningEngine({ api: { request: async () => {
    deleteCalls += 1
    return true
  } }, store, contract: { version: 1, stages: {
    tenants: minimalContract().stages.tenants
  } }, plan: { runId: RUN_ID, order: [], stages: {} } })

  await assert.rejects(engine.cleanup(), /checkpoint.*manifest|state.*diverg/i)
  assert.equal(deleteCalls, 0)
})

test('checkpoint-ahead genesis repairs its manifest before create', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-state-repair-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const saveManifest = store.saveManifest.bind(store)
  let interruptMirror = true
  store.saveManifest = async (value) => {
    if (interruptMirror) {
      interruptMirror = false
      throw new Error('manifest mirror interrupted')
    }
    return saveManifest(value)
  }
  let createCalls = 0
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/find')) return []
    if (operation.path.endsWith('/create')) {
      createCalls += 1
      return 701
    }
    return { id: 701 }
  } }
  const contract = { version: 1, stages: { tenants: minimalContract().stages.tenants } }
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant-a', name: 'A' }] }
  } }

  await assert.rejects(new ProvisioningEngine({ api, store, contract, plan }).run(),
    /manifest mirror interrupted/)
  assert.equal(createCalls, 0)
  assert.equal(await store.loadManifest(), null)

  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()
  assert.equal(createCalls, 1)
  assert.equal(result.resources[0].id, 701)
  const checkpoint = await store.loadCheckpoint()
  const manifest = await store.loadManifest()
  assert.equal(checkpoint.revision, manifest.revision)
  assert.equal(checkpoint.stateDigest, manifest.stateDigest)
  assert.deepEqual(checkpoint.resources, manifest.resources)
})

test('manifest-ahead state fails closed before run API calls', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-state-manifest-ahead-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const resource = { stage: 'tenants', key: 'tenant-a', id: 701, created: false,
    cleanupMode: 'api' }
  const checkpointDigest = testStateDigest(RUN_ID, 1, null, [resource])
  await store.saveCheckpoint({ version: 1, runId: RUN_ID, revision: 1,
    previousDigest: null, stateDigest: checkpointDigest, completed: {}, resources: [resource] })
  await store.saveManifest({ version: 1, runId: RUN_ID, revision: 2,
    previousDigest: checkpointDigest,
    stateDigest: testStateDigest(RUN_ID, 2, checkpointDigest, [resource]),
    resources: [resource] })
  let apiCalls = 0
  const engine = new ProvisioningEngine({ api: { request: async () => {
    apiCalls += 1
    return []
  } }, store, contract: { version: 1, stages: {
    tenants: minimalContract().stages.tenants
  } }, plan: { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant-a', name: 'A' }] }
  } } })

  await assert.rejects(engine.run(), /revisions diverged/)
  assert.equal(apiCalls, 0)
})

for (const modernSide of ['checkpoint', 'manifest']) {
  test(`revisioned ${modernSide} upgrades a matching legacy mirror`, async (t) => {
    const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-state-mixed-upgrade-'))
    t.after(() => rm(rootDir, { recursive: true, force: true }))
    const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
    const resources = [{ stage: 'tenants', key: 'tenant-a', id: 701, created: false,
      cleanupMode: 'api' }]
    const modern = { version: 1, runId: RUN_ID, revision: 1, previousDigest: null,
      stateDigest: testStateDigest(RUN_ID, 1, null, resources), resources }
    const legacy = { version: 1, runId: RUN_ID, resources }
    await store.saveCheckpoint(modernSide === 'checkpoint'
      ? { ...modern, completed: {} } : { ...legacy, completed: {} })
    await store.saveManifest(modernSide === 'manifest' ? modern : legacy)

    await new ProvisioningEngine({ api: { request: async () => {
      throw new Error('API must not run')
    } }, store, contract: { version: 1, stages: {} },
    plan: { runId: RUN_ID, order: [], stages: {} } }).run()

    const checkpoint = await store.loadCheckpoint()
    const manifest = await store.loadManifest()
    assert.equal(checkpoint.revision, 1)
    assert.equal(manifest.revision, 1)
    assert.equal(checkpoint.stateDigest, manifest.stateDigest)
  })
}

test('mixed legacy and revisioned state rejects different resources before API calls', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-state-mixed-protocol-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await store.saveCheckpoint({ version: 1, runId: RUN_ID, completed: {}, resources: [
    { stage: 'tenants', key: 'other', id: 9, created: false, cleanupMode: 'api' }
  ] })
  await store.saveManifest({ version: 1, runId: RUN_ID, revision: 1,
    previousDigest: null, stateDigest: testStateDigest(RUN_ID, 1, null, []), resources: [] })
  let apiCalls = 0
  const engine = new ProvisioningEngine({ api: { request: async () => {
    apiCalls += 1
    return []
  } }, store, contract: { version: 1, stages: {
    tenants: minimalContract().stages.tenants
  } }, plan: { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant-a', name: 'A' }] }
  } } })

  await assert.rejects(engine.run(), /mixed provisioning state|diverg/i)
  assert.equal(apiCalls, 0)
})

test('mixed-state upgrade resumes after two mirror write interruptions', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-state-mixed-interrupt-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const resources = []
  await store.saveCheckpoint({ version: 1, runId: RUN_ID, revision: 1,
    previousDigest: null, stateDigest: testStateDigest(RUN_ID, 1, null, resources),
    completed: {}, resources })
  await store.saveManifest({ version: 1, runId: RUN_ID, resources })
  const saveManifest = store.saveManifest.bind(store)
  let failures = 2
  store.saveManifest = async (value) => {
    if (failures > 0) {
      failures -= 1
      throw new Error('mixed mirror interrupted')
    }
    return saveManifest(value)
  }
  const engine = () => new ProvisioningEngine({ api: { request: async () => {
    throw new Error('API must not run')
  } }, store, contract: { version: 1, stages: {} },
  plan: { runId: RUN_ID, order: [], stages: {} } })

  await assert.rejects(engine().run(), /mixed mirror interrupted/)
  await assert.rejects(engine().run(), /mixed mirror interrupted/)
  await assert.doesNotReject(engine().run())
  assert.equal((await store.loadManifest()).revision, 1)
})

test('state metadata rejects malformed and conflicting previousDigest values', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-state-parent-digest-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const resources = []
  const digest = testStateDigest(RUN_ID, 1, null, resources)
  await store.saveCheckpoint({ version: 1, runId: RUN_ID, revision: 1,
    previousDigest: 'not-a-digest', stateDigest: digest, completed: {}, resources })
  await store.saveManifest({ version: 1, runId: RUN_ID, revision: 1,
    previousDigest: null, stateDigest: digest, resources })
  const engine = () => new ProvisioningEngine({ api: { request: async () => {
    throw new Error('API must not run')
  } }, store, contract: { version: 1, stages: {} },
  plan: { runId: RUN_ID, order: [], stages: {} } })
  await assert.rejects(engine().run(), /previousDigest|metadata.*invalid/i)

  await store.saveCheckpoint({ version: 1, runId: RUN_ID, revision: 1,
    previousDigest: 'a'.repeat(64), stateDigest: digest, completed: {}, resources })
  await store.saveManifest({ version: 1, runId: RUN_ID, revision: 1,
    previousDigest: 'b'.repeat(64), stateDigest: digest, resources })
  await assert.rejects(engine().run(), /previousDigest|state.*diverg/i)
})

test('engine rejects fabricated or missing create IDs', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant-a', name: 'A' }] }
  } }
  const api = { request: async (operation) => operation.path.endsWith('/find') ? [] : null }
  const contract = { version: 1, baseUrl: 'http://example.test', stages: {
    tenants: minimalContract().stages.tenants
  } }

  await assert.rejects(new ProvisioningEngine({ api, store, contract, plan }).run(),
    /did not return an authoritative id/)
})

test('cleanup plan is derived from recorded resources in reverse creation order', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await store.saveManifest({ runId: RUN_ID, resources: [
    { stage: 'tenants', key: 'a', id: 11, tenantId: 21, created: true },
    { stage: 'tenants', key: 'b', id: 12, tenantId: 22, created: true },
    { stage: 'tenants', key: 'existing', id: 13, created: false }
  ] })
  const deleted = []
  const ids = { a: 11, b: 12, existing: 13 }
  const engine = new ProvisioningEngine({
    api: { request: async (operation, context) => {
      if (operation.path.endsWith('/find')) return [{ id: ids[context.item.key] }]
      deleted.push([context.result.id, context.tenantId])
      return true
    } },
    store, contract: { version: 1, stages: { tenants: minimalContract().stages.tenants } },
    plan: { runId: RUN_ID, order: [], stages: { tenants: { items: [
      { key: 'a' }, { key: 'b' }, { key: 'existing' }
    ] } } }
  })

  const cleanup = await engine.cleanupPlan()
  assert.deepEqual(cleanup.map((entry) => entry.id), [12, 11])
  await engine.cleanup()
  assert.deepEqual(deleted, [[12, 22], [11, 21]])
})

test('cleanup checkpoints each deletion and resumes after a failure', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await store.saveManifest({ runId: RUN_ID, resources: [
    { stage: 'tenants', key: 'a', id: 11, created: true },
    { stage: 'tenants', key: 'b', id: 12, created: true }
  ] })
  let fail = true
  const deleted = []
  const existing = new Set(['a', 'b'])
  const api = { request: async (operation, context) => {
    if (operation.path.endsWith('/find')) {
      return existing.has(context.item.key)
        ? [{ id: context.item.key === 'a' ? 11 : 12 }] : []
    }
    if (context.result.id === 11 && fail) throw new Error('stop')
    deleted.push(context.result.id)
    existing.delete(context.item.key)
    return true
  } }
  const engine = new ProvisioningEngine({ api, store,
    contract: { stages: { tenants: minimalContract().stages.tenants } },
    plan: { runId: RUN_ID, order: [], stages: { tenants: { items: [
      { key: 'a' }, { key: 'b' }
    ] } } } })

  await assert.rejects(engine.cleanup(), /stop/)
  fail = false
  await engine.cleanup()
  assert.deepEqual(deleted, [12, 11])
})

async function cleanupEngineFixture(t, api, configureStore = () => {}) {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-cleanup-observe-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await store.saveManifest({ runId: RUN_ID, resources: [
    { stage: 'tenants', key: 'tenant-a', id: 11, created: true, cleanupMode: 'api' }
  ] })
  configureStore(store)
  const stage = minimalContract().stages.tenants
  const engine = new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { tenants: stage } },
    plan: { runId: RUN_ID, order: [], stages: {
      tenants: { items: [{ key: 'tenant-a', name: 'A' }] }
    } } })
  return { engine, store, stage }
}

test('cleanup records an already absent natural-key resource without delete', async (t) => {
  let deleteCalls = 0
  const { engine, store } = await cleanupEngineFixture(t, {
    request: async (operation) => {
      if (operation.path.endsWith('/find')) return []
      deleteCalls += 1
      return true
    }
  })

  const result = await engine.cleanup()
  assert.equal(result.cleaned, 1)
  assert.equal(deleteCalls, 0)
  assert.equal((await store.loadManifest()).cleanup.completed['tenants:tenant-a'].id, 11)
})

test('cleanup rejects a natural-key resource whose authoritative id was reused', async (t) => {
  let deleteCalls = 0
  const { engine } = await cleanupEngineFixture(t, {
    request: async (operation) => {
      if (operation.path.endsWith('/find')) return [{ id: 99 }]
      deleteCalls += 1
      return true
    }
  })

  await assert.rejects(engine.cleanup(), /cleanup.*id.*mismatch|identity.*changed/i)
  assert.equal(deleteCalls, 0)
})

test('cleanup delete response loss observes absence and does not repeat delete', async (t) => {
  let exists = true
  let deleteCalls = 0
  const { engine, store } = await cleanupEngineFixture(t, {
    request: async (operation) => {
      if (operation.path.endsWith('/find')) return exists ? [{ id: 11 }] : []
      deleteCalls += 1
      exists = false
      throw new Error('delete response lost')
    }
  })

  await assert.rejects(engine.cleanup(), /delete response lost/)
  await engine.cleanup()
  assert.equal(deleteCalls, 1)
  assert.equal((await store.loadManifest()).cleanup.completed['tenants:tenant-a'].id, 11)
})

test('cleanup lookup response loss does not record completion', async (t) => {
  let lookupCalls = 0
  const { engine, store } = await cleanupEngineFixture(t, {
    request: async (operation) => {
      if (operation.path.endsWith('/find')) {
        lookupCalls += 1
        throw new Error('cleanup lookup response lost')
      }
      throw new Error('delete must not run')
    }
  })

  await assert.rejects(engine.cleanup(), /cleanup lookup response lost/)
  assert.equal(lookupCalls, 1)
  assert.equal((await store.loadManifest()).cleanup, undefined)
})

test('cleanup rejects an unstable paginated absence before completion', async (t) => {
  const pages = [
    [{ id: 21, name: 'B' }, { id: 22, name: 'C' }],
    [{ id: 23, name: 'D' }, { id: 24, name: 'E' }], [],
    [{ id: 20, name: 'A' }, { id: 21, name: 'B' }],
    [{ id: 23, name: 'D' }, { id: 24, name: 'E' }], []
  ]
  let deleteCalls = 0
  const { engine, store, stage } = await cleanupEngineFixture(t, {
    request: async (operation) => {
      if (operation.path.endsWith('/find')) return pages.shift()
      deleteCalls += 1
      return true
    }
  })
  Object.assign(stage.lookup, { paginate: true, listPath: 'list',
    queryTemplate: { key: '${item.key}', pageNo: 1, pageSize: 2 },
    matchFields: { name: 'item.name' } })

  await assert.rejects(engine.cleanup(), /pagination changed.*cleanup|cleanup.*pagination changed/i)
  assert.equal(deleteCalls, 0)
  assert.equal((await store.loadManifest()).cleanup, undefined)
})

test('cleanup fails before API when a stage has no safe natural-key lookup', async (t) => {
  let apiCalls = 0
  const { engine, stage } = await cleanupEngineFixture(t, {
    request: async () => { apiCalls += 1 }
  })
  delete stage.lookup.queryTemplate
  delete stage.lookup.matchFields

  await assert.rejects(engine.cleanup(), /safe.*lookup|natural-key lookup/i)
  assert.equal(apiCalls, 0)
})

test('cleanup fails before API for multi-operation cleanup without per-operation lookup', async (t) => {
  let apiCalls = 0
  const { engine, stage } = await cleanupEngineFixture(t, {
    request: async () => { apiCalls += 1 }
  })
  stage.cleanup = [stage.cleanup, { path: '/tenant/secondary-delete', method: 'DELETE' }]

  await assert.rejects(engine.cleanup(), /multi-operation cleanup.*authoritative lookup/i)
  assert.equal(apiCalls, 0)
})
