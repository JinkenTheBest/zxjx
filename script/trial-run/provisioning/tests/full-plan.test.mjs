import assert from 'node:assert/strict'
import test from 'node:test'

import { REPORT_DEFINITION_CODES } from '../constants.mjs'
import { buildProvisioningPlan } from '../plan.mjs'

const RUN_ID = 'trial-20260729abcd'

test('full plan explicitly models every O13 production dataset', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })

  assert.deepEqual(plan.order, [
    'tenants', 'roles', 'departments', 'accounts', 'departmentHeads', 'bpmDefinitions',
    'projects', 'contracts',
    'technicalPrepares', 'processExecution',
    'processTasks', 'handovers', 'planApprovals', 'bpmTodos',
    'materials', 'materialRequisitions', 'costApplications', 'costLedgers', 'workReports',
    'acceptances', 'inbounds', 'outbounds', 'stockLedgers',
    'deliverySignoffs', 'projectWarranty',
    'reportDefinitions', 'attachments', 'aiTasks', 'knowledgeBuilds', 'knowledgeQueries',
    'projectCompletion'
  ])
  assert.equal(plan.counts.contracts, 24)
  assert.equal(plan.counts.processTasks, 372)
  assert.equal(plan.counts.handovers, 240)
  assert.equal(plan.counts.planApprovals, 80)
  assert.equal(plan.counts.bpmTodos, 80)
  assert.equal(plan.counts.materialRequisitions, 100)
  assert.equal(plan.counts.costApplications, 80)
  assert.equal(plan.counts.costApprovalSteps, 120)
  assert.equal(plan.counts.costLedgers, 40)
  assert.equal(plan.counts.roles, 16)
  assert.equal(plan.counts.roleTypes, 8)
  assert.equal(plan.counts.acceptances, 120)
  assert.equal(plan.counts.materials, 80)
  assert.equal(plan.counts.stockLedgers, 800)
  assert.equal(plan.counts.productDocuments, 160)
  assert.equal(plan.counts.reportDefinitions, 8)
  assert.ok(plan.counts.attachments >= 8)
  assert.equal(plan.counts.aiTasks, 80)
  assert.equal(plan.counts.bpmDefinitions, 2)
  assert.equal(plan.counts.departmentHeads, 1)
  assert.equal(plan.counts.knowledgeBuilds, 2)
  assert.ok(plan.counts.knowledgeQueries >= 2)
  assert.equal(plan.counts.projectCompletions, 4)
  assert.equal(new Set(plan.stages.accounts.items.map((item) => item.mobile)).size, 108)
  assert.ok(plan.stages.accounts.items.every((item) => /^199\d{8}$/.test(item.mobile)))
  assert.deepEqual(plan.stages.technicalPrepares.items.map((item) => item.prepareNo),
    Array.from({ length: 20 }, (_, index) =>
      `TRIAL-20260729ABCD-TP-${String(index + 1).padStart(2, '0')}`))
  assert.deepEqual(new Set(plan.stages.technicalPrepares.items.map((item) => item.projectKey)),
    new Set(plan.stages.processExecution.items.map((item) => item.projectKey)))
  for (const execution of plan.stages.processExecution.items
    .filter((item) => item.pool !== 'sharedCompleted')) {
    for (const [index, node] of execution.nodes.entries()) {
      if (execution.pool === 'isolatedDestructive' && index === 0) continue
      assert.equal(node.expectedStatus, 'pending')
    }
  }
  const prefixes = {
    sharedActive: 'TRIAL-SA-', sharedCompleted: 'TRIAL-SC-',
    isolatedDestructive: 'TRIAL-ID-', permissionCanary: 'TRIAL-PC-'
  }
  for (const project of plan.stages.projects.items) {
    assert.ok(project.code.startsWith(prefixes[project.pool]), `${project.key} pool prefix`)
  }
})

test('BPM definitions, department head and knowledge builds carry deterministic references', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  assert.deepEqual(plan.stages.bpmDefinitions.items.map((item) => item.processKey),
    ['project_plan_approval', 'project_cost_apply'])
  for (const definition of plan.stages.bpmDefinitions.items) {
    assert.equal(definition.tenantKey, 'tenant:participant')
    assert.equal(definition.managerKey, 'account:participant:project_prod_admin:001')
    assert.match(definition.bpmnXml, /\$\{ref:/)
    assert.match(definition.bpmnXml,
      new RegExp(`<process\\b[^>]*\\bname="${definition.name}"`))
  }
  const head = plan.stages.departmentHeads.items[0]
  assert.equal(head.departmentKey, 'department:participant:finance')
  assert.equal(head.leaderKey, 'account:participant:project_finance:001')
  for (const account of plan.stages.accounts.items
    .filter((item) => !item.control && item.roleCode === 'project_finance')) {
    assert.equal(account.departmentKey, 'department:participant:finance')
  }
  assert.deepEqual(plan.stages.knowledgeBuilds.items.map((item) => item.projectKey),
    plan.stages.knowledgeQueries.items.map((item) => item.projectKey))
})

test('every domain item carries deterministic references needed by later API stages', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })

  for (const item of plan.stages.contracts.items) assert.ok(item.projectKey)
  for (const item of plan.stages.projects.items) {
    assert.equal(item.productQty, 1)
    assert.equal(item.desiredStatus, 'opened')
    assert.ok(['opened', 'completed'].includes(item.finalStatus))
    assert.ok(item.ownerKey)
    assert.ok(item.ownerDeptKey)
  }
  assert.equal(plan.stages.tenants.items[0].accountCount, 101)
  assert.ok(plan.stages.tenants.items.every((item) => item.name.length <= 30))
  assert.ok(plan.stages.tenants.items.every((item) => item.name.includes(RUN_ID.slice(6))))
  const longestRunPlan = buildProvisioningPlan({ runId: `trial-${'a'.repeat(32)}` })
  assert.ok(longestRunPlan.stages.tenants.items.every((item) => item.name.length <= 30))
  assert.equal(new Set(longestRunPlan.stages.tenants.items.map((item) => item.name)).size, 2)
  assert.ok(plan.stages.tenants.items.every((item) => item.adminUsername
    && item.adminCredentialRef))
  assert.ok(plan.stages.accounts.items.every((item) => item.name.length <= 30))
  assert.equal(new Set(plan.stages.accounts.items.map((item) => item.name)).size,
    plan.stages.accounts.items.length)
  for (const item of plan.stages.departments.items) {
    if (item.key.endsWith(':root')) assert.equal(item.parentId, 0)
    else assert.ok(item.parentKey)
  }
  for (const item of plan.stages.processTasks.items) {
    assert.ok(item.projectKey)
    assert.ok(item.contractKey)
    assert.ok(item.ownerKey)
  }
  for (const stage of ['handovers', 'materialRequisitions',
    'costApplications', 'workReports', 'acceptances', 'inbounds', 'outbounds']) {
    for (const item of plan.stages[stage].items) {
      assert.ok(item.projectKey, `${stage}:${item.key} projectKey`)
      assert.ok(item.ownerKey, `${stage}:${item.key} ownerKey`)
    }
  }
  const contracts = new Map(plan.stages.contracts.items.map((item) => [item.key, item]))
  for (const task of plan.stages.processTasks.items) {
    assert.equal(contracts.get(task.contractKey).projectKey, task.projectKey)
  }
  const participantAccountKeys = new Set(plan.stages.accounts.items
    .filter((item) => !item.control).map((item) => item.key))
  assert.deepEqual(new Set(plan.stages.processTasks.items.map((item) => item.ownerKey)),
    participantAccountKeys)
  assert.equal(plan.stages.handovers.items.length, 240)
  const tasks = new Map(plan.stages.processTasks.items.map((item) => [item.key, item]))
  const projects = new Map(plan.stages.projects.items.map((item) => [item.key, item]))
  for (const handover of plan.stages.handovers.items) {
    const previous = tasks.get(handover.previousTaskKey)
    const next = tasks.get(handover.nextTaskKey)
    assert.equal(previous.projectKey, next.projectKey)
    assert.equal(next.sequence, previous.sequence + 1)
    assert.equal(handover.projectKey, previous.projectKey)
    assert.equal(handover.submitterKey, previous.ownerKey)
    assert.equal(handover.ownerKey, next.ownerKey)
    assert.equal(handover.observerKey, handover.expectedStatus === 'pending'
      ? next.ownerKey : projects.get(handover.projectKey).ownerKey)
  }
  assert.equal(plan.stages.planApprovals.items.length, 80)
  for (const item of plan.stages.planApprovals.items) {
    assert.ok(item.planNo)
    assert.ok(['purchase', 'expense', 'responsible'].includes(item.planType))
    assert.ok(item.submitterKey)
    assert.deepEqual(item.customData, { trialRunId: plan.runId })
    assert.equal(item.expectedStatus, 'processing')
    assert.equal('processTaskKey' in item, false)
    assert.equal('ownerKey' in item, false)
  }
  for (const item of plan.stages.aiTasks.items) {
    assert.equal(item.bizType, 'project')
    assert.ok(item.triggerType.startsWith('project_summary_'))
  }
  assert.ok(plan.stages.acceptances.items.every((item) =>
    !item.ownerKey.includes('project_workshop_stat')))
  const accountsByKey = new Map(plan.stages.accounts.items.map((item) => [item.key, item]))
  const rolesByCode = new Map(plan.stages.roles.items
    .filter((item) => item.tenantKey === 'tenant:participant')
    .map((item) => [item.code, item]))
  for (const item of ['acceptances', 'stockLedgers', 'attachments']
    .flatMap((stageName) => plan.stages[stageName].items)) {
    const owner = accountsByKey.get(item.ownerKey)
    const project = projects.get(item.projectKey)
    const dataScope = rolesByCode.get(owner.roleCode).dataScope
    assert.ok(dataScope === 1 || owner.departmentKey === project.ownerDeptKey,
      `${item.key} owner must have project data scope`)
  }
  for (const item of plan.stages.attachments.items) {
    const owner = accountsByKey.get(item.ownerKey)
    const permissions = new Set(rolesByCode.get(owner.roleCode).permissionCodes)
    for (const permission of ['project:attachment:query', 'project:attachment:create']) {
      assert.ok(permissions.has(permission), `${item.key} owner requires ${permission}`)
    }
  }
  assert.ok(plan.stages.deliverySignoffs.items.every((item) => item.signoffDate === '2026-07-29'))
  assert.deepEqual(new Set(plan.stages.bpmTodos.items.map((item) => item.planApprovalKey)),
    new Set(plan.stages.planApprovals.items.map((item) => item.key)))
  const approvalByKey = new Map(plan.stages.planApprovals.items
    .map((item) => [item.key, item]))
  const expectedTaskDefinitionByType = {
    purchase: 'plan_purchase', expense: 'plan_finance', responsible: 'plan_responsible'
  }
  for (const item of plan.stages.bpmTodos.items) {
    assert.deepEqual(Object.keys(item).sort(), [
      'expectedEndTime', 'expectedStatus', 'expectedTaskDefinitionKey', 'key',
      'planApprovalKey', 'projectKey', 'submitterKey', 'tenantKey'
    ])
    assert.equal(item.expectedTaskDefinitionKey,
      expectedTaskDefinitionByType[approvalByKey.get(item.planApprovalKey).planType])
    assert.equal(item.expectedStatus, 1)
    assert.equal(item.expectedEndTime, null)
  }
  const costApplications = new Map(plan.stages.costApplications.items
    .map((item) => [item.key, item]))
  assert.equal([...costApplications.values()].filter((item) => item.workflow).length, 40)
  for (const ledger of plan.stages.costLedgers.items) {
    const application = costApplications.get(ledger.costApplicationKey)
    assert.equal(application.projectKey, ledger.projectKey)
    assert.equal(application.expectedStatus, 'confirmed')
    assert.equal(ledger.sourceType, 'cost_apply')
    assert.equal(ledger.costType, application.costType)
    assert.equal(ledger.amount, Number(application.amount))
    assert.equal(typeof ledger.amount, 'number')
    assert.equal(ledger.occurDate, application.occurDate)
    assert.equal(ledger.remark, application.description)
  }
  const inventorySources = new Set([
    ...plan.stages.inbounds.items.map((item) => item.key),
    ...plan.stages.outbounds.items.map((item) => item.key)
  ])
  for (const row of plan.stages.stockLedgers.items) {
    assert.ok(inventorySources.has(row.sourceDocumentKey))
    assert.ok(row.materialKey)
  }
})

test('work reports inherit task owners and carry deterministic mobile payloads', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const tasks = new Map(plan.stages.processTasks.items.map((item) => [item.key, item]))
  const identities = new Set()

  assert.equal(plan.stages.workReports.items.length, 1200)
  for (const report of plan.stages.workReports.items) {
    const task = tasks.get(report.processTaskKey)
    assert.ok(task, `${report.key} process task`)
    assert.equal(report.projectKey, task.projectKey, `${report.key} project`)
    assert.equal(report.ownerKey, task.ownerKey, `${report.key} owner`)
    assert.match(report.reportDate, /^2026-07-(2[5-9])$/)
    assert.equal(report.workHours, 1)
    assert.equal(report.progressPercent, report.ordinal * 20)
    assert.equal(report.reportContent,
      `O13 ${RUN_ID} ${task.processCode} report ${report.ordinal}`)
    identities.add([
      report.processTaskKey, report.ownerKey, report.reportDate, report.reportContent
    ].join('|'))
  }
  assert.equal(identities.size, 1200)
})

test('acceptance batches close each project quantity and reference its final task', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const tasks = new Map(plan.stages.processTasks.items.map((item) => [item.key, item]))
  const byProject = Map.groupBy(plan.stages.acceptances.items, (item) => item.projectKey)

  assert.equal(plan.stages.acceptances.items.length, 120)
  assert.equal(byProject.size, 4)
  for (const [projectKey, acceptances] of byProject) {
    assert.equal(acceptances.length, 30, `${projectKey} batch count`)
    let quantityUnits = 0
    for (const acceptance of acceptances) {
      const task = tasks.get(acceptance.processTaskKey)
      assert.equal(task.projectKey, projectKey, `${acceptance.key} project`)
      assert.equal(task.sequence, 60, `${acceptance.key} final task`)
      assert.match(acceptance.acceptanceNo,
        new RegExp(`^${RUN_ID.toUpperCase()}-YS-\\d{4}$`))
      assert.equal(acceptance.acceptanceType, 'initial')
      assert.equal(acceptance.qualifiedQty, acceptance.batchQty)
      assert.equal(acceptance.unqualifiedQty, 0)
      assert.equal(acceptance.acceptanceDate, '2026-07-29')
      quantityUnits += Number(acceptance.batchQty.replace('.', ''))
    }
    assert.equal(quantityUnits, 10000, `${projectKey} accepted quantity`)
    assert.equal(acceptances.filter((item) => item.batchQty === '0.0333').length, 29)
    assert.equal(acceptances.filter((item) => item.batchQty === '0.0343').length, 1)
  }
})

test('material and draft application payloads are deterministic and reference planned entities', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const projects = new Set(plan.stages.projects.items.map((item) => item.key))
  const accounts = new Map(plan.stages.accounts.items.map((item) => [item.key, item]))
  const materials = new Map(plan.stages.materials.items.map((item) => [item.key, item]))

  assert.equal(plan.stages.materials.items.length, 80)
  assert.equal(new Set(plan.stages.materials.items.map((item) => item.materialCode)).size, 80)
  for (const material of plan.stages.materials.items) {
    assert.match(material.materialCode,
      new RegExp(`^${RUN_ID.toUpperCase()}-MAT-\\d{4}$`))
    assert.ok(material.materialName)
    assert.equal(material.unit, 'piece')
    assert.equal(material.status, 0)
  }

  assert.equal(plan.stages.materialRequisitions.items.length, 100)
  assert.equal(new Set(plan.stages.materialRequisitions.items
    .map((item) => item.requisitionNo)).size, 100)
  for (const requisition of plan.stages.materialRequisitions.items) {
    const owner = accounts.get(requisition.ownerKey)
    assert.ok(projects.has(requisition.projectKey))
    assert.ok(materials.has(requisition.materialKey))
    assert.equal(requisition.applicantDeptKey, owner.departmentKey)
    assert.equal(requisition.qty, '2.0000')
    assert.equal(requisition.unitPrice, '5.00')
    assert.ok(requisition.reason)
  }

  assert.equal(plan.stages.costApplications.items.length, 80)
  assert.equal(new Set(plan.stages.costApplications.items.map((item) => item.applyNo)).size, 80)
  for (const application of plan.stages.costApplications.items) {
    const owner = accounts.get(application.ownerKey)
    assert.ok(projects.has(application.projectKey))
    assert.equal(application.applicantDeptKey, owner.departmentKey)
    assert.ok(['transport', 'material', 'service'].includes(application.costType))
    assert.equal(application.amount, '100.00')
    assert.equal(application.occurDate, '2026-07-29')
    assert.ok(application.description)
  }
  const workflowApplications = plan.stages.costApplications.items.slice(0, 40)
  const draftApplications = plan.stages.costApplications.items.slice(40)
  for (const application of workflowApplications) {
    assert.equal(application.expectedStatus, 'confirmed')
    assert.deepEqual(application.workflow.steps, [
      { name: 'departmentApproval', taskDefinitionKey: 'cost_dept_manager' },
      { name: 'productionApproval', taskDefinitionKey: 'cost_prod_admin' },
      { name: 'financeApproval', taskDefinitionKey: 'cost_finance' }
    ])
  }
  for (const application of draftApplications) {
    assert.equal(application.expectedStatus, 'draft')
    assert.equal('workflow' in application, false)
  }
})

test('inventory documents and derived ledgers close every planned item exactly', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })
  const acceptances = new Map(plan.stages.acceptances.items.map((item) => [item.key, item]))
  const inbounds = new Map(plan.stages.inbounds.items.map((item) => [item.key, item]))
  const outbounds = new Map(plan.stages.outbounds.items.map((item) => [item.key, item]))
  const quantityUnits = (value) => Math.round(Number(value) * 10000)

  assert.equal(inbounds.size, 80)
  assert.equal(outbounds.size, 80)
  assert.equal(new Set([...inbounds.values()].map((item) => item.inboundNo)).size, 80)
  assert.equal(new Set([...outbounds.values()].map((item) => item.outboundNo)).size, 80)
  const acceptedByBatch = new Map()
  const inboundByProject = new Map()
  const outboundByProject = new Map()
  for (const inbound of inbounds.values()) {
    assert.match(inbound.inboundNo, new RegExp(`^${RUN_ID.toUpperCase()}-RK-\\d{4}$`))
    assert.equal(inbound.expectedStatus, 'confirmed')
    assert.equal(inbound.items.length, 5)
    assert.equal(new Set(inbound.items.map((item) => item.materialKey)).size, 5,
      `${inbound.key} unique materials`)
    for (const item of inbound.items) {
      assert.ok(acceptances.has(item.acceptanceRecordKey))
      assert.equal(acceptances.get(item.acceptanceRecordKey).projectKey, inbound.projectKey)
      acceptedByBatch.set(item.acceptanceRecordKey,
        (acceptedByBatch.get(item.acceptanceRecordKey) || 0) + quantityUnits(item.qty))
      inboundByProject.set(inbound.projectKey,
        (inboundByProject.get(inbound.projectKey) || 0) + quantityUnits(item.qty))
    }
  }
  for (const [acceptanceKey, acceptance] of acceptances) {
    assert.equal(acceptedByBatch.get(acceptanceKey), quantityUnits(acceptance.qualifiedQty),
      `${acceptanceKey} inbound capacity`)
  }
  for (const outbound of outbounds.values()) {
    assert.match(outbound.outboundNo, new RegExp(`^${RUN_ID.toUpperCase()}-CK-\\d{4}$`))
    assert.equal(outbound.expectedStatus, 'confirmed')
    assert.equal(outbound.items.length, 5)
    assert.equal(new Set(outbound.items.map((item) => item.materialKey)).size, 5,
      `${outbound.key} unique materials`)
    const inbound = inbounds.get(outbound.sourceInboundKey)
    assert.ok(inbound)
    assert.equal(outbound.projectKey, inbound.projectKey)
    assert.deepEqual(outbound.items.map(({ materialKey, qty }) => ({ materialKey, qty })),
      inbound.items.map(({ materialKey, qty }) => ({ materialKey, qty })))
    for (const item of outbound.items) {
      outboundByProject.set(outbound.projectKey,
        (outboundByProject.get(outbound.projectKey) || 0) + quantityUnits(item.qty))
    }
  }
  assert.deepEqual([...inboundByProject.values()], [10000, 10000, 10000, 10000])
  assert.deepEqual([...outboundByProject.values()], [10000, 10000, 10000, 10000])

  const documents = new Map([...inbounds, ...outbounds])
  const ledgerSources = new Set()
  const ledgerTypes = { product_inbound: 0, product_outbound: 0 }
  assert.equal(plan.stages.stockLedgers.items.length, 800)
  for (const ledger of plan.stages.stockLedgers.items) {
    const document = documents.get(ledger.sourceDocumentKey)
    assert.ok(document, `${ledger.key} source document`)
    const sourceItem = document.items[ledger.sourceItemIndex]
    assert.ok(sourceItem, `${ledger.key} source item`)
    assert.equal(ledger.projectKey, document.projectKey)
    assert.equal(ledger.materialKey, sourceItem.materialKey)
    assert.equal(ledger.changeQty, ledger.bizType === 'product_inbound'
      ? sourceItem.qty : `-${sourceItem.qty}`)
    assert.equal(ledgerSources.has(`${ledger.sourceDocumentKey}:${ledger.sourceItemIndex}`), false)
    ledgerSources.add(`${ledger.sourceDocumentKey}:${ledger.sourceItemIndex}`)
    ledgerTypes[ledger.bizType] += 1
  }
  assert.equal(ledgerSources.size, 800)
  assert.deepEqual(ledgerTypes, { product_inbound: 400, product_outbound: 400 })
})

// Repository seed coverage is intentionally exact.
test('report definitions are exactly the eight repository seed report codes', () => {
  const plan = buildProvisioningPlan({ runId: RUN_ID })

  assert.deepEqual(plan.stages.reportDefinitions.items.map((item) => item.code),
    REPORT_DEFINITION_CODES)
  assert.equal(new Set(REPORT_DEFINITION_CODES).size, 8)
})
