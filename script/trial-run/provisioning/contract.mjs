import { FORBIDDEN_TABLE, SENSITIVE_KEY, STAGE_ORDER } from './constants.mjs'

const METHODS = new Set(['GET', 'POST', 'PUT', 'DELETE', 'PATCH'])
const MAX_PAGINATION_PAGES = 100

function assertOperation(stageName, operationName, operation, { requireId = false } = {}) {
  if (!operation || typeof operation !== 'object') {
    throw new Error(`${stageName} is missing ${operationName} API`)
  }
  if (typeof operation.path !== 'string' || !operation.path.startsWith('/')) {
    throw new Error(`${stageName}.${operationName}.path must be an absolute API path`)
  }
  if (FORBIDDEN_TABLE.test(operation.path)) {
    throw new Error(`${stageName}.${operationName}: database table access is forbidden`)
  }
  if (!METHODS.has(operation.method)) {
    throw new Error(`${stageName}.${operationName}.method is invalid`)
  }
  if (operation.paginate !== undefined) {
    if (operation.paginate !== true) {
      throw new Error(`${stageName}.${operationName}.paginate must be true when declared`)
    }
    if (operation.method !== 'GET') {
      throw new Error(`${stageName}.${operationName}.paginate requires GET`)
    }
    if (typeof operation.listPath !== 'string' || operation.listPath.trim() === '') {
      throw new Error(`${stageName}.${operationName}.paginate requires listPath`)
    }
    if (typeof operation.idPath !== 'string' || operation.idPath.trim() === '') {
      throw new Error(`${stageName}.${operationName}.paginate requires idPath`)
    }
    if (operation.queryTemplate?.pageNo !== 1) {
      throw new Error(`${stageName}.${operationName}.pageNo must be 1 (the positive first page)`)
    }
    for (const field of ['pageNo', 'pageSize']) {
      const value = operation.queryTemplate?.[field]
      if (!Number.isSafeInteger(value) || value <= 0) {
        throw new Error(`${stageName}.${operationName}.${field} must be a positive integer`)
      }
    }
    if (operation.totalPath !== undefined
        && (typeof operation.totalPath !== 'string' || operation.totalPath.trim() === '')) {
      throw new Error(`${stageName}.${operationName}.totalPath must be a non-empty response path`)
    }
    if (operation.maxPages !== undefined
        && (!Number.isSafeInteger(operation.maxPages) || operation.maxPages <= 0
          || operation.maxPages > MAX_PAGINATION_PAGES)) {
      throw new Error(`${stageName}.${operationName}.maxPages must be between 1 and ${MAX_PAGINATION_PAGES}`)
    }
  }
  if (requireId && typeof operation.idPath !== 'string') {
    throw new Error(`${stageName}.${operationName}.idPath is required`)
  }
  if (operation.bodyTemplate !== undefined && operation.multipartTemplate !== undefined) {
    throw new Error(`${stageName}.${operationName} cannot declare JSON and multipart bodies`)
  }
  if (operation.multipartTemplate !== undefined
      && (!operation.multipartTemplate.files
        || Object.keys(operation.multipartTemplate.files).length === 0)) {
    throw new Error(`${stageName}.${operationName}.multipartTemplate requires files`)
  }
  const requiredFields = operation.requiredFields || []
  if (!Array.isArray(requiredFields)) {
    throw new Error(`${stageName}.${operationName}.requiredFields must be an array`)
  }
  for (const field of requiredFields) {
    const requestFields = operation.bodyTemplate || {
      ...(operation.multipartTemplate?.fields || {}), ...(operation.multipartTemplate?.files || {})
    }
    if (!(field in requestFields)) {
      throw new Error(`${stageName}.${operationName} is missing required field ${field}`)
    }
  }
  for (const [responsePath, expected] of Object.entries(operation.matchFields || {})) {
    if (typeof responsePath !== 'string'
        || (expected !== null && !['string', 'number', 'boolean'].includes(typeof expected))) {
      throw new Error(`${stageName}.${operationName}.matchFields must map paths to scalar values or null`)
    }
    if (SENSITIVE_KEY.test(responsePath) || SENSITIVE_KEY.test(expected)) {
      throw new Error(`${stageName}.${operationName} contains a sensitive match template`)
    }
  }
  if (operation.evidenceFields !== undefined) {
    if (!operation.evidenceFields || typeof operation.evidenceFields !== 'object'
        || Array.isArray(operation.evidenceFields)) {
      throw new Error(`${stageName}.${operationName}.evidenceFields must be a mapping`)
    }
    for (const [name, path] of Object.entries(operation.evidenceFields)) {
      if (SENSITIVE_KEY.test(name) || SENSITIVE_KEY.test(String(path))) {
        const kind = operationName === 'verify' ? 'sensitive verification evidence' : 'sensitive evidence'
        throw new Error(`${stageName}.${operationName} contains ${kind} ${name}`)
      }
      if (typeof path !== 'string' || path.length === 0) {
        throw new Error(`${stageName}.${operationName}.evidenceFields.${name} must be a response path`)
      }
    }
  }
  if (operation.allowNullEvidenceFields !== undefined) {
    if (!Array.isArray(operation.allowNullEvidenceFields)
        || new Set(operation.allowNullEvidenceFields).size
          !== operation.allowNullEvidenceFields.length) {
      throw new Error(`${stageName}.${operationName}.allowNullEvidenceFields must be a unique array`)
    }
    for (const name of operation.allowNullEvidenceFields) {
      if (typeof name !== 'string' || !(name in (operation.evidenceFields || {}))
          || SENSITIVE_KEY.test(name)
          || SENSITIVE_KEY.test(String(operation.evidenceFields?.[name]))) {
        throw new Error(`${stageName}.${operationName}.allowNullEvidenceFields contains unknown or sensitive field ${name}`)
      }
    }
  }
  for (const [name, expected] of Object.entries(operation.evidenceMatches || {})) {
    const validArray = Array.isArray(expected) && expected.every((value) =>
      ['string', 'number', 'boolean'].includes(typeof value)
      && (typeof value !== 'number' || Number.isFinite(value)))
    if (!(name in (operation.evidenceFields || {}))
        || (!validArray && !['string', 'number', 'boolean'].includes(typeof expected))
        || (typeof expected === 'number' && !Number.isFinite(expected))) {
      throw new Error(`${stageName}.${operationName}.evidenceMatches.${name} is invalid`)
    }
  }
  if (operation.numericEvidenceMatches !== undefined
      && (!operation.numericEvidenceMatches
        || typeof operation.numericEvidenceMatches !== 'object'
        || Array.isArray(operation.numericEvidenceMatches))) {
    throw new Error(`${stageName}.${operationName}.numericEvidenceMatches must be a mapping`)
  }
  for (const [name, expected] of Object.entries(operation.numericEvidenceMatches || {})) {
    if (!(name in (operation.evidenceFields || {}))
        || name in (operation.evidenceMatches || {})
        || !['string', 'number'].includes(typeof expected)
        || (typeof expected === 'number' && !Number.isFinite(expected))
        || SENSITIVE_KEY.test(name) || SENSITIVE_KEY.test(String(expected))) {
      throw new Error(`${stageName}.${operationName}.numericEvidenceMatches.${name} is invalid`)
    }
  }
  if (operation.dateEvidenceMatches !== undefined
      && (!operation.dateEvidenceMatches || typeof operation.dateEvidenceMatches !== 'object'
        || Array.isArray(operation.dateEvidenceMatches))) {
    throw new Error(`${stageName}.${operationName}.dateEvidenceMatches must be a mapping`)
  }
  for (const [name, expected] of Object.entries(operation.dateEvidenceMatches || {})) {
    if (!(name in (operation.evidenceFields || {}))
        || name in (operation.evidenceMatches || {})
        || name in (operation.numericEvidenceMatches || {})
        || typeof expected !== 'string'
        || SENSITIVE_KEY.test(name) || SENSITIVE_KEY.test(expected)) {
      throw new Error(`${stageName}.${operationName}.dateEvidenceMatches.${name} is invalid`)
    }
  }
  if (operation.setEvidenceFields !== undefined) {
    if (!operation.setEvidenceFields || typeof operation.setEvidenceFields !== 'object'
        || Array.isArray(operation.setEvidenceFields)) {
      throw new Error(`${stageName}.${operationName}.setEvidenceFields must be a mapping`)
    }
    for (const [name, path] of Object.entries(operation.setEvidenceFields)) {
      if (SENSITIVE_KEY.test(name) || SENSITIVE_KEY.test(String(path))
          || typeof path !== 'string') {
        throw new Error(`${stageName}.${operationName}.setEvidenceFields.${name} is invalid`)
      }
    }
  }
  for (const [name, expected] of Object.entries(operation.setEvidenceMatches || {})) {
    if (!(name in (operation.setEvidenceFields || {}))
        || (!Array.isArray(expected) && typeof expected !== 'string')) {
      throw new Error(`${stageName}.${operationName}.setEvidenceMatches.${name} is invalid`)
    }
  }
  if (operation.resolveSet !== undefined) {
    const resolver = operation.resolveSet
    if (!resolver || typeof resolver !== 'object' || Array.isArray(resolver)
        || typeof resolver.target !== 'string'
        || !/^[A-Za-z][A-Za-z0-9]*$/.test(resolver.target)
        || typeof resolver.idPath !== 'string' || resolver.idPath.trim() === ''
        || typeof resolver.parentIdPath !== 'string' || resolver.parentIdPath.trim() === ''
        || typeof resolver.expectedIdsTemplate !== 'string'
        || resolver.includeAncestors !== true
        || resolver.rejectCompleteSource !== true) {
      throw new Error(`${stageName}.${operationName}.resolveSet is invalid`)
    }
    assertOperation(stageName, `${operationName}.resolveSet.source`, resolver.source)
    if (resolver.source.method !== 'GET' || resolver.source.bodyTemplate !== undefined
        || resolver.source.multipartTemplate !== undefined) {
      throw new Error(`${stageName}.${operationName}.resolveSet.source must be read-only GET`)
    }
  }
}

function assertWorkflow(stageName, workflow) {
  if (!workflow || typeof workflow !== 'object' || Array.isArray(workflow)) {
    throw new Error(`${stageName} workflow mode requires workflow configuration`)
  }
  if (typeof workflow.processInstancePath !== 'string'
      || workflow.processInstancePath.trim() === '') {
    throw new Error(`${stageName}.workflow.processInstancePath is required`)
  }
  if (!Number.isSafeInteger(workflow.maxObserveAttempts)
      || workflow.maxObserveAttempts <= 0 || workflow.maxObserveAttempts > 10) {
    throw new Error(`${stageName}.workflow.maxObserveAttempts must be between 1 and 10`)
  }
  if (workflow.maxActionAttempts !== 2) {
    throw new Error(`${stageName}.workflow.maxActionAttempts must be exactly 2`)
  }
  if (!workflow.completeWhen || typeof workflow.completeWhen !== 'object'
      || Array.isArray(workflow.completeWhen)
      || Object.keys(workflow.completeWhen).length === 0) {
    throw new Error(`${stageName}.workflow.completeWhen must be a non-empty mapping`)
  }
  for (const [field, expected] of Object.entries(workflow.completeWhen)) {
    if (field.trim() === '' || SENSITIVE_KEY.test(field)
        || !['string', 'number', 'boolean'].includes(typeof expected)) {
      throw new Error(`${stageName}.workflow.completeWhen must contain safe scalar values`)
    }
  }
  assertLifecycleTransitions(`${stageName}.workflow`, [workflow.submit])
  if (workflow.submit.actor !== 'owner') {
    throw new Error(`${stageName}.workflow.submit must use the owner actor`)
  }
  assertOperation(stageName, 'workflow.taskLookup', workflow.taskLookup, { requireId: true })
  if (workflow.taskLookup.method !== 'GET') {
    throw new Error(`${stageName}.workflow.taskLookup must use GET`)
  }
  for (const field of ['processInstanceId', 'status', 'endTime', 'taskDefinitionKey']) {
    if (!(field in (workflow.taskLookup.matchFields || {}))) {
      throw new Error(`${stageName}.workflow.taskLookup must match ${field}`)
    }
  }
  if (!Array.isArray(workflow.steps) || workflow.steps.length === 0) {
    throw new Error(`${stageName}.workflow.steps must be a non-empty array`)
  }
  const names = new Set()
  const taskDefinitions = new Set()
  workflow.steps.forEach((step, index) => {
    if (!step || typeof step !== 'object' || Array.isArray(step)
        || typeof step.name !== 'string' || !/^[A-Za-z][A-Za-z0-9_-]*$/.test(step.name)
        || names.has(step.name)) {
      throw new Error(`${stageName}.workflow step names must be unique stable identifiers`)
    }
    if (typeof step.taskDefinitionKey !== 'string' || step.taskDefinitionKey.trim() === ''
        || taskDefinitions.has(step.taskDefinitionKey)) {
      throw new Error(`${stageName}.workflow taskDefinitionKey values must be unique`)
    }
    names.add(step.name)
    taskDefinitions.add(step.taskDefinitionKey)
    assertOperation(stageName, `workflow.steps.${index}.action`, step.action)
    if (step.action.actor !== 'taskAssignee') {
      throw new Error(`${stageName}.workflow.steps.${index}.action must use taskAssignee`)
    }
  })
}

function assertVerifyOperation(stageName, operation) {
  assertOperation(stageName, 'verify', operation, { requireId: true })
  if (!operation.evidenceFields || typeof operation.evidenceFields !== 'object'
      || Array.isArray(operation.evidenceFields)
      || Object.keys(operation.evidenceFields).length === 0
      || typeof operation.evidenceFields.id !== 'string') {
    throw new Error(`${stageName}.verify.evidenceFields must whitelist an id field`)
  }
  for (const [name, path] of Object.entries(operation.evidenceFields)) {
    if (SENSITIVE_KEY.test(name) || SENSITIVE_KEY.test(path)) {
      throw new Error(`${stageName}.verify contains sensitive verification evidence ${name}`)
    }
    if (typeof path !== 'string' || path.length === 0) {
      throw new Error(`${stageName}.verify.evidenceFields.${name} must be a response path`)
    }
  }
  for (const name of Object.keys(operation.setEvidenceFields || {})) {
    if (name in operation.evidenceFields) {
      throw new Error(`${stageName}.verify evidence field ${name} is duplicated`)
    }
  }
  if (operation.allowNullEvidenceFields !== undefined) {
    if (!Array.isArray(operation.allowNullEvidenceFields)
        || new Set(operation.allowNullEvidenceFields).size
          !== operation.allowNullEvidenceFields.length) {
      throw new Error(`${stageName}.verify.allowNullEvidenceFields must be a unique array`)
    }
    for (const name of operation.allowNullEvidenceFields) {
      if (typeof name !== 'string' || !(name in operation.evidenceFields)
          || SENSITIVE_KEY.test(name) || SENSITIVE_KEY.test(operation.evidenceFields[name])) {
        throw new Error(`${stageName}.verify.allowNullEvidenceFields contains unknown or sensitive field ${name}`)
      }
    }
  }
  for (const [name, expectedPath] of Object.entries(operation.evidenceMatches || {})) {
    const expectedPaths = Array.isArray(expectedPath) ? expectedPath : [expectedPath]
    if (!(name in operation.evidenceFields) || expectedPaths.length === 0
        || expectedPaths.some((value) => typeof value !== 'string')) {
      throw new Error(`${stageName}.verify.evidenceMatches.${name} is invalid`)
    }
    if (expectedPaths.some((value) => SENSITIVE_KEY.test(value))) {
      throw new Error(`${stageName}.verify contains a sensitive match template`)
    }
  }
  for (const [name, template] of Object.entries(operation.evidenceContext || {})) {
    if (SENSITIVE_KEY.test(name) || SENSITIVE_KEY.test(String(template))) {
      throw new Error(`${stageName}.verify contains sensitive context evidence ${name}`)
    }
    if (typeof template !== 'string' || template.length === 0) {
      throw new Error(`${stageName}.verify.evidenceContext.${name} must be a template`)
    }
  }
}

function assertLifecycleTransitions(stageName, transitions) {
  if (!Array.isArray(transitions) || transitions.length === 0) {
    throw new Error(`${stageName} lifecycle mode requires transitions`)
  }
  const names = new Set()
  transitions.forEach((transition, index) => {
    assertOperation(stageName, `transitions.${index}`, transition)
    if (typeof transition.name !== 'string' || transition.name.trim() === ''
        || names.has(transition.name)) {
      throw new Error(`${stageName} lifecycle transition names must be unique non-empty strings`)
    }
    if (!/^[A-Za-z][A-Za-z0-9_-]*$/.test(transition.name)) {
      throw new Error(`${stageName} lifecycle transition name must be a stable identifier`)
    }
    if (SENSITIVE_KEY.test(transition.name)) {
      throw new Error(`${stageName} lifecycle transition name contains sensitive data`)
    }
    names.add(transition.name)
    assertOperation(stageName, `transitions.${index}.observe`, transition.observe)
    if (transition.observe.method !== 'GET') {
      throw new Error(`${stageName}.transitions.${index}.observe must use GET`)
    }
    if (transition.observe.bodyTemplate !== undefined
        || transition.observe.multipartTemplate !== undefined) {
      throw new Error(`${stageName}.transitions.${index}.observe GET must be read-only`)
    }
    for (const conditionName of ['startWhen', 'completeWhen']) {
      const condition = transition[conditionName]
      if (!condition || typeof condition !== 'object' || Array.isArray(condition)
          || Object.keys(condition).length === 0) {
        throw new Error(`${stageName}.transitions.${index}.${conditionName} must be a non-empty mapping`)
      }
      for (const [responsePath, expected] of Object.entries(condition)) {
        if (responsePath.trim() === '' || SENSITIVE_KEY.test(responsePath)) {
          throw new Error(`${stageName}.transitions.${index}.${conditionName} contains a sensitive or empty field`)
        }
        if (!['string', 'number', 'boolean'].includes(typeof expected)
            || (typeof expected === 'number' && !Number.isFinite(expected))) {
          throw new Error(`${stageName}.transitions.${index}.${conditionName} values must be scalar literals or templates`)
        }
        if (typeof expected === 'string' && SENSITIVE_KEY.test(expected)) {
          throw new Error(`${stageName}.transitions.${index}.${conditionName} contains a sensitive template`)
        }
      }
    }
  })
}

function assertProcessChain(stageName, stage) {
  const operations = [
    ['templateLookup', true], ['templateCreate', true], ['generate', false],
    ['taskLookup', true], ['assign', false], ['taskVerify', true], ['start', false],
    ['reportLookup', true], ['reportCreate', true], ['reportVerify', true],
    ['finish', false], ['handoverLookup', true], ['handoverVerify', true],
    ['approve', false], ['reject', false]
  ]
  for (const [name, requireId] of operations) {
    assertOperation(stageName, name, stage[name], { requireId })
  }
  for (const name of ['templateLookup', 'taskLookup', 'reportLookup', 'handoverLookup']) {
    const operation = stage[name]
    if (operation.method !== 'GET' || operation.paginate !== true
        || !operation.matchFields || Object.keys(operation.matchFields).length === 0) {
      throw new Error(`${stageName}.${name} must be a paginated exact natural-key GET`)
    }
  }
  for (const field of ['projectId', 'processCode']) {
    if (!(field in stage.taskLookup.matchFields)) {
      throw new Error(`${stageName}.taskLookup must match ${field}`)
    }
  }
  if (!('requestId' in stage.reportLookup.matchFields)
      || !stage.reportCreate.requiredFields?.includes('requestId')
      || stage.reportCreate.bodyTemplate?.requestId !== '${report.requestId}') {
    throw new Error(`${stageName} report operations require deterministic requestId recovery`)
  }
  for (const field of ['previousTaskId', 'nextTaskId']) {
    if (!(field in stage.handoverLookup.matchFields)) {
      throw new Error(`${stageName}.handoverLookup must match ${field}`)
    }
  }
  if (stage.handoverLookup.selectLatestBy !== 'reviewRound') {
    throw new Error(`${stageName}.handoverLookup.selectLatestBy must be reviewRound`)
  }
  if (stage.start.actor !== 'nodeOwner' || stage.reportCreate.actor !== 'nodeOwner'
      || stage.finish.actor !== 'nodeOwner' || stage.approve.actor !== 'nextOwner'
      || stage.reject.actor !== 'nextOwner') {
    throw new Error(`${stageName} lifecycle actors must follow task ownership`)
  }
  if (stage.cleanup?.mode !== 'environment' || Object.keys(stage.cleanup).length !== 1) {
    throw new Error(`${stageName}.cleanup must use environment mode`)
  }
}

export function validateProvisioningContract(contract, { requiredStages = STAGE_ORDER } = {}) {
  if (!contract || contract.version !== 1 || !contract.stages) {
    throw new Error('provisioning contract version 1 with stages is required')
  }
  for (const [stageName, stage] of Object.entries(contract.stages)) {
    for (const [operationName, operation] of Object.entries(stage || {})) {
      if (operation?.path && FORBIDDEN_TABLE.test(operation.path)) {
        throw new Error(`${stageName}.${operationName}: database table access is forbidden`)
      }
    }
  }
  for (const stageName of requiredStages) {
    const stage = contract.stages[stageName]
    if (!stage) throw new Error(`provisioning contract is missing stage ${stageName}`)
    const mode = stage.mode || (stageName === 'bpmTodos' ? 'bpm' : 'managed')
    if (!['managed', 'reference', 'derived', 'lifecycle', 'workflow', 'bpm', 'composite',
      'probe', 'processChain'].includes(mode)) {
      throw new Error(`${stageName}.mode is unsupported`)
    }
    if (mode === 'processChain') {
      assertProcessChain(stageName, stage)
      continue
    }
    assertOperation(stageName, 'lookup', stage.lookup)
    assertVerifyOperation(stageName, stage.verify)
    if (stage.observeAttempts !== undefined
        && (!['reference', 'derived'].includes(mode)
          || !Number.isSafeInteger(stage.observeAttempts)
          || stage.observeAttempts <= 0 || stage.observeAttempts > 10)) {
      throw new Error(`${stageName}.observeAttempts requires reference/derived mode and must be between 1 and 10`)
    }
    if (stage.reconcile !== undefined) {
      if (!['managed', 'lifecycle'].includes(mode)
          || !Array.isArray(stage.reconcile) || stage.reconcile.length === 0) {
        throw new Error(`${stageName}.reconcile requires managed or lifecycle operations`)
      }
      const names = new Set()
      stage.reconcile.forEach((operation, index) => {
        assertOperation(stageName, `reconcile.${index}`, operation)
        if (typeof operation.name !== 'string' || names.has(operation.name)) {
          throw new Error(`${stageName} reconcile operation names must be unique`)
        }
        names.add(operation.name)
        if (operation.observe !== undefined) {
          assertOperation(stageName, `reconcile.${index}.observe`, operation.observe)
          if (operation.observe.method !== 'GET'
              || operation.observe.bodyTemplate !== undefined
              || operation.observe.multipartTemplate !== undefined) {
            throw new Error(`${stageName}.reconcile.${index}.observe must be read-only GET`)
          }
          if (!operation.observe.evidenceFields
              || Object.keys(operation.observe.evidenceFields).length === 0) {
            throw new Error(`${stageName}.reconcile.${index}.observe requires evidenceFields`)
          }
          if (operation.observe.allowAbsent !== undefined
              && operation.observe.allowAbsent !== true) {
            throw new Error(`${stageName}.reconcile.${index}.observe.allowAbsent must be true when declared`)
          }
          if (!Number.isSafeInteger(operation.recoveryObserveAttempts)
              || operation.recoveryObserveAttempts <= 0
              || operation.recoveryObserveAttempts > 10) {
            throw new Error(`${stageName}.reconcile.${index}.recoveryObserveAttempts must be between 1 and 10`)
          }
        } else if (operation.recoveryObserveAttempts !== undefined) {
          throw new Error(`${stageName}.reconcile.${index}.recoveryObserveAttempts requires observe`)
        }
      })
    }
    if (mode === 'reference' || mode === 'derived' || mode === 'probe') {
      if (stage.create) throw new Error(`${stageName} ${mode} mode must not declare create`)
      if (stage.cleanup && !(mode === 'derived' && stage.cleanup.mode === 'environment'
          && Object.keys(stage.cleanup).length === 1)) {
        throw new Error(`${stageName} ${mode} mode must not declare cleanup`)
      }
      if (mode === 'probe') {
        if (!Array.isArray(stage.probes) || stage.probes.length === 0) {
          throw new Error(`${stageName} probe mode requires probes`)
        }
        const names = new Set()
        stage.probes.forEach((operation, index) => {
          assertOperation(stageName, `probes.${index}`, operation)
          if (typeof operation.name !== 'string' || names.has(operation.name)) {
            throw new Error(`${stageName} probe names must be unique`)
          }
          names.add(operation.name)
        })
      }
    } else if (mode === 'composite') {
      if (!Array.isArray(stage.steps) || stage.steps.length === 0) {
        throw new Error(`${stageName} composite mode requires steps`)
      }
      const names = new Set()
      stage.steps.forEach((operation, index) => {
        assertOperation(stageName, `steps.${index}`, operation)
        if (typeof operation.name !== 'string' || names.has(operation.name)) {
          throw new Error(`${stageName} composite step names must be unique`)
        }
        names.add(operation.name)
        if (Object.keys(operation.evidenceFields || {}).length === 0
            && Object.keys(operation.setEvidenceFields || {}).length === 0) {
          throw new Error(`${stageName} composite step ${operation.name} requires checkpoint evidence`)
        }
        if (operation.observe !== undefined) {
          if (operation.recovery !== undefined) {
            throw new Error(`${stageName} composite step ${operation.name} cannot declare observe and recovery`)
          }
          assertOperation(stageName, `steps.${index}.observe`, operation.observe)
          if (operation.observe.method !== 'GET'
              || operation.observe.bodyTemplate !== undefined
              || operation.observe.multipartTemplate !== undefined) {
            throw new Error(`${stageName} composite step ${operation.name} observer must be read-only GET`)
          }
          if (operation.observe.allowAbsent !== true
              || (Object.keys(operation.observe.evidenceFields || {}).length === 0
                && Object.keys(operation.observe.setEvidenceFields || {}).length === 0)) {
            throw new Error(`${stageName} composite step ${operation.name} observer requires allowAbsent and evidence`)
          }
          if (!Number.isSafeInteger(operation.recoveryObserveAttempts)
              || operation.recoveryObserveAttempts <= 0
              || operation.recoveryObserveAttempts > 10) {
            throw new Error(`${stageName} composite step ${operation.name} recoveryObserveAttempts must be between 1 and 10`)
          }
        } else {
          const recovery = operation.recovery
          if (!recovery || !['readOnly', 'failClosed'].includes(recovery.mode)
              || (recovery.mode === 'readOnly' && recovery.maxAttempts !== 2)
              || (recovery.mode === 'failClosed' && Object.keys(recovery).length !== 1)) {
            throw new Error(`${stageName} composite step ${operation.name} requires observable, read-only, or failClosed recovery; idempotent keys are not enforced by the API`)
          }
          if (recovery.mode === 'readOnly' && operation.multipartTemplate !== undefined) {
            throw new Error(`${stageName} composite step ${operation.name} readOnly recovery cannot upload files`)
          }
        }
      })
      if (!names.has(stage.resultStep) || typeof stage.resultIdPath !== 'string') {
        throw new Error(`${stageName} composite resultStep/resultIdPath is invalid`)
      }
      if (stage.cleanup?.mode === 'environment') {
        if (Object.keys(stage.cleanup).length !== 1) {
          throw new Error(`${stageName}.cleanup environment mode cannot declare an API`)
        }
      } else {
        if (!Array.isArray(stage.cleanup) || stage.cleanup.length !== 1) {
          throw new Error(`${stageName} composite cleanup must declare exactly one operation`)
        }
        stage.cleanup.forEach((operation, index) =>
          assertOperation(stageName, `cleanup.${index}`, operation))
      }
    } else if (mode === 'bpm') {
      assertOperation(stageName, 'start', stage.start, { requireId: true })
      assertOperation(stageName, 'todoLookup', stage.todoLookup)
    } else {
      if (stage.existing !== undefined
          && (!['managed', 'lifecycle'].includes(mode) || stage.existing !== true)) {
        throw new Error(`${stageName}.existing is only supported by managed or lifecycle mode`)
      }
      if (stage.existing === true) {
        if (stage.create !== undefined) {
          throw new Error(`${stageName} existing stage must not declare create`)
        }
      } else {
        assertOperation(stageName, 'create', stage.create, { requireId: true })
      }
      if (mode === 'lifecycle') {
        assertLifecycleTransitions(stageName, stage.transitions)
      } else if (mode === 'workflow') {
        assertWorkflow(stageName, stage.workflow)
      }
    }
    if (!['reference', 'derived', 'probe', 'composite'].includes(mode)) {
      if (stage.cleanup?.mode === 'environment') {
        if (Object.keys(stage.cleanup).length !== 1) {
          throw new Error(`${stageName}.cleanup environment mode cannot declare an API`)
        }
      } else {
        assertOperation(stageName, 'cleanup', stage.cleanup)
      }
    }
  }
  return contract
}
