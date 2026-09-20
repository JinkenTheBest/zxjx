#!/usr/bin/env node
import { pathToFileURL } from 'node:url'

import { STAGE_ORDER } from './constants.mjs'

export const PROJECT_FORWARD_STATUSES = Object.freeze([
  'opened', 'technical_preparing', 'technical_confirmed', 'pending_dispatch',
  'dispatched', 'producing', 'pending_acceptance', 'reworking', 'pending_inbound',
  'partial_inbound', 'pending_outbound', 'partial_outbound', 'delivered',
  'warranty', 'completed'
])

function page(path, queryTemplate, matchFields) {
  return { path, method: 'GET', listPath: 'list', idPath: 'id',
    queryTemplate: { pageNo: 1, pageSize: 100, ...queryTemplate },
    paginate: true, totalPath: 'total',
    ...(matchFields ? { matchFields } : {}) }
}

function productDocumentItemEvidence(includeAcceptance) {
  const evidenceFields = {}
  const evidenceMatches = {}
  const numericEvidenceMatches = {}
  for (let responseIndex = 0; responseIndex < 5; responseIndex += 1) {
    const plannedIndex = 4 - responseIndex
    evidenceFields[`item${responseIndex}MaterialId`] = `items.${responseIndex}.materialId`
    evidenceFields[`item${responseIndex}Qty`] = `items.${responseIndex}.qty`
    evidenceMatches[`item${responseIndex}MaterialId`] =
      `\${ref:items.${plannedIndex}.materialKey}`
    numericEvidenceMatches[`item${responseIndex}Qty`] = `item.items.${plannedIndex}.qty`
    if (includeAcceptance) {
      evidenceFields[`item${responseIndex}AcceptanceRecordId`] =
        `items.${responseIndex}.acceptanceRecordId`
      evidenceMatches[`item${responseIndex}AcceptanceRecordId`] =
        `\${ref:items.${plannedIndex}.acceptanceRecordKey}`
    }
  }
  return { evidenceFields, evidenceMatches, numericEvidenceMatches }
}

export function buildRepositoryContractReport({ baseUrl, bootstrapTenantId }) {
  const reportDefinitionLookup = page('/project/report/def/page',
    { reportCode: '${item.code}' }, { reportCode: 'item.code' })
  const attachmentLookup = {
    path: '/project/attachment/list', method: 'GET', idPath: 'id',
    queryTemplate: { objectCode: 'project_base', bizId: '${ref:projectKey}' },
    matchFields: { fileName: 'item.fileName' }
  }
  const stockLedgerLookup = page('/project/stock-ledger/page', {
    materialId: '${ref:materialKey}', projectId: '${ref:projectKey}',
    bizType: '${item.bizType}', bizId: '${ref:sourceDocumentKey}'
  }, {
    materialId: '${ref:materialKey}', projectId: '${ref:projectKey}',
    bizType: 'item.bizType', bizId: '${ref:sourceDocumentKey}'
  })
  const inboundItemEvidence = productDocumentItemEvidence(true)
  const outboundItemEvidence = productDocumentItemEvidence(false)
  const stages = {
    tenants: {
      mode: 'managed',
      lookup: { ...page('/system/tenant/page', { name: '${item.name}' },
        { name: 'item.name' }), auth: 'bootstrap' },
      create: {
        path: '/system/tenant/create', method: 'POST', idPath: 'id', auth: 'bootstrap',
        requiredFields: ['name', 'contactName', 'status', 'packageId', 'expireTime',
          'accountCount', 'username', 'password'],
        bodyTemplate: {
          name: '${item.name}', contactName: 'O13 operator', status: 0,
          packageId: '${secret:TRIAL_TENANT_PACKAGE_ID}',
          expireTime: '${secret:TRIAL_TENANT_EXPIRE_TIME}',
          accountCount: '${item.accountCount}', username: '${item.adminUsername}',
          password: '${secretRef:item.adminCredentialRef}'
        }
      },
      verify: {
        path: '/system/tenant/get', method: 'GET', idPath: 'id', auth: 'bootstrap',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', tenantId: 'id', name: 'name', status: 'status', packageId: 'packageId',
          accountCount: 'accountCount', expireTime: 'expireTime'
        },
        evidenceMatches: { name: 'item.name', accountCount: 'item.accountCount' }
      },
      cleanup: { mode: 'environment' }
    },
    roles: {
      mode: 'managed',
      lookup: { ...page('/system/role/page', { code: '${item.code}' },
        { code: 'item.code', name: 'item.name' }), auth: 'bootstrap' },
      create: {
        path: '/system/role/create', method: 'POST', idPath: 'id', auth: 'bootstrap',
        requiredFields: ['name', 'code', 'sort', 'status'],
        bodyTemplate: {
          name: '${item.name}', code: '${item.code}', sort: 10, status: 0,
          remark: 'O13 ${runId}'
        }
      },
      reconcile: [{
        name: 'assignRoleMenu', path: '/system/permission/assign-role-menu',
        method: 'POST', auth: 'bootstrap',
        resolveSet: {
          target: 'menuIds',
          source: { path: '/system/menu/list-all-simple', method: 'GET', auth: 'bootstrap' },
          idPath: 'id', parentIdPath: 'parentId',
          expectedIdsTemplate: '${item.permissionMenuIds}',
          includeAncestors: true, rejectCompleteSource: true
        },
        bodyTemplate: { roleId: '${result.id}', menuIds: '${operation.menuIds}' }
      }, {
        name: 'verifyRoleMenu', path: '/system/permission/list-role-menus',
        method: 'GET', auth: 'bootstrap', queryTemplate: { roleId: '${result.id}' },
        setEvidenceFields: { menuIds: '' },
        setEvidenceMatches: { menuIds: '${reconcile.assignRoleMenu.resolved.menuIds}' }
      }, {
        name: 'assignRoleDataScope', path: '/system/permission/assign-role-data-scope',
        method: 'POST', auth: 'bootstrap', bodyTemplate: {
          roleId: '${result.id}', dataScope: '${item.dataScope}',
          dataScopeDeptIds: '${item.dataScopeDeptIds}'
        }
      }, {
        name: 'verifyRoleDataScope', path: '/system/role/get', method: 'GET',
        auth: 'bootstrap', queryTemplate: { id: '${result.id}' },
        evidenceFields: { dataScope: 'dataScope' },
        evidenceMatches: { dataScope: 'item.dataScope' },
        setEvidenceFields: { dataScopeDeptIds: 'dataScopeDeptIds' },
        setEvidenceMatches: { dataScopeDeptIds: '${item.dataScopeDeptIds}' }
      }],
      verify: {
        path: '/system/role/get', method: 'GET', idPath: 'id', auth: 'bootstrap',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: { id: 'id', name: 'name', code: 'code', sort: 'sort',
          status: 'status', dataScope: 'dataScope' },
        evidenceMatches: { name: 'item.name', code: 'item.code', dataScope: 'item.dataScope' },
        setEvidenceFields: { dataScopeDeptIds: 'dataScopeDeptIds' },
        setEvidenceMatches: { dataScopeDeptIds: '${item.dataScopeDeptIds}' }
      },
      cleanup: {
        path: '/system/role/delete', method: 'DELETE', auth: 'bootstrap',
        queryTemplate: { id: '${result.id}' }
      }
    },
    bpmDefinitions: {
      mode: 'managed',
      lookup: { path: '/bpm/model/list', method: 'GET', idPath: 'id', auth: 'bootstrap',
        matchFields: { key: 'item.processKey' } },
      create: {
        path: '/bpm/model/create', method: 'POST', idPath: 'id', auth: 'bootstrap',
        requiredFields: ['key', 'name', 'type', 'formType', 'formCustomCreatePath',
          'formCustomViewPath', 'visible', 'startUserIds', 'startDeptIds',
          'managerUserIds', 'bpmnXml'],
        bodyTemplate: {
          key: '${item.processKey}', name: '${item.name}', type: 10, formType: 20,
          formCustomCreatePath: '${item.route}', formCustomViewPath: '${item.route}',
          visible: true, startUserIds: [], startDeptIds: [],
          managerUserIds: ['${secret:TRIAL_ADMIN_USER_ID}', '${ref:managerKey}'],
          allowCancelRunningProcess: true,
          allowWithdrawTask: false, bpmnXml: '${nested:item.bpmnXml}'
        }
      },
      reconcile: [{
        name: 'deploy', path: '/bpm/model/deploy', method: 'POST', auth: 'bootstrap',
        queryTemplate: { id: '${result.id}' }, recoveryObserveAttempts: 10,
        observe: {
          path: '/bpm/process-definition/get', method: 'GET', auth: 'bootstrap',
          queryTemplate: { key: '${item.processKey}' }, allowAbsent: true,
          evidenceFields: { id: 'id', key: 'key', version: 'version' },
          evidenceMatches: { key: 'item.processKey' }
        }
      }],
      verify: {
        path: '/bpm/process-definition/get', method: 'GET', idPath: 'modelId', auth: 'bootstrap',
        queryTemplate: { key: '${item.processKey}' },
        evidenceFields: {
          id: 'modelId', definitionId: 'id', key: 'key', version: 'version'
        },
        evidenceMatches: { key: 'item.processKey' }
      },
      cleanup: { mode: 'environment' }
    },
    departments: {
      mode: 'managed',
      lookup: {
        path: '/system/dept/list', method: 'GET', idPath: 'id', auth: 'bootstrap',
        queryTemplate: { name: '${item.name}' },
        matchFields: { name: 'item.name', parentId: '${refOr:item.parentKey:item.parentId}' }
      },
      create: {
        path: '/system/dept/create', method: 'POST', idPath: 'id', auth: 'bootstrap',
        requiredFields: ['name', 'parentId', 'sort', 'status'],
        bodyTemplate: {
          name: '${item.name}', parentId: '${refOr:item.parentKey:item.parentId}',
          sort: 10, status: 0
        }
      },
      verify: {
        path: '/system/dept/get', method: 'GET', idPath: 'id', auth: 'bootstrap',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', name: 'name', parentId: 'parentId', sort: 'sort', status: 'status'
        },
        evidenceMatches: {
          name: 'item.name', parentId: '${refOr:item.parentKey:item.parentId}'
        }
      },
      cleanup: {
        path: '/system/dept/delete', method: 'DELETE', auth: 'bootstrap',
        queryTemplate: { id: '${result.id}' }
      }
    },
    accounts: {
      mode: 'managed',
      lookup: { ...page('/system/user/page', { username: '${item.username}' },
        { username: 'item.username' }), auth: 'bootstrap' },
      create: {
        path: '/system/user/create', method: 'POST', idPath: 'id', auth: 'bootstrap',
        requiredFields: ['username', 'nickname', 'deptId', 'mobile', 'password'],
        bodyTemplate: {
          username: '${item.username}', nickname: '${item.name}',
          deptId: '${ref:departmentKey}', password: '${secretRef:item.credentialRef}',
          mobile: '${item.mobile}',
          remark: 'O13 ${runId}'
        }
      },
      reconcile: [{
        name: 'assignProfile', path: '/system/user/update', method: 'PUT', auth: 'bootstrap',
        requiredFields: ['id', 'username', 'nickname', 'deptId', 'mobile'],
        bodyTemplate: {
          id: '${result.id}', username: '${item.username}', nickname: '${item.name}',
          deptId: '${ref:departmentKey}', mobile: '${item.mobile}', remark: 'O13 ${runId}'
        },
        recoveryObserveAttempts: 2,
        observe: {
          path: '/system/user/get', method: 'GET', auth: 'bootstrap',
          queryTemplate: { id: '${result.id}' },
          evidenceFields: { id: 'id', mobile: 'mobile' },
          allowNullEvidenceFields: ['mobile']
        }
      }, {
        name: 'assign-role', path: '/system/permission/assign-user-role',
        method: 'POST', auth: 'bootstrap',
        bodyTemplate: { userId: '${result.id}', roleIds: ['${ref:roleKey}'] }
      }],
      verify: {
        ...page('/system/user/page', {
          username: '${item.username}', roleId: '${ref:roleKey}'
        }, { username: 'item.username' }),
        auth: 'bootstrap',
        evidenceFields: {
          id: 'id', userId: 'id', username: 'username', nickname: 'nickname',
          deptId: 'deptId', mobile: 'mobile', status: 'status'
        },
        evidenceContext: { tenantId: '${tenantId}' },
        evidenceMatches: {
          username: 'item.username', nickname: 'item.name', deptId: '${ref:departmentKey}',
          mobile: 'item.mobile'
        }
      },
      cleanup: {
        path: '/system/user/delete', method: 'DELETE', auth: 'bootstrap',
        queryTemplate: { id: '${result.id}' }
      }
    },
    departmentHeads: {
      mode: 'managed', existing: true,
      lookup: {
        path: '/system/dept/list', method: 'GET', idPath: 'id', auth: 'bootstrap',
        queryTemplate: { name: '${ref:departmentKey:verification.name}' },
        matchFields: { id: '${ref:departmentKey}' }
      },
      reconcile: [{
        name: 'assign-leader', path: '/system/dept/update', method: 'PUT', auth: 'bootstrap',
        bodyTemplate: {
          id: '${ref:departmentKey}', name: '${ref:departmentKey:verification.name}',
          parentId: '${ref:departmentKey:verification.parentId}',
          sort: '${ref:departmentKey:verification.sort}',
          status: '${ref:departmentKey:verification.status}', leaderUserId: '${ref:leaderKey}'
        }
      }],
      verify: {
        path: '/system/dept/get', method: 'GET', idPath: 'id', auth: 'bootstrap',
        queryTemplate: { id: '${ref:departmentKey}' },
        evidenceFields: { id: 'id', leaderUserId: 'leaderUserId' },
        evidenceMatches: { id: '${ref:departmentKey}', leaderUserId: '${ref:leaderKey}' }
      },
      cleanup: { mode: 'environment' }
    },
    projects: {
      mode: 'lifecycle',
      lookup: { ...page('/project/base/page', { projectCode: '${item.code}' },
        { projectCode: 'item.code' }), actor: 'owner' },
      create: {
        path: '/project/base/create', method: 'POST', idPath: 'id', actor: 'owner',
        requiredFields: ['projectCode', 'projectName', 'productQty', 'ownerUserId',
          'ownerDeptId', 'status'],
        bodyTemplate: {
          projectCode: '${item.code}', projectName: '${item.name}',
          customerName: 'O13 trial customer', productName: 'O13 trial product',
          productQty: '${item.productQty}', productUnit: 'piece',
          ownerUserId: '${ref:ownerKey}', ownerDeptId: '${ref:ownerDeptKey}',
          status: 'draft', customData: { trialRunId: '${runId}', trialPool: '${item.pool}' },
          remark: 'O13 ${runId}'
        }
      },
      transitions: [{
        name: 'open', path: '/project/base/transition', method: 'POST', actor: 'owner',
        bodyTemplate: {
          id: '${result.id}', targetStatus: 'opened', actionType: 'open',
          actionName: 'O13 open', remark: 'O13 ${runId}'
        },
        observe: { path: '/project/base/get', method: 'GET', actor: 'owner',
          queryTemplate: { id: '${result.id}' } },
        startWhen: { status: 'draft' }, completeWhen: { status: 'opened' }
      }],
      verify: {
        path: '/project/base/get', method: 'GET', idPath: 'id', actor: 'owner',
        queryTemplate: { id: '${result.id}' }, evidenceFields: {
          id: 'id', projectCode: 'projectCode', projectName: 'projectName',
          ownerUserId: 'ownerUserId', ownerDeptId: 'ownerDeptId', status: 'status'
        }, evidenceContext: { tenantId: '${tenantId}' }, evidenceMatches: {
          projectCode: 'item.code', projectName: 'item.name',
          ownerUserId: '${ref:ownerKey}', ownerDeptId: '${ref:ownerDeptKey}',
          status: PROJECT_FORWARD_STATUSES
        }
      },
      cleanup: { mode: 'environment' }
    },
    contracts: {
      mode: 'managed',
      lookup: { ...page('/project/contract/page', { contractNo: '${item.contractNo}' },
        { contractNo: 'item.contractNo' }), actor: 'owner' },
      create: {
        path: '/project/contract/create', method: 'POST', idPath: 'id', actor: 'owner',
        requiredFields: ['contractNo'], bodyTemplate: {
          contractNo: '${item.contractNo}', attachmentUrls: [],
          customData: { trialRunId: '${runId}', projectKey: '${item.projectKey}' },
          remark: 'O13 ${runId}'
        }
      },
      reconcile: [{
        name: 'bindProject', path: '/project/contract/bind', method: 'PUT', actor: 'owner',
        bodyTemplate: { contractId: '${result.id}', projectId: '${ref:projectKey}' }
      }],
      verify: {
        path: '/project/contract/get', method: 'GET', idPath: 'id', actor: 'owner',
        queryTemplate: { id: '${result.id}' }, evidenceFields: {
          id: 'id', contractNo: 'contractNo', status: 'status', remark: 'remark'
        }, setEvidenceFields: { projectIds: 'projectIds' },
        evidenceContext: { tenantId: '${tenantId}', projectId: '${ref:projectKey}' },
        evidenceMatches: { contractNo: 'item.contractNo', status: 'active' },
        setEvidenceMatches: { projectIds: ['${ref:projectKey}'] }
      },
      cleanup: { mode: 'environment' }
    },
    technicalPrepares: {
      mode: 'lifecycle',
      lookup: {
        ...page('/project/technical-prepare/page', {
          prepareNo: '${item.prepareNo}', projectId: '${ref:projectKey}'
        }, { prepareNo: 'item.prepareNo', projectId: '${ref:projectKey}' }),
        actor: 'owner'
      },
      create: {
        path: '/project/technical-prepare/create', method: 'POST', idPath: 'id', actor: 'owner',
        requiredFields: ['prepareNo', 'projectId'],
        bodyTemplate: {
          prepareNo: '${item.prepareNo}', projectId: '${ref:projectKey}',
          processRequirement: '${item.processRequirement}',
          technicalRequirement: '${item.technicalRequirement}',
          safetyRequirement: '${item.safetyRequirement}',
          customData: { trialRunId: '${runId}', projectKey: '${item.projectKey}' },
          remark: 'O13 ${runId}'
        }
      },
      transitions: [{
        name: 'confirm', path: '/project/technical-prepare/confirm', method: 'POST', actor: 'owner',
        queryTemplate: { id: '${result.id}', reason: 'O13 ${runId}' },
        observe: {
          path: '/project/technical-prepare/get', method: 'GET', actor: 'owner',
          queryTemplate: { id: '${result.id}' }
        },
        startWhen: { status: 'pending' }, completeWhen: { status: 'confirmed' }
      }],
      verify: {
        path: '/project/technical-prepare/get', method: 'GET', idPath: 'id', actor: 'owner',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: { id: 'id', prepareNo: 'prepareNo', projectId: 'projectId', status: 'status' },
        evidenceMatches: {
          prepareNo: 'item.prepareNo', projectId: '${ref:projectKey}', status: 'confirmed'
        }
      },
      cleanup: { mode: 'environment' }
    },
    processExecution: {
      mode: 'processChain',
      templateLookup: page('/project/process-template/page', {
        templateCode: '${item.templateNaturalKey}', enabled: true
      }, { templateCode: 'item.templateNaturalKey', enabled: true }),
      templateCreate: {
        path: '/project/process-template/create', method: 'POST', idPath: 'id',
        requiredFields: ['templateCode', 'templateName', 'enabled', 'items'],
        bodyTemplate: {
          templateCode: '${item.templateNaturalKey}', templateName: '${item.templateName}',
          enabled: true, remark: 'O13 ${runId}', items: '${item.templateItems}'
        }
      },
      generate: {
        path: '/project/process-task/generate-from-template', method: 'POST',
        queryTemplate: { projectId: '${ref:projectKey}', templateId: '${template.id}' }
      },
      taskLookup: page('/project/process-task/page', {
        projectId: '${ref:projectKey}', processCode: '${node.processCode}'
      }, { projectId: '${ref:projectKey}', processCode: 'node.processCode' }),
      assign: {
        path: '/project/process-task/assign', method: 'POST', actor: 'owner',
        queryTemplate: {
          id: '${node.taskId}', ownerDeptId: '${node.ownerDeptId}',
          ownerUserId: '${node.ownerUserId}', reason: 'O13 ${runId}'
        }
      },
      taskVerify: {
        path: '/project/process-task/get', method: 'GET', idPath: 'id',
        queryTemplate: { id: '${node.taskId}' }
      },
      start: {
        path: '/project/mobile/process-task/start', method: 'POST', actor: 'nodeOwner',
        queryTemplate: { id: '${node.taskId}' }
      },
      reportLookup: {
        ...page('/project/mobile/work-report/page', {
          processTaskId: '${node.taskId}'
        }, {
          processTaskId: '${node.taskId}', reportUserId: '${node.ownerUserId}',
          requestId: 'report.requestId'
        }),
        actor: 'nodeOwner'
      },
      reportCreate: {
        path: '/project/mobile/work-report/create', method: 'POST', idPath: 'id',
        actor: 'nodeOwner',
        requiredFields: [
          'requestId', 'processTaskId', 'reportDate', 'workHours',
          'progressPercent', 'reportContent'
        ],
        bodyTemplate: {
          requestId: '${report.requestId}', processTaskId: '${node.taskId}',
          reportDate: '${report.item.reportDate}', workHours: '${report.item.workHours}',
          progressPercent: '${report.item.progressPercent}',
          reportContent: '${report.item.reportContent}'
        }
      },
      reportVerify: {
        path: '/project/mobile/work-report/get', method: 'GET', idPath: 'id',
        actor: 'nodeOwner', queryTemplate: { id: '${result.id}' }
      },
      finish: {
        path: '/project/mobile/process-task/finish', method: 'POST', actor: 'nodeOwner',
        bodyTemplate: { id: '${node.taskId}', attachmentUrls: [], remark: 'O13 ${runId}' }
      },
      handoverLookup: {
        ...page('/project/mobile/process-handover/page', {
          projectId: '${ref:projectKey}'
        }, {
          previousTaskId: '${node.taskId}', nextTaskId: '${nextNode.taskId}'
        }),
        selectLatestBy: 'reviewRound',
        actor: 'nextOwner'
      },
      handoverVerify: {
        path: '/project/mobile/process-handover/get', method: 'GET', idPath: 'id',
        actor: 'nextOwner', queryTemplate: { id: '${handover.id}' }
      },
      approve: {
        path: '/project/mobile/process-handover/approve', method: 'POST', actor: 'nextOwner',
        bodyTemplate: { id: '${handover.id}', remark: 'O13 ${runId}' }
      },
      reject: {
        path: '/project/mobile/process-handover/reject', method: 'POST', actor: 'nextOwner',
        bodyTemplate: { id: '${handover.id}', reason: 'O13 isolated ${runId}' }
      },
      cleanup: { mode: 'environment' }
    },
    processTasks: {
      mode: 'derived',
      lookup: {
        ...page('/project/process-task/page', {
          projectId: '${ref:projectKey}', processCode: '${item.processCode}'
        }, { projectId: '${ref:projectKey}', processCode: 'item.processCode' }),
        auth: 'bootstrap'
      },
      verify: { path: '/project/process-task/get', method: 'GET', idPath: 'id',
        auth: 'bootstrap',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: { id: 'id', projectId: 'projectId', processCode: 'processCode',
          ownerUserId: 'ownerUserId', sortNo: 'sortNo', status: 'status' },
        evidenceMatches: { projectId: '${ref:projectKey}', processCode: 'item.processCode',
          ownerUserId: '${ref:ownerKey}', sortNo: 'item.sortNo' } }
    },
    handovers: {
      mode: 'derived',
      lookup: {
        ...page('/project/process-handover/page', { projectId: '${ref:projectKey}' }, {
          previousTaskId: '${ref:previousTaskKey}', nextTaskId: '${ref:nextTaskKey}'
        }),
        actor: 'observer'
      },
      verify: { path: '/project/process-handover/get', method: 'GET', idPath: 'id',
        actor: 'observer',
        queryTemplate: { id: '${result.id}' }, evidenceFields: {
          id: 'id', projectId: 'projectId', previousTaskId: 'previousTaskId',
          nextTaskId: 'nextTaskId', reviewerUserId: 'reviewerUserId', status: 'status'
        } }
    },
    planApprovals: {
      mode: 'lifecycle',
      lookup: {
        ...page('/project/plan-approval/page', {
          planNo: '${item.planNo}', projectId: '${ref:projectKey}'
        }, { planNo: 'item.planNo', projectId: '${ref:projectKey}' }),
        actor: 'submitter', paginate: true, totalPath: 'total'
      },
      create: {
        path: '/project/plan-approval/create', method: 'POST', idPath: 'id',
        actor: 'submitter',
        requiredFields: ['planNo', 'projectId', 'planType', 'content', 'customData', 'remark'],
        bodyTemplate: {
          planNo: '${item.planNo}', projectId: '${ref:projectKey}',
          planType: '${item.planType}', content: '${item.content}',
          customData: '${item.customData}', remark: '${item.remark}'
        }
      },
      transitions: [{
        name: 'submit', path: '/project/plan-approval/submit', method: 'POST',
        actor: 'submitter',
        requiredFields: ['id', 'startUserSelectAssignees'],
        bodyTemplate: { id: '${result.id}', startUserSelectAssignees: {} },
        observe: {
          path: '/project/plan-approval/get', method: 'GET', actor: 'submitter',
          queryTemplate: { id: '${result.id}' }
        },
        startWhen: { status: 'draft' }, completeWhen: { status: 'processing' }
      }],
      verify: {
        path: '/project/plan-approval/get', method: 'GET', idPath: 'id',
        actor: 'submitter', queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', planNo: 'planNo', projectId: 'projectId', status: 'status',
          processInstanceId: 'processInstanceId', applicantUserId: 'applicantUserId',
          applicantDeptId: 'applicantDeptId'
        },
        evidenceContext: { tenantId: '${tenantId}' },
        evidenceMatches: {
          planNo: 'item.planNo', projectId: '${ref:projectKey}',
          status: 'item.expectedStatus', applicantUserId: '${ref:submitterKey}',
          applicantDeptId: '${ref:submitterKey:verification.deptId}'
        }
      },
      cleanup: { mode: 'environment' }
    },
    bpmTodos: {
      mode: 'derived',
      lookup: {
        path: '/bpm/task/list-by-process-instance-id', method: 'GET', idPath: 'id',
        auth: 'bootstrap',
        queryTemplate: {
          processInstanceId: '${ref:planApprovalKey:verification.processInstanceId}'
        },
        matchFields: {
          processInstanceId: '${ref:planApprovalKey:verification.processInstanceId}',
          status: 'item.expectedStatus', endTime: 'item.expectedEndTime',
          taskDefinitionKey: 'item.expectedTaskDefinitionKey'
        }
      },
      verify: {
        path: '/bpm/task/list-by-process-instance-id', method: 'GET', idPath: 'id',
        auth: 'bootstrap',
        queryTemplate: {
          processInstanceId: '${ref:planApprovalKey:verification.processInstanceId}'
        },
        matchFields: {
          processInstanceId: '${ref:planApprovalKey:verification.processInstanceId}',
          status: 'item.expectedStatus', endTime: 'item.expectedEndTime',
          taskDefinitionKey: 'item.expectedTaskDefinitionKey'
        },
        evidenceFields: {
          id: 'id', taskId: 'id', processInstanceId: 'processInstanceId',
          taskDefinitionKey: 'taskDefinitionKey', assigneeUserId: 'assigneeUser.id',
          status: 'status', endTime: 'endTime'
        },
        allowNullEvidenceFields: ['endTime'],
        evidenceContext: {
          tenantId: '${tenantId}', projectId: '${ref:projectKey}',
          planApprovalId: '${ref:planApprovalKey}',
          startUserId: '${ref:planApprovalKey:verification.applicantUserId}'
        },
        evidenceMatches: {
          processInstanceId: '${ref:planApprovalKey:verification.processInstanceId}',
          status: 'item.expectedStatus',
          endTime: 'item.expectedEndTime',
          taskDefinitionKey: 'item.expectedTaskDefinitionKey'
        }
      }
    },
    materials: {
      mode: 'managed',
      lookup: {
        ...page('/project/material/page', { materialCode: '${item.materialCode}' },
          { materialCode: 'item.materialCode' }),
        auth: 'bootstrap'
      },
      create: {
        path: '/project/material/create', method: 'POST', idPath: 'id', auth: 'bootstrap',
        requiredFields: ['materialCode', 'materialName', 'unit', 'status'],
        bodyTemplate: {
          materialCode: '${item.materialCode}', materialName: '${item.materialName}',
          specModel: '${item.specModel}', unit: '${item.unit}',
          safeStock: '${item.safeStock}', maxStock: '${item.maxStock}',
          currentStock: '${item.currentStock}', availableStock: '${item.availableStock}',
          referencePrice: '${item.referencePrice}', warningLevel: '${item.warningLevel}',
          status: '${item.status}'
        }
      },
      verify: {
        path: '/project/material/get', method: 'GET', idPath: 'id', auth: 'bootstrap',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', materialCode: 'materialCode', materialName: 'materialName',
          specModel: 'specModel', unit: 'unit', safeStock: 'safeStock',
          maxStock: 'maxStock', currentStock: 'currentStock',
          availableStock: 'availableStock', referencePrice: 'referencePrice',
          warningLevel: 'warningLevel', status: 'status'
        },
        evidenceMatches: {
          materialCode: 'item.materialCode', materialName: 'item.materialName',
          unit: 'item.unit', status: 'item.status'
        },
        numericEvidenceMatches: {
          safeStock: 'item.safeStock', maxStock: 'item.maxStock',
          currentStock: 'item.currentStock', availableStock: 'item.availableStock',
          referencePrice: 'item.referencePrice'
        }
      },
      cleanup: { mode: 'environment' }
    },
    materialRequisitions: {
      mode: 'managed',
      lookup: page('/project/material-requisition/page', {
        requisitionNo: '${item.requisitionNo}', projectId: '${ref:projectKey}',
        applicantUserId: '${ref:ownerKey}', approvalStatus: 'draft'
      }, {
        requisitionNo: 'item.requisitionNo', projectId: '${ref:projectKey}',
        applicantUserId: '${ref:ownerKey}', approvalStatus: 'draft'
      }),
      create: {
        path: '/project/material-requisition/create', method: 'POST', idPath: 'id',
        auth: 'bootstrap',
        requiredFields: [
          'requisitionNo', 'projectId', 'applicantUserId', 'applicantDeptId', 'items'
        ],
        bodyTemplate: {
          requisitionNo: '${item.requisitionNo}', projectId: '${ref:projectKey}',
          applicantUserId: '${ref:ownerKey}', applicantDeptId: '${ref:applicantDeptKey}',
          reason: '${item.reason}',
          items: [{ materialId: '${ref:materialKey}', qty: '${item.qty}',
            unitPrice: '${item.unitPrice}', remark: '${item.reason}' }]
        }
      },
      verify: {
        path: '/project/material-requisition/get', method: 'GET', idPath: 'id',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', requisitionNo: 'requisitionNo', projectId: 'projectId',
          applicantUserId: 'applicantUserId', applicantDeptId: 'applicantDeptId',
          reason: 'reason', approvalStatus: 'approvalStatus',
          itemMaterialId: 'items.0.materialId', itemQty: 'items.0.qty',
          itemUnitPrice: 'items.0.unitPrice'
        },
        evidenceMatches: {
          requisitionNo: 'item.requisitionNo', projectId: '${ref:projectKey}',
          applicantUserId: '${ref:ownerKey}', applicantDeptId: '${ref:applicantDeptKey}',
          reason: 'item.reason', approvalStatus: 'draft',
          itemMaterialId: '${ref:materialKey}'
        },
        numericEvidenceMatches: { itemQty: 'item.qty', itemUnitPrice: 'item.unitPrice' }
      },
      cleanup: {
        path: '/project/material-requisition/delete', method: 'DELETE',
        auth: 'bootstrap',
        queryTemplate: { id: '${result.id}' }
      }
    },
    costApplications: {
      mode: 'workflow',
      lookup: page('/project/cost-apply/page', {
        applyNo: '${item.applyNo}', projectId: '${ref:projectKey}',
        applicantUserId: '${ref:ownerKey}'
      }, {
        applyNo: 'item.applyNo', projectId: '${ref:projectKey}',
        applicantUserId: '${ref:ownerKey}'
      }),
      create: {
        path: '/project/cost-apply/create', method: 'POST', idPath: 'id',
        auth: 'bootstrap',
        requiredFields: [
          'applyNo', 'projectId', 'applicantUserId', 'applicantDeptId',
          'costType', 'amount', 'occurDate'
        ],
        bodyTemplate: {
          applyNo: '${item.applyNo}', projectId: '${ref:projectKey}',
          applicantUserId: '${ref:ownerKey}', applicantDeptId: '${ref:applicantDeptKey}',
          costType: '${item.costType}', amount: '${item.amount}',
          occurDate: '${item.occurDate}', description: '${item.description}'
        }
      },
      verify: {
        path: '/project/cost-apply/get', method: 'GET', idPath: 'id',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', applyNo: 'applyNo', projectId: 'projectId',
          applicantUserId: 'applicantUserId', applicantDeptId: 'applicantDeptId',
          costType: 'costType', amount: 'amount', occurDate: 'occurDate',
          description: 'description', approvalStatus: 'approvalStatus',
          processInstanceId: 'processInstanceId'
        },
        allowNullEvidenceFields: ['processInstanceId'],
        evidenceContext: {
          tenantId: '${tenantId}', ownerUserId: '${ref:ownerKey}'
        },
        evidenceMatches: {
          applyNo: 'item.applyNo', projectId: '${ref:projectKey}',
          applicantUserId: '${ref:ownerKey}', applicantDeptId: '${ref:applicantDeptKey}',
          costType: 'item.costType',
          description: 'item.description', approvalStatus: 'item.expectedStatus'
        },
        numericEvidenceMatches: { amount: 'item.amount' },
        dateEvidenceMatches: { occurDate: 'item.occurDate' }
      },
      workflow: {
        processInstancePath: 'processInstanceId', maxObserveAttempts: 10,
        maxActionAttempts: 2, completeWhen: { approvalStatus: 'confirmed' },
        submit: {
          name: 'submit', path: '/project/cost-apply/submit', method: 'POST', actor: 'owner',
          bodyTemplate: { id: '${result.id}', startUserSelectAssignees: {} },
          observe: { path: '/project/cost-apply/get', method: 'GET', actor: 'owner',
            queryTemplate: { id: '${result.id}' } },
          startWhen: { approvalStatus: 'draft' },
          completeWhen: { approvalStatus: 'processing' }
        },
        taskLookup: {
          path: '/bpm/task/list-by-process-instance-id', method: 'GET', idPath: 'id',
          auth: 'bootstrap',
          queryTemplate: { processInstanceId: '${workflow.processInstanceId}' },
          matchFields: {
            processInstanceId: '${workflow.processInstanceId}', status: 1, endTime: null,
            taskDefinitionKey: '${workflow.step.taskDefinitionKey}'
          }
        },
        steps: [
          { name: 'departmentApproval', taskDefinitionKey: 'cost_dept_manager' },
          { name: 'productionApproval', taskDefinitionKey: 'cost_prod_admin' },
          { name: 'financeApproval', taskDefinitionKey: 'cost_finance' }
        ].map(({ name, taskDefinitionKey }) => ({ name, taskDefinitionKey,
          action: {
            path: '/project/approval/task/approve', method: 'PUT', actor: 'taskAssignee',
            bodyTemplate: { id: '${workflow.taskId}', reason: `O13 ${name}`,
              variables: {}, nextAssignees: {} }
          } }))
      },
      cleanup: { mode: 'environment' }
    },
    costLedgers: {
      mode: 'derived', observeAttempts: 10,
      lookup: page('/project/cost-ledger/page', {
        projectId: '${ref:projectKey}', sourceType: '${item.sourceType}',
        sourceId: '${ref:costApplicationKey}', costType: '${item.costType}'
      }, {
        projectId: '${ref:projectKey}', sourceType: 'item.sourceType',
        sourceId: '${ref:costApplicationKey}', costType: 'item.costType'
      }),
      verify: {
        ...page('/project/cost-ledger/page', {
          projectId: '${ref:projectKey}', sourceType: '${item.sourceType}',
          sourceId: '${ref:costApplicationKey}', costType: '${item.costType}'
        }, {
          projectId: '${ref:projectKey}', sourceType: 'item.sourceType',
          sourceId: '${ref:costApplicationKey}', costType: 'item.costType'
        }),
        evidenceFields: {
          id: 'id', projectId: 'projectId', sourceType: 'sourceType', sourceId: 'sourceId',
          costType: 'costType', amount: 'amount', occurDate: 'occurDate', remark: 'remark'
        },
        evidenceContext: {
          tenantId: '${tenantId}', ownerUserId: '${ref:ownerKey}'
        },
        evidenceMatches: {
          projectId: '${ref:projectKey}', sourceType: 'item.sourceType',
          sourceId: '${ref:costApplicationKey}', costType: 'item.costType',
          remark: 'item.remark'
        },
        numericEvidenceMatches: { amount: 'item.amount' },
        dateEvidenceMatches: { occurDate: 'item.occurDate' }
      },
      cleanup: { mode: 'environment' }
    },
    workReports: {
      mode: 'managed',
      lookup: page('/project/mobile/work-report/page', {
        processTaskId: '${ref:processTaskKey}',
        reportDateBegin: '${item.reportDate}', reportDateEnd: '${item.reportDate}'
      }, {
        processTaskId: '${ref:processTaskKey}', reportUserId: '${ref:ownerKey}',
        requestId: 'item.requestId',
        reportDate: 'item.reportDate', reportContent: 'item.reportContent'
      }),
      create: {
        path: '/project/mobile/work-report/create', method: 'POST', idPath: 'id',
        requiredFields: [
          'requestId', 'processTaskId', 'reportDate', 'workHours',
          'progressPercent', 'reportContent'
        ],
        bodyTemplate: {
          requestId: '${item.requestId}', processTaskId: '${ref:processTaskKey}',
          reportDate: '${item.reportDate}',
          workHours: '${item.workHours}', progressPercent: '${item.progressPercent}',
          reportContent: '${item.reportContent}'
        }
      },
      verify: {
        path: '/project/mobile/work-report/get', method: 'GET', idPath: 'id',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', requestId: 'requestId', projectId: 'projectId', processTaskId: 'processTaskId',
          reportUserId: 'reportUserId', reportDeptId: 'reportDeptId',
          reportDate: 'reportDate', workHours: 'workHours',
          progressPercent: 'progressPercent', reportContent: 'reportContent', status: 'status'
        },
        evidenceMatches: {
          requestId: 'item.requestId', projectId: '${ref:projectKey}',
          processTaskId: '${ref:processTaskKey}',
          reportUserId: '${ref:ownerKey}',
          workHours: 'item.workHours', progressPercent: 'item.progressPercent',
          reportContent: 'item.reportContent'
        },
        dateEvidenceMatches: { reportDate: 'item.reportDate' }
      },
      cleanup: { mode: 'environment' }
    },
    acceptances: {
      mode: 'managed',
      lookup: page('/project/acceptance-record/page', {
        acceptanceNo: '${item.acceptanceNo}', projectId: '${ref:projectKey}'
      }, { acceptanceNo: 'item.acceptanceNo', projectId: '${ref:projectKey}' }),
      create: {
        path: '/project/acceptance-record/create', method: 'POST', idPath: 'id',
        requiredFields: [
          'acceptanceNo', 'projectId', 'batchQty', 'acceptanceType',
          'qualifiedQty', 'unqualifiedQty'
        ],
        bodyTemplate: {
          acceptanceNo: '${item.acceptanceNo}', projectId: '${ref:projectKey}',
          batchQty: '${item.batchQty}', acceptanceType: '${item.acceptanceType}',
          acceptanceDate: '${item.acceptanceDate}', qualifiedQty: '${item.qualifiedQty}',
          unqualifiedQty: '${item.unqualifiedQty}', remark: 'O13 ${runId}'
        }
      },
      verify: {
        path: '/project/acceptance-record/get', method: 'GET', idPath: 'id',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', acceptanceNo: 'acceptanceNo', projectId: 'projectId',
          processTaskId: 'processTaskId', batchQty: 'batchQty',
          acceptanceType: 'acceptanceType', status: 'status', result: 'result',
          acceptanceDate: 'acceptanceDate', inspectorUserId: 'inspectorUserId',
          qualifiedQty: 'qualifiedQty', unqualifiedQty: 'unqualifiedQty'
        },
        evidenceMatches: {
          acceptanceNo: 'item.acceptanceNo', projectId: '${ref:projectKey}',
          processTaskId: '${ref:processTaskKey}',
          acceptanceType: 'item.acceptanceType',
          inspectorUserId: '${ref:ownerKey}'
        },
        numericEvidenceMatches: {
          batchQty: 'item.batchQty', qualifiedQty: 'item.qualifiedQty',
          unqualifiedQty: 'item.unqualifiedQty'
        },
        dateEvidenceMatches: { acceptanceDate: 'item.acceptanceDate' }
      },
      cleanup: { mode: 'environment' }
    },
    inbounds: {
      mode: 'lifecycle',
      lookup: page('/project/product-inbound/page', {
        inboundNo: '${item.inboundNo}', projectId: '${ref:projectKey}'
      }, { inboundNo: 'item.inboundNo', projectId: '${ref:projectKey}' }),
      create: {
        path: '/project/product-inbound/create', method: 'POST', idPath: 'id',
        requiredFields: ['inboundNo', 'projectId', 'inboundDate', 'items'],
        bodyTemplate: {
          inboundNo: '${item.inboundNo}', projectId: '${ref:projectKey}',
          deliveryUnit: '${item.deliveryUnit}', inboundDate: '${item.inboundDate}',
          warehouseCode: '${item.warehouseCode}', warehouseName: '${item.warehouseName}',
          remark: '${item.remark}',
          items: Array.from({ length: 5 }, (_, index) => ({
            acceptanceRecordId: `\${ref:items.${index}.acceptanceRecordKey}`,
            materialId: `\${ref:items.${index}.materialKey}`,
            productName: `\${item.items.${index}.productName}`,
            specModel: `\${item.items.${index}.specModel}`,
            unit: `\${item.items.${index}.unit}`,
            qty: `\${item.items.${index}.qty}`,
            unitPrice: `\${item.items.${index}.unitPrice}`,
            remark: `\${item.items.${index}.remark}`
          }))
        }
      },
      transitions: [{
        name: 'confirm', path: '/project/product-inbound/confirm', method: 'POST',
        queryTemplate: { id: '${result.id}' },
        observe: { path: '/project/product-inbound/get', method: 'GET',
          queryTemplate: { id: '${result.id}' } },
        startWhen: { status: 'draft' }, completeWhen: { status: 'confirmed' }
      }],
      verify: {
        path: '/project/product-inbound/get', method: 'GET', idPath: 'id',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', inboundNo: 'inboundNo', projectId: 'projectId',
          inboundDate: 'inboundDate', status: 'status',
          ...inboundItemEvidence.evidenceFields
        },
        evidenceContext: {
          tenantId: '${tenantId}', ownerUserId: '${ref:ownerKey}'
        },
        evidenceMatches: {
          inboundNo: 'item.inboundNo', projectId: '${ref:projectKey}',
          status: 'item.expectedStatus',
          ...inboundItemEvidence.evidenceMatches
        },
        numericEvidenceMatches: inboundItemEvidence.numericEvidenceMatches,
        dateEvidenceMatches: { inboundDate: 'item.inboundDate' }
      },
      cleanup: { mode: 'environment' }
    },
    outbounds: {
      mode: 'lifecycle',
      lookup: page('/project/product-outbound/page', {
        outboundNo: '${item.outboundNo}', projectId: '${ref:projectKey}'
      }, { outboundNo: 'item.outboundNo', projectId: '${ref:projectKey}' }),
      create: {
        path: '/project/product-outbound/create', method: 'POST', idPath: 'id',
        requiredFields: ['outboundNo', 'projectId', 'outboundDate', 'items'],
        bodyTemplate: {
          outboundNo: '${item.outboundNo}', projectId: '${ref:projectKey}',
          customerName: '${item.customerName}', outboundDate: '${item.outboundDate}',
          warehouseCode: '${item.warehouseCode}', warehouseName: '${item.warehouseName}',
          remark: '${item.remark}',
          items: Array.from({ length: 5 }, (_, index) => ({
            materialId: `\${ref:items.${index}.materialKey}`,
            productName: `\${item.items.${index}.productName}`,
            specModel: `\${item.items.${index}.specModel}`,
            unit: `\${item.items.${index}.unit}`,
            qty: `\${item.items.${index}.qty}`,
            unitPrice: `\${item.items.${index}.unitPrice}`,
            remark: `\${item.items.${index}.remark}`
          }))
        }
      },
      transitions: [{
        name: 'confirm', path: '/project/product-outbound/confirm', method: 'POST',
        queryTemplate: { id: '${result.id}' },
        observe: { path: '/project/product-outbound/get', method: 'GET',
          queryTemplate: { id: '${result.id}' } },
        startWhen: { status: 'draft' }, completeWhen: { status: 'confirmed' }
      }],
      verify: {
        path: '/project/product-outbound/get', method: 'GET', idPath: 'id',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', outboundNo: 'outboundNo', projectId: 'projectId',
          outboundDate: 'outboundDate', status: 'status',
          ...outboundItemEvidence.evidenceFields
        },
        evidenceContext: {
          tenantId: '${tenantId}', ownerUserId: '${ref:ownerKey}'
        },
        evidenceMatches: {
          outboundNo: 'item.outboundNo', projectId: '${ref:projectKey}',
          status: 'item.expectedStatus',
          ...outboundItemEvidence.evidenceMatches
        },
        numericEvidenceMatches: outboundItemEvidence.numericEvidenceMatches,
        dateEvidenceMatches: { outboundDate: 'item.outboundDate' }
      },
      cleanup: { mode: 'environment' }
    },
    deliverySignoffs: {
      mode: 'managed',
      lookup: {
        ...page('/project/delivery-signoff/page', {
          signoffNo: '${item.signoffNo}', projectId: '${ref:projectKey}',
          outboundId: '${ref:outboundKey}', status: 'signed'
        }, { signoffNo: 'item.signoffNo', projectId: '${ref:projectKey}',
          outboundId: '${ref:outboundKey}', status: 'signed' }),
        actor: 'owner'
      },
      create: {
        path: '/project/delivery-signoff/create', method: 'POST', idPath: 'id',
        actor: 'owner',
        requiredFields: ['signoffNo', 'projectId', 'outboundId', 'signoffDate'],
        bodyTemplate: {
          signoffNo: '${item.signoffNo}', projectId: '${ref:projectKey}',
          outboundId: '${ref:outboundKey}', signoffDate: '${item.signoffDate}',
          customerName: 'O13 customer', signoffUser: 'O13 receiver',
          remark: 'O13 ${runId}'
        }
      },
      verify: {
        path: '/project/delivery-signoff/get', method: 'GET', idPath: 'id', actor: 'owner',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: { id: 'id', signoffNo: 'signoffNo', projectId: 'projectId',
          outboundId: 'outboundId', signoffDate: 'signoffDate', status: 'status' },
        evidenceMatches: { signoffNo: 'item.signoffNo', projectId: '${ref:projectKey}',
          outboundId: '${ref:outboundKey}', status: 'signed' },
        dateEvidenceMatches: { signoffDate: 'item.signoffDate' }
      },
      cleanup: { mode: 'environment' }
    },
    projectWarranty: {
      mode: 'reference',
      lookup: {
        ...page('/project/base/page', {
          projectCode: '${ref:projectKey:verification.projectCode}', status: 'warranty'
        }, { projectCode: '${ref:projectKey:verification.projectCode}', status: 'warranty' }),
        actor: 'owner'
      },
      verify: {
        path: '/project/base/get', method: 'GET', idPath: 'id', actor: 'owner',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: { id: 'id', projectId: 'id', status: 'status' },
        evidenceMatches: { projectId: '${ref:projectKey}', status: 'warranty' }
      }
    },
    stockLedgers: {
      mode: 'derived', lookup: stockLedgerLookup,
      verify: {
        ...stockLedgerLookup,
        evidenceFields: {
          id: 'id', materialId: 'materialId', projectId: 'projectId',
          bizType: 'bizType', bizId: 'bizId', sourceDocumentId: 'bizId',
          changeQty: 'changeQty'
        },
        evidenceContext: {
          tenantId: '${tenantId}', ownerUserId: '${ref:ownerKey}'
        },
        evidenceMatches: {
          materialId: '${ref:materialKey}', projectId: '${ref:projectKey}',
          bizType: 'item.bizType', bizId: '${ref:sourceDocumentKey}',
          sourceDocumentId: '${ref:sourceDocumentKey}'
        },
        numericEvidenceMatches: { changeQty: 'item.changeQty' }
      }
    },
    reportDefinitions: {
      mode: 'reference', lookup: reportDefinitionLookup,
      verify: { ...reportDefinitionLookup,
        evidenceFields: { id: 'id', reportCode: 'reportCode', ownerType: 'ownerType',
          defaultFlag: 'defaultFlag' }, evidenceMatches: { reportCode: 'item.code' } }
    },
    attachments: {
      mode: 'composite', lookup: attachmentLookup,
      steps: [
        { name: 'upload', path: '/infra/file/upload', method: 'POST',
          evidenceFields: { fileUrl: '$' },
          observe: { ...page('/infra/file/page', { path: 'trial-run/${runId}' },
            { name: 'item.fileName', type: 'application/pdf' }),
          auth: 'bootstrap', evidenceFields: { fileUrl: 'url' }, allowAbsent: true },
          recoveryObserveAttempts: 2,
          multipartTemplate: {
            fields: { directory: 'trial-run/${runId}' },
            files: { file: { path: '${secret:TRIAL_ATTACHMENT_TEMPLATE}',
              name: '${item.fileName}', type: 'application/pdf' } }
          } },
        { name: 'attach', path: '/project/attachment/create', method: 'POST', idPath: 'id',
          evidenceFields: { id: '$' },
          observe: { ...attachmentLookup, evidenceFields: { id: 'id' }, allowAbsent: true },
          recoveryObserveAttempts: 2,
          bodyTemplate: { objectCode: 'project_base', bizId: '${ref:projectKey}',
            fileName: '${item.fileName}', fileUrl: '${steps.upload.fileUrl}',
            fileType: 'application/pdf', fileSize: '${secret:TRIAL_ATTACHMENT_TEMPLATE_BYTES}',
            remark: 'O13 ${runId}' } }
      ],
      resultStep: 'attach', resultIdPath: 'id',
      verify: { ...attachmentLookup, evidenceFields: { id: 'id', projectId: 'bizId',
        ownerUserId: 'uploadUserId', fileName: 'fileName', fileUrl: 'fileUrl',
        minimumBytes: 'fileSize' }, evidenceMatches: { fileName: 'item.fileName' } },
      cleanup: [{ path: '/project/attachment/delete', method: 'DELETE',
        queryTemplate: { id: '${result.id}', reason: 'O13 cleanup ${runId}' } }]
    },
    aiTasks: {
      mode: 'managed',
      lookup: page('/project/ai/task/page', {
        bizType: '${item.bizType}', bizId: '${ref:projectKey}',
        triggerType: '${item.triggerType}'
      }, { bizType: 'item.bizType', triggerType: 'item.triggerType' }),
      create: {
        path: '/project/ai/task/create', method: 'POST', idPath: 'id',
        requiredFields: ['bizType', 'bizId', 'triggerType'],
        bodyTemplate: {
          bizType: '${item.bizType}', bizId: '${ref:projectKey}',
          triggerType: '${item.triggerType}'
        }
      },
      verify: {
        path: '/project/ai/task/get', method: 'GET', idPath: 'id',
        queryTemplate: { id: '${result.id}' },
        evidenceFields: {
          id: 'id', taskNo: 'taskNo', bizType: 'bizType', sourceBizId: 'bizId',
          triggerType: 'triggerType', status: 'status'
        },
        evidenceContext: {
          tenantId: '${tenantId}', projectId: '${ref:projectKey}',
          ownerUserId: '${ref:ownerKey}'
        },
        evidenceMatches: { bizType: 'item.bizType', triggerType: 'item.triggerType' }
      },
      cleanup: { mode: 'environment' }
    },
    knowledgeBuilds: {
      mode: 'composite',
      lookup: {
        path: '/project/ai/knowledge/retrieve', method: 'POST', idPath: 'id',
        bodyTemplate: { query: '${item.query}', projectIds: ['${ref:projectKey}'], limit: 1 },
        matchFields: { projectId: '${ref:projectKey}' }
      },
      steps: [{
        name: 'rebuild', path: '/project/ai/knowledge/rebuild', method: 'POST',
        queryTemplate: { projectId: '${ref:projectKey}' },
        evidenceFields: { failed: 'failed', sourceFailed: 'sourceFailed', failures: 'failures' },
        evidenceMatches: { failed: 0, sourceFailed: 0, failures: [] },
        recovery: { mode: 'failClosed' }
      }, {
        name: 'retrieve', path: '/project/ai/knowledge/retrieve', method: 'POST',
        bodyTemplate: { query: '${item.query}', projectIds: ['${ref:projectKey}'], limit: 1 },
        evidenceFields: { id: '0.id', projectId: '0.projectId' },
        evidenceMatches: { projectId: '${ref:projectKey}' },
        recovery: { mode: 'failClosed' }
      }],
      resultStep: 'retrieve', resultIdPath: 'id',
      verify: {
        path: '/project/ai/knowledge/retrieve', method: 'POST', idPath: 'id',
        bodyTemplate: { query: '${item.query}', projectIds: ['${ref:projectKey}'], limit: 1 },
        evidenceFields: { id: 'id', projectId: 'projectId' },
        evidenceMatches: { projectId: '${ref:projectKey}' }
      },
      cleanup: { mode: 'environment' }
    },
    knowledgeQueries: {
      mode: 'probe',
      lookup: {
        path: '/project/ai/knowledge/retrieve', method: 'POST', idPath: 'id',
        bodyTemplate: {
          query: '${item.query}', projectIds: ['${ref:projectKey}'], limit: 1
        }
      },
      probes: [
        {
          name: 'allowed', path: '/project/ai/knowledge/retrieve', method: 'POST',
          returnEnvelope: true,
          bodyTemplate: {
            query: '${item.query}', projectIds: ['${ref:projectKey}'], limit: 1
          },
          evidenceFields: {
            code: 'code', evidenceId: 'data.0.id', projectId: 'data.0.projectId',
            similarity: 'data.0.similarity'
          }
        },
        {
          name: 'forbidden', path: '/project/ai/knowledge/retrieve', method: 'POST',
          returnEnvelope: true, acceptBusinessCodes: [1050100000],
          bodyTemplate: {
            query: '${item.query}',
            projectIds: ['${ref:projectKey}', '${ref:forbiddenProjectKey}'], limit: 1
          },
          evidenceFields: { code: 'code', message: 'msg' }
        }
      ],
      verify: {
        path: '/project/ai/knowledge/retrieve', method: 'POST', idPath: 'id',
        bodyTemplate: {
          query: '${item.query}', projectIds: ['${ref:projectKey}'], limit: 1
        },
        evidenceFields: {
          id: 'id', projectId: 'projectId', content: 'content', similarity: 'similarity'
        },
        evidenceContext: {
          tenantId: '${tenantId}', ownerUserId: '${ref:ownerKey}',
          allowedProjectId: '${ref:projectKey}',
          forbiddenProjectId: '${ref:forbiddenProjectKey}',
          expectation: '${item.expectation}', query: '${item.query}'
        },
        evidenceMatches: { projectId: '${ref:projectKey}' }
      }
    },
    projectCompletion: {
      mode: 'lifecycle', existing: true,
      lookup: {
        ...page('/project/base/page', {
          projectCode: '${ref:projectKey:verification.projectCode}'
        }, { projectCode: '${ref:projectKey:verification.projectCode}' }),
        actor: 'owner'
      },
      transitions: [{
        name: 'complete', path: '/project/base/transition', method: 'POST', actor: 'owner',
        bodyTemplate: {
          id: '${result.id}', targetStatus: 'completed', actionType: 'complete',
          actionName: 'O13 complete', remark: 'O13 ${runId}'
        },
        observe: { path: '/project/base/get', method: 'GET', actor: 'owner',
          queryTemplate: { id: '${result.id}' } },
        startWhen: { status: 'warranty' }, completeWhen: { status: 'completed' }
      }],
      verify: {
        path: '/project/base/get', method: 'GET', idPath: 'id', actor: 'owner',
        queryTemplate: { id: '${result.id}' }, evidenceFields: {
          id: 'id', projectId: 'id', ownerUserId: 'ownerUserId',
          ownerDeptId: 'ownerDeptId', status: 'status'
        }, evidenceMatches: {
          projectId: '${ref:projectKey}',
          ownerUserId: '${ref:ownerKey}',
          ownerDeptId: '${ref:projectKey:verification.ownerDeptId}',
          status: 'item.expectedStatus'
        }
      },
      cleanup: { mode: 'environment' }
    }
  }
  const blockers = []
  const mapped = new Set(Object.keys(stages))
  for (const stage of STAGE_ORDER.filter((name) => !mapped.has(name))) {
    blockers.push({ stage,
      reason: `No repository-proven lookup/create/verify/cleanup mapping is emitted for required stage ${stage}.` })
  }
  return {
    version: 1,
    runnable: blockers.length === 0,
    contract: {
      version: 1, baseUrl, bootstrapTenantId,
      auth: { ownerLogin: { path: '/system/auth/login', method: 'POST', tokenPath: 'accessToken' } },
      stages
    },
    blockers
  }
}

const invoked = process.argv[1] ? pathToFileURL(process.argv[1]).href : ''
if (invoked === import.meta.url) {
  const baseUrl = process.env.TRIAL_BASE_URL
  const bootstrapTenantId = Number(process.env.TRIAL_BOOTSTRAP_TENANT_ID)
  if (!baseUrl || !Number.isSafeInteger(bootstrapTenantId) || bootstrapTenantId <= 0) {
    process.stderr.write('TRIAL_BASE_URL and positive TRIAL_BOOTSTRAP_TENANT_ID are required\n')
    process.exitCode = 1
  } else {
    process.stdout.write(`${JSON.stringify(buildRepositoryContractReport({
      baseUrl, bootstrapTenantId
    }), null, 2)}\n`)
  }
}
