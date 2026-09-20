import assert from 'node:assert/strict'
import test from 'node:test'

import { readFile } from 'node:fs/promises'

import { validateProvisioningContract } from '../contract.mjs'
import { ProvisioningEngine } from '../engine.mjs'
import { resolveMenuAncestorClosure } from '../menu-closure.mjs'
import { buildProvisioningPlan } from '../plan.mjs'
import { buildRepositoryContractReport } from '../repository-contract.mjs'
import { parseSeedMenuCatalog, parseSeedRoleMatrix } from '../seed-role-matrix.mjs'

const RUN_ID = 'trial-20260729abcd'

test('seed role matrix parses exactly eight project roles without granting every menu', async () => {
  const seed = await readFile(new URL('../../../../db/seed.sql', import.meta.url), 'utf8')
  const matrix = parseSeedRoleMatrix(seed)
  const catalog = parseSeedMenuCatalog(seed)

  assert.deepEqual(catalog[7928], {
    id: 7928, permission: 'project:process-handover:update', parentId: 7927, type: 3
  })
  assert.equal(catalog[7927].parentId, 7800)
  assert.equal(catalog[7800].parentId, 0)

  assert.deepEqual(Object.keys(matrix).sort(), [
    'project_dispatcher', 'project_finance', 'project_leader', 'project_prod_admin',
    'project_purchase', 'project_worker', 'project_workshop_manager',
    'project_workshop_stat'
  ])
  assert.deepEqual(Object.fromEntries(Object.entries(matrix)
    .map(([role, value]) => [role, value.dataScope])), {
    project_leader: 1,
    project_prod_admin: 1,
    project_dispatcher: 1,
    project_workshop_manager: 4,
    project_workshop_stat: 3,
    project_worker: 5,
    project_purchase: 1,
    project_finance: 1
  })
  for (const [role, value] of Object.entries(matrix)) {
    assert.ok(value.permissionCodes.length > 0, `${role} permissions`)
    assert.equal(new Set(value.permissionCodes).size, value.permissionCodes.length)
    assert.equal(new Set(value.permissionMenuIds).size, value.permissionMenuIds.length)
    assert.equal(value.permissionMenuIds.length, value.permissionCodes.length)
  }
  assert.equal('directMenuIds' in matrix.project_worker, false)
  assert.deepEqual(matrix.project_worker.permissionMenuIds.sort((left, right) => left - right),
    [7808, 7927, 7928, 7936])
  assert.deepEqual(Object.fromEntries(Object.entries(matrix)
    .map(([role, value]) => [role, value.permissionMenuIds.length])), {
    project_leader: 121, project_prod_admin: 124, project_dispatcher: 64,
    project_workshop_manager: 27, project_workshop_stat: 18, project_worker: 4,
    project_purchase: 33, project_finance: 17
  })
})

test('plan assigns deterministic project ownership and defers four completions to the last stage', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const accounts = new Map(plan.stages.accounts.items.map((item) => [item.key, item]))

  assert.equal(plan.order.at(-1), 'projectCompletion')
  assert.equal(plan.stages.projectCompletion.items.length, 4)
  for (const project of plan.stages.projects.items) {
    const owner = accounts.get(project.ownerKey)
    assert.ok(owner)
    assert.equal(owner.roleCode, 'project_leader')
    assert.equal(project.ownerDeptKey, owner.departmentKey)
    assert.equal(project.desiredStatus, 'opened')
    assert.equal(project.finalStatus,
      project.pool === 'sharedCompleted' ? 'completed' : 'opened')
  }
  assert.deepEqual(plan.stages.projectCompletion.items.map((item) => item.projectKey),
    plan.stages.projects.items.filter((item) => item.pool === 'sharedCompleted')
      .map((item) => item.key))
  for (const completion of plan.stages.projectCompletion.items) {
    assert.equal(completion.runnable, true)
    assert.deepEqual(completion.blockers, [])
    assert.deepEqual(completion.requiredFacts.map((fact) => fact.name), [
      'technicalPreparation', 'processTasks', 'handovers', 'workReports',
      'acceptance', 'inbound', 'outbound', 'stockLedgers', 'delivery', 'warranty'
    ])
    assert.equal(completion.requiredFacts.find((fact) => fact.name === 'processTasks').minimum, 60)
    assert.equal(completion.requiredFacts.find((fact) => fact.name === 'handovers').minimum, 59)
    assert.deepEqual(completion.requiredProjectStatusPath.slice(0, 2),
      ['opened', 'technical_preparing'])
    assert.equal(completion.requiredProjectStatusPath.at(-1), 'warranty')
    for (const fact of completion.requiredFacts) {
      assert.equal(fact.projectKey, completion.projectKey)
      assert.ok(plan.stages[fact.stage])
      assert.equal(fact.evidenceFields.projectId, 'projectId')
      assert.equal('status' in fact.evidenceFields, fact.acceptedStatuses !== undefined)
      for (const key of fact.keys) {
        const source = plan.stages[fact.stage].items.find((item) => item.key === key)
        assert.equal(source?.projectKey, completion.projectKey)
      }
    }
  }
})

test('repository contract maps projects, contracts, role permissions and deferred completion to real APIs', () => {
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  const { roles, projects, contracts, technicalPrepares, deliverySignoffs,
    projectWarranty, projectCompletion } = report.contract.stages

  assert.doesNotThrow(() => validateProvisioningContract(report.contract))
  assert.equal(report.blockers.some((item) => ['roles', 'projects', 'contracts']
    .includes(item.stage)), false)

  assert.deepEqual(roles.reconcile.map((item) => item.name), [
    'assignRoleMenu', 'verifyRoleMenu', 'assignRoleDataScope', 'verifyRoleDataScope'
  ])
  assert.equal(roles.reconcile[0].path, '/system/permission/assign-role-menu')
  assert.equal(roles.reconcile[0].resolveSet.source.path, '/system/menu/list-all-simple')
  assert.equal(roles.reconcile[0].resolveSet.parentIdPath, 'parentId')
  assert.equal(roles.reconcile[0].resolveSet.includeAncestors, true)
  assert.equal(roles.reconcile[1].path, '/system/permission/list-role-menus')
  assert.equal(roles.reconcile[2].path, '/system/permission/assign-role-data-scope')
  assert.equal(roles.reconcile[3].path, '/system/role/get')

  assert.equal(projects.mode, 'lifecycle')
  assert.equal(projects.lookup.path, '/project/base/page')
  assert.equal(projects.lookup.paginate, true)
  assert.deepEqual(projects.lookup.matchFields, { projectCode: 'item.code' })
  assert.equal(projects.create.path, '/project/base/create')
  assert.equal(projects.create.bodyTemplate.ownerUserId, '${ref:ownerKey}')
  assert.equal(projects.create.bodyTemplate.ownerDeptId, '${ref:ownerDeptKey}')
  assert.equal(projects.transitions[0].path, '/project/base/transition')
  assert.deepEqual(projects.transitions[0].startWhen, { status: 'draft' })
  assert.deepEqual(projects.transitions[0].completeWhen, { status: 'opened' })
  assert.equal(projects.verify.evidenceMatches.ownerUserId, '${ref:ownerKey}')
  assert.equal(projects.verify.evidenceMatches.ownerDeptId, '${ref:ownerDeptKey}')

  assert.equal(contracts.mode, 'managed')
  assert.equal(contracts.lookup.path, '/project/contract/page')
  assert.equal(contracts.lookup.paginate, true)
  assert.deepEqual(contracts.lookup.matchFields, { contractNo: 'item.contractNo' })
  assert.equal(contracts.create.path, '/project/contract/create')
  assert.equal(contracts.reconcile[0].path, '/project/contract/bind')
  assert.deepEqual(contracts.verify.setEvidenceMatches,
    { projectIds: ['${ref:projectKey}'] })
  assert.deepEqual(contracts.cleanup, { mode: 'environment' })
  assert.equal('void' in contracts, false)

  assert.equal(technicalPrepares.mode, 'lifecycle')
  assert.equal(technicalPrepares.lookup.path, '/project/technical-prepare/page')
  assert.deepEqual(technicalPrepares.lookup.matchFields,
    { prepareNo: 'item.prepareNo', projectId: '${ref:projectKey}' })
  assert.equal(technicalPrepares.create.path, '/project/technical-prepare/create')
  assert.deepEqual(technicalPrepares.create.requiredFields, ['prepareNo', 'projectId'])
  assert.deepEqual(technicalPrepares.transitions.map((transition) => transition.name), ['confirm'])
  assert.equal(technicalPrepares.transitions[0].path, '/project/technical-prepare/confirm')
  assert.deepEqual(technicalPrepares.transitions[0].startWhen, { status: 'pending' })
  assert.deepEqual(technicalPrepares.transitions[0].completeWhen, { status: 'confirmed' })
  assert.deepEqual(technicalPrepares.verify.evidenceMatches,
    { prepareNo: 'item.prepareNo', projectId: '${ref:projectKey}', status: 'confirmed' })
  assert.deepEqual(technicalPrepares.cleanup, { mode: 'environment' })
  assert.equal(deliverySignoffs.mode, 'managed')
  assert.equal(deliverySignoffs.lookup.path, '/project/delivery-signoff/page')
  assert.equal(deliverySignoffs.create.path, '/project/delivery-signoff/create')
  assert.deepEqual(deliverySignoffs.create.requiredFields,
    ['signoffNo', 'projectId', 'outboundId', 'signoffDate'])
  assert.equal(deliverySignoffs.cleanup.mode, 'environment')
  assert.deepEqual(deliverySignoffs.verify.evidenceMatches,
    {
      signoffNo: 'item.signoffNo',
      projectId: '${ref:projectKey}',
      outboundId: '${ref:outboundKey}',
      status: 'signed'
    })
  assert.equal(projectWarranty.mode, 'reference')
  assert.equal(projectWarranty.verify.path, '/project/base/get')
  assert.deepEqual(projectWarranty.verify.evidenceMatches,
    { projectId: '${ref:projectKey}', status: 'warranty' })

  assert.equal(projectCompletion.mode, 'lifecycle')
  assert.equal(projectCompletion.existing, true)
  assert.equal('create' in projectCompletion, false)
  assert.equal(projectCompletion.transitions[0].path, '/project/base/transition')
  assert.deepEqual(projectCompletion.transitions[0].startWhen, { status: 'warranty' })
  assert.deepEqual(projectCompletion.transitions[0].completeWhen, { status: 'completed' })
  assert.deepEqual(projectCompletion.verify.evidenceMatches, {
    projectId: '${ref:projectKey}', ownerUserId: '${ref:ownerKey}',
    ownerDeptId: '${ref:projectKey:verification.ownerDeptId}',
    status: 'item.expectedStatus'
  })
  assert.equal('tenantId' in projectCompletion.verify.evidenceFields, false)
  assert.equal('tenantId' in (projectCompletion.verify.evidenceContext || {}), false)
  assert.equal(report.blockers.some((item) => item.stage === 'projectCompletion'), false)
})

test('engine resolves role menus by permission, rejects all-menu grants and records exact GET sets', async () => {
  const role = {
    key: 'role:participant:project_worker', name: 'project_worker', code: 'project_worker',
    permissionCodes: ['project:base:query'], permissionMenuIds: [7804],
    dataScope: 5, dataScopeDeptIds: []
  }
  const plan = { version: 1, runId: RUN_ID, order: ['roles'],
    stages: { roles: { items: [role] } } }
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  const contract = { ...report.contract, stages: { roles: report.contract.stages.roles } }
  const requests = []
  const api = { request: async (operation) => {
    requests.push(operation.path)
    if (operation.path === '/system/role/page') return { list: [{ id: 21,
      name: 'project_worker', code: 'project_worker' }], total: 1 }
    if (operation.path === '/system/menu/list-all-simple') return [
      { id: 7800, parentId: 0, name: 'project' },
      { id: 7804, parentId: 7800, name: 'project base' },
      { id: 7805, parentId: 7800, name: 'project create' }
    ]
    if (operation.path === '/system/permission/assign-role-menu') return true
    if (operation.path === '/system/permission/list-role-menus') return [7804, 7800]
    if (operation.path === '/system/permission/assign-role-data-scope') return true
    if (operation.path === '/system/role/get') {
      return { id: 21, name: 'project_worker', code: 'project_worker', sort: 10,
        status: 0, dataScope: 5, dataScopeDeptIds: [] }
    }
    throw new Error(`unexpected ${operation.path}`)
  } }
  const saved = []
  const store = {
    withRunLock: (callback) => callback(),
    loadCheckpoint: async () => null,
    loadManifest: async () => null,
    saveCheckpoint: async (value) => saved.push(structuredClone(value)),
    saveManifest: async () => {}
  }

  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()
  const resource = result.resources[0]
  assert.deepEqual(resource.reconcile.assignRoleMenu.resolved.menuIds, [7800, 7804])
  assert.deepEqual(resource.reconcile.verifyRoleMenu.evidence.menuIds, [7800, 7804])
  assert.deepEqual(resource.reconcile.verifyRoleDataScope.evidence,
    { dataScope: 5, dataScopeDeptIds: [] })
  assert.ok(saved.length >= 4)
  assert.deepEqual(requests, [
    '/system/role/page', '/system/menu/list-all-simple', '/system/permission/assign-role-menu',
    '/system/permission/list-role-menus', '/system/permission/assign-role-data-scope',
    '/system/role/get', '/system/role/get'
  ])
})

test('role reconciliation fails before assignment when the resolved set is every available menu', async () => {
  const plan = { version: 1, runId: RUN_ID, order: ['roles'], stages: { roles: { items: [{
    key: 'role:participant:project_worker', name: 'project_worker', code: 'project_worker',
    permissionCodes: ['project:base:query'], permissionMenuIds: [7804],
    dataScope: 5, dataScopeDeptIds: []
  }] } } }
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  let assignments = 0
  const api = { request: async (operation) => {
    if (operation.path === '/system/role/page') return { list: [{ id: 21,
      name: 'project_worker', code: 'project_worker' }], total: 1 }
    if (operation.path === '/system/menu/list-all-simple') return [
      { id: 7800, parentId: 0, name: 'project' },
      { id: 7804, parentId: 7800, name: 'project base' }
    ]
    if (operation.path === '/system/permission/assign-role-menu') assignments += 1
    throw new Error(`unexpected ${operation.path}`)
  } }
  const store = {
    withRunLock: (callback) => callback(), loadCheckpoint: async () => null,
    loadManifest: async () => null, saveCheckpoint: async () => {}, saveManifest: async () => {}
  }

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: { ...report.contract, stages: { roles: report.contract.stages.roles } },
    plan }).run(), /all-menu grant/)
  assert.equal(assignments, 0)
})

test('role reconciliation rejects a seed permission menu outside the target tenant package', async () => {
  const plan = { version: 1, runId: RUN_ID, order: ['roles'], stages: { roles: { items: [{
    key: 'role:participant:project_worker', name: 'project_worker', code: 'project_worker',
    permissionCodes: ['project:process-handover:update'], permissionMenuIds: [7928],
    dataScope: 5, dataScopeDeptIds: []
  }] } } }
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  let assignments = 0
  const api = { request: async (operation) => {
    if (operation.path === '/system/role/page') return { list: [{ id: 21,
      name: 'project_worker', code: 'project_worker' }], total: 1 }
    if (operation.path === '/system/menu/list-all-simple') return [
      { id: 7800, parentId: 0, name: 'project' },
      { id: 7927, parentId: 7800, name: 'handover' }
    ]
    if (operation.path === '/system/permission/assign-role-menu') assignments += 1
    throw new Error(`unexpected ${operation.path}`)
  } }
  const store = {
    withRunLock: (callback) => callback(), loadCheckpoint: async () => null,
    loadManifest: async () => null, saveCheckpoint: async () => {}, saveManifest: async () => {}
  }

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: { ...report.contract, stages: { roles: report.contract.stages.roles } },
    plan }).run(), /menu id 7928.*target tenant package/)
  assert.equal(assignments, 0)
})

test('menu closure rejects a package that contains the permission leaf but omits its parent', () => {
  assert.throws(() => resolveMenuAncestorClosure([
    { id: 7804, parentId: 7800, name: 'project base' }
  ], [7804], 'roles:project_worker:assignRoleMenu'),
  /menu ancestor 7800.*target tenant package/)
})

test('existing lifecycle never creates a missing completion project', async () => {
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  const plan = { version: 1, runId: RUN_ID, order: ['projectCompletion'], stages: {
    projectCompletion: { items: [{ key: 'project-completion:01',
      projectKey: 'project:sharedCompleted:01', expectedStatus: 'completed' }] }
  } }
  const api = { request: async (operation) => {
    if (operation.path === '/project/base/page') return { list: [], total: 0 }
    throw new Error(`side effect attempted: ${operation.path}`)
  } }
  const store = {
    withRunLock: (callback) => callback(), loadCheckpoint: async () => null,
    loadManifest: async () => null, saveCheckpoint: async () => {},
    saveManifest: async () => {}
  }

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: { ...report.contract, stages: {
      projectCompletion: report.contract.stages.projectCompletion
    } }, plan }).run(), /projectCompletion.*required reference does not exist/)
})

test('project completion rejects globally present facts that belong to another project', async () => {
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  const plan = { version: 1, runId: RUN_ID, order: ['projectCompletion'], stages: {
    projects: { items: [
      { key: 'project:sharedCompleted:01', code: 'P-01' },
      { key: 'project:isolatedDestructive:01', code: 'P-02' }
    ] },
    processTasks: { items: [{ key: 'process-task:other-project',
      projectKey: 'project:isolatedDestructive:01' }] },
    projectCompletion: {
      items: [{ key: 'project-completion:01',
        projectKey: 'project:sharedCompleted:01', expectedStatus: 'completed', runnable: true,
        requiredFacts: [{ name: 'processTasks', stage: 'processTasks', minimum: 1,
          projectKey: 'project:sharedCompleted:01',
          keys: ['process-task:other-project'],
          evidenceFields: { projectId: 'projectId', status: 'status' } }] }]
    }
  } }
  let apiCalls = 0
  const api = { request: async () => { apiCalls += 1; throw new Error('API must not run') } }
  const store = {
    withRunLock: (callback) => callback(), loadCheckpoint: async () => ({
      version: 1, runId: RUN_ID,
      completed: {
        'projects:project:sharedCompleted:01': { id: 301, created: true },
        'projects:project:isolatedDestructive:01': { id: 302, created: true },
        'processTasks:process-task:other-project': { id: 401, created: true }
      },
      resources: [
        { stage: 'projects', key: 'project:sharedCompleted:01', id: 301, created: true,
          verification: { id: 301, projectCode: 'P-01' } },
        { stage: 'projects', key: 'project:isolatedDestructive:01', id: 302, created: true,
          verification: { id: 302, projectCode: 'P-02' } },
        { stage: 'processTasks', key: 'process-task:other-project', id: 401, created: true,
          verification: { id: 401, projectId: 302, status: 'completed' } }
      ]
    }),
    loadManifest: async () => null,
    saveCheckpoint: async () => {},
    saveManifest: async () => {}
  }

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: { ...report.contract, stages: {
      projectCompletion: report.contract.stages.projectCompletion
    } }, plan }).run(), /projectCompletion.*processTasks.*same project/)
  assert.equal(apiCalls, 0)
})

test('project completion rejects an execution tenant different from its persisted source project', async () => {
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  const plan = { version: 1, runId: RUN_ID, order: ['projectCompletion'], stages: {
    tenants: { items: [
      { key: 'tenant:participant' }, { key: 'tenant:control' }
    ] },
    projects: { items: [{ key: 'project:sharedCompleted:01', code: 'P-01',
      tenantKey: 'tenant:participant' }] },
    projectCompletion: { items: [{ key: 'project-completion:01',
      projectKey: 'project:sharedCompleted:01', tenantKey: 'tenant:control',
      expectedStatus: 'completed' }] }
  } }
  let apiCalls = 0
  const api = { request: async () => { apiCalls += 1; throw new Error('API must not run') } }
  const resources = [
    { stage: 'tenants', key: 'tenant:participant', id: 11, created: true,
      verification: { id: 11 } },
    { stage: 'tenants', key: 'tenant:control', id: 12, created: true,
      verification: { id: 12 } },
    { stage: 'projects', key: 'project:sharedCompleted:01', id: 301, created: true,
      tenantId: 11, verification: { id: 301, projectCode: 'P-01' } }
  ]
  const store = {
    withRunLock: (callback) => callback(), loadCheckpoint: async () => ({
      version: 1, runId: RUN_ID,
      completed: Object.fromEntries(resources.map((resource) =>
        [`${resource.stage}:${resource.key}`, { id: resource.id, created: resource.created }])),
      resources
    }),
    loadManifest: async () => null, saveCheckpoint: async () => {}, saveManifest: async () => {}
  }

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: { ...report.contract, stages: {
      projectCompletion: report.contract.stages.projectCompletion
    } }, plan }).run(), /projectCompletion:.*execution tenant.*source project tenant/)
  assert.equal(apiCalls, 0)
})
