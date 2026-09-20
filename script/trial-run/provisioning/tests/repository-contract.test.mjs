import assert from 'node:assert/strict'
import test from 'node:test'

import { resolveTemplate } from '../api-client.mjs'
import { validateProvisioningContract } from '../contract.mjs'
import { buildProvisioningPlan } from '../plan.mjs'
import { buildRepositoryContractReport } from '../repository-contract.mjs'

test('repository contract report exposes only proven real APIs and exact blockers', () => {
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  assert.doesNotThrow(() => validateProvisioningContract(report.contract,
    { requiredStages: Object.keys(report.contract.stages) }))

  assert.equal(report.contract.auth.ownerLogin.path, '/system/auth/login')
  assert.equal(report.contract.stages.tenants.create.path, '/system/tenant/create')
  assert.equal(report.contract.stages.tenants.lookup.auth, 'bootstrap')
  assert.equal(report.contract.stages.tenants.create.auth, 'bootstrap')
  assert.equal(report.contract.stages.tenants.verify.auth, 'bootstrap')
  assert.equal(report.contract.stages.tenants.create.bodyTemplate.password,
    '${secretRef:item.adminCredentialRef}')
  assert.equal(report.contract.stages.tenants.create.bodyTemplate.packageId,
    '${secret:TRIAL_TENANT_PACKAGE_ID}')
  assert.equal(report.contract.stages.tenants.create.bodyTemplate.expireTime,
    '${secret:TRIAL_TENANT_EXPIRE_TIME}')
  assert.equal('password' in report.contract.stages.tenants.verify.evidenceFields, false)
  assert.equal(report.contract.stages.tenants.cleanup.mode, 'environment')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'tenants'), false)
  assert.equal(report.contract.stages.roles.lookup.path, '/system/role/page')
  assert.equal(report.contract.stages.roles.create.path, '/system/role/create')
  assert.equal(report.contract.stages.roles.verify.path, '/system/role/get')
  assert.equal(report.contract.stages.roles.cleanup.path, '/system/role/delete')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'roles'), false)
  assert.equal(report.contract.stages.departments.lookup.path, '/system/dept/list')
  assert.equal(report.contract.stages.departments.create.path, '/system/dept/create')
  assert.equal(report.contract.stages.departments.verify.path, '/system/dept/get')
  assert.equal(report.contract.stages.departments.cleanup.path, '/system/dept/delete')
  assert.equal(report.contract.stages.departments.create.bodyTemplate.parentId,
    '${refOr:item.parentKey:item.parentId}')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'departments'), false)
  assert.equal(report.contract.stages.accounts.lookup.path, '/system/user/page')
  assert.equal(report.contract.stages.accounts.create.path, '/system/user/create')
  assert.equal(report.contract.stages.accounts.create.bodyTemplate.mobile, '${item.mobile}')
  assert.equal(report.contract.stages.accounts.reconcile[0].name, 'assignProfile')
  assert.equal(report.contract.stages.accounts.reconcile[0].path,
    '/system/user/update')
  assert.equal(report.contract.stages.accounts.reconcile[0].observe.path, '/system/user/get')
  assert.deepEqual(report.contract.stages.accounts.reconcile[0].observe.allowNullEvidenceFields,
    ['mobile'])
  assert.equal(report.contract.stages.accounts.reconcile[1].path,
    '/system/permission/assign-user-role')
  assert.equal(report.contract.stages.accounts.verify.queryTemplate.roleId, '${ref:roleKey}')
  assert.equal(report.contract.stages.accounts.verify.evidenceFields.userId, 'id')
  assert.equal(report.contract.stages.accounts.verify.evidenceFields.mobile, 'mobile')
  assert.equal(report.contract.stages.accounts.verify.evidenceMatches.mobile, 'item.mobile')
  assert.equal(report.contract.stages.accounts.verify.evidenceContext.tenantId, '${tenantId}')
  assert.equal(report.contract.stages.accounts.cleanup.path, '/system/user/delete')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'accounts'), false)
  assert.deepEqual(report.contract.stages.projects.verify.evidenceMatches.status, [
    'opened', 'technical_preparing', 'technical_confirmed', 'pending_dispatch',
    'dispatched', 'producing', 'pending_acceptance', 'reworking', 'pending_inbound',
    'partial_inbound', 'pending_outbound', 'partial_outbound', 'delivered',
    'warranty', 'completed'
  ])
  assert.equal(report.contract.stages.reportDefinitions.mode, 'reference')
  assert.equal(report.contract.stages.reportDefinitions.lookup.path, '/project/report/def/page')
  assert.equal(report.contract.stages.attachments.steps[0].path, '/infra/file/upload')
  assert.equal(report.contract.stages.attachments.steps[0].observe.path, '/infra/file/page')
  assert.equal(report.contract.stages.attachments.steps[0].observe.method, 'GET')
  assert.equal(report.contract.stages.attachments.steps[0].observe.auth, 'bootstrap')
  assert.equal(report.contract.stages.attachments.steps[1].observe.path,
    '/project/attachment/list')
  assert.deepEqual(report.contract.stages.attachments.steps.map((step) =>
    Object.keys(step.evidenceFields)), [['fileUrl'], ['id']])
  assert.equal(report.contract.stages.aiTasks.create.path, '/project/ai/task/create')
  assert.equal(report.contract.stages.aiTasks.cleanup.mode, 'environment')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'aiTasks'), false)
  assert.equal(report.contract.stages.knowledgeQueries.mode, 'probe')
  assert.equal(report.contract.stages.knowledgeQueries.lookup.path,
    '/project/ai/knowledge/retrieve')
  assert.deepEqual(report.contract.stages.knowledgeQueries.probes.map((probe) => probe.name),
    ['allowed', 'forbidden'])
  assert.deepEqual(report.contract.stages.knowledgeQueries.probes[1].acceptBusinessCodes,
    [1050100000])
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'knowledgeQueries'), false)
  assert.ok(report.contract.stages.attachments.steps[0].multipartTemplate)
  assert.equal(report.contract.stages.handovers.lookup.path, '/project/process-handover/page')
  assert.deepEqual(report.contract.stages.handovers.lookup.matchFields, {
    previousTaskId: '${ref:previousTaskKey}', nextTaskId: '${ref:nextTaskKey}'
  })
  assert.equal(report.contract.stages.handovers.lookup.actor, 'observer')
  assert.equal(report.contract.stages.handovers.verify.actor, 'observer')
  assert.equal('auth' in report.contract.stages.handovers.lookup, false)
  assert.equal('auth' in report.contract.stages.handovers.verify, false)
  assert.equal(report.contract.stages.processTasks.lookup.matchFields.projectId,
    '${ref:projectKey}')
  assert.equal(report.contract.stages.processTasks.verify.evidenceMatches.projectId,
    '${ref:projectKey}')
  assert.equal(report.contract.stages.processTasks.verify.evidenceMatches.ownerUserId,
    '${ref:ownerKey}')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'processTasks'), false)
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'handovers'), false)
  const workReports = report.contract.stages.workReports
  assert.equal(workReports.mode, 'managed')
  assert.equal(workReports.lookup.path, '/project/mobile/work-report/page')
  assert.deepEqual(workReports.lookup.queryTemplate, {
    pageNo: 1, pageSize: 100, processTaskId: '${ref:processTaskKey}',
    reportDateBegin: '${item.reportDate}', reportDateEnd: '${item.reportDate}'
  })
  assert.deepEqual(workReports.lookup.matchFields, {
    processTaskId: '${ref:processTaskKey}', reportUserId: '${ref:ownerKey}',
    requestId: 'item.requestId', reportDate: 'item.reportDate',
    reportContent: 'item.reportContent'
  })
  assert.equal(workReports.create.path, '/project/mobile/work-report/create')
  assert.deepEqual(workReports.create.requiredFields,
    ['requestId', 'processTaskId', 'reportDate', 'workHours',
      'progressPercent', 'reportContent'])
  assert.equal(workReports.verify.path, '/project/mobile/work-report/get')
  assert.deepEqual(Object.keys(workReports.verify.evidenceFields), [
    'id', 'requestId', 'projectId', 'processTaskId', 'reportUserId', 'reportDeptId', 'reportDate',
    'workHours', 'progressPercent', 'reportContent', 'status'
  ])
  assert.equal(workReports.cleanup.mode, 'environment')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'workReports'), false)

  const acceptances = report.contract.stages.acceptances
  assert.equal(acceptances.mode, 'managed')
  assert.equal(acceptances.lookup.path, '/project/acceptance-record/page')
  assert.deepEqual(acceptances.lookup.matchFields, {
    acceptanceNo: 'item.acceptanceNo', projectId: '${ref:projectKey}'
  })
  assert.equal(acceptances.create.path, '/project/acceptance-record/create')
  assert.deepEqual(acceptances.create.requiredFields, [
    'acceptanceNo', 'projectId', 'batchQty', 'acceptanceType',
    'qualifiedQty', 'unqualifiedQty'
  ])
  assert.equal('processTaskId' in acceptances.create.bodyTemplate, false)
  assert.equal(acceptances.verify.path, '/project/acceptance-record/get')
  assert.deepEqual(Object.keys(acceptances.verify.evidenceFields), [
    'id', 'acceptanceNo', 'projectId', 'processTaskId', 'batchQty', 'acceptanceType',
    'status', 'result', 'acceptanceDate', 'inspectorUserId', 'qualifiedQty', 'unqualifiedQty'
  ])
  assert.equal(acceptances.verify.evidenceMatches.processTaskId, '${ref:processTaskKey}')
  assert.equal(acceptances.cleanup.mode, 'environment')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'acceptances'), false)

  const materials = report.contract.stages.materials
  assert.equal(materials.mode, 'managed')
  assert.equal(materials.lookup.path, '/project/material/page')
  assert.equal(materials.lookup.auth, 'bootstrap')
  assert.deepEqual(materials.lookup.matchFields, { materialCode: 'item.materialCode' })
  assert.equal(materials.create.path, '/project/material/create')
  assert.equal(materials.create.auth, 'bootstrap')
  assert.deepEqual(materials.create.requiredFields,
    ['materialCode', 'materialName', 'unit', 'status'])
  assert.equal(materials.verify.path, '/project/material/get')
  assert.equal(materials.verify.auth, 'bootstrap')
  assert.deepEqual(materials.verify.evidenceMatches, {
    materialCode: 'item.materialCode', materialName: 'item.materialName',
    unit: 'item.unit', status: 'item.status'
  })
  assert.equal(materials.cleanup.mode, 'environment')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'materials'), false)

  const materialRequisitions = report.contract.stages.materialRequisitions
  assert.equal(materialRequisitions.mode, 'managed')
  assert.equal(materialRequisitions.lookup.path, '/project/material-requisition/page')
  assert.deepEqual(materialRequisitions.lookup.matchFields, {
    requisitionNo: 'item.requisitionNo', projectId: '${ref:projectKey}',
    applicantUserId: '${ref:ownerKey}', approvalStatus: 'draft'
  })
  assert.equal(materialRequisitions.create.path, '/project/material-requisition/create')
  assert.equal(materialRequisitions.create.auth, 'bootstrap')
  assert.deepEqual(materialRequisitions.create.requiredFields,
    ['requisitionNo', 'projectId', 'applicantUserId', 'applicantDeptId', 'items'])
  assert.deepEqual(materialRequisitions.create.bodyTemplate.items, [{
    materialId: '${ref:materialKey}', qty: '${item.qty}',
    unitPrice: '${item.unitPrice}', remark: '${item.reason}'
  }])
  assert.equal(materialRequisitions.verify.path, '/project/material-requisition/get')
  assert.equal(materialRequisitions.verify.evidenceMatches.approvalStatus, 'draft')
  assert.equal(materialRequisitions.verify.evidenceMatches.itemMaterialId,
    '${ref:materialKey}')
  assert.deepEqual(materialRequisitions.verify.numericEvidenceMatches,
    { itemQty: 'item.qty', itemUnitPrice: 'item.unitPrice' })
  assert.equal(materialRequisitions.cleanup.path, '/project/material-requisition/delete')
  assert.equal(materialRequisitions.cleanup.auth, 'bootstrap')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'materialRequisitions'), false)

  const costApplications = report.contract.stages.costApplications
  assert.equal(costApplications.mode, 'workflow')
  assert.equal(costApplications.lookup.path, '/project/cost-apply/page')
  assert.deepEqual(costApplications.lookup.matchFields, {
    applyNo: 'item.applyNo', projectId: '${ref:projectKey}',
    applicantUserId: '${ref:ownerKey}'
  })
  assert.equal(costApplications.create.path, '/project/cost-apply/create')
  assert.equal(costApplications.create.auth, 'bootstrap')
  assert.deepEqual(costApplications.create.requiredFields, [
    'applyNo', 'projectId', 'applicantUserId', 'applicantDeptId',
    'costType', 'amount', 'occurDate'
  ])
  assert.equal(costApplications.verify.path, '/project/cost-apply/get')
  assert.equal(costApplications.verify.evidenceMatches.approvalStatus, 'item.expectedStatus')
  assert.equal(costApplications.verify.numericEvidenceMatches.amount, 'item.amount')
  assert.equal(costApplications.verify.dateEvidenceMatches.occurDate, 'item.occurDate')
  assert.equal(costApplications.verify.evidenceContext.ownerUserId, '${ref:ownerKey}')
  assert.equal(costApplications.cleanup.mode, 'environment')
  assert.equal(costApplications.workflow.processInstancePath, 'processInstanceId')
  assert.equal(costApplications.workflow.maxObserveAttempts, 10)
  assert.equal(costApplications.workflow.maxActionAttempts, 2)
  assert.deepEqual(costApplications.workflow.completeWhen, { approvalStatus: 'confirmed' })
  assert.equal(costApplications.workflow.submit.path, '/project/cost-apply/submit')
  assert.equal(costApplications.workflow.submit.actor, 'owner')
  assert.deepEqual(costApplications.workflow.submit.bodyTemplate,
    { id: '${result.id}', startUserSelectAssignees: {} })
  assert.equal(costApplications.workflow.submit.observe.path, '/project/cost-apply/get')
  assert.deepEqual(costApplications.workflow.submit.startWhen, { approvalStatus: 'draft' })
  assert.deepEqual(costApplications.workflow.submit.completeWhen,
    { approvalStatus: 'processing' })
  assert.equal(costApplications.workflow.taskLookup.path,
    '/bpm/task/list-by-process-instance-id')
  assert.deepEqual(costApplications.workflow.taskLookup.matchFields, {
    processInstanceId: '${workflow.processInstanceId}', status: 1, endTime: null,
    taskDefinitionKey: '${workflow.step.taskDefinitionKey}'
  })
  assert.deepEqual(costApplications.workflow.steps.map((step) => step.taskDefinitionKey),
    ['cost_dept_manager', 'cost_prod_admin', 'cost_finance'])
  for (const step of costApplications.workflow.steps) {
    assert.equal(step.action.path, '/project/approval/task/approve')
    assert.equal(step.action.method, 'PUT')
    assert.equal(step.action.actor, 'taskAssignee')
    assert.deepEqual(step.action.bodyTemplate, {
      id: '${workflow.taskId}', reason: `O13 ${step.name}`,
      variables: {}, nextAssignees: {}
    })
  }
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'costApplications'), false)

  const costLedgers = report.contract.stages.costLedgers
  assert.equal(costLedgers.mode, 'derived')
  assert.equal(costLedgers.observeAttempts, 10)
  assert.equal(costLedgers.lookup.path, '/project/cost-ledger/page')
  assert.deepEqual(costLedgers.lookup.matchFields, {
    projectId: '${ref:projectKey}', sourceType: 'item.sourceType',
    sourceId: '${ref:costApplicationKey}', costType: 'item.costType'
  })
  assert.equal('create' in costLedgers, false)
  assert.deepEqual(costLedgers.verify.evidenceFields, {
    id: 'id', projectId: 'projectId', sourceType: 'sourceType', sourceId: 'sourceId',
    costType: 'costType', amount: 'amount', occurDate: 'occurDate', remark: 'remark'
  })
  assert.equal(costLedgers.verify.numericEvidenceMatches.amount, 'item.amount')
  assert.equal(costLedgers.verify.evidenceMatches.remark, 'item.remark')
  assert.equal(costLedgers.verify.evidenceContext.ownerUserId, '${ref:ownerKey}')
  assert.equal(costLedgers.cleanup.mode, 'environment')
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'costLedgers'), false)

  const inbounds = report.contract.stages.inbounds
  assert.equal(inbounds.mode, 'lifecycle')
  assert.equal(inbounds.lookup.path, '/project/product-inbound/page')
  assert.deepEqual(inbounds.lookup.matchFields, {
    inboundNo: 'item.inboundNo', projectId: '${ref:projectKey}'
  })
  assert.equal(inbounds.create.path, '/project/product-inbound/create')
  assert.equal(inbounds.create.bodyTemplate.items.length, 5)
  assert.deepEqual(inbounds.transitions.map((transition) => transition.name), ['confirm'])
  assert.equal(inbounds.transitions[0].path, '/project/product-inbound/confirm')
  assert.equal(inbounds.transitions[0].observe.path, '/project/product-inbound/get')
  assert.deepEqual(inbounds.transitions[0].startWhen, { status: 'draft' })
  assert.deepEqual(inbounds.transitions[0].completeWhen, { status: 'confirmed' })
  assert.equal(inbounds.verify.path, '/project/product-inbound/get')
  assert.equal(inbounds.verify.evidenceMatches.status, 'item.expectedStatus')
  assert.equal(inbounds.verify.evidenceContext.ownerUserId, '${ref:ownerKey}')
  for (let responseIndex = 0; responseIndex < 5; responseIndex += 1) {
    const plannedIndex = 4 - responseIndex
    assert.equal(inbounds.verify.evidenceFields[`item${responseIndex}MaterialId`],
      `items.${responseIndex}.materialId`)
    assert.equal(inbounds.verify.evidenceFields[`item${responseIndex}AcceptanceRecordId`],
      `items.${responseIndex}.acceptanceRecordId`)
    assert.equal(inbounds.verify.evidenceFields[`item${responseIndex}Qty`],
      `items.${responseIndex}.qty`)
    assert.equal(inbounds.verify.evidenceMatches[`item${responseIndex}MaterialId`],
      `\${ref:items.${plannedIndex}.materialKey}`)
    assert.equal(inbounds.verify.evidenceMatches[`item${responseIndex}AcceptanceRecordId`],
      `\${ref:items.${plannedIndex}.acceptanceRecordKey}`)
    assert.equal(inbounds.verify.numericEvidenceMatches[`item${responseIndex}Qty`],
      `item.items.${plannedIndex}.qty`)
  }
  assert.equal(inbounds.cleanup.mode, 'environment')

  const outbounds = report.contract.stages.outbounds
  assert.equal(outbounds.mode, 'lifecycle')
  assert.equal(outbounds.lookup.path, '/project/product-outbound/page')
  assert.deepEqual(outbounds.lookup.matchFields, {
    outboundNo: 'item.outboundNo', projectId: '${ref:projectKey}'
  })
  assert.equal(outbounds.create.path, '/project/product-outbound/create')
  assert.equal(outbounds.create.bodyTemplate.items.length, 5)
  assert.deepEqual(outbounds.transitions.map((transition) => transition.name), ['confirm'])
  assert.equal(outbounds.transitions[0].path, '/project/product-outbound/confirm')
  assert.equal(outbounds.transitions[0].observe.path, '/project/product-outbound/get')
  assert.deepEqual(outbounds.transitions[0].startWhen, { status: 'draft' })
  assert.deepEqual(outbounds.transitions[0].completeWhen, { status: 'confirmed' })
  assert.equal(outbounds.verify.path, '/project/product-outbound/get')
  assert.equal(outbounds.verify.evidenceMatches.status, 'item.expectedStatus')
  assert.equal(outbounds.verify.evidenceContext.ownerUserId, '${ref:ownerKey}')
  for (let responseIndex = 0; responseIndex < 5; responseIndex += 1) {
    const plannedIndex = 4 - responseIndex
    assert.equal(outbounds.verify.evidenceFields[`item${responseIndex}MaterialId`],
      `items.${responseIndex}.materialId`)
    assert.equal(outbounds.verify.evidenceFields[`item${responseIndex}Qty`],
      `items.${responseIndex}.qty`)
    assert.equal(outbounds.verify.evidenceMatches[`item${responseIndex}MaterialId`],
      `\${ref:items.${plannedIndex}.materialKey}`)
    assert.equal(outbounds.verify.numericEvidenceMatches[`item${responseIndex}Qty`],
      `item.items.${plannedIndex}.qty`)
  }
  assert.equal(outbounds.cleanup.mode, 'environment')

  const stockLedgers = report.contract.stages.stockLedgers
  assert.equal(stockLedgers.mode, 'derived')
  assert.equal(stockLedgers.lookup.path, '/project/stock-ledger/page')
  assert.deepEqual(stockLedgers.lookup.matchFields, {
    materialId: '${ref:materialKey}', projectId: '${ref:projectKey}',
    bizType: 'item.bizType', bizId: '${ref:sourceDocumentKey}'
  })
  assert.equal('create' in stockLedgers, false)
  assert.equal(stockLedgers.verify.path, '/project/stock-ledger/page')
  assert.equal(stockLedgers.verify.evidenceFields.sourceDocumentId, 'bizId')
  assert.equal(stockLedgers.verify.evidenceMatches.sourceDocumentId,
    '${ref:sourceDocumentKey}')
  assert.equal(stockLedgers.verify.evidenceContext.ownerUserId, '${ref:ownerKey}')
  assert.equal(stockLedgers.verify.numericEvidenceMatches.changeQty, 'item.changeQty')
  for (const stage of ['inbounds', 'outbounds', 'stockLedgers', 'projectCompletion']) {
    assert.equal(report.blockers.some((blocker) => blocker.stage === stage), false)
  }

  const planApprovals = report.contract.stages.planApprovals
  assert.equal(planApprovals.mode, 'lifecycle')
  assert.equal(planApprovals.lookup.path, '/project/plan-approval/page')
  assert.equal(planApprovals.lookup.actor, 'submitter')
  assert.equal(planApprovals.lookup.paginate, true)
  assert.equal(planApprovals.lookup.listPath, 'list')
  assert.equal(planApprovals.lookup.totalPath, 'total')
  assert.deepEqual(planApprovals.lookup.matchFields, {
    planNo: 'item.planNo', projectId: '${ref:projectKey}'
  })
  assert.equal(planApprovals.create.path, '/project/plan-approval/create')
  assert.equal(planApprovals.create.actor, 'submitter')
  assert.deepEqual(planApprovals.create.requiredFields,
    ['planNo', 'projectId', 'planType', 'content', 'customData', 'remark'])
  assert.deepEqual(Object.keys(planApprovals.create.bodyTemplate).sort(),
    ['content', 'customData', 'planNo', 'planType', 'projectId', 'remark'])
  assert.deepEqual(planApprovals.transitions.map((transition) => transition.name), ['submit'])
  assert.equal(planApprovals.transitions[0].path, '/project/plan-approval/submit')
  assert.equal(planApprovals.transitions[0].actor, 'submitter')
  assert.deepEqual(planApprovals.transitions[0].bodyTemplate,
    { id: '${result.id}', startUserSelectAssignees: {} })
  assert.deepEqual(planApprovals.transitions[0].startWhen, { status: 'draft' })
  assert.deepEqual(planApprovals.transitions[0].completeWhen, { status: 'processing' })
  assert.equal(planApprovals.transitions[0].observe.path, '/project/plan-approval/get')
  assert.equal(planApprovals.transitions[0].observe.actor, 'submitter')
  assert.equal(planApprovals.verify.path, '/project/plan-approval/get')
  assert.equal(planApprovals.verify.actor, 'submitter')
  assert.deepEqual(planApprovals.verify.evidenceFields, {
    id: 'id', planNo: 'planNo', projectId: 'projectId', status: 'status',
    processInstanceId: 'processInstanceId', applicantUserId: 'applicantUserId',
    applicantDeptId: 'applicantDeptId'
  })
  assert.equal(planApprovals.verify.evidenceMatches.applicantUserId, '${ref:submitterKey}')
  assert.equal(planApprovals.verify.evidenceMatches.applicantDeptId,
    '${ref:submitterKey:verification.deptId}')
  assert.equal(planApprovals.cleanup.mode, 'environment')

  const bpmTodos = report.contract.stages.bpmTodos
  assert.equal(bpmTodos.mode, 'derived')
  assert.equal(bpmTodos.lookup.path, '/bpm/task/list-by-process-instance-id')
  assert.equal(bpmTodos.lookup.auth, 'bootstrap')
  assert.deepEqual(bpmTodos.lookup.queryTemplate, {
    processInstanceId: '${ref:planApprovalKey:verification.processInstanceId}'
  })
  assert.deepEqual(bpmTodos.lookup.matchFields, {
    processInstanceId: '${ref:planApprovalKey:verification.processInstanceId}',
    status: 'item.expectedStatus', endTime: 'item.expectedEndTime',
    taskDefinitionKey: 'item.expectedTaskDefinitionKey'
  })
  assert.equal('create' in bpmTodos, false)
  assert.equal(bpmTodos.verify.path, '/bpm/task/list-by-process-instance-id')
  assert.equal(bpmTodos.verify.auth, 'bootstrap')
  assert.deepEqual(bpmTodos.verify.matchFields, bpmTodos.lookup.matchFields)
  assert.deepEqual(bpmTodos.verify.evidenceFields, {
    id: 'id', taskId: 'id', processInstanceId: 'processInstanceId',
    taskDefinitionKey: 'taskDefinitionKey', assigneeUserId: 'assigneeUser.id',
    status: 'status', endTime: 'endTime'
  })
  assert.deepEqual(bpmTodos.verify.allowNullEvidenceFields, ['endTime'])
  assert.equal(Object.values(bpmTodos.verify.evidenceFields)
    .some((path) => path.startsWith('processInstance.')), false)
  assert.equal(bpmTodos.verify.evidenceContext.startUserId,
    '${ref:planApprovalKey:verification.applicantUserId}')
  assert.equal(bpmTodos.verify.evidenceMatches.processInstanceId,
    '${ref:planApprovalKey:verification.processInstanceId}')
  assert.equal(bpmTodos.verify.evidenceMatches.status, 'item.expectedStatus')
  assert.equal(bpmTodos.verify.evidenceMatches.endTime, 'item.expectedEndTime')
  assert.equal(bpmTodos.verify.evidenceMatches.taskDefinitionKey,
    'item.expectedTaskDefinitionKey')
  assert.equal('startUserId' in bpmTodos.verify.evidenceMatches, false)
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'planApprovals'), false)
  assert.equal(report.blockers.some((blocker) => blocker.stage === 'bpmTodos'
    && blocker.reason.startsWith('No repository-proven')), false)

  const bpmDefinitions = report.contract.stages.bpmDefinitions
  assert.equal(bpmDefinitions.mode, 'managed')
  assert.equal(bpmDefinitions.lookup.path, '/bpm/model/list')
  assert.equal(bpmDefinitions.create.path, '/bpm/model/create')
  assert.deepEqual(bpmDefinitions.create.bodyTemplate.managerUserIds,
    ['${secret:TRIAL_ADMIN_USER_ID}', '${ref:managerKey}'])
  assert.deepEqual(bpmDefinitions.create.bodyTemplate.startUserIds, [])
  assert.deepEqual(bpmDefinitions.create.bodyTemplate.startDeptIds, [])
  assert.equal(bpmDefinitions.reconcile.length, 1)
  assert.equal(bpmDefinitions.reconcile[0].path, '/bpm/model/deploy')
  assert.equal(bpmDefinitions.reconcile[0].observe.path, '/bpm/process-definition/get')
  assert.equal(bpmDefinitions.reconcile[0].observe.allowAbsent, true)
  assert.deepEqual(bpmDefinitions.reconcile[0].observe.evidenceFields,
    { id: 'id', key: 'key', version: 'version' })
  assert.equal(bpmDefinitions.verify.path, '/bpm/process-definition/get')
  assert.equal(bpmDefinitions.verify.idPath, 'modelId')
  assert.equal(bpmDefinitions.verify.evidenceFields.id, 'modelId')
  assert.equal(bpmDefinitions.verify.evidenceFields.definitionId, 'id')

  assert.equal(report.contract.stages.processExecution.reportLookup.actor, 'nodeOwner')
  assert.equal(report.contract.stages.processExecution.handoverLookup.actor, 'nextOwner')
  assert.equal(report.contract.stages.processTasks.lookup.auth, 'bootstrap')
  assert.equal(report.contract.stages.processTasks.verify.auth, 'bootstrap')
  assert.equal(report.contract.stages.handovers.lookup.actor, 'observer')
  assert.equal(report.contract.stages.handovers.verify.actor, 'observer')

  const departmentHeads = report.contract.stages.departmentHeads
  assert.equal(departmentHeads.mode, 'managed')
  assert.equal(departmentHeads.existing, true)
  assert.equal(departmentHeads.lookup.path, '/system/dept/list')
  assert.equal(departmentHeads.lookup.queryTemplate.name,
    '${ref:departmentKey:verification.name}')
  assert.equal(departmentHeads.reconcile[0].path, '/system/dept/update')
  assert.equal(departmentHeads.verify.evidenceMatches.leaderUserId, '${ref:leaderKey}')

  const knowledgeBuilds = report.contract.stages.knowledgeBuilds
  assert.equal(knowledgeBuilds.mode, 'composite')
  assert.equal(knowledgeBuilds.steps[0].path, '/project/ai/knowledge/rebuild')
  assert.deepEqual(knowledgeBuilds.steps[0].evidenceFields,
    { failed: 'failed', sourceFailed: 'sourceFailed', failures: 'failures' })
  assert.deepEqual(knowledgeBuilds.steps[0].evidenceMatches,
    { failed: 0, sourceFailed: 0, failures: [] })
  assert.deepEqual(knowledgeBuilds.steps[0].recovery, { mode: 'failClosed' })
  assert.deepEqual(knowledgeBuilds.steps[1].recovery, { mode: 'failClosed' })
  assert.deepEqual(knowledgeBuilds.steps[1].evidenceFields,
    { id: '0.id', projectId: '0.projectId' })
  assert.deepEqual(knowledgeBuilds.steps[1].evidenceMatches,
    { projectId: '${ref:projectKey}' })
  assert.equal(knowledgeBuilds.resultIdPath, 'id')
  assert.equal(knowledgeBuilds.verify.path, '/project/ai/knowledge/retrieve')

  assert.equal(Object.keys(report.contract.stages).length, 31)
  assert.deepEqual(report.blockers, [])
  assert.equal(report.runnable, true)
})

test('BPM todo evidence is complete without a nested process instance response', () => {
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })
  const verify = report.contract.stages.bpmTodos.verify
  const response = {
    id: 'task-701', processInstanceId: 'process-501', taskDefinitionKey: 'plan_purchase',
    assigneeUser: { id: 201 }, status: 1, endTime: null
  }
  const context = {
    tenantId: 101,
    item: { planApprovalKey: 'plan-approval:0001', projectKey: 'project:01',
      expectedTaskDefinitionKey: 'plan_purchase', expectedStatus: 1, expectedEndTime: null },
    resolved: {
      'plan-approval:0001': { id: 501,
        verification: { processInstanceId: 'process-501', applicantUserId: 111 } },
      'project:01': { id: 301 }
    }
  }
  const valueAt = (source, path) => String(path).split('.')
    .reduce((value, part) => value?.[part], source)
  const evidence = {
    ...Object.fromEntries(Object.entries(verify.evidenceFields)
      .map(([name, path]) => [name, valueAt(response, path)])),
    ...Object.fromEntries(Object.entries(verify.evidenceContext)
      .map(([name, template]) => [name, resolveTemplate(template, context, {})]))
  }

  assert.deepEqual(evidence, {
    id: 'task-701', taskId: 'task-701', processInstanceId: 'process-501',
    taskDefinitionKey: 'plan_purchase', assigneeUserId: 201, status: 1, endTime: null,
    tenantId: 101, projectId: 301, planApprovalId: 501, startUserId: 111
  })
  assert.equal(evidence.startUserId,
    context.resolved['plan-approval:0001'].verification.applicantUserId)
  for (const [responsePath, expectedPath] of Object.entries(verify.matchFields)) {
    const expected = expectedPath.includes('${')
      ? resolveTemplate(expectedPath, context, {}) : valueAt(context, expectedPath)
    assert.equal(String(valueAt(response, responsePath)), String(expected))
  }
})

test('inventory create templates resolve every planned item reference', () => {
  const plan = buildProvisioningPlan({ runId: 'trial-20260729' })
  const report = buildRepositoryContractReport({
    baseUrl: 'http://127.0.0.1:49080/admin-api', bootstrapTenantId: 1
  })

  for (const stageName of ['inbounds', 'outbounds']) {
    const item = plan.stages[stageName].items[0]
    const resolved = { [item.projectKey]: { id: 100 } }
    item.items.forEach((line, index) => {
      resolved[line.materialKey] = { id: 200 + index }
      if (line.acceptanceRecordKey) resolved[line.acceptanceRecordKey] = { id: 300 + index }
    })
    const body = resolveTemplate(report.contract.stages[stageName].create.bodyTemplate,
      { item, resolved }, {})

    assert.deepEqual(body.items.map((line) => line.materialId), [200, 201, 202, 203, 204])
    if (stageName === 'inbounds') {
      assert.deepEqual(body.items.map((line) => line.acceptanceRecordId),
        item.items.map((line) => resolved[line.acceptanceRecordKey].id))
    }
  }
})
