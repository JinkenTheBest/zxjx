export const ROLE_COUNTS = Object.freeze({
  project_leader: 4,
  project_prod_admin: 8,
  project_dispatcher: 12,
  project_workshop_manager: 12,
  project_workshop_stat: 12,
  project_worker: 32,
  project_purchase: 10,
  project_finance: 10
})

export const ROLE_ALIASES = Object.freeze({
  project_leader: 'lead',
  project_prod_admin: 'prod',
  project_dispatcher: 'disp',
  project_workshop_manager: 'mgr',
  project_workshop_stat: 'stat',
  project_worker: 'work',
  project_purchase: 'purch',
  project_finance: 'fin'
})

export const PROJECT_POOLS = Object.freeze({
  sharedActive: 12,
  sharedCompleted: 4,
  isolatedDestructive: 4,
  permissionCanary: 4
})

export const REPORT_DEFINITION_CODES = Object.freeze([
  'project-progress',
  'project-status',
  'project-rank',
  'profit-rank',
  'work-hours',
  'material',
  'expense',
  'cost-structure'
])

export const STAGE_ORDER = Object.freeze([
  'tenants',
  'roles',
  'departments',
  'accounts',
  'departmentHeads',
  'bpmDefinitions',
  'projects',
  'contracts',
  'technicalPrepares',
  'processExecution',
  'processTasks',
  'handovers',
  'planApprovals',
  'bpmTodos',
  'materials',
  'materialRequisitions',
  'costApplications',
  'costLedgers',
  'workReports',
  'acceptances',
  'inbounds',
  'outbounds',
  'stockLedgers',
  'deliverySignoffs',
  'projectWarranty',
  'reportDefinitions',
  'attachments',
  'aiTasks',
  'knowledgeBuilds',
  'knowledgeQueries',
  'projectCompletion'
])

export const SENSITIVE_KEY = /(?:password|passwd|secret|token|api[-_]?key|authorization|cookie)/i
export const FORBIDDEN_TABLE = /(?:^|[^a-z0-9_])(?:ACT_|FLW_)[A-Z0-9_]+/i
