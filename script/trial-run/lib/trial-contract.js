export const ROLE_CODES = Object.freeze([
  'project_leader',
  'project_prod_admin',
  'project_dispatcher',
  'project_workshop_manager',
  'project_workshop_stat',
  'project_worker',
  'project_purchase',
  'project_finance'
])

const MINIMUM_ROLE_COUNTS = Object.freeze({
  project_leader: 4,
  project_prod_admin: 8,
  project_dispatcher: 12,
  project_workshop_manager: 12,
  project_workshop_stat: 12,
  project_worker: 32,
  project_purchase: 10,
  project_finance: 10
})

const MAX_TRIAL_VUS = 100
const MAX_KNOWLEDGE_RESULTS = 50

const TRIAL_LOAD_PROFILES = Object.freeze({
  'normal-10': Object.freeze({
    name: 'normal-10', targetVus: 10, duration: '10m', canaryVus: 7
  }),
  'peak-20': Object.freeze({
    name: 'peak-20', targetVus: 20, duration: '2m', canaryVus: 7
  }),
  'peak-50': Object.freeze({
    name: 'peak-50', targetVus: 50, duration: '5m', canaryVus: 7
  }),
  'peak-100': Object.freeze({
    name: 'peak-100', targetVus: 100, duration: '10m', canaryVus: 7
  })
})

const TRIAL_THRESHOLD_POLICIES = Object.freeze({
  main: Object.freeze({
    minCheckRate: 0.99,
    maxHttpFailureRate: 0.01,
    maxBusinessFailureRate: 0.01,
    p95Ms: 1500,
    p99Ms: 3000
  }),
  'read-heavy': Object.freeze({
    minCheckRate: 0.995,
    maxHttpFailureRate: 0.005,
    maxBusinessFailureRate: 0.005,
    p95Ms: 1000,
    p99Ms: 2000
  })
})

const MINIMUM_DATASET_COUNTS = Object.freeze({
  projects: 24,
  contracts: 24,
  processTasks: 240,
  workReports: 1200,
  handovers: 120,
  planApprovals: 80,
  materialRequisitions: 100,
  costApplications: 80,
  acceptanceBatches: 120,
  materials: 80,
  stockLedgerRows: 800,
  productDocuments: 160,
  reportDefinitions: 8,
  aiTasks: 80
})

const MINIMUM_PROJECT_POOLS = Object.freeze({
  sharedActive: 12,
  sharedCompleted: 4,
  isolatedDestructive: 4,
  permissionCanary: 4
})

const REQUIRED_CONSISTENCY_CHECKS = Object.freeze([
  'stock_balance',
  'reversal_link',
  'acceptance_capacity',
  'duplicate_count',
  'tenant_isolation'
])

const CONSISTENCY_CHECK_CONTRACTS = Object.freeze({
  stock_balance: Object.freeze({
    path: '/project/stock-ledger/page', invariant: 'ledger_arithmetic'
  }),
  reversal_link: Object.freeze({
    path: '/project/stock-ledger/page', invariant: 'reversal_link'
  }),
  acceptance_capacity: Object.freeze({
    path: '/project/acceptance-record/get', invariant: 'acceptance_quantity'
  }),
  duplicate_count: Object.freeze({
    path: '/project/product-inbound/page', invariant: 'exactly_one'
  }),
  tenant_isolation: Object.freeze({
    canaryType: 'cross_tenant', invariant: 'denied_no_data'
  })
})

const DATASET_COUNT_PATHS = Object.freeze({
  projects: '/project/base/page',
  contracts: '/project/contract/page',
  processTasks: '/project/process-task/page',
  workReports: '/project/work-report/page',
  handovers: '/project/process-handover/page',
  planApprovals: '/project/plan-approval/page',
  materialRequisitions: '/project/material-requisition/page',
  costApplications: '/project/cost-apply/page',
  acceptanceBatches: '/project/acceptance-record/page',
  materials: '/project/material/page',
  stockLedgerRows: '/project/stock-ledger/page',
  productDocuments: '/project/product-inbound/page',
  reportDefinitions: '/project/report/def/page',
  aiTasks: '/project/ai/task/page',
  'projectPools.sharedActive': '/project/base/page',
  'projectPools.sharedCompleted': '/project/base/page',
  'projectPools.isolatedDestructive': '/project/base/page',
  'projectPools.permissionCanary': '/project/base/page'
})

const PROJECT_POOL_PREFIXES = Object.freeze({
  'projectPools.sharedActive': 'TRIAL-SA-',
  'projectPools.sharedCompleted': 'TRIAL-SC-',
  'projectPools.isolatedDestructive': 'TRIAL-ID-',
  'projectPools.permissionCanary': 'TRIAL-PC-'
})

const REQUIRED_PERMISSION_CANARIES = Object.freeze([
  'cross_tenant',
  'cross_workshop',
  'cross_department',
  'unassigned_task',
  'purchase_project',
  'finance_project',
  'cross_tenant_attachment'
])

const CANARY_OWNER_ROLES = Object.freeze({
  cross_tenant: 'project_dispatcher',
  cross_workshop: 'project_workshop_manager',
  cross_department: 'project_workshop_stat',
  unassigned_task: 'project_worker',
  purchase_project: 'project_purchase',
  finance_project: 'project_finance',
  cross_tenant_attachment: 'project_purchase'
})

const ROLE_ACTIONS = Object.freeze({
  project_leader: {
    main: ['project_list', 'report_query', 'quality_trace', 'ai_result'],
    read: ['project_list', 'report_query', 'cost_ledger', 'quality_trace']
  },
  project_prod_admin: {
    main: ['project_detail', 'acceptance_create', 'report_query'],
    read: ['project_list', 'process_list', 'acceptance_list', 'ai_result']
  },
  project_dispatcher: {
    main: ['project_list', 'handover_review', 'inbound_confirm', 'outbound_confirm'],
    read: ['project_list', 'process_list', 'handover_list', 'stock_ledger']
  },
  project_workshop_manager: {
    main: ['process_list', 'handover_review', 'acceptance_create'],
    read: ['process_list', 'handover_list', 'work_report_list']
  },
  project_workshop_stat: {
    main: ['attachment_read'],
    read: ['process_list', 'work_report_list', 'stock_ledger']
  },
  project_worker: {
    main: ['work_report_create', 'process_detail'],
    read: ['my_process_list', 'my_process_detail', 'my_work_report_list', 'daily_report_list']
  },
  project_purchase: {
    main: ['approval_decide', 'attachment_read'],
    read: ['approval_list', 'approval_read', 'requisition_list']
  },
  project_finance: {
    main: ['approval_decide', 'cost_ledger'],
    read: ['approval_list', 'approval_read', 'cost_apply_list', 'cost_ledger']
  }
})

const REQUIRED_FIXTURE_ARRAYS = Object.freeze([
  'projects',
  'processTasks',
  'workReportDrafts',
  'handovers',
  'acceptanceDrafts',
  'inboundDraftIds',
  'outboundDraftIds',
  'approvalTasks',
  'reportDefinitions',
  'attachments',
  'aiTasks',
  'knowledgeQueries',
  'permissionCanaries',
  'datasetCountChecks',
  'reversalActions',
  'consistencyChecks'
])

const WRITE_FIXTURE_FIELDS = Object.freeze({
  work_report_create: 'workReportDrafts',
  handover_review: 'handovers',
  acceptance_create: 'acceptanceDrafts',
  inbound_confirm: 'inboundDraftIds',
  outbound_confirm: 'outboundDraftIds',
  approval_decide: 'approvalTasks'
})

const CANARY_DENY_CONTRACTS = Object.freeze({
  '/project/process-task/get': Object.freeze([403, 404, 1_050_100_200]),
  '/project/attachment/list': Object.freeze([403, 404, 1_050_100_000])
})

const KNOWLEDGE_RETRIEVE_PATH = '/project/ai/knowledge/retrieve'

const RESULT_STATE_CONTRACTS = Object.freeze({
  workReportDrafts: Object.freeze([
    Object.freeze({ path: 'status', operator: 'eq', value: 'normal' })
  ]),
  handovers: Object.freeze([
    Object.freeze({ path: 'status', operator: 'eq', value: 'approved' })
  ]),
  acceptanceDrafts: Object.freeze([
    Object.freeze({ path: 'status', operator: 'eq', value: 'qualified' })
  ]),
  inboundDraftIds: Object.freeze([
    Object.freeze({ path: 'status', operator: 'eq', value: 'confirmed' })
  ]),
  outboundDraftIds: Object.freeze([
    Object.freeze({ path: 'status', operator: 'eq', value: 'confirmed' })
  ]),
  approvalTasks: Object.freeze([
    Object.freeze({ path: 'application.approvalStatus', operator: 'eq', value: 'approved' })
  ]),
  reversalActions: Object.freeze([
    Object.freeze({ path: 'status', operator: 'eq', value: 'reversed' })
  ])
})

const DESTRUCTIVE_READ_PATHS = Object.freeze({
  workReportDrafts: '/project/mobile/work-report/get',
  handovers: '/project/mobile/process-handover/get',
  acceptanceDrafts: '/project/mobile/acceptance-record/get',
  inboundDraftIds: '/project/mobile/product-inbound/get',
  outboundDraftIds: '/project/product-outbound/get',
  approvalTasks: '/project/approval/task/detail'
})

const DESTRUCTIVE_SERVER_READ_CONTRACTS = Object.freeze({
  workReportDrafts: {
    scopeProof: 'metadata', requiredFields: ['id', 'projectId', 'processTaskId', 'ownerUserId']
  },
  handovers: {
    scopeProof: 'owner_scoped', requiredFields: ['id', 'projectId', 'ownerUserId']
  },
  acceptanceDrafts: {
    scopeProof: 'metadata', requiredFields: ['id', 'projectId', 'processTaskId', 'ownerUserId']
  },
  inboundDraftIds: { scopeProof: 'metadata', requiredFields: ['id', 'projectId'] },
  outboundDraftIds: { scopeProof: 'metadata', requiredFields: ['id', 'projectId'] },
  approvalTasks: {
    scopeProof: 'owner_scoped',
    requiredFields: ['projectId', 'taskId', 'processInstanceId']
  },
  reversalActions: { scopeProof: 'metadata', requiredFields: ['id', 'projectId'] }
})

const DESTRUCTIVE_RESULT_PATHS = Object.freeze({
  workReportDrafts: '/project/mobile/work-report/get',
  handovers: '/project/mobile/process-handover/get',
  acceptanceDrafts: '/project/mobile/acceptance-record/get',
  inboundDraftIds: '/project/mobile/product-inbound/get',
  outboundDraftIds: '/project/product-outbound/get',
  approvalTasks: '/project/approval/task/detail'
})

const DESTRUCTIVE_RESULT_REQUIRED_FIELDS = Object.freeze({
  workReportDrafts: ['id', 'projectId', 'processTaskId', 'ownerUserId'],
  handovers: ['id', 'projectId', 'ownerUserId'],
  acceptanceDrafts: ['id', 'projectId', 'processTaskId', 'ownerUserId'],
  inboundDraftIds: ['id', 'projectId'],
  outboundDraftIds: ['id', 'projectId'],
  approvalTasks: ['projectId', 'processInstanceId'],
  reversalActions: ['id', 'projectId']
})

const DESTRUCTIVE_REQUEST_CONTRACTS = Object.freeze({
  '/project/mobile/work-report/create': {
    method: 'POST', bindings: [['payload.processTaskId', 'processTaskId']]
  },
  '/project/mobile/process-handover/approve': {
    method: 'POST', bindings: [['payload.id', 'id']]
  },
  '/project/mobile/acceptance-record/create': {
    method: 'POST', bindings: [['payload.projectId', 'projectId']]
  },
  '/project/mobile/product-inbound/confirm': {
    method: 'POST', bindings: [['params.id', 'id']]
  },
  '/project/product-inbound/confirm': {
    method: 'POST', bindings: [['params.id', 'id']]
  },
  '/project/product-outbound/confirm': {
    method: 'POST', bindings: [['params.id', 'id']]
  },
  '/project/approval/task/approve': {
    method: 'PUT', bindings: [['payload.id', 'taskId']]
  },
  '/project/product-inbound/reverse': {
    method: 'POST', bindings: [['params.id', 'id']]
  },
  '/project/product-outbound/reverse': {
    method: 'POST', bindings: [['params.id', 'id']]
  }
})

const OWNERSHIP_FIELD_NAMES = Object.freeze([
  'runId', 'tenantId', 'projectPool', 'ownerUsername'
])

const DESTRUCTIVE_FIXTURE_FIELDS = Object.freeze([
  ...new Set(Object.values(WRITE_FIXTURE_FIELDS)),
  'reversalActions'
])

function valueAtPath(value, path) {
  return String(path || '').split('.').filter(Boolean)
    .reduce((current, field) => current == null ? undefined : current[field], value)
}

function hasValue(value) {
  return value !== null && value !== undefined
    && (typeof value !== 'string' || value.trim().length > 0)
}

function isIdentifierScalar(value) {
  if (typeof value === 'number') {
    return Number.isFinite(value)
  }
  if (typeof value !== 'string' || value.length === 0 || value !== value.trim()) {
    return false
  }
  return !['undefined', 'null', 'nan'].includes(value.toLowerCase())
}

function sameIdentifier(left, right) {
  return isIdentifierScalar(left) && isIdentifierScalar(right)
    && String(left) === String(right)
}

function normalizeUrlPath(path) {
  const source = String(path || '/')
  if (!source.startsWith('/') || /[\u0000-\u001f\u007f]/.test(source)) {
    throw new Error(`unsupported HTTP URL path: ${source}`)
  }
  for (const segment of source.split('/')) {
    let decoded = segment
    try {
      decoded = decodeURIComponent(segment)
    } catch {
      throw new Error(`invalid HTTP URL path encoding: ${source}`)
    }
    if (decoded === '.' || decoded === '..') {
      throw new Error(`HTTP URL dot segments are forbidden: ${source}`)
    }
    if (/[\\/]/.test(decoded)) {
      throw new Error(`HTTP URL encoded separators are forbidden: ${source}`)
    }
    if (/[\u0000-\u001f\u007f]/.test(decoded)) {
      throw new Error(`HTTP URL encoded control characters are forbidden: ${source}`)
    }
    if (/%[0-9a-f]{2}/i.test(decoded)) {
      throw new Error(`HTTP URL double encoding is forbidden: ${source}`)
    }
  }
  return source
}

function parseHttpUrl(value) {
  const source = String(value || '')
  if (source !== source.trim() || source.includes('\\')) {
    throw new Error(`invalid HTTP URL: ${value}`)
  }
  const match = /^(https?):\/\/([^/?#]+)(\/[^?#]*)?(\?[^#]*)?(#.*)?$/i.exec(source)
  if (!match) {
    throw new Error(`invalid HTTP URL: ${value}`)
  }
  const protocol = `${match[1].toLowerCase()}:`
  const authority = match[2]
  if (authority.includes('@')) {
    throw new Error('HTTP URL credentials/userinfo are forbidden')
  }
  let hostname
  let port = ''
  if (authority.startsWith('[')) {
    const close = authority.indexOf(']')
    if (close < 2 || (authority.length > close + 1 && authority[close + 1] !== ':')) {
      throw new Error(`invalid HTTP URL host: ${authority}`)
    }
    hostname = authority.slice(0, close + 1).toLowerCase()
    port = authority.slice(close + 2)
  } else {
    const colon = authority.lastIndexOf(':')
    if (colon >= 0) {
      if (authority.indexOf(':') !== colon) {
        throw new Error(`invalid HTTP URL host: ${authority}`)
      }
      hostname = authority.slice(0, colon).toLowerCase()
      port = authority.slice(colon + 1)
    } else {
      hostname = authority.toLowerCase()
    }
    if (!/^[a-z0-9.-]+$/.test(hostname)) {
      throw new Error(`invalid HTTP URL host: ${authority}`)
    }
  }
  if (!hostname || (port && (!/^\d+$/.test(port) || Number(port) < 1 || Number(port) > 65535))) {
    throw new Error(`invalid HTTP URL authority: ${authority}`)
  }
  if ((protocol === 'http:' && port === '80') || (protocol === 'https:' && port === '443')) {
    port = ''
  }
  const host = `${hostname}${port ? `:${port}` : ''}`
  const pathname = normalizeUrlPath(match[3] || '/')
  const search = match[4] || ''
  const hash = match[5] || ''
  const origin = `${protocol}//${host}`
  return { protocol, hostname: hostname.replace(/^\[|\]$/g, ''), host, pathname, search, hash,
    origin, href: `${origin}${pathname}${search}${hash}` }
}

function isLoopbackHostname(hostname) {
  if (hostname === 'localhost' || hostname === '::1') return true
  const octets = hostname.split('.')
  return octets.length === 4 && octets.every((octet) => /^\d{1,3}$/.test(octet)
    && Number(octet) >= 0 && Number(octet) <= 255) && Number(octets[0]) === 127
}

function expectedResponseType(field) {
  return ['workReportDrafts', 'acceptanceDrafts'].includes(field) ? 'id' : 'boolean'
}

function expectedResultPath(field, fixture) {
  if (field !== 'reversalActions') {
    return DESTRUCTIVE_RESULT_PATHS[field]
  }
  return fixture.type === 'product_inbound'
    ? '/project/product-inbound/get' : '/project/product-outbound/get'
}

function decimalValue(value) {
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : null
  }
  if (typeof value !== 'string' || !/^[+-]?(?:\d+(?:\.\d+)?|\.\d+)$/.test(value.trim())) {
    return null
  }
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : null
}

export function resolveAttachmentRequest(baseUrl, fileUrl, allowedHosts = []) {
  if (typeof fileUrl !== 'string' || fileUrl.length === 0 || fileUrl.includes('\\')) {
    throw new Error('attachment fileUrl must be a valid HTTP path or URL')
  }
  if (!Array.isArray(allowedHosts)
      || allowedHosts.some((host) => typeof host !== 'string' || host.length === 0)) {
    throw new Error('attachment allowedHosts must be an array of explicit hosts')
  }
  const base = parseHttpUrl(baseUrl)
  const hasScheme = /^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(fileUrl)
  const networkPath = fileUrl.startsWith('//')
  const relative = !hasScheme && !networkPath
  let resolved
  try {
    resolved = hasScheme ? parseHttpUrl(fileUrl)
      : networkPath ? parseHttpUrl(`${base.protocol}${fileUrl}`)
        : fileUrl.startsWith('/') ? parseHttpUrl(`${base.origin}${fileUrl}`)
          : parseHttpUrl(`${base.href.replace(/[#?].*$/, '').replace(/\/$/, '')}/${fileUrl}`)
  } catch (error) {
    throw new Error(`attachment URL is invalid: ${error.message}`)
  }
  if (!relative && resolved.origin !== base.origin && !allowedHosts.includes(resolved.host)) {
    throw new Error(`attachment host is not allowlisted: ${resolved.host}`)
  }
  return {
    url: resolved.href,
    includeBusinessAuth: relative && resolved.origin === base.origin
  }
}

export function validateAccounts(accounts) {
  if (!Array.isArray(accounts) || accounts.length < 100) {
    throw new Error('participant manifest must contain at least 100 accounts')
  }
  const usernames = new Set()
  const userIds = new Set()
  const roles = new Set()
  let participantTenantId
  for (const account of accounts) {
    if (!account || !account.username || !account.password || account.tenantId == null
        || !Number.isInteger(account.userId) || account.userId <= 0) {
      throw new Error('account is missing credentials, userId or tenantId')
    }
    if (!/^[a-zA-Z0-9]{4,30}$/.test(account.username)) {
      throw new Error(`invalid username: ${account.username}`)
    }
    if (String(account.password).length < 4 || String(account.password).length > 16) {
      throw new Error(`account is missing credentials or has an invalid password: ${account.username}`)
    }
    if (!ROLE_CODES.includes(account.roleCode)) {
      throw new Error(`unsupported role: ${account.roleCode}`)
    }
    if (participantTenantId === undefined) {
      participantTenantId = account.tenantId
    } else if (account.tenantId !== participantTenantId) {
      throw new Error('participant accounts must share one tenant')
    }
    if (usernames.has(account.username) || userIds.has(account.userId)) {
      throw new Error(`duplicate username or userId: ${account.username}`)
    }
    usernames.add(account.username)
    userIds.add(account.userId)
    roles.add(account.roleCode)
  }
  if (roles.size !== ROLE_CODES.length) {
    throw new Error('participant manifest must cover all eight confirmed roles')
  }
  for (const [roleCode, minimum] of Object.entries(MINIMUM_ROLE_COUNTS)) {
    const actual = accounts.filter((account) => account.roleCode === roleCode).length
    if (actual < minimum) {
      throw new Error(`${roleCode} requires at least ${minimum} accounts; found ${actual}`)
    }
  }
  return accounts
}

export function selectParticipantAccounts(accounts, targetVus) {
  if (!Number.isInteger(targetVus) || targetVus < ROLE_CODES.length
      || targetVus > accounts.length || targetVus > MAX_TRIAL_VUS) {
    throw new Error(`TRIAL_TARGET_VUS must be at least 8 and no more than ${MAX_TRIAL_VUS}`)
  }
  const groups = Object.fromEntries(ROLE_CODES.map((roleCode) => [roleCode,
    accounts.filter((account) => account.roleCode === roleCode)]))
  const allocation = {}
  for (const roleCode of ROLE_CODES) {
    allocation[roleCode] = Math.min(groups[roleCode].length,
      Math.max(1, Math.floor(targetVus * MINIMUM_ROLE_COUNTS[roleCode] / 100)))
  }
  let allocated = Object.values(allocation).reduce((sum, value) => sum + value, 0)
  while (allocated < targetVus) {
    const candidates = ROLE_CODES.filter((roleCode) =>
      allocation[roleCode] < groups[roleCode].length)
      .sort((left, right) => {
        const leftDeficit = targetVus * MINIMUM_ROLE_COUNTS[left] - allocation[left] * 100
        const rightDeficit = targetVus * MINIMUM_ROLE_COUNTS[right] - allocation[right] * 100
        return rightDeficit - leftDeficit || ROLE_CODES.indexOf(left) - ROLE_CODES.indexOf(right)
      })
    if (candidates.length === 0) {
      throw new Error(`cannot select exactly ${targetVus} participant accounts`)
    }
    allocation[candidates[0]] += 1
    allocated += 1
  }
  while (allocated > targetVus) {
    const candidates = ROLE_CODES.filter((roleCode) => allocation[roleCode] > 1)
      .sort((left, right) => {
        const leftSurplus = allocation[left] * 100 - targetVus * MINIMUM_ROLE_COUNTS[left]
        const rightSurplus = allocation[right] * 100 - targetVus * MINIMUM_ROLE_COUNTS[right]
        return rightSurplus - leftSurplus || ROLE_CODES.indexOf(left) - ROLE_CODES.indexOf(right)
      })
    if (candidates.length === 0) {
      throw new Error(`cannot reduce participant allocation to ${targetVus}`)
    }
    allocation[candidates[0]] -= 1
    allocated -= 1
  }
  const selected = ROLE_CODES.flatMap((roleCode) =>
    groups[roleCode].slice(0, allocation[roleCode]))
  if (selected.length !== targetVus) {
    throw new Error(`selected ${selected.length} accounts; expected exactly ${targetVus}`)
  }
  return selected
}

export function validateControlAccounts(accounts, participantTenantId) {
  if (!Array.isArray(accounts) || accounts.length !== ROLE_CODES.length) {
    throw new Error('control manifest must contain exactly 8 accounts')
  }
  const usernames = new Set()
  const userIds = new Set()
  const roles = new Set()
  let controlTenantId
  for (const account of accounts) {
    if (!account?.username || !account.password || account.tenantId == null
        || !Number.isInteger(account.userId) || account.userId <= 0) {
      throw new Error('control account is missing credentials, userId or tenantId')
    }
    if (!/^[a-zA-Z0-9]{4,30}$/.test(account.username)) {
      throw new Error(`invalid control username: ${account.username}`)
    }
    if (!ROLE_CODES.includes(account.roleCode)) {
      throw new Error(`unsupported role: ${account.roleCode}`)
    }
    if (usernames.has(account.username) || userIds.has(account.userId)
        || roles.has(account.roleCode)) {
      throw new Error('control accounts require unique usernames/userIds and one account per role')
    }
    usernames.add(account.username)
    userIds.add(account.userId)
    roles.add(account.roleCode)
    controlTenantId ??= account.tenantId
    if (account.tenantId !== controlTenantId || account.tenantId === participantTenantId) {
      throw new Error('control accounts must share one distinct tenant')
    }
  }
  return accounts
}

export function pickAccount(accounts, vuId) {
  if (!Number.isInteger(vuId) || vuId < 1 || vuId > accounts.length) {
    throw new Error(`VU ${vuId} exceeds account count ${accounts.length}`)
  }
  return accounts[vuId - 1]
}

export function actionsForRole(roleCode) {
  const actions = ROLE_ACTIONS[roleCode]
  if (!actions) {
    throw new Error(`unsupported role: ${roleCode}`)
  }
  return actions
}

export function readOnlyMainActionsForRole(roleCode) {
  return actionsForRole(roleCode).main.filter((action) => !WRITE_FIXTURE_FIELDS[action])
}

export function destructiveActionsForRole(roleCode) {
  return actionsForRole(roleCode).main.filter((action) => WRITE_FIXTURE_FIELDS[action])
}

function isExecutableDestructiveFixture(field, fixture) {
  return fixture?.destructiveEnabled !== false
}

export function buildDestructiveOwnerPlans(fixtures, accounts, availableAccounts = accounts) {
  const accountIndex = new Map(accounts.map((account) => [account.username, account]))
  const availableAccountIndex = new Map(availableAccounts.map((account) =>
    [account.username, account]))
  const plans = new Map(accounts.map((account) => [account.username, { account, workItems: [] }]))
  const entityOwners = new Map()
  const actionByField = Object.fromEntries(Object.entries(WRITE_FIXTURE_FIELDS)
    .map(([action, field]) => [field, action]))
  for (const [field, action] of Object.entries(actionByField)) {
    for (const fixture of fixtures[field] || []) {
      if (!isExecutableDestructiveFixture(field, fixture)) continue
      const availableAccount = availableAccountIndex.get(fixture?.ownerUsername)
      if (!availableAccount) {
        throw new Error(`unknown destructive owner: ${fixture?.ownerUsername || 'missing'}`)
      }
      if (!destructiveActionsForRole(availableAccount.roleCode).includes(action)) {
        throw new Error(`destructive owner role cannot execute ${action}: ${availableAccount.username}`)
      }
      if (fixture.ownerUserId != null
          && !sameIdentifier(fixture.ownerUserId, availableAccount.userId)) {
        throw new Error(`destructive owner userId mismatch: ${availableAccount.username}`)
      }
      const entityId = field === 'workReportDrafts' ? fixture.processTaskId
        : field === 'approvalTasks' ? fixture.taskId
          : field === 'acceptanceDrafts' ? fixture.projectId : fixture.id
      const entityKey = `${field}:${String(entityId)}`
      const priorOwner = entityOwners.get(entityKey)
      if (priorOwner) {
        if (priorOwner === availableAccount.username) {
          throw new Error(`duplicate destructive fixture: ${entityKey}`)
        }
        throw new Error(`destructive entity ${entityKey} belongs to multiple owners`)
      }
      entityOwners.set(entityKey, availableAccount.username)
      const account = accountIndex.get(availableAccount.username)
      if (!account) {
        throw new Error(`unselected destructive owner: ${availableAccount.username}`)
      }
      plans.get(account.username).workItems.push({ action, field, fixture })
    }
  }
  return accounts.map((account) => plans.get(account.username))
    .filter((plan) => plan.workItems.length > 0)
}

export function buildKnowledgeOwnerPlans(queries, accounts) {
  validateKnowledgeQueries(queries)
  const accountIndex = new Map(accounts.map((account) => [account.username, account]))
  const seenOwners = new Set()
  const plans = []
  for (const fixture of queries || []) {
    const account = accountIndex.get(fixture?.ownerUsername)
    if (!account) {
      throw new Error(`unselected knowledge owner: ${fixture?.ownerUsername || 'missing'}`)
    }
    if (!['project_leader', 'project_prod_admin'].includes(account.roleCode)) {
      throw new Error(`knowledge owner lacks project:ai:query: ${account.username}`)
    }
    if (!sameIdentifier(fixture.ownerUserId, account.userId)
        || !sameIdentifier(fixture.tenantId, account.tenantId)) {
      throw new Error(`knowledge owner identity mismatch: ${account.username}`)
    }
    if (seenOwners.has(account.username)) {
      throw new Error(`at most one knowledge fixture is allowed for ${account.username}`)
    }
    seenOwners.add(account.username)
    plans.push({ account, fixture })
  }
  return plans
}

function parseK6Duration(value, field) {
  const source = String(value || '')
  const pattern = /(\d+(?:\.\d+)?)(ms|s|m|h)/g
  let seconds = 0
  let consumed = ''
  for (const match of source.matchAll(pattern)) {
    consumed += match[0]
    const amount = Number(match[1])
    const scale = { ms: 0.001, s: 1, m: 60, h: 3600 }[match[2]]
    seconds += amount * scale
  }
  if (consumed !== source || !Number.isFinite(seconds) || seconds < 0) {
    throw new Error(`${field} must be a valid k6 duration`)
  }
  return seconds
}

export function resolveTrialLoadProfile(profileName, requested = {}) {
  const name = String(profileName || '').trim() || 'normal-10'
  const profile = TRIAL_LOAD_PROFILES[name]
  if (!profile) {
    throw new Error(`unsupported trial load profile: ${name}`)
  }
  if (requested.targetVus != null && String(requested.targetVus).trim() !== '') {
    const requestedVus = Number(requested.targetVus)
    if (!Number.isInteger(requestedVus) || requestedVus !== profile.targetVus) {
      throw new Error(`TRIAL_TARGET_VUS must match approved profile ${name}: ${profile.targetVus}`)
    }
  }
  if (requested.duration != null && String(requested.duration).trim() !== ''
      && String(requested.duration) !== profile.duration) {
    throw new Error(`TRIAL_DURATION must match approved profile ${name}: ${profile.duration}`)
  }
  return { ...profile }
}

export function resolveTrialThresholds(policyName, overrides = {}) {
  const policy = TRIAL_THRESHOLD_POLICIES[policyName]
  if (!policy) {
    throw new Error(`unsupported trial threshold policy: ${policyName}`)
  }
  const resolved = {}
  for (const [field, baseline] of Object.entries(policy)) {
    const supplied = overrides[field]
    const value = supplied == null || String(supplied).trim() === '' ? baseline : Number(supplied)
    if (!Number.isFinite(value) || value < 0) {
      throw new Error(`${field} must be a non-negative finite number`)
    }
    const lowerIsStricter = field === 'minCheckRate'
    if ((lowerIsStricter && value < baseline) || (!lowerIsStricter && value > baseline)) {
      throw new Error(`${field} cannot weaken the approved peak threshold ${baseline}`)
    }
    resolved[field] = value
  }
  if (resolved.minCheckRate > 1 || resolved.maxHttpFailureRate > 1
      || resolved.maxBusinessFailureRate > 1 || resolved.p95Ms <= 0 || resolved.p99Ms <= 0
      || resolved.p95Ms > resolved.p99Ms) {
    throw new Error('trial threshold values are internally inconsistent')
  }
  return resolved
}

export function buildTrialScenarioSchedule(config) {
  const targetVus = Number(config?.targetVus)
  if (!Number.isInteger(targetVus) || targetVus < 1 || targetVus > MAX_TRIAL_VUS) {
    throw new Error(`TRIAL_TARGET_VUS must be a positive integer and no more than ${MAX_TRIAL_VUS}`)
  }
  for (const field of ['knowledgeVus', 'destructiveVus', 'canaryVus']) {
    const vus = Number(config[field])
    if (!Number.isInteger(vus) || vus < 0 || vus > targetVus) {
      throw new Error(`${field} exceeds TRIAL_TARGET_VUS`)
    }
  }
  const mainSeconds = parseK6Duration(config.mainDuration, 'mainDuration')
  const gracefulSeconds = parseK6Duration(config.mainGracefulStop, 'mainGracefulStop')
  const boundedGracefulStop = config.boundedGracefulStop || '30s'
  const boundedGracefulSeconds = parseK6Duration(boundedGracefulStop, 'boundedGracefulStop')
  const knowledgeStart = mainSeconds + gracefulSeconds
  const destructiveStart = knowledgeStart
    + parseK6Duration(config.knowledgeMaxDuration, 'knowledgeMaxDuration')
    + boundedGracefulSeconds
  const canaryStart = destructiveStart
    + parseK6Duration(config.destructiveMaxDuration, 'destructiveMaxDuration')
    + boundedGracefulSeconds
  return {
    main: { startTime: '0s', vus: targetVus, duration: config.mainDuration,
      gracefulStop: config.mainGracefulStop },
    knowledge: { startTime: `${knowledgeStart}s`, vus: config.knowledgeVus,
      maxDuration: config.knowledgeMaxDuration, gracefulStop: boundedGracefulStop },
    destructive: { startTime: `${destructiveStart}s`, vus: config.destructiveVus,
      maxDuration: config.destructiveMaxDuration, gracefulStop: boundedGracefulStop },
    canary: { startTime: `${canaryStart}s`, vus: config.canaryVus,
      maxDuration: config.canaryMaxDuration, gracefulStop: boundedGracefulStop }
  }
}

function approvalHash(value) {
  let hash = 0x811c9dc5
  for (let index = 0; index < value.length; index += 1) {
    hash ^= value.charCodeAt(index)
    hash = Math.imul(hash, 0x01000193) >>> 0
  }
  return hash.toString(16).padStart(8, '0').toUpperCase()
}

export function buildApprovalId(date, baseUrl) {
  if (!/^[0-9]{8}$/.test(date || '')) {
    throw new Error('approval date must use YYYYMMDD')
  }
  const normalized = parseHttpUrl(baseUrl).href
  return `APR-${date}-${approvalHash(normalized)}`
}

export function assertIsolatedTarget(baseUrl, approvedBaseUrl, environment, approvalId) {
  if (environment !== 'isolated') {
    throw new Error('TRIAL_ENVIRONMENT must equal isolated')
  }
  if (!/^APR-[0-9]{8}-[A-F0-9]{8}$/.test(approvalId || '')) {
    throw new Error('trial approval id is missing or invalid')
  }
  let parsed
  let approved
  try {
    parsed = parseHttpUrl(baseUrl)
    approved = parseHttpUrl(approvedBaseUrl)
  } catch {
    throw new Error(`invalid TRIAL_BASE_URL: ${baseUrl}`)
  }
  if (parsed.search) {
    throw new Error('TRIAL_BASE_URL query is forbidden')
  }
  if (parsed.hash) {
    throw new Error('TRIAL_BASE_URL fragment is forbidden')
  }
  const hostname = parsed.hostname
  if (!isLoopbackHostname(hostname)) {
    throw new Error(`non-isolated or production-like host is forbidden: ${hostname}`)
  }
  if (parsed.pathname !== '/admin-api') {
    throw new Error('TRIAL_BASE_URL path must equal /admin-api')
  }
  const normalized = parsed.href
  if (normalized !== approved.href) {
    throw new Error('TRIAL_BASE_URL does not match the approved base URL')
  }
  const approvalDate = approvalId.split('-')[1]
  if (approvalId !== buildApprovalId(approvalDate, normalized)) {
    throw new Error('trial approval id is not bound to the approved base URL')
  }
  return normalized
}

export function pickOwnerFixture(fixtures, field, account, iteration) {
  const owned = (fixtures[field] || []).filter((fixture) => fixture
    && fixture.ownerUsername === account.username
    && sameIdentifier(fixture.ownerUserId, account.userId)
    && sameIdentifier(fixture.tenantId, account.tenantId))
  if (owned.length === 0) {
    throw new Error(`missing owner fixture ${field} for ${account.username}`)
  }
  return owned[iteration % owned.length]
}

const READ_FIXTURE_FIELDS = Object.freeze({
  dashboard: 'projects',
  project_list: 'projects',
  project_detail: 'projects',
  process_list: 'processTasks',
  process_detail: 'processTasks',
  my_process_list: 'processTasks',
  my_process_detail: 'processTasks',
  work_report_list: 'workReports',
  my_work_report_list: 'workReports',
  daily_report_list: 'workReports',
  handover_list: 'handovers',
  acceptance_list: 'acceptanceDrafts',
  approval_list: 'approvalTasks',
  approval_read: 'approvalTasks',
  requisition_list: 'materialRequisitions',
  cost_apply_list: 'costApplications',
  cost_ledger: 'costLedgers',
  stock_ledger: 'stockLedgers',
  report_query: 'reportDefinitions',
  quality_trace: 'projects',
  attachment_read: 'attachments',
  ai_result: 'aiTasks'
})

export function validateReadFixtures(fixtures, accounts) {
  for (const account of accounts) {
    const actions = new Set([
      ...readOnlyMainActionsForRole(account.roleCode),
      ...actionsForRole(account.roleCode).read
    ])
    for (const action of actions) {
      const field = READ_FIXTURE_FIELDS[action]
      if (!field) continue
      pickOwnerFixture(fixtures, field, account, 0)
    }
  }
  return fixtures
}

const READ_EVIDENCE_CONTRACTS = Object.freeze({
  project_list: { collection: true, id: 'id', projectId: 'id', ownerUserId: 'ownerUserId' },
  project_detail: { id: 'id', projectId: 'id', ownerUserId: 'ownerUserId' },
  process_list: { collection: true, id: 'id', projectId: 'projectId', ownerUserId: 'ownerUserId' },
  process_detail: { id: 'id', projectId: 'projectId', ownerUserId: 'ownerUserId' },
  my_process_list: { collection: true, id: 'id', projectId: 'projectId', ownerUserId: 'ownerUserId' },
  my_process_detail: { id: 'id', projectId: 'projectId', ownerUserId: 'ownerUserId' },
  work_report_list: { collection: true, id: 'id', projectId: 'projectId', ownerUserId: 'reportUserId' },
  my_work_report_list: { collection: true, id: 'id', projectId: 'projectId', ownerUserId: 'reportUserId' },
  daily_report_list: { collection: true, id: 'id', projectId: 'projectId',
    ownerUserId: 'reportUserId', reportDate: 'reportDate' },
  handover_list: { collection: true, id: 'id', projectId: 'projectId', ownerUserId: 'reviewerUserId' },
  acceptance_list: { collection: true, id: 'id', projectId: 'projectId', ownerUserId: 'inspectorUserId' },
  approval_list: { collection: true, id: 'taskId', projectId: 'projectId' },
  approval_read: { id: 'approvalDetail.todoTask.id', projectId: 'application.projectId',
  },
  stock_ledger: { collection: true, id: 'id', projectId: 'projectId' },
  cost_ledger: { collection: true, id: 'id', projectId: 'projectId' },
  requisition_list: { collection: true, id: 'id', projectId: 'projectId' },
  cost_apply_list: { collection: true, id: 'id', projectId: 'projectId' },
  ai_result: { id: 'id', projectId: 'bizId' },
  report_query: { collectionPath: 'rows', projectId: 'projectId' },
  quality_trace: { collection: true, projectId: 'projectId', requireCandidatePath: 'events' }
})

export function validateReadEvidence(action, fixture, data, account) {
  const contract = READ_EVIDENCE_CONTRACTS[action]
  if (!contract) {
    throw new Error(`unsupported read evidence action: ${action}`)
  }
  if (!sameIdentifier(fixture?.tenantId, account?.tenantId)) {
    throw new Error(`${action} tenant evidence mismatch`)
  }
  if (fixture?.ownerUsername !== account?.username
      || !sameIdentifier(fixture?.ownerUserId, account?.userId)) {
    throw new Error(`${action} owner evidence mismatch`)
  }
  const candidates = contract.collection ? data?.list
    : contract.collectionPath ? valueAtPath(data, contract.collectionPath) : [data]
  if (!Array.isArray(candidates) || candidates.length === 0) {
    throw new Error(`${action} requires non-empty evidence`)
  }
  if (contract.requireNonEmptyPath) {
    const required = valueAtPath(data, contract.requireNonEmptyPath)
    if (!Array.isArray(required) || required.length === 0) {
      throw new Error(`${action} requires non-empty ${contract.requireNonEmptyPath} evidence`)
    }
  }
  const matched = candidates.find((candidate) => {
    if (!candidate || typeof candidate !== 'object') return false
    for (const field of ['id', 'projectId', 'ownerUserId', 'reportDate']) {
      if (!contract[field] || fixture[field] == null) continue
      if (!sameIdentifier(valueAtPath(candidate, contract[field]), fixture[field])) return false
    }
    if (contract.requireCandidatePath) {
      const required = valueAtPath(candidate, contract.requireCandidatePath)
      if (!Array.isArray(required) || required.length === 0) return false
    }
    return true
  })
  if (!matched) {
    const scopeCandidate = contract.requireCandidatePath && candidates.find((candidate) =>
      candidate && typeof candidate === 'object'
      && sameIdentifier(valueAtPath(candidate, contract.projectId), fixture.projectId))
    if (scopeCandidate) {
      throw new Error(`${action} requires non-empty ${contract.requireCandidatePath} evidence`)
    }
    const projectMismatch = fixture.projectId != null
      && candidates.every((candidate) => !sameIdentifier(
        valueAtPath(candidate, contract.projectId), fixture.projectId))
    throw new Error(projectMismatch ? `${action} projectId evidence mismatch`
      : `${action} owner/user evidence mismatch for ${account.username}`)
  }
  return true
}

export function fixedResultStateContract(field) {
  const stateContract = RESULT_STATE_CONTRACTS[field]
  if (!stateContract) {
    throw new Error(`unsupported result state contract: ${field}`)
  }
  return stateContract.map((expectation) => ({ ...expectation }))
}

export function validateDatasetSnapshot(snapshot) {
  if (!snapshot || typeof snapshot !== 'object') {
    throw new Error('datasetCounts is required')
  }
  for (const [field, minimum] of Object.entries(MINIMUM_DATASET_COUNTS)) {
    if (!Number.isInteger(snapshot[field]) || snapshot[field] < minimum) {
      throw new Error(`datasetCounts.${field} must be at least ${minimum}`)
    }
  }
  for (const [field, minimum] of Object.entries(MINIMUM_PROJECT_POOLS)) {
    if (!Number.isInteger(snapshot.projectPools?.[field]) || snapshot.projectPools[field] < minimum) {
      throw new Error(`datasetCounts.projectPools.${field} must be at least ${minimum}`)
    }
  }
  return snapshot
}

export function validateDatasetCountChecks(checks) {
  if (!Array.isArray(checks)) {
    throw new Error('datasetCountChecks is required')
  }
  const minimums = {
    ...MINIMUM_DATASET_COUNTS,
    ...Object.fromEntries(Object.entries(MINIMUM_PROJECT_POOLS)
      .map(([field, minimum]) => [`projectPools.${field}`, minimum]))
  }
  for (const [field, minimum] of Object.entries(minimums)) {
    const check = checks.find((candidate) => candidate.field === field)
    if (!check || check.path !== DATASET_COUNT_PATHS[field]
        || Number(check.minimum) < minimum) {
      throw new Error(`datasetCountChecks.${field} must query at least ${minimum}`)
    }
    if (field === 'productDocuments' && check.secondaryPath !== '/project/product-outbound/page') {
      throw new Error('datasetCountChecks.productDocuments requires the outbound secondary path')
    }
    if (PROJECT_POOL_PREFIXES[field]
        && check.params?.projectCode !== PROJECT_POOL_PREFIXES[field]) {
      throw new Error(`datasetCountChecks.${field} requires projectCode ${PROJECT_POOL_PREFIXES[field]}`)
    }
  }
  return checks
}

export function validatePermissionCanaries(canaries, participantAccounts, controlAccounts = []) {
  if (!Array.isArray(canaries)) {
    throw new Error('permissionCanaries is required')
  }
  const canaryTypes = canaries.map((canary) => canary?.type)
  if (canaries.length !== REQUIRED_PERMISSION_CANARIES.length
      || new Set(canaryTypes).size !== REQUIRED_PERMISSION_CANARIES.length
      || REQUIRED_PERMISSION_CANARIES.some((type) => !canaryTypes.includes(type))) {
    throw new Error('permissionCanaries require exactly one canary type for every contract')
  }
  const participantUsernames = new Set(participantAccounts.map((account) => account.username))
  const controlUsernames = new Set(controlAccounts.map((account) => account.username))
  const participantTenantId = participantAccounts[0]?.tenantId
  const canaryOwners = new Set()
  for (const type of REQUIRED_PERMISSION_CANARIES) {
    const canary = canaries.find((candidate) => candidate.type === type)
    const verifier = participantAccounts
      .find((account) => account.username === canary?.verifierUsername)
    const owner = [...participantAccounts, ...controlAccounts]
      .find((account) => account.username === canary?.ownerUsername)
    if (!canary || typeof canary.path !== 'string' || !canary.path.startsWith('/project/')
        || canary.method !== 'GET' || canary.body != null
        || !owner
        || !verifier
        || canary.targetId == null || canary.targetProjectId == null
        || typeof canary.targetIdPath !== 'string'
        || typeof canary.targetProjectIdPath !== 'string'
        || typeof canary.targetOwnerUserIdPath !== 'string'
        || canary.targetOwnerUsername !== verifier.username
        || !sameIdentifier(canary.targetOwnerUserId, verifier.userId)) {
      throw new Error(`permissionCanaries.${type} must bind GET/no-body to its participant verifier owner`)
    }
    if (!CANARY_DENY_CONTRACTS[canary.path]) {
      throw new Error(`permissionCanaries.${type} has no approved deny contract`)
    }
    if (owner.roleCode !== CANARY_OWNER_ROLES[type]) {
      throw new Error(`permissionCanaries.${type} owner role must be ${CANARY_OWNER_ROLES[type]}`)
    }
    if (canary.targetProjectIdPath === canary.targetIdPath
        || canary.targetProjectIdPath === 'id') {
      throw new Error(`permissionCanaries.${type} requires an independent project field path`)
    }
    if (canary.targetTenantIdPath != null
        && (canary.targetTenantIdPath === canary.targetIdPath
          || canary.targetTenantIdPath === canary.targetProjectIdPath
          || canary.targetTenantIdPath === 'id')) {
      throw new Error(`permissionCanaries.${type} requires an independent tenant field path`)
    }
    if (canary.targetOwnerUserIdPath === canary.targetIdPath
        || canary.targetOwnerUserIdPath === canary.targetProjectIdPath
        || canary.targetOwnerUserIdPath === canary.targetTenantIdPath
        || canary.targetOwnerUserIdPath === 'id') {
      throw new Error(`permissionCanaries.${type} requires an independent owner field path`)
    }
    if (canary.targetTenantIdPath == null && canary.tenantProof !== 'verifier_account') {
      throw new Error(`permissionCanaries.${type} requires verifier_account tenant proof`)
    }
    if (!participantUsernames.has(canary.verifierUsername)
        || canary.targetTenantId !== participantTenantId
        || verifier.tenantId !== canary.targetTenantId) {
      throw new Error(`permissionCanaries.${type} requires a participant verifier target`)
    }
    if (type === 'cross_tenant' || type === 'cross_tenant_attachment') {
      if (!controlUsernames.has(canary.ownerUsername)
          || owner.tenantId === participantTenantId) {
        throw new Error(`permissionCanaries.${type} requires a control tenant denied account`)
      }
    } else if (!participantUsernames.has(canary.ownerUsername)
        || owner.tenantId !== participantTenantId) {
      throw new Error(`permissionCanaries.${type} requires a participant denied account`)
    }
    if (canary.verifierUsername === canary.ownerUsername) {
      throw new Error(`permissionCanaries.${type} verifier must differ from denied owner`)
    }
    if (canaryOwners.has(canary.ownerUsername)) {
      throw new Error('permissionCanaries require a unique owner for every canary type')
    }
    canaryOwners.add(canary.ownerUsername)
  }
  return canaries
}

export function canaryRequestSpec(canary) {
  return {
    method: 'GET',
    path: canary.path,
    params: canary.params,
    body: null
  }
}

export function executeCanaryStage(canary, stage, operation) {
  const result = operation(canaryRequestSpec(canary))
  return { stage, ok: result?.ok === true, status: result?.status ?? null, result }
}

export function executeCanaryLifecycle(canary, operations) {
  const outcomes = ['baseline', 'deny', 'restore']
    .map((stage) => executeCanaryStage(canary, stage, operations[stage]))
  const failures = outcomes.filter((outcome) => !outcome.ok)
  return { outcomes, failures, failureCount: failures.length }
}

export function createCanaryVerifierSnapshot(canaries, sessions) {
  return Object.fromEntries(canaries.map((canary) => {
    const session = sessions[canary.verifierUsername]
    if (!session?.token || !session.account
        || !Number.isInteger(session.account.userId) || session.account.userId <= 0) {
      throw new Error(`missing canary verifier session: ${canary.type}`)
    }
    return [canary.verifierUsername, {
      account: {
        username: session.account.username,
        userId: session.account.userId,
        roleCode: session.account.roleCode,
        tenantId: session.account.tenantId
      },
      token: session.token
    }]
  }))
}

export function accountPreflightFailureMessage(participantCount, controlCount, failedCount) {
  return `account preflight failed for ${failedCount} of ${participantCount + controlCount} accounts`
}

export function validateCanaryTarget(canary, verifierAccount, serverData) {
  const candidates = canary.targetCollection ? serverData : [serverData]
  const target = Array.isArray(candidates) ? candidates.find((candidate) =>
    sameIdentifier(valueAtPath(candidate, canary.targetIdPath), canary.targetId)) : null
  if (!target || typeof target !== 'object') {
    throw new Error(`permission canary target does not exist: ${canary.type}`)
  }
  if (!sameIdentifier(verifierAccount?.tenantId, canary.targetTenantId)) {
    throw new Error(`permission canary target tenant mismatch: ${canary.type}`)
  }
  if (canary.targetOwnerUsername !== verifierAccount?.username
      || !sameIdentifier(canary.targetOwnerUserId, verifierAccount?.userId)
      || !sameIdentifier(valueAtPath(target, canary.targetOwnerUserIdPath),
        canary.targetOwnerUserId)) {
    throw new Error(`permission canary target owner mismatch: ${canary.type}`)
  }
  if (!sameIdentifier(valueAtPath(target, canary.targetIdPath), canary.targetId)) {
    throw new Error(`permission canary target id mismatch: ${canary.type}`)
  }
  if (!sameIdentifier(valueAtPath(target, canary.targetProjectIdPath),
    canary.targetProjectId)) {
    throw new Error(`permission canary target project mismatch: ${canary.type}`)
  }
  if (canary.targetTenantIdPath != null
      && !sameIdentifier(valueAtPath(target, canary.targetTenantIdPath),
        canary.targetTenantId)) {
    throw new Error(`permission canary target tenant field mismatch: ${canary.type}`)
  }
  return true
}

export function validateConsistencyChecks(checks, context = {}) {
  if (!Array.isArray(checks)) {
    throw new Error('consistencyChecks is required')
  }
  for (const type of REQUIRED_CONSISTENCY_CHECKS) {
    const check = checks.find((candidate) => candidate.type === type)
    const contract = CONSISTENCY_CHECK_CONTRACTS[type]
    if (!check || check.invariant !== contract.invariant) {
      throw new Error(`consistencyChecks.${type} must use its fixed invariant contract`)
    }
    if (type === 'tenant_isolation') {
      const canary = context.permissionCanaries?.find((candidate) => candidate.type === contract.canaryType)
      if (check.canaryType !== contract.canaryType || !canary
          || check.path != null || check.params != null || check.ownerUsername != null) {
        throw new Error('consistencyChecks.tenant_isolation must reference cross_tenant preflight canary')
      }
      continue
    }
    if (check.path !== contract.path) {
      throw new Error(`consistencyChecks.${type} must use ${contract.path}/${contract.invariant}`)
    }
    if (typeof check.runId !== 'string' || (context.runId != null && check.runId !== context.runId)) {
      throw new Error(`consistencyChecks.${type} runId must match this trial run`)
    }
    if (!Array.isArray(check.touchedProjectIds) || check.touchedProjectIds.length === 0
        || !Array.isArray(check.touchedActionIds) || check.touchedActionIds.length === 0
        || !Array.isArray(check.queries) || check.queries.length === 0) {
      throw new Error(`consistencyChecks.${type} requires touched project/action scope and queries`)
    }
    const touchedProjects = new Set(check.touchedProjectIds.map(String))
    const touchedActions = new Set(check.touchedActionIds.map(String))
    const manifestProjects = new Set((context.touchedProjectIds || check.touchedProjectIds).map(String))
    const manifestActions = new Set((context.touchedActionIds || check.touchedActionIds).map(String))
    if ([...touchedProjects].some((id) => !manifestProjects.has(id))
        || [...touchedActions].some((id) => !manifestActions.has(id))) {
      throw new Error(`consistencyChecks.${type} touched scope must belong to this trial run`)
    }
    for (const query of check.queries) {
      if (!touchedProjects.has(String(query.projectId))
          || !manifestProjects.has(String(query.projectId))) {
        throw new Error(`consistencyChecks.${type} query must use a touched project`)
      }
      if (!touchedActions.has(String(query.actionId))
          || !manifestActions.has(String(query.actionId))) {
        throw new Error(`consistencyChecks.${type} query must use a touched action`)
      }
      if ((type === 'stock_balance' || type === 'reversal_link')
          && (typeof query.bizType !== 'string' || query.bizType.length === 0
            || query.bizId == null || String(query.bizId) !== String(query.actionId))) {
        throw new Error(`consistencyChecks.${type} requires matching bizType/bizId scope`)
      }
      if (type === 'acceptance_capacity'
          && (query.idFromResponse !== true || query.id != null)) {
        throw new Error('consistencyChecks.acceptance_capacity must bind the created response id')
      }
      if (type === 'duplicate_count'
          && (typeof query.inboundNo !== 'string' || query.inboundNo.length === 0)) {
        throw new Error('consistencyChecks.duplicate_count requires inboundNo scope')
      }
    }
  }
  return checks
}

export function evaluateConsistencyInvariant(check, data, context = {}) {
  const query = context.query || {}
  const rowMatchesScope = (row) => String(row?.projectId) === String(query.projectId)
    && (query.bizType == null || row?.bizType === query.bizType)
    && (query.bizId == null || String(row?.bizId) === String(query.bizId))
  if (check.invariant === 'ledger_arithmetic') {
    return Array.isArray(data?.list) && data.list.length > 0 && data.list.every((row) => {
      const before = decimalValue(row.beforeQty)
      const change = decimalValue(row.changeQty)
      const after = decimalValue(row.afterQty)
      return rowMatchesScope(row) && [before, change, after].every(Number.isFinite)
        && Math.abs(before + change - after) < 1e-8
    })
  }
  if (check.invariant === 'reversal_link') {
    const rows = data?.list
    if (!Array.isArray(rows) || rows.length < 2) {
      return false
    }
    if (!rows.every(rowMatchesScope)) {
      return false
    }
    const sources = rows.filter((row) => row.reverseFlag === false)
    const reverses = rows.filter((row) => row.reverseFlag === true)
    if (sources.length !== 1 || reverses.length !== 1) {
      return false
    }
    const [source] = sources
    const [reverse] = reverses
    const sourceQty = decimalValue(source.changeQty)
    const reverseQty = decimalValue(reverse.changeQty)
    return hasValue(source.id) && hasValue(reverse.reverseSourceId)
      && reverse.reverseSourceId === source.id
      && Number.isFinite(sourceQty) && Number.isFinite(reverseQty)
      && Math.abs(sourceQty + reverseQty) < 1e-8
  }
  if (check.invariant === 'acceptance_quantity') {
    const batch = decimalValue(data?.batchQty)
    const qualified = decimalValue(data?.qualifiedQty)
    const unqualified = decimalValue(data?.unqualifiedQty)
    return String(data?.id) === String(query.id)
      && String(data?.projectId) === String(query.projectId)
      && [batch, qualified, unqualified].every((value) => Number.isFinite(value) && value >= 0)
      && Math.abs(qualified + unqualified - batch) < 1e-8
  }
  if (check.invariant === 'exactly_one') {
    const row = data?.list?.[0]
    return Number(data?.total) === 1 && Array.isArray(data?.list) && data.list.length === 1
      && String(row?.id) === String(query.actionId)
      && String(row?.projectId) === String(query.projectId)
      && row?.inboundNo === query.inboundNo
  }
  if (check.invariant === 'denied_no_data') {
    return context.denied === true && context.disclosedNoData === true
  }
  throw new Error(`unsupported consistency invariant: ${check.invariant}`)
}

export function matchesExpectations(value, expectations) {
  return expectations.every((expectation) => {
    const actual = valueAtPath(value, expectation.path)
    if (expectation.operator === 'eq') {
      return actual === expectation.value
    }
    if (expectation.operator === 'gte') {
      return Number(actual) >= Number(expectation.value)
    }
    if (expectation.operator === 'lte') {
      return Number(actual) <= Number(expectation.value)
    }
    throw new Error(`unsupported expectation operator: ${expectation.operator}`)
  })
}

export function assertDestructiveRunAllowed(allowDestructive, runId) {
  if (allowDestructive !== 'true') {
    throw new Error('TRIAL_ALLOW_DESTRUCTIVE must equal true')
  }
  if (!/^trial-[a-z0-9]{8,32}$/.test(runId || '')) {
    throw new Error('TRIAL_RUN_ID must match trial-[a-z0-9]{8,32}')
  }
  return runId
}

export function validateFixtureManifest(fixtures, expectedRunId = null) {
  if (!fixtures || !Number.isInteger(fixtures.tenantId)) {
    throw new Error('fixture manifest tenantId is required')
  }
  if (!/^trial-[a-z0-9]{8,32}$/.test(fixtures.runId || '')) {
    throw new Error('fixture manifest runId must match trial-[a-z0-9]{8,32}')
  }
  if (expectedRunId != null && fixtures.runId !== expectedRunId) {
    throw new Error('fixture manifest runId must equal TRIAL_RUN_ID')
  }
  for (const field of ['touchedProjectIds', 'touchedActionIds']) {
    if (!Array.isArray(fixtures[field]) || fixtures[field].length === 0
        || fixtures[field].some((id) => id == null || String(id).length === 0)) {
      throw new Error(`fixture manifest ${field} must be a non-empty identifier array`)
    }
  }
  for (const field of REQUIRED_FIXTURE_ARRAYS) {
    if (!Array.isArray(fixtures[field]) || fixtures[field].length === 0) {
      throw new Error(`fixture manifest ${field} must be a non-empty array`)
    }
    for (const value of fixtures[field]) {
      if (value == null) {
        throw new Error(`fixture manifest ${field} contains an empty value`)
      }
      if (value && typeof value === 'object' && value.tenantId != null
          && value.tenantId !== fixtures.tenantId) {
        throw new Error(`cross-tenant fixture in ${field}`)
      }
    }
  }
  validateDestructiveScope(fixtures, fixtures.runId)
  validateDatasetSnapshot(fixtures.datasetCounts)
  validateDatasetCountChecks(fixtures.datasetCountChecks)
  validateConsistencyChecks(fixtures.consistencyChecks, {
    runId: fixtures.runId,
    touchedProjectIds: fixtures.touchedProjectIds,
    touchedActionIds: fixtures.touchedActionIds,
    permissionCanaries: fixtures.permissionCanaries
  })
  validateConsistencyCoverage(fixtures)
  for (const attachment of fixtures.attachments) {
    if ((!attachment.recordId && !attachment.fileName)
        || !Number.isInteger(attachment.minimumBytes) || attachment.minimumBytes < 1
        || !Array.isArray(attachment.allowedHosts)) {
      throw new Error('attachments require recordId or fileName, minimumBytes >= 1 and allowedHosts')
    }
  }
  validateKnowledgeQueries(fixtures.knowledgeQueries)
  const knowledgeExpectations = new Set(fixtures.knowledgeQueries.map((query) => query.expectation))
  if (!knowledgeExpectations.has('allowed') || !knowledgeExpectations.has('forbidden')) {
    throw new Error('knowledgeQueries require positive and negative evidence fixtures')
  }
  return fixtures
}

export function validateKnowledgeQueries(queries) {
  if (!Array.isArray(queries) || queries.length === 0) {
    throw new Error('knowledgeQueries must be a non-empty array')
  }
  for (const query of queries) {
    const allowed = query?.allowedProjectIds
    const forbidden = query?.forbiddenProjectIds
    if (!query || typeof query.query !== 'string' || query.query.trim().length === 0
        || !['allowed', 'forbidden'].includes(query.expectation)
        || !isIdentifierScalar(query.ownerUsername)
        || !Number.isInteger(query.ownerUserId) || query.ownerUserId <= 0
        || !Number.isInteger(query.tenantId) || query.tenantId <= 0
        || !Array.isArray(allowed) || allowed.length === 0
        || !Array.isArray(forbidden) || forbidden.length === 0
        || [...allowed, ...forbidden].some((id) => !Number.isInteger(id) || id <= 0)
        || allowed.some((id) => forbidden.includes(id))
        || !Number.isInteger(query.limit) || query.limit <= 0
        || query.limit > MAX_KNOWLEDGE_RESULTS) {
      throw new Error(`knowledgeQueries require owner-bound allowed/forbidden projectIds and limit 1-${MAX_KNOWLEDGE_RESULTS}`)
    }
  }
  return queries
}

export function validateKnowledgeEvidenceResponse(payload, requestedProjectIds, limit) {
  if (!Number.isInteger(limit) || limit < 1 || limit > MAX_KNOWLEDGE_RESULTS) {
    throw new Error(`knowledge retrieval limit must be between 1 and ${MAX_KNOWLEDGE_RESULTS}`)
  }
  if (!payload || payload.code !== 0) {
    throw new Error('knowledge retrieval requires a successful CommonResult')
  }
  if (!Array.isArray(payload.data)) {
    throw new Error('knowledge retrieval CommonResult data must be an evidence list')
  }
  if (payload.data.length === 0) {
    throw new Error('knowledge retrieval requires a non-empty evidence list')
  }
  if (payload.data.length > limit) {
    throw new Error(`knowledge retrieval evidence count exceeds requested limit ${limit}`)
  }
  const requested = new Set((requestedProjectIds || []).map(String))
  for (const evidence of payload.data) {
    if (!evidence || typeof evidence !== 'object' || Array.isArray(evidence)
        || !Number.isInteger(evidence.id) || evidence.id <= 0
        || !Number.isInteger(evidence.projectId) || evidence.projectId <= 0
        || !requested.has(String(evidence.projectId))
        || typeof evidence.content !== 'string' || evidence.content.trim().length === 0
        || typeof evidence.similarity !== 'number' || !Number.isFinite(evidence.similarity)
        || evidence.similarity < -1 || evidence.similarity > 1) {
      throw new Error('knowledge retrieval evidence must match requested projects and valid item types')
    }
  }
  return payload.data
}

export function validateKnowledgeDeniedResponse(status, payload) {
  const allowedCodes = new Set([403, 404, 1_050_100_000])
  if (![200, 403, 404].includes(status) || !payload || typeof payload !== 'object'
      || Array.isArray(payload) || !allowedCodes.has(payload.code)
      || typeof payload.msg !== 'string' || payload.msg.trim().length === 0
      || payload.data != null) {
    throw new Error('knowledge denial must use a generic NOT_EXISTS/FORBIDDEN envelope')
  }
  return true
}

export function validateConsistencyCoverage(fixtures) {
  if (!Array.isArray(fixtures.consistencyRequiredActions)) {
    throw new Error('fixture manifest consistencyRequiredActions must be an array')
  }
  const destructiveActionIds = new Set(DESTRUCTIVE_FIXTURE_FIELDS.flatMap((field) =>
    (fixtures[field] || []).filter((fixture) => isExecutableDestructiveFixture(field, fixture))
      .map((fixture) => String(fixture.actionId))))
  const requireExactlyOne = (source, type, actionId) => {
    const check = fixtures.consistencyChecks.find((candidate) => candidate.type === type)
    const count = (check?.queries || [])
      .filter((query) => String(query.actionId) === String(actionId)).length
    if (count !== 1) {
      throw new Error(`${source} actionId ${actionId} must be covered exactly once by ${type}`)
    }
  }
  const reversalIds = (fixtures.reversalActions || []).map((fixture) => String(fixture.actionId))
  if (new Set(reversalIds).size !== reversalIds.length) {
    throw new Error('reversalActions actionId values must be unique')
  }
  for (const actionId of reversalIds) {
    requireExactlyOne('reversalActions', 'stock_balance', actionId)
    requireExactlyOne('reversalActions', 'reversal_link', actionId)
  }
  for (const fixture of fixtures.acceptanceDrafts || []) {
    if (!isExecutableDestructiveFixture('acceptanceDrafts', fixture)) continue
    requireExactlyOne('acceptanceDrafts', 'acceptance_capacity', fixture.actionId)
  }
  for (const fixture of fixtures.inboundDraftIds || []) {
    requireExactlyOne('inboundDraftIds', 'duplicate_count', fixture.actionId)
  }
  const declared = new Set()
  for (const requirement of fixtures.consistencyRequiredActions) {
    const key = `${requirement?.type}:${String(requirement?.actionId)}`
    if (!['stock_balance', 'acceptance_capacity', 'duplicate_count'].includes(requirement?.type)
        || !destructiveActionIds.has(String(requirement.actionId)) || declared.has(key)) {
      throw new Error('consistencyRequiredActions must uniquely reference a destructive action/type')
    }
    declared.add(key)
    requireExactlyOne('consistencyRequiredActions', requirement.type, requirement.actionId)
  }
  return fixtures.consistencyRequiredActions
}

export function requiredConsistencyTypesForAction(fixtures, actionId, includeReversal = false) {
  const types = (fixtures.consistencyRequiredActions || [])
    .filter((requirement) => String(requirement.actionId) === String(actionId))
    .map((requirement) => requirement.type)
  if (includeReversal && (fixtures.reversalActions || [])
    .some((fixture) => String(fixture.actionId) === String(actionId))) {
    types.push('stock_balance', 'reversal_link')
  }
  if ((fixtures.acceptanceDrafts || [])
    .some((fixture) => isExecutableDestructiveFixture('acceptanceDrafts', fixture)
      && String(fixture.actionId) === String(actionId))) {
    types.push('acceptance_capacity')
  }
  if ((fixtures.inboundDraftIds || [])
    .some((fixture) => String(fixture.actionId) === String(actionId))) {
    types.push('duplicate_count')
  }
  return [...new Set(types)]
}

export function validateDestructiveFixtures(fixtures, accounts, targetVus, runId) {
  validateDestructiveScope(fixtures, runId)
  if (fixtures.tenantId !== accounts[0]?.tenantId) {
    throw new Error('fixture tenant does not match participant tenant')
  }
  const selectedAccounts = accounts.slice(0, targetVus)
  const selectedUsernames = new Set(selectedAccounts.map((account) => account.username))
  const requiredFields = new Set(selectedAccounts.flatMap((account) =>
    destructiveActionsForRole(account.roleCode).map((action) => WRITE_FIXTURE_FIELDS[action])))
  for (const field of requiredFields) {
    const found = (fixtures[field] || []).some((fixture) =>
      isExecutableDestructiveFixture(field, fixture)
      && selectedUsernames.has(fixture?.ownerUsername)
      && fixture.runId === runId
      && fixture.tenantId === fixtures.tenantId
      && fixture.projectPool === 'isolated-destructive')
    if (!found) {
      throw new Error(`missing owned destructive fixture ${field} for selected accounts`)
    }
  }
  for (const field of Object.values(WRITE_FIXTURE_FIELDS)) {
    for (const fixture of fixtures[field] || []) {
      if (fixture.runId !== runId || fixture.tenantId !== fixtures.tenantId
          || fixture.projectPool !== 'isolated-destructive' || !fixture.ownerUsername) {
        throw new Error(`${field} must be owner-bound isolated-destructive fixtures`)
      }
      validateDestructiveServerRead(field, fixture)
    }
  }
  for (const field of ['reversalActions']) {
    for (const value of fixtures[field]) {
      if (value.runId !== runId || value.tenantId !== fixtures.tenantId
          || value.projectPool !== 'isolated-destructive' || !value.ownerUsername) {
        throw new Error(`${field} must be owner-bound isolated-destructive fixtures`)
      }
      const expectedPath = value.type === 'product_inbound'
        ? '/project/product-inbound/get' : '/project/product-outbound/get'
      validateDestructiveServerRead(field, value, expectedPath)
    }
  }
  return fixtures
}

function validateDestructiveScope(fixtures, runId) {
  if (fixtures.runId !== runId) {
    throw new Error('fixture manifest runId must equal TRIAL_RUN_ID')
  }
  const touchedProjects = new Set((fixtures.touchedProjectIds || []).map(String))
  const touchedActions = new Set((fixtures.touchedActionIds || []).map(String))
  for (const field of DESTRUCTIVE_FIXTURE_FIELDS) {
    for (const fixture of fixtures[field] || []) {
      if (!isExecutableDestructiveFixture(field, fixture)) continue
      if (!fixture || typeof fixture !== 'object' || fixture.runId !== runId) {
        throw new Error(`${field} runId must equal fixture manifest runId`)
      }
      if (!touchedProjects.has(String(fixture.projectId))) {
        throw new Error(`${field} projectId must belong to touchedProjectIds`)
      }
      if (!touchedActions.has(String(fixture.actionId))) {
        throw new Error(`${field} actionId must belong to touchedActionIds`)
      }
      if (!Number.isInteger(fixture.ownerUserId) || fixture.ownerUserId <= 0) {
        throw new Error(`${field} ownerUserId must be a positive integer`)
      }
      validateDestructiveResultRead(field, fixture)
    }
  }
}

function validateDestructiveServerRead(field, fixture, expectedPath = DESTRUCTIVE_READ_PATHS[field]) {
  const contract = DESTRUCTIVE_SERVER_READ_CONTRACTS[field]
  if (!expectedPath || fixture.serverRead?.path !== expectedPath
      || !fixture.serverRead.params || !fixture.serverRead.fields
      || (fixture.serverRead.method != null && fixture.serverRead.method !== 'GET')
      || fixture.serverRead.body != null) {
    throw new Error(`${field} requires owner read-only GET without a body at ${expectedPath}`)
  }
  if (!contract || fixture.serverRead.scopeProof !== contract.scopeProof) {
    throw new Error(`${field}.serverRead.scopeProof must equal ${contract?.scopeProof}`)
  }
  const requiredFields = [...contract.requiredFields,
    ...(contract.scopeProof === 'metadata' ? OWNERSHIP_FIELD_NAMES : [])]
  for (const name of requiredFields) {
    if (!isIdentifierScalar(fixture[name]) || typeof fixture.serverRead.fields[name] !== 'string'
        || fixture.serverRead.fields[name].length === 0) {
      throw new Error(`${field}.serverRead.fields.${name} is required`)
    }
  }
}

function validateDestructiveResultRead(field, fixture) {
  const resultRead = fixture.resultRead
  const expectedType = expectedResponseType(field)
  const expectedPath = expectedResultPath(field, fixture)
  if (fixture.responseType !== expectedType || !resultRead
      || resultRead.path !== expectedPath || !resultRead.fields
      || (resultRead.method != null && resultRead.method !== 'GET') || resultRead.body != null
      || resultRead.expectations != null) {
    throw new Error(`${field} requires ${expectedType} response and authoritative result GET at ${expectedPath}`)
  }
  if ((expectedType === 'id' && resultRead.idFromResponse !== true)
      || (expectedType === 'boolean' && (!resultRead.params || resultRead.idFromResponse === true))) {
    throw new Error(`${field}.resultRead must bind the real ${expectedType} response`)
  }
  for (const name of DESTRUCTIVE_RESULT_REQUIRED_FIELDS[field] || []) {
    if (typeof resultRead.fields[name] !== 'string' || resultRead.fields[name].length === 0) {
      throw new Error(`${field}.resultRead.fields.${name} is required`)
    }
  }
}

export function validateServerFixtureOwnership(fixture, serverData, account) {
  if (!account || !sameIdentifier(account.userId, fixture.ownerUserId)
      || account.username !== fixture.ownerUsername
      || !sameIdentifier(account.tenantId, fixture.tenantId)) {
    throw new Error(`destructive owner account mismatch: ${fixture.id ?? fixture.taskId}`)
  }
  if (!serverData || typeof serverData !== 'object') {
    throw new Error(`destructive server entity does not exist: ${fixture.id ?? fixture.taskId}`)
  }
  for (const [name, path] of Object.entries(fixture.serverRead.fields)) {
    const expected = fixture[name]
    const actual = valueAtPath(serverData, path)
    if (!isIdentifierScalar(expected) || !isIdentifierScalar(actual)) {
      throw new Error(`destructive server entity ${name} is missing: ${fixture.id ?? fixture.taskId}`)
    }
    if (String(actual) !== String(fixture[name])) {
      throw new Error(`destructive server entity ${name} mismatch: ${fixture.id ?? fixture.taskId}`)
    }
  }
  return true
}

export function buildDestructiveRequestTarget(action, fixture) {
  if (action === 'work_report_create') {
    return { method: 'POST', path: '/project/mobile/work-report/create', params: {},
      payload: fixture.payload }
  }
  if (action === 'handover_review') {
    return { method: 'POST', path: '/project/mobile/process-handover/approve', params: {},
      payload: { ...fixture.payload, id: fixture.payload?.id ?? fixture.id } }
  }
  if (action === 'acceptance_create') {
    return { method: 'POST', path: '/project/mobile/acceptance-record/create', params: {},
      payload: fixture.payload }
  }
  if (action === 'inbound_confirm') {
    return { method: 'POST', path: '/project/mobile/product-inbound/confirm',
      params: { id: fixture.id }, payload: null }
  }
  if (action === 'outbound_confirm') {
    return { method: 'POST', path: '/project/product-outbound/confirm',
      params: { id: fixture.id }, payload: null }
  }
  if (action === 'approval_decide') {
    return { method: 'PUT', path: '/project/approval/task/approve', params: {},
      payload: { ...fixture.payload, id: fixture.payload?.id ?? fixture.taskId,
        reason: fixture.payload?.reason ?? `trial ${fixture.runId}` } }
  }
  throw new Error(`unsupported destructive action: ${action}`)
}

export function validateDestructiveRequestTarget(fixture, requestTarget, serverData) {
  if (!requestTarget || typeof requestTarget.method !== 'string'
      || typeof requestTarget.path !== 'string' || !requestTarget.path.startsWith('/project/')
      || !requestTarget.params || !Object.hasOwn(requestTarget, 'payload')) {
    throw new Error('destructive request target requires method/path/params/payload metadata')
  }
  const contract = DESTRUCTIVE_REQUEST_CONTRACTS[requestTarget.path]
  if (!contract || requestTarget.method !== contract.method) {
    throw new Error(`unsupported destructive request target: ${requestTarget.method} ${requestTarget.path}`)
  }
  const covered = new Set()
  const assertBinding = (requestPath, fixtureField) => {
    covered.add(requestPath)
    const requestValue = valueAtPath(requestTarget, requestPath)
    const fixtureValue = fixture[fixtureField]
    const serverPath = fixture.serverRead?.fields?.[fixtureField]
    const serverValue = valueAtPath(serverData, serverPath)
    if (!sameIdentifier(requestValue, fixtureValue)
        || !sameIdentifier(serverValue, fixtureValue)) {
      throw new Error(`destructive request target ${fixtureField} mismatch: ${fixture.actionId}`)
    }
  }
  for (const [requestPath, fixtureField] of contract.bindings) {
    assertBinding(requestPath, fixtureField)
  }
  for (const container of ['params', 'payload']) {
    if (!requestTarget[container] || typeof requestTarget[container] !== 'object') {
      continue
    }
    for (const field of ['id', 'projectId', 'actionId']) {
      const requestPath = `${container}.${field}`
      if (Object.hasOwn(requestTarget[container], field) && !covered.has(requestPath)) {
        assertBinding(requestPath, field)
      }
    }
  }
  return requestTarget
}

export function executeDestructiveRequest(fixture, serverData, requestTarget, account, request) {
  validateServerFixtureOwnership(fixture, serverData, account)
  validateDestructiveRequestTarget(fixture, requestTarget, serverData)
  return request()
}

export function evaluateDeniedEnvelope(status, payload, rawBody) {
  const transportDenied = [200, 403, 404].includes(status)
  let parsedBody = null
  try {
    parsedBody = typeof rawBody === 'string' ? JSON.parse(rawBody) : null
  } catch {
    parsedBody = null
  }
  const envelope = Boolean(payload && typeof payload === 'object' && !Array.isArray(payload)
    && parsedBody && typeof parsedBody === 'object' && !Array.isArray(parsedBody))
  const keys = envelope ? Object.keys(parsedBody) : []
  const standardKeys = new Set(['code', 'msg', 'data'])
  const validCodes = new Set(Object.values(CANARY_DENY_CONTRACTS).flat())
  const validCode = Number.isInteger(parsedBody?.code) && validCodes.has(parsedBody.code)
  const validMessage = typeof parsedBody?.msg === 'string'
    && parsedBody.msg.trim().length > 0 && parsedBody.msg.length <= 256
  const matchingPayload = envelope && payload.code === parsedBody.code
    && payload.msg === parsedBody.msg && payload.data === parsedBody.data
  const standardEnvelope = matchingPayload && validCode && validMessage
    && keys.length === standardKeys.size
    && keys.every((key) => standardKeys.has(key))
    && [...standardKeys].every((key) => Object.hasOwn(parsedBody, key))
  const disclosedNoData = standardEnvelope && parsedBody.data === null
  const denied = transportDenied && validCode
  return { denied, disclosedNoData, safe: denied && disclosedNoData }
}

export function validateCanaryDeniedResponse(canary, result) {
  const allowedCodes = CANARY_DENY_CONTRACTS[canary?.path]
  if (!allowedCodes) {
    throw new Error(`permission canary has no deny code contract: ${canary?.path}`)
  }
  const evaluated = evaluateDeniedEnvelope(result?.status ?? result?.response?.status, result?.payload,
    result?.response?.body)
  if (!evaluated.safe || !allowedCodes.includes(result?.payload?.code)) {
    throw new Error(`permission canary deny code does not match interface: ${canary.path}`)
  }
  return true
}

export function restoreCanaryTargets(canaries, canaryVerifiers, requestRestore, recordFailure) {
  const failures = []
  for (const canary of canaries) {
    const verifier = canaryVerifiers?.[canary.verifierUsername]
    let result = null
    try {
      if (!verifier) {
        throw new Error('missing verifier session')
      }
      result = requestRestore(canary, verifier, canaryRequestSpec(canary))
      if (!result?.ok) {
        throw new Error(`target does not exist (status ${result?.response?.status ?? 'unknown'})`)
      }
      validateCanaryTarget(canary, verifier.account, result.payload?.data)
    } catch (error) {
      const failure = `${canary.type}: ${error.message}`
      failures.push(failure)
      recordFailure?.({ canary, verifier, error: new Error(failure), response: result?.response })
    }
  }
  return failures
}

export function throwTeardownFailures(failures) {
  if (failures.length > 0) {
    throw new Error(failures.join('; '))
  }
}

export function orchestrateTeardown(reversals, runReversal, restoreCanaries) {
  const failures = []
  try {
    for (const fixture of reversals) {
      try {
        runReversal(fixture)
      } catch (error) {
        failures.push(`${fixture.actionId}: ${error.message}`)
      }
    }
  } finally {
    try {
      failures.push(...(restoreCanaries() || []))
    } catch (error) {
      failures.push(`canary restore: ${error.message}`)
    }
  }
  return failures
}

export function validateDestructiveResponse(fixture, responseData) {
  if (fixture.responseType === 'id') {
    if (!Number.isInteger(responseData) || responseData <= 0) {
      throw new Error(`destructive Long response is invalid: ${fixture.actionId}`)
    }
    return responseData
  }
  if (fixture.responseType === 'boolean') {
    if (responseData !== true) {
      throw new Error(`destructive Boolean response is invalid: ${fixture.actionId}`)
    }
    return responseData
  }
  throw new Error(`unsupported destructive response type: ${fixture.responseType}`)
}

export function buildDestructiveResultRead(fixture, responseData) {
  validateDestructiveResponse(fixture, responseData)
  const params = fixture.resultRead.idFromResponse
    ? { id: responseData } : { ...fixture.resultRead.params }
  return { method: 'GET', path: fixture.resultRead.path, params, payload: null }
}

export function validateDestructiveResultScope(fixture, responseData, serverData) {
  validateDestructiveResponse(fixture, responseData)
  if (!serverData || typeof serverData !== 'object') {
    throw new Error(`destructive response data is missing: ${fixture.actionId}`)
  }
  let entityId = fixture.taskId ?? fixture.id ?? null
  for (const [name, path] of Object.entries(fixture.resultRead.fields)) {
    const expected = name === 'id' && fixture.resultRead.idFromResponse
      ? responseData : fixture[name]
    const actual = valueAtPath(serverData, path)
    if (!sameIdentifier(actual, expected)) {
      throw new Error(`destructive result ${name} mismatch: ${fixture.actionId}`)
    }
    if (name === 'id' || name === 'taskId') {
      entityId = actual
    }
  }
  const field = fixture.type ? 'reversalActions'
    : Object.entries(DESTRUCTIVE_RESULT_PATHS)
      .find(([, path]) => path === fixture.resultRead.path)?.[0]
  if (!matchesExpectations(serverData, fixedResultStateContract(field))) {
    throw new Error(`destructive result expectations failed: ${fixture.actionId}`)
  }
  return {
    projectId: String(fixture.projectId),
    actionId: String(fixture.actionId),
    entityId: String(entityId)
  }
}

export function analyzeFailLoudSummary(data, expectedGates) {
  const metrics = data?.metrics || {}
  const missingGates = []
  const criticalCounts = {}
  for (const gate of expectedGates) {
    const countMetric = metrics[`trial_critical_failures{gate:${gate}}`]
    const rateMetric = metrics[`trial_critical_failure_rate{gate:${gate}}`]
    const count = Number(countMetric?.values?.count)
    const samples = Number(rateMetric?.values?.passes) + Number(rateMetric?.values?.fails)
    criticalCounts[gate] = Number.isFinite(count) ? count : null
    if (!Number.isFinite(count)
        || countMetric?.thresholds?.['count==0'] == null
        || rateMetric?.thresholds?.['rate==0'] == null
        || !Number.isFinite(samples) || samples <= 0) {
      missingGates.push(gate)
    }
  }
  const failedThresholds = Object.entries(metrics).flatMap(([name, metric]) =>
    Object.entries(metric.thresholds || {})
      .filter(([, threshold]) => threshold.ok === false)
      .map(([threshold]) => `${name}:${threshold}`))
  const failedGates = Object.entries(criticalCounts)
    .filter(([, count]) => Number(count) > 0).map(([gate]) => gate)
  return {
    criticalCounts,
    missingGates,
    missingGateCount: missingGates.length,
    failedGates,
    failedThresholds
  }
}

export function destructiveFixtureEntries(fixtures) {
  const entries = Object.values(WRITE_FIXTURE_FIELDS).flatMap((field) =>
    fixtures[field].filter((fixture) => isExecutableDestructiveFixture(field, fixture))
      .map((fixture) => ({ field, fixture })))
  return entries.concat(fixtures.reversalActions.map((fixture) => ({
    field: 'reversalActions', fixture
  })))
}
