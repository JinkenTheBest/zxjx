import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

import {
  PROJECT_POOLS, REPORT_DEFINITION_CODES, ROLE_ALIASES, ROLE_COUNTS, STAGE_ORDER
} from './constants.mjs'
import { loadSeedRoleMatrix } from './seed-role-matrix.mjs'

const RUN_ID_PATTERN = /^trial-[a-z0-9]{8,32}$/

function pad(value, width = 3) {
  return String(value).padStart(width, '0')
}

function stage(items) {
  return { items }
}

function bpmnTemplate(fileName, processName) {
  return readFileSync(fileURLToPath(new URL(`../../../docs/bpmn/${fileName}`, import.meta.url)), 'utf8')
    .replace(/(<process\b[^>]*\bname=")[^"]*(")/, `$1${processName}$2`)
    .replaceAll('__PROJECT_ROLE_PROJECT_PROD_ADMIN__', '${ref:prodAdminRoleKey}')
    .replaceAll('__PROJECT_ROLE_PROJECT_PURCHASE__', '${ref:purchaseRoleKey}')
    .replaceAll('__PROJECT_ROLE_PROJECT_FINANCE__', '${ref:financeRoleKey}')
}

function poolItems(runId) {
  const aliases = {
    sharedActive: 'SA',
    sharedCompleted: 'SC',
    isolatedDestructive: 'ID',
    permissionCanary: 'PC'
  }
  return Object.entries(PROJECT_POOLS).flatMap(([pool, count]) =>
    Array.from({ length: count }, (_, index) => ({
      key: `project:${pool}:${pad(index + 1, 2)}`,
      code: `TRIAL-${aliases[pool]}-${runId.slice('trial-'.length).toUpperCase()}-${pad(index + 1, 2)}`,
      name: `O13 ${pool} ${pad(index + 1, 2)}`,
      pool,
      tenantKey: 'tenant:participant',
      productQty: 1,
      desiredStatus: 'opened',
      finalStatus: pool === 'sharedCompleted' ? 'completed' : 'opened'
    })))
}

function accountItems() {
  const participants = Object.entries(ROLE_COUNTS).flatMap(([roleCode, count]) =>
    Array.from({ length: count }, (_, index) => ({
      key: `account:participant:${roleCode}:${pad(index + 1)}`,
      username: `o13${ROLE_ALIASES[roleCode]}${pad(index + 1)}`,
      name: `O13 ${ROLE_ALIASES[roleCode]} ${pad(index + 1)}`,
      tenantKey: 'tenant:participant',
      roleKey: `role:participant:${roleCode}`,
      departmentKey: roleCode === 'project_finance' ? 'department:participant:finance'
        : index % 2 === 0 ? 'department:participant:operations'
          : 'department:participant:delivery',
      credentialRef: 'TRIAL_PARTICIPANT_PASSWORD',
      roleCode,
      control: false
    })))
  const controls = Object.keys(ROLE_COUNTS).map((roleCode) => ({
    key: `account:control:${roleCode}`,
    username: `o13ctrl${ROLE_ALIASES[roleCode]}001`,
    name: `O13 ctrl ${ROLE_ALIASES[roleCode]}`,
    tenantKey: 'tenant:control',
    roleKey: `role:control:${roleCode}`,
    departmentKey: 'department:control:operations',
    credentialRef: 'TRIAL_CONTROL_PASSWORD',
    roleCode,
    control: true
  }))
  return [...participants, ...controls].map((item, index) => ({
    ...item,
    mobile: `199${pad(index + 1, 8)}`
  }))
}

function repeatedItems(count, prefix, mapper) {
  return Array.from({ length: count }, (_, index) => mapper(index, `${prefix}:${pad(index + 1, 4)}`))
}

function accountsForRoles(accounts, roles) {
  return accounts.filter((item) => !item.control && roles.includes(item.roleCode))
}

export function buildProvisioningPlan({ runId }) {
  if (!RUN_ID_PATTERN.test(runId || '')) {
    throw new Error('runId must match trial-[a-z0-9]{8,32}')
  }
  const accounts = accountItems()
  const roleMatrix = loadSeedRoleMatrix()
  const tenantRunKey = runId.slice('trial-'.length).slice(-24)
  const participants = accounts.filter((item) => !item.control)
  const projectOwners = accountsForRoles(accounts, ['project_leader'])
  const projects = poolItems(runId).map((project, index) => {
    const owner = projectOwners[index % projectOwners.length]
    return { ...project, ownerKey: owner.key, ownerDeptKey: owner.departmentKey }
  })
  const projectByKey = new Map(projects.map((project) => [project.key, project]))
  const activeProjects = projects.filter((item) => item.pool === 'sharedActive')
  const completedProjects = projects.filter((item) => item.pool === 'sharedCompleted')
  const destructiveProjects = projects.filter((item) => item.pool === 'isolatedDestructive')
  const processProjects = [...completedProjects, ...activeProjects, ...destructiveProjects]
  const destructiveHandoverStatuses = new Map(destructiveProjects.map((project, index) =>
    [project.key, index % 2 === 0 ? 'pending' : 'rejected']))
  const contracts = projects.map((project, index) => ({
    key: `contract:${pad(index + 1, 2)}`,
    contractNo: `${runId.toUpperCase()}-CT-${pad(index + 1, 2)}`,
    name: `O13 contract ${pad(index + 1, 2)}`,
    projectKey: project.key,
    ownerKey: project.ownerKey,
    tenantKey: 'tenant:participant'
  }))
  const contractByProject = new Map(contracts.map((contract) => [contract.projectKey, contract]))
  const approvalSubmitters = accountsForRoles(accounts, ['project_leader', 'project_prod_admin'])
  const acceptanceOwners = accountsForRoles(accounts,
    ['project_prod_admin', 'project_workshop_manager'])
  const dispatchers = accountsForRoles(accounts, ['project_dispatcher'])
  const purchaseOwners = accountsForRoles(accounts, ['project_purchase'])
  const financeOwners = accountsForRoles(accounts, ['project_finance'])
  const ledgerOwners = accountsForRoles(accounts, ['project_leader', 'project_finance'])
  const stockOwners = accountsForRoles(accounts, ['project_dispatcher', 'project_workshop_stat'])
  const reportOwners = accountsForRoles(accounts, ['project_leader', 'project_prod_admin'])
  const attachmentOwners = accountsForRoles(accounts,
    ['project_leader', 'project_prod_admin', 'project_dispatcher',
      'project_purchase'])
  const processChannels = [
    ...completedProjects.map((project) => ({ project, count: 60, finalStatus: 'finished' })),
    ...activeProjects.map((project) => ({ project, count: 10, finalStatus: 'pending' })),
    ...destructiveProjects.map((project) => ({ project, count: 3, finalStatus: 'pending' }))
  ]
  let taskAbsoluteIndex = 0
  const processTasks = processChannels.flatMap(({ project, count, finalStatus }, projectIndex) =>
    Array.from({ length: count }, (_, taskIndex) => {
      const sequence = taskIndex + 1
      const absoluteIndex = taskAbsoluteIndex++
      const owner = participants[absoluteIndex % participants.length]
      return {
        key: `process-task:${pad(absoluteIndex + 1, 4)}`,
        name: `O13 process task ${pad(absoluteIndex + 1, 4)}`,
        processCode: `o13-${pad(projectIndex + 1, 2)}-${pad(sequence, 2)}`,
        projectKey: project.key,
        pool: project.pool,
        contractKey: contractByProject.get(project.key).key,
        ownerKey: owner.key,
        ownerDeptKey: owner.departmentKey,
        tenantKey: 'tenant:participant',
        sequence,
        sortNo: sequence,
        expectedStatus: project.pool === 'isolatedDestructive' && sequence === 1
          ? (destructiveHandoverStatuses.get(project.key) === 'pending'
              ? 'pending_review' : 'in_progress')
          : finalStatus,
        ...(project.pool === 'isolatedDestructive' ? { destructive: true } : {})
      }
    }))
  const tasksByProject = new Map(processChannels.map(({ project }) => [project.key,
    processTasks.filter((task) => task.projectKey === project.key)]))
  const completedHandovers = completedProjects.flatMap((project, projectIndex) => {
    const tasks = tasksByProject.get(project.key)
    return Array.from({ length: 59 }, (_, edgeIndex) => {
      const previous = tasks[edgeIndex]
      const next = tasks[edgeIndex + 1]
      return {
        key: `handover:${pad(projectIndex * 59 + edgeIndex + 1, 4)}`,
        projectKey: project.key,
        pool: project.pool,
        processTaskKey: previous.key,
        previousTaskKey: previous.key,
        nextTaskKey: next.key,
        submitterKey: previous.ownerKey,
        ownerKey: next.ownerKey,
        observerKey: project.ownerKey,
        tenantKey: 'tenant:participant',
        expectedStatus: 'approved'
      }
    })
  })
  const destructiveHandovers = destructiveProjects.map((project, projectIndex) => {
    const tasks = tasksByProject.get(project.key)
    const expectedStatus = destructiveHandoverStatuses.get(project.key)
    return {
      key: `handover:${pad(completedHandovers.length + projectIndex + 1, 4)}`,
      projectKey: project.key, pool: project.pool,
      processTaskKey: tasks[0].key,
      previousTaskKey: tasks[0].key,
      nextTaskKey: tasks[1].key,
      submitterKey: tasks[0].ownerKey,
      ownerKey: tasks[1].ownerKey,
      observerKey: expectedStatus === 'pending' ? tasks[1].ownerKey : project.ownerKey,
      tenantKey: 'tenant:participant', expectedStatus, destructive: true
    }
  })
  const handovers = [...completedHandovers, ...destructiveHandovers]
  const ownerItem = (index, owners) => owners[index % owners.length]
  const projectScopedOwner = (index, owners, project) => {
    const eligible = owners.filter((owner) => {
      const dataScope = roleMatrix[owner.roleCode]?.dataScope
      if (dataScope === 1) return true
      if ([3, 4].includes(dataScope)) return owner.departmentKey === project.ownerDeptKey
      return dataScope === 5 && owner.key === project.ownerKey
    })
    if (eligible.length === 0) {
      throw new Error(`${project.key} has no eligible project-scoped owner`)
    }
    return ownerItem(index, eligible)
  }
  const taskItem = (index) => processTasks[index % processTasks.length]
  const materials = repeatedItems(80, 'material', (index, key) => ({
    key,
    materialCode: `${runId.toUpperCase()}-MAT-${pad(index + 1, 4)}`,
    materialName: `O13 material ${pad(index + 1, 4)}`,
    specModel: `O13-${pad(index + 1, 4)}`,
    unit: 'piece', status: 0,
    safeStock: '10.0000', maxStock: '100.0000',
    currentStock: '0.0000', availableStock: '0.0000',
    referencePrice: '5.00', warningLevel: 'low',
    projectKey: completedProjects[index % completedProjects.length].key,
    ownerKey: ownerItem(index, purchaseOwners).key, tenantKey: 'tenant:participant'
  }))
  const approvalTypes = ['purchase', 'expense', 'responsible']
  const approvalTaskDefinitions = {
    purchase: 'plan_purchase',
    expense: 'plan_finance',
    responsible: 'plan_responsible'
  }
  const planApprovals = repeatedItems(80, 'plan-approval', (index, key) => ({
    key,
    planNo: `${runId.toUpperCase()}-PA-${pad(index + 1, 4)}`,
    planType: approvalTypes[index % approvalTypes.length],
    content: `O13 trial approval ${pad(index + 1, 4)}`,
    customData: { trialRunId: runId },
    remark: `O13 ${runId}`,
    projectKey: taskItem(index).projectKey,
    submitterKey: ownerItem(index, approvalSubmitters).key,
    expectedStatus: 'processing',
    tenantKey: 'tenant:participant'
  }))
  const costTypes = ['transport', 'material', 'service']
  const costApplications = repeatedItems(80, 'cost-application', (index, key) => {
    const owner = ownerItem(index, financeOwners)
    const application = {
      key, applyNo: `${runId.toUpperCase()}-FY-${pad(index + 1, 4)}`,
      projectKey: destructiveProjects[index % destructiveProjects.length].key,
      ownerKey: owner.key, applicantDeptKey: owner.departmentKey,
      tenantKey: 'tenant:participant', costType: costTypes[index % costTypes.length],
      amount: '100.00', occurDate: '2026-07-29',
      description: `O13 ${runId} cost ${pad(index + 1, 4)}`,
      expectedStatus: index < 40 ? 'confirmed' : 'draft'
    }
    if (index >= 40) return application
    return { ...application, workflow: { steps: [
      { name: 'departmentApproval', taskDefinitionKey: 'cost_dept_manager' },
      { name: 'productionApproval', taskDefinitionKey: 'cost_prod_admin' },
      { name: 'financeApproval', taskDefinitionKey: 'cost_finance' }
    ] } }
  })
  const acceptances = repeatedItems(120, 'acceptance', (index, key) => {
    const projectIndex = Math.floor(index / 30)
    const batchIndex = index % 30
    const project = completedProjects[projectIndex]
    const finalTask = tasksByProject.get(project.key)[59]
    const batchQty = batchIndex === 29 ? '0.0343' : '0.0333'
    return {
      key, acceptanceNo: `${runId.toUpperCase()}-YS-${pad(index + 1, 4)}`,
      processTaskKey: finalTask.key, projectKey: project.key,
      ownerKey: projectScopedOwner(index, acceptanceOwners, project).key,
      tenantKey: 'tenant:participant', acceptanceDate: '2026-07-29',
      batchQty, acceptanceType: 'initial', qualifiedQty: batchQty,
      unqualifiedQty: 0, expectedStatus: 'qualified'
    }
  })
  const acceptancesByProject = new Map(completedProjects.map((project) => [project.key,
    acceptances.filter((acceptance) => acceptance.projectKey === project.key)]))
  const materialsByProject = new Map(completedProjects.map((project) => [project.key,
    materials.filter((material) => material.projectKey === project.key)]))
  const inboundLinesByProject = new Map(completedProjects.map((project) => [project.key,
    acceptancesByProject.get(project.key).flatMap((acceptance, batchIndex) => {
      const quantities = batchIndex < 20 ? ['0.0111', '0.0111', '0.0111']
        : batchIndex < 29 ? ['0.0083', '0.0083', '0.0083', '0.0084']
          : ['0.0085', '0.0085', '0.0085', '0.0088']
      return quantities.map((qty) => ({ acceptanceRecordKey: acceptance.key, qty }))
    })]))
  const inbounds = repeatedItems(80, 'inbound', (index, key) => {
    const project = completedProjects[index % completedProjects.length]
    const documentIndex = Math.floor(index / completedProjects.length)
    const projectMaterials = materialsByProject.get(project.key)
    const lines = inboundLinesByProject.get(project.key).slice(documentIndex * 5,
      documentIndex * 5 + 5)
    return {
      key, projectKey: project.key,
      ownerKey: ownerItem(index, dispatchers).key, tenantKey: 'tenant:participant',
      inboundNo: `${runId.toUpperCase()}-RK-${pad(index + 1, 4)}`,
      expectedStatus: 'confirmed',
      inboundDate: '2026-07-29', deliveryUnit: 'O13 workshop',
      warehouseCode: 'O13-FG', warehouseName: 'O13 finished goods',
      remark: `O13 ${runId} inbound ${pad(index + 1, 4)}`,
      items: lines.map((line, lineIndex) => {
        const material = projectMaterials[(documentIndex * 5 + lineIndex)
          % projectMaterials.length]
        return {
          ...line, materialKey: material.key, productName: material.materialName,
          specModel: material.specModel, unit: material.unit,
          unitPrice: material.referencePrice,
          remark: `O13 ${runId} inbound line ${lineIndex + 1}`
        }
      })
    }
  })
  const outbounds = inbounds.map((inbound, index) => ({
    key: `outbound:${pad(index + 1, 4)}`,
    projectKey: inbound.projectKey, sourceInboundKey: inbound.key,
    ownerKey: ownerItem(index, dispatchers).key, tenantKey: 'tenant:participant',
    outboundNo: `${runId.toUpperCase()}-CK-${pad(index + 1, 4)}`,
    expectedStatus: 'confirmed',
    outboundDate: '2026-07-29', customerName: 'O13 trial customer',
    warehouseCode: inbound.warehouseCode, warehouseName: inbound.warehouseName,
    remark: `O13 ${runId} outbound ${pad(index + 1, 4)}`,
    items: inbound.items.map(({ materialKey, productName, specModel, unit, qty, unitPrice },
      lineIndex) => ({
      materialKey, productName, specModel, unit, qty, unitPrice,
      remark: `O13 ${runId} outbound line ${lineIndex + 1}`
    }))
  }))
  const stockLedgers = [
    ...inbounds.map((document) => ({ document, bizType: 'product_inbound' })),
    ...outbounds.map((document) => ({ document, bizType: 'product_outbound' }))
  ].flatMap(({ document, bizType }) => document.items.map((item, sourceItemIndex) => ({
    projectKey: document.projectKey, materialKey: item.materialKey,
    sourceDocumentKey: document.key, sourceItemIndex, bizType,
    changeQty: bizType === 'product_inbound' ? item.qty : `-${item.qty}`
  }))).map((ledger, index) => ({
    key: `stock-ledger:${pad(index + 1, 4)}`, ...ledger,
    ownerKey: projectScopedOwner(index, stockOwners, projectByKey.get(ledger.projectKey)).key,
    tenantKey: 'tenant:participant'
  }))
  const completedTasks = processTasks.filter((task) => task.pool === 'sharedCompleted')
  const workReports = completedTasks.flatMap((task, taskIndex) =>
    Array.from({ length: 5 }, (_, reportIndex) => {
      const ordinal = reportIndex + 1
      return {
        key: `work-report:${pad(taskIndex * 5 + ordinal, 4)}`,
        requestId: `${runId}-wr-${pad(taskIndex + 1, 4)}-${ordinal}`,
        processTaskKey: task.key, projectKey: task.projectKey, ownerKey: task.ownerKey,
        tenantKey: 'tenant:participant', ordinal,
        reportDate: `2026-07-${pad(24 + ordinal, 2)}`,
        workHours: 1, progressPercent: ordinal * 20,
        reportContent: `O13 ${runId} ${task.processCode} report ${ordinal}`
      }
    }))
  const technicalPrepares = processProjects.map((project, index) => ({
    key: `technical-prepare:${pad(index + 1, 2)}`, projectKey: project.key,
    prepareNo: `${runId.toUpperCase()}-TP-${pad(index + 1, 2)}`,
    processRequirement: `O13 ${runId} process preparation`,
    technicalRequirement: `O13 ${runId} technical preparation`,
    safetyRequirement: `O13 ${runId} safety preparation`,
    ownerKey: project.ownerKey, tenantKey: project.tenantKey, expectedStatus: 'confirmed'
  }))
  const deliverySignoffs = completedProjects.flatMap((project, projectIndex) =>
    Array.from({ length: 20 }, (_, signoffIndex) => ({
      key: `delivery-signoff:${pad(projectIndex * 20 + signoffIndex + 1, 4)}`,
      signoffNo: `${runId.toUpperCase()}-QS-${pad(projectIndex * 20 + signoffIndex + 1, 4)}`,
      projectKey: project.key, ownerKey: project.ownerKey, tenantKey: project.tenantKey,
      outboundKey: outbounds.filter((outbound) => outbound.projectKey === project.key)[signoffIndex].key,
      signoffDate: '2026-07-29', expectedStatus: 'signed', sequence: signoffIndex + 1
    })))
  const projectWarranty = completedProjects.map((project, index) => ({
    key: `project-warranty:${pad(index + 1, 2)}`, projectKey: project.key,
    ownerKey: project.ownerKey, tenantKey: project.tenantKey, expectedStatus: 'warranty'
  }))
  const processExecution = processChannels.map(({ project, count }) => {
    const tasks = tasksByProject.get(project.key)
    const projectHandovers = handovers.filter((item) => item.projectKey === project.key)
    const baseWeight = Math.floor(1000000 / count)
    return {
      key: `process-execution:${project.pool}:${project.key.split(':').at(-1)}`,
      projectKey: project.key, ownerKey: project.ownerKey, tenantKey: project.tenantKey,
      pool: project.pool, channel: project.pool,
      templateNaturalKey: `O13-${runId.slice('trial-'.length)}-${project.pool}-${project.key.split(':').at(-1)}`,
      templateName: `O13 ${runId} ${project.pool} ${count}`,
      templateItems: tasks.map((task, index) => ({
        processCode: task.processCode, processName: task.name, sortNo: task.sortNo,
        weightPercent: ((index === tasks.length - 1
          ? 1000000 - baseWeight * (count - 1) : baseWeight) / 10000).toFixed(4),
        remark: `O13 ${runId}`
      })),
      executeLifecycle: project.pool === 'sharedCompleted',
      ...(project.pool === 'isolatedDestructive'
        ? { seedHandoverStatus: projectHandovers[0].expectedStatus } : {}),
      nodes: tasks.map((task) => {
        const handover = projectHandovers.find((item) => item.previousTaskKey === task.key)
        return {
          taskKey: task.key, processCode: task.processCode, ownerKey: task.ownerKey,
          ownerDeptKey: task.ownerDeptKey, sequence: task.sequence,
          expectedStatus: task.expectedStatus,
          reports: workReports.filter((report) => report.processTaskKey === task.key)
            .map(({ key, requestId, ordinal, reportDate, workHours, progressPercent,
              reportContent }) => ({ key, requestId, ordinal, reportDate, workHours,
              progressPercent, reportContent })),
          ...(handover ? { handoverKey: handover.key,
            handoverExpectedStatus: handover.expectedStatus } : {})
        }
      })
    }
  })
  const knowledgeQueries = repeatedItems(2, 'knowledge-query', (index, key) => ({
    key, projectKey: destructiveProjects[index % destructiveProjects.length].key,
    forbiddenProjectKey: projects.find((project) => project.pool === 'permissionCanary').key,
    ownerKey: reportOwners[index].key,
    tenantKey: 'tenant:participant',
    expectation: index === 0 ? 'allowed' : 'forbidden',
    query: `O13 isolated knowledge probe ${index + 1}`
  }))
  const stages = {
    tenants: stage([
      { key: 'tenant:participant', name: `O13P-${tenantRunKey}`, code: `${runId}-p`,
        accountCount: 101, adminUsername: 'o13participantadmin',
        adminCredentialRef: 'TRIAL_PARTICIPANT_ADMIN_PASSWORD' },
      { key: 'tenant:control', name: `O13C-${tenantRunKey}`, code: `${runId}-c`,
        accountCount: 9, adminUsername: 'o13controladmin',
        adminCredentialRef: 'TRIAL_CONTROL_ADMIN_PASSWORD' }
    ]),
    roles: stage(['participant', 'control'].flatMap((tenant) =>
      Object.keys(ROLE_COUNTS).map((roleCode) => ({
        key: `role:${tenant}:${roleCode}`,
        name: roleCode,
        code: roleCode,
        permissionCodes: roleMatrix[roleCode].permissionCodes,
        permissionMenuIds: roleMatrix[roleCode].permissionMenuIds,
        dataScope: roleMatrix[roleCode].dataScope,
        dataScopeDeptIds: roleMatrix[roleCode].dataScopeDeptIds,
        tenantKey: `tenant:${tenant}`
      })))),
    bpmDefinitions: stage([
      { key: 'bpm-definition:project-plan-approval', processKey: 'project_plan_approval',
        name: 'Project plan approval', route: '/project/plan-approval',
        bpmnXml: bpmnTemplate('project_plan_approval.bpmn20.xml', 'Project plan approval'),
        managerKey: 'account:participant:project_prod_admin:001',
        prodAdminRoleKey: 'role:participant:project_prod_admin',
        purchaseRoleKey: 'role:participant:project_purchase',
        financeRoleKey: 'role:participant:project_finance', tenantKey: 'tenant:participant' },
      { key: 'bpm-definition:project-cost-apply', processKey: 'project_cost_apply',
        name: 'Project cost application approval', route: '/project/cost-apply',
        bpmnXml: bpmnTemplate('project_cost_apply.bpmn20.xml',
          'Project cost application approval'),
        managerKey: 'account:participant:project_prod_admin:001',
        prodAdminRoleKey: 'role:participant:project_prod_admin',
        purchaseRoleKey: 'role:participant:project_purchase',
        financeRoleKey: 'role:participant:project_finance', tenantKey: 'tenant:participant' }
    ]),
    departments: stage(['participant', 'control'].flatMap((tenant) => [
      { key: `department:${tenant}:root`, name: 'O13 root', tenantKey: `tenant:${tenant}`,
        parentId: 0 },
      { key: `department:${tenant}:operations`, name: 'Operations',
        tenantKey: `tenant:${tenant}`, parentKey: `department:${tenant}:root` },
      { key: `department:${tenant}:delivery`, name: 'Delivery',
        tenantKey: `tenant:${tenant}`, parentKey: `department:${tenant}:root` },
      { key: `department:${tenant}:finance`, name: 'Finance',
        tenantKey: `tenant:${tenant}`, parentKey: `department:${tenant}:root` }
    ])),
    accounts: stage(accounts),
    departmentHeads: stage([{
      key: 'department-head:participant:finance',
      departmentKey: 'department:participant:finance',
      leaderKey: 'account:participant:project_finance:001', tenantKey: 'tenant:participant'
    }]),
    projects: stage(projects),
    contracts: stage(contracts),
    technicalPrepares: stage(technicalPrepares),
    processExecution: stage(processExecution),
    processTasks: stage(processTasks),
    handovers: stage(handovers),
    planApprovals: stage(planApprovals),
    bpmTodos: stage(planApprovals.map((approval, index) => ({
      key: `bpm-todo:${pad(index + 1, 4)}`,
      planApprovalKey: approval.key,
      projectKey: approval.projectKey,
      submitterKey: approval.submitterKey,
      expectedTaskDefinitionKey: approvalTaskDefinitions[approval.planType],
      expectedStatus: 1,
      expectedEndTime: null,
      tenantKey: 'tenant:participant'
    }))),
    materials: stage(materials),
    materialRequisitions: stage(repeatedItems(100, 'material-requisition', (index, key) => {
      const owner = ownerItem(index, purchaseOwners)
      return {
        key, requisitionNo: `${runId.toUpperCase()}-LL-${pad(index + 1, 4)}`,
        projectKey: destructiveProjects[index % destructiveProjects.length].key,
        materialKey: materials[index % materials.length].key,
        ownerKey: owner.key, applicantDeptKey: owner.departmentKey,
        tenantKey: 'tenant:participant', qty: '2.0000', unitPrice: '5.00',
        reason: `O13 ${runId} requisition ${pad(index + 1, 4)}`
      }
    })),
    costApplications: stage(costApplications),
    costLedgers: stage(repeatedItems(40, 'cost-ledger', (index, key) => ({
      key, projectKey: costApplications[index].projectKey,
      costApplicationKey: costApplications[index].key,
      ownerKey: ownerItem(index, ledgerOwners).key, tenantKey: 'tenant:participant',
      sourceType: 'cost_apply', costType: costApplications[index].costType,
      amount: Number(costApplications[index].amount), occurDate: costApplications[index].occurDate,
      remark: costApplications[index].description
    }))),
    workReports: stage(workReports),
    acceptances: stage(acceptances),
    inbounds: stage(inbounds),
    outbounds: stage(outbounds),
    deliverySignoffs: stage(deliverySignoffs),
    projectWarranty: stage(projectWarranty),
    stockLedgers: stage(stockLedgers),
    reportDefinitions: stage(REPORT_DEFINITION_CODES.map((code, index) => ({
        key: `report-definition:${code}`, code,
        projectKey: destructiveProjects[index % destructiveProjects.length].key,
        ownerKey: ownerItem(index, reportOwners).key, tenantKey: 'tenant:participant'
      }))),
    attachments: stage(repeatedItems(Math.max(8, attachmentOwners.length), 'attachment',
      (index, key) => {
        const project = destructiveProjects[index % destructiveProjects.length]
        return {
          key, projectKey: project.key,
          ownerKey: projectScopedOwner(index, attachmentOwners, project).key,
          tenantKey: 'tenant:participant',
          fileName: `trial-attachment-${index + 1}.pdf`
        }
      })),
    aiTasks: stage(repeatedItems(80, 'ai-task', (index, key) => ({
      key, projectKey: destructiveProjects[index % destructiveProjects.length].key,
      ownerKey: ownerItem(index, reportOwners).key, tenantKey: 'tenant:participant',
      bizType: 'project', triggerType: `project_summary_${key.replaceAll(':', '_')}`
    }))),
    knowledgeBuilds: stage(knowledgeQueries.map((query, index) => ({
      key: `knowledge-build:${pad(index + 1, 4)}`, projectKey: query.projectKey,
      ownerKey: query.ownerKey, tenantKey: query.tenantKey, query: query.query
    }))),
    knowledgeQueries: stage(knowledgeQueries),
    projectCompletion: stage([])
  }
  const completionFact = (project, name, stageName, minimum, acceptedStatuses) => ({
    name, stage: stageName, projectKey: project.key, minimum,
    keys: (stages[stageName]?.items || [])
      .filter((item) => item.projectKey === project.key).map((item) => item.key),
    evidenceFields: { projectId: 'projectId',
      ...(acceptedStatuses ? { status: 'status' } : {}) },
    ...(acceptedStatuses ? { acceptedStatuses } : {})
  })
  stages.projectCompletion = stage(projects
    .filter((project) => project.finalStatus === 'completed')
    .map((project, index) => {
      const requiredFacts = [
        completionFact(project, 'technicalPreparation', 'technicalPrepares', 1, ['confirmed']),
        completionFact(project, 'processTasks', 'processTasks', 60, ['finished']),
        completionFact(project, 'handovers', 'handovers', 59, ['approved']),
        completionFact(project, 'workReports', 'workReports', 300),
        completionFact(project, 'acceptance', 'acceptances', 30, ['qualified']),
        completionFact(project, 'inbound', 'inbounds', 20, ['confirmed']),
        completionFact(project, 'outbound', 'outbounds', 20, ['confirmed']),
        completionFact(project, 'stockLedgers', 'stockLedgers', 200),
        completionFact(project, 'delivery', 'deliverySignoffs', 20, ['signed']),
        completionFact(project, 'warranty', 'projectWarranty', 1, ['warranty'])
      ]
      const blockers = requiredFacts.filter((fact) => fact.keys.length < fact.minimum)
        .map((fact) => ({ fact: fact.name, required: fact.minimum, available: fact.keys.length,
          reason: `${project.key} requires ${fact.minimum} same-project ${fact.name} facts; ${fact.keys.length} are planned` }))
      return {
        key: `project-completion:${pad(index + 1, 2)}`,
        projectKey: project.key,
        ownerKey: project.ownerKey,
        tenantKey: project.tenantKey,
        expectedStatus: 'completed',
        requiredProjectStatusPath: [
          'opened', 'technical_preparing', 'technical_confirmed', 'pending_dispatch',
          'dispatched', 'producing', 'pending_acceptance', 'pending_inbound',
          'pending_outbound', 'delivered', 'warranty'
        ],
        requiredFacts, blockers, runnable: blockers.length === 0
      }
    }))
  return {
    version: 1,
    runId,
    order: [...STAGE_ORDER],
    counts: {
      tenants: 2,
      roles: stages.roles.items.length,
      roleTypes: Object.keys(ROLE_COUNTS).length,
      roleAssignments: stages.roles.items.length,
      departments: stages.departments.items.length,
      accounts: accounts.length,
      participantAccounts: participants.length,
      controlAccounts: accounts.length - participants.length,
      projects: projects.length,
      projectPools: { ...PROJECT_POOLS },
      contracts: contracts.length,
      technicalPrepares: stages.technicalPrepares.items.length,
      processExecution: stages.processExecution.items.length,
      processTasks: processTasks.length,
      handovers: stages.handovers.items.length,
      planApprovals: stages.planApprovals.items.length,
      bpmTodos: stages.bpmTodos.items.length,
      materialRequisitions: stages.materialRequisitions.items.length,
      costApplications: stages.costApplications.items.length,
      costApprovalSteps: stages.costApplications.items.reduce((total, item) =>
        total + (item.workflow?.steps.length || 0), 0),
      costLedgers: stages.costLedgers.items.length,
      workReports: stages.workReports.items.length,
      acceptances: stages.acceptances.items.length,
      materials: stages.materials.items.length,
      inbounds: stages.inbounds.items.length,
      outbounds: stages.outbounds.items.length,
      stockLedgers: stages.stockLedgers.items.length,
      deliverySignoffs: stages.deliverySignoffs.items.length,
      projectWarranty: stages.projectWarranty.items.length,
      productDocuments: stages.inbounds.items.length + stages.outbounds.items.length,
      reportDefinitions: stages.reportDefinitions.items.length,
      attachments: stages.attachments.items.length,
      aiTasks: stages.aiTasks.items.length,
      bpmDefinitions: stages.bpmDefinitions.items.length,
      departmentHeads: stages.departmentHeads.items.length,
      knowledgeBuilds: stages.knowledgeBuilds.items.length,
      knowledgeQueries: stages.knowledgeQueries.items.length,
      projectCompletions: stages.projectCompletion.items.length
    },
    stages
  }
}

export function renderDryRun(plan) {
  return {
    mode: 'dry-run',
    version: plan.version,
    runId: plan.runId,
    order: [...plan.order],
    counts: structuredClone(plan.counts),
    stages: Object.fromEntries(plan.order.map((name) => [name, {
      count: plan.stages[name].items.length,
      keys: plan.stages[name].items.map((item) => item.key)
    }]))
  }
}

export function selectPlanStages(plan, { fromStage, throughStage } = {}) {
  const start = fromStage === undefined ? 0 : plan.order.indexOf(fromStage)
  const end = throughStage === undefined ? plan.order.length - 1 : plan.order.indexOf(throughStage)
  if (start < 0) throw new Error(`unknown from-stage ${fromStage}`)
  if (end < 0) throw new Error(`unknown through-stage ${throughStage}`)
  if (start > end) throw new Error('invalid stage range: from-stage follows through-stage')
  return { ...plan, order: plan.order.slice(start, end + 1) }
}
