import assert from 'node:assert/strict'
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

function stageContract() {
  return {
    lookup: { path: '/tenant/find', method: 'GET', listPath: 'data.list' },
    create: { path: '/tenant/create', method: 'POST', idPath: 'id' },
    verify: { path: '/tenant/get', method: 'GET', idPath: 'id',
      evidenceFields: { id: 'id', tenantId: 'id', name: 'name' } },
    cleanup: { path: '/tenant/delete', method: 'DELETE' }
  }
}

function pagedStageContract() {
  const page = (path) => ({
    path, method: 'GET', listPath: 'list', idPath: 'id', paginate: true,
    queryTemplate: { pageNo: 1, pageSize: 2, code: '${item.code}' },
    matchFields: { code: 'item.code' }
  })
  return {
    mode: 'reference',
    lookup: page('/entity/lookup-page'),
    verify: {
      ...page('/entity/verify-page'),
      evidenceFields: { id: 'id', code: 'code' },
      evidenceMatches: { code: 'item.code' }
    }
  }
}

async function runPagedStage(t, api, configure = () => {}) {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-page-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const stage = pagedStageContract()
  configure(stage)
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    entities: { items: [{ key: 'entity:target', code: 'TARGET' }] }
  } }
  return new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { entities: stage } }, plan }).run()
}

function fixedReferenceStage(path, evidenceFields) {
  const operation = { path, method: 'GET', idPath: 'id' }
  return { mode: 'reference', lookup: operation,
    verify: { ...operation, evidenceFields: { id: 'id', ...evidenceFields } } }
}

test('engine resolves an explicit observer account without changing handover ownership', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-observer-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const plan = { runId: RUN_ID, order: ['accounts', 'handovers'], stages: {
    accounts: { items: [
      { key: 'account:reviewer', username: 'reviewer', credentialRef: 'PASSWORD' },
      { key: 'account:observer', username: 'observer', credentialRef: 'PASSWORD' }
    ] },
    handovers: { items: [{ key: 'handover:1', ownerKey: 'account:reviewer',
      observerKey: 'account:observer' }] }
  } }
  const contract = { version: 1, stages: {
    accounts: fixedReferenceStage('/seed/account', {}),
    handovers: { mode: 'derived',
      lookup: { path: '/handover/page', method: 'GET', idPath: 'id', actor: 'observer' },
      verify: { path: '/handover/get', method: 'GET', idPath: 'id', actor: 'observer',
        evidenceFields: { id: 'id' } } }
  } }
  const observed = []
  const api = { request: async (operation, context) => {
    if (operation.path === '/seed/account') {
      return [{ id: context.item.key === 'account:reviewer' ? 11 : 12 }]
    }
    observed.push({ path: operation.path, observer: context.observer?.key,
      owner: context.owner?.key })
    return operation.path === '/handover/page' ? [{ id: 21 }] : { id: 21 }
  } }

  await new ProvisioningEngine({ api, store, contract, plan }).run()
  assert.deepEqual(observed, [
    { path: '/handover/page', observer: 'account:observer', owner: 'account:reviewer' },
    { path: '/handover/get', observer: 'account:observer', owner: 'account:reviewer' }
  ])
})

async function runBpmTodoRows(t, rows) {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-bpm-todo-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const bpmTodos = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  }).contract.stages.bpmTodos
  const contract = { version: 1, stages: {
    tenants: fixedReferenceStage('/seed/tenant', {}),
    accounts: fixedReferenceStage('/seed/account', {}),
    projects: fixedReferenceStage('/seed/project', {}),
    planApprovals: fixedReferenceStage('/seed/approval', {
      processInstanceId: 'processInstanceId', applicantUserId: 'applicantUserId'
    }),
    bpmTodos
  } }
  const plan = { runId: RUN_ID,
    order: ['tenants', 'accounts', 'projects', 'planApprovals', 'bpmTodos'], stages: {
      tenants: { items: [{ key: 'tenant:participant' }] },
      accounts: { items: [{ key: 'account:submitter' }] },
      projects: { items: [{ key: 'project:01' }] },
      planApprovals: { items: [{ key: 'plan-approval:0001' }] },
      bpmTodos: { items: [{
        key: 'bpm-todo:0001', tenantKey: 'tenant:participant',
        submitterKey: 'account:submitter', projectKey: 'project:01',
        planApprovalKey: 'plan-approval:0001', expectedStatus: 1,
        expectedEndTime: null, expectedTaskDefinitionKey: 'plan_purchase'
      }] }
    } }
  const fixed = {
    '/seed/tenant': [{ id: 101 }], '/seed/account': [{ id: 111 }],
    '/seed/project': [{ id: 301 }],
    '/seed/approval': [{ id: 501, processInstanceId: 'process-501', applicantUserId: 111 }]
  }
  const api = { request: async (operation) => operation.path.startsWith('/seed/')
    ? fixed[operation.path] : rows }
  return new ProvisioningEngine({ api, store, contract, plan }).run()
}

test('BPM todo matching selects one active real node from history and fails closed otherwise',
  async (t) => {
    const completed = { id: 'task-history', processInstanceId: 'process-501',
      taskDefinitionKey: 'plan_purchase', assigneeUser: { id: 201 }, status: 2,
      endTime: '2026-07-29T10:00:00' }
    const active = { id: 'task-active', processInstanceId: 'process-501',
      taskDefinitionKey: 'plan_purchase', assigneeUser: { id: 201 }, status: 1,
      endTime: null }

    await t.test('history plus active', async (t) => {
      const result = await runBpmTodoRows(t, [completed, active])
      const task = result.resources.find((entry) => entry.stage === 'bpmTodos')
      assert.equal(task.id, 'task-active')
      assert.equal(task.verification.endTime, null)
    })
    await t.test('completed only', async (t) => {
      await assert.rejects(runBpmTodoRows(t, [completed]),
        /lookup found no existing resource|required reference does not exist/)
    })
    await t.test('duplicate running', async (t) => {
      await assert.rejects(runBpmTodoRows(t, [active, { ...active, id: 'task-active-2' }]),
        /lookup returned multiple matches/)
    })
    await t.test('wrong node', async (t) => {
      await assert.rejects(runBpmTodoRows(t,
        [{ ...active, taskDefinitionKey: 'plan_finance' }]),
      /lookup found no existing resource|required reference does not exist/)
    })
  })

test('real account contract records userId and tenantId through the engine', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-account-evidence-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const accounts = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  }).contract.stages.accounts
  const contract = { version: 1, stages: {
    tenants: fixedReferenceStage('/seed/tenant', {}),
    roles: fixedReferenceStage('/seed/role', {}),
    departments: fixedReferenceStage('/seed/department', {}),
    accounts
  } }
  const accountItem = { key: 'account:participant:project_purchase:001',
    username: 'o13purch001', name: 'O13 purchase 1',
    mobile: '19900000001',
    tenantKey: 'tenant:participant', roleKey: 'role:participant:project_purchase',
    departmentKey: 'department:participant:operations', credentialRef: 'TEST_PASSWORD' }
  const plan = { runId: RUN_ID,
    order: ['tenants', 'roles', 'departments', 'accounts'], stages: {
      tenants: { items: [{ key: 'tenant:participant' }] },
      roles: { items: [{ key: 'role:participant:project_purchase' }] },
      departments: { items: [{ key: 'department:participant:operations' }] },
      accounts: { items: [accountItem] }
    } }
  const fixed = {
    '/seed/tenant': [{ id: 101 }], '/seed/role': [{ id: 201 }],
    '/seed/department': [{ id: 301 }]
  }
  let accountMobile = null
  const api = { request: async (operation) => {
    if (operation.path.startsWith('/seed/')) return fixed[operation.path]
    if (operation.path === '/system/user/page') return { list: [{
      id: 401, username: accountItem.username, nickname: accountItem.name,
      deptId: 301, mobile: accountMobile, status: 0
    }], total: 1 }
    if (operation.path === '/system/user/get') return { id: 401, mobile: accountMobile }
    if (operation.path === '/system/user/update') {
      accountMobile = accountItem.mobile
      return true
    }
    if (operation.path === '/system/permission/assign-user-role') return true
    throw new Error(`unexpected API ${operation.path}`)
  } }

  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()
  const account = result.resources.find((entry) => entry.stage === 'accounts')
  assert.equal(account.verification.userId, 401)
  assert.equal(account.verification.tenantId, 101)
})

test('page lookup finds an exact match on the second page', async (t) => {
  const lookupPages = []
  const api = { request: async (operation) => {
    const pageNo = operation.queryTemplate?.pageNo
    if (operation.path.endsWith('/lookup-page')) {
      lookupPages.push(pageNo)
      return pageNo === 1
        ? { list: [{ id: 700, code: 'TARGET-OTHER' }], total: 2 }
        : { list: [{ id: 701, code: 'TARGET' }], total: 2 }
    }
    return { list: [{ id: 701, code: 'TARGET' }], total: 1 }
  } }

  const result = await runPagedStage(t, api, (stage) => {
    stage.lookup.queryTemplate.pageSize = 1
  })

  assert.deepEqual(lookupPages, [1, 2])
  assert.equal(result.resources[0].id, 701)
})

test('page lookup rejects exact duplicates found on later pages', async (t) => {
  const lookupPages = []
  const api = { request: async (operation) => {
    const pageNo = operation.queryTemplate?.pageNo
    lookupPages.push(pageNo)
    return { list: [{ id: 700 + pageNo, code: 'TARGET' }], total: 2 }
  } }

  await assert.rejects(runPagedStage(t, api, (stage) => {
    stage.lookup.queryTemplate.pageSize = 1
  }), /lookup returned multiple matches/)
  assert.deepEqual(lookupPages, [1, 2])
})

test('page lookup stops when the declared total is collected', async (t) => {
  const lookupPages = []
  const api = { request: async (operation) => {
    const pageNo = operation.queryTemplate?.pageNo
    if (operation.path.endsWith('/lookup-page')) {
      lookupPages.push(pageNo)
      return pageNo === 1
        ? { list: [{ id: 700, code: 'OTHER-1' }, { id: 701, code: 'OTHER-2' }], total: 3 }
        : { list: [{ id: 702, code: 'TARGET' }], total: 3 }
    }
    return { list: [{ id: 702, code: 'TARGET' }], total: 1 }
  } }

  await runPagedStage(t, api)

  assert.deepEqual(lookupPages, [1, 2])
})

test('page lookup without total stops on a short page', async (t) => {
  const lookupPages = []
  const api = { request: async (operation) => {
    const pageNo = operation.queryTemplate?.pageNo
    if (operation.path.endsWith('/lookup-page')) {
      lookupPages.push(pageNo)
      return pageNo === 1
        ? { list: [{ id: 700, code: 'OTHER-1' }, { id: 701, code: 'OTHER-2' }] }
        : { list: [{ id: 702, code: 'TARGET' }] }
    }
    return { list: [{ id: 702, code: 'TARGET' }] }
  } }

  await runPagedStage(t, api)

  assert.deepEqual(lookupPages, [1, 2])
})

test('page lookup fails loudly after the maximum page budget', async (t) => {
  let lookupCalls = 0
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/lookup-page')) {
      lookupCalls += 1
      return { list: [{ id: lookupCalls, code: `OTHER-${lookupCalls}` }] }
    }
    throw new Error('verify must not run')
  } }

  await assert.rejects(runPagedStage(t, api, (stage) => {
    stage.lookup.queryTemplate.pageSize = 1
    stage.lookup.maxPages = 3
  }), /pagination exceeded 3 page budget/)
  assert.equal(lookupCalls, 3)
})

test('page lookup rejects a repeated response page', async (t) => {
  let lookupCalls = 0
  const repeated = { list: [{ id: 700, code: 'OTHER' }], total: 3 }
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/lookup-page')) {
      lookupCalls += 1
      return repeated
    }
    throw new Error('verify must not run')
  } }

  await assert.rejects(runPagedStage(t, api, (stage) => {
    stage.lookup.queryTemplate.pageSize = 1
  }), /repeated page/)
  assert.equal(lookupCalls, 2)
})

test('page lookup rejects partially overlapping row ids before create', async (t) => {
  let createCalls = 0
  const api = { request: async (operation) => {
    const pageNo = operation.queryTemplate?.pageNo
    if (operation.path.endsWith('/lookup-page')) {
      return pageNo === 1
        ? { list: [{ id: 700, code: 'OTHER-A' }, { id: 701, code: 'OTHER-B' }], total: 4 }
        : { list: [{ id: 701, code: 'OTHER-B' }, { id: 702, code: 'OTHER-C' }], total: 4 }
    }
    if (operation.path.endsWith('/create')) {
      createCalls += 1
      return { id: 703 }
    }
    throw new Error('verification must not run')
  } }

  await assert.rejects(runPagedStage(t, api, (stage) => {
    delete stage.mode
    stage.create = { path: '/entity/create', method: 'POST', idPath: 'id' }
    stage.cleanup = { path: '/entity/delete', method: 'DELETE' }
  }), /duplicate row id|overlap/i)
  assert.equal(createCalls, 0)
})

test('page lookup reuses a target discovered by the required pre-create rescan', async (t) => {
  let lookupCalls = 0
  let createCalls = 0
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/lookup-page')) {
      lookupCalls += 1
      const scans = [
        { list: [{ id: 1, code: 'A' }, { id: 2, code: 'B' }], total: 4 },
        { list: [{ id: 4, code: 'D' }, { id: 5, code: 'E' }], total: 4 },
        { list: [{ id: 2, code: 'B' }, { id: 3, code: 'TARGET' }], total: 4 },
        { list: [{ id: 4, code: 'D' }, { id: 5, code: 'E' }], total: 4 }
      ]
      return scans[lookupCalls - 1]
    }
    if (operation.path.endsWith('/create')) {
      createCalls += 1
      return { id: 3 }
    }
    return { list: [{ id: 3, code: 'TARGET' }], total: 1 }
  } }

  const result = await runPagedStage(t, api, (stage) => {
    delete stage.mode
    stage.create = { path: '/entity/create', method: 'POST', idPath: 'id' }
    stage.cleanup = { path: '/entity/delete', method: 'DELETE' }
  })

  assert.equal(result.resources[0].id, 3)
  assert.equal(result.resources[0].created, false)
  assert.equal(createCalls, 0)
  assert.equal(lookupCalls, 4)
})

test('page lookup rejects an unstable pre-create rescan before create', async (t) => {
  let lookupCalls = 0
  let createCalls = 0
  const scans = [
    { list: [{ id: 1, code: 'A' }, { id: 2, code: 'B' }], total: 4 },
    { list: [{ id: 4, code: 'D' }, { id: 5, code: 'E' }], total: 4 },
    { list: [{ id: 2, code: 'B' }, { id: 6, code: 'X' }], total: 4 },
    { list: [{ id: 4, code: 'D' }, { id: 5, code: 'E' }], total: 4 }
  ]
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/lookup-page')) return scans[lookupCalls++]
    if (operation.path.endsWith('/create')) {
      createCalls += 1
      return { id: 7 }
    }
    throw new Error('verification must not run')
  } }

  await assert.rejects(runPagedStage(t, api, (stage) => {
    delete stage.mode
    stage.create = { path: '/entity/create', method: 'POST', idPath: 'id' }
    stage.cleanup = { path: '/entity/delete', method: 'DELETE' }
  }), /pagination.*changed|unstable/i)
  assert.equal(createCalls, 0)
  assert.equal(lookupCalls, 4)
})

for (const scenario of [
  {
    name: 'total appearing after an omitted first page',
    response: (pageNo) => pageNo === 1
      ? { list: [{ id: 700, code: 'OTHER-A' }] }
      : { list: [{ id: 701, code: 'OTHER-B' }], total: 2 },
    expected: /total appeared/
  },
  {
    name: 'total disappearing after the first page',
    response: (pageNo) => pageNo === 1
      ? { list: [{ id: 700, code: 'OTHER-A' }], total: 2 }
      : { list: [{ id: 701, code: 'OTHER-B' }] },
    expected: /total disappeared/
  },
  {
    name: 'total changing between pages',
    response: (pageNo) => pageNo === 1
      ? { list: [{ id: 700, code: 'OTHER-A' }], total: 2 }
      : { list: [{ id: 701, code: 'OTHER-B' }], total: 3 },
    expected: /total changed/
  },
  {
    name: 'a short page before the declared total',
    response: () => ({ list: [{ id: 700, code: 'OTHER-A' }], total: 3 }),
    expected: /before its declared total/
  }
]) {
  test(`page lookup rejects ${scenario.name} before create`, async (t) => {
    let createCalls = 0
    const api = { request: async (operation) => {
      if (operation.path.endsWith('/lookup-page')) {
        return scenario.response(operation.queryTemplate.pageNo)
      }
      if (operation.path.endsWith('/create')) {
        createCalls += 1
        return { id: 703 }
      }
      throw new Error('verification must not run')
    } }

    await assert.rejects(runPagedStage(t, api, (stage) => {
      delete stage.mode
      stage.lookup.queryTemplate.pageSize = scenario.name.includes('short page') ? 2 : 1
      stage.create = { path: '/entity/create', method: 'POST', idPath: 'id' }
      stage.cleanup = { path: '/entity/delete', method: 'DELETE' }
    }), scenario.expected)
    assert.equal(createCalls, 0)
  })
}

test('page-shaped lookup stays single-call unless paginate is explicitly true', async (t) => {
  let lookupCalls = 0
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/lookup-page')) {
      lookupCalls += 1
      return { list: [{ id: 701, code: 'TARGET' }], total: 2 }
    }
    return { list: [{ id: 701, code: 'TARGET' }], total: 1 }
  } }

  const result = await runPagedStage(t, api, (stage) => {
    delete stage.lookup.paginate
  })

  assert.equal(lookupCalls, 1)
  assert.equal(result.resources[0].id, 701)
})

test('page verification finds the created entity on the second page', async (t) => {
  const verifyPages = []
  const api = { request: async (operation) => {
    const pageNo = operation.queryTemplate?.pageNo
    if (operation.path.endsWith('/lookup-page')) {
      return { list: [{ id: 701, code: 'TARGET' }], total: 1 }
    }
    verifyPages.push(pageNo)
    return pageNo === 1
      ? { list: [{ id: 700, code: 'TARGET-OTHER' }], total: 2 }
      : { list: [{ id: 701, code: 'TARGET' }], total: 2 }
  } }

  const result = await runPagedStage(t, api, (stage) => {
    stage.verify.queryTemplate.pageSize = 1
  })

  assert.deepEqual(verifyPages, [1, 2])
  assert.deepEqual(result.resources[0].verification, { id: 701, code: 'TARGET' })
})

test('contract requires an authoritative verify API and evidence whitelist', () => {
  const contract = { version: 1, stages: { tenants: stageContract() } }
  assert.doesNotThrow(() => validateProvisioningContract(contract, { requiredStages: ['tenants'] }))

  delete contract.stages.tenants.verify
  assert.throws(() => validateProvisioningContract(contract, { requiredStages: ['tenants'] }),
    /tenants.*verify/)

  contract.stages.tenants = stageContract()
  contract.stages.tenants.verify.evidenceFields.password = 'credentials.password'
  assert.throws(() => validateProvisioningContract(contract, { requiredStages: ['tenants'] }),
    /sensitive verification evidence/)

  contract.stages.tenants = stageContract()
  contract.stages.tenants.lookup.matchFields = { id: '${secret:MATCH_SECRET}' }
  assert.throws(() => validateProvisioningContract(contract, { requiredStages: ['tenants'] }),
    /sensitive match template/)

  contract.stages.tenants = stageContract()
  contract.stages.tenants.verify.evidenceMatches = { id: '${secret:MATCH_SECRET}' }
  assert.throws(() => validateProvisioningContract(contract, { requiredStages: ['tenants'] }),
    /sensitive match template/)
})

test('contract validates explicit pagination shape and hard page budget', () => {
  const contract = { version: 1, stages: { tenants: stageContract() } }
  const validate = () => validateProvisioningContract(contract, { requiredStages: ['tenants'] })

  contract.stages.tenants.lookup = {
    path: '/tenant/page', method: 'GET', listPath: 'list', idPath: 'id', paginate: true,
    queryTemplate: { pageNo: 1, pageSize: 20 }, totalPath: 'total', maxPages: 5
  }
  assert.doesNotThrow(validate)

  for (const [field, value, expected] of [
    ['method', 'POST', /paginate.*GET/],
    ['listPath', undefined, /paginate.*listPath/],
    ['idPath', undefined, /paginate.*idPath/],
    ['queryTemplate', { pageNo: 0, pageSize: 20 }, /pageNo.*positive/],
    ['queryTemplate', { pageNo: 1, pageSize: 0 }, /pageSize.*positive/],
    ['totalPath', '', /totalPath/],
    ['maxPages', 101, /maxPages/]
  ]) {
    const operation = contract.stages.tenants.lookup
    const original = operation[field]
    if (value === undefined) delete operation[field]
    else operation[field] = value
    assert.throws(validate, expected)
    operation[field] = original
  }
})

test('contract requires paginated operations to start at page one', () => {
  const contract = { version: 1, stages: { tenants: stageContract() } }
  contract.stages.tenants.lookup = {
    path: '/tenant/page', method: 'GET', listPath: 'list', idPath: 'id', paginate: true,
    queryTemplate: { pageNo: 2, pageSize: 20 }
  }
  assert.throws(() => validateProvisioningContract(contract, { requiredStages: ['tenants'] }),
    /pageNo.*1/)
})

test('nullable verification evidence requires an explicit safe contract declaration', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-null-evidence-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant:participant', name: 'Participant' }] }
  } }
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/find')) return [{ id: 701 }]
    return { id: 701, name: 'Participant', endTime: null }
  } }

  const undeclared = stageContract()
  undeclared.verify.evidenceFields.endTime = 'endTime'
  await assert.rejects(new ProvisioningEngine({ api,
    store: new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID }),
    contract: { version: 1, stages: { tenants: undeclared } }, plan }).run(),
  /evidence endTime is missing/)

  const declared = stageContract()
  declared.verify.evidenceFields.endTime = 'endTime'
  declared.verify.allowNullEvidenceFields = ['endTime']
  const result = await new ProvisioningEngine({ api,
    store: new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID }),
    contract: { version: 1, stages: { tenants: declared } }, plan }).run()
  assert.equal(result.resources[0].verification.endTime, null)

  declared.verify.allowNullEvidenceFields = ['unknown']
  assert.throws(() => validateProvisioningContract(
    { version: 1, stages: { tenants: declared } }, { requiredStages: ['tenants'] }),
  /allowNullEvidenceFields.*unknown/)
})

test('engine records only verified API evidence after create', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-verify-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const calls = []
  const api = { request: async (operation, context) => {
    calls.push(operation.path)
    if (operation.path.endsWith('/find')) return []
    if (operation.path.endsWith('/create')) return { id: 701 }
    return { id: context.result.id, name: 'Participant', ignoredSecret: 'must-not-persist' }
  } }
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant:participant', name: 'Participant' }] }
  } }
  const contract = { version: 1, stages: { tenants: stageContract() } }

  const result = await new ProvisioningEngine({ api, store, contract, plan }).run()

  assert.deepEqual(calls, ['/tenant/find', '/tenant/create', '/tenant/get'])
  assert.deepEqual(result.resources[0].verification,
    { id: 701, tenantId: 701, name: 'Participant' })
  assert.equal(JSON.stringify(result.resources).includes('must-not-persist'), false)
})

test('verification can persist whitelisted deterministic context evidence', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-context-evidence-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const contract = stageContract()
  contract.verify.evidenceContext = {
    plannedName: '${item.name}', provisioningRunId: '${runId}'
  }
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/find')) return []
    if (operation.path.endsWith('/create')) return 701
    return { id: 701, name: 'Participant' }
  } }
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant:participant', name: 'Participant' }] }
  } }

  const result = await new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { tenants: contract } }, plan }).run()

  assert.equal(result.resources[0].verification.plannedName, 'Participant')
  assert.equal(result.resources[0].verification.provisioningRunId, RUN_ID)
})

test('lookup and verification matches can resolve recorded reference templates', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-ref-match-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await store.saveCheckpoint({ version: 1, runId: RUN_ID, completed: {}, resources: [
    { stage: 'departments', key: 'department:root', id: 701, created: true,
      verification: { id: 701 } }
  ] })
  const contract = stageContract()
  contract.lookup.matchFields = { name: 'item.name', parentId: '${ref:parentKey}' }
  contract.verify.evidenceFields.parentId = 'parentId'
  contract.verify.evidenceMatches = { name: 'item.name', parentId: '${ref:parentKey}' }
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/find')) return [
      { id: 801, name: 'Operations', parentId: 702 },
      { id: 802, name: 'Operations', parentId: 701 }
    ]
    if (operation.path.endsWith('/create')) throw new Error('unexpected duplicate department create')
    return { id: 802, name: 'Operations', parentId: 701 }
  } }
  const plan = { runId: RUN_ID, order: ['departments'], stages: {
    departments: { items: [
      { key: 'department:operations', name: 'Operations', parentKey: 'department:root' }
    ] }
  } }

  const result = await new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { departments: contract } }, plan }).run()

  assert.equal(result.resources.at(-1).id, 802)
  assert.equal(result.resources.at(-1).verification.parentId, 701)
})

test('declared numeric verification matches ignore decimal scale but reject another value',
  async (t) => {
    const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-numeric-match-'))
    t.after(() => rm(rootDir, { recursive: true, force: true }))
    const plan = { runId: RUN_ID, order: ['entities'], stages: {
      entities: { items: [{ key: 'entity:1', qty: '2.0000' }] }
    } }
    const stage = stageContract()
    stage.verify.evidenceFields.qty = 'qty'
    stage.verify.numericEvidenceMatches = { qty: 'item.qty' }
    const contract = { version: 1, stages: { entities: stage } }
    assert.doesNotThrow(() => validateProvisioningContract(contract,
      { requiredStages: ['entities'] }))
    let observedQty = 2
    const api = { request: async (operation) => {
      if (operation.path.endsWith('/find')) return [{ id: 701 }]
      return { id: 701, tenantId: 701, name: 'Participant', qty: observedQty }
    } }

    const result = await new ProvisioningEngine({ api,
      store: new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID }),
      contract, plan }).run()
    assert.equal(result.resources[0].verification.qty, 2)

    observedQty = 2.5
    await assert.rejects(new ProvisioningEngine({ api,
      store: new ExternalRunStore({ rootDir: join(rootDir, 'mismatch'),
        workspaceRoot: WORKSPACE, runId: RUN_ID }), contract, plan }).run(),
    /numeric evidence qty does not match planned value/)

    stage.verify.numericEvidenceMatches = { missing: 'item.qty' }
    assert.throws(() => validateProvisioningContract(contract,
      { requiredStages: ['entities'] }), /numericEvidenceMatches\.missing is invalid/)
  })

test('declared date verification matches a LocalDate array and rejects an invalid day',
  async (t) => {
    const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-date-match-'))
    t.after(() => rm(rootDir, { recursive: true, force: true }))
    const plan = { runId: RUN_ID, order: ['entities'], stages: {
      entities: { items: [{ key: 'entity:1', occurDate: '2026-07-29' }] }
    } }
    const stage = stageContract()
    stage.verify.evidenceFields.occurDate = 'occurDate'
    stage.verify.dateEvidenceMatches = { occurDate: 'item.occurDate' }
    const contract = { version: 1, stages: { entities: stage } }
    assert.doesNotThrow(() => validateProvisioningContract(contract,
      { requiredStages: ['entities'] }))
    let observedDate = [2026, 7, 29]
    const api = { request: async (operation) => {
      if (operation.path.endsWith('/find')) return [{ id: 701 }]
      return { id: 701, tenantId: 701, name: 'Participant', occurDate: observedDate }
    } }

    const result = await new ProvisioningEngine({ api,
      store: new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID }),
      contract, plan }).run()
    assert.deepEqual(result.resources[0].verification.occurDate, [2026, 7, 29])

    observedDate = [2026, 2, 30]
    await assert.rejects(new ProvisioningEngine({ api,
      store: new ExternalRunStore({ rootDir: join(rootDir, 'invalid'),
        workspaceRoot: WORKSPACE, runId: RUN_ID }), contract, plan }).run(),
    /date evidence occurDate must be a valid calendar date/)
  })

test('managed reconcile steps resume after create without duplicating the entity', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-reconcile-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const contract = stageContract()
  contract.reconcile = [{
    name: 'assign-role', path: '/tenant/assign-role', method: 'POST',
    bodyTemplate: { userId: '${result.id}' }, recoveryObserveAttempts: 1,
    observe: {
      path: '/tenant/role-assignment', method: 'GET',
      queryTemplate: { userId: '${result.id}' }, evidenceFields: { assigned: 'assigned' }
    }
  }]
  let exists = false
  let assigned = false
  let createCalls = 0
  let reconcileCalls = 0
  const api = { request: async (operation, context) => {
    if (operation.path.endsWith('/find')) return exists ? [{ id: 701, name: 'Participant' }] : []
    if (operation.path.endsWith('/create')) {
      createCalls += 1
      exists = true
      return 701
    }
    if (operation.path.endsWith('/assign-role')) {
      reconcileCalls += 1
      assert.equal(context.result.id, 701)
      assigned = true
      if (reconcileCalls === 1) throw new Error('assignment interrupted')
      return true
    }
    if (operation.path.endsWith('/role-assignment')) return { assigned }
    return { id: 701, name: 'Participant' }
  } }
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant:participant', name: 'Participant' }] }
  } }

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { tenants: contract } }, plan }).run(),
  /assignment interrupted/)
  const pending = await store.loadCheckpoint()
  assert.equal(pending.resources[0].id, 701)
  assert.equal(pending.resources[0].verification, undefined)

  const result = await new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { tenants: contract } }, plan }).run()

  assert.equal(createCalls, 1)
  assert.equal(reconcileCalls, 1)
  assert.equal(result.resources[0].verification.id, 701)
})

test('reconcile observer records a nullable value before an idempotent profile update', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-null-reconcile-observer-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const stage = stageContract()
  stage.reconcile = [{ name: 'assignProfile', path: '/tenant/update', method: 'PUT',
    bodyTemplate: { id: '${result.id}', mobile: '${item.mobile}' },
    recoveryObserveAttempts: 1,
    observe: { path: '/tenant/get', method: 'GET',
      queryTemplate: { id: '${result.id}' }, evidenceFields: { mobile: 'mobile' },
      allowNullEvidenceFields: ['mobile'] } }]
  stage.verify.evidenceFields.mobile = 'mobile'
  stage.verify.evidenceMatches = { mobile: 'item.mobile' }
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant:participant', name: 'Participant',
      mobile: '19900000001' }] }
  } }
  let mobile = null
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/find')) return [{ id: 701 }]
    if (operation.path.endsWith('/update')) {
      mobile = '19900000001'
      return true
    }
    return { id: 701, tenantId: 701, name: 'Participant', mobile }
  } }

  const result = await new ProvisioningEngine({ api,
    store: new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID }),
    contract: { version: 1, stages: { tenants: stage } }, plan }).run()
  assert.equal(result.resources[0].verification.mobile, '19900000001')
  assert.deepEqual(result.resources[0].reconcile.assignProfile.evidence,
    { mobile: '19900000001' })
})

test('reconcile recovery accepts unchanged evidence only when the requested target already exists', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-idempotent-reconcile-recovery-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const stage = stageContract()
  stage.reconcile = [{ name: 'assignProfile', path: '/tenant/update', method: 'PUT',
    bodyTemplate: { id: '${result.id}', mobile: '${item.mobile}' },
    recoveryObserveAttempts: 1,
    observe: { path: '/tenant/get', method: 'GET',
      queryTemplate: { id: '${result.id}' },
      evidenceFields: { id: 'id', mobile: 'mobile' } } }]
  stage.verify.evidenceFields.mobile = 'mobile'
  stage.verify.evidenceMatches = { mobile: 'item.mobile' }
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant:participant', name: 'Participant',
      mobile: '19900000001' }] }
  } }
  let updateCalls = 0
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/find')) return [{ id: 701 }]
    if (operation.path.endsWith('/update')) {
      updateCalls += 1
      throw new Error('profile update interrupted')
    }
    return { id: 701, tenantId: 701, name: 'Participant', mobile: '19900000001' }
  } }
  const engine = () => new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { tenants: stage } }, plan })

  await assert.rejects(engine().run(), /profile update interrupted/)
  const result = await engine().run()

  assert.equal(updateCalls, 1)
  assert.equal(result.resources[0].reconcile.assignProfile.recovered, true)
  assert.deepEqual(result.resources[0].reconcile.assignProfile.evidence,
    { id: 701, mobile: '19900000001' })
})

test('engine resolves owner account metadata for each owned item without persisting credentials', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-owner-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const owners = []
  const api = { request: async (operation, context) => {
    owners.push(context.owner)
    if (operation.path.endsWith('/find')) return []
    if (operation.path.endsWith('/create')) return { id: 701 }
    return { id: 701, name: 'A' }
  } }
  const plan = { runId: RUN_ID, order: ['entities'], stages: {
    accounts: { items: [{ key: 'account:a', username: 'alice1', credentialRef: 'OWNER_PASSWORD' }] },
    entities: { items: [{ key: 'entity:a', name: 'A', ownerKey: 'account:a' }] }
  } }
  const contract = stageContract()

  const result = await new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { entities: contract } }, plan }).run()

  assert.ok(owners.every((owner) => owner.username === 'alice1'
    && owner.credentialRef === 'OWNER_PASSWORD'))
  assert.equal(JSON.stringify(result.resources).includes('credentialRef'), false)
  assert.equal(JSON.stringify(await store.loadManifest()).includes('OWNER_PASSWORD'), false)
})

test('verification evidence can be required to match the planned report code', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-report-code-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const stage = { mode: 'reference',
    lookup: { path: '/project/report/def/page', method: 'GET', listPath: 'list', idPath: 'id' },
    verify: { path: '/project/report/def/page', method: 'GET', listPath: 'list', idPath: 'id',
      evidenceFields: { id: 'id', reportCode: 'reportCode' },
      evidenceMatches: { reportCode: 'item.code' } } }
  const plan = { runId: RUN_ID, order: ['reportDefinitions'], stages: {
    reportDefinitions: { items: [{ key: 'report:1', code: 'project-progress' }] }
  } }
  const api = { request: async () => [{ id: 81, reportCode: 'fabricated-report' }] }

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { reportDefinitions: stage } }, plan }).run(),
  /reportCode.*does not match planned value/)
})

test('engine fails loudly when verify returns another entity id', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-verify-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/find')) return []
    if (operation.path.endsWith('/create')) return { id: 701 }
    return { id: 702, name: 'Wrong' }
  } }
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant:participant', name: 'Participant' }] }
  } }

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { tenants: stageContract() } }, plan }).run(),
  /verification id mismatch/)
})

test('engine re-verifies a resumed resource when its evidence whitelist is incomplete', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-resume-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  await store.saveCheckpoint({ version: 1, runId: RUN_ID,
    completed: { 'tenants:tenant:participant': { id: 701, created: true } },
    resources: [{ stage: 'tenants', key: 'tenant:participant', id: 701, created: true,
      verification: { id: 701 } }] })
  const calls = []
  const api = { request: async (operation) => {
    calls.push(operation.path)
    if (operation.path.endsWith('/find')) return [{ id: 701 }]
    return { id: 701, name: 'Participant' }
  } }
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant:participant', name: 'Participant' }] }
  } }

  const result = await new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { tenants: stageContract() } }, plan }).run()

  assert.deepEqual(calls, ['/tenant/find', '/tenant/get'])
  assert.equal(result.resources[0].verification.name, 'Participant')
  assert.equal(result.resources[0].created, true)
  assert.equal(result.resources.length, 1)
})

test('verification accepts declared scalar alternatives and rejects values outside them', async (t) => {
  for (const [status, accepted] of [['opened', true], ['producing', true], ['cancelled', false]]) {
    await t.test(status, async (t) => {
      const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-allowed-evidence-'))
      t.after(() => rm(rootDir, { recursive: true, force: true }))
      const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
      const contract = stageContract()
      contract.verify.evidenceFields.status = 'status'
      contract.verify.evidenceMatches = { status: ['opened', 'producing'] }
      const api = { request: async (operation) => operation.path.endsWith('/find')
        ? [{ id: 701 }] : { id: 701, name: 'Participant', status } }
      const plan = { runId: RUN_ID, order: ['tenants'], stages: {
        tenants: { items: [{ key: 'tenant:participant', name: 'Participant' }] }
      } }
      const run = () => new ProvisioningEngine({ api, store,
        contract: { version: 1, stages: { tenants: contract } }, plan }).run()

      if (accepted) assert.equal((await run()).resources[0].verification.status, status)
      else await assert.rejects(run(), /status does not match planned value/)
    })
  }
})

test('engine rejects object-valued verification evidence', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-evidence-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const contract = stageContract()
  contract.verify.evidenceFields.name = 'profile'
  const api = { request: async (operation) => {
    if (operation.path.endsWith('/find')) return []
    if (operation.path.endsWith('/create')) return { id: 701 }
    return { id: 701, profile: { token: 'must-not-persist' } }
  } }
  const plan = { runId: RUN_ID, order: ['tenants'], stages: {
    tenants: { items: [{ key: 'tenant:participant', name: 'Participant' }] }
  } }

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { tenants: contract } }, plan }).run(),
  /verification evidence name must be scalar/)
})

test('engine checkpoints the cleanup manifest after every created resource', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-provisioning-manifest-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: WORKSPACE, runId: RUN_ID })
  const api = { request: async (operation, context) => {
    if (operation.path.endsWith('/find')) return []
    if (operation.path.endsWith('/create')) {
      if (context.item.key === 'tenant:b') throw new Error('second create failed')
      return { id: 701 }
    }
    return { id: 701, name: 'A' }
  } }
  const plan = { runId: RUN_ID, order: ['tenants'], stages: { tenants: { items: [
    { key: 'tenant:a', name: 'A' }, { key: 'tenant:b', name: 'B' }
  ] } } }

  await assert.rejects(new ProvisioningEngine({ api, store,
    contract: { version: 1, stages: { tenants: stageContract() } }, plan }).run(),
  /second create failed/)
  const manifest = await store.loadManifest()
  assert.equal(manifest.resources.length, 2)
  assert.deepEqual(manifest.resources[0], {
    stage: 'tenants', key: 'tenant:a', id: 701, created: true,
    cleanupMode: 'api', verification: { id: 701, tenantId: 701, name: 'A' }
  })
  assert.equal(manifest.resources[1].key, 'tenant:b')
  assert.equal(manifest.resources[1].id, undefined)
  assert.equal(manifest.resources[1].created, true)
  assert.equal(manifest.resources[1].creationPending, true)
  assert.equal(manifest.resources[1].cleanupMode, 'api')
  assert.match(manifest.resources[1].contextFingerprint, /^[a-f0-9]{64}$/)
  assert.match(manifest.resources[1].contractFingerprint, /^[a-f0-9]{64}$/)
})
