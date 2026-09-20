import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { mkdtemp, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import test from 'node:test'

import * as provisioning from '../index.mjs'
import { validateProvisioningContract } from '../contract.mjs'
import { buildProvisioningPlan } from '../plan.mjs'
import { buildRepositoryContractReport } from '../repository-contract.mjs'
import { ExternalRunStore } from '../store.mjs'

const RUN_ID = 'trial-20260729abcd'

function groupByProject(items) {
  return Map.groupBy(items, (item) => item.projectKey)
}

function stableValue(value) {
  if (Array.isArray(value)) return value.map(stableValue)
  if (!value || typeof value !== 'object') return value
  return Object.fromEntries(Object.keys(value).sort()
    .map((key) => [key, stableValue(value[key])]))
}

function stateDigest(runId, resources) {
  return createHash('sha256').update(JSON.stringify(stableValue({
    version: 1, runId, revision: 1, previousDigest: null, resources
  }))).digest('hex')
}

test('MC-28 models three isolated channels with exact per-project production facts', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const projectKeys = new Set(plan.stages.projects.items.map((item) => item.key))
  const completed = plan.stages.projects.items.filter((item) => item.pool === 'sharedCompleted')
  const active = plan.stages.projects.items.filter((item) => item.pool === 'sharedActive')
  const destructive = plan.stages.projects.items.filter((item) => item.pool === 'isolatedDestructive')

  assert.equal(completed.length, 4)
  assert.equal(active.length, 12)
  assert.equal(destructive.length, 4)
  assert.equal(projectKeys.size, 24)

  const expected = {
    processTasks: 60,
    handovers: 59,
    workReports: 300,
    acceptances: 30,
    inbounds: 20,
    outbounds: 20,
    stockLedgers: 200,
    deliverySignoffs: 20
  }
  for (const project of completed) {
    for (const [stageName, count] of Object.entries(expected)) {
      const rows = plan.stages[stageName].items.filter((item) => item.projectKey === project.key)
      assert.equal(rows.length, count, `${project.key} ${stageName}`)
    }
    assert.ok(plan.stages.handovers.items
      .filter((item) => item.projectKey === project.key)
      .every((item) => item.expectedStatus === 'approved'))
  }

  for (const project of active) {
    assert.ok(plan.stages.processTasks.items
      .filter((item) => item.projectKey === project.key).length >= 10,
    `${project.key} active tasks`)
  }

  assert.ok(plan.counts.processTasks >= 360
    + plan.stages.processTasks.items.filter((item) =>
      item.pool === 'isolatedDestructive').length)
  assert.equal(plan.stages.handovers.items.filter((item) =>
    item.expectedStatus === 'approved').length, 236)
  assert.ok(plan.stages.handovers.items.some((item) =>
    item.pool === 'isolatedDestructive' && item.expectedStatus === 'pending'))
  assert.ok(plan.stages.handovers.items.some((item) =>
    item.pool === 'isolatedDestructive' && item.expectedStatus === 'rejected'))
  assert.ok(plan.stages.processTasks.items.some((item) =>
    item.pool === 'isolatedDestructive' && item.destructive === true))
  for (const project of destructive) {
    const handover = plan.stages.handovers.items.find((item) => item.projectKey === project.key)
    const firstTask = plan.stages.processTasks.items.find((item) =>
      item.projectKey === project.key && item.sequence === 1)
    assert.equal(firstTask.expectedStatus,
      handover.expectedStatus === 'pending' ? 'pending_review' : 'in_progress')
  }
})

test('MC-28 completion declarations contain exact same-project keys instead of global counts', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const stageByFact = {
    processTasks: 'processTasks', handovers: 'handovers', workReports: 'workReports',
    acceptance: 'acceptances', inbound: 'inbounds', outbound: 'outbounds',
    stockLedgers: 'stockLedgers', delivery: 'deliverySignoffs'
  }

  for (const completion of plan.stages.projectCompletion.items) {
    const facts = new Map(completion.requiredFacts.map((fact) => [fact.name, fact]))
    for (const [factName, stageName] of Object.entries(stageByFact)) {
      const fact = facts.get(factName)
      assert.ok(fact, `${completion.projectKey} ${factName}`)
      const plannedKeys = plan.stages[stageName].items
        .filter((item) => item.projectKey === completion.projectKey)
        .map((item) => item.key)
      assert.deepEqual(fact.keys, plannedKeys, `${completion.projectKey} ${factName} keys`)
      assert.equal(fact.keys.length, fact.minimum, `${completion.projectKey} ${factName} exact minimum`)
    }
  }

})

test('process execution contract is explicit, paginated, exact, and report create requires requestId', () => {
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  const chain = report.contract.stages.processExecution

  assert.doesNotThrow(() => validateProvisioningContract(report.contract))
  assert.equal(chain.mode, 'processChain')
  assert.equal(chain.generate.path, '/project/process-task/generate-from-template')
  assert.equal(chain.taskLookup.paginate, true)
  assert.equal(chain.taskLookup.queryTemplate.pageNo, 1)
  assert.equal(chain.taskLookup.matchFields.projectId, '${ref:projectKey}')
  assert.equal(chain.taskLookup.matchFields.processCode, 'node.processCode')
  assert.equal(chain.reportLookup.paginate, true)
  assert.equal(chain.reportLookup.matchFields.requestId, 'report.requestId')
  assert.ok(chain.reportCreate.requiredFields.includes('requestId'))
  assert.equal(chain.reportCreate.bodyTemplate.requestId, '${report.requestId}')
  assert.equal(chain.reportVerify.path, '/project/mobile/work-report/get')
  assert.equal(chain.start.path, '/project/mobile/process-task/start')
  assert.equal(chain.finish.path, '/project/mobile/process-task/finish')
  assert.equal(chain.handoverLookup.paginate, true)
  assert.equal(chain.handoverLookup.matchFields.previousTaskId, '${node.taskId}')
  assert.equal(chain.handoverLookup.matchFields.nextTaskId, '${nextNode.taskId}')
  assert.equal(chain.approve.path, '/project/mobile/process-handover/approve')
  assert.equal(chain.taskVerify.path, '/project/process-task/get')
  assert.equal(chain.handoverVerify.path, '/project/mobile/process-handover/get')
  assert.equal(report.blockers.some((item) =>
    ['processTasks', 'handovers', 'workReports'].includes(item.stage)), false)
})

test('active, destructive, and completed task evidence rejects exact status drift', async () => {
  const contract = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  }).contract.stages.processExecution
  const cases = [
    { channel: 'active', expectedStatus: 'assigned', actualStatus: 'finished' },
    { channel: 'destructive', expectedStatus: 'assigned', actualStatus: 'in_progress' },
    { channel: 'completed', expectedStatus: 'finished', actualStatus: 'assigned' }
  ]

  for (const scenario of cases) {
    const row = { id: 101, projectId: 9, processCode: 'P-01', sortNo: 1,
      status: scenario.actualStatus, ownerUserId: 11, ownerDeptId: 21 }
    const api = { request: async (operation) => {
      if (operation.name === 'taskLookup') return { list: [{ ...row }], total: 1 }
      if (operation.name === 'taskVerify') return { ...row }
      throw new Error(`unexpected operation ${operation.name}`)
    } }
    const item = { key: `chain:${scenario.channel}`,
      projectKey: 'project:sharedCompleted:01', ownerKey: 'owner:1',
      nodes: [{ taskKey: `task:${scenario.channel}`, processCode: 'P-01',
        ownerKey: 'owner:1', ownerDeptKey: 'dept:1', sequence: 1,
        expectedStatus: scenario.expectedStatus, reports: [] }] }

    await assert.rejects(provisioning.executeProcessChain({ api, contract, item,
      runId: RUN_ID, tenantId: 7, resolved: {
        'project:sharedCompleted:01': { id: 9 },
        'owner:1': { id: 11 }, 'dept:1': { id: 21 }
      }, actorItems: {
        'owner:1': { username: 'owner1', credentialRef: 'OWNER_PASSWORD' }
      } }), new RegExp(`${scenario.channel}.*status.*mismatch`, 'i'))
  }
})

test('process chain executes start, five idempotent reports, finish, derived handover, then next-owner approve', async () => {
  const executeProcessChain = provisioning.executeProcessChain
  assert.equal(typeof executeProcessChain, 'function')

  const calls = []
  const pageRows = {
    tasks: [
      { id: 101, projectId: 9, processCode: 'P-01', sortNo: 1, status: 'assigned' },
      { id: 102, projectId: 9, processCode: 'P-02', sortNo: 2, status: 'assigned' }
    ],
    handovers: [{ id: 201, projectId: 9, previousTaskId: 101, nextTaskId: 102,
      reviewRound: 2, status: 'pending' }]
  }
  const createdReports = new Map()
  const api = { request: async (operation, context) => {
    calls.push([operation.name, context.actorKey, context.node?.processCode,
      context.report?.requestId])
    if (operation.name === 'taskLookup') {
      return operation.queryTemplate.pageNo === 1
        ? { list: [{ id: 999, projectId: 9, processCode: 'OTHER', sortNo: 99 },
          pageRows.tasks[0]], total: 3 }
        : { list: [pageRows.tasks[1]], total: 3 }
    }
    if (operation.name === 'assign') {
      Object.assign(pageRows.tasks[context.node.sequence - 1], {
        ownerUserId: context.node.ownerUserId, ownerDeptId: context.node.ownerDeptId
      })
      return true
    }
    if (operation.name === 'start') {
      pageRows.tasks[context.node.sequence - 1].status = 'in_progress'
      return true
    }
    if (operation.name === 'reportLookup') {
      const row = createdReports.get(context.report.requestId)
      return { list: row ? [row] : [], total: row ? 1 : 0 }
    }
    if (operation.name === 'reportCreate') {
      const row = { id: createdReports.size + 301, projectId: 9,
        processTaskId: context.node.taskId, reportUserId: context.node.ownerUserId,
        requestId: context.report.requestId, status: 'normal' }
      createdReports.set(context.report.requestId, row)
      return row.id
    }
    if (operation.name === 'reportVerify') return [...createdReports.values()]
      .find((row) => String(row.id) === String(context.result.id))
    if (operation.name === 'finish') {
      pageRows.tasks[context.node.sequence - 1].status = context.node.sequence === 1
        ? 'pending_review' : 'finished'
      return true
    }
    if (operation.name === 'handoverLookup') {
      const visible = pageRows.handovers[0].status === 'pending' || operation.actor === 'owner'
      return { list: visible ? pageRows.handovers : [],
        total: visible ? pageRows.handovers.length : 0 }
    }
    if (operation.name === 'approve') {
      pageRows.handovers[0].status = 'approved'
      pageRows.handovers[0].reviewerUserId = 12
      pageRows.tasks[context.node.sequence - 1].status = 'finished'
      return true
    }
    if (operation.name === 'taskVerify') return pageRows.tasks[context.node.sequence - 1]
    if (operation.name === 'handoverVerify') {
      return operation.actor === 'owner' ? pageRows.handovers[0] : undefined
    }
    return true
  } }
  const item = {
    key: 'process-chain:completed:01', projectKey: 'project:sharedCompleted:01',
    ownerKey: 'owner:1', executeLifecycle: true,
    nodes: [1, 2].map((sequence) => ({
      taskKey: `process-task:${sequence}`, processCode: `P-0${sequence}`,
      ownerKey: `owner:${sequence}`, ownerDeptKey: `dept:${sequence}`, sequence,
      expectedStatus: 'finished',
      reports: Array.from({ length: 5 }, (_, index) => ({
        key: `report:${sequence}:${index + 1}`, ordinal: index + 1,
        requestId: `${RUN_ID}-P-0${sequence}-${index + 1}`
      })),
      ...(sequence === 1 ? { handoverKey: 'handover:1',
        handoverExpectedStatus: 'approved' } : {})
    }))
  }
  const contract = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  }).contract.stages.processExecution
  contract.taskLookup.queryTemplate.pageSize = 2

  const result = await executeProcessChain({
    api, contract, item, resolved: {
      'project:sharedCompleted:01': { id: 9 },
      'owner:1': { id: 11 }, 'owner:2': { id: 12 },
      'dept:1': { id: 21 }, 'dept:2': { id: 22 }
    }, tenantId: 7, runId: RUN_ID,
    actorItems: {
      'owner:1': { username: 'owner1', credentialRef: 'OWNER_PASSWORD' },
      'owner:2': { username: 'owner2', credentialRef: 'OWNER_PASSWORD' }
    }
  })

  assert.deepEqual(result.taskIds, [101, 102])
  assert.equal(result.reportIds.length, 10)
  assert.deepEqual(result.handoverIds, [201])
  assert.equal(result.resources.length, 13)
  assert.deepEqual(new Set(result.resources.map((item) => item.stage)),
    new Set(['processTasks', 'workReports', 'handovers']))
  assert.deepEqual(result.resources.filter((item) => item.stage === 'processTasks')
    .map((item) => item.key), ['process-task:1', 'process-task:2'])
  assert.deepEqual(calls.filter(([name]) => ['start', 'finish', 'approve'].includes(name)), [
    ['start', 'owner:1', 'P-01', undefined],
    ['finish', 'owner:1', 'P-01', undefined],
    ['approve', 'owner:2', 'P-01', undefined],
    ['start', 'owner:2', 'P-02', undefined],
    ['finish', 'owner:2', 'P-02', undefined]
  ])
  assert.ok(calls.filter(([name]) => name === 'taskLookup').length >= 4)

  pageRows.handovers.push({ id: 200, projectId: 9, previousTaskId: 101, nextTaskId: 102,
    reviewerUserId: 12, reviewRound: 1, status: 'rejected' })

  const resumed = await executeProcessChain({
    api, contract, item, resolved: {
      'project:sharedCompleted:01': { id: 9 },
      'owner:1': { id: 11 }, 'owner:2': { id: 12 },
      'dept:1': { id: 21 }, 'dept:2': { id: 22 }
    }, tenantId: 7, runId: RUN_ID,
    actorItems: {
      'owner:1': { username: 'owner1', credentialRef: 'OWNER_PASSWORD' },
      'owner:2': { username: 'owner2', credentialRef: 'OWNER_PASSWORD' }
    }
  })
  assert.deepEqual(resumed.handoverIds, [201])
  assert.equal(calls.filter(([name]) => name === 'approve').length, 1)
})

test('pending, rejected, and approved handovers keep final task status without repeated writes', async () => {
  const taskStatusByHandover = {
    pending: 'pending_review', rejected: 'in_progress', approved: 'finished'
  }
  for (const expectedHandoverStatus of ['pending', 'rejected', 'approved']) {
    const expectedTaskStatus = taskStatusByHandover[expectedHandoverStatus]
    const tasks = [
      { id: 101, projectId: 9, processCode: 'P-01', sortNo: 1, status: 'assigned',
        ownerUserId: 11, ownerDeptId: 21 },
      { id: 102, projectId: 9, processCode: 'P-02', sortNo: 2, status: 'assigned',
        ownerUserId: 12, ownerDeptId: 22 }
    ]
    let handover
    let starts = 0
    let finishes = 0
    let rejects = 0
    let approvals = 0
    const api = { request: async (operation, context) => {
      const task = tasks[context.node.sequence - 1]
      if (operation.name === 'taskLookup') return { list: [{ ...task }], total: 1 }
      if (operation.name === 'start') {
        starts += 1
        task.status = 'in_progress'
        return true
      }
      if (operation.name === 'finish') {
        finishes += 1
        task.status = 'pending_review'
        handover = { id: 201, projectId: 9, previousTaskId: 101, nextTaskId: 102,
          reviewerUserId: 12, reviewRound: 1, status: 'pending' }
        return true
      }
      if (operation.name === 'handoverLookup') {
        return { list: handover ? [{ ...handover }] : [], total: handover ? 1 : 0 }
      }
      if (operation.name === 'reject') {
        rejects += 1
        handover.status = 'rejected'
        task.status = 'in_progress'
        return true
      }
      if (operation.name === 'approve') {
        approvals += 1
        handover.status = 'approved'
        task.status = 'finished'
        return true
      }
      if (operation.name === 'taskVerify') return { ...task }
      if (operation.name === 'handoverVerify') return { ...handover }
      throw new Error(`unexpected operation ${operation.name}`)
    } }
    const item = { key: `chain:${expectedHandoverStatus}`,
      projectKey: 'project:isolatedDestructive:01', ownerKey: 'owner:1',
      seedHandoverStatus: expectedHandoverStatus,
      nodes: [
        { taskKey: 'task:1', processCode: 'P-01', ownerKey: 'owner:1',
          ownerDeptKey: 'dept:1', sequence: 1, expectedStatus: expectedTaskStatus,
          handoverKey: 'handover:1', handoverExpectedStatus: expectedHandoverStatus, reports: [] },
        { taskKey: 'task:2', processCode: 'P-02', ownerKey: 'owner:2',
          ownerDeptKey: 'dept:2', sequence: 2, expectedStatus: 'assigned', reports: [] }
      ] }
    const contract = buildRepositoryContractReport({
      baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
    }).contract.stages.processExecution
    const options = { api, contract, item, runId: RUN_ID, tenantId: 7,
      resolved: { 'project:isolatedDestructive:01': { id: 9 },
        'owner:1': { id: 11 }, 'owner:2': { id: 12 },
        'dept:1': { id: 21 }, 'dept:2': { id: 22 } },
      actorItems: {
        'owner:1': { username: 'owner1', credentialRef: 'OWNER_PASSWORD' },
        'owner:2': { username: 'owner2', credentialRef: 'OWNER_PASSWORD' }
      } }

    for (let run = 0; run < 2; run += 1) {
      const result = await provisioning.executeProcessChain(options)
      assert.equal(result.resources.find((entry) => entry.key === 'task:1').verification.status,
        expectedTaskStatus)
    }
    assert.equal(starts, 1)
    assert.equal(finishes, 1)
    assert.equal(rejects, expectedHandoverStatus === 'rejected' ? 1 : 0)
    assert.equal(approvals, expectedHandoverStatus === 'approved' ? 1 : 0)
  }
})

test('single handover with an invalid reviewRound fails before approval', async () => {
  const tasks = [
    { id: 101, projectId: 9, processCode: 'P-01', sortNo: 1, status: 'pending_review',
      ownerUserId: 11, ownerDeptId: 21 },
    { id: 102, projectId: 9, processCode: 'P-02', sortNo: 2, status: 'assigned',
      ownerUserId: 12, ownerDeptId: 22 }
  ]
  let approvals = 0
  const api = { request: async (operation, context) => {
    if (operation.name === 'taskLookup') {
      return { list: [{ ...tasks[context.node.sequence - 1] }], total: 1 }
    }
    if (operation.name === 'handoverLookup') return { list: [{
      id: 201, projectId: 9, previousTaskId: 101, nextTaskId: 102,
      reviewerUserId: 12, reviewRound: 0, status: 'pending'
    }], total: 1 }
    if (operation.name === 'approve') approvals += 1
    throw new Error(`unexpected operation ${operation.name}`)
  } }
  const contract = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  }).contract.stages.processExecution
  const item = { key: 'chain:invalid-round', projectKey: 'project:completed:01',
    ownerKey: 'owner:1', executeLifecycle: true, nodes: [
      { taskKey: 'task:1', processCode: 'P-01', ownerKey: 'owner:1',
        ownerDeptKey: 'dept:1', sequence: 1, expectedStatus: 'finished', reports: [],
        handoverKey: 'handover:1', handoverExpectedStatus: 'approved' },
      { taskKey: 'task:2', processCode: 'P-02', ownerKey: 'owner:2',
        ownerDeptKey: 'dept:2', sequence: 2, expectedStatus: 'finished', reports: [] }
    ] }

  await assert.rejects(provisioning.executeProcessChain({ api, contract, item,
    runId: RUN_ID, tenantId: 7, resolved: {
      'project:completed:01': { id: 9 }, 'owner:1': { id: 11 }, 'owner:2': { id: 12 },
      'dept:1': { id: 21 }, 'dept:2': { id: 22 }
    }, actorItems: {
      'owner:1': { username: 'owner1', credentialRef: 'OWNER_PASSWORD' },
      'owner:2': { username: 'owner2', credentialRef: 'OWNER_PASSWORD' }
    } }), /reviewRound must be a positive safe integer/)
  assert.equal(approvals, 0)
})

test('finished task with a missing planned report fails without attempting report creation', async () => {
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  const contract = report.contract.stages.processExecution
  let creates = 0
  const api = { request: async (operation) => {
    if (operation.name === 'taskLookup') return { list: [{
      id: 101, projectId: 9, processCode: 'P-01', sortNo: 1, status: 'finished',
      ownerUserId: 11, ownerDeptId: 21
    }], total: 1 }
    if (operation.name === 'reportLookup') return { list: [], total: 0 }
    if (operation.name === 'reportCreate') creates += 1
    return true
  } }
  const item = {
    key: 'process-chain:completed:01', projectKey: 'project:sharedCompleted:01',
    ownerKey: 'owner:1', executeLifecycle: true,
    nodes: [{ taskKey: 'process-task:1', processCode: 'P-01', ownerKey: 'owner:1',
      ownerDeptKey: 'dept:1', sequence: 1, reports: [{ key: 'report:1', ordinal: 1,
        requestId: `${RUN_ID}-P-01-1`, reportDate: '2026-07-25', workHours: 1,
        progressPercent: 20, reportContent: 'done' }] }]
  }

  await assert.rejects(provisioning.executeProcessChain({ api, contract, item,
    runId: RUN_ID, tenantId: 7, resolved: {
      'project:sharedCompleted:01': { id: 9 }, 'owner:1': { id: 11 }, 'dept:1': { id: 21 }
    }, actorItems: { 'owner:1': { username: 'owner1', credentialRef: 'OWNER_PASSWORD' } }
  }), /finished.*missing.*report/i)
  assert.equal(creates, 0)
})

test('process chain re-enters safely after committed assign, start, report, finish, and approve responses are lost', async () => {
  for (const lostOperation of ['assign', 'start', 'reportCreate', 'finish', 'approve']) {
    const contract = buildRepositoryContractReport({
      baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
    }).contract.stages.processExecution
    const tasks = new Map([
      ['P-01', { id: 101, projectId: 9, processCode: 'P-01', sortNo: 1,
        status: 'assigned', ownerUserId: 0, ownerDeptId: 0 }],
      ['P-02', { id: 102, projectId: 9, processCode: 'P-02', sortNo: 2,
        status: 'assigned', ownerUserId: 0, ownerDeptId: 0 }]
    ])
    const reports = new Map()
    let handover
    let lost = false
    const writes = new Map()
    const write = (name, mutate) => {
      writes.set(name, (writes.get(name) || 0) + 1)
      mutate()
      if (name === lostOperation && !lost) {
        lost = true
        throw new Error(`${name} response lost after commit`)
      }
      return true
    }
    const api = { request: async (operation, context) => {
      const node = context.node
      if (operation.name === 'taskLookup') {
        const row = tasks.get(node.processCode)
        return { list: row ? [structuredClone(row)] : [], total: row ? 1 : 0 }
      }
      if (operation.name === 'assign') return write('assign', () => {
        Object.assign(tasks.get(node.processCode), {
          ownerUserId: node.ownerUserId, ownerDeptId: node.ownerDeptId
        })
      })
      if (operation.name === 'start') return write('start', () => {
        tasks.get(node.processCode).status = 'in_progress'
      })
      if (operation.name === 'reportLookup') {
        const row = reports.get(context.report.requestId)
        return { list: row ? [structuredClone(row)] : [], total: row ? 1 : 0 }
      }
      if (operation.name === 'reportCreate') {
        const id = 301 + reports.size
        write('reportCreate', () => {
          reports.set(context.report.requestId, { id, projectId: 9,
            processTaskId: node.taskId, reportUserId: node.ownerUserId,
            requestId: context.report.requestId, status: 'normal' })
        })
        return id
      }
      if (operation.name === 'reportVerify') {
        return [...reports.values()].find((row) => String(row.id) === String(context.result.id))
      }
      if (operation.name === 'finish') return write('finish', () => {
        tasks.get(node.processCode).status = node.processCode === 'P-01'
          ? 'pending_review' : 'finished'
        if (node.processCode === 'P-01') handover = { id: 201, projectId: 9,
          previousTaskId: 101, nextTaskId: 102, reviewerUserId: 12,
          reviewRound: 1, status: 'pending' }
      })
      if (operation.name === 'handoverLookup') {
        return { list: handover ? [structuredClone(handover)] : [], total: handover ? 1 : 0 }
      }
      if (operation.name === 'approve') return write('approve', () => {
        handover.status = 'approved'
        tasks.get(node.processCode).status = 'finished'
      })
      if (operation.name === 'taskVerify') return structuredClone(tasks.get(node.processCode))
      if (operation.name === 'handoverVerify') return structuredClone(handover)
      return true
    } }
    const item = { key: `chain:${lostOperation}`, projectKey: 'project:sharedCompleted:01',
      ownerKey: 'owner:1', executeLifecycle: true,
      nodes: [1, 2].map((sequence) => ({ taskKey: `task:${sequence}`,
        processCode: `P-0${sequence}`, ownerKey: `owner:${sequence}`,
        ownerDeptKey: `dept:${sequence}`, sequence, expectedStatus: 'finished',
        reports: [{ key: `report:${sequence}`, ordinal: 1,
          requestId: `${RUN_ID}-P-0${sequence}-1`, reportDate: '2026-07-25', workHours: 1,
          progressPercent: 100, reportContent: 'done' }],
        ...(sequence === 1 ? { handoverKey: 'handover:1',
          handoverExpectedStatus: 'approved' } : {}) })) }
    const options = { api, contract, item, runId: RUN_ID, tenantId: 7,
      resolved: { 'project:sharedCompleted:01': { id: 9 },
        'owner:1': { id: 11 }, 'owner:2': { id: 12 },
        'dept:1': { id: 21 }, 'dept:2': { id: 22 } },
      actorItems: {
        'owner:1': { username: 'owner1', credentialRef: 'OWNER_PASSWORD' },
        'owner:2': { username: 'owner2', credentialRef: 'OWNER_PASSWORD' }
      } }

    await assert.rejects(provisioning.executeProcessChain(options), /response lost after commit/,
      lostOperation)
    const result = await provisioning.executeProcessChain(options)
    assert.equal(result.resources.filter((entry) => entry.stage === 'processTasks').length, 2)
    const expectedWrites = { assign: 2, start: 2, reportCreate: 2, finish: 2, approve: 1 }
    assert.equal(writes.get(lostOperation), expectedWrites[lostOperation],
      `${lostOperation} must not be repeated`)
  }
})

test('ProvisioningEngine checkpoints each process fact and resumes without repeating remote actions', async (t) => {
  const rootDir = await mkdtemp(join(tmpdir(), 'zxjx-mc28-engine-'))
  t.after(() => rm(rootDir, { recursive: true, force: true }))
  const store = new ExternalRunStore({ rootDir, workspaceRoot: 'D:\\pyrep\\zxjx', runId: RUN_ID })
  const prerequisiteResources = [
    { stage: 'tenants', key: 'tenant:participant', id: 7, created: false,
      cleanupMode: 'environment', verification: { id: 7 } },
    { stage: 'projects', key: 'project:sharedCompleted:01', id: 9, created: false,
      tenantId: 7, cleanupMode: 'environment', verification: { id: 9 } },
    { stage: 'accounts', key: 'owner:1', id: 11, created: false, tenantId: 7,
      cleanupMode: 'environment', verification: { id: 11, userId: 11 } },
    { stage: 'departments', key: 'dept:1', id: 21, created: false, tenantId: 7,
      cleanupMode: 'environment', verification: { id: 21 } }
  ]
  const digest = stateDigest(RUN_ID, prerequisiteResources)
  const sharedState = { version: 1, runId: RUN_ID, revision: 1, previousDigest: null,
    stateDigest: digest, resources: prerequisiteResources }
  await store.saveCheckpoint({ ...sharedState, stage: 'projects', completed: {} })
  await store.saveManifest(sharedState)

  const task = { id: 101, projectId: 9, processCode: 'P-01', sortNo: 1,
    status: 'assigned', ownerUserId: 11, ownerDeptId: 21 }
  const reports = new Map()
  const actions = new Map()
  const countAction = (name) => actions.set(name, (actions.get(name) || 0) + 1)
  const failingRequestId = `${RUN_ID}-P-01-3`
  let failDuringVerification = true
  const api = { request: async (operation, context) => {
    if (operation.name === 'taskLookup') return { list: [{ ...task }], total: 1 }
    if (operation.name === 'start') {
      countAction('start')
      task.status = 'in_progress'
      return true
    }
    if (operation.name === 'reportLookup') {
      const row = reports.get(context.report.requestId)
      return { list: row ? [{ ...row }] : [], total: row ? 1 : 0 }
    }
    if (operation.name === 'reportCreate') {
      countAction(`reportCreate:${context.report.requestId}`)
      const row = { id: 301 + reports.size, projectId: 9, processTaskId: 101,
        reportUserId: 11, requestId: context.report.requestId, status: 'normal' }
      reports.set(context.report.requestId, row)
      return row.id
    }
    if (operation.name === 'reportVerify') {
      const row = [...reports.values()]
        .find((candidate) => String(candidate.id) === String(context.result.id))
      if (failDuringVerification && row?.requestId === failingRequestId) {
        throw new Error('injected report verification interruption')
      }
      return row
    }
    if (operation.name === 'finish') {
      countAction('finish')
      task.status = 'finished'
      return true
    }
    if (operation.name === 'taskVerify') return { ...task }
    throw new Error(`unexpected operation ${operation.name}`)
  } }
  const execution = { key: 'execution:1', projectKey: 'project:sharedCompleted:01',
    ownerKey: 'owner:1', tenantKey: 'tenant:participant', executeLifecycle: true,
    nodes: [{ taskKey: 'task:1', processCode: 'P-01', ownerKey: 'owner:1',
      ownerDeptKey: 'dept:1', sequence: 1, expectedStatus: 'finished',
      reports: Array.from({ length: 5 }, (_, index) => ({
        key: `report:${index + 1}`, ordinal: index + 1,
        requestId: `${RUN_ID}-P-01-${index + 1}`, reportDate: '2026-07-25',
        workHours: 1, progressPercent: (index + 1) * 20, reportContent: 'done'
      })) }] }
  const plan = { version: 1, runId: RUN_ID, order: ['processExecution'], stages: {
    tenants: { items: [{ key: 'tenant:participant' }] },
    projects: { items: [{ key: 'project:sharedCompleted:01' }] },
    accounts: { items: [{ key: 'owner:1', username: 'owner1',
      credentialRef: 'OWNER_PASSWORD' }] },
    departments: { items: [{ key: 'dept:1' }] },
    processExecution: { items: [execution] },
    processTasks: { items: [{ key: 'task:1', projectKey: execution.projectKey }] },
    workReports: { items: execution.nodes[0].reports.map((report) => ({
      ...report, projectKey: execution.projectKey
    })) }, handovers: { items: [] }
  } }
  const fullContract = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  }).contract
  const contract = { version: 1,
    stages: { processExecution: fullContract.stages.processExecution } }

  await assert.rejects(new provisioning.ProvisioningEngine({ api, store, contract, plan }).run(),
    /injected report verification interruption/)

  const interruptedCheckpoint = await store.loadCheckpoint()
  assert.equal(interruptedCheckpoint.resources.find((entry) =>
    entry.stage === 'processTasks' && entry.key === 'task:1')?.verification.status,
  'in_progress')
  assert.ok(interruptedCheckpoint.completed['workReports:report:1'])
  assert.ok(interruptedCheckpoint.completed['workReports:report:2'])
  assert.equal(interruptedCheckpoint.completed['workReports:report:3'], undefined)
  assert.equal(interruptedCheckpoint.completed['processExecution:execution:1'], undefined)

  failDuringVerification = false
  const result = await new provisioning.ProvisioningEngine({ api, store, contract, plan }).run()
  assert.ok(result.resources.some((entry) => entry.stage === 'processExecution'
    && entry.key === 'execution:1'))
  assert.ok(result.resources.some((entry) => entry.stage === 'processTasks'
    && entry.key === 'task:1' && entry.verification.status === 'finished'))
  assert.equal(result.resources.filter((entry) => entry.stage === 'workReports').length, 5)
  const checkpoint = await store.loadCheckpoint()
  assert.ok(checkpoint.completed['processTasks:task:1'])
  for (let index = 1; index <= 5; index += 1) {
    assert.ok(checkpoint.completed[`workReports:report:${index}`])
    assert.equal(actions.get(`reportCreate:${RUN_ID}-P-01-${index}`), 1)
  }
  assert.equal(actions.get('start'), 1)
  assert.equal(actions.get('finish'), 1)
})
