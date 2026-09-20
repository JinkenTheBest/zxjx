import { createHash } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'

import { resolveTemplate } from './api-client.mjs'

const DEFAULT_MAX_PAGES = 100

function valueAt(source, path) {
  return String(path).split('.').reduce((value, part) => value?.[part], source)
}

function authoritativeId(value, label) {
  const id = typeof value === 'object' && value !== null ? value.id : value
  if (!['string', 'number'].includes(typeof id) || String(id).trim() === '') {
    throw new Error(`${label} did not return an authoritative id`)
  }
  return id
}

function expectedValue(specification, context) {
  if (typeof specification !== 'string') return specification
  if (specification.includes('${')) return resolveTemplate(specification, context, {})
  const contextual = valueAt(context, specification)
  return contextual === undefined ? specification : contextual
}

function responsePage(value, operation, label) {
  if (Array.isArray(value)) return { rows: value, total: undefined }
  const rows = valueAt(value, (operation.listPath || 'list').replace(/^data\./, ''))
  if (!Array.isArray(rows)) throw new Error(`${label} did not return a page list`)
  const total = valueAt(value, (operation.totalPath || 'total').replace(/^data\./, ''))
  if (total !== undefined && (!Number.isSafeInteger(total) || total < 0)) {
    throw new Error(`${label} total must be a non-negative safe integer`)
  }
  return { rows, total }
}

function fingerprint(value) {
  return createHash('sha256').update(JSON.stringify(value)).digest('hex')
}

function latestExactMatch(matches, operation, label) {
  if (!operation.selectLatestBy) {
    throw new Error(`${label} returned multiple exact natural-key matches`)
  }
  let latest
  let latestValue = -1
  for (const match of matches) {
    const value = valueAt(match, operation.selectLatestBy)
    if (!Number.isSafeInteger(value) || value <= 0) {
      throw new Error(`${label} ${operation.selectLatestBy} must be a positive safe integer`)
    }
    if (value > latestValue) {
      latest = match
      latestValue = value
    } else if (value === latestValue) {
      throw new Error(`${label} returned duplicate latest ${operation.selectLatestBy}`)
    }
  }
  return latest
}

async function exactPageLookup(api, operation, context, label) {
  const pageSize = operation.queryTemplate?.pageSize
  if (!operation.paginate || !Number.isSafeInteger(pageSize) || pageSize <= 0) {
    throw new Error(`${label} requires stable pagination`)
  }
  const rows = []
  const pageFingerprints = new Set()
  const ids = new Set()
  let declaredTotal
  let totalPresence
  for (let pageNo = 1; pageNo <= (operation.maxPages || DEFAULT_MAX_PAGES); pageNo += 1) {
    const pageOperation = { ...operation, name: operation.name,
      queryTemplate: { ...operation.queryTemplate, pageNo } }
    const page = responsePage(await api.request(pageOperation, context), operation, label)
    if (page.rows.length > pageSize) throw new Error(`${label} page ${pageNo} exceeded pageSize`)
    const pageFingerprint = fingerprint(page.rows)
    if (pageFingerprints.has(pageFingerprint)) throw new Error(`${label} repeated page ${pageNo}`)
    pageFingerprints.add(pageFingerprint)
    if (page.total !== undefined) {
      if (totalPresence === false) throw new Error(`${label} total appeared after being omitted`)
      totalPresence = true
      if (declaredTotal !== undefined && page.total !== declaredTotal) {
        throw new Error(`${label} total changed during pagination`)
      }
      declaredTotal = page.total
    } else {
      if (totalPresence === true) throw new Error(`${label} total disappeared during pagination`)
      totalPresence = false
    }
    for (const row of page.rows) {
      const id = String(authoritativeId(row, `${label} row`))
      if (ids.has(id)) throw new Error(`${label} duplicate row id ${id}`)
      ids.add(id)
      rows.push(row)
    }
    if (declaredTotal !== undefined) {
      if (rows.length > declaredTotal) throw new Error(`${label} exceeded declared total`)
      if (rows.length === declaredTotal) break
      if (page.rows.length < pageSize) throw new Error(`${label} ended before declared total`)
    } else if (page.rows.length < pageSize) break
    if (pageNo === (operation.maxPages || DEFAULT_MAX_PAGES)) {
      throw new Error(`${label} exceeded pagination budget`)
    }
  }
  const matches = rows.filter((row) => Object.entries(operation.matchFields || {}).every(
    ([path, expected]) => String(valueAt(row, path)) === String(expectedValue(expected, context))))
  if (matches.length === 0) return undefined
  if (operation.selectLatestBy) return latestExactMatch(matches, operation, label)
  if (matches.length > 1) throw new Error(`${label} returned multiple exact natural-key matches`)
  return matches[0]
}

function resourceId(resolved, key, field, label) {
  const resource = resolved[key]
  const value = valueAt(resource, field) ?? valueAt(resource, 'id')
  return authoritativeId(value, label)
}

function actorFor(actorItems, key) {
  const actor = actorItems instanceof Map ? actorItems.get(key) : actorItems?.[key]
  if (!actor || typeof actor.username !== 'string' || actor.username.trim() === ''
      || typeof actor.credentialRef !== 'string' || actor.credentialRef.trim() === '') {
    throw new Error(`process chain actor ${key || '<missing>'} lacks runtime credentials`)
  }
  return actor
}

function named(operation, name) {
  return { ...operation, name }
}

async function expectBoolean(api, operation, context, label) {
  const result = await api.request(operation, context)
  if (result !== true) throw new Error(`${label} did not return true`)
}

function taskEvidence(row, node, projectId, label, expectedStatus = node.expectedStatus) {
  const id = authoritativeId(row, label)
  if (typeof expectedStatus !== 'string' || expectedStatus.trim() === '') {
    throw new Error(`${label} expected status is missing`)
  }
  if (String(row.projectId) !== String(projectId)
      || String(row.processCode) !== String(node.processCode)
      || String(row.sortNo) !== String(node.sequence)
      || String(row.ownerUserId) !== String(node.ownerUserId)
      || String(row.ownerDeptId) !== String(node.ownerDeptId)
      || String(row.status) !== String(expectedStatus)) {
    throw new Error(`${label} owner/status/sequence evidence mismatch`)
  }
  return { id, projectId: row.projectId, processCode: row.processCode,
    ownerUserId: row.ownerUserId, ownerDeptId: row.ownerDeptId,
    sortNo: row.sortNo, status: row.status }
}

async function observeExact(api, operation, context, label, predicate, attempts = 3) {
  let row
  for (let attempt = 1; attempt <= attempts; attempt += 1) {
    row = await exactPageLookup(api, operation, context, label)
    if (row && predicate(row)) return row
    if (attempt < attempts) await delay(10)
  }
  throw new Error(`${label} did not reach its required state`)
}

export async function executeProcessChain({ api, contract, item, resolved, tenantId,
  runId, actorItems = {}, onFact }) {
  if (!Array.isArray(item?.nodes) || item.nodes.length === 0) {
    throw new Error(`${item?.key || 'process chain'} requires ordered nodes`)
  }
  const projectId = resourceId(resolved, item.projectKey, 'id', `${item.key} project`)
  const base = { item, resolved, runId, tenantId,
    owner: actorFor(actorItems, item.ownerKey) }

  const lookupTasks = async () => {
    const rows = []
    for (const planned of item.nodes) {
      const context = { ...base, node: planned }
      rows.push(await exactPageLookup(api, named(contract.taskLookup, 'taskLookup'), context,
        `${item.key}:${planned.processCode} task lookup`))
    }
    return rows
  }
  let taskRows = await lookupTasks()
  const foundCount = taskRows.filter(Boolean).length
  if (foundCount > 0 && foundCount !== item.nodes.length) {
    throw new Error(`${item.key} recovered a partial process-task collection`)
  }
  let generated = false
  if (foundCount === 0) {
    let template = await exactPageLookup(api, named(contract.templateLookup, 'templateLookup'),
      base, `${item.key} template lookup`)
    if (!template) {
      const templateId = authoritativeId(await api.request(
        named(contract.templateCreate, 'templateCreate'), base), `${item.key} template create`)
      template = { id: templateId }
    }
    await expectBoolean(api, named(contract.generate, 'generate'), { ...base,
      template: { id: authoritativeId(template, `${item.key} template`) } })
    generated = true
    for (let attempt = 1; attempt <= 3; attempt += 1) {
      taskRows = await lookupTasks()
      if (taskRows.every(Boolean)) break
      if (attempt < 3) await delay(10)
    }
    if (taskRows.some((row) => !row)) {
      throw new Error(`${item.key} generated process-task collection is incomplete`)
    }
  }

  const nodes = item.nodes.map((planned, index) => {
    const row = taskRows[index]
    if (String(row.projectId) !== String(projectId)
        || String(row.processCode) !== String(planned.processCode)) {
      throw new Error(`${item.key}:${planned.processCode} task natural key drift`)
    }
    return { ...planned, taskId: authoritativeId(row, `${item.key}:${planned.processCode}`),
      status: row.status,
      ownerUserId: resourceId(resolved, planned.ownerKey, 'verification.userId',
        `${item.key}:${planned.processCode} owner`),
      ownerDeptId: resourceId(resolved, planned.ownerDeptKey, 'verification.deptId',
        `${item.key}:${planned.processCode} owner department`) }
  })

  for (const node of nodes) {
    const ownerMismatch = String(taskRows[node.sequence - 1].ownerUserId) !== String(node.ownerUserId)
      || String(taskRows[node.sequence - 1].ownerDeptId) !== String(node.ownerDeptId)
    if (ownerMismatch) {
      await expectBoolean(api, named(contract.assign, 'assign'), { ...base, node },
        `${item.key}:${node.processCode} assign`)
      taskRows[node.sequence - 1] = await observeExact(api,
        named(contract.taskLookup, 'taskLookup'), { ...base, node },
        `${item.key}:${node.processCode} assignment`, (row) =>
          String(row.ownerUserId) === String(node.ownerUserId)
          && String(row.ownerDeptId) === String(node.ownerDeptId))
    }
  }
  const resources = []
  const recordFact = async (resource) => {
    const priorIndex = resources.findIndex((entry) =>
      entry.stage === resource.stage && entry.key === resource.key)
    if (priorIndex >= 0) resources.splice(priorIndex, 1)
    resources.push(resource)
    if (onFact) await onFact(resource)
  }
  if (item.executeLifecycle !== true && !item.seedHandoverStatus) {
    for (let index = 0; index < nodes.length; index += 1) {
      const node = nodes[index]
      const context = { ...base, node, result: { id: node.taskId } }
      const evidence = taskEvidence(await api.request(named(contract.taskVerify, 'taskVerify'),
        context), node, projectId, `${item.key}:${node.processCode} verification`)
      await recordFact({ stage: 'processTasks', key: node.taskKey, id: node.taskId,
        created: false, ownerKey: node.ownerKey, tenantId, cleanupMode: 'environment',
        verification: evidence })
    }
    return { id: projectId, taskIds: nodes.map((node) => node.taskId),
      reportIds: [], handoverIds: [], resources }
  }

  const reportIds = []
  const handoverIds = []
  const lifecycleNodeCount = item.executeLifecycle === true ? nodes.length : 1
  const recordTaskStatus = async (node, nodeContext, expectedStatus) => {
    const taskVerification = taskEvidence(await api.request(
      named(contract.taskVerify, 'taskVerify'), { ...nodeContext, result: { id: node.taskId } }),
    node, projectId, `${item.key}:${node.processCode} verification`, expectedStatus)
    await recordFact({ stage: 'processTasks', key: node.taskKey, id: node.taskId,
      created: false, ownerKey: node.ownerKey, tenantId, cleanupMode: 'environment',
      verification: taskVerification })
  }
  for (let index = 0; index < lifecycleNodeCount; index += 1) {
    const node = nodes[index]
    const nextNode = nodes[index + 1]
    const nodeOwner = actorFor(actorItems, node.ownerKey)
    const nodeContext = { ...base, node, nodeOwner, actorKey: node.ownerKey }
    let nextOwner
    let handoverContext
    let handover
    if (nextNode && item.seedHandoverStatus) {
      nextOwner = actorFor(actorItems, nextNode.ownerKey)
      handoverContext = { ...nodeContext, nextNode, nextOwner, actorKey: nextNode.ownerKey }
      const recoveryAsOwner = item.seedHandoverStatus !== 'pending'
      const recoveryOperation = recoveryAsOwner
        ? { ...named(contract.handoverLookup, 'handoverLookup'), actor: 'owner' }
        : named(contract.handoverLookup, 'handoverLookup')
      const recoveryContext = recoveryAsOwner
        ? { ...handoverContext, actorKey: item.ownerKey } : handoverContext
      handover = await exactPageLookup(api, recoveryOperation, recoveryContext,
        `${item.key}:${node.processCode} handover recovery lookup`)
    }
    if (!['in_progress', 'pending_review', 'finished'].includes(String(node.status))) {
      await expectBoolean(api, named(contract.start, 'start'), nodeContext,
        `${item.key}:${node.processCode} start`)
      const started = await observeExact(api, named(contract.taskLookup, 'taskLookup'),
        nodeContext, `${item.key}:${node.processCode} start observation`,
        (row) => row.status === 'in_progress')
      node.status = started.status
      const startedEvidence = taskEvidence(started, node, projectId,
        `${item.key}:${node.processCode} start transition`, 'in_progress')
      await recordFact({ stage: 'processTasks', key: node.taskKey, id: node.taskId,
        created: false, ownerKey: node.ownerKey, tenantId, cleanupMode: 'environment',
        verification: startedEvidence })
    }
    for (const report of node.reports || []) {
      const reportContext = { ...nodeContext, report: { ...report, item: report } }
      const existing = await exactPageLookup(api, named(contract.reportLookup, 'reportLookup'),
        reportContext, `${item.key}:${report.requestId} report lookup`)
      if (!existing && ['pending_review', 'finished'].includes(String(node.status))) {
        throw new Error(`${item.key}:${node.processCode} finished task has missing planned report ${report.requestId}`)
      }
      const reportId = existing ? authoritativeId(existing, `${item.key}:${report.requestId} report`)
        : authoritativeId(await api.request(named(contract.reportCreate, 'reportCreate'),
          reportContext), `${item.key}:${report.requestId} report create`)
      const verifiedReport = await api.request(named(contract.reportVerify, 'reportVerify'), {
        ...reportContext, result: { id: reportId }
      })
      if (!verifiedReport || String(verifiedReport.id) !== String(reportId)
          || String(verifiedReport.projectId) !== String(projectId)
          || String(verifiedReport.processTaskId) !== String(node.taskId)
          || String(verifiedReport.reportUserId) !== String(node.ownerUserId)
          || String(verifiedReport.requestId) !== String(report.requestId)) {
        throw new Error(`${item.key}:${report.requestId} report verification mismatch`)
      }
      reportIds.push(reportId)
      await recordFact({ stage: 'workReports', key: report.key, id: reportId,
        created: false, ownerKey: node.ownerKey, tenantId, cleanupMode: 'environment',
        verification: {
          id: reportId, projectId: verifiedReport.projectId,
          processTaskId: verifiedReport.processTaskId,
          reportUserId: verifiedReport.reportUserId,
          requestId: verifiedReport.requestId, status: verifiedReport.status
        } })
    }
    const submittedStatus = nextNode ? 'pending_review' : 'finished'
    const settledHandover = handover
      && String(handover.status) === String(node.handoverExpectedStatus)
    if (![submittedStatus, 'finished'].includes(String(node.status)) && !settledHandover) {
      await expectBoolean(api, named(contract.finish, 'finish'), nodeContext,
        `${item.key}:${node.processCode} finish`)
      const submitted = await observeExact(api, named(contract.taskLookup, 'taskLookup'),
        nodeContext, `${item.key}:${node.processCode} finish observation`,
        (row) => row.status === submittedStatus)
      node.status = submitted.status
    }
    if (!nextNode) {
      await recordTaskStatus(node, nodeContext, 'finished')
      continue
    }
    nextOwner ||= actorFor(actorItems, nextNode.ownerKey)
    handoverContext ||= { ...nodeContext, nextNode, nextOwner, actorKey: nextNode.ownerKey }
    const lookupAsOwner = node.status === 'finished'
      && node.handoverExpectedStatus !== 'pending'
    const lookupOperation = lookupAsOwner
      ? { ...named(contract.handoverLookup, 'handoverLookup'), actor: 'owner' }
      : named(contract.handoverLookup, 'handoverLookup')
    const lookupContext = lookupAsOwner
      ? { ...handoverContext, actorKey: item.ownerKey } : handoverContext
    handover ||= await observeExact(api, lookupOperation, lookupContext,
      `${item.key}:${node.processCode} handover lookup`, () => true)
    const handoverId = authoritativeId(handover, `${item.key}:${node.processCode} handover`)
    handoverIds.push(handoverId)
    if (node.handoverExpectedStatus === 'approved' && handover.status !== 'approved') {
      await expectBoolean(api, named(contract.approve, 'approve'), { ...handoverContext,
        handover: { ...handover, id: handoverId } }, `${item.key}:${node.processCode} approve`)
      handover = await observeExact(api,
        { ...named(contract.handoverLookup, 'handoverLookup'), actor: 'owner' },
        { ...handoverContext, actorKey: item.ownerKey },
        `${item.key}:${node.processCode} approval observation`,
        (row) => row.status === 'approved')
    } else if (node.handoverExpectedStatus === 'rejected' && handover.status !== 'rejected') {
      await expectBoolean(api, named(contract.reject, 'reject'), { ...handoverContext,
        handover: { ...handover, id: handoverId } }, `${item.key}:${node.processCode} reject`)
      handover = await observeExact(api,
        { ...named(contract.handoverLookup, 'handoverLookup'), actor: 'owner' },
        { ...handoverContext, actorKey: item.ownerKey },
        `${item.key}:${node.processCode} rejection observation`,
        (row) => row.status === 'rejected')
    }
    const verifyAsOwner = handover.status !== 'pending'
    const verifyOperation = verifyAsOwner
      ? { ...named(contract.handoverVerify, 'handoverVerify'), actor: 'owner' }
      : named(contract.handoverVerify, 'handoverVerify')
    const verifiedHandover = await api.request(verifyOperation, {
      ...handoverContext, ...(verifyAsOwner ? { actorKey: item.ownerKey } : {}),
      handover: { ...handover, id: handoverId }
    })
    if (!verifiedHandover || String(verifiedHandover.id) !== String(handoverId)
        || String(verifiedHandover.projectId) !== String(projectId)
        || String(verifiedHandover.previousTaskId) !== String(node.taskId)
        || String(verifiedHandover.nextTaskId) !== String(nextNode.taskId)
        || String(verifiedHandover.reviewerUserId) !== String(nextNode.ownerUserId)
        || String(verifiedHandover.status) !== String(node.handoverExpectedStatus)) {
      throw new Error(`${item.key}:${node.processCode} handover verification mismatch`)
    }
    await recordFact({ stage: 'handovers', key: node.handoverKey, id: handoverId,
      created: true, ownerKey: nextNode.ownerKey, tenantId, cleanupMode: 'environment',
      verification: {
        id: handoverId, projectId: verifiedHandover.projectId,
        previousTaskId: verifiedHandover.previousTaskId,
        nextTaskId: verifiedHandover.nextTaskId,
        reviewerUserId: verifiedHandover.reviewerUserId, status: verifiedHandover.status
      } })
    const taskStatusByHandover = {
      approved: 'finished', pending: 'pending_review', rejected: 'in_progress'
    }
    const expectedTaskStatus = taskStatusByHandover[node.handoverExpectedStatus]
    if (!expectedTaskStatus) {
      throw new Error(`${item.key}:${node.processCode} unsupported handover status`)
    }
    await recordTaskStatus(node, nodeContext, expectedTaskStatus)
  }
  for (let index = lifecycleNodeCount; index < nodes.length; index += 1) {
    const node = nodes[index]
    const context = { ...base, node, result: { id: node.taskId } }
    const evidence = taskEvidence(await api.request(named(contract.taskVerify, 'taskVerify'),
      context), node, projectId, `${item.key}:${node.processCode} verification`)
    await recordFact({ stage: 'processTasks', key: node.taskKey, id: node.taskId,
      created: false, ownerKey: node.ownerKey, tenantId, cleanupMode: 'environment',
      verification: evidence })
  }
  return { id: projectId, taskIds: nodes.map((node) => node.taskId), reportIds, handoverIds,
    resources }
}
