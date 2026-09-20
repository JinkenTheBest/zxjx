import { createHash } from 'node:crypto'

import { resolveTemplate } from './api-client.mjs'
import { resolveMenuAncestorClosure } from './menu-closure.mjs'
import { executeProcessChain } from './process-chain.mjs'
import { redactProvisioningData } from './store.mjs'

const MAX_PAGE_REQUESTS = 100
const WORKFLOW_OBSERVE_DELAY_MS = 10

function delay(milliseconds) {
  return new Promise((resolve) => setTimeout(resolve, milliseconds))
}

function valueAt(source, path) {
  if (path === '' || path === '$') return source
  return String(path).split('.').reduce((value, part) => value?.[part], source)
}

function authoritativeId(value, idPath, label) {
  const id = (typeof value === 'string' || typeof value === 'number')
    ? value : valueAt(value, idPath)
  if ((typeof id !== 'string' && typeof id !== 'number') || String(id).trim() === '') {
    throw new Error(`${label} did not return an authoritative id`)
  }
  if (typeof id === 'number' && (!Number.isSafeInteger(id) || id <= 0)) {
    throw new Error(`${label} returned an invalid authoritative id`)
  }
  return id
}

function expectedMatchValue(specification, context) {
  if (typeof specification !== 'string') return specification
  if (specification.includes('${')) return resolveTemplate(specification, context, {})
  const contextual = valueAt(context, specification)
  return contextual === undefined ? specification : contextual
}

export function numericMatchValue(value, label) {
  if (typeof value !== 'number' && typeof value !== 'string') {
    throw new Error(`${label} must be numeric`)
  }
  const text = String(value).trim()
  if (!/^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(text)) {
    throw new Error(`${label} must be numeric`)
  }
  const numeric = Number(text)
  if (!Number.isFinite(numeric)) throw new Error(`${label} must be finite`)
  return numeric
}

export function dateMatchValue(value, label) {
  let year
  let month
  let day
  if (Array.isArray(value)) {
    if (value.length !== 3 || !value.every(Number.isSafeInteger)) {
      throw new Error(`${label} must be a LocalDate array or ISO date`)
    }
    ;[year, month, day] = value
  } else if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)) {
    ;[year, month, day] = value.split('-').map(Number)
  } else {
    throw new Error(`${label} must be a LocalDate array or ISO date`)
  }
  const leap = year % 4 === 0 && (year % 100 !== 0 || year % 400 === 0)
  const monthDays = [31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31]
  if (year < 1 || year > 9999 || month < 1 || month > 12
      || day < 1 || day > monthDays[month - 1]) {
    throw new Error(`${label} must be a valid calendar date`)
  }
  return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
}

function normalizedSet(value, label) {
  if (!Array.isArray(value)) throw new Error(`${label} must be an array`)
  const values = value.map((item) => {
    if (!['string', 'number', 'boolean'].includes(typeof item)
        || (typeof item === 'number' && !Number.isFinite(item))) {
      throw new Error(`${label} values must be scalar`)
    }
    return item
  })
  const keys = values.map(String)
  if (new Set(keys).size !== keys.length) throw new Error(`${label} contains duplicates`)
  return values.sort((left, right) => String(left).localeCompare(String(right)))
}

function operationEvidence(value, operation, label, context) {
  const evidence = {}
  const nullable = new Set(operation.allowNullEvidenceFields || [])
  const dateFields = new Set(Object.keys(operation.dateEvidenceMatches || {}))
  for (const [name, path] of Object.entries(operation.evidenceFields || {})) {
    const fieldValue = valueAt(value, path)
    const exactMatch = operation.evidenceMatches?.[name]
    const allowsExactArray = Array.isArray(exactMatch)
    if (fieldValue === null && nullable.has(name)) {
      evidence[name] = null
      continue
    }
    if (Array.isArray(fieldValue) && dateFields.has(name)) {
      evidence[name] = fieldValue
      continue
    }
    if (fieldValue === undefined || fieldValue === null
        || (!allowsExactArray && !['string', 'number', 'boolean'].includes(typeof fieldValue))
        || (typeof fieldValue === 'number' && !Number.isFinite(fieldValue))) {
      throw new Error(`${label} evidence ${name} must be scalar`)
    }
    evidence[name] = fieldValue
  }
  for (const [name, path] of Object.entries(operation.setEvidenceFields || {})) {
    evidence[name] = normalizedSet(valueAt(value, path), `${label} evidence ${name}`)
  }
  for (const [name, expected] of Object.entries(operation.evidenceMatches || {})) {
    const expectedValue = expectedMatchValue(expected, context)
    const matches = Array.isArray(expectedValue)
      ? JSON.stringify(stableValue(evidence[name])) === JSON.stringify(stableValue(expectedValue))
      : String(evidence[name]) === String(expectedValue)
    if (!matches) {
      throw new Error(`${label} evidence ${name} does not match planned value`)
    }
  }
  for (const [name, expected] of Object.entries(operation.numericEvidenceMatches || {})) {
    const expectedValue = expectedMatchValue(expected, context)
    if (numericMatchValue(evidence[name], `${label} numeric evidence ${name}`)
        !== numericMatchValue(expectedValue, `${label} planned numeric evidence ${name}`)) {
      throw new Error(`${label} numeric evidence ${name} does not match planned value`)
    }
  }
  for (const [name, expected] of Object.entries(operation.dateEvidenceMatches || {})) {
    const expectedValue = expectedMatchValue(expected, context)
    if (dateMatchValue(evidence[name], `${label} date evidence ${name}`)
        !== dateMatchValue(expectedValue, `${label} planned date evidence ${name}`)) {
      throw new Error(`${label} date evidence ${name} does not match planned value`)
    }
  }
  for (const [name, expected] of Object.entries(operation.setEvidenceMatches || {})) {
    const expectedValues = normalizedSet(resolveTemplate(expected, context, {}),
      `${label} expected ${name}`)
    if (JSON.stringify(evidence[name].map(String)) !== JSON.stringify(expectedValues.map(String))) {
      throw new Error(`${label} evidence ${name} does not match planned set`)
    }
  }
  return evidence
}

function reconcileObservationEvidence(value, observer, label, context) {
  if ((value === null || value === undefined) && observer.allowAbsent === true) {
    return { absent: true }
  }
  return operationEvidence(value, observer, label, context)
}

async function resolveOperationSet(api, resolver, context, label) {
  const value = await api.request(resolver.source, context)
  const rows = responseRows(value, resolver.source, `${label} source`)
  const expectedIds = normalizedSet(resolveTemplate(resolver.expectedIdsTemplate,
    context, {}), `${label} expected menu ids`)
  const selectedIds = resolveMenuAncestorClosure(rows.map((row) => ({
    id: valueAt(row, resolver.idPath), parentId: valueAt(row, resolver.parentIdPath)
  })), expectedIds, label)
  if (resolver.rejectCompleteSource && selectedIds.length === rows.length) {
    throw new Error(`${label} resolved an all-menu grant`)
  }
  return { [resolver.target]: selectedIds }
}

function responseRows(value, operation, label) {
  const rows = Array.isArray(value) ? value
    : operation.listPath ? valueAt(value, operation.listPath.replace(/^data\./, '')) : value
  if (!Array.isArray(rows)) throw new Error(`${label} did not return an array`)
  return rows
}

function lookupRows(value, operation, label, context = {}) {
  let rows = Array.isArray(value) ? value
    : operation.listPath ? valueAt(value, operation.listPath.replace(/^data\./, '')) : value
  if (!Array.isArray(rows)) throw new Error(`${label} lookup did not return an array`)
  if (operation.matchFields) {
    rows = rows.filter((row) => Object.entries(operation.matchFields).every(
      ([responsePath, expectedPath]) => String(valueAt(row, responsePath))
        === String(expectedMatchValue(expectedPath, context))))
  }
  if (rows.length > 1) throw new Error(`${label} lookup returned multiple matches`)
  return rows
}

function pageRows(value, operation, label) {
  if (Array.isArray(value)) return value
  const listPath = operation.listPath.replace(/^data\./, '')
  const rows = valueAt(value, listPath)
  if (!Array.isArray(rows)) throw new Error(`${label} page did not return an array`)
  return rows
}

function pageTotal(value, operation, label) {
  if (Array.isArray(value)) return undefined
  const totalPath = (operation.totalPath || 'total').replace(/^data\./, '')
  const total = valueAt(value, totalPath)
  if (total === undefined || total === null) return undefined
  if (!Number.isSafeInteger(total) || total < 0) {
    throw new Error(`${label} page total must be a non-negative safe integer`)
  }
  return total
}

function pagination(operation) {
  const { pageNo, pageSize } = operation.queryTemplate || {}
  return operation.paginate === true && operation.method === 'GET'
    && typeof operation.listPath === 'string'
    && Number.isSafeInteger(pageNo) && pageNo > 0
    && Number.isSafeInteger(pageSize) && pageSize > 0
    ? { pageNo, pageSize, maxPages: operation.maxPages || MAX_PAGE_REQUESTS } : undefined
}

function hasSafeNaturalKeyLookup(operation) {
  const queryKeys = Object.keys(operation?.queryTemplate || {})
    .filter((key) => !['pageNo', 'pageSize'].includes(key))
  return operation?.method === 'GET' && typeof operation.idPath === 'string'
    && (queryKeys.length > 0 || Object.keys(operation.matchFields || {}).length > 0)
}

async function scanLookup(api, operation, context, label) {
  const paging = pagination(operation)
  if (!paging) return { value: await api.request(operation, context), paged: false }
  const rows = []
  const pageFingerprints = new Set()
  const rowIds = new Set()
  let declaredTotal
  let totalPresence
  for (let offset = 0; offset < paging.maxPages; offset += 1) {
    const pageNo = paging.pageNo + offset
    const pageOperation = { ...operation,
      queryTemplate: { ...operation.queryTemplate, pageNo } }
    const value = await api.request(pageOperation, context)
    const currentRows = pageRows(value, operation, label)
    if (currentRows.length > paging.pageSize) {
      throw new Error(`${label} page ${pageNo} exceeded pageSize ${paging.pageSize}`)
    }
    const pageFingerprint = sha256(currentRows)
    if (pageFingerprints.has(pageFingerprint)) {
      throw new Error(`${label} returned repeated page content at page ${pageNo}`)
    }
    pageFingerprints.add(pageFingerprint)
    for (const row of currentRows) {
      const rowId = String(authoritativeId(row, operation.idPath,
        `${label} page ${pageNo} row`))
      if (rowIds.has(rowId)) {
        throw new Error(`${label} returned duplicate row id ${rowId} across pages`)
      }
      rowIds.add(rowId)
    }
    const currentTotal = pageTotal(value, operation, label)
    if (currentTotal !== undefined) {
      if (totalPresence === false) {
        throw new Error(`${label} page total appeared after being omitted`)
      }
      totalPresence = true
      if (declaredTotal !== undefined && currentTotal !== declaredTotal) {
        throw new Error(`${label} page total changed during pagination`)
      }
      declaredTotal = currentTotal
    } else {
      if (totalPresence === true) {
        throw new Error(`${label} page total disappeared during pagination`)
      }
      totalPresence = false
    }
    rows.push(...currentRows)
    if (declaredTotal !== undefined) {
      if (rows.length > declaredTotal) {
        throw new Error(`${label} returned more rows than its declared total`)
      }
      if (rows.length === declaredTotal) return { value: rows, paged: true,
        orderedIds: [...rowIds], totalPresent: true, total: declaredTotal }
      if (currentRows.length < paging.pageSize) {
        throw new Error(`${label} ended before its declared total was collected`)
      }
    } else if (currentRows.length < paging.pageSize) {
      return { value: rows, paged: true, orderedIds: [...rowIds],
        totalPresent: false, total: undefined }
    }
  }
  throw new Error(`${label} pagination exceeded ${paging.maxPages} page budget`)
}

async function requestLookup(api, operation, context, label) {
  return (await scanLookup(api, operation, context, label)).value
}

function samePaginationSnapshot(first, second) {
  return first.paged && second.paged
    && first.totalPresent === second.totalPresent
    && first.total === second.total
    && JSON.stringify(first.orderedIds) === JSON.stringify(second.orderedIds)
}

function verifiedEvidence(value, operation, expectedId, label, context) {
  if (Array.isArray(value) || operation.listPath) {
    value = lookupRows(value, operation, `${label} verification`, context)[0]
  }
  if (!value || typeof value !== 'object' || Array.isArray(value)) {
    throw new Error(`${label} verification did not return an object`)
  }
  const verifiedId = authoritativeId(value, operation.idPath, `${label} verification`)
  if (String(verifiedId) !== String(expectedId)) {
    throw new Error(`${label} verification id mismatch`)
  }
  const evidence = {}
  const nullable = new Set(operation.allowNullEvidenceFields || [])
  const dateFields = new Set(Object.keys(operation.dateEvidenceMatches || {}))
  for (const [name, path] of Object.entries(operation.evidenceFields || {})) {
    const fieldValue = valueAt(value, path)
    if (fieldValue === null && nullable.has(name)) {
      evidence[name] = null
      continue
    }
    if (Array.isArray(fieldValue) && dateFields.has(name)) {
      evidence[name] = fieldValue
      continue
    }
    if (fieldValue === undefined || fieldValue === null
        || (typeof fieldValue === 'string' && fieldValue.trim() === '')) {
      throw new Error(`${label} verification evidence ${name} is missing`)
    }
    if (!['string', 'number', 'boolean'].includes(typeof fieldValue)
        || (typeof fieldValue === 'number' && !Number.isFinite(fieldValue))) {
      throw new Error(`${label} verification evidence ${name} must be scalar`)
    }
    evidence[name] = fieldValue
  }
  for (const [name, path] of Object.entries(operation.setEvidenceFields || {})) {
    evidence[name] = normalizedSet(valueAt(value, path),
      `${label} verification evidence ${name}`)
  }
  for (const [name, template] of Object.entries(operation.evidenceContext || {})) {
    const fieldValue = resolveTemplate(template, context, {})
    if (fieldValue === undefined || fieldValue === null
        || (typeof fieldValue === 'string' && fieldValue.trim() === '')
        || !['string', 'number', 'boolean'].includes(typeof fieldValue)
        || (typeof fieldValue === 'number' && !Number.isFinite(fieldValue))) {
      throw new Error(`${label} verification context evidence ${name} must be scalar`)
    }
    evidence[name] = fieldValue
  }
  for (const [name, expectedSpecification] of Object.entries(operation.evidenceMatches || {})) {
    const expectedValues = (Array.isArray(expectedSpecification)
      ? expectedSpecification : [expectedSpecification])
      .map((value) => expectedMatchValue(value, context))
    if (!expectedValues.some((value) => String(evidence[name]) === String(value))) {
      throw new Error(`${label} verification evidence ${name} does not match planned value`)
    }
  }
  for (const [name, expectedSpecification] of
    Object.entries(operation.numericEvidenceMatches || {})) {
    const expected = expectedMatchValue(expectedSpecification, context)
    if (numericMatchValue(evidence[name], `${label} numeric evidence ${name}`)
        !== numericMatchValue(expected, `${label} planned numeric evidence ${name}`)) {
      throw new Error(`${label} numeric evidence ${name} does not match planned value`)
    }
  }
  for (const [name, expectedSpecification] of
    Object.entries(operation.dateEvidenceMatches || {})) {
    const expected = expectedMatchValue(expectedSpecification, context)
    if (dateMatchValue(evidence[name], `${label} date evidence ${name}`)
        !== dateMatchValue(expected, `${label} planned date evidence ${name}`)) {
      throw new Error(`${label} date evidence ${name} does not match planned value`)
    }
  }
  for (const [name, expected] of Object.entries(operation.setEvidenceMatches || {})) {
    const expectedValues = normalizedSet(resolveTemplate(expected, context, {}),
      `${label} verification expected ${name}`)
    if (JSON.stringify(evidence[name].map(String)) !== JSON.stringify(expectedValues.map(String))) {
      throw new Error(`${label} verification evidence ${name} does not match planned set`)
    }
  }
  return evidence
}

function hasCompleteVerification(resource, operation) {
  const evidence = resource?.verification
  if (!evidence || String(evidence.id) !== String(resource.id)) return false
  const nullable = new Set(operation?.allowNullEvidenceFields || [])
  const dateFields = new Set(Object.keys(operation?.dateEvidenceMatches || {}))
  return [...Object.keys(operation?.evidenceFields || {}),
    ...Object.keys(operation?.setEvidenceFields || {}),
    ...Object.keys(operation?.evidenceContext || {})].every((name) => {
    const value = evidence[name]
    if (name in (operation?.setEvidenceFields || {})) return Array.isArray(value)
    if (dateFields.has(name)) {
      try {
        dateMatchValue(value, `verification evidence ${name}`)
        return true
      } catch {
        return false
      }
    }
    return value === null ? nullable.has(name)
      : value !== undefined && ['string', 'number', 'boolean'].includes(typeof value)
  })
}

function stepEvidence(value, fields, label) {
  const evidence = {}
  for (const [name, path] of Object.entries(fields || {})) {
    const fieldValue = valueAt(value, path)
    if (fieldValue === undefined || fieldValue === null
        || !['string', 'number', 'boolean'].includes(typeof fieldValue)) {
      throw new Error(`${label} evidence ${name} must be scalar`)
    }
    evidence[name] = fieldValue
  }
  return evidence
}

function transitionMatches(value, condition, transition, context) {
  const pairs = Object.entries(condition).map(([responsePath, expected]) => {
    const observedValue = valueAt(value, responsePath)
    if (observedValue === undefined || observedValue === null
        || !['string', 'number', 'boolean'].includes(typeof observedValue)
        || (typeof observedValue === 'number' && !Number.isFinite(observedValue))) {
      throw new Error(`lifecycle transition ${transition.name} observed state is missing or non-scalar`)
    }
    const expectedValue = typeof expected === 'string' && expected.includes('${')
      ? resolveTemplate(expected, context, {}) : expected
    if (expectedValue === undefined || expectedValue === null
        || !['string', 'number', 'boolean'].includes(typeof expectedValue)
        || (typeof expectedValue === 'number' && !Number.isFinite(expectedValue))) {
      throw new Error(`lifecycle transition ${transition.name} expected value must resolve to a scalar`)
    }
    return [observedValue, expectedValue]
  })
  return pairs.every(([observedValue, expectedValue]) =>
    String(observedValue) === String(expectedValue))
}

function lifecycleState(value, transition, context) {
  if (transitionMatches(value, transition.completeWhen, transition, context)) return 'complete'
  if (transitionMatches(value, transition.startWhen, transition, context)) return 'start'
  return 'unknown'
}

function stableValue(value) {
  if (Array.isArray(value)) return value.map(stableValue)
  if (!value || typeof value !== 'object') return value
  return Object.fromEntries(Object.keys(value).sort()
    .map((key) => [key, stableValue(value[key])]))
}

function observationMatchesRequestedTarget(operation, context, evidence, env = process.env) {
  const bodyTemplate = operation.bodyTemplate
  if (!bodyTemplate || typeof bodyTemplate !== 'object' || Array.isArray(bodyTemplate)) return false
  const fields = Object.keys(evidence)
  if (!fields.some((name) => name !== 'id' && !name.endsWith('Id'))) return false
  return fields.every((name) => Object.hasOwn(bodyTemplate, name)
    && JSON.stringify(stableValue(evidence[name]))
      === JSON.stringify(stableValue(resolveTemplate(bodyTemplate[name], context, env))))
}

function sha256(value) {
  return createHash('sha256').update(JSON.stringify(stableValue(value))).digest('hex')
}

function executionActor(actor) {
  if (!actor || typeof actor !== 'object') return actor
  const { mobile: _profileMobile, ...identity } = actor
  return identity
}

function lifecycleFingerprints({ item, owner, submitter, tenantId, stageContract }) {
  return {
    contextFingerprint: sha256({ item, owner: executionActor(owner),
      submitter: executionActor(submitter), tenantId }),
    lifecycleFingerprint: sha256({
      transitions: stageContract.transitions,
      reconcile: stageContract.reconcile || []
    })
  }
}

function workflowFingerprints({ item, owner, tenantId, stageContract }) {
  return {
    contextFingerprint: sha256({ item, owner: executionActor(owner), tenantId }),
    workflowFingerprint: sha256({ workflow: stageContract.workflow,
      plannedWorkflow: item.workflow })
  }
}

function workflowIntentFingerprint(intent) {
  const { fingerprint: _fingerprint, attempt: _attempt, ...identity } = intent
  return sha256(identity)
}

function sameWorkflowIntent(intent) {
  return intent && intent.fingerprint === workflowIntentFingerprint(intent)
}

function creationFingerprints({ item, owner, submitter, tenantId, stageContract }) {
  return {
    contextFingerprint: sha256({ item, owner: executionActor(owner),
      submitter: executionActor(submitter), tenantId }),
    contractFingerprint: sha256(stageContract)
  }
}

function legacyExactNumericContract(value) {
  if (Array.isArray(value)) return value.map(legacyExactNumericContract)
  if (!value || typeof value !== 'object') return value
  const migrated = Object.fromEntries(Object.entries(value)
    .filter(([key]) => key !== 'numericEvidenceMatches')
    .map(([key, nested]) => [key, legacyExactNumericContract(nested)]))
  if (value.numericEvidenceMatches) {
    migrated.evidenceMatches = {
      ...(migrated.evidenceMatches || {}),
      ...legacyExactNumericContract(value.numericEvidenceMatches)
    }
  }
  return migrated
}

function compositeFingerprints({ item, owner, tenantId, stageContract }) {
  return {
    contextFingerprint: sha256({ item, owner: executionActor(owner), tenantId }),
    compositeFingerprint: sha256({ steps: stageContract.steps,
      resultStep: stageContract.resultStep, resultIdPath: stageContract.resultIdPath,
      verify: stageContract.verify })
  }
}

function compositeIntentFingerprint(intent) {
  const { fingerprint: _fingerprint, attempt: _attempt, ...identity } = intent
  return sha256(identity)
}

function sameCompositeIntent(intent) {
  return intent && intent.fingerprint === compositeIntentFingerprint(intent)
}

function assertUniqueResources(resources) {
  if (!Array.isArray(resources)) throw new Error('provisioning resources must be an array')
  const seen = new Set()
  for (const resource of resources) {
    const identity = `${resource?.stage}:${resource?.key}`
    if (seen.has(identity)) throw new Error(`duplicate provisioning resource ${identity}`)
    seen.add(identity)
  }
}

function replaceResource(resources, resource) {
  assertUniqueResources(resources)
  const priorIndex = resources.findIndex((entry) =>
    entry.stage === resource.stage && entry.key === resource.key)
  if (priorIndex >= 0) resources.splice(priorIndex, 1)
  resources.push(resource)
}

function stateDigest(runId, revision, previousDigest, resources) {
  return sha256({ version: 1, runId, revision, previousDigest, resources })
}

function stateMetadata(runId, revision, previousDigest, resources) {
  return { revision, previousDigest,
    stateDigest: stateDigest(runId, revision, previousDigest, resources) }
}

function validateStateRecord(record, label, runId) {
  if (!record) return null
  if (record.runId !== runId) throw new Error(`${label} runId does not match provisioning plan`)
  const hasProtocol = ['revision', 'previousDigest', 'stateDigest']
    .some((field) => record[field] !== undefined)
  if (!hasProtocol) return { ...record, legacy: true }
  if (!Number.isSafeInteger(record.revision) || record.revision <= 0
      || !(record.previousDigest === null
        || /^[a-f0-9]{64}$/.test(record.previousDigest || ''))
      || (record.revision === 1 && record.previousDigest !== null)
      || (record.revision > 1 && record.previousDigest === null)
      || !/^[a-f0-9]{64}$/.test(record.stateDigest || '')) {
    throw new Error(`${label} provisioning state metadata or previousDigest is invalid`)
  }
  assertUniqueResources(record.resources)
  if (record.stateDigest !== stateDigest(runId, record.revision,
    record.previousDigest, record.resources)) {
    throw new Error(`${label} provisioning state digest does not match its resources`)
  }
  return { ...record, legacy: false }
}

function safeStateAdvance(previousResources, nextResources) {
  assertUniqueResources(previousResources)
  assertUniqueResources(nextResources)
  const nextByIdentity = new Map(nextResources.map((resource) =>
    [`${resource.stage}:${resource.key}`, resource]))
  for (const previous of previousResources) {
    const next = nextByIdentity.get(`${previous.stage}:${previous.key}`)
    if (!next || next.created !== previous.created
        || next.cleanupMode !== previous.cleanupMode) return false
    if (previous.id !== undefined && String(next.id) !== String(previous.id)) return false
    if (previous.id === undefined && next.id !== undefined
        && previous.creationPending !== true && previous.compositePending !== true) {
      return false
    }
  }
  return nextResources.every((resource) => {
    const existed = previousResources.some((previous) =>
      previous.stage === resource.stage && previous.key === resource.key)
    return existed || resource.created !== true || resource.creationPending === true
      || resource.compositePending === true
  })
}

export class ProvisioningEngine {
  constructor({ api, store, contract, plan }) {
    this.api = api
    this.store = store
    this.contract = contract
    this.plan = plan
    this.planItems = new Map(Object.values(plan.stages || {})
      .flatMap((stage) => stage.items || []).map((item) => [item.key, item]))
    this.planItemStages = new Map(Object.entries(plan.stages || {})
      .flatMap(([stageName, stage]) => (stage.items || [])
        .map((item) => [item.key, stageName])))
  }

  #assertRequiredFacts(stageName, item, completed, resources) {
    if (stageName !== 'projectCompletion' || item.requiredFacts === undefined) return
    if (!Array.isArray(item.requiredFacts) || item.requiredFacts.length === 0) {
      throw new Error(`${stageName}:${item.key} required facts are invalid`)
    }
    if (item.runnable !== true) {
      const detail = (item.blockers || []).map((blocker) => blocker.reason).join('; ')
      throw new Error(`${stageName}:${item.key} is blocked: ${detail || 'same-project facts are incomplete'}`)
    }
    const projectResource = resources.find((resource) =>
      resource.stage === 'projects' && resource.key === item.projectKey)
    if (!projectResource || String(projectResource.verification?.id) !== String(projectResource.id)) {
      throw new Error(`${stageName}:${item.key} target project evidence is incomplete`)
    }
    const factNames = new Set()
    const factKeys = new Set()
    for (const fact of item.requiredFacts) {
      if (!fact || typeof fact.name !== 'string' || typeof fact.stage !== 'string'
          || fact.projectKey !== item.projectKey
          || !Number.isSafeInteger(fact.minimum) || fact.minimum <= 0
          || !Array.isArray(fact.keys) || !fact.evidenceFields
          || fact.evidenceFields.projectId !== 'projectId'
          || (fact.acceptedStatuses !== undefined
            && fact.evidenceFields.status !== 'status')) {
        throw new Error(`${stageName}:${item.key} required fact declaration is invalid`)
      }
      if (factNames.has(fact.name)) {
        throw new Error(`${stageName}:${item.key} required fact ${fact.name} is duplicated`)
      }
      factNames.add(fact.name)
      if (fact.keys.length < fact.minimum) {
        throw new Error(`${stageName}:${item.key} ${fact.name} requires ${fact.minimum} same-project facts`)
      }
      for (const key of fact.keys) {
        if (factKeys.has(key)) {
          throw new Error(`${stageName}:${item.key} fact ${key} is reused`)
        }
        factKeys.add(key)
        const planned = this.planItems.get(key)
        if (!planned || this.planItemStages.get(key) !== fact.stage
            || planned.projectKey !== item.projectKey) {
          throw new Error(`${stageName}:${item.key} ${fact.name} fact ${key} must belong to the same project`)
        }
        const checkpointKey = `${fact.stage}:${key}`
        const completedFact = completed[checkpointKey]
        const resource = resources.find((candidate) =>
          candidate.stage === fact.stage && candidate.key === key)
        if (!completedFact || !resource
            || String(completedFact.id) !== String(resource.id)
            || String(resource.verification?.id) !== String(resource.id)) {
          throw new Error(`${stageName}:${item.key} ${fact.name} fact ${key} is not checkpointed`)
        }
        if (String(resource.verification.projectId) !== String(projectResource.id)) {
          throw new Error(`${stageName}:${item.key} ${fact.name} fact ${key} must reference the same project`)
        }
        if (fact.acceptedStatuses !== undefined) {
          const status = resource.verification.status
          if (!Array.isArray(fact.acceptedStatuses) || fact.acceptedStatuses.length === 0
              || !['string', 'number'].includes(typeof status) || String(status).trim() === '') {
            throw new Error(`${stageName}:${item.key} ${fact.name} fact ${key} status is missing`)
          }
          if (!fact.acceptedStatuses.map(String).includes(String(status))) {
            throw new Error(`${stageName}:${item.key} ${fact.name} fact ${key} status is not accepted`)
          }
        }
      }
    }
  }

  #assertCompletionTenantContext(stageName, item, tenantId, resources) {
    if (stageName !== 'projectCompletion' || !item.tenantKey) return
    const projectResource = resources.find((resource) =>
      resource.stage === 'projects' && resource.key === item.projectKey)
    if (!projectResource) return
    if (tenantId == null || projectResource.tenantId == null
        || String(tenantId) !== String(projectResource.tenantId)) {
      throw new Error(`${stageName}:${item.key} execution tenant does not match source project tenant context`)
    }
  }

  #completedOutsideSelectedRange(resource, completed) {
    if (this.plan.order.includes(resource.stage)) return false
    const entry = completed[`${resource.stage}:${resource.key}`]
    return entry && String(entry.id) === String(resource.id)
  }

  #assertLifecycleResumes(resources, resolved, completed) {
    for (const resource of resources) {
      if (resource.creationPending === true) continue
      const stageContract = this.contract.stages[resource.stage]
      const hasLifecycleFingerprint = resource.lifecycleFingerprint !== undefined
      if (!hasLifecycleFingerprint && stageContract?.mode !== 'lifecycle') continue
      const completedOutside = this.#completedOutsideSelectedRange(resource, completed)
      const stage = this.plan.stages[resource.stage]
      const item = stage?.items?.find((candidate) => candidate.key === resource.key)
      if (stageContract?.mode !== 'lifecycle' || !item
          || (!this.plan.order.includes(resource.stage) && !completedOutside)) {
        throw new Error(`${resource.stage}:${resource.key} pending lifecycle resource is missing from plan or contract`)
      }
      const owner = resource.ownerKey ? this.planItems.get(resource.ownerKey) : undefined
      const submitter = resource.submitterKey
        ? this.planItems.get(resource.submitterKey) : undefined
      if (resource.ownerKey && !owner) {
        throw new Error(`${resource.stage}:${resource.key} pending lifecycle owner is missing from plan`)
      }
      if (resource.submitterKey && !submitter) {
        throw new Error(`${resource.stage}:${resource.key} pending lifecycle submitter is missing from plan`)
      }
      const tenantResource = item.tenantKey ? resolved[item.tenantKey] : undefined
      if (item.tenantKey && !tenantResource) {
        throw new Error(`${resource.stage}:${resource.key} pending lifecycle tenant is missing from checkpoint`)
      }
      const tenantId = tenantResource
        ? authoritativeId(tenantResource, 'id',
          `${resource.stage}:${resource.key} pending lifecycle tenant`) : undefined
      if (typeof resource.created !== 'boolean'
          || !['api', 'environment'].includes(resource.cleanupMode)) {
        throw new Error(`${resource.stage}:${resource.key} pending lifecycle resource is invalid`)
      }
      authoritativeId(resource, 'id', `${resource.stage}:${resource.key} pending lifecycle`)
      const fingerprints = lifecycleFingerprints({ item, owner, submitter,
        tenantId, stageContract })
      if (resource.contextFingerprint !== fingerprints.contextFingerprint
          || resource.lifecycleFingerprint !== fingerprints.lifecycleFingerprint) {
        throw new Error(`${resource.stage}:${resource.key} pending lifecycle fingerprint mismatch`)
      }
    }
  }

  #assertWorkflowResumes(resources, resolved, completed) {
    for (const resource of resources) {
      if (resource.creationPending === true) continue
      const stageContract = this.contract.stages[resource.stage]
      const hasWorkflowState = resource.workflow !== undefined
        || resource.workflowPending === true || resource.workflowFingerprint !== undefined
      if (!hasWorkflowState && stageContract?.mode !== 'workflow') continue
      const completedOutside = this.#completedOutsideSelectedRange(resource, completed)
      const stage = this.plan.stages[resource.stage]
      const item = stage?.items?.find((candidate) => candidate.key === resource.key)
      if (stageContract?.mode !== 'workflow' || !item?.workflow
          || (!this.plan.order.includes(resource.stage) && !completedOutside)) {
        if (!hasWorkflowState) continue
        throw new Error(`${resource.stage}:${resource.key} pending workflow resource is missing from plan or contract`)
      }
      const owner = resource.ownerKey ? this.planItems.get(resource.ownerKey) : undefined
      if (resource.ownerKey && !owner) {
        throw new Error(`${resource.stage}:${resource.key} pending workflow owner is missing from plan`)
      }
      const tenantResource = item.tenantKey ? resolved[item.tenantKey] : undefined
      if (item.tenantKey && !tenantResource) {
        throw new Error(`${resource.stage}:${resource.key} pending workflow tenant is missing from checkpoint`)
      }
      const tenantId = tenantResource
        ? authoritativeId(tenantResource, 'id',
          `${resource.stage}:${resource.key} pending workflow tenant`) : undefined
      if (typeof resource.created !== 'boolean'
          || !['api', 'environment'].includes(resource.cleanupMode)) {
        throw new Error(`${resource.stage}:${resource.key} pending workflow resource is invalid`)
      }
      authoritativeId(resource, 'id', `${resource.stage}:${resource.key} pending workflow`)
      const fingerprints = workflowFingerprints({ item, owner, tenantId, stageContract })
      if (resource.contextFingerprint !== fingerprints.contextFingerprint
          || resource.workflowFingerprint !== fingerprints.workflowFingerprint) {
        throw new Error(`${resource.stage}:${resource.key} pending workflow fingerprint mismatch`)
      }
      if (resource.workflowPending === true && !sameWorkflowIntent(resource.workflow?.intent)) {
        throw new Error(`${resource.stage}:${resource.key} pending workflow intent fingerprint mismatch`)
      }
    }
  }

  #assertCompositeResumes(resources, resolved, completed) {
    for (const resource of resources) {
      if (resource.creationPending === true) continue
      const stageContract = this.contract.stages[resource.stage]
      const hasCompositeState = resource.composite !== undefined
        || resource.compositePending === true || resource.compositeFingerprint !== undefined
      if (!hasCompositeState && stageContract?.mode !== 'composite') continue
      const completedOutside = this.#completedOutsideSelectedRange(resource, completed)
      const stage = this.plan.stages[resource.stage]
      const item = stage?.items?.find((candidate) => candidate.key === resource.key)
      if (stageContract?.mode !== 'composite' || !item
          || (!this.plan.order.includes(resource.stage) && !completedOutside)) {
        throw new Error(`${resource.stage}:${resource.key} pending composite resource is missing from plan or contract`)
      }
      const owner = resource.ownerKey ? this.planItems.get(resource.ownerKey) : undefined
      if (resource.ownerKey && !owner) {
        throw new Error(`${resource.stage}:${resource.key} pending composite owner is missing from plan`)
      }
      const tenantResource = item.tenantKey ? resolved[item.tenantKey] : undefined
      if (item.tenantKey && !tenantResource) {
        throw new Error(`${resource.stage}:${resource.key} pending composite tenant is missing from checkpoint`)
      }
      const tenantId = tenantResource
        ? authoritativeId(tenantResource, 'id',
          `${resource.stage}:${resource.key} pending composite tenant`) : undefined
      if (typeof resource.created !== 'boolean'
          || !['api', 'environment'].includes(resource.cleanupMode)) {
        throw new Error(`${resource.stage}:${resource.key} pending composite resource is invalid`)
      }
      const fingerprints = compositeFingerprints({ item, owner, tenantId, stageContract })
      if (resource.contextFingerprint !== fingerprints.contextFingerprint
          || resource.compositeFingerprint !== fingerprints.compositeFingerprint) {
        throw new Error(`${resource.stage}:${resource.key} pending composite fingerprint mismatch`)
      }
      const stepNames = new Set(stageContract.steps.map((step) => step.name))
      for (const [stepName, state] of Object.entries(resource.composite?.steps || {})) {
        if (!stepNames.has(stepName) || !state || typeof state !== 'object') {
          throw new Error(`${resource.stage}:${resource.key} pending composite step state is invalid`)
        }
        if (state.completed === true) {
          if (!state.evidence || state.intent !== undefined) {
            throw new Error(`${resource.stage}:${resource.key}:${stepName} completed composite evidence is invalid`)
          }
        } else if (!sameCompositeIntent(state.intent)) {
          throw new Error(`${resource.stage}:${resource.key}:${stepName} pending composite intent fingerprint mismatch`)
        }
      }
    }
  }

  #assertCreationResumes(resources, resolved) {
    for (const resource of resources) {
      if (resource.creationPending !== true) continue
      const stageContract = this.contract.stages[resource.stage]
      const stage = this.plan.stages[resource.stage]
      const item = stage?.items?.find((candidate) => candidate.key === resource.key)
      const mode = stageContract?.mode || (resource.stage === 'bpmTodos' ? 'bpm' : 'managed')
      if (!['managed', 'lifecycle', 'workflow'].includes(mode)
          || !this.plan.order.includes(resource.stage) || !item) {
        throw new Error(`${resource.stage}:${resource.key} creationPending resource is missing from plan or contract`)
      }
      const owner = resource.ownerKey ? this.planItems.get(resource.ownerKey) : undefined
      const submitter = resource.submitterKey
        ? this.planItems.get(resource.submitterKey) : undefined
      if (resource.ownerKey && !owner) {
        throw new Error(`${resource.stage}:${resource.key} creationPending owner is missing from plan`)
      }
      if (resource.submitterKey && !submitter) {
        throw new Error(`${resource.stage}:${resource.key} creationPending submitter is missing from plan`)
      }
      const tenantResource = item.tenantKey ? resolved[item.tenantKey] : undefined
      if (item.tenantKey && !tenantResource) {
        throw new Error(`${resource.stage}:${resource.key} creationPending tenant is missing from checkpoint`)
      }
      const tenantId = tenantResource
        ? authoritativeId(tenantResource, 'id',
          `${resource.stage}:${resource.key} creationPending tenant`) : undefined
      if (resource.created !== true || resource.id !== undefined
          || !['api', 'environment'].includes(resource.cleanupMode)) {
        throw new Error(`${resource.stage}:${resource.key} creationPending resource is invalid`)
      }
      const fingerprints = creationFingerprints({ item, owner, submitter, tenantId, stageContract })
      const legacyContractFingerprint = sha256(legacyExactNumericContract(stageContract))
      if (resource.contextFingerprint !== fingerprints.contextFingerprint
          || (resource.contractFingerprint !== fingerprints.contractFingerprint
            && resource.contractFingerprint !== legacyContractFingerprint)) {
        throw new Error(`${resource.stage}:${resource.key} creationPending fingerprint mismatch`)
      }
    }
  }

  async #provisionStandard(stageName, item, stageContract, context, {
    allowCreate = true, beforeCreate, missingMessage
  } = {}) {
    const observeAttempts = allowCreate ? 1 : (stageContract.observeAttempts || 1)
    let initialScan
    for (let attempt = 1; attempt <= observeAttempts; attempt += 1) {
      initialScan = await scanLookup(this.api, stageContract.lookup, context,
        `${stageName}:${item.key} lookup`)
      const existing = lookupRows(initialScan.value, stageContract.lookup,
        `${stageName}:${item.key}`, context)[0]
      if (existing) {
        return { id: authoritativeId(existing, stageContract.lookup.idPath || 'id',
          `${stageName}:${item.key} lookup`), created: false }
      }
    }
    if (!allowCreate) {
      throw new Error(missingMessage || `${stageName}:${item.key} required reference does not exist`)
    }
    if (initialScan.paged) {
      const confirmationScan = await scanLookup(this.api, stageContract.lookup, context,
        `${stageName}:${item.key} lookup confirmation`)
      const confirmed = lookupRows(confirmationScan.value, stageContract.lookup,
        `${stageName}:${item.key}`, context)[0]
      if (confirmed) {
        return { id: authoritativeId(confirmed, stageContract.lookup.idPath || 'id',
          `${stageName}:${item.key} lookup confirmation`), created: false }
      }
      if (!samePaginationSnapshot(initialScan, confirmationScan)) {
        throw new Error(`${stageName}:${item.key} pagination changed during pre-create confirmation`)
      }
    }
    if (beforeCreate) await beforeCreate()
    const created = await this.api.request(stageContract.create, context)
    return { id: authoritativeId(created, stageContract.create.idPath,
      `${stageName}:${item.key} create`), created: true }
  }

  async #provisionBpm(item, stageContract, context) {
    const existing = lookupRows(await requestLookup(this.api, stageContract.lookup, context,
      `bpmTodos:${item.key} lookup`),
      stageContract.lookup, `bpmTodos:${item.key}`, context)[0]
    if (existing) {
      return { id: authoritativeId(existing, stageContract.lookup.idPath || 'id',
        `bpmTodos:${item.key} lookup`), created: false,
      processInstanceId: valueAt(existing, stageContract.lookup.processInstanceIdPath || 'processInstanceId') }
    }
    const started = await this.api.request(stageContract.start, context)
    const processInstanceId = authoritativeId(started, stageContract.start.idPath,
      `bpmTodos:${item.key} process start`)
    const todoContext = { ...context, result: { processInstanceId } }
    const todos = lookupRows(await requestLookup(this.api, stageContract.todoLookup, todoContext,
      `bpmTodos:${item.key} todo lookup`),
      stageContract.todoLookup, `bpmTodos:${item.key} todo`, todoContext)
    if (todos.length !== 1) {
      throw new Error(`bpmTodos:${item.key} did not produce exactly one real pending task`)
    }
    return {
      id: authoritativeId(todos[0], stageContract.todoLookup.idPath || 'id',
        `bpmTodos:${item.key} todo`),
      processInstanceId,
      created: true
    }
  }

  async #compositeObservation(operation, context, label) {
    const value = await requestLookup(this.api, operation.observe, context, `${label} observer`)
    const observed = lookupRows(value, operation.observe, `${label} observer`, context)[0]
    if (!observed) return null
    return operationEvidence(observed, operation.observe, `${label} observer`, context)
  }

  async #provisionComposite(stageName, item, stageContract, context,
    pendingResource, pendingBase, persist) {
    if (!pendingResource) {
      const existing = lookupRows(await requestLookup(this.api, stageContract.lookup, context,
        `${stageName}:${item.key} lookup`),
        stageContract.lookup, `${stageName}:${item.key}`, context)[0]
      if (existing) {
        return { provisioned: { id: authoritativeId(existing,
          stageContract.lookup.idPath || 'id', `${stageName}:${item.key} lookup`),
        created: false, components: {} }, pendingResource: undefined }
      }
      pendingResource = { ...pendingBase, compositePending: true,
        composite: { steps: {} } }
      await persist(pendingResource)
    }

    let composite = structuredClone(pendingResource.composite || { steps: {} })
    const save = async () => {
      pendingResource = { ...pendingResource, compositePending: true, composite }
      await persist(pendingResource)
    }
    const steps = {}
    const recoveryKey = `${stageName}:${item.key}`
    for (const operation of stageContract.steps) {
      const label = `${stageName}:${item.key}:${operation.name}`
      let stepState = composite.steps?.[operation.name]
      let recoveredBeforeDispatch = false
      const stepContext = () => ({ ...context, steps })
      if (stepState?.completed === true) {
        if (operation.observe) {
          const observedEvidence = await this.#compositeObservation(operation,
            stepContext(), label)
          if (!observedEvidence) {
            throw new Error(`${label} committed step is no longer observable`)
          }
          for (const name of Object.keys(stepState.evidence)) {
            if (name in observedEvidence
                && sha256(stepState.evidence[name]) !== sha256(observedEvidence[name])) {
              throw new Error(`${label} committed evidence ${name} changed`)
            }
          }
        }
        steps[operation.name] = stepState.evidence
        continue
      }

      if (stepState?.intent) {
        if (!sameCompositeIntent(stepState.intent)
            || stepState.intent.stepName !== operation.name
            || stepState.intent.operationFingerprint !== sha256(operation)) {
          throw new Error(`${label} pending composite intent mismatch`)
        }
        if (operation.observe) {
          let observedEvidence
          for (let attempt = 1; attempt <= operation.recoveryObserveAttempts; attempt += 1) {
            observedEvidence = await this.#compositeObservation(operation, stepContext(), label)
            if (observedEvidence) break
            if (attempt < operation.recoveryObserveAttempts) {
              await delay(WORKFLOW_OBSERVE_DELAY_MS)
            }
          }
          if (observedEvidence) {
            stepState = { completed: true, recovered: true, evidence: observedEvidence }
            composite = { ...composite, steps: { ...(composite.steps || {}),
              [operation.name]: stepState } }
            await save()
            steps[operation.name] = observedEvidence
            continue
          }
          if (!this.recoveredPreActionKeys.delete(recoveryKey)) {
            throw new Error(`${label} outcome is indeterminate: observer found no committed effect`)
          }
          recoveredBeforeDispatch = true
        } else if (!this.recoveredPreActionKeys.delete(recoveryKey)) {
          throw new Error(`${label} outcome is indeterminate: no observer can prove the prior request result`)
        } else {
          recoveredBeforeDispatch = true
        }
      } else if (operation.observe) {
        const observedEvidence = await this.#compositeObservation(operation,
          stepContext(), label)
        if (observedEvidence) {
          stepState = { completed: true, recovered: true, evidence: observedEvidence }
          composite = { ...composite, steps: { ...(composite.steps || {}),
            [operation.name]: stepState } }
          await save()
          steps[operation.name] = observedEvidence
          continue
        }
      }

      const attempt = stepState?.intent
        ? stepState.intent.attempt + (operation.observe || recoveredBeforeDispatch ? 0 : 1) : 1
      const maxAttempts = operation.observe || operation.recovery.mode === 'failClosed'
        ? 1 : operation.recovery.maxAttempts
      if (attempt > maxAttempts) {
        throw new Error(`${label} exceeded action attempt budget`)
      }
      const intent = { stepName: operation.name,
        operationFingerprint: sha256(operation),
        contextFingerprint: sha256({ item, tenantId: context.tenantId }), attempt }
      intent.fingerprint = compositeIntentFingerprint(intent)
      composite = { ...composite, steps: { ...(composite.steps || {}),
        [operation.name]: { completed: false, intent } } }
      await save()
      const value = await this.api.request(operation, stepContext())
      const evidence = operationEvidence(value, operation, label, stepContext())
      composite = { ...composite, steps: { ...(composite.steps || {}),
        [operation.name]: { completed: true, evidence } } }
      await save()
      steps[operation.name] = evidence
    }
    const id = authoritativeId(steps[stageContract.resultStep], stageContract.resultIdPath,
      `${stageName}:${item.key} composite result`)
    composite = { ...composite, completed: true }
    pendingResource = { ...pendingResource, id, compositePending: true, composite }
    await persist(pendingResource)
    return { provisioned: { id, created: true,
      components: Object.fromEntries(Object.entries(composite.steps)
        .map(([name, state]) => [name, state.evidence])) }, pendingResource }
  }

  async #workflowTaskRows(workflow, context, label) {
    const value = await this.api.request(workflow.taskLookup, context)
    return responseRows(value, workflow.taskLookup, label)
  }

  #workflowAssignee(task, resources, tenantId, label) {
    const assigneeUserId = authoritativeId(valueAt(task, 'assigneeUser.id'), 'id',
      `${label} assignee`)
    const matches = resources.filter((resource) => resource.stage === 'accounts'
      && String(resource.verification?.userId) === String(assigneeUserId)
      && String(resource.verification?.tenantId ?? resource.tenantId) === String(tenantId)
      && String(resource.verification?.status) === '0')
    if (matches.length !== 1) {
      throw new Error(`${label} assignee ${assigneeUserId} does not map to exactly one enabled verified account`)
    }
    const resource = matches[0]
    const actor = this.planItems.get(resource.key)
    if (!actor || typeof actor.username !== 'string' || actor.username.trim() === ''
        || typeof actor.credentialRef !== 'string' || actor.credentialRef.trim() === '') {
      throw new Error(`${label} assignee verified account lacks runtime credentials`)
    }
    return { assigneeUserId, actorResourceKey: resource.key, actor }
  }

  #matchingWorkflowTasks(rows, processInstanceId, step) {
    return rows.filter((task) =>
      String(valueAt(task, 'processInstanceId')) === String(processInstanceId)
      && String(valueAt(task, 'taskDefinitionKey')) === String(step.taskDefinitionKey)
      && String(valueAt(task, 'status')) === '1' && valueAt(task, 'endTime') === null)
  }

  async #activeWorkflowTask(workflow, context, processInstanceId, step, label) {
    for (let attempt = 1; attempt <= workflow.maxObserveAttempts; attempt += 1) {
      const rows = await this.#workflowTaskRows(workflow, context, `${label} lookup`)
      const active = this.#matchingWorkflowTasks(rows, processInstanceId, step)
      if (active.length > 1) {
        throw new Error(`${label} produced multiple active tasks`)
      }
      if (active.length === 1) return active[0]
      if (attempt < workflow.maxObserveAttempts) await delay(WORKFLOW_OBSERVE_DELAY_MS)
    }
    throw new Error(`${label} did not produce exactly one active task within observation budget`)
  }

  async #intendedWorkflowTask(workflow, context, taskId, label) {
    for (let attempt = 1; attempt <= workflow.maxObserveAttempts; attempt += 1) {
      const rows = await this.#workflowTaskRows(workflow, context, `${label} recovery lookup`)
      const intended = rows.filter((candidate) =>
        String(valueAt(candidate, 'id')) === String(taskId))
      if (intended.length > 1) {
        throw new Error(`${label} intended task is duplicated`)
      }
      if (intended.length === 1) return intended[0]
      if (attempt < workflow.maxObserveAttempts) await delay(WORKFLOW_OBSERVE_DELAY_MS)
    }
    throw new Error(`${label} intended task is missing after observation budget`)
  }

  async #workflowTaskCompleted(workflow, context, intent, label, nextStep) {
    for (let attempt = 1; attempt <= workflow.maxObserveAttempts; attempt += 1) {
      const rows = await this.#workflowTaskRows(workflow, context, `${label} observation`)
      const matches = rows.filter((task) => String(valueAt(task, 'id')) === String(intent.taskId))
      if (matches.length !== 1) {
        throw new Error(`${label} observation did not return exactly one intended task`)
      }
      const task = matches[0]
      if (String(valueAt(task, 'processInstanceId')) !== String(intent.processInstanceId)
          || String(valueAt(task, 'taskDefinitionKey')) !== String(intent.taskDefinitionKey)
          || String(valueAt(task, 'assigneeUser.id')) !== String(intent.assigneeUserId)) {
        throw new Error(`${label} observation task identity changed`)
      }
      if (!(String(valueAt(task, 'status')) === '1' && valueAt(task, 'endTime') === null)) {
        if (String(valueAt(task, 'status')) !== '2' || valueAt(task, 'endTime') == null) {
          throw new Error(`${label} intended task ended without APPROVE status`)
        }
        if (nextStep) {
          const activeNext = this.#matchingWorkflowTasks(rows, intent.processInstanceId, nextStep)
          if (activeNext.length > 1) {
            throw new Error(`${label} completion produced multiple active next tasks`)
          }
          if (activeNext.length === 1) return true
        } else {
          const finalValue = await this.api.request(workflow.submit.observe, context)
          if (transitionMatches(finalValue, workflow.completeWhen,
            { name: 'workflowComplete' }, context)) return true
        }
      }
      if (attempt < workflow.maxObserveAttempts) await delay(WORKFLOW_OBSERVE_DELAY_MS)
    }
    return false
  }

  async #runWorkflow(stageName, item, stageContract, context, provisioned,
    pendingResource, completed, resources, resolved) {
    const workflow = stageContract.workflow
    const recoveryKey = `${stageName}:${item.key}`
    let state = pendingResource.workflow || { steps: {} }
    const save = async () => {
      pendingResource = { ...pendingResource, workflow: state,
        ...(state.intent ? { workflowPending: true } : {}) }
      if (!state.intent) delete pendingResource.workflowPending
      await this.#saveProgress(stageName, completed, resources, resolved, pendingResource)
    }
    if (state.completed === true) return pendingResource

    if (state.submitted !== true) {
      const observeContext = { ...context, result: provisioned, workflow: state }
      let observed = await this.api.request(workflow.submit.observe, observeContext)
      let observedState = lifecycleState(observed, workflow.submit, observeContext)
      if (observedState === 'unknown') {
        throw new Error(`${stageName}:${item.key}:submit observed state is neither start nor complete`)
      }
      if (observedState === 'start') {
        const priorIntent = state.intent
        if (priorIntent && priorIntent.stepName !== 'submit') {
          throw new Error(`${stageName}:${item.key}:submit conflicts with pending workflow intent`)
        }
        const recoveredBeforeDispatch = priorIntent
          && this.recoveredPreActionKeys.delete(recoveryKey)
        const attempt = (priorIntent?.attempt || 0) + (recoveredBeforeDispatch ? 0 : 1)
        if (attempt > workflow.maxActionAttempts) {
          throw new Error(`${stageName}:${item.key}:submit exceeded action attempt budget`)
        }
        const intent = { kind: 'submit', stepName: 'submit', resourceId: provisioned.id,
          attempt }
        intent.fingerprint = workflowIntentFingerprint(intent)
        state = { ...state, intent }
        await save()
        await this.api.request(workflow.submit, { ...observeContext, workflow: state })
        for (let observeAttempt = 1; observeAttempt <= workflow.maxObserveAttempts;
          observeAttempt += 1) {
          observed = await this.api.request(workflow.submit.observe,
            { ...observeContext, workflow: state })
          observedState = lifecycleState(observed, workflow.submit, observeContext)
          if (observedState === 'complete') break
          if (observedState === 'unknown') {
            throw new Error(`${stageName}:${item.key}:submit observed an invalid state`)
          }
        }
        if (observedState !== 'complete') {
          throw new Error(`${stageName}:${item.key}:submit did not complete within observation budget`)
        }
      }
      const processInstanceId = valueAt(observed, workflow.processInstancePath)
      if ((typeof processInstanceId !== 'string' && typeof processInstanceId !== 'number')
          || String(processInstanceId).trim() === ''
          || ['null', 'undefined', 'nan'].includes(String(processInstanceId).toLowerCase())) {
        throw new Error(`${stageName}:${item.key}:submit did not expose a process instance`)
      }
      state = { ...state, submitted: true, processInstanceId, steps: state.steps || {} }
      delete state.intent
      await save()
    }

    const plannedSteps = item.workflow?.steps || []
    if (plannedSteps.length !== workflow.steps.length) {
      throw new Error(`${stageName}:${item.key} planned workflow steps do not match the contract`)
    }
    for (let stepIndex = 0; stepIndex < plannedSteps.length; stepIndex += 1) {
      const plannedStep = plannedSteps[stepIndex]
      const step = workflow.steps.find((candidate) => candidate.name === plannedStep.name)
      if (!step || step.taskDefinitionKey !== plannedStep.taskDefinitionKey) {
        throw new Error(`${stageName}:${item.key}:${plannedStep.name} workflow step drift`)
      }
      if (state.steps?.[step.name]?.completed === true) continue
      const taskContext = { ...context, result: provisioned,
        workflow: { ...state, step } }
      let task
      let assignee
      let attempt
      if (state.intent) {
        const intent = state.intent
        if (intent.stepName !== step.name || !sameWorkflowIntent(intent)) {
          throw new Error(`${stageName}:${item.key}:${step.name} pending workflow intent mismatch`)
        }
        task = await this.#intendedWorkflowTask(workflow, taskContext, intent.taskId,
          `${stageName}:${item.key}:${step.name}`)
        const nextStep = workflow.steps[stepIndex + 1]
        if (await this.#workflowTaskCompleted(workflow, taskContext, intent,
          `${stageName}:${item.key}:${step.name}`, nextStep)) {
          state = { ...state, intent: undefined, steps: { ...(state.steps || {}),
            [step.name]: { completed: true, taskId: intent.taskId,
              taskDefinitionKey: intent.taskDefinitionKey,
              assigneeUserId: intent.assigneeUserId,
              actorResourceKey: intent.actorResourceKey } } }
          delete state.intent
          await save()
          continue
        }
        assignee = this.#workflowAssignee(task, resources, context.tenantId,
          `${stageName}:${item.key}:${step.name}`)
        if (String(assignee.assigneeUserId) !== String(intent.assigneeUserId)
            || assignee.actorResourceKey !== intent.actorResourceKey) {
          throw new Error(`${stageName}:${item.key}:${step.name} pending assignee changed`)
        }
        const recoveredBeforeDispatch = this.recoveredPreActionKeys.delete(recoveryKey)
        attempt = intent.attempt + (recoveredBeforeDispatch ? 0 : 1)
      } else {
        task = await this.#activeWorkflowTask(workflow, taskContext,
          state.processInstanceId, step, `${stageName}:${item.key}:${step.name}`)
        assignee = this.#workflowAssignee(task, resources, context.tenantId,
          `${stageName}:${item.key}:${step.name}`)
        attempt = 1
      }
      if (attempt > workflow.maxActionAttempts) {
        throw new Error(`${stageName}:${item.key}:${step.name} exceeded action attempt budget`)
      }
      const taskId = authoritativeId(task, workflow.taskLookup.idPath || 'id',
        `${stageName}:${item.key}:${step.name} task`)
      const intent = { kind: 'approve', stepName: step.name,
        processInstanceId: state.processInstanceId, taskId,
        taskDefinitionKey: step.taskDefinitionKey,
        assigneeUserId: assignee.assigneeUserId,
        actorResourceKey: assignee.actorResourceKey, attempt }
      intent.fingerprint = workflowIntentFingerprint(intent)
      state = { ...state, intent }
      await save()
      const actionContext = { ...context, result: provisioned, taskAssignee: assignee.actor,
        workflow: { ...state, step, taskId, assigneeUserId: assignee.assigneeUserId,
          actorResourceKey: assignee.actorResourceKey } }
      await this.api.request(step.action, actionContext)
      if (!await this.#workflowTaskCompleted(workflow, actionContext, intent,
        `${stageName}:${item.key}:${step.name}`, workflow.steps[stepIndex + 1])) {
        throw new Error(`${stageName}:${item.key}:${step.name} did not complete within observation budget`)
      }
      state = { ...state, steps: { ...(state.steps || {}), [step.name]: {
        completed: true, taskId, taskDefinitionKey: step.taskDefinitionKey,
        assigneeUserId: assignee.assigneeUserId,
        actorResourceKey: assignee.actorResourceKey } } }
      delete state.intent
      await save()
    }
    state = { ...state, completed: true }
    delete state.intent
    await save()
    return pendingResource
  }

  async #verify(stageName, item, stageContract, context, provisioned) {
    if (!stageContract.verify) throw new Error(`${stageName} verify API is missing`)
    const value = await requestLookup(this.api, stageContract.verify,
      { ...context, result: provisioned }, `${stageName}:${item.key} verification`)
    return verifiedEvidence(value, stageContract.verify, provisioned.id,
      `${stageName}:${item.key}`, context)
  }

  async #saveProgress(stageName, completed, resources, resolved, resource) {
    const persistedResource = redactProvisioningData(resource)
    replaceResource(resources, persistedResource)
    resolved[persistedResource.key] = persistedResource
    const revision = this.stateRevision + 1
    const metadata = stateMetadata(this.plan.runId, revision, this.stateDigest, resources)
    const checkpoint = { version: 1, runId: this.plan.runId, stage: stageName,
      completed, resources, ...metadata }
    const manifest = { version: 1, runId: this.plan.runId, resources, ...metadata,
      ...(this.manifestCleanup ? { cleanup: this.manifestCleanup } : {}) }
    await this.store.saveCheckpoint(checkpoint)
    await this.store.saveManifest(manifest)
    this.stateRevision = revision
    this.stateDigest = metadata.stateDigest
  }

  async #loadConsistentState(purpose) {
    const recoveredPreCreateKeys = new Set()
    const recoveredPreActionKeys = new Set()
    let checkpoint = validateStateRecord(await this.store.loadCheckpoint(),
      'checkpoint', this.plan.runId)
    let manifest = validateStateRecord(await this.store.loadManifest(),
      'manifest', this.plan.runId)
    if (!checkpoint && !manifest) {
      return { checkpoint: null, manifest: null, revision: 0, digest: null,
        recoveredPreCreateKeys, recoveredPreActionKeys }
    }

    if (checkpoint && manifest && checkpoint.legacy !== manifest.legacy) {
      const modern = checkpoint.legacy ? manifest : checkpoint
      const legacy = checkpoint.legacy ? checkpoint : manifest
      if (modern.revision !== 1 || modern.previousDigest !== null
          || sha256(modern.resources || []) !== sha256(legacy.resources || [])) {
        throw new Error('mixed provisioning state protocol resources diverged')
      }
      const metadata = { revision: modern.revision, previousDigest: modern.previousDigest,
        stateDigest: modern.stateDigest }
      checkpoint = { ...checkpoint, ...metadata, legacy: false,
        completed: checkpoint.completed || {} }
      manifest = { ...manifest, ...metadata, legacy: false }
      const { legacy: _checkpointLegacy, ...checkpointRecord } = checkpoint
      const { legacy: _manifestLegacy, ...manifestRecord } = manifest
      await this.store.saveCheckpoint(checkpointRecord)
      await this.store.saveManifest(manifestRecord)
    } else if (checkpoint?.legacy || manifest?.legacy) {
      if (checkpoint && manifest
          && sha256(checkpoint.resources || []) !== sha256(manifest.resources || [])) {
        throw new Error('checkpoint and manifest legacy provisioning state diverged')
      }
      const resources = checkpoint?.resources || manifest?.resources || []
      assertUniqueResources(resources)
      const metadata = stateMetadata(this.plan.runId, 1, null, resources)
      checkpoint = { version: 1, runId: this.plan.runId,
        ...(checkpoint || {}), completed: checkpoint?.completed || {}, resources, ...metadata,
        legacy: false }
      manifest = { version: 1, runId: this.plan.runId,
        ...(manifest || {}), resources, ...metadata, legacy: false }
      const { legacy: _checkpointLegacy, ...checkpointRecord } = checkpoint
      const { legacy: _manifestLegacy, ...manifestRecord } = manifest
      await this.store.saveCheckpoint(checkpointRecord)
      await this.store.saveManifest(manifestRecord)
    } else if (!checkpoint) {
      throw new Error('checkpoint is missing while manifest provisioning state exists')
    } else if (!manifest) {
      if (checkpoint.revision !== 1 || checkpoint.previousDigest !== null) {
        throw new Error('manifest is missing from non-genesis provisioning state')
      }
      const { legacy: _legacy, completed: _completed, stage: _stage,
        ...manifestRecord } = checkpoint
      await this.store.saveManifest(manifestRecord)
      manifest = { ...manifestRecord, legacy: false }
      checkpoint.resources.filter((resource) => resource.creationPending === true)
        .forEach((resource) => recoveredPreCreateKeys.add(
          `${resource.stage}:${resource.key}`))
    } else if (checkpoint.revision === manifest.revision) {
      if (checkpoint.stateDigest !== manifest.stateDigest
          || checkpoint.previousDigest !== manifest.previousDigest
          || sha256(checkpoint.resources) !== sha256(manifest.resources)) {
        throw new Error('checkpoint and manifest provisioning state diverged')
      }
    } else if (checkpoint.revision === manifest.revision + 1
        && checkpoint.previousDigest === manifest.stateDigest
        && safeStateAdvance(manifest.resources, checkpoint.resources)) {
      const previousResources = manifest.resources
      const { legacy: _legacy, completed: _completed, stage: _stage,
        ...sharedCheckpoint } = checkpoint
      const repairedManifest = { ...manifest, ...sharedCheckpoint,
        ...(manifest.cleanup ? { cleanup: manifest.cleanup } : {}) }
      delete repairedManifest.legacy
      await this.store.saveManifest(repairedManifest)
      manifest = { ...repairedManifest, legacy: false }
      checkpoint.resources.filter((resource) => {
        if (resource.creationPending !== true) return false
        const previous = previousResources.find((candidate) =>
          candidate.stage === resource.stage && candidate.key === resource.key)
        return previous?.creationPending !== true
      }).forEach((resource) => recoveredPreCreateKeys.add(
        `${resource.stage}:${resource.key}`))
      checkpoint.resources.filter((resource) => {
        if (resource.workflowPending !== true || !resource.workflow?.intent) return false
        const previous = previousResources.find((candidate) =>
          candidate.stage === resource.stage && candidate.key === resource.key)
        return previous?.workflow?.intent?.fingerprint !== resource.workflow.intent.fingerprint
      }).forEach((resource) => recoveredPreActionKeys.add(
        `${resource.stage}:${resource.key}`))
      checkpoint.resources.filter((resource) => {
        if (resource.compositePending !== true) return false
        const nextIntent = Object.values(resource.composite?.steps || {})
          .find((step) => step?.completed === false)?.intent
        if (!nextIntent) return false
        const previous = previousResources.find((candidate) =>
          candidate.stage === resource.stage && candidate.key === resource.key)
        const previousIntent = Object.values(previous?.composite?.steps || {})
          .find((step) => step?.completed === false)?.intent
        return previousIntent?.fingerprint !== nextIntent.fingerprint
      }).forEach((resource) => recoveredPreActionKeys.add(
        `${resource.stage}:${resource.key}`))
    } else {
      throw new Error('checkpoint and manifest provisioning state revisions diverged')
    }

    if (purpose === 'run' && Object.keys(manifest.cleanup?.completed || {}).length > 0) {
      throw new Error('provisioning run cannot continue after cleanup has started')
    }
    return { checkpoint, manifest, revision: checkpoint.revision,
      digest: checkpoint.stateDigest, recoveredPreCreateKeys, recoveredPreActionKeys }
  }

  async run() {
    return this.store.withRunLock(() => this.#runLocked())
  }

  async #runLocked() {
    const state = await this.#loadConsistentState('run')
    const previous = state.checkpoint
    this.stateRevision = state.revision
    this.stateDigest = state.digest
    this.manifestCleanup = state.manifest?.cleanup
    this.recoveredPreCreateKeys = state.recoveredPreCreateKeys
    this.recoveredPreActionKeys = state.recoveredPreActionKeys
    const completed = previous?.runId === this.plan.runId ? { ...previous.completed } : {}
    const resources = previous?.runId === this.plan.runId ? [...(previous.resources || [])] : []
    assertUniqueResources(resources)
    const resolved = Object.fromEntries(resources.map((entry) => [entry.key, entry]))
    this.#assertCreationResumes(resources, resolved)
    this.#assertLifecycleResumes(resources, resolved, completed)
    this.#assertWorkflowResumes(resources, resolved, completed)
    this.#assertCompositeResumes(resources, resolved, completed)
    for (const stageName of this.plan.order) {
      const stage = this.plan.stages[stageName]
      const stageContract = this.contract.stages[stageName]
      if (!stageContract) throw new Error(`provisioning contract is missing stage ${stageName}`)
      for (const item of stage.items) {
        this.#assertRequiredFacts(stageName, item, completed, resources)
        const checkpointKey = `${stageName}:${item.key}`
        const mode = stageContract.mode || (stageName === 'bpmTodos' ? 'bpm' : 'managed')
        const priorResource = resources.find((entry) =>
          entry.stage === stageName && entry.key === item.key)
        const resumeCreation = priorResource?.creationPending === true
        const resumeReconcile = stageContract.reconcile && priorResource && !resumeCreation
          && !completed[checkpointKey] && priorResource.reconcile
        const resumeLifecycle = mode === 'lifecycle' && priorResource && !resumeCreation
        const resumeWorkflow = mode === 'workflow' && item.workflow
          && priorResource && !resumeCreation
        const resumeComposite = mode === 'composite' && priorResource?.composite !== undefined
        const resumeContext = resumeCreation || resumeReconcile || resumeLifecycle
          || resumeWorkflow || resumeComposite
        const tenantId = resumeContext
          ? priorResource.tenantId
          : item.tenantKey ? resolved[item.tenantKey]?.id : undefined
        if (!resumeContext && item.tenantKey && tenantId == null) {
          throw new Error(`${stageName}:${item.key} tenant reference is missing`)
        }
        this.#assertCompletionTenantContext(stageName, item, tenantId, resources)
        const ownerKey = resumeContext ? priorResource.ownerKey : item.ownerKey
        const submitterKey = resumeContext ? priorResource.submitterKey : item.submitterKey
        const observerKey = item.observerKey
        const owner = ownerKey ? this.planItems.get(ownerKey) : undefined
        const submitter = submitterKey ? this.planItems.get(submitterKey) : undefined
        const observer = observerKey ? this.planItems.get(observerKey) : undefined
        if (ownerKey && !owner) throw new Error(`${stageName}:${item.key} owner reference is missing`)
        if (submitterKey && !submitter) {
          throw new Error(`${stageName}:${item.key} submitter reference is missing`)
        }
        if (observerKey && !observer) {
          throw new Error(`${stageName}:${item.key} observer reference is missing`)
        }
        const context = { item, resolved, runId: this.plan.runId, tenantId,
          owner, submitter, observer }
        const fingerprints = mode === 'lifecycle'
          ? lifecycleFingerprints({ item, owner, submitter, tenantId, stageContract })
          : mode === 'workflow' && item.workflow
            ? workflowFingerprints({ item, owner, tenantId, stageContract })
            : mode === 'composite'
              ? compositeFingerprints({ item, owner, tenantId, stageContract }) : {}
        if (resumeLifecycle && (priorResource.contextFingerprint !== fingerprints.contextFingerprint
            || priorResource.lifecycleFingerprint !== fingerprints.lifecycleFingerprint)) {
          throw new Error(`${stageName}:${item.key} pending lifecycle fingerprint mismatch`)
        }
        if (resumeWorkflow && (priorResource.contextFingerprint !== fingerprints.contextFingerprint
            || priorResource.workflowFingerprint !== fingerprints.workflowFingerprint)) {
          throw new Error(`${stageName}:${item.key} pending workflow fingerprint mismatch`)
        }
        if (resumeComposite
            && (priorResource.contextFingerprint !== fingerprints.contextFingerprint
              || priorResource.compositeFingerprint !== fingerprints.compositeFingerprint)) {
          throw new Error(`${stageName}:${item.key} pending composite fingerprint mismatch`)
        }
        const configuredCleanupMode = stageContract.cleanup?.mode === 'environment'
          || ['reference', 'derived', 'probe'].includes(mode) ? 'environment' : 'api'
        const cleanupMode = resumeContext ? priorResource.cleanupMode : configuredCleanupMode
        if (!['api', 'environment'].includes(cleanupMode)) {
          throw new Error(`${stageName}:${item.key} lifecycle cleanup mode is invalid`)
        }
        if (mode === 'processChain') {
          const persistChainFact = async (factResource) => {
            const plannedStage = this.plan.stages[factResource.stage]
            const plannedItem = plannedStage?.items?.find((candidate) =>
              candidate.key === factResource.key)
            const projectId = resolved[item.projectKey]?.id
            if (!plannedItem || plannedItem.projectKey !== item.projectKey
                || String(factResource.verification?.projectId) !== String(projectId)) {
              throw new Error(`${stageName}:${item.key} returned an unplanned or cross-project fact`)
            }
            completed[`${factResource.stage}:${factResource.key}`] = {
              id: factResource.id, created: factResource.created
            }
            await this.#saveProgress(stageName, completed, resources, resolved, factResource)
          }
          const chain = await executeProcessChain({
            api: this.api, contract: stageContract, item, resolved, tenantId,
            runId: this.plan.runId, actorItems: this.planItems, onFact: persistChainFact
          })
          const resource = {
            stage: stageName, key: item.key, id: chain.id, created: false,
            ...(tenantId == null ? {} : { tenantId }),
            ...(ownerKey ? { ownerKey } : {}),
            cleanupMode: 'environment',
            processChain: {
              taskIds: chain.taskIds, reportIds: chain.reportIds,
              handoverIds: chain.handoverIds
            },
            verification: {
              id: chain.id, projectId: chain.id,
              taskCount: chain.taskIds.length,
              reportCount: chain.reportIds.length,
              handoverCount: chain.handoverIds.length,
              status: item.executeLifecycle === true ? 'completed' : 'seeded'
            }
          }
          completed[checkpointKey] = { id: resource.id, created: false }
          await this.#saveProgress(stageName, completed, resources, resolved, resource)
          continue
        }
        const probeEvidence = {}
        let pendingResource
        let provisioned
        if (resumeCreation) {
          const safelyRetryCreate = this.recoveredPreCreateKeys.has(checkpointKey)
          provisioned = await this.#provisionStandard(stageName, item, stageContract, context, {
            allowCreate: safelyRetryCreate,
            missingMessage: `${stageName}:${item.key} creationPending lookup returned no match`
          })
          provisioned.created = true
        } else if (mode === 'composite') {
          const pendingBase = { stage: stageName, key: item.key, created: true,
            ...(tenantId == null ? {} : { tenantId }),
            ...(ownerKey ? { ownerKey } : {}),
            ...fingerprints, cleanupMode }
          const compositeResult = await this.#provisionComposite(stageName, item,
            stageContract, context, resumeComposite ? priorResource : undefined,
            pendingBase, async (resource) => {
              pendingResource = resource
              await this.#saveProgress(stageName, completed, resources, resolved, resource)
            })
          provisioned = compositeResult.provisioned
          pendingResource = compositeResult.pendingResource
        } else if (resumeLifecycle || resumeWorkflow) {
          if (typeof priorResource.created !== 'boolean') {
            throw new Error(`${stageName}:${item.key} pending resumable resource is invalid`)
          }
          provisioned = {
            id: authoritativeId(priorResource, 'id', `${stageName}:${item.key} pending resource`),
            created: priorResource.created
          }
        } else {
          provisioned = mode === 'bpm'
            ? await this.#provisionBpm(item, stageContract, context)
            : await this.#provisionStandard(stageName, item, stageContract, context,
                { allowCreate: !['reference', 'derived', 'probe'].includes(mode)
                    && stageContract.existing !== true,
                  beforeCreate: ['managed', 'lifecycle', 'workflow'].includes(mode)
                    && stageContract.existing !== true ? async () => {
                    const creationPending = { stage: stageName, key: item.key,
                      created: true, creationPending: true,
                      ...(tenantId == null ? {} : { tenantId }),
                      ...(ownerKey ? { ownerKey } : {}),
                      ...(submitterKey ? { submitterKey } : {}),
                      ...creationFingerprints({ item, owner, submitter, tenantId, stageContract }),
                      cleanupMode }
                    pendingResource = creationPending
                    await this.#saveProgress(stageName, completed, resources, resolved,
                      creationPending)
                  } : undefined })
        }
        if (priorResource && !resumeContext && completed[checkpointKey]) {
          if (String(provisioned.id) !== String(priorResource.id)) {
            throw new Error(`${stageName}:${item.key} natural key was reused by another resource`)
          }
          provisioned.created = priorResource.created
        }
        if (stageContract.reconcile || mode === 'lifecycle'
            || (mode === 'workflow' && item.workflow)) {
          pendingResource = { stage: stageName, key: item.key, ...provisioned,
            ...(tenantId == null ? {} : { tenantId }),
            ...(ownerKey ? { ownerKey } : {}),
            ...(submitterKey ? { submitterKey } : {}),
            ...(mode === 'lifecycle' && priorResource?.transitions
              ? { transitions: { ...priorResource.transitions } } : {}),
            ...(mode === 'workflow' && priorResource?.workflow
              ? { workflow: structuredClone(priorResource.workflow) } : {}),
            ...(mode === 'workflow' && priorResource?.workflowPending === true
              ? { workflowPending: true } : {}),
            ...(priorResource?.reconcile
              ? { reconcile: structuredClone(priorResource.reconcile) } : {}),
            ...fingerprints,
            cleanupMode }
          await this.#saveProgress(stageName, completed, resources, resolved, pendingResource)
        }
        if (stageContract.reconcile) {
          const reconcile = structuredClone(pendingResource.reconcile || {})
          for (const operation of stageContract.reconcile) {
            const baseContext = { ...context, result: provisioned, reconcile }
            const resolvedValues = operation.resolveSet
              ? await resolveOperationSet(this.api, operation.resolveSet, baseContext,
                `${stageName}:${item.key}:${operation.name}`) : {}
            const operationContext = { ...baseContext, operation: resolvedValues }
            const priorOperation = reconcile[operation.name]
            if (priorOperation?.completed === true) continue
            const label = `${stageName}:${item.key}:${operation.name}`
            const identity = {
              operationName: operation.name,
              resourceId: provisioned.id,
              operationFingerprint: sha256(operation),
              resolvedFingerprint: sha256(resolvedValues)
            }
            const expectedFingerprint = sha256(identity)
            if (priorOperation?.intent) {
              const intent = priorOperation.intent
              if (intent.fingerprint !== expectedFingerprint
                  || intent.operationName !== identity.operationName
                  || String(intent.resourceId) !== String(identity.resourceId)
                  || intent.operationFingerprint !== identity.operationFingerprint
                  || intent.resolvedFingerprint !== identity.resolvedFingerprint) {
                throw new Error(`${label} pending reconcile intent mismatch`)
              }
              if (!operation.observe) {
                throw new Error(`${label} outcome is indeterminate: recovery observer is not configured`)
              }
              let observedEvidence
              for (let attempt = 1; attempt <= operation.recoveryObserveAttempts; attempt += 1) {
                const observed = await this.api.request(operation.observe, operationContext)
                observedEvidence = reconcileObservationEvidence(observed, operation.observe,
                  `${label}:recovery`, operationContext)
                if (sha256(observedEvidence) !== sha256(intent.beforeEvidence)) break
                if (attempt < operation.recoveryObserveAttempts) {
                  await delay(WORKFLOW_OBSERVE_DELAY_MS)
                }
              }
              if (sha256(observedEvidence) === sha256(intent.beforeEvidence)
                  && !observationMatchesRequestedTarget(operation, operationContext,
                    observedEvidence, this.api.env)) {
                throw new Error(`${label} outcome is indeterminate: observable evidence did not change`)
              }
              reconcile[operation.name] = { completed: true, recovered: true,
                ...(Object.keys(resolvedValues).length > 0 ? { resolved: resolvedValues } : {}),
                evidence: observedEvidence }
              pendingResource = { ...pendingResource, reconcile }
              await this.#saveProgress(stageName, completed, resources, resolved, pendingResource)
              continue
            }
            const beforeEvidence = operation.observe
              ? reconcileObservationEvidence(
                await this.api.request(operation.observe, operationContext),
                operation.observe, `${label}:before`, operationContext) : undefined
            const intent = { ...identity, fingerprint: expectedFingerprint,
              ...(beforeEvidence ? { beforeEvidence } : {}) }
            reconcile[operation.name] = { completed: false, intent }
            pendingResource = { ...pendingResource, reconcile }
            await this.#saveProgress(stageName, completed, resources, resolved, pendingResource)
            const value = await this.api.request(operation, operationContext)
            const responseEvidence = operation.evidenceFields || operation.setEvidenceFields
              ? operationEvidence(value, operation,
                label, operationContext) : undefined
            let observedEvidence
            if (operation.observe) {
              for (let attempt = 1; attempt <= operation.recoveryObserveAttempts; attempt += 1) {
                const observed = await this.api.request(operation.observe, operationContext)
                observedEvidence = reconcileObservationEvidence(observed, operation.observe,
                  `${label}:after`, operationContext)
                if (sha256(observedEvidence) !== sha256(beforeEvidence)) break
                if (attempt < operation.recoveryObserveAttempts) {
                  await delay(WORKFLOW_OBSERVE_DELAY_MS)
                }
              }
              if (sha256(observedEvidence) === sha256(beforeEvidence)
                  && !observationMatchesRequestedTarget(operation, operationContext,
                    observedEvidence, this.api.env)) {
                throw new Error(`${label} outcome is indeterminate: observable evidence did not change`)
              }
            }
            reconcile[operation.name] = { completed: true,
              ...(Object.keys(resolvedValues).length > 0 ? { resolved: resolvedValues } : {}),
              ...((observedEvidence || responseEvidence)
                ? { evidence: observedEvidence || responseEvidence } : {}) }
            pendingResource = { ...pendingResource, reconcile }
            await this.#saveProgress(stageName, completed, resources, resolved, pendingResource)
          }
        }
        if (mode === 'lifecycle') {
          for (const transition of stageContract.transitions) {
            if (pendingResource.transitions?.[transition.name]?.completed === true) continue
            const transitionContext = { ...context, result: provisioned }
            let observed = await this.api.request(transition.observe, transitionContext)
            const state = lifecycleState(observed, transition, transitionContext)
            if (state === 'unknown') {
              throw new Error(`${stageName}:${item.key}:${transition.name} observed state does not match startWhen or completeWhen`)
            }
            if (state === 'start') {
              await this.api.request(transition, transitionContext)
              observed = await this.api.request(transition.observe, transitionContext)
              if (lifecycleState(observed, transition, transitionContext) !== 'complete') {
                throw new Error(`${stageName}:${item.key}:${transition.name} did not reach its required state`)
              }
            }
            pendingResource = { ...pendingResource, transitions: {
              ...(pendingResource.transitions || {}),
              [transition.name]: { completed: true }
            } }
            await this.#saveProgress(stageName, completed, resources, resolved, pendingResource)
          }
        }
        if (mode === 'workflow' && item.workflow) {
          pendingResource = await this.#runWorkflow(stageName, item, stageContract, context,
            provisioned, pendingResource, completed, resources, resolved)
        }
        if (mode === 'probe') {
          for (const probe of stageContract.probes) {
            const value = await this.api.request(probe, { ...context, result: provisioned })
            if (probe.evidenceFields) {
              probeEvidence[probe.name] = stepEvidence(value, probe.evidenceFields,
                `${stageName}:${item.key}:${probe.name}`)
            }
          }
        }
        const reuseCompositeVerification = mode === 'composite' && resumeComposite
          && priorResource.composite?.completed === true && priorResource.verification
        const verification = reuseCompositeVerification
          ? priorResource.verification
          : await this.#verify(stageName, item, stageContract, context, provisioned)
        if (mode === 'workflow' && item.workflow
            && String(verification.processInstanceId)
              !== String(pendingResource.workflow.processInstanceId)) {
          throw new Error(`${stageName}:${item.key} workflow processInstanceId verification mismatch`)
        }
        const resource = { stage: stageName, key: item.key, ...provisioned,
          ...(tenantId == null ? {} : { tenantId }),
          ...(Object.keys(probeEvidence).length === 0 ? {} : { probes: probeEvidence }),
          ...(ownerKey ? { ownerKey } : {}),
          ...(submitterKey ? { submitterKey } : {}),
          ...(mode === 'lifecycle' && pendingResource?.transitions
            ? { transitions: pendingResource.transitions } : {}),
          ...(mode === 'workflow' && pendingResource?.workflow
            ? { workflow: pendingResource.workflow } : {}),
          ...(mode === 'composite' && pendingResource?.composite
            ? { composite: pendingResource.composite } : {}),
          ...(pendingResource?.reconcile ? { reconcile: pendingResource.reconcile } : {}),
          ...fingerprints,
          cleanupMode, verification }
        completed[checkpointKey] = { id: resource.id, created: resource.created }
        await this.#saveProgress(stageName, completed, resources, resolved, resource)
      }
    }
    return { runId: this.plan.runId, resources }
  }

  #cleanupPlanFromManifest(manifest) {
    if (!manifest || manifest.runId !== this.plan.runId) {
      throw new Error('matching provisioning manifest is required for cleanup')
    }
    assertUniqueResources(manifest.resources)
    const pendingApi = manifest.resources.find((entry) => entry.creationPending === true
      && (entry.cleanupMode || 'api') === 'api')
    if (pendingApi) {
      throw new Error(`${pendingApi.stage}:${pendingApi.key} creationPending must recover before API cleanup`)
    }
    const completed = manifest.cleanup?.completed || {}
    return manifest.resources.filter((entry) => entry.created
      && (entry.cleanupMode || 'api') === 'api'
      && !completed[`${entry.stage}:${entry.key}`])
      .reverse()
  }

  async cleanupPlan() {
    return this.store.withRunLock(async () => {
      const state = await this.#loadConsistentState('cleanup')
      return this.#cleanupPlanFromManifest(state.manifest)
    })
  }

  async cleanup() {
    return this.store.withRunLock(async () => {
      const state = await this.#loadConsistentState('cleanup')
      const manifest = state.manifest
      const entries = this.#cleanupPlanFromManifest(manifest)
      const completed = { ...(manifest.cleanup?.completed || {}) }
      const resolved = Object.fromEntries(manifest.resources.map((entry) => [entry.key, entry]))
      for (const entry of entries) {
        const stageContract = this.contract.stages[entry.stage]
        const operation = stageContract?.cleanup
        if (!operation) throw new Error(`${entry.stage} cleanup API is missing`)
        const operations = Array.isArray(operation) ? operation : [operation]
        if (operations.length !== 1) {
          throw new Error(`${entry.stage} multi-operation cleanup requires a per-operation authoritative lookup`)
        }
        if (!hasSafeNaturalKeyLookup(stageContract.lookup)) {
          throw new Error(`${entry.stage} cleanup requires a safe natural-key lookup with idPath`)
        }
        const item = this.planItems.get(entry.key)
        if (!item) throw new Error(`${entry.stage}:${entry.key} cleanup plan item is missing`)
        const owner = entry.ownerKey ? this.planItems.get(entry.ownerKey) : undefined
        const submitter = entry.submitterKey ? this.planItems.get(entry.submitterKey) : undefined
        const context = { item, resolved, result: entry, components: entry.components || {},
          runId: this.plan.runId, tenantId: entry.tenantId ?? entry.verification?.tenantId,
          owner, submitter }
        for (const cleanupOperation of operations) {
          const initialScan = await scanLookup(this.api, stageContract.lookup,
            context, `${entry.stage}:${entry.key} cleanup lookup`)
          let stableScan = initialScan
          if (initialScan.paged) {
            const confirmationScan = await scanLookup(this.api, stageContract.lookup,
              context, `${entry.stage}:${entry.key} cleanup lookup confirmation`)
            if (!samePaginationSnapshot(initialScan, confirmationScan)) {
              throw new Error(`${entry.stage}:${entry.key} cleanup pagination changed during confirmation`)
            }
            stableScan = confirmationScan
          }
          const observed = lookupRows(stableScan.value, stageContract.lookup,
            `${entry.stage}:${entry.key} cleanup`, context)[0]
          if (!observed) break
          const observedId = authoritativeId(observed, stageContract.lookup.idPath,
            `${entry.stage}:${entry.key} cleanup lookup`)
          if (String(observedId) !== String(entry.id)) {
            throw new Error(`${entry.stage}:${entry.key} cleanup id mismatch; natural key was reused`)
          }
          await this.api.request(cleanupOperation, context)
        }
        completed[`${entry.stage}:${entry.key}`] = { id: entry.id }
        await this.store.saveManifest({ ...manifest, cleanup: { completed } })
      }
      return { runId: this.plan.runId, cleaned: entries.length }
    })
  }
}
